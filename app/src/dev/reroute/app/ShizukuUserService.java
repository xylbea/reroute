package dev.reroute.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.ParcelFileDescriptor;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.lsposed.hiddenapibypass.HiddenApiBypass;

/**
 * Privileged Shizuku UserService running in shell (UID 2000) process space.
 * Bound cleanly via Shizuku.bindUserService() instead of deprecated IShizukuService.newProcess().
 */
public class ShizukuUserService extends IShizukuShellBridge.Stub {

    public ShizukuUserService() {
    }

    public ShizukuUserService(Context context) {
    }

    @Override
    public ShizukuHelper.ExecResult execShell(String command) throws RemoteException {
        ShizukuHelper.ExecResult res = new ShizukuHelper.ExecResult();
        if (command == null || command.trim().isEmpty()) {
            res.exitCode = -1;
            res.stderr = "Empty shell command";
            return res;
        }
        Process proc = null;
        try {
            proc = new ProcessBuilder("sh", "-c", command).start();
            final StringBuilder outSb = new StringBuilder();
            final StringBuilder errSb = new StringBuilder();
            final Process pRef = proc;

            Thread tOut = new Thread(new Runnable() {
                @Override
                public void run() {
                    try (BufferedReader r = new BufferedReader(
                            new InputStreamReader(pRef.getInputStream(), StandardCharsets.UTF_8))) {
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
                    try (BufferedReader r = new BufferedReader(
                            new InputStreamReader(pRef.getErrorStream(), StandardCharsets.UTF_8))) {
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

            boolean finished = proc.waitFor(12, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                res.exitCode = -10;
                res.stderr = "Timeout executing shell command";
            } else {
                res.exitCode = proc.exitValue();
            }
            tOut.join(2500);
            tErr.join(2500);
            res.stdout = outSb.toString().trim();
            res.stderr = errSb.toString().trim();
            return res;
        } catch (Throwable t) {
            res.exitCode = -5;
            res.stderr = t.getClass().getSimpleName() + ": " + t.getMessage();
            return res;
        } finally {
            if (proc != null) {
                try {
                    proc.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Use only private, already confirmed descriptors. No URI, filename or shell text from the sender. */
    @Override public String installApk(ParcelFileDescriptor file) {
        return installSet(new ParcelFileDescriptor[]{file});
    }

    @Override public String installSet(ParcelFileDescriptor[] files) {
        if (files == null) return "No APK files provided.";
        String session = null;
        try {
            if (files.length == 0 || files.length > InstallerArchive.MAX_PARTS) return "Invalid APK bundle.";
            long total = 0;
            for (ParcelFileDescriptor file : files) {
                if (file == null || file.getStatSize() <= 0 || file.getStatSize() > InstallerArchive.MAX_BYTES - total)
                    return "Invalid APK file size.";
                total += file.getStatSize();
            }
            if (files.length == 1) {
                installSingleWithAttribution(files[0], total);
            } else {
                String created = createSessionWithAttribution(total);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[([0-9]+)\\]").matcher(created);
                if (!m.find()) return "Android did not return a session ID.";
                session = m.group(1);
                for (int i=0; i<files.length; i++) {
                    runInstall(files[i], "install-write", "-S", Long.toString(files[i].getStatSize()),
                            session, "part" + i + ".apk", "-");
                }
                runInstall(null, "install-commit", session);
                session = null;
            }
            return "";
        } catch (Exception e) {
            return e.getMessage() == null ? "Could not install package." : e.getMessage();
        } finally {
            if (session != null) try { runInstall(null, "install-abandon", session); } catch (Exception ignored) {}
            for (ParcelFileDescriptor fd : files) if (fd != null) try { fd.close(); } catch (Exception ignored) {}
        }
    }

    private static void installSingleWithAttribution(ParcelFileDescriptor file, long total) throws Exception {
        // Retain dev.reroute.app installer ownership on Android 14+ when ROM allows -i; fall back cleanly if rejected.
        String[][] variants = Build.VERSION.SDK_INT >= 34
                ? new String[][]{
                        {"install", "--user", "current", "-r", "--bypass-low-target-sdk-block", "-i", "dev.reroute.app", "-S", Long.toString(total)},
                        {"install", "--user", "current", "-r", "-i", "dev.reroute.app", "-S", Long.toString(total)},
                        {"install", "--user", "current", "-r", "--bypass-low-target-sdk-block", "-S", Long.toString(total)},
                        {"install", "--user", "current", "-r", "-S", Long.toString(total)}
                }
                : new String[][]{
                        {"install", "--user", "current", "-r", "-i", "dev.reroute.app", "-S", Long.toString(total)},
                        {"install", "--user", "current", "-r", "-S", Long.toString(total)}
                };
        Exception last = null;
        for (int i = 0; i < variants.length; i++) {
            boolean isLast = (i == variants.length - 1);
            ParcelFileDescriptor fdToUse = isLast ? file : file.dup();
            try {
                runInstall(fdToUse, variants[i]);
                return;
            } catch (Exception ex) {
                last = ex;
                String msg = ex.getMessage() == null ? "" : ex.getMessage();
                if ((msg.contains("INSTALL_FAILED_") && !msg.contains("INSTALL_FAILED_DEPRECATED_SDK_VERSION"))
                        || msg.contains("INSTALL_PARSE_FAILED")) {
                    throw ex;
                }
            } finally {
                if (!isLast) try { fdToUse.close(); } catch (Exception ignored) {}
            }
        }
        if (last != null) throw last;
    }

    private static String createSessionWithAttribution(long total) throws Exception {
        String[][] variants = Build.VERSION.SDK_INT >= 34
                ? new String[][]{
                        {"install-create", "--user", "current", "-r", "--bypass-low-target-sdk-block", "-i", "dev.reroute.app", "-S", Long.toString(total)},
                        {"install-create", "--user", "current", "-r", "-i", "dev.reroute.app", "-S", Long.toString(total)},
                        {"install-create", "--user", "current", "-r", "-S", Long.toString(total)}
                }
                : new String[][]{
                        {"install-create", "--user", "current", "-r", "-i", "dev.reroute.app", "-S", Long.toString(total)},
                        {"install-create", "--user", "current", "-r", "-S", Long.toString(total)}
                };
        Exception last = null;
        for (String[] args : variants) {
            try {
                return runInstall(null, args);
            } catch (Exception ex) {
                last = ex;
            }
        }
        throw last;
    }

    /**
     * Locks or releases Reroute Installer as the default APK handler via Android's IPackageManager
     * PreferredActivity API (executed in UID 2000 shell context with SET_PREFERRED_APPLICATIONS).
     * Returns "" on success, or a diagnostic message on error.
     */
    @Override
    public String setDefaultInstaller(String packageName, String activityClass, boolean enable) {
        if (packageName == null || packageName.trim().isEmpty()
                || activityClass == null || activityClass.trim().isEmpty()) {
            return "Invalid installer component.";
        }
        try {
            try { HiddenApiBypass.addHiddenApiExemptions(""); } catch (Throwable ignored) {}
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder binder = (IBinder) sm.getMethod("getService", String.class).invoke(null, "package");
            if (binder == null) return "Could not reach PackageManager service.";
            Class<?> stub = Class.forName("android.content.pm.IPackageManager$Stub");
            Object ipm = stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
            if (ipm == null) return "Could not bind IPackageManager.";

            int userId = android.os.Process.myUid() / 100000;
            ComponentName target = new ComponentName(packageName, activityClass);

            clearPreferredForPackage(ipm, packageName, userId);
            if (!enable) {
                return "";
            }

            int registered = 0;
            // 1. Standard APK VIEW & INSTALL_PACKAGE intents (MIME type application/vnd.android.package-archive)
            String apkMime = "application/vnd.android.package-archive";
            String[] mimeActions = {Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE};
            for (String action : mimeActions) {
                Intent probe = new Intent(action);
                probe.addCategory(Intent.CATEGORY_DEFAULT);
                probe.setDataAndType(Uri.parse("content://storage/emulated/0/probe.apk"), apkMime);
                List<ResolveInfo> list = queryActivitiesCompat(ipm, probe, apkMime, userId);
                ComponentName[] set = collectAndClearCompetitors(ipm, list, packageName, target, userId);
                if (set != null) {
                    IntentFilter filter = new IntentFilter();
                    filter.addAction(action);
                    filter.addCategory(Intent.CATEGORY_DEFAULT);
                    filter.addDataType(apkMime);
                    int match = IntentFilter.MATCH_CATEGORY_TYPE | IntentFilter.MATCH_ADJUSTMENT_NORMAL;
                    addPreferredCompat(ipm, filter, match, set, target, userId);
                    registered++;
                }
            }

            // 2. Split bundle MIME types (xapk / apks / apkm) — priority=0 even on OriginOS!
            String[] bundleMimes = {
                    "application/x-xapk",
                    "application/x-apks",
                    "application/vnd.apkm",
                    "application/vnd.android.package-archive-set"
            };
            for (String mime : bundleMimes) {
                Intent probe = new Intent(Intent.ACTION_VIEW);
                probe.addCategory(Intent.CATEGORY_DEFAULT);
                probe.setDataAndType(Uri.parse("content://storage/emulated/0/probe.xapk"), mime);
                List<ResolveInfo> list = queryActivitiesCompat(ipm, probe, mime, userId);
                ComponentName[] set = collectAndClearCompetitors(ipm, list, packageName, target, userId);
                if (set != null) {
                    IntentFilter filter = new IntentFilter();
                    filter.addAction(Intent.ACTION_VIEW);
                    filter.addCategory(Intent.CATEGORY_DEFAULT);
                    filter.addDataType(mime);
                    int match = IntentFilter.MATCH_CATEGORY_TYPE | IntentFilter.MATCH_ADJUSTMENT_NORMAL;
                    addPreferredCompat(ipm, filter, match, set, target, userId);
                    registered++;
                }
            }

            // 3. Scheme-only ACTION_INSTALL_PACKAGE (content & file without explicit MIME type)
            for (String scheme : new String[]{"content", "file"}) {
                Intent probe = new Intent(Intent.ACTION_INSTALL_PACKAGE);
                probe.addCategory(Intent.CATEGORY_DEFAULT);
                probe.setData(Uri.parse(scheme + "://storage/emulated/0/probe.apk"));
                List<ResolveInfo> list = queryActivitiesCompat(ipm, probe, null, userId);
                ComponentName[] set = collectAndClearCompetitors(ipm, list, packageName, target, userId);
                if (set != null) {
                    IntentFilter filter = new IntentFilter();
                    filter.addAction(Intent.ACTION_INSTALL_PACKAGE);
                    filter.addCategory(Intent.CATEGORY_DEFAULT);
                    filter.addDataScheme(scheme);
                    int match = IntentFilter.MATCH_CATEGORY_SCHEME | IntentFilter.MATCH_ADJUSTMENT_NORMAL;
                    addPreferredCompat(ipm, filter, match, set, target, userId);
                    registered++;
                }
            }

            // 4. Verify live resolution through PackageManager (both APK and XAPK)
            Intent verify = new Intent(Intent.ACTION_VIEW);
            verify.addCategory(Intent.CATEGORY_DEFAULT);
            verify.setDataAndType(Uri.parse("content://storage/emulated/0/probe.apk"), apkMime);
            ResolveInfo resolved = resolveActivityCompat(ipm, verify, apkMime, userId);
            String resolvedPkg = resolved != null && resolved.activityInfo != null
                    ? resolved.activityInfo.packageName : "";
            if (packageName.equals(resolvedPkg)) {
                return "";
            }
            if (resolved != null && resolved.priority > 0) {
                Intent verifyXapk = new Intent(Intent.ACTION_VIEW);
                verifyXapk.addCategory(Intent.CATEGORY_DEFAULT);
                verifyXapk.setDataAndType(Uri.parse("content://storage/emulated/0/probe.xapk"), "application/x-xapk");
                ResolveInfo rx = resolveActivityCompat(ipm, verifyXapk, "application/x-xapk", userId);
                boolean xapkLocked = rx != null && rx.activityInfo != null
                        && packageName.equals(rx.activityInfo.packageName);
                return xapkLocked ? "OEM_PRIORITY_LOCKED_BUNDLES_OK:" + resolvedPkg
                        : "OEM_PRIORITY_LOCKED:" + resolvedPkg;
            }
            return "REGISTERED_" + registered + "_BUT_RESOLVED:" + resolvedPkg;
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            String msg = cause.getMessage();
            return cause.getClass().getSimpleName() + (msg != null && !msg.isEmpty() ? ": " + msg : "");
        }
    }

    private static void clearPreferredForPackage(Object ipm, String pkg, int userId) {
        try {
            Method m = ipm.getClass().getMethod("clearPackagePreferredActivities", String.class);
            m.invoke(ipm, pkg);
        } catch (Throwable ignored) {}
        try {
            Method m = ipm.getClass().getMethod("clearPackagePersistentPreferredActivities", String.class, int.class);
            m.invoke(ipm, pkg, userId);
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static List<ResolveInfo> queryActivitiesCompat(Object ipm, Intent intent, String resolvedType, int userId)
            throws Exception {
        Object slice;
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                Method m = ipm.getClass().getMethod("queryIntentActivities",
                        Intent.class, String.class, long.class, int.class);
                slice = m.invoke(ipm, intent, resolvedType, (long) PackageManager.MATCH_DEFAULT_ONLY, userId);
            } catch (NoSuchMethodException fallback) {
                Method m = ipm.getClass().getMethod("queryIntentActivities",
                        Intent.class, String.class, int.class, int.class);
                slice = m.invoke(ipm, intent, resolvedType, PackageManager.MATCH_DEFAULT_ONLY, userId);
            }
        } else {
            Method m = ipm.getClass().getMethod("queryIntentActivities",
                    Intent.class, String.class, int.class, int.class);
            slice = m.invoke(ipm, intent, resolvedType, PackageManager.MATCH_DEFAULT_ONLY, userId);
        }
        if (slice == null) return new ArrayList<>();
        Method getList = slice.getClass().getMethod("getList");
        Object raw = getList.invoke(slice);
        return raw instanceof List ? (List<ResolveInfo>) raw : new ArrayList<>();
    }

    private static ResolveInfo resolveActivityCompat(Object ipm, Intent intent, String resolvedType, int userId) {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    Method m = ipm.getClass().getMethod("resolveIntent",
                            Intent.class, String.class, long.class, int.class);
                    return (ResolveInfo) m.invoke(ipm, intent, resolvedType, (long) PackageManager.MATCH_DEFAULT_ONLY, userId);
                } catch (NoSuchMethodException fallback) {
                    Method m = ipm.getClass().getMethod("resolveIntent",
                            Intent.class, String.class, int.class, int.class);
                    return (ResolveInfo) m.invoke(ipm, intent, resolvedType, PackageManager.MATCH_DEFAULT_ONLY, userId);
                }
            }
            Method m = ipm.getClass().getMethod("resolveIntent",
                    Intent.class, String.class, int.class, int.class);
            return (ResolveInfo) m.invoke(ipm, intent, resolvedType, PackageManager.MATCH_DEFAULT_ONLY, userId);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ComponentName[] collectAndClearCompetitors(
            Object ipm, List<ResolveInfo> list, String ownPackage, ComponentName target, int userId) {
        if (list == null || list.isEmpty()) return null;
        Set<ComponentName> names = new LinkedHashSet<>();
        boolean foundTarget = false;
        for (ResolveInfo ri : list) {
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            String cls = ri.activityInfo.name;
            if (pkg == null || cls == null) continue;
            if (!ownPackage.equals(pkg) && !"android".equals(pkg)) {
                clearPreferredForPackage(ipm, pkg, userId);
            }
            ComponentName cn = new ComponentName(pkg, cls);
            if (target.equals(cn)) foundTarget = true;
            names.add(cn);
        }
        if (!foundTarget) names.add(target);
        return names.toArray(new ComponentName[0]);
    }

    private static void addPreferredCompat(
            Object ipm, IntentFilter filter, int match, ComponentName[] set, ComponentName target, int userId)
            throws Exception {
        boolean invoked = false;
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                Method m = ipm.getClass().getMethod("addPreferredActivity",
                        IntentFilter.class, int.class, ComponentName[].class, ComponentName.class, int.class, boolean.class);
                m.invoke(ipm, filter, match, set, target, userId, true);
                invoked = true;
            } catch (NoSuchMethodException ignored) {}
        }
        if (!invoked) {
            try {
                Method m = ipm.getClass().getMethod("replacePreferredActivity",
                        IntentFilter.class, int.class, ComponentName[].class, ComponentName.class, int.class);
                m.invoke(ipm, filter, match, set, target, userId);
                invoked = true;
            } catch (NoSuchMethodException ignored) {}
        }
        if (!invoked) {
            Method m = ipm.getClass().getMethod("addPreferredActivity",
                    IntentFilter.class, int.class, ComponentName[].class, ComponentName.class, int.class);
            m.invoke(ipm, filter, match, set, target, userId);
        }
        // Also try persistent preferred activity if running with elevated UID (harmless SecurityException under UID 2000).
        try {
            Method m = ipm.getClass().getMethod("addPersistentPreferredActivity",
                    IntentFilter.class, ComponentName.class, int.class);
            m.invoke(ipm, filter, target, userId);
        } catch (Throwable ignored) {}
    }

    private static String runInstall(ParcelFileDescriptor file, String... args) throws Exception {
        java.util.List<String> command = new java.util.ArrayList<>();
        command.add("/system/bin/cmd");
        command.add("package");
        java.util.Collections.addAll(command, args);
        Process child = new ProcessBuilder(command).redirectErrorStream(true).start();
        try {
            StringBuffer output = new StringBuffer();
            Thread drain = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line; (line = r.readLine()) != null;) {
                        if (output.length() < 4096) output.append(line).append('\n');
                    }
                } catch (Exception ignored) {}
            });
            drain.start();
            long expected = file == null ? 0 : file.getStatSize();
            java.util.concurrent.FutureTask<Long> sender = new java.util.concurrent.FutureTask<>(() -> {
                long written = 0;
                try (OutputStream out = child.getOutputStream()) {
                    if (file != null) try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(file)) {
                        byte[] bytes = new byte[131072];
                        for (int n; (n = in.read(bytes)) != -1;) {
                            out.write(bytes, 0, n);
                            written += n;
                        }
                    }
                }
                return written;
            });
            new Thread(sender, "Reroute InstallerStream").start();
            if (!child.waitFor(150, TimeUnit.SECONDS)) throw new java.io.IOException("Installation timed out. Check the app drawer to verify.");
            drain.join(2000L);
            String result = output.toString().trim();
            if (child.exitValue() != 0 || !result.contains("Success") || result.contains("Failure [")) {
                throw new java.io.IOException(result.isEmpty() ? "Android rejected the installation." : result);
            }
            if (sender.get(3, TimeUnit.SECONDS) != expected) throw new java.io.IOException("Incomplete package transfer.");
            return result;
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }

    private final Object watcherLock = new Object();
    private volatile boolean watcherEnabled = false;
    private volatile IBinder watcherCallback = null;
    private volatile Process watcherProc = null;
    private Thread watcherThread = null;

    @Override
    public boolean sendBackKey() {
        Process p = null;
        try {
            p = new ProcessBuilder("/system/bin/input", "keyevent", "4").start();
            if (!p.waitFor(2500, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Throwable t) {
            return false;
        } finally {
            if (p != null) {
                try { p.destroy(); } catch (Throwable ignored) {}
            }
        }
    }

    private void stopWatcherLocked() {
        watcherEnabled = false;
        watcherCallback = null;
        Process p = watcherProc;
        watcherProc = null;
        if (p != null) {
            try { p.destroyForcibly(); } catch (Throwable ignored) {}
        }
        Thread t = watcherThread;
        watcherThread = null;
        if (t != null) {
            t.interrupt();
        }
    }

    @Override
    public String setCopilotWatcher(boolean enabled, IBinder callback) {
        synchronized (watcherLock) {
            if (!enabled || callback == null) {
                stopWatcherLocked();
                return "stopped";
            }
            if (watcherEnabled && watcherCallback == callback && watcherThread != null && watcherThread.isAlive()) {
                return "already_running";
            }
            stopWatcherLocked();
            watcherEnabled = true;
            watcherCallback = callback;
            Thread t = new Thread(() -> {
                long lastHitMs = 0L;
                while (watcherEnabled) {
                    IBinder cb = watcherCallback;
                    if (cb == null || !cb.pingBinder()) {
                        break;
                    }
                    Process p = null;
                    try {
                        long startMs = android.os.SystemClock.elapsedRealtime();
                        p = new ProcessBuilder("/system/bin/logcat", "-b", "events", "-v", "brief", "-T", "1")
                                .redirectErrorStream(true).start();
                        watcherProc = p;
                        try (BufferedReader r = new BufferedReader(
                                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                            String line;
                            while (watcherEnabled && (line = r.readLine()) != null) {
                                if (!line.contains("CopilotPanelWindow")) continue;
                                if (!line.contains("Focus entering")) continue;
                                long now = android.os.SystemClock.elapsedRealtime();
                                if (now - startMs < 400L) continue;
                                if (now - lastHitMs < 1200L) continue;
                                IBinder cur = watcherCallback;
                                if (cur == null || !cur.pingBinder()) {
                                    watcherEnabled = false;
                                    break;
                                }
                                lastHitMs = now;
                                android.os.Parcel d = android.os.Parcel.obtain();
                                try {
                                    d.writeInterfaceToken("dev.reroute.app.ICopilotCallback");
                                    d.writeString(line);
                                    cur.transact(IBinder.FIRST_CALL_TRANSACTION, d, null, IBinder.FLAG_ONEWAY);
                                } catch (android.os.RemoteException dead) {
                                    watcherEnabled = false;
                                    break;
                                } finally {
                                    d.recycle();
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        if (p != null) {
                            try { p.destroyForcibly(); } catch (Throwable ignored) {}
                        }
                        if (watcherProc == p) watcherProc = null;
                    }
                    if (!watcherEnabled) break;
                    try { Thread.sleep(1000L); } catch (InterruptedException ie) { break; }
                }
                synchronized (watcherLock) {
                    if (watcherThread == Thread.currentThread()) {
                        watcherEnabled = false;
                        watcherCallback = null;
                        watcherThread = null;
                    }
                }
            }, "Reroute-CopilotWatcher");
            t.setDaemon(true);
            watcherThread = t;
            t.start();
            return "started";
        }
    }

    @Override public void destroy() {
        synchronized (watcherLock) {
            stopWatcherLocked();
        }
        System.exit(0);
    }
}
