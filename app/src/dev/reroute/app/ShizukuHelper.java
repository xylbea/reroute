package dev.reroute.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.util.Log;
import dev.reroute.app.drivers.OemDriverRegistry;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuProvider;

public class ShizukuHelper {

    private static final String TAG = "ShizukuHelper";
    public static final int SHIZUKU_REQ_CODE = 8801;
    public static final String PREF_SHIZUKU_AUTOCONFIG_DONE = "pref_shizuku_autoconfig_done";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static volatile Handler mainHandler;
    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            h = new Handler(Looper.getMainLooper());
            mainHandler = h;
        }
        return h;
    }

    public enum State {
        NOT_INSTALLED,
        NOT_RUNNING,
        NO_PERMISSION,
        READY
    }

    public interface AutoConfigCallback {
        void onProgress(String message);
        void onComplete(boolean success, String message);
    }

    public static class ExecResult {
        public int exitCode;
        public String stdout = "";
        public String stderr = "";

        public boolean isSuccess() {
            return exitCode == 0;
        }

        @Override
        public String toString() {
            return "ExecResult{code=" + exitCode + ", stdout='" + stdout + "', stderr='" + stderr + "'}";
        }
    }

    private static final Object BRIDGE_LOCK = new Object();
    private static volatile IShizukuShellBridge boundBridge = null;
    private static volatile CountDownLatch pendingBindLatch = null;
    private static volatile Shizuku.UserServiceArgs activeArgs = null;
    private static final ServiceConnection USER_SERVICE_CONN = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            if (service != null && service.pingBinder()) {
                boundBridge = IShizukuShellBridge.Stub.asInterface(service);
            } else {
                boundBridge = null;
            }
            CountDownLatch latch = pendingBindLatch;
            if (latch != null) {
                latch.countDown();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            boundBridge = null;
            copilotWatcherAttached = false;
        }
    };

    private static final java.util.concurrent.ExecutorService WATCHER_EXEC =
            Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean LISTENERS_INIT =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static volatile boolean copilotWatcherAttached = false;
    private static volatile Context watcherAppContext = null;
    private static volatile long lastShizukuHandoverMs = 0L;

    private static final android.os.Binder COPILOT_CALLBACK = new android.os.Binder() {
        @Override
        protected boolean onTransact(int code, android.os.Parcel data, android.os.Parcel reply, int flags)
                throws android.os.RemoteException {
            if (code == FIRST_CALL_TRANSACTION) {
                data.enforceInterface("dev.reroute.app.ICopilotCallback");
                final String line = data.readString();
                WATCHER_EXEC.execute(() -> handleCopilotWindowFocused(line));
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    };

    private static void handleCopilotWindowFocused(String line) {
        final Context appCtx = watcherAppContext;
        if (appCtx == null) return;
        try {
            if (!GeminiPowerService.isMasterEnabled(appCtx)) {
                Log.i(TAG, "copilot_watcher skip_master_off");
                return;
            }
            if (GeminiPowerService.isCopilotInterceptTemporarilyPaused()) {
                Log.i(TAG, "copilot_watcher skip_paused");
                return;
            }
            long hitAt = android.os.SystemClock.elapsedRealtime();
            Thread.sleep(160L);
            long sinceA11y = android.os.SystemClock.elapsedRealtime() - GeminiPowerService.getLastNativeHandoverMs();
            if (sinceA11y >= 0L && sinceA11y < 1200L) {
                Log.i(TAG, "copilot_watcher skip_a11y_handled age=" + sinceA11y);
                return;
            }
            long now = android.os.SystemClock.elapsedRealtime();
            if (now - lastShizukuHandoverMs < 1500L) {
                return;
            }
            lastShizukuHandoverMs = now;
            GeminiPowerService.noteNativeHandover();
            IShizukuShellBridge bridge = acquireUserServiceBridge(appCtx);
            boolean backOk = false;
            if (bridge != null) {
                try {
                    backOk = bridge.sendBackKey();
                } catch (android.os.RemoteException dead) {
                    boundBridge = null;
                    copilotWatcherAttached = false;
                }
            }
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) appCtx.getSystemService(Context.KEYGUARD_SERVICE);
            boolean locked = km != null && km.isKeyguardLocked();
            long settleMs = 350L;
            try {
                dev.reroute.app.drivers.profile.EffectiveDriverConfig cfg =
                        OemDriverRegistry.getActiveConfig(appCtx);
                AssistantTiming t = AssistantTiming.read(appCtx, cfg);
                if (t.manual) {
                    settleMs = Math.max(250L, Math.min(500L, t.settle(350L, locked, false)));
                }
            } catch (Throwable ignored) {}
            Thread.sleep(settleMs);
            boolean ok;
            if (VoiceAssistInvoker.hasActiveCustomAssistant(appCtx)) {
                ok = VoiceAssistInvoker.invokeActiveDefaultAssistantVoice(appCtx, locked);
                if (!ok && !locked) {
                    ok = PowerAppPicker.launch(appCtx, true, false) != null;
                }
            } else {
                VoiceAssistInvoker.warmForVoice(appCtx);
                ok = VoiceAssistInvoker.invokeGeminiOverlay(appCtx, locked);
            }
            long totalMs = android.os.SystemClock.elapsedRealtime() - hitAt;
            Log.i(TAG, "copilot_watcher handover backOk=" + backOk + " locked=" + locked
                    + " settleMs=" + settleMs + " ok=" + ok + " totalMs=" + totalMs
                    + " err=" + VoiceAssistInvoker.getLastError() + " line=" + line);
        } catch (Throwable t) {
            Log.w(TAG, "copilot_watcher error", t);
        }
    }

    public static void ensureCopilotWatcherAsync(Context context) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        watcherAppContext = appCtx;
        if (LISTENERS_INIT.compareAndSet(false, true)) {
            try {
                Shizuku.addBinderReceivedListenerSticky(() -> ensureCopilotWatcherAsync(appCtx));
                Shizuku.addBinderDeadListener(() -> copilotWatcherAttached = false);
                Shizuku.addRequestPermissionResultListener((requestCode, grantResult) -> {
                    if (grantResult == PackageManager.PERMISSION_GRANTED) {
                        ensureCopilotWatcherAsync(appCtx);
                    }
                });
            } catch (Throwable ignored) {}
        }
        if (!isShizukuInstalled(appCtx)) return;
        WATCHER_EXEC.execute(() -> {
            try {
                if (!isBinderAlive()) {
                    tryRequestBinderSync(appCtx);
                    return;
                }
                if (!hasPermission()) return;
                IShizukuShellBridge bridge = acquireUserServiceBridge(appCtx);
                if (bridge == null) return;
                if (copilotWatcherAttached && bridge.asBinder().pingBinder()) return;
                String res = bridge.setCopilotWatcher(true, COPILOT_CALLBACK);
                copilotWatcherAttached = "started".equals(res) || "already_running".equals(res);
                Log.i(TAG, "copilot_watcher status=" + res);
            } catch (Throwable t) {
                copilotWatcherAttached = false;
                Log.w(TAG, "ensureCopilotWatcherAsync failed", t);
            }
        });
    }

    public static boolean isShizukuInstalled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            context.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isBinderAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    private static volatile long lastBinderRequestElapsedMs = 0L;
    private static volatile boolean binderRequestedInProcess = false;

    public static void tryRequestBinderSync(Context context) {
        if (context == null || isBinderAlive()) {
            binderRequestedInProcess = false;
            return;
        }
        if (binderRequestedInProcess) {
            return;
        }
        binderRequestedInProcess = true;
        try {
            ShizukuProvider.requestBinderForNonProviderProcess(context.getApplicationContext());
        } catch (Throwable ignored) {
        }
    }

    /**
     * Non-blocking binder request safe for UI lifecycle (onCreate/onResume).
     * Never blocks the main thread on cross-process ContentResolver.call() if Shizuku is frozen after reboot/force-stop,
     * and prevents leaking repeated BroadcastReceivers inside ShizukuProvider.
     */
    public static void requestBinderAsync(Context context) {
        if (context == null || isBinderAlive()) {
            binderRequestedInProcess = false;
            return;
        }
        if (binderRequestedInProcess) {
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if ((now - lastBinderRequestElapsedMs) < 2500L) {
            return;
        }
        lastBinderRequestElapsedMs = now;
        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            if (!isBinderAlive()) {
                tryRequestBinderSync(appCtx);
            }
        });
    }

    public static boolean hasPermission() {
        try {
            if (!isBinderAlive()) {
                return false;
            }
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static State getState(Context context) {
        if (!isShizukuInstalled(context)) {
            return State.NOT_INSTALLED;
        }
        if (!isBinderAlive()) {
            return State.NOT_RUNNING;
        }
        if (!hasPermission()) {
            return State.NO_PERMISSION;
        }
        return State.READY;
    }

    public static boolean isFullyConfigured(Context context) {
        if (context == null) {
            return false;
        }
        boolean writeSecure = context.checkCallingOrSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == PackageManager.PERMISSION_GRANTED;
        return writeSecure && !GestureSetupCheck.checking() && GestureSetupCheck.read(context).ready();
    }

    static boolean containsService(String value, String pkg, String cls) {
        if (value == null || value.isEmpty()) return false;
        String full = pkg + "/" + cls;
        String shortForm = cls.startsWith(pkg + ".") ? pkg + "/" + cls.substring(pkg.length()) : full;
        for (String part : value.split(":")) {
            if (full.equals(part.trim()) || shortForm.equals(part.trim())) return true;
        }
        return false;
    }

    public static boolean isAccessibilityServiceListed(Context context) {
        if (context == null) return false;
        try {
            return containsService(Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), context.getPackageName(),
                    GeminiPowerService.class.getName());
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static String accessibilityHint(Context context) {
        return GestureSetupCheck.hint(GestureSetupCheck.result(GestureSetupCheck.read(context)));
    }

    // A null result means no write. An empty list while accessibility is active
    // may be a transient or filtered read, so require system confirmation.
    static String serviceListForSetup(String before, String current, boolean accessibilityOn,
                                      String pkg, String cls) {
        if (!java.util.Objects.equals(before, current) || containsService(current, pkg, cls)) return null;
        String component = pkg + "/" + cls;
        if (current == null || current.trim().isEmpty() || "null".equals(current.trim())) {
            return accessibilityOn ? null : component;
        }
        return current + ":" + component;
    }

    // Only the explicit setup action may add Reroute. Never remove an existing service.
    private static void addServiceDuringSetup(Context context) {
        if (GeminiPowerService.instance != null) return;
        try {
            android.content.ContentResolver cr = context.getContentResolver();
            String key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
            String value = Settings.Secure.getString(cr, key);
            String pkg = context.getPackageName();
            String cls = GeminiPowerService.class.getName();
            boolean active = Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 0;
            String next = serviceListForSetup(value, Settings.Secure.getString(cr, key), active, pkg, cls);
            if (next != null && GeminiPowerService.instance == null) {
                Settings.Secure.putString(cr, key, next);
            }
        } catch (RuntimeException denied) {
            // OEM permission policy can require confirmation in Settings.
        }
    }

    public static void requestPermission(int requestCode) {
        try {
            if (isBinderAlive()) {
                Shizuku.requestPermission(requestCode);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed to request Shizuku permission", t);
        }
    }

    private static IShizukuShellBridge acquireUserServiceBridge(Context context) {
        if (!isBinderAlive() || !hasPermission()) {
            return null;
        }
        IShizukuShellBridge current = boundBridge;
        if (current != null && current.asBinder().pingBinder()) {
            return current;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return null;
        }
        synchronized (BRIDGE_LOCK) {
            current = boundBridge;
            if (current != null && current.asBinder().pingBinder()) {
                return current;
            }
            try {
                String pkg = context != null ? context.getPackageName() : "dev.reroute.app";
                int vCode = 29;
                if (context != null) {
                    try {
                        PackageInfo pi = context.getPackageManager().getPackageInfo(pkg, 0);
                        vCode = (int) pi.getLongVersionCode();
                    } catch (Throwable ignored) {
                    }
                }
                final CountDownLatch latch = new CountDownLatch(1);
                pendingBindLatch = latch;
                final Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                        new ComponentName(pkg, ShizukuUserService.class.getName())
                )
                        .daemon(false)
                        .processNameSuffix("shizuku_shell")
                        .debuggable(false)
                        .version(vCode + 100);
                activeArgs = args;
                mainHandler().post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Shizuku.bindUserService(args, USER_SERVICE_CONN);
                        } catch (Throwable t) {
                            Log.w(TAG, "bindUserService error", t);
                            latch.countDown();
                        }
                    }
                });
                latch.await(3200, TimeUnit.MILLISECONDS);
            } catch (Throwable t) {
                Log.w(TAG, "acquireUserServiceBridge interrupted", t);
            }
            return boundBridge;
        }
    }

    public static void unbindUserServiceSafe() {
        try {
            Shizuku.UserServiceArgs args = activeArgs;
            if (args != null && isBinderAlive()) {
                Shizuku.unbindUserService(args, USER_SERVICE_CONN, true);
            }
        } catch (Throwable ignored) {
        } finally {
            boundBridge = null;
        }
    }

    /** Triggers binder sync on a background thread and waits briefly for Shizuku binder to respond. */
    public static boolean waitForBinderSync(Context context, long maxWaitMs) {
        if (isBinderAlive()) return true;
        if (context == null || !isShizukuInstalled(context)) return false;
        tryRequestBinderSync(context);
        long deadline = android.os.SystemClock.elapsedRealtime() + Math.max(0L, maxWaitMs);
        while (!isBinderAlive() && android.os.SystemClock.elapsedRealtime() < deadline) {
            try { Thread.sleep(60L); } catch (InterruptedException e) { break; }
        }
        return isBinderAlive();
    }

    static String installConfirmedApks(Context ctx, java.io.File[] files) throws Exception {
        if (files.length < 1 || files.length > InstallerArchive.MAX_PARTS) return "Invalid APK bundle.";
        if (!isBinderAlive()) waitForBinderSync(ctx, 1600L);
        if (!isBinderAlive()) return "Shizuku service is not running";
        if (!hasPermission()) return "No Shizuku permission for Reroute";
        IShizukuShellBridge service = acquireUserServiceBridge(ctx);
        if (service == null) return "Could not connect to Shizuku service";
        ParcelFileDescriptor[] fd = new ParcelFileDescriptor[files.length];
        try {
            for (int i = 0; i < files.length; i++) {
                fd[i] = ParcelFileDescriptor.open(files[i], ParcelFileDescriptor.MODE_READ_ONLY);
            }
            String res = fd.length == 1 ? service.installApk(fd[0]) : service.installSet(fd);
            return "".equals(res) ? "" : formatInstallErrorRu(res);
        } catch (android.os.RemoteException dead) {
            boundBridge = null;
            return "Lost connection to Shizuku. Check that the app is installed and running.";
        } finally {
            for (ParcelFileDescriptor f : fd) if (f != null) try { f.close(); } catch (java.io.IOException ignored) {}
        }
    }

    /**
     * Locks or releases Reroute Installer as the device's default APK handler via Shizuku.
     * Returns "" on verified success, or an error/diagnostic string.
     */
    static String setDefaultInstallerViaShizuku(Context ctx, boolean enable) {
        if (ctx == null) return "Invalid context.";
        if (!isBinderAlive()) waitForBinderSync(ctx, 1600L);
        if (!isBinderAlive()) return "Shizuku service is not running.";
        if (!hasPermission()) return "Shizuku permission is not granted for Reroute.";
        IShizukuShellBridge service = acquireUserServiceBridge(ctx);
        if (service == null) return "Could not connect to Shizuku UserService.";
        try {
            String res = service.setDefaultInstaller(ctx.getPackageName(), ApkInstallActivity.class.getName(), enable);
            return res == null ? "" : res;
        } catch (android.os.RemoteException dead) {
            boundBridge = null;
            return "Lost connection to Shizuku. Try again after reopening Shizuku.";
        }
    }

    /** Pure-JVM decoder for Android PackageManager / PackageInstaller errors into readable Russian. */
    public static String formatInstallErrorRu(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Android rejected the installation";
        String u = raw.toUpperCase(java.util.Locale.ROOT);
        if (u.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE")
                || u.contains("INCONSISTENT_CERTIFICATES")
                || u.contains("SIGNATURE")) {
            return "Signature conflict. Get the update from the same source as the installed app.";
        }
        if (u.contains("INSTALL_FAILED_VERSION_DOWNGRADE")) {
            return "A newer version of this app is already installed.";
        }
        if (u.contains("INSTALL_FAILED_INSUFFICIENT_STORAGE")) {
            return "Not enough free storage on device.";
        }
        if (u.contains("INSTALL_FAILED_NO_MATCHING_ABIS")) {
            return "This APK is not compatible with your phone's CPU architecture (ABI).";
        }
        if (u.contains("INSTALL_FAILED_OLDER_SDK") || u.contains("INSTALL_FAILED_NEWER_SDK")) {
            return "This APK is not compatible with your Android version.";
        }
        if (u.contains("INSTALL_FAILED_USER_RESTRICTED") || u.contains("INSTALL_FAILED_ABORTED")) {
            return "Installation was cancelled or blocked by system security.";
        }
        if (u.contains("INSTALL_PARSE_FAILED")) {
            return "APK file is corrupted, incomplete, or not a valid package.";
        }
        if (u.contains("INSTALL_FAILED_ALREADY_EXISTS")) {
            return "App is already installed with a conflicting configuration.";
        }
        return raw.trim();
    }

    // A user gesture cannot be queued behind a slow Shizuku bind or replayed after an
    // ambiguous IPC failure. Revalidate *after* binding and send at most one key.
    static int requestGoogleAssist(Context c, java.util.function.BooleanSupplier valid) {
        if (!hasPermission()) return GoogleAssistPanel.UNAVAILABLE;
        IShizukuShellBridge bridge = acquireUserServiceBridge(c);
        if (!valid.getAsBoolean()) return GoogleAssistPanel.CANCELLED;
        try {
            ExecResult result = bridge != null ? bridge.execShell(GoogleAssistPanel.ASSIST_KEY)
                    : execViaRemoteProcessFallback(GoogleAssistPanel.ASSIST_KEY);
            if (result == null) return GoogleAssistPanel.UNCERTAIN;
            if (result.exitCode == GoogleAssistPanel.ROLE_CHANGED) return GoogleAssistPanel.ROLE_CHANGED;
            return result.isSuccess() ? 0 : GoogleAssistPanel.UNCERTAIN;
        } catch (Exception unknown) {
            return GoogleAssistPanel.UNCERTAIN;
        }
    }

    public static ExecResult exec(String command) {
        return exec(null, command);
    }

    public static ExecResult exec(Context context, String command) {
        ExecResult res = new ExecResult();
        if (!isBinderAlive()) {
            res.exitCode = -1;
            res.stderr = "Shizuku server is not connected or not running";
            return res;
        }
        if (!hasPermission()) {
            res.exitCode = -2;
            res.stderr = "No Shizuku permission";
            return res;
        }

        // Primary official channel: Shizuku.bindUserService() AIDL bridge
        IShizukuShellBridge bridge = acquireUserServiceBridge(context);
        if (bridge != null) {
            try {
                ExecResult r = bridge.execShell(command);
                if (r != null) {
                    return r;
                }
            } catch (Throwable t) {
                Log.w(TAG, "UserService exec failed, resetting bridge: " + t.getMessage());
                boundBridge = null;
            }
        }

        // Secondary fallback if legacy Shizuku / pre-UserService server prevents bindUserService
        return execViaRemoteProcessFallback(command);
    }

    private static ExecResult execViaRemoteProcessFallback(String command) {
        ExecResult res = new ExecResult();
        try {
            IShizukuService service = IShizukuService.Stub.asInterface(Shizuku.getBinder());
            if (service == null) {
                res.exitCode = -3;
                res.stderr = "IShizukuService binder is null";
                return res;
            }
            IRemoteProcess process = service.newProcess(new String[]{"sh", "-c", command}, null, null);
            if (process == null) {
                res.exitCode = -4;
                res.stderr = "Failed to create remote Shizuku process";
                return res;
            }

            final StringBuilder outSb = new StringBuilder();
            final StringBuilder errSb = new StringBuilder();

            Thread tOut = new Thread(new Runnable() {
                @Override
                public void run() {
                    try (InputStream is = new ParcelFileDescriptor.AutoCloseInputStream(process.getInputStream());
                         BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            outSb.append(line).append('\n');
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });

            Thread tErr = new Thread(new Runnable() {
                @Override
                public void run() {
                    try (InputStream is = new ParcelFileDescriptor.AutoCloseInputStream(process.getErrorStream());
                         BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            errSb.append(line).append('\n');
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });

            tOut.start();
            tErr.start();

            res.exitCode = process.waitFor();
            tOut.join(3000);
            tErr.join(3000);

            res.stdout = outSb.toString().trim();
            res.stderr = errSb.toString().trim();
            return res;
        } catch (Throwable t) {
            Log.e(TAG, "exec error for [" + command + "]", t);
            res.exitCode = -5;
            res.stderr = t.getMessage();
            return res;
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean configuring =
            new java.util.concurrent.atomic.AtomicBoolean();

    static boolean configuring() { return configuring.get(); }

    static void runAutoConfigure(Context context, SetupPlan plan, AutoConfigCallback callback) {
        final Context app = context.getApplicationContext();
        if (plan == null || plan.size() == 0 || !configuring.compareAndSet(false, true)) {
            postComplete(callback, false, "Check your selection or wait for the previous setup to finish.");
            return;
        }
        EXECUTOR.execute(() -> {
            boolean ok = false;
            String message;
            try {
                if (!app.getSystemService(android.os.UserManager.class).isSystemUser()) {
                    message = "Manage permissions manually for a secondary profile.";
                } else if (!hasPermission()) {
                    message = "Start Shizuku and grant access.";
                } else if (plan.needsSecure(hasSecure(app))) {
                    message = "Enable secure settings or turn on the service manually in Android.";
                } else if (!RestoreScope.save(app, plan)) {
                    message = "Could not save your selection.";
                } else {
                    StringBuilder report = new StringBuilder();
                    int[] failures = {0};
                    plan.run(step -> {
                        String name = L10n.pick(step.ru, step.en);
                        postProgress(callback, name);
                        String problem;
                        try {
                            problem = hasPermission() ? applyStep(app, step, callback)
                                    : "Shizuku unavailable";
                        } catch (RuntimeException error) {
                            problem = "check in Android";
                        }
                        if (problem != null) failures[0]++;
                        if (report.length() > 0) report.append('\n');
                        report.append(problem == null ? "✓ " : "• ").append(name);
                        if (problem != null) report.append(" — ").append(problem);
                    });
                    ok = failures[0] == 0;
                    message = report.toString();
                    if (plan.has(SetupPlan.Step.GESTURES)) {
                        GeminiPowerService.setPrefEnabled(app, PREF_SHIZUKU_AUTOCONFIG_DONE,
                                hasSecure(app) && GestureSetupCheck.read(app).ready() && ok);
                    }
                }
            } catch (RuntimeException failed) {
                message = "Check permissions in Android.";
            } finally {
                configuring.set(false);
            }
            postComplete(callback, ok, message);
        });
    }

    private static boolean hasSecure(Context app) {
        return app.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;
    }

    // Only the requested action is performed. A failed prerequisite never grants another right.
    private static String applyStep(Context app, SetupPlan.Step step, AutoConfigCallback cb) {
        String pkg = app.getPackageName();
        String denied = "not confirmed by Android, check manually";
        switch (step) {
            case SECURE:
                if (!hasSecure(app)) exec(app, "pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS");
                return hasSecure(app) ? null : denied;
            case NOTIFY:
                if (android.os.Build.VERSION.SDK_INT >= 33)
                    exec(app, "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS");
                else exec(app, "cmd appops set " + pkg + " POST_NOTIFICATION allow");
                return app.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled() ? null : denied;
            case WRITE:
                exec(app, "cmd appops set " + pkg + " WRITE_SETTINGS allow");
                return Settings.System.canWrite(app) ? null : denied;
            case OVERLAY:
                exec(app, "cmd appops set " + pkg + " SYSTEM_ALERT_WINDOW allow");
                return OverlayPermission.granted(app) ? null : denied;
            case BATTERY:
                exec(app, "dumpsys deviceidle whitelist +" + pkg);
                return app.getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(pkg) ? null : denied;
            case GESTURES:
                if (!hasSecure(app)) return "enable in Accessibility";
                return verifyGestureSetup(app, cb);
            case POWER:
                String cmd = OemDriverRegistry.getActiveDriver(app).buildShizukuPowerKeyCommands();
                if (cmd == null || cmd.trim().isEmpty()) return "not supported";
                if (!exec(app, cmd).isSuccess()) return denied;
                return Settings.Global.getInt(app.getContentResolver(), "power_button_long_press", -1) == 5
                        ? null : denied;
            case GOOGLE:
                if (ChatGptPowerSession.isChatGptService(app))
                    return "kept the ChatGPT service";
                String google = "com.google.android.googlequicksearchbox";
                try { app.getPackageManager().getApplicationInfo(google, 0); }
                catch (PackageManager.NameNotFoundException missing) {
                    return "Google is not installed";
                }
                String vis = google + "/com.google.android.voiceinteraction.GsaVoiceInteractionService";
                String rec = google + "/com.google.android.voicesearch.serviceapi.GoogleRecognitionService";
                int user = 0; // Setup above is restricted to the Android system user.
                if (!exec(app, "cmd role add-role-holder --user " + user + " android.app.role.ASSISTANT " + google).isSuccess()
                        || !exec(app, "settings --user " + user + " put secure assistant " + vis).isSuccess()
                        || !exec(app, "settings --user " + user + " put secure voice_interaction_service " + vis).isSuccess()
                        || !exec(app, "settings --user " + user + " put secure voice_recognition_service " + rec).isSuccess())
                    return denied;
                return VoiceAssistInvoker.isGoogleVoiceInteractionActive(app) ? null : denied;
            default: throw new IllegalArgumentException("Invalid action");
        }
    }

    private static String verifyGestureSetup(Context app, AutoConfigCallback cb) {
        GestureSetupCheck.Trial check = GestureSetupCheck.startAuto(app);
        try {
            addServiceDuringSetup(app);
            postProgress(cb, "Checking the service connection for 8 seconds…");
            long start = android.os.SystemClock.elapsedRealtime();
            for (;;) {
                GestureSetupCheck.State sample = GestureSetupCheck.read(app);
                long now = android.os.SystemClock.elapsedRealtime();
                check.observe(sample, now);
                if (sample.ready() && check.stable(now)) return null;
                if (now - start >= 12_000L) return GestureSetupCheck.hint(check.result(sample));
                try { Thread.sleep(250L); } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    return "check interrupted";
                }
            }
        } finally { GestureSetupCheck.endAuto(); }
    }

    private static void postProgress(final AutoConfigCallback callback, final String message) {
        mainHandler().post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) {
                    callback.onProgress(message);
                }
            }
        });
    }

    private static void postComplete(final AutoConfigCallback callback, final boolean ok, final String message) {
        mainHandler().post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) {
                    callback.onComplete(ok, message);
                }
            }
        });
    }
}
