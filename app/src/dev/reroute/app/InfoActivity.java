package dev.reroute.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.ProgressDialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import dev.reroute.app.drivers.OemDriverRegistry;
import dev.reroute.app.drivers.profile.EffectiveDriverConfig;
import dev.reroute.app.drivers.profile.RemoteProfileManager;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import rikka.shizuku.Shizuku;

public class InfoActivity extends Activity {

    private float dp;

    // Cinematic Video Backdrop & Header Controls
    private CinematicVideoBgView videoBgView;
    private EliteUiComponents.MonochromeIconWell btnVideoToggle;

    // Header & Stage Views
    private static final String EXTRA_INITIAL_TAB = "extra_initial_tab";
    private static final String EXTRA_LAB_SCROLL_Y = "extra_lab_scroll_y";
    private static final String EXTRA_LAB_STYLE_OPEN = "extra_lab_style_open";
    private static final String EXTRA_SYS_SCROLL_Y = "extra_sys_scroll_y";
    private ScrollView labScrollView;
    private View labStyleContent;
    private ScrollView systemScrollView;
    public static final String EXTRA_OPEN_UPDATE_DIALOG = "extra_open_update_dialog";
    private static final int REQ_LOCATION_AGPS = 4091;
    private static final int REQ_POST_NOTIFICATIONS = 4092;
    private boolean openUpdateDialogOnResult = false;
    private LinearLayout topBar;
    private FrameLayout stageContainer;
    private View tabCockpitView;
    private View tabGesturesView;
    private View tabLabView;
    private View tabSystemView;
    private TextView tvSysRomDriver;
    private TextView tvProfileRowSub;
    private final OemDriverRegistry.ConfigUpdateListener uiProfileListener =
            new OemDriverRegistry.ConfigUpdateListener() {
                @Override
                public void onProfileConfigUpdated(final EffectiveDriverConfig newConfig) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            refreshDriverProfileBadges();
                        }
                    });
                }
            };
    private EliteUiComponents.SegmentedDockView bottomDock;

    // Master 1-Click Switch UI (Top of Cockpit, synced with MasterToggleTileService)
    private View masterStatusDot;
    private TextView tvMasterTitle;
    private TextView tvMasterSub;
    private EliteUiComponents.PrecisionSwitchView masterSwitch;

    // Lab Mini-Dashboard Live Telemetry & Blacklist Subtitle
    private TextView tvLabBatVal;
    private TextView tvLabRamVal;
    private TextView tvLabHzVal;
    private TextView tvBlacklistSub;
    private TextView tvPrivateDnsCur;
    private EliteUiComponents.SegmentedChoiceView dnsPresetBar;
    private TextView tvBatteryOptSub;
    private TextView tvKeepAliveShieldSub;
    private EliteUiComponents.PrecisionSwitchView swKeepAliveShield;

    // Live Back Tap Calibrator UI
    private View backTapPulseFill;
    private TextView tvBackTapPulseStatus;
    private TextView tvPowerCtsDiagStatus;
    private final BackTapDetector.TapPulseListener backTapPulseListener = new BackTapDetector.TapPulseListener() {
        @Override
        public void onTapPulse(final float strengthRatio, final String statusText, final boolean accepted) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (backTapPulseFill != null && backTapPulseFill.getParent() instanceof View) {
                        View parent = (View) backTapPulseFill.getParent();
                        int maxW = Math.max(1, parent.getWidth());
                        int targetW = Math.max(dpInt(4), Math.round(maxW * Math.max(0f, Math.min(1f, strengthRatio))));
                        ViewGroup.LayoutParams lp = backTapPulseFill.getLayoutParams();
                        lp.width = targetW;
                        backTapPulseFill.setLayoutParams(lp);
                        GradientDrawable gd = new GradientDrawable();
                        gd.setCornerRadius(dpInt(99));
                        gd.setColor(accepted ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_ACCENT);
                        backTapPulseFill.setBackground(gd);
                    }
                    if (tvBackTapPulseStatus != null && statusText != null) {
                        tvBackTapPulseStatus.setText(statusText);
                        tvBackTapPulseStatus.setTextColor(accepted
                                ? EliteUiComponents.COL_LED_GREEN
                                : EliteUiComponents.COL_PLATINUM);
                    }
                }
            });
        }
    };

    // Live Telemetry Controls
    private View headerStatusDot;
    private TextView headerStatusText;
    private TextView headerTitle;
    private static final String[] MODERN_TITLES = BuildFlavor.IS_LITE
            ? new String[]{"Reroute Lite", "Gestures", "Utilities", "System"}
            : new String[]{"Reroute", "Gestures", "Tools", "System"};
    private ModernShellRenderer.HomeRefs home;
    private TextView powerActionSub;
    private EliteUiComponents.PrecisionSwitchView autoPowerSwitch;
    private TextView interceptionSub;
    private final java.util.Map<String, TextView> gestureActions = new java.util.HashMap<>();
    private EliteUiComponents.TactileTriggerDialView triggerDial;
    private TextView tvCockpitHeadline;
    private TextView tvCockpitSubline;
    private View metricBridgeDot;
    private TextView tvMetricBridge;
    private TextView tvMetricSessions;

    private View shizukuDot;
    private TextView tvShizukuState;
    private View secureDot;
    private TextView tvSecureState;
    private LinearLayout shizukuActionSlot;
    private TextView tvDebloatSub;
    private TextView tvCockpitGuideTitle;
    private TextView tvCockpitGuideSub;
    private TextView tvSystemGuideSub;

    // AI Eraser Pro Studio Card UI & Modern Bento Refs
    private boolean modernShellActive = true;
    private TextView tvEraserBadge;
    private TextView tvEraserStatusSub;
    private TextView tvStyleSheetSub;

    // Auto-Update UI Controls & Readiness / Top Obsidian Banner
    private LinearLayout obsidianBanner;
    private View obsidianBannerDot;
    private TextView obsidianBannerText;
    private Runnable obsidianHideRunnable;
    private TextView tvHeroReadinessPill;
    private View heroReadinessDot;
    private View cockpitUpdateBanner;
    private TextView tvCockpitUpdateText;
    private View gestureServiceBanner;
    private View overlayPermissionBanner;
    private TextView gestureServiceHint;
    private static final java.util.concurrent.ExecutorService UI_BG_EXEC =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private WalletRecovery.State cachedWalletState = WalletRecovery.State.NOT_APPLICABLE;
    private long lastWalletCheck;
    private TextView tvWalletWarning;
    private volatile boolean walletCheckInFlight = false;
    private volatile boolean labSnapshotInFlight = false;
    private TextView tvUpdateTitle;
    private static final String OTA_EDITION = BuildFlavor.IS_FDROID ? "F-Droid" : (BuildFlavor.IS_LITE ? "Lite" : "Full");
    private TextView tvUpdateSub;
    private EliteUiComponents.PrecisionSwitchView autoUpdatesSwitch;
    private StudioNewsSheet.Entry newsEntry;
    private TextView tvNotifStateSub;
    private AppUpdateManager.UpdateInfo latestUpdateInfo;
    private Dialog activeUpdateDialog;
    private final Handler binderRetryHandler = new Handler(Looper.getMainLooper());

    private int currentTab = 0;

    private final Runnable serviceStateCallback = new Runnable() {
        @Override
        public void run() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed()) {
                        updateStatusIndicators();
                        SetupGuideDialog.refreshIfShowing();
                    }
                }
            });
        }
    };

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = new Shizuku.OnBinderReceivedListener() {
        @Override
        public void onBinderReceived() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    updateStatusIndicators();
                    SetupGuideDialog.refreshIfShowing();
                }
            });
        }
    };

    private final Shizuku.OnBinderDeadListener binderDeadListener = new Shizuku.OnBinderDeadListener() {
        @Override
        public void onBinderDead() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed()) {
                        updateStatusIndicators();
                        SetupGuideDialog.refreshIfShowing();
                    }
                }
            });
        }
    };

    private final Shizuku.OnRequestPermissionResultListener requestPermissionResultListener = new Shizuku.OnRequestPermissionResultListener() {
        @Override
        public void onRequestPermissionResult(final int requestCode, final int grantResult) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    updateStatusIndicators();
                    SetupGuideDialog.refreshIfShowing();
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureEdgeToEdgeWindow();
        OemDriverRegistry.ensureInitialized(this);
        OemDriverRegistry.addConfigUpdateListener(uiProfileListener);
        TriggerActivity.ensureSystemSettingsIfPermitted(this);

        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(requestPermissionResultListener);
            ShizukuHelper.requestBinderAsync(this);
        ShizukuHelper.ensureCopilotWatcherAsync(this);
        } catch (Throwable ignored) {
        }

        L10n.init(this);
        dp = getResources().getDisplayMetrics().density;
        AppTypography.warmUp(this);

        int savedGlass = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_GLASS_PRESET, EliteUiComponents.GLASS_BALANCED);
        int resolvedStyle = UiShellTheme.resolveEffectiveStyle(this);
        modernShellActive = (resolvedStyle != UiShellTheme.RESOLVED_CLASSIC);
        EliteUiComponents.applyShellTheme(resolvedStyle, savedGlass);

        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(EliteUiComponents.COL_BG);

        // 0. Spatial Titanium & Optical Obsidian Live Backdrop (AGSL Liquid Titanium default; matte saver toggled from header/Lab)
        videoBgView = new CinematicVideoBgView(this);
        int bgTheme = getSavedBgTheme();
        videoBgView.setBackgroundTheme(bgTheme);
        boolean gyroOn = GeminiPowerService.isPrefEnabled(this, GeminiPowerService.PREF_GYRO_PARALLAX_V391, true);
        videoBgView.setGyroParallaxEnabled(gyroOn);
        boolean masterOnInit = GeminiPowerService.isMasterEnabled(this);
        boolean liveBgEnabled = masterOnInit && bgTheme != CinematicVideoBgView.THEME_STUDIO_MATTE;
        videoBgView.setLiveVideoEnabled(liveBgEnabled);
        videoBgView.setActiveEnergy(masterOnInit);
        shell.addView(videoBgView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        LinearLayout mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);
        shell.addView(mainColumn, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // 1. Fixed Architectural Top Header Bar
        topBar = buildTopHeaderBar();
        mainColumn.addView(topBar);

        // 2. Central Viewport Stage (4 clean screens: Cockpit / Gestures / Pro Lab / System)
        stageContainer = new FrameLayout(this);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        );
        stageContainer.setLayoutParams(stageLp);
        mainColumn.addView(stageContainer);

        int initialTab = getIntent() != null ? getIntent().getIntExtra(EXTRA_INITIAL_TAB, 0) : 0;
        if (initialTab < 0 || initialTab > 3) initialTab = 0;
        currentTab = initialTab;
        ensureTabBuilt(initialTab);
        if (headerTitle != null) headerTitle.setText(MODERN_TITLES[initialTab]);
        newsEntry.setHome(initialTab == 0);

        // 3. Smooth Bottom Gradient Floor Scrim + Weightless Floating Glass 4-Segment Dock
        View bottomScrim = new View(this);
        int bgRgb = EliteUiComponents.COL_BG & 0x00FFFFFF;
        GradientDrawable bScrimGd = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                modernShellActive
                        ? new int[]{0xF4000000 | bgRgb, 0xCC000000 | bgRgb, 0x56000000 | bgRgb, 0x00000000 | bgRgb}
                        : new int[]{0xF2080A0F, 0xD8080A0F, 0x70080A0F, 0x00080A0F}
        );
        bottomScrim.setBackground(bScrimGd);
        bottomScrim.setClickable(false);
        final FrameLayout.LayoutParams bScrimLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dpInt(modernShellActive ? 128 : 114),
                Gravity.BOTTOM
        );
        shell.addView(bottomScrim, bScrimLp);

        bottomDock = new EliteUiComponents.SegmentedDockView(this);
        bottomDock.setContentDescription("dock_navigation");
        final FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dpInt(modernShellActive ? 58 : 60),
                Gravity.BOTTOM
        );
        dockLp.setMargins(dpInt(modernShellActive ? 20 : 14), 0, dpInt(modernShellActive ? 20 : 14), dpInt(modernShellActive ? 28 : 20));
        bottomDock.setLayoutParams(dockLp);
        bottomDock.setOnTabSelectedListener(new EliteUiComponents.SegmentedDockView.OnTabSelectedListener() {
            @Override
            public void onTabSelected(int index) {
                switchStageTab(index);
            }
        });
        shell.addView(bottomDock);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            shell.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int topInset = insets.getInsets(WindowInsets.Type.statusBars()).top;
                    int botInset = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                    int sidePad = dpInt(modernShellActive ? 18 : 18);
                    int dockSide = dpInt(modernShellActive ? 20 : 14);
                    topBar.setPadding(sidePad, topInset + dpInt(12), sidePad, dpInt(10));
                    // Guaranteed clean floating air above Android gesture pill (never touches bottom bar!)
                    int dockBottomClearance = modernShellActive
                            ? (Math.max(botInset, dpInt(18)) + dpInt(12))
                            : (botInset + dpInt(14));
                    dockLp.setMargins(dockSide, 0, dockSide, dockBottomClearance);
                    bottomDock.setLayoutParams(dockLp);
                    bScrimLp.height = dockBottomClearance + dpInt(modernShellActive ? 92 : 94);
                    bottomScrim.setLayoutParams(bScrimLp);
                    if (obsidianBanner != null && obsidianBanner.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                        FrameLayout.LayoutParams obLp = (FrameLayout.LayoutParams) obsidianBanner.getLayoutParams();
                        obLp.topMargin = topInset + dpInt(62);
                        obsidianBanner.setLayoutParams(obLp);
                    }
                    return insets;
                }
            });
        }

        // Top Floating Obsidian Feedback Capsule (replaces bulky bottom Android Toasts over dock)
        obsidianBanner = new LinearLayout(this);
        obsidianBanner.setOrientation(LinearLayout.HORIZONTAL);
        obsidianBanner.setGravity(Gravity.CENTER_VERTICAL);
        obsidianBanner.setPadding(dpInt(14), dpInt(10), dpInt(14), dpInt(10));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(obsidianBanner, dp, 999f, true);
        obsidianBanner.setElevation(dpInt(10));
        obsidianBanner.setVisibility(View.GONE);

        obsidianBannerDot = createLedDot(EliteUiComponents.COL_LED_GREEN);
        LinearLayout.LayoutParams obdLp = new LinearLayout.LayoutParams(dpInt(7), dpInt(7));
        obdLp.setMargins(0, 0, dpInt(9), 0);
        obsidianBannerDot.setLayoutParams(obdLp);
        obsidianBanner.addView(obsidianBannerDot);

        obsidianBannerText = new TextView(this);
        obsidianBannerText.setTextSize(12.2f);
        obsidianBannerText.setTypeface(AppTypography.medium(this));
        obsidianBannerText.setTextColor(EliteUiComponents.COL_INK);
        obsidianBanner.addView(obsidianBannerText);

        FrameLayout.LayoutParams obFrameLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        obFrameLp.setMargins(dpInt(18), dpInt(88), dpInt(18), 0);
        shell.addView(obsidianBanner, obFrameLp);

        setContentView(shell);
        L10n.attach(shell);

        if (initialTab > 0) {
            bottomDock.selectTab(initialTab, false);
        }

        LocalCrashLog.installCrashHandler(this);
        openUpdateDialogOnResult = getIntent() != null && getIntent().getBooleanExtra(EXTRA_OPEN_UPDATE_DIALOG, false);

        // Defer non-visual startup work until after Frame 1 so cold start after reboot/force-stop is instant
        shell.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            final Context appCtx = getApplicationContext();
            if (!BuildFlavor.IS_FDROID) {
                UI_BG_EXEC.execute(() -> {
                    try {
                        UpdateNotificationHelper.ensureChannel(appCtx);
                        UpdateNotificationHelper.schedulePeriodicAlarm(appCtx);
                    } catch (Throwable ignored) {}
                });
            }
            if (!BuildFlavor.IS_FDROID && LocalUsagePrefs.isLegalAccepted(InfoActivity.this)) {
                if (AppUpdateManager.isAutoCheckEnabled(InfoActivity.this) && Build.VERSION.SDK_INT >= 33 && !UpdateNotificationHelper.hasRuntimeNotificationPermission(InfoActivity.this)) {
                    try {
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_POST_NOTIFICATIONS);
                    } catch (Throwable ignored) {
                    }
                }
                AppUpdateManager.UpdateInfo cached = AppUpdateManager.isAutoCheckEnabled(InfoActivity.this)
                        ? AppUpdateManager.getCachedUpdate(InfoActivity.this) : null;
                if (cached != null) {
                    latestUpdateInfo = cached;
                    applyUpdateUi(cached, false, false);
                }
                checkUpdatesAndApplyUi(openUpdateDialogOnResult);
            }
        });

        // Staggered spatial entrance choreography for initial viewport
        View activePage = getTabPageColumn(initialTab);
        if (activePage instanceof ViewGroup) {
            EliteUiComponents.animateStaggeredEntrance((ViewGroup) activePage, dp);
        }

        // Mandatory one-time User Agreement & Liability Disclaimer
        if (!LocalUsagePrefs.isLegalAccepted(this)) {
            shell.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed()) {
                        showLegalConsentDialog(false);
                    }
                }
            }, 220L);
        } else {
            showPostConsentIntroIfNeeded(shell);
        }
    }

    private void showPostConsentIntroIfNeeded(View anchor) {
        long curCode = AppUpdateManager.getCurrentVersionCode(this);
        int welcomeCode = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_WELCOME_SHOWN_CODE, 0);
        int whatsNewCode = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_WHATS_NEW_SHOWN_CODE, 0);
        if (curCode > 0 && whatsNewCode < (int) curCode && (welcomeCode >= 79 || whatsNewCode > 0)) {
            anchor.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed()) {
                        InfoModalsHelper.showWhatsNewDialog(InfoActivity.this, InfoActivity.this::offerUpdateConsent);
                    }
                }
            }, 260L);
        } else if (welcomeCode < 79) {
            anchor.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing() && !isDestroyed()) {
                        showRerouteWelcomeDialog(false);
                    }
                }
            }, 220L);
        } else if (UpdateConsent.undecided(this)) {
            anchor.postDelayed(this::offerUpdateConsent, 300L);
        }
    }

    private void offerUpdateConsent() {
        if (isFinishing() || isDestroyed() || !UpdateConsent.undecided(this)) return;
        UpdateConsent.ask(this, () -> checkUpdatesAndApplyUi(false));
    }

    private View getTabPageColumn(int tabIndex) {
        View[] views = new View[]{tabCockpitView, tabGesturesView, tabLabView, tabSystemView};
        if (tabIndex < 0 || tabIndex >= views.length) {
            return null;
        }
        View v = views[tabIndex];
        if (v instanceof ScrollView && ((ScrollView) v).getChildCount() > 0) {
            return ((ScrollView) v).getChildAt(0);
        }
        return v;
    }

    private boolean ensureTabBuilt(int index) {
        View created = null;
        if (index == 0 && tabCockpitView == null) {
            tabCockpitView = buildCockpitTab();
            created = tabCockpitView;
        } else if (index == 1 && tabGesturesView == null) {
            tabGesturesView = buildGesturesTab();
            created = tabGesturesView;
        } else if (index == 2 && tabLabView == null) {
            tabLabView = buildLabTab();
            created = tabLabView;
        } else if (index == 3 && tabSystemView == null) {
            tabSystemView = buildSystemTab();
            created = tabSystemView;
        }
        if (created != null && stageContainer != null) {
            created.setVisibility(index == currentTab ? View.VISIBLE : View.GONE);
            stageContainer.addView(created);
            L10n.translateTree(created);
            return true;
        }
        return false;
    }

    private void switchStageTab(int nextIndex) {
        if (nextIndex == currentTab) {
            return;
        }
        int dir = nextIndex > currentTab ? 1 : -1;
        currentTab = nextIndex;
        boolean newlyBuilt = ensureTabBuilt(nextIndex);
        if (headerTitle != null) headerTitle.setText(MODERN_TITLES[nextIndex]);
        newsEntry.setHome(nextIndex == 0);

        View[] views = new View[]{tabCockpitView, tabGesturesView, tabLabView, tabSystemView};
        for (int i = 0; i < views.length; i++) {
            View v = views[i];
            if (v == null) continue;
            if (i == nextIndex) {
                v.setVisibility(View.VISIBLE);
                v.setAlpha(0f);
                v.setTranslationX(dir * dpInt(10));
                v.animate()
                        .alpha(1f)
                        .translationX(0f)
                        .setDuration(200L)
                        .setInterpolator(new DecelerateInterpolator(1.6f))
                        .start();
                View col = getTabPageColumn(i);
                if (col instanceof ViewGroup) {
                    EliteUiComponents.animateStaggeredEntrance((ViewGroup) col, dp);
                }
            } else {
                v.setVisibility(View.GONE);
            }
        }
        if (newlyBuilt) {
            updateStatusIndicators();
            if (latestUpdateInfo != null) {
                applyUpdateUi(latestUpdateInfo, false, false);
            }
        }
        if (nextIndex == 2) {
            refreshLabMiniDashboard();
        }
    }

    private LinearLayout buildTopHeaderBar() {
        if (modernShellActive) {
            ModernShellRenderer.HeaderRefs hRefs = ModernShellRenderer.buildModernTopHeader(
                    this,
                    dp,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            HapticEngine.playClick(InfoActivity.this, v);
                            if (GeminiPowerService.instance == null) {
                                openAccessibilitySettings();
                            } else {
                                bottomDock.selectTab(3, true);
                                switchStageTab(3);
                            }
                        }
                    }
            );
            headerTitle = hRefs.title;
            headerStatusDot = hRefs.statusDot;
            headerStatusText = hRefs.statusText;
            newsEntry = new StudioNewsSheet.Entry(this, hRefs.brand, this::openNewsAction);
            btnVideoToggle = null;
            return hRefs.bar;
        }

        // === CLASSIC v5.7.0 TOP HEADER BAR (preserved + compact non-clipped Style button) ===
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dpInt(18), dpInt(42), dpInt(18), dpInt(10));
        bar.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.HORIZONTAL);
        brandCol.setGravity(Gravity.CENTER_VERTICAL);
        brandCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvBrand = new TextView(this);
        tvBrand.setText("Reroute");
        AppTypography.applyDisplayTitle(tvBrand);
        tvBrand.setTextSize(22f);
        tvBrand.setSingleLine(true);
        LinearLayout classicTitle = new LinearLayout(this);
        classicTitle.setOrientation(LinearLayout.VERTICAL);
        classicTitle.setGravity(Gravity.CENTER_VERTICAL);
        tvBrand.setHorizontallyScrolling(false);
        tvBrand.setAutoSizeTextTypeUniformWithConfiguration(13, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        tvBrand.setEllipsize(TextUtils.TruncateAt.END);
        classicTitle.addView(tvBrand);
        newsEntry = new StudioNewsSheet.Entry(this, classicTitle, this::openNewsAction);
        brandCol.addView(classicTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        boolean colorAccent = OemDriverRegistry.getActiveDriver(this)
                .getCapabilities(OemDriverRegistry.getActiveConfig(this))
                .supportsColorOsFastWalletDismiss;
        boolean compactStyle = getResources().getConfiguration().screenWidthDp < 390
                || getResources().getConfiguration().fontScale > 1.1f;
        int tint = colorAccent ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_CYAN_ICE;
        View tvStyleBtn;
        if (compactStyle) {
            FrameLayout palette = new FrameLayout(this);
            palette.addView(new EliteUiComponents.PureGlyphView(this, EliteUiComponents.ICON_PALETTE_GLASS, 18, tint),
                    new FrameLayout.LayoutParams(dpInt(18), dpInt(18), Gravity.CENTER));
            tvStyleBtn = palette;
        } else {
            TextView label = new TextView(this);
            label.setText("Style ▾");
            label.setTextSize(10.5f);
            label.setTypeface(AppTypography.semiBold(this));
            label.setTextColor(tint);
            label.setPadding(dpInt(8), dpInt(4), dpInt(8), dpInt(4));
            label.setSingleLine(true);
            tvStyleBtn = label;
        }
        tvStyleBtn.setContentDescription("Interface style");
        tvStyleBtn.setTooltipText(tvStyleBtn.getContentDescription());
        tvStyleBtn.setClickable(true);
        tvStyleBtn.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 999f,
                colorAccent ? 0x2432D583 : 0x245B95FF,
                colorAccent ? 0x1632D583 : 0x143B82F6,
                colorAccent ? 0x4832D583 : 0x4867E8F9,
                0x14FFFFFF, 0x06FFFFFF
        ));
        EliteUiComponents.attachPressPhysics(tvStyleBtn, 0.94f);
        tvStyleBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                openShellStylePickerDialog();
            }
        });
        int styleSize = compactStyle ? dpInt(30) : LinearLayout.LayoutParams.WRAP_CONTENT;
        LinearLayout.LayoutParams serLp = new LinearLayout.LayoutParams(styleSize, styleSize);
        serLp.setMargins(dpInt(7), dpInt(1), 0, 0);
        tvStyleBtn.setLayoutParams(serLp);
        brandCol.addView(tvStyleBtn);

        bar.addView(brandCol);

        // Quick 1-Tap Spatial Backdrop Toggle (Live Titanium/Cosmic <-> Low-Power Studio Matte)
        int initTheme = getSavedBgTheme();
        boolean isLiveNow = initTheme != CinematicVideoBgView.THEME_STUDIO_MATTE;
        btnVideoToggle = new EliteUiComponents.MonochromeIconWell(
                this,
                isLiveNow ? EliteUiComponents.ICON_PAUSE : EliteUiComponents.ICON_PLAY,
                32,
                isLiveNow
        );
        btnVideoToggle.setContentDescription("Toggle live background");
        btnVideoToggle.setClickable(true);
        EliteUiComponents.attachPressPhysics(btnVideoToggle, 0.90f);
        LinearLayout.LayoutParams vidLp = new LinearLayout.LayoutParams(dpInt(32), dpInt(32));
        vidLp.setMargins(0, 0, dpInt(6), 0);
        btnVideoToggle.setLayoutParams(vidLp);
        btnVideoToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                toggleHeaderBackdropMode();
            }
        });
        bar.addView(btnVideoToggle);

        // Clean borderless About Studio Icon
        EliteUiComponents.MonochromeIconWell btnStudioInfo = new EliteUiComponents.MonochromeIconWell(
                this,
                EliteUiComponents.ICON_INFO_STUDIO,
                32,
                false
        );
        btnStudioInfo.setContentDescription("About Reroute Project");
        btnStudioInfo.setClickable(true);
        EliteUiComponents.attachPressPhysics(btnStudioInfo, 0.92f);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(dpInt(32), dpInt(32));
        infoLp.setMargins(0, 0, dpInt(6), 0);
        btnStudioInfo.setLayoutParams(infoLp);
        btnStudioInfo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                showRerouteWelcomeDialog(true);
            }
        });
        bar.addView(btnStudioInfo);

        View classicHeart = AuthorSupport.createHeaderHeartButton(this, dp, false);
        if (classicHeart != null) bar.addView(classicHeart);

        // Spatial Glass Status Pill
        LinearLayout statusPill = new LinearLayout(this);
        statusPill.setOrientation(LinearLayout.HORIZONTAL);
        statusPill.setGravity(Gravity.CENTER_VERTICAL);
        statusPill.setPadding(dpInt(10), dpInt(7), dpInt(11), dpInt(7));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(statusPill, dp, 999f, false);
        statusPill.setClickable(true);
        EliteUiComponents.attachPressPhysics(statusPill, 0.96f);
        statusPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                if (GeminiPowerService.instance == null) {
                    openAccessibilitySettings();
                } else {
                    bottomDock.selectTab(3, true);
                    switchStageTab(3);
                }
            }
        });

        headerStatusDot = createLedDot(EliteUiComponents.COL_LED_GREEN);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dpInt(6), dpInt(6));
        dotLp.setMargins(0, 0, dpInt(6), 0);
        headerStatusDot.setLayoutParams(dotLp);
        statusPill.addView(headerStatusDot);

        headerStatusText = new TextView(this);
        headerStatusText.setTextSize(11.3f);
        headerStatusText.setTypeface(AppTypography.semiBold(this));
        headerStatusText.setTextColor(EliteUiComponents.COL_PLATINUM);
        headerStatusText.setSingleLine(true);
        statusPill.addView(headerStatusText);

        bar.addView(statusPill);
        return bar;
    }

    private void openShellStylePickerDialog() {
        ModernShellRenderer.showShellPickerDialog(this, dp, new ModernShellRenderer.OnShellModeSelectedListener() {
            @Override
            public void onShellModeSelected(String mode) {
                applyUiShellModeAndReload(mode);
            }
        });
    }

    private void applyUiShellModeAndReload(String targetMode) {
        String prevMode = UiShellTheme.getSavedMode(this);
        int prevResolved = UiShellTheme.resolveStyleForMode(this, prevMode);
        int nextResolved = UiShellTheme.resolveStyleForMode(this, targetMode);
        UiShellTheme.setSavedMode(this, targetMode);
        if (prevMode.equals(targetMode) && prevResolved == nextResolved) {
            return;
        }
        int savedGlass = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_GLASS_PRESET, EliteUiComponents.GLASS_BALANCED);
        EliteUiComponents.applyShellTheme(nextResolved, savedGlass);
        reloadActivityCleanly(true);
    }

    private void reloadActivityCleanly(boolean crossFade) {
        EliteUiComponents.attachBreathingPulse(masterStatusDot, false);
        EliteUiComponents.TiltLightController.stop();
        if (videoBgView != null) {
            videoBgView.onHostDestroy();
        }
        Intent restart = new Intent(this, InfoActivity.class);
        restart.putExtra(EXTRA_INITIAL_TAB, currentTab);
        if (currentTab == 2 && labScrollView != null) {
            restart.putExtra(EXTRA_LAB_SCROLL_Y, labScrollView.getScrollY());
            restart.putExtra(EXTRA_LAB_STYLE_OPEN,
                    labStyleContent != null && labStyleContent.getVisibility() == View.VISIBLE);
        } else if (currentTab == 3 && systemScrollView != null) {
            restart.putExtra(EXTRA_SYS_SCROLL_Y, systemScrollView.getScrollY());
        }
        restart.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(restart);
        if (crossFade) {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } else {
            overridePendingTransition(0, 0);
        }
        finish();
        if (!crossFade) {
            overridePendingTransition(0, 0);
        }
    }

    private int getSavedBgTheme() {
        android.content.SharedPreferences sp = GeminiPowerService.getPrefs(this);
        if (sp.contains(GeminiPowerService.PREF_BG_STYLE_V57)) {
            return sp.getInt(GeminiPowerService.PREF_BG_STYLE_V57, CinematicVideoBgView.THEME_TITANIUM);
        }
        // Migrate prior matte preference cleanly; otherwise elevate to flagship AGSL Liquid Titanium
        int prev = sp.getInt(GeminiPowerService.PREF_BG_STYLE_V391, CinematicVideoBgView.THEME_TITANIUM);
        int migrated = (prev == CinematicVideoBgView.THEME_STUDIO_MATTE)
                ? CinematicVideoBgView.THEME_STUDIO_MATTE
                : CinematicVideoBgView.THEME_TITANIUM;
        sp.edit().putInt(GeminiPowerService.PREF_BG_STYLE_V57, migrated).apply();
        return migrated;
    }

    private void saveBgTheme(int theme) {
        GeminiPowerService.setPrefInt(this, GeminiPowerService.PREF_BG_STYLE_V57, theme);
        GeminiPowerService.setPrefInt(this, GeminiPowerService.PREF_BG_STYLE_V391, theme);
        if (theme != CinematicVideoBgView.THEME_STUDIO_MATTE) {
            GeminiPowerService.setPrefInt(this, GeminiPowerService.PREF_LAST_LIVE_BG_THEME, theme);
        }
    }

    private void toggleHeaderBackdropMode() {
        int cur = getSavedBgTheme();
        int next;
        if (cur == CinematicVideoBgView.THEME_STUDIO_MATTE) {
            int lastLive = GeminiPowerService.getPrefInt(
                    this, GeminiPowerService.PREF_LAST_LIVE_BG_THEME, CinematicVideoBgView.THEME_TITANIUM);
            next = (lastLive == CinematicVideoBgView.THEME_STUDIO_MATTE)
                    ? CinematicVideoBgView.THEME_TITANIUM
                    : lastLive;
        } else {
            GeminiPowerService.setPrefInt(this, GeminiPowerService.PREF_LAST_LIVE_BG_THEME, cur);
            next = CinematicVideoBgView.THEME_STUDIO_MATTE;
        }
        saveBgTheme(next);
        boolean masterOn = GeminiPowerService.isMasterEnabled(this);
        if (videoBgView != null) {
            videoBgView.setBackgroundTheme(next);
            videoBgView.setLiveVideoEnabled(masterOn && next != CinematicVideoBgView.THEME_STUDIO_MATTE);
            videoBgView.setActiveEnergy(masterOn);
        }
        updateVideoToggleIcon();
        showObsidianBanner(
                next == CinematicVideoBgView.THEME_STUDIO_MATTE
                        ? "Saver mode: matte graphite"
                        : ("Live background: " + getBgThemeDisplayName(next)),
                next != CinematicVideoBgView.THEME_STUDIO_MATTE
        );
    }

    private static String getBgThemeDisplayName(int theme) {
        if (theme == CinematicVideoBgView.THEME_CARBON_GLOW) return "Carbon Glow";
        if (theme == CinematicVideoBgView.THEME_STUDIO_MATTE) return "Matte";
        int style = EliteUiComponents.getActiveResolvedStyle();
        if (style == UiShellTheme.RESOLVED_ORIGIN7) return "Obsidian AGSL";
        if (style == UiShellTheme.RESOLVED_COLOR17) return "Jade AGSL";
        return "Graphite Mesh";
    }

    private void showObsidianBanner(String text, boolean positive) {
        text = L10n.tr(text);
        if (obsidianBanner == null || obsidianBannerText == null) {
            L10n.makeToast(this, text, Toast.LENGTH_SHORT).show();
            return;
        }
        if (obsidianHideRunnable != null) {
            obsidianBanner.removeCallbacks(obsidianHideRunnable);
        }
        setLedColor(obsidianBannerDot, positive ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
        obsidianBannerText.setText(text);
        obsidianBanner.setVisibility(View.VISIBLE);
        obsidianBanner.setAlpha(0f);
        obsidianBanner.setTranslationY(-dpInt(14));
        obsidianBanner.animate().cancel();
        obsidianBanner.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(210L)
                .setInterpolator(new DecelerateInterpolator(1.7f))
                .start();
        obsidianHideRunnable = new Runnable() {
            @Override
            public void run() {
                if (obsidianBanner != null && !isFinishing() && !isDestroyed()) {
                    obsidianBanner.animate()
                            .alpha(0f)
                            .translationY(-dpInt(10))
                            .setDuration(180L)
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    if (obsidianBanner != null) {
                                        obsidianBanner.setVisibility(View.GONE);
                                    }
                                }
                            })
                            .start();
                }
            }
        };
        obsidianBanner.postDelayed(obsidianHideRunnable, 2400L);
    }

    private void updateVideoToggleIcon() {
        if (btnVideoToggle == null) {
            return;
        }
        int cur = getSavedBgTheme();
        boolean active = GeminiPowerService.isMasterEnabled(this)
                && cur != CinematicVideoBgView.THEME_STUDIO_MATTE
                && (videoBgView == null || !videoBgView.isBatterySaverPausingLive());
        btnVideoToggle.setIconState(
                active ? EliteUiComponents.ICON_PAUSE : EliteUiComponents.ICON_PLAY,
                active
        );
    }

    /**
     * TAB 1: Calm Studio Obsidian Cockpit (Zero AI-Slop, Clear Single Hierarchy)
     */
    private View buildCockpitTab() {
        if (modernShellActive) {
            return buildModernHomeTab();
        }
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        // Subtle Optical Update Banner (hidden unless a newer release exists on GitHub Releases)
        LinearLayout updBanner = new LinearLayout(this);
        updBanner.setOrientation(LinearLayout.HORIZONTAL);
        updBanner.setGravity(Gravity.CENTER_VERTICAL);
        updBanner.setPadding(dpInt(14), dpInt(12), dpInt(14), dpInt(12));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(updBanner, dp, 18f, true);
        LinearLayout.LayoutParams ubLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        ubLp.setMargins(0, 0, 0, dpInt(10));
        updBanner.setLayoutParams(ubLp);
        updBanner.setClickable(true);
        EliteUiComponents.attachPressPhysics(updBanner, 0.97f);
        updBanner.setVisibility(View.GONE);
        updBanner.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_DOWNLOAD_UPDATE, 32, true));

        tvCockpitUpdateText = new TextView(this);
        tvCockpitUpdateText.setText("Update available");
        tvCockpitUpdateText.setTextSize(13.5f);
        tvCockpitUpdateText.setTypeface(AppTypography.semiBold(this));
        tvCockpitUpdateText.setTextColor(EliteUiComponents.COL_INK);
        LinearLayout.LayoutParams uTxtLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        uTxtLp.setMargins(dpInt(12), 0, dpInt(8), 0);
        tvCockpitUpdateText.setLayoutParams(uTxtLp);
        updBanner.addView(tvCockpitUpdateText);

        TextView uArrow = new TextView(this);
        uArrow.setText("›");
        uArrow.setTextSize(19f);
        uArrow.setTextColor(EliteUiComponents.COL_CYAN_ICE);
        updBanner.addView(uArrow);

        updBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                if (latestUpdateInfo != null && latestUpdateInfo.updateAvailable) {
                    openUpdateDialog(latestUpdateInfo);
                }
            }
        });
        cockpitUpdateBanner = updBanner;
        page.addView(updBanner);
        page.addView(buildGestureServiceBanner());
        page.addView(buildOverlayPermissionBanner());

        // 1-Click Master Switch Card (Optical Obsidian, synced with QS Tile)
        LinearLayout masterCard = new LinearLayout(this);
        masterCard.setOrientation(LinearLayout.HORIZONTAL);
        masterCard.setGravity(Gravity.CENTER_VERTICAL);
        masterCard.setPadding(dpInt(16), dpInt(13), dpInt(16), dpInt(13));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(masterCard, dp, 20f, false);
        LinearLayout.LayoutParams mcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        mcLp.setMargins(0, 0, 0, dpInt(12));
        masterCard.setLayoutParams(mcLp);

        masterStatusDot = createLedDot(EliteUiComponents.COL_LED_GREEN);
        LinearLayout.LayoutParams mdLp = new LinearLayout.LayoutParams(dpInt(8), dpInt(8));
        mdLp.setMargins(0, 0, dpInt(12), 0);
        masterStatusDot.setLayoutParams(mdLp);
        masterCard.addView(masterStatusDot);

        LinearLayout mCol = new LinearLayout(this);
        mCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mColLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mColLp.setMargins(0, 0, dpInt(12), 0);
        mCol.setLayoutParams(mColLp);

        tvMasterTitle = new TextView(this);
        tvMasterTitle.setText("App is active");
        AppTypography.applyCardTitle(tvMasterTitle);
        mCol.addView(tvMasterTitle);

        tvMasterSub = new TextView(this);
        tvMasterSub.setText("1-tap pause for offline AI and camera");
        AppTypography.applyBody(tvMasterSub);
        tvMasterSub.setPadding(0, dpInt(2), 0, 0);
        mCol.addView(tvMasterSub);
        masterCard.addView(mCol);

        masterSwitch = new EliteUiComponents.PrecisionSwitchView(this, GeminiPowerService.isMasterEnabled(this));
        masterSwitch.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                applyMasterSwitchFromUi(checked);
            }
        });
        masterCard.addView(masterSwitch);
        masterCard.setClickable(true);
        EliteUiComponents.attachPressPhysics(masterCard, 0.985f);
        masterCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !masterSwitch.isChecked();
                masterSwitch.setChecked(next, true);
                applyMasterSwitchFromUi(next);
            }
        });
        page.addView(masterCard);

        // Primary Focal Spatial Titanium Reactor Surface
        LinearLayout heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setGravity(Gravity.CENTER_HORIZONTAL);
        heroCard.setPadding(dpInt(18), dpInt(14), dpInt(18), dpInt(14));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(heroCard, dp, 24f, true);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        heroLp.setMargins(0, 0, 0, dpInt(6));
        heroCard.setLayoutParams(heroLp);

        LinearLayout readyPill = new LinearLayout(this);
        readyPill.setOrientation(LinearLayout.HORIZONTAL);
        readyPill.setGravity(Gravity.CENTER_VERTICAL);
        readyPill.setPadding(dpInt(11), dpInt(5), dpInt(11), dpInt(5));
        readyPill.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 999f, 0x22FFFFFF, 0x14FFFFFF, 0x2EFFFFFF, 0x12FFFFFF, 0x06FFFFFF
        ));
        readyPill.setClickable(true);
        EliteUiComponents.attachPressPhysics(readyPill, 0.96f);
        readyPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                OriginOsLabDialogs.showReadinessSheetDialog(
                        InfoActivity.this,
                        new Runnable() {
                            @Override
                            public void run() {
                                openSetupGuide(SetupGuideDialog.TAB_STEPS);
                            }
                        },
                        new Runnable() {
                            @Override
                            public void run() {
                                if (bottomDock != null) bottomDock.selectTab(3, true);
                                switchStageTab(3);
                            }
                        }
                );
            }
        });
        heroReadinessDot = createLedDot(EliteUiComponents.COL_LED_GREEN);
        LinearLayout.LayoutParams hrdLp = new LinearLayout.LayoutParams(dpInt(6), dpInt(6));
        hrdLp.setMargins(0, 0, dpInt(7), 0);
        heroReadinessDot.setLayoutParams(hrdLp);
        readyPill.addView(heroReadinessDot);

        tvHeroReadinessPill = new TextView(this);
        tvHeroReadinessPill.setText("Checking readiness...");
        tvHeroReadinessPill.setTextSize(10.8f);
        tvHeroReadinessPill.setTypeface(AppTypography.semiBold(this));
        tvHeroReadinessPill.setTextColor(EliteUiComponents.COL_PLATINUM);
        readyPill.addView(tvHeroReadinessPill);

        LinearLayout.LayoutParams rpWrapLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rpWrapLp.setMargins(0, 0, 0, dpInt(8));
        readyPill.setLayoutParams(rpWrapLp);
        heroCard.addView(readyPill);

        triggerDial = new EliteUiComponents.TactileTriggerDialView(this);
        LinearLayout.LayoutParams dialLp = new LinearLayout.LayoutParams(dpInt(122), dpInt(122));
        dialLp.setMargins(0, 0, 0, dpInt(6));
        triggerDial.setLayoutParams(dialLp);
        triggerDial.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playReactorIgnite(InfoActivity.this, true);
                if (videoBgView != null) {
                    videoBgView.triggerShockwave(0.5f, 0.30f);
                }
                GeminiPowerService.launchVoiceShortcut(InfoActivity.this, "home_voice");
            }
        });
        heroCard.addView(triggerDial);

        tvCockpitHeadline = new TextView(this);
        tvCockpitHeadline.setTextSize(19f);
        tvCockpitHeadline.setTypeface(AppTypography.bold(this));
        tvCockpitHeadline.setLetterSpacing(-0.025f);
        tvCockpitHeadline.setTextColor(EliteUiComponents.COL_INK);
        tvCockpitHeadline.setGravity(Gravity.CENTER);
        heroCard.addView(tvCockpitHeadline);

        tvCockpitSubline = new TextView(this);
        AppTypography.applyBody(tvCockpitSubline);
        tvCockpitSubline.setGravity(Gravity.CENTER);
        tvCockpitSubline.setPadding(dpInt(8), dpInt(4), dpInt(8), dpInt(15));
        heroCard.addView(tvCockpitSubline);

        // Primary + Secondary Optical Glass CTA Capsules (single-line, exact equal height, localized glyph glow)
        LinearLayout ctaRow = new LinearLayout(this);
        ctaRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ctaRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpInt(48)
        );
        ctaRowLp.setMargins(0, 0, 0, dpInt(16));
        ctaRow.setLayoutParams(ctaRowLp);

        EliteUiComponents.OpticalCtaButton btnLaunchGemini = new EliteUiComponents.OpticalCtaButton(
                this, "Voice AI", EliteUiComponents.ICON_VOICE_WAVE, true);
        btnLaunchGemini.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                GeminiPowerService.launchVoiceShortcut(InfoActivity.this, "home_voice");
            }
        });
        LinearLayout.LayoutParams pBtnLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        pBtnLp.setMargins(0, 0, dpInt(5), 0);
        btnLaunchGemini.setLayoutParams(pBtnLp);
        ctaRow.addView(btnLaunchGemini);

        EliteUiComponents.OpticalCtaButton btnLaunchCts = new EliteUiComponents.OpticalCtaButton(
                this, "Screen search", EliteUiComponents.ICON_SEARCH_LENS, false);
        btnLaunchCts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                finish();
                overridePendingTransition(0, 0);
                startActivity(new Intent(InfoActivity.this, ScreenSearchActivity.class));
            }
        });
        LinearLayout.LayoutParams sBtnLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        sBtnLp.setMargins(dpInt(5), 0, 0, 0);
        btnLaunchCts.setLayoutParams(sBtnLp);
        ctaRow.addView(btnLaunchCts);
        heroCard.addView(ctaRow);

        // Clean Inset Hairline Divider
        View hLine = new View(this);
        hLine.setBackgroundColor(EliteUiComponents.COL_DIVIDER);
        hLine.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
        heroCard.addView(hLine);

        // 3-Column Tabular Telemetry Strip (JetBrains Mono)
        LinearLayout telemetryRow = new LinearLayout(this);
        telemetryRow.setOrientation(LinearLayout.HORIZONTAL);
        telemetryRow.setPadding(0, dpInt(14), 0, dpInt(2));
        telemetryRow.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        metricBridgeDot = createLedDot(EliteUiComponents.COL_LED_GREEN);
        tvMetricBridge = new TextView(this);
        telemetryRow.addView(createTelemetryCell("Service", tvMetricBridge, metricBridgeDot));
        telemetryRow.addView(createVerticalHairline());

        TextView tvMetricIpc = new TextView(this);
        tvMetricIpc.setText("Direct IPC");
        telemetryRow.addView(createTelemetryCell("Mode", tvMetricIpc, null));
        telemetryRow.addView(createVerticalHairline());

        tvMetricSessions = new TextView(this);
        telemetryRow.addView(createTelemetryCell("Calls", tvMetricSessions, null));

        heroCard.addView(telemetryRow);
        page.addView(heroCard);

        // AI Studio Pro (100% On-Device Offline Studio — collapsed to keep Home uncluttered)
        LinearLayout classicStudioWrap = new LinearLayout(this);
        classicStudioWrap.setOrientation(LinearLayout.VERTICAL);
        classicStudioWrap.setPadding(dpInt(10), dpInt(8), dpInt(10), dpInt(8));
        classicStudioWrap.addView(buildAiEraserStudioCard());
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_PROMPT_SPARK,
                "AI Photo Studio",
                "Eraser, passers-by, blur & background",
                false,
                classicStudioWrap
        ));

        // Quick Actions & Utilities 2x3 Spatial Grid (instant screen & hardware actions)
        page.addView(createSectionCaption("Quick actions and utilities"));

        View tileAskScreen = createCompactTileCard(
                EliteUiComponents.ICON_SCREEN_ASK,
                "Ask about screen",
                "Screenshot → straight to Gemini",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        if (GeminiPowerService.instance == null) {
                            showObsidianBanner("First enable the service in the \"System\" section", false);
                            return;
                        }
                        GeminiPowerService.triggerGeminiScreenAsk(InfoActivity.this);
                    }
                }
        );
        View tileQuickPrompt = createCompactTileCard(
                EliteUiComponents.ICON_PROMPT_SPARK,
                "Quick prompt",
                "Templates and input in Gemini",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        OriginOsLabDialogs.showQuickPromptDialog(InfoActivity.this);
                    }
                }
        );
        View tileLens = createCompactTileCard(
                EliteUiComponents.ICON_CAMERA_APERTURE,
                "Google Lens",
                "Screen search and translate",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        if (GeminiPowerService.instance == null) {
                            showObsidianBanner("First enable the service in the \"System\" section", false);
                            return;
                        }
                        GeminiPowerService.triggerLensScreenSearch(InfoActivity.this);
                    }
                }
        );
        final View tileTorch = createCompactTileCard(
                EliteUiComponents.ICON_BATTERY_BOLT,
                "Flashlight",
                "Flashlight On / Off",
                false,
                null
        );
        tileTorch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                boolean ok = OriginOsTweaksEngine.toggleFlashlight(InfoActivity.this);
                Object tag = tileTorch.getTag();
                if (tag instanceof TextView) {
                    ((TextView) tag).setText(ok ? "Flashlight toggled" : "Camera busy");
                }
                showObsidianBanner(ok ? "Flashlight toggled" : "Camera is used by another app", ok);
            }
        });
        View tilePower = createCompactTileCard(
                EliteUiComponents.ICON_POWER,
                "Power menu",
                "Shutdown and reboot",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        if (!GeminiPowerService.showSystemPowerDialog()) {
                            showObsidianBanner("First enable the service in the \"System\" section", false);
                        }
                    }
                }
        );
        final View tileRinger = createCompactTileCard(
                EliteUiComponents.ICON_SPEAKER,
                "Sound / Vibe",
                "Quick call profile",
                false,
                null
        );
        tileRinger.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                String msg = OriginOsTweaksEngine.toggleRingerMode(InfoActivity.this);
                Object tag = tileRinger.getTag();
                if (tag instanceof TextView) {
                    ((TextView) tag).setText(msg);
                }
                showObsidianBanner(msg, true);
            }
        });
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_TILE,
                "Quick actions",
                "Screen, camera, flashlight, power & sound",
                false,
                toolContent(createCompactGrid2Col(
                        tileAskScreen, tileQuickPrompt,
                        tileLens, tileTorch,
                        tilePower, tileRinger
                ))
        ));

        // Guide + OEM Voice Assistant (Jovi / Breeno) compact collapsible sheet
        LinearLayout actionsSheet = new LinearLayout(this);
        actionsSheet.setOrientation(LinearLayout.VERTICAL);
        actionsSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_BELL_BOOST,
                "Push & Permissions (Anti-Sleep)",
                "Notifications, background & network for any apps",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        startActivity(new Intent(InfoActivity.this, PushPermissionsActivity.class));
                    }
                }
        ));
        actionsSheet.addView(createSheetNavRow(EliteUiComponents.ICON_VOICE_WAVE,
                "Tools", "Super Pocket · APK · Mic · Offline Photo", true,
                v -> startActivity(new Intent(this, DeviceToolsActivity.class))));
        actionsSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_BELL_BOOST,
                "Icon badges",
                "App & clone icon counters",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        startActivity(new Intent(InfoActivity.this, IconBadgesActivity.class));
                    }
                }
        ));
        actionsSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_VOICE_WAVE,
                "Voice " + RomProfile.getVoiceAssistantName(this),
                "Wake-up and key setup " + RomProfile.getOsShortLabel(this),
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        if (!RomProfile.openVoiceWakeupSettings(InfoActivity.this)) {
                            showObsidianBanner("Open the assistant settings manually", false);
                        }
                    }
                }
        ));
        if (RomProfile.isOriginOs(this)) {
            actionsSheet.addView(createSheetNavRow(
                    EliteUiComponents.ICON_POWER,
                    "BlueLM · Power Button (X300 Pro / X500 Pro Max)",
                    "Auto-enable \"Using the power button\" (left action key)",
                    true,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            HapticEngine.playClick(InfoActivity.this, v);
                            BlueLmPowerWakeupEngine.startAutoEnable(InfoActivity.this, null);
                        }
                    }
            ));
        }

        // Interactive Setup Guide row integrated cleanly into the same sheet
        LinearLayout guideRow = new LinearLayout(this);
        guideRow.setOrientation(LinearLayout.HORIZONTAL);
        guideRow.setGravity(Gravity.CENTER_VERTICAL);
        guideRow.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        guideRow.setClickable(true);
        guideRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                openSetupGuide(SetupGuideDialog.TAB_STEPS);
            }
        });
        guideRow.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_BOOK_GUIDE, 34, true));

        LinearLayout gcTxt = new LinearLayout(this);
        gcTxt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gctLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        gctLp.setMargins(dpInt(14), 0, dpInt(8), 0);
        gcTxt.setLayoutParams(gctLp);

        tvCockpitGuideTitle = new TextView(this);
        tvCockpitGuideTitle.setText("Setup guide and PC script");
        AppTypography.applyRowTitle(tvCockpitGuideTitle);
        gcTxt.addView(tvCockpitGuideTitle);

        tvCockpitGuideSub = new TextView(this);
        tvCockpitGuideSub.setText("OriginOS wizard, 3 CTS methods and FAQ");
        AppTypography.applyBody(tvCockpitGuideSub);
        tvCockpitGuideSub.setTextColor(EliteUiComponents.COL_ACCENT);
        tvCockpitGuideSub.setPadding(0, dpInt(2), 0, 0);
        gcTxt.addView(tvCockpitGuideSub);
        guideRow.addView(gcTxt);

        TextView gcChev = new TextView(this);
        gcChev.setText("›");
        gcChev.setTextSize(20f);
        gcChev.setTextColor(EliteUiComponents.COL_TERTIARY);
        guideRow.addView(gcChev);
        actionsSheet.addView(guideRow);

        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_BOOK_GUIDE,
                "Pushes, voice & setup",
                "Anti-sleep, " + RomProfile.getVoiceAssistantName(this) + " & guide",
                false,
                actionsSheet
        ));

        sv.addView(page);
        return sv;
    }

    private View buildModernHomeTab() {
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        // Subtle Optical Update Banner (hidden unless a newer release exists on GitHub Releases)
        LinearLayout updBanner = new LinearLayout(this);
        updBanner.setOrientation(LinearLayout.HORIZONTAL);
        updBanner.setGravity(Gravity.CENTER_VERTICAL);
        updBanner.setPadding(dpInt(16), dpInt(13), dpInt(16), dpInt(13));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(updBanner, dp, EliteUiComponents.COL_CARD_RADIUS_DP, true);
        LinearLayout.LayoutParams ubLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ubLp.setMargins(0, 0, 0, dpInt(12));
        updBanner.setLayoutParams(ubLp);
        updBanner.setClickable(true);
        EliteUiComponents.attachPressPhysics(updBanner, 0.97f);
        updBanner.setVisibility(View.GONE);
        updBanner.addView(new EliteUiComponents.ChromaticSquircleIconView(
                this, EliteUiComponents.ICON_DOWNLOAD_UPDATE, 32, EliteUiComponents.PAL_INDIGO));

        tvCockpitUpdateText = new TextView(this);
        tvCockpitUpdateText.setText("Update available");
        tvCockpitUpdateText.setTextSize(13.5f);
        tvCockpitUpdateText.setTypeface(AppTypography.semiBold(this));
        tvCockpitUpdateText.setTextColor(EliteUiComponents.COL_INK);
        LinearLayout.LayoutParams uTxtLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        uTxtLp.setMargins(dpInt(12), 0, dpInt(8), 0);
        tvCockpitUpdateText.setLayoutParams(uTxtLp);
        updBanner.addView(tvCockpitUpdateText);

        TextView uArrow = new TextView(this);
        uArrow.setText("›");
        uArrow.setTextSize(19f);
        uArrow.setTextColor(EliteUiComponents.COL_CYAN_ICE);
        updBanner.addView(uArrow);

        updBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                if (latestUpdateInfo != null && latestUpdateInfo.updateAvailable) {
                    openUpdateDialog(latestUpdateInfo);
                }
            }
        });
        cockpitUpdateBanner = updBanner;
        page.addView(updBanner);
        page.addView(buildGestureServiceBanner());
        page.addView(buildOverlayPermissionBanner());

        home = ModernShellRenderer.buildAssistantCard(this, dp, this::pickPowerAction, v -> {
            HapticEngine.playReactorIgnite(this, true);
            if (videoBgView != null) videoBgView.triggerShockwave(0.28f, 0.54f);
            GeminiPowerService.launchVoiceShortcut(this, "home_voice");
        }, v -> {
            HapticEngine.playClick(this, v);
            finish();
            overridePendingTransition(0, 0);
            startActivity(new Intent(this, ScreenSearchActivity.class));
        });
        page.addView(home.card);

        LinearLayout actions = createMachinedSheet();
        masterSwitch = new EliteUiComponents.PrecisionSwitchView(this, GeminiPowerService.isMasterEnabled(this));
        masterSwitch.setOnToggleListener(this::applyMasterSwitchFromUi);
        actions.addView(ModernShellRenderer.switchRow(this, dp, EliteUiComponents.ICON_POWER,
                EliteUiComponents.PAL_SAPPHIRE, "Reroute gestures", "Buttons, taps and bottom bar", masterSwitch, true));
        actions.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_BELL_BOOST, EliteUiComponents.PAL_AMBER,
                "Push & Permissions (Anti-Sleep)", "Notifications, background & network for any apps", true, v -> {
                    HapticEngine.playClick(this, v);
                    startActivity(new Intent(this, PushPermissionsActivity.class));
                }));
        actions.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_VOICE_WAVE, EliteUiComponents.PAL_SAPPHIRE,
                "Tools", "Super Pocket · APK · Mic · Offline Photo", true,
                v -> startActivity(new Intent(this, DeviceToolsActivity.class))));
        actions.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_BELL_BOOST, EliteUiComponents.PAL_AMETHYST,
                "Icon badges", "App & clone icon counters", true, v -> {
                    HapticEngine.playClick(this, v);
                    startActivity(new Intent(this, IconBadgesActivity.class));
                }));
        actions.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_VOICE_WAVE, EliteUiComponents.PAL_EMERALD,
                "Voice Launch", BuildFlavor.IS_LITE
                        ? "Voice launch via Hi Jovi"
                        : "Say \"Hey Reroute\" to launch", false, v -> {
                    HapticEngine.playClick(this, v);
                    startActivity(new Intent(this, WakeWordActivity.class));
                }));
        page.addView(actions);

        LinearLayout moreActions = new LinearLayout(this);
        moreActions.setOrientation(LinearLayout.VERTICAL);
        home.phoneCommands = ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_VOICE_WAVE, EliteUiComponents.PAL_AMETHYST,
                "Phone commands", "Gemini · timers and calls", true, v ->
                        GeminiPowerService.executeConfiguredTriggerAction(this,
                                GeminiPowerService.ACTION_GEMINI, "phone_commands"));
        moreActions.addView(home.phoneCommands);
        LinearLayout guide = ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_BOOK_GUIDE, EliteUiComponents.PAL_CYAN,
                "Setup wizard", "Step-by-step guide", true, v -> {
                    HapticEngine.playClick(this, v);
                    openSetupGuide(SetupGuideDialog.TAB_STEPS);
                });
        tvCockpitGuideSub = findSubtitleTextView(guide);
        moreActions.addView(guide);
        moreActions.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_INFO_STUDIO, EliteUiComponents.PAL_SAPPHIRE,
                "Reroute Guide", "Quick start, features and help", true, v -> {
                    HapticEngine.playClick(this, v);
                    startActivityForResult(new Intent(this, FullGuideActivity.class), FullGuideActivity.REQUEST_GUIDE);
                }));
        moreActions.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_READINESS_SHIELD, EliteUiComponents.PAL_EMERALD,
                "Operation check", "Permissions and service state", false, v -> {
                    HapticEngine.playClick(this, v);
                    OriginOsLabDialogs.showReadinessSheetDialog(this,
                            () -> openSetupGuide(SetupGuideDialog.TAB_STEPS), () -> {
                                bottomDock.selectTab(3, true);
                                switchStageTab(3);
                            });
                }));
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_READINESS_SHIELD, EliteUiComponents.PAL_CYAN,
                "Setup & readiness", "Guide, commands, wizard & service health", false, moreActions));

        sv.addView(page);
        return sv;
    }

    private void pickPowerAction(View view) {
        HapticEngine.playClick(this, view);
        InfoModalsHelper.openTriggerActionPickerDialog(this, "Power hold · 0.5 s",
                GeminiPowerService.PREF_POWER_HOLD_ACTION, GeminiPowerService.ACTION_GEMINI, null);
    }

    void registerGestureAction(String key, TextView label) {
        gestureActions.put(key, label);
    }

    private void refreshTimingLabel() {
        if (interceptionSub != null) {
            String text = AssistantTiming.read(this, OemDriverRegistry.getActiveConfig(this)).summary();
            if (!text.contentEquals(interceptionSub.getText())) interceptionSub.setText(text);
        }
    }

    private LinearLayout timingRow(boolean modern) {
        String title = L10n.tr("Assistant timing");
        String sub = AssistantTiming.read(this, OemDriverRegistry.getActiveConfig(this)).summary();
        View.OnClickListener click = v -> AssistantTimingDialog.show(this, this::refreshTimingLabel);
        LinearLayout row = modern ? ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_SPEED_120, EliteUiComponents.PAL_CYAN, title, sub, true, click)
                : createSheetNavRow(EliteUiComponents.ICON_SPEED_120, title, sub, true, click);
        interceptionSub = findSubtitleTextView(row);
        return row;
    }

    private View autoPowerRow() {
        String title = "Restore power button hold";
        String hint = "Enable assistant wake-up in OriginOS at startup and after updates. Leave off to keep your system setting.";
        EliteUiComponents.PrecisionSwitchView toggle =
                new EliteUiComponents.PrecisionSwitchView(this, RestoreScope.vivoAuto(this));
        autoPowerSwitch = toggle;
        toggle.setOnToggleListener(on -> {
            if (on && checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                toggle.setChecked(false, true);
                L10n.makeToast(this, "Secure settings access is required. Open System.", Toast.LENGTH_LONG).show();
                return;
            }
            RestoreScope.setVivoAuto(this, on);
            if (on) TriggerActivity.ensureSystemSettingsIfPermitted(this);
            GeminiPowerService.performHaptic(this);
        });
        return ModernShellRenderer.switchRow(this, dp, EliteUiComponents.ICON_POWER,
                EliteUiComponents.PAL_INDIGO, title, hint, toggle, true);
    }

    void refreshActionLabels() {
        refreshTimingLabel();
        if (home == null) return;
        int hold = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_POWER_HOLD_ACTION,
                GeminiPowerService.ACTION_GEMINI);
        boolean chat = hold == GeminiPowerService.ACTION_CHATGPT;
        boolean live = hold == GeminiPowerService.ACTION_GEMINI_LIVE;
        int voice = GeminiPowerService.voiceShortcutAction(hold);
        String action = hold == GeminiPowerService.ACTION_OPEN_APP ? PowerAppPicker.label(this, true)
                : L10n.tr(InfoModalsHelper.shortActionName(hold));
        String mode = L10n.tr(InfoModalsHelper.powerLabel(this, hold));
        String launch = L10n.tr(chat ? (GeminiPowerService.chatGptVoiceInApp(this) ? "Start conversation" : "Open panel")
                : live ? "Open Live" : voice == hold ? "Invoke" : "Invoke Gemini");
        if (!action.contentEquals(home.action.getText()) || !launch.contentEquals(home.voice.getText())) {
            home.action.setText(action);
            home.action.setContentDescription(mode + L10n.tr(". Change action"));
            home.voice.setText(launch);
            home.voice.setContentDescription(live ? L10n.tr("Open Gemini Live") : chat ? launch + " ChatGPT"
                    : L10n.tr("Invoke ") + L10n.tr(InfoModalsHelper.shortActionName(voice)));
        }
        home.phoneCommands.setVisibility(chat ? View.VISIBLE : View.GONE);
        if (powerActionSub != null) powerActionSub.setText(mode);
        for (java.util.Map.Entry<String, TextView> row : gestureActions.entrySet()) {
            int value = GeminiPowerService.getPrefInt(this, row.getKey(), GeminiPowerService.ACTION_CTS);
            row.getValue().setText(L10n.tr(InfoModalsHelper.gestureLabel(this, value)));
        }
    }
    /**
     * TAB 2: 3 Switchable Circle to Search Triggers, Hardware Gestures, Audio & QS Tiles
     */
    private View buildGesturesTab() {
        if (modernShellActive) {
            return buildModernGesturesTab();
        }
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        // === SECTION 1: 3 INDEPENDENT & COMBINABLE SCREEN SEARCH TRIGGERS ===
        page.addView(createSectionCaption("Triggers and search · 3 methods"));

        LinearLayout ctsSheet = createMachinedSheet();

        // Trigger 1: Power Button Double-Click (Upgraded deterministic FLAG_SECURE engine + Speed Tuner + 15 Actions)
        ctsSheet.addView(createPowerDoubleClickTriggerSection());
        ctsSheet.addView(createRowDivider(dpInt(16)));

        // Trigger 2: Rear-Shell Double-Tap (Back Tap with Sensitivity selector directly underneath)
        ctsSheet.addView(createBackTapTriggerSection());
        ctsSheet.addView(createRowDivider(dpInt(16)));

        // Trigger 3: Bottom Pill Long-Press (Modular BottomPillUiSection)
        ctsSheet.addView(BottomPillUiSection.build(this, new BottomPillUiSection.HostCallbacks() {
            @Override
            public View createCollapsibleSubToggle(String title, LinearLayout panel, boolean initiallyExpanded) {
                return InfoActivity.this.createCollapsibleSubToggle(title, panel, initiallyExpanded);
            }

            @Override
            public View createRowDivider(int leftMarginPx) {
                return InfoActivity.this.createRowDivider(leftMarginPx);
            }
        }));
        ctsSheet.addView(createRowDivider(dpInt(16)));
        ctsSheet.addView(EdgeVolumeSection.build(this, this::createCollapsibleSubToggle));
        if (RomProfile.isOriginOs(this)) {
            ctsSheet.addView(createRowDivider(dpInt(16)));
            ctsSheet.addView(HomeLoopSection.build(this, this::createCollapsibleSubToggle));
        }
        page.addView(ctsSheet);

        // === SECTION 2: ASSISTANT, AUDIO & SYSTEM SHORTCUTS ===
        LinearLayout sheetSwitches = new LinearLayout(this);
        sheetSwitches.setOrientation(LinearLayout.VERTICAL);
        LinearLayout powerHoldWrap = new LinearLayout(this);
        powerHoldWrap.setOrientation(LinearLayout.VERTICAL);
        powerHoldWrap.setPadding(dpInt(16), dpInt(6), dpInt(16), dpInt(6));
        powerHoldWrap.addView(InfoModalsHelper.createTriggerActionPickerRow(
                this,
                "Power hold (0.5 s)",
                GeminiPowerService.PREF_POWER_HOLD_ACTION,
                GeminiPowerService.ACTION_GEMINI
        ));
        sheetSwitches.addView(powerHoldWrap);
        if (RomProfile.isOriginOs(this)) sheetSwitches.addView(autoPowerRow());
        sheetSwitches.addView(timingRow(false));
        sheetSwitches.addView(createRowDivider(dpInt(16)));
        sheetSwitches.addView(createSwitchRow(
                EliteUiComponents.ICON_HAPTIC,
                "Haptic feedback",
                "Short vibration pulse on invoke",
                GeminiPowerService.PREF_HAPTIC,
                true,
                true
        ));
        sheetSwitches.addView(createSwitchRow(
                EliteUiComponents.ICON_SPEAKER,
                "Voice replies (Auto-TTS)",
                "Automatically read assistant replies aloud",
                GeminiPowerService.PREF_AUTO_TTS,
                true,
                true
        ));
        sheetSwitches.addView(createSwitchRow(
                EliteUiComponents.ICON_POWER,
                "Double power hold",
                "Standard shutdown menu on repeated hold",
                GeminiPowerService.PREF_DOUBLE_POWER_MENU,
                true,
                true
        ));
        sheetSwitches.addView(createSwitchRow(
                EliteUiComponents.ICON_VIEWFINDER,
                "Hook " + RomProfile.getTouchAssistantName(this),
                "Global search instead of Chinese (camera and QR protected)",
                GeminiPowerService.PREF_VTOUCH_CTS,
                true,
                true
        ));
        sheetSwitches.addView(createSheetNavRow(
                EliteUiComponents.ICON_DOUBLE_PRESS,
                "Power button " + RomProfile.getOsShortLabel(this),
                "System power key and gesture parameter",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        RomProfile.openPowerKeySettings(InfoActivity.this);
                    }
                }
        ));
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_SLIDERS,
                "Keys & voice response",
                "Haptics, TTS & power button",
                false,
                sheetSwitches
        ));

        View tileQsGemini = createCompactTileCard(
                EliteUiComponents.ICON_TILE,
                "Voice AI",
                "Voice invoke in the shade",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestAddTile(GeminiTileService.class, "Voice AI");
                    }
                }
        );
        View tileQsCts = createCompactTileCard(
                EliteUiComponents.ICON_SEARCH_LENS,
                "Screen search",
                "Screen search from the shade",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestAddTile(CircleTileService.class, "Screen search");
                    }
                }
        );
        View tileQsAskScreen = createCompactTileCard(
                EliteUiComponents.ICON_SCREEN_ASK,
                "Ask screen",
                "Screenshot straight to the assistant",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestAddTile(AskScreenTileService.class, "Ask screen");
                    }
                }
        );
        View tileQsDns = createCompactTileCard(
                EliteUiComponents.ICON_DNS_SHIELD,
                "Private DNS",
                "Auto ↔ Cloudflare / AdGuard / DoT",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestAddTile(DnsToggleTileService.class, "Private DNS");
                    }
                }
        );
        View tileQsCaffeine = createCompactTileCard(
                EliteUiComponents.ICON_DISPLAY_AMOLED,
                "Caffeine (30 min)",
                "Keep the screen on from the shade",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestAddTile(CaffeineTileService.class, "Caffeine");
                    }
                }
        );
        View tileQsMaster = createCompactTileCard(
                EliteUiComponents.ICON_POWER,
                "Pause / On",
                "Stop all sensors in 1 tap",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestAddTile(MasterToggleTileService.class, "Reroute · Pause");
                    }
                }
        );
        View tileQsMobileNet = createCompactTileCard(
                EliteUiComponents.ICON_RADIO_5G,
                "Network 3G / 4G",
                "Quick 3G / 4G network tile",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestAddTile(MobileNetworkTileService.class, "Network 3G / 4G");
                    }
                }
        );
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_TILE,
                "Shade tiles",
                BuildFlavor.IS_LITE ? "Add quick actions (5)" : "Add quick actions (7)",
                false,
                toolContent(BuildFlavor.IS_LITE
                        ? createCompactGrid2Col(tileQsGemini, tileQsCts, tileQsAskScreen, tileQsMaster, tileQsMobileNet)
                        : createCompactGrid2Col(
                                tileQsGemini, tileQsCts,
                                tileQsAskScreen, tileQsDns,
                                tileQsCaffeine, tileQsMaster,
                                tileQsMobileNet
                        ))
        ));

        sv.addView(page);
        return sv;
    }

    private LinearLayout createPowerDoubleClickTriggerSection() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);

        final boolean initialEnabled = GeminiPowerService.isPrefEnabled(
                this, GeminiPowerService.PREF_WALLET_CTS, true);
        final LinearLayout subPanel = new LinearLayout(this);
        subPanel.setOrientation(LinearLayout.VERTICAL);
        subPanel.setPadding(dpInt(16), dpInt(2), dpInt(16), dpInt(14));
        subPanel.setAlpha(initialEnabled ? 1.0f : 0.80f);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(10));

        if (modernShellActive) {
            row.addView(new EliteUiComponents.ChromaticSquircleIconView(
                    this, EliteUiComponents.ICON_DOUBLE_PRESS, 38, EliteUiComponents.PAL_SAPPHIRE));
        } else {
            row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_DOUBLE_PRESS, 34, true));
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(14), 0, dpInt(12), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText(modernShellActive ? "Double power button press" : "1. Double power press");
        AppTypography.applyRowTitle(tvT);
        col.addView(tvT);

        TextView tvS = new TextView(this);
        if (modernShellActive) registerGestureAction(GeminiPowerService.PREF_WALLET_ACTION, tvS);
        else tvS.setText("Hook " + RomProfile.getWalletName(this) + " · auto-repeat and settings protection");
        AppTypography.applyBody(tvS);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);
        row.addView(col);

        final EliteUiComponents.PrecisionSwitchView sw = new EliteUiComponents.PrecisionSwitchView(this, initialEnabled);
        final Runnable onStateChanged = new Runnable() {
            @Override
            public void run() {
                boolean checked = sw.isChecked();
                GeminiPowerService.setPrefEnabled(InfoActivity.this, GeminiPowerService.PREF_WALLET_CTS, checked);
                updateWalletView();
                GeminiPowerService.performHaptic(InfoActivity.this);
                subPanel.animate().alpha(checked ? 1.0f : 0.80f).setDuration(180L).start();
            }
        };
        sw.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                onStateChanged.run();
            }
        });
        row.addView(sw);

        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.setChecked(!sw.isChecked(), true);
                onStateChanged.run();
            }
        });
        block.addView(row);
        tvWalletWarning = new TextView(this);
        tvWalletWarning.setPadding(dpInt(16), dpInt(8), dpInt(16), dpInt(12));
        tvWalletWarning.setMinHeight(dpInt(48));
        tvWalletWarning.setTextSize(13f);
        tvWalletWarning.setTextColor(EliteUiComponents.COL_LED_AMBER);
        tvWalletWarning.setVisibility(View.GONE);
        tvWalletWarning.setOnClickListener(v -> showWalletHelp());
        block.addView(tvWalletWarning);

        subPanel.addView(InfoModalsHelper.createTriggerActionPickerRow(
                this,
                "Action",
                GeminiPowerService.PREF_WALLET_ACTION,
                GeminiPowerService.ACTION_CTS
        ));
        TextView lockInfo = new TextView(this);
        String unlockText = L10n.tr("Screen search and your chosen app will open after you unlock the phone.");
        if (RomProfile.isColorOs(this)) {
            unlockText += "\n" + L10n.tr("ColorOS requires the built-in wallet card shortcut. If the screen turns off, open Button diagnostics.");
        }
        lockInfo.setText(unlockText);
        AppTypography.applyBody(lockInfo);
        lockInfo.setPadding(dpInt(4), 0, dpInt(4), dpInt(12));
        subPanel.addView(lockInfo);
        LinearLayout diagWell = new LinearLayout(this);
        diagWell.setOrientation(LinearLayout.VERTICAL);
        diagWell.setPadding(dpInt(11), dpInt(9), dpInt(11), dpInt(9));
        LinearLayout.LayoutParams dwLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        dwLp.setMargins(0, 0, 0, dpInt(10));
        diagWell.setLayoutParams(dwLp);
        diagWell.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 12f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                0x22FFFFFF, 0x0EFFFFFF, 0x06FFFFFF
        ));

        tvPowerCtsDiagStatus = new TextView(this);
        boolean walletDisabled = WalletRecovery.warning(cachedWalletState, RomProfile.isColorOs(this));
        tvPowerCtsDiagStatus.setOnClickListener(v -> showWalletHelp());
        updateWalletView();
        refreshWalletAsync();
        tvPowerCtsDiagStatus.setTextSize(11.5f);
        tvPowerCtsDiagStatus.setTypeface(AppTypography.monoMedium(this));
        tvPowerCtsDiagStatus.setTextColor(walletDisabled ? EliteUiComponents.COL_LED_AMBER : EliteUiComponents.COL_PLATINUM);
        tvPowerCtsDiagStatus.setPadding(0, dpInt(3), 0, 0);
        diagWell.addView(tvPowerCtsDiagStatus);

        // FLAG_SECURE Wallet Exit Settle Speed Selector
        LinearLayout spdHead = new LinearLayout(this);
        spdHead.setOrientation(LinearLayout.HORIZONTAL);
        spdHead.setGravity(Gravity.CENTER_VERTICAL);
        spdHead.setPadding(0, dpInt(8), 0, dpInt(7));

        TextView tvSpdLbl = new TextView(this);
        tvSpdLbl.setText("Delay after press");
        tvSpdLbl.setTextSize(11.5f);
        tvSpdLbl.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvSpdLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        spdHead.addView(tvSpdLbl);

        final String[] speedNames = new String[]{"Fast", "Reliable", "Max"};
        int savedSpeed = GeminiPowerService.getPrefInt(
                this, GeminiPowerService.PREF_WALLET_CTS_SPEED, GeminiPowerService.WALLET_SPEED_RELIABLE);
        savedSpeed = Math.max(0, Math.min(2, savedSpeed));

        final TextView tvSpdVal = new TextView(this);
        tvSpdVal.setText(GeminiPowerService.getWalletSpeedLabel(savedSpeed));
        tvSpdVal.setTextSize(11.2f);
        tvSpdVal.setTypeface(AppTypography.medium(this));
        tvSpdVal.setTextColor(EliteUiComponents.COL_GOLD);
        spdHead.addView(tvSpdVal);
        subPanel.addView(spdHead);

        EliteUiComponents.SegmentedChoiceView spdBar = new EliteUiComponents.SegmentedChoiceView(this, speedNames, savedSpeed);
        spdBar.setOnChoiceSelectedListener(new EliteUiComponents.SegmentedChoiceView.OnChoiceSelectedListener() {
            @Override
            public void onChoiceSelected(int index) {
                GeminiPowerService.setPrefInt(InfoActivity.this, GeminiPowerService.PREF_WALLET_CTS_SPEED, index);
                GeminiPowerService.performHaptic(InfoActivity.this);
                tvSpdVal.setText(GeminiPowerService.getWalletSpeedLabel(index));
            }
        });
        subPanel.addView(spdBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpInt(36)
        ));

        // Quick 1-tap Diagnostic & Repair actions row
        LinearLayout utilRow = new LinearLayout(this);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams urLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        urLp.setMargins(0, 0, 0, 0);
        utilRow.setLayoutParams(urLp);

        TextView btnTestCts = createCompactSubActionChip("Search test", true);
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1Lp.setMargins(0, 0, dpInt(5), 0);
        btnTestCts.setLayoutParams(b1Lp);
        btnTestCts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                finish();
                overridePendingTransition(0, 0);
                startActivity(new Intent(InfoActivity.this, ScreenSearchActivity.class));
            }
        });
        utilRow.addView(btnTestCts);

        TextView btnRepairWallet = createCompactSubActionChip("Fix Wallet", false);
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b2Lp.setMargins(dpInt(5), 0, 0, 0);
        btnRepairWallet.setLayoutParams(b2Lp);
        btnRepairWallet.setOnClickListener(v -> {
            HapticEngine.playClick(InfoActivity.this, v);
            showWalletHelp();
        });
        utilRow.addView(btnRepairWallet);
        DetailSection walletTest = new DetailSection(this, "Button diagnostics",
                null, 0, walletDisabled);
        ((LinearLayout.LayoutParams) walletTest.getLayoutParams()).topMargin = dpInt(12);
        walletTest.addDetail(diagWell);
        walletTest.addDetail(utilRow);
        subPanel.addView(walletTest);

        block.addView(createCollapsibleSubToggle(
                modernShellActive ? "Speed and action" : "Speed tuner, diagnostics and action",
                subPanel,
                !modernShellActive && walletDisabled
        ));
        block.addView(subPanel);
        return block;
    }

    private TextView createCompactSubActionChip(String label, boolean accent) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(11.6f);
        tv.setTypeface(AppTypography.semiBold(this));
        tv.setTextColor(accent ? EliteUiComponents.COL_INK : EliteUiComponents.COL_PLATINUM);
        tv.setPadding(dpInt(10), dpInt(9), dpInt(10), dpInt(9));
        tv.setClickable(true);
        tv.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 12f,
                accent ? 0x3A5B95FF : EliteUiComponents.COL_WELL,
                accent ? 0x243B82F6 : 0xCC0D111C,
                accent ? 0x608AB4F8 : 0x26FFFFFF,
                0x14FFFFFF, 0x06FFFFFF
        ));
        EliteUiComponents.attachPressPhysics(tv, 0.96f);
        return tv;
    }

    private LinearLayout createBackTapTriggerSection() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);

        final boolean initialEnabled = GeminiPowerService.isPrefEnabled(
                this, GeminiPowerService.PREF_BACK_TAP_CTS, false);
        final LinearLayout subPanel = new LinearLayout(this);
        subPanel.setOrientation(LinearLayout.VERTICAL);
        subPanel.setPadding(dpInt(16), dpInt(2), dpInt(16), dpInt(14));
        subPanel.setAlpha(initialEnabled ? 1.0f : 0.80f);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(10));

        if (modernShellActive) {
            row.addView(new EliteUiComponents.ChromaticSquircleIconView(
                    this, EliteUiComponents.ICON_BACK_TAP, 38, EliteUiComponents.PAL_AMETHYST));
        } else {
            row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_BACK_TAP, 34, false));
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(14), 0, dpInt(12), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText(modernShellActive ? "Double Back Tap" : "2. Double Back Tap");
        AppTypography.applyRowTitle(tvT);
        col.addView(tvT);

        TextView tvS = new TextView(this);
        if (modernShellActive) registerGestureAction(GeminiPowerService.PREF_BACK_TAP_ACTION, tvS);
        else tvS.setText("Accelerometer + gyroscope · auto-pause when screen is off");
        AppTypography.applyBody(tvS);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);
        row.addView(col);

        final EliteUiComponents.PrecisionSwitchView sw = new EliteUiComponents.PrecisionSwitchView(this, initialEnabled);
        final Runnable onStateChanged = new Runnable() {
            @Override
            public void run() {
                boolean checked = sw.isChecked();
                GeminiPowerService.setPrefEnabled(InfoActivity.this, GeminiPowerService.PREF_BACK_TAP_CTS, checked);
                GeminiPowerService.performHaptic(InfoActivity.this);
                subPanel.animate().alpha(checked ? 1.0f : 0.80f).setDuration(180L).start();
                if (checked) {
                    subPanel.setVisibility(View.VISIBLE);
                }
                GeminiPowerService.reloadTriggerConfigs();
                if (checked && GeminiPowerService.instance == null) {
                    L10n.makeToast(InfoActivity.this, "Enable the service in \"System\" for Back Tap to work", Toast.LENGTH_SHORT).show();
                }
            }
        };
        sw.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                onStateChanged.run();
            }
        });
        row.addView(sw);

        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.setChecked(!sw.isChecked(), true);
                onStateChanged.run();
            }
        });
        block.addView(row);

        subPanel.addView(InfoModalsHelper.createTriggerActionPickerRow(
                this,
                "Action",
                GeminiPowerService.PREF_BACK_TAP_ACTION,
                GeminiPowerService.ACTION_CTS
        ));
        LinearLayout pulseWell = new LinearLayout(this);
        pulseWell.setOrientation(LinearLayout.VERTICAL);
        pulseWell.setPadding(dpInt(11), dpInt(9), dpInt(11), dpInt(10));
        LinearLayout.LayoutParams pwLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        pwLp.setMargins(0, 0, 0, dpInt(10));
        pulseWell.setLayoutParams(pwLp);
        pulseWell.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 12f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                0x22FFFFFF, 0x0EFFFFFF, 0x06FFFFFF
        ));

        LinearLayout pulseHead = new LinearLayout(this);
        pulseHead.setOrientation(LinearLayout.HORIZONTAL);
        pulseHead.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvCalLbl = new TextView(this);
        tvCalLbl.setText("Signal");
        tvCalLbl.setTextSize(11f);
        tvCalLbl.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvCalLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pulseHead.addView(tvCalLbl);

        tvBackTapPulseStatus = new TextView(this);
        tvBackTapPulseStatus.setText(initialEnabled ? "Double-tap the back" : "Enable the gesture to test");
        tvBackTapPulseStatus.setTextSize(10.5f);
        tvBackTapPulseStatus.setTypeface(AppTypography.monoMedium(this));
        tvBackTapPulseStatus.setTextColor(EliteUiComponents.COL_SECONDARY);
        pulseHead.addView(tvBackTapPulseStatus);
        pulseWell.addView(pulseHead);

        FrameLayout track = new FrameLayout(this);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dpInt(99));
        trackBg.setColor(0x32FFFFFF);
        track.setBackground(trackBg);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpInt(6)
        );
        trLp.setMargins(0, dpInt(7), 0, 0);
        track.setLayoutParams(trLp);

        backTapPulseFill = new View(this);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dpInt(99));
        fillBg.setColor(EliteUiComponents.COL_ACCENT);
        backTapPulseFill.setBackground(fillBg);
        track.addView(backTapPulseFill, new FrameLayout.LayoutParams(dpInt(6), FrameLayout.LayoutParams.MATCH_PARENT));
        pulseWell.addView(track);

        // Sensitivity selector directly under the live meter
        LinearLayout sensHead = new LinearLayout(this);
        sensHead.setOrientation(LinearLayout.HORIZONTAL);
        sensHead.setGravity(Gravity.CENTER_VERTICAL);
        sensHead.setPadding(0, dpInt(8), 0, dpInt(7));

        TextView tvSensLabel = new TextView(this);
        tvSensLabel.setText("Sensitivity");
        tvSensLabel.setTextSize(11.5f);
        tvSensLabel.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvSensLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        sensHead.addView(tvSensLabel);

        final String[] sensNames = new String[]{"Low", "Medium", "Tall"};
        int savedSens = GeminiPowerService.getPrefInt(
                this, GeminiPowerService.PREF_BACK_TAP_SENSITIVITY, BackTapDetector.SENSITIVITY_MEDIUM);
        savedSens = Math.max(0, Math.min(2, savedSens));

        final TextView tvSensVal = new TextView(this);
        tvSensVal.setText(sensNames[savedSens]);
        tvSensVal.setTextSize(11.5f);
        tvSensVal.setTypeface(AppTypography.medium());
        tvSensVal.setTextColor(EliteUiComponents.COL_GOLD);
        sensHead.addView(tvSensVal);
        subPanel.addView(sensHead);

        EliteUiComponents.SegmentedChoiceView sensBar = new EliteUiComponents.SegmentedChoiceView(this, sensNames, savedSens);
        sensBar.setOnChoiceSelectedListener(new EliteUiComponents.SegmentedChoiceView.OnChoiceSelectedListener() {
            @Override
            public void onChoiceSelected(int index) {
                GeminiPowerService.setPrefInt(InfoActivity.this, GeminiPowerService.PREF_BACK_TAP_SENSITIVITY, index);
                GeminiPowerService.performHaptic(InfoActivity.this);
                tvSensVal.setText(sensNames[index]);
                GeminiPowerService.reloadTriggerConfigs();
            }
        });
        subPanel.addView(sensBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpInt(36)
        ));

        DetailSection sensorTest = new DetailSection(this, "Test sensor");
        ((LinearLayout.LayoutParams) sensorTest.getLayoutParams()).topMargin = dpInt(12);
        sensorTest.addDetail(pulseWell);
        subPanel.addView(sensorTest);
        block.addView(createCollapsibleSubToggle(
                modernShellActive ? "Calibration and action" : "Gesture calibration and action",
                subPanel,
                !modernShellActive && initialEnabled
        ));
        block.addView(subPanel);
        return block;
    }

    private View buildModernGesturesTab() {
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        LinearLayout gestures = createMachinedSheet();
        LinearLayout power = ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_POWER, EliteUiComponents.PAL_SAPPHIRE,
                "Power hold · 0.5 s", "", true, this::pickPowerAction);
        powerActionSub = findSubtitleTextView(power);
        gestures.addView(power);
        if (RomProfile.isOriginOs(this)) gestures.addView(autoPowerRow());
        gestures.addView(timingRow(true));
        gestures.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_VOICE_WAVE, EliteUiComponents.PAL_EMERALD,
                "Voice Launch", BuildFlavor.IS_LITE
                        ? "Voice launch via Hi Jovi"
                        : "Say \"Hey Reroute\" or Hi Jovi", true, v -> {
                    HapticEngine.playClick(this, v);
                    startActivity(new Intent(this, WakeWordActivity.class));
                }));
        gestures.addView(createPowerDoubleClickTriggerSection());
        gestures.addView(createRowDivider(dpInt(68)));
        gestures.addView(createBackTapTriggerSection());
        gestures.addView(createRowDivider(dpInt(68)));
        gestures.addView(BottomPillUiSection.build(this, new BottomPillUiSection.HostCallbacks() {
            @Override
            public View createCollapsibleSubToggle(String title, LinearLayout panel, boolean initiallyExpanded) {
                return InfoActivity.this.createCollapsibleSubToggle(title, panel, initiallyExpanded);
            }

            @Override
            public View createRowDivider(int leftMarginPx) {
                return InfoActivity.this.createRowDivider(leftMarginPx);
            }
        }));
        gestures.addView(createRowDivider(dpInt(68)));
        gestures.addView(EdgeVolumeSection.build(this, this::createCollapsibleSubToggle));
        if (RomProfile.isOriginOs(this)) {
            gestures.addView(createRowDivider(dpInt(68)));
            gestures.addView(HomeLoopSection.build(this, this::createCollapsibleSubToggle));
        }
        page.addView(gestures);

        LinearLayout sheetSwitches = new LinearLayout(this);
        sheetSwitches.setOrientation(LinearLayout.VERTICAL);
        sheetSwitches.addView(ModernShellRenderer.createChromaticSwitchRow(
                this, dp, EliteUiComponents.ICON_HAPTIC, EliteUiComponents.PAL_CORAL,
                "Vibration", "When the gesture triggers",
                GeminiPowerService.PREF_HAPTIC, true, true));
        sheetSwitches.addView(ModernShellRenderer.createChromaticSwitchRow(
                this, dp, EliteUiComponents.ICON_SPEAKER, EliteUiComponents.PAL_AMBER,
                "Speak replies", "Read replies aloud",
                GeminiPowerService.PREF_AUTO_TTS, true, true));
        sheetSwitches.addView(ModernShellRenderer.createChromaticSwitchRow(
                this, dp, EliteUiComponents.ICON_POWER, EliteUiComponents.PAL_ROSE,
                "Power menu", "Hold again to shut down",
                GeminiPowerService.PREF_DOUBLE_POWER_MENU, true, true));
        sheetSwitches.addView(ModernShellRenderer.createChromaticSwitchRow(
                this, dp, EliteUiComponents.ICON_VIEWFINDER, EliteUiComponents.PAL_AMETHYST,
                "Hook " + RomProfile.getTouchAssistantName(this),
                "Global search instead of the system one",
                GeminiPowerService.PREF_VTOUCH_CTS, true, true));
        sheetSwitches.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_DOUBLE_PRESS, EliteUiComponents.PAL_INDIGO,
                "Power key " + RomProfile.getOsShortLabel(this),
                "System button parameters",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        RomProfile.openPowerKeySettings(InfoActivity.this);
                    }
                }
        ));
        sheetSwitches.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp,
                EliteUiComponents.ICON_VOICE_WAVE,
                EliteUiComponents.PAL_INDIGO,
                "Voice " + RomProfile.getVoiceAssistantName(this),
                "Key and wake-up " + RomProfile.getOsShortLabel(this),
                RomProfile.isOriginOs(this),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        if (!RomProfile.openVoiceWakeupSettings(InfoActivity.this)) {
                            showObsidianBanner("Open the assistant settings manually", false);
                        }
                    }
                }
        ));
        if (RomProfile.isOriginOs(this)) {
            sheetSwitches.addView(ModernShellRenderer.createChromaticSheetNavRow(
                    this, dp,
                    EliteUiComponents.ICON_POWER,
                    EliteUiComponents.PAL_EMERALD,
                    "BlueLM · Power Button (X300 Pro / X500 Pro Max)",
                    "Auto-enable \"Using the power button\" (left action key)",
                    false,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            HapticEngine.playClick(InfoActivity.this, v);
                            BlueLmPowerWakeupEngine.startAutoEnable(InfoActivity.this, null);
                        }
                    }
            ));
        }
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_SLIDERS, EliteUiComponents.PAL_SAPPHIRE,
                "Advanced", "Vibration, voice and system buttons", false, sheetSwitches));
        View tileQsGemini = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_TILE, EliteUiComponents.PAL_EMERALD,
                "Voice AI", "Voice invoke from the shade", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestAddTile(GeminiTileService.class, "Voice AI"); }
                });
        View tileQsCts = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_SEARCH_LENS, EliteUiComponents.PAL_SAPPHIRE,
                "Screen search", "Circle to Search in the shade", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestAddTile(CircleTileService.class, "Screen search"); }
                });
        View tileQsAskScreen = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_SCREEN_ASK, EliteUiComponents.PAL_AMETHYST,
                "Ask screen", "Screenshot straight to AI", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestAddTile(AskScreenTileService.class, "Ask screen"); }
                });
        View tileQsDns = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_DNS_SHIELD, EliteUiComponents.PAL_CYAN,
                "Private DNS", "Auto ↔ Cloudflare / AdGuard / DoT", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestAddTile(DnsToggleTileService.class, "Private DNS"); }
                });
        View tileQsCaffeine = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_DISPLAY_AMOLED, EliteUiComponents.PAL_AMBER,
                "Caffeine 30 min", "Keep the screen on from the shade", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestAddTile(CaffeineTileService.class, "Caffeine"); }
                });
        View tileQsMaster = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_POWER, EliteUiComponents.PAL_CORAL,
                "Pause / On", "Stop sensors in 1 tap", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestAddTile(MasterToggleTileService.class, "Reroute · Pause"); }
                });
        View tileQsMobileNet = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_RADIO_5G, EliteUiComponents.PAL_INDIGO,
                "Network 3G / 4G", "Quick 3G / 4G network tile", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestAddTile(MobileNetworkTileService.class, "Network 3G / 4G"); }
                });
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_TILE, EliteUiComponents.PAL_SAPPHIRE,
                "Shade tiles", "Add quick actions", false,
                toolContent(BuildFlavor.IS_LITE
                        ? createCompactGrid2Col(tileQsGemini, tileQsCts, tileQsAskScreen, tileQsMaster, tileQsMobileNet)
                        : createCompactGrid2Col(tileQsGemini, tileQsCts, tileQsAskScreen,
                                tileQsDns, tileQsCaffeine, tileQsMaster, tileQsMobileNet))));

        sv.addView(page);
        return sv;
    }

    /**
     * TAB 3: Dedicated OriginOS Pro Lab — compact categorized hub for all Vivo / OriginOS power tools.
     */
    private View buildLabTab() {
        if (BuildFlavor.IS_LITE) {
            return buildLiteToolsTab();
        }
        if (modernShellActive) {
            return buildModernLabTab();
        }
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        page.addView(ModernShellRenderer.buildStyleStudioShowcaseCard(this, dp, true, REQUEST_PERSONALIZATION));
        // Compact Live Hardware Telemetry Bar (1 tap opens live Charging & Hardware Monitor)
        LinearLayout liveStrip = createMachinedSheet();
        liveStrip.setClickable(true);
        EliteUiComponents.attachPressPhysics(liveStrip, 0.98f);
        liveStrip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                OriginOsLabDialogs.showBatteryHardwareDialog(InfoActivity.this);
            }
        });

        LinearLayout stripRow = new LinearLayout(this);
        stripRow.setOrientation(LinearLayout.HORIZONTAL);
        stripRow.setPadding(dpInt(12), dpInt(14), dpInt(12), dpInt(14));

        tvLabBatVal = new TextView(this);
        stripRow.addView(createTelemetryCell("Battery", tvLabBatVal, null));
        stripRow.addView(createVerticalHairline());

        tvLabRamVal = new TextView(this);
        stripRow.addView(createTelemetryCell("Free RAM", tvLabRamVal, null));
        stripRow.addView(createVerticalHairline());

        tvLabHzVal = new TextView(this);
        stripRow.addView(createTelemetryCell("Screen / DNS", tvLabHzVal, null));
        liveStrip.addView(stripRow);
        page.addView(liveStrip);

        // SECTION 1: Network, DNS & Push (collapsible)
        LinearLayout netClassicBox = new LinearLayout(this);
        netClassicBox.setOrientation(LinearLayout.VERTICAL);
        netClassicBox.addView(createPrivateDnsRow());

        View tileCloudDiag = createCompactTileCard(
                EliteUiComponents.ICON_CLOUD_DIAG,
                "Network diagnostics",
                "DNS / TLS / HTTPS audit",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showAiCloudDiagnosticsDialog(InfoActivity.this, new Runnable() {
                            @Override
                            public void run() {
                                refreshLabMiniDashboard();
                            }
                        });
                    }
                }
        );
        View tileRadar = createCompactTileCard(
                EliteUiComponents.ICON_PING_RADAR,
                "Radar 443 + DoT",
                "TCP & port 853 ping",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showNetworkRadarDialog(InfoActivity.this);
                    }
                }
        );
        View tileAgps = createCompactTileCard(
                EliteUiComponents.ICON_GPS_SAT,
                "A-GPS and XTRA",
                "Satellites without Shizuku",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        openAgpsDialogWithPermission();
                    }
                }
        );
        View tilePush = createCompactTileCard(
                EliteUiComponents.ICON_BELL_BOOST,
                "Push & Permissions",
                "Any apps · background & net",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showPushBoosterDialog(InfoActivity.this);
                    }
                }
        );
        netClassicBox.addView(toolContent(createCompactGrid2Col(
                tileCloudDiag, tileRadar,
                tileAgps, tilePush
        )));
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_DNS_SHIELD,
                "Network and notifications",
                "Private DNS, pushes, diagnostics & GPS",
                false,
                netClassicBox
        ));

        // SECTION 2: Hardware, Display & OriginOS Tweak Grid (collapsible)

        View tileBattery = createCompactTileCard(
                EliteUiComponents.ICON_BATTERY_BOLT,
                "Charging + Chart",
                "USB-C W, peaks, cycles",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showBatteryHardwareDialog(InfoActivity.this);
                    }
                }
        );
        View tileDisplay = createCompactTileCard(
                EliteUiComponents.ICON_SPEED_120,
                "120 Hz & DPI",
                "Animations 0.5x, timeout",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showDisplayTunerDialog(InfoActivity.this);
                    }
                }
        );
        View tileAmoled = createCompactTileCard(
                EliteUiComponents.ICON_DISPLAY_AMOLED,
                "AMOLED tester",
                "5% gray, PWM, dead px",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showAmoledTesterDialog(InfoActivity.this);
                    }
                }
        );
        View tileTurbo = createCompactTileCard(
                EliteUiComponents.ICON_BROOM_TURBO,
                "Turbo cache and ART",
                "Trim Caches and dexopt",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showTurboCleanupDialog(InfoActivity.this);
                    }
                }
        );
        View tileHaptics = createCompactTileCard(
                EliteUiComponents.ICON_HAPTIC,
                "X-Axis Studio",
                "6 vibration motor profiles",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showHapticsStudioDialog(InfoActivity.this);
                    }
                }
        );
        View tileMenus = createCompactTileCard(
                EliteUiComponents.ICON_RADIO_5G,
                "Hidden 5G menus",
                "CIT, LTE/NR, power",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showHiddenMenusDialog(InfoActivity.this);
                    }
                }
        );
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_DISPLAY_AMOLED,
                "Hardware, display and tuning",
                "Charging, 120 Hz, AMOLED, cache & firmware",
                false,
                toolContent(FirmwareGuide.entry(this), createCompactGrid2Col(
                        tileBattery, tileDisplay,
                        tileAmoled, tileTurbo,
                        tileHaptics, tileMenus
                ))
        ));

        // SECTION 3: OriginOS Optimization & Anti-Brick Protection (collapsible)
        LinearLayout optSheet = new LinearLayout(this);
        optSheet.setOrientation(LinearLayout.VERTICAL);
        tvDebloatSub = new TextView(this);
        if (RomProfile.isOriginOs(this)) {
            optSheet.addView(ModernShellRenderer.createChromaticSheetNavRow(this,dp,
                    EliteUiComponents.ICON_LAYERS,EliteUiComponents.PAL_SAPPHIRE,
                    "Regional apps","Remove and disable one by one",true,
                    v -> startActivity(new Intent(this,GlobalReviewActivity.class))));
            optSheet.addView(createRowDivider(dpInt(64)));
        }
        optSheet.addView(createDebloatNavRow());
        optSheet.addView(createRowDivider(dpInt(64)));
        tvBlacklistSub = new TextView(this);
        optSheet.addView(createBlacklistNavRow());
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_LOCK_SHIELD,
                "Apps & cleanup",
                "Regional packages & exclusions",
                false,
                optSheet
        ));

        // SECTION 4: 3D Atmosphere, Shell Skin & Glass Materials (collapsible)
        LinearLayout classicSwatchWrap = ModernShellRenderer.buildShellSwatchGrid(
                this, dp, new ModernShellRenderer.OnShellModeSelectedListener() {
                    @Override
                    public void onShellModeSelected(String mode) {
                        applyUiShellModeAndReload(mode);
                    }
                });
        LinearLayout.LayoutParams cswLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cswLp.setMargins(dpInt(10), dpInt(10), dpInt(10), dpInt(6));
        classicSwatchWrap.setLayoutParams(cswLp);

        LinearLayout styleContent = new LinearLayout(this);
        styleContent.setOrientation(LinearLayout.VERTICAL);
        styleContent.addView(classicSwatchWrap);
        styleContent.addView(createPersonalizationRow());
        styleContent.addView(createRowDivider(dpInt(16)));
        styleContent.addView(createThemeSelectorRow());
        styleContent.addView(createRowDivider(dpInt(16)));
        styleContent.addView(createGlassStudioRow());

        int curBg = getSavedBgTheme();
        int curGlass = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_GLASS_PRESET, EliteUiComponents.GLASS_BALANCED);
        String themeLbl = getBgThemeDisplayName(curBg);
        String glassLbl = (curGlass == EliteUiComponents.GLASS_LIGHT) ? "Light"
                : (curGlass == EliteUiComponents.GLASS_CONTRAST ? "Contrast" : "Balanced");
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_PALETTE_GLASS,
                "Appearance",
                "Style Studio · " + themeLbl + " · " + glassLbl,
                getIntent() != null && getIntent().getBooleanExtra(EXTRA_LAB_STYLE_OPEN, false),
                styleContent
        ));
        labStyleContent = styleContent;

        sv.addView(page);
        labScrollView = sv;
        attachScrollRestore(sv, getIntent() != null ? getIntent().getIntExtra(EXTRA_LAB_SCROLL_Y, 0) : 0);
        return sv;
    }

    private void attachScrollRestore(final ScrollView sv, final int restoreY) {
        if (restoreY <= 0 || sv == null) return;
        sv.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            private int tries = 0;
            @Override public void onGlobalLayout() {
                View child = sv.getChildAt(0);
                if (child != null && child.getHeight() > 0 && sv.getHeight() > 0) {
                    sv.scrollTo(0, restoreY);
                    if (sv.getScrollY() >= restoreY - 2 || ++tries > 6) {
                        sv.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    }
                }
            }
        });
    }

    private LinearLayout toolContent(View... children) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dpInt(10), dpInt(10), dpInt(10), dpInt(10));
        for (View child : children) content.addView(child);
        return content;
    }

    private View buildLiteToolsTab() {
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        // 1. Push & Permissions (Anti-Sleep)
        LinearLayout pushCard = createMachinedSheet();
        pushCard.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp,
                EliteUiComponents.ICON_BELL_BOOST, EliteUiComponents.PAL_AMBER,
                "Push & Permissions (Anti-Sleep)",
                "Active / Inactive · Autostart & rollback",
                true,
                v -> {
                    HapticEngine.playClick(InfoActivity.this, v);
                    OriginOsLabDialogs.showPushBoosterDialog(InfoActivity.this);
                }
        ));
        pushCard.addView(ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_VOICE_WAVE, EliteUiComponents.PAL_SAPPHIRE,
                "Tools", "Super Pocket · APK · Mic · Offline Photo", true,
                v -> startActivity(new Intent(this, DeviceToolsActivity.class))));
        pushCard.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp,
                EliteUiComponents.ICON_BELL_BOOST, EliteUiComponents.PAL_AMETHYST,
                "Icon badges",
                "App & clone icon counters",
                false,
                v -> {
                    HapticEngine.playClick(InfoActivity.this, v);
                    startActivity(new Intent(InfoActivity.this, IconBadgesActivity.class));
                }
        ));
        page.addView(pushCard);

        // 2. Debloat / Junk cleanup
        LinearLayout optSheet = new LinearLayout(this);
        optSheet.setOrientation(LinearLayout.VERTICAL);
        tvDebloatSub = new TextView(this);
        if (RomProfile.isOriginOs(this)) {
            optSheet.addView(ModernShellRenderer.createChromaticSheetNavRow(
                    this, dp,
                    EliteUiComponents.ICON_LAYERS, EliteUiComponents.PAL_SAPPHIRE,
                    "Regional apps",
                    "Remove and disable one by one",
                    true,
                    v -> startActivity(new Intent(this, GlobalReviewActivity.class))
            ));
            optSheet.addView(createRowDivider(dpInt(64)));
        }
        optSheet.addView(createDebloatNavRow());
        optSheet.addView(createRowDivider(dpInt(64)));
        tvBlacklistSub = new TextView(this);
        optSheet.addView(createBlacklistNavRow());
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(
                this, dp,
                EliteUiComponents.ICON_BROOM_TURBO, EliteUiComponents.PAL_LIME,
                "Safe debloater",
                "ROM debloat & protected apps",
                true,
                optSheet,
                this::refreshAppAudit
        ));

        // 3. Compact system helpers (3G/4G, clock_seconds, Vivo offline AI models & BlueLM power button)
        LinearLayout quickSheet = createMachinedSheet();
        quickSheet.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp,
                EliteUiComponents.ICON_RADIO_5G, EliteUiComponents.PAL_INDIGO,
                "3G / 4G Switcher",
                "Mobile network mode selector (MobileNetworkActivity)",
                true,
                v -> {
                    HapticEngine.playClick(InfoActivity.this, v);
                    OriginOsTweaksEngine.launchHiddenMenu(InfoActivity.this, OriginOsTweaksEngine.MENU_MOBILE_NETWORK_3G_4G);
                }
        ));
        EliteUiComponents.PrecisionSwitchView swClockSec = new EliteUiComponents.PrecisionSwitchView(
                this, OriginOsTweaksEngine.isClockSecondsEnabled(this)
        );
        swClockSec.setOnToggleListener(checked -> {
            GeminiPowerService.performHaptic(InfoActivity.this);
            if (!OriginOsTweaksEngine.setClockSecondsEnabled(InfoActivity.this, checked)) {
                L10n.makeToast(InfoActivity.this, "WRITE_SECURE_SETTINGS or Shizuku required", Toast.LENGTH_LONG).show();
            }
        });
        quickSheet.addView(ModernShellRenderer.switchRow(
                this, dp,
                EliteUiComponents.ICON_DISPLAY_AMOLED, EliteUiComponents.PAL_CYAN,
                "Status bar clock seconds",
                "HH:MM:SS clock format (clock_seconds)",
                swClockSec,
                RomProfile.isOriginOs(this)
        ));
        if (RomProfile.isOriginOs(this)) {
            quickSheet.addView(ModernShellRenderer.createChromaticSheetNavRow(
                    this, dp,
                    EliteUiComponents.ICON_POWER, EliteUiComponents.PAL_EMERALD,
                    "BlueLM · Power Button (X300 Pro / X500 Pro Max)",
                    "Auto-enable \"Using the power button\"",
                    false,
                    v -> {
                        HapticEngine.playClick(InfoActivity.this, v);
                        BlueLmPowerWakeupEngine.startAutoEnable(InfoActivity.this, null);
                    }
            ));
        }
        page.addView(quickSheet);

        if (RomProfile.isOriginOs(this)) {
            LinearLayout vivoUnbanSheet = createMachinedSheet();
            addVivoUnbanRows(vivoUnbanSheet);
            page.addView(vivoUnbanSheet);
        }

        sv.addView(page);
        labScrollView = sv;
        return sv;
    }

    private View buildModernLabTab() {
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        ModernShellRenderer.StudioHeroRefs studio =
                ModernShellRenderer.buildModernAiStudioHeroCard(this, dp);
        tvEraserBadge = studio.tvBadge;
        tvEraserStatusSub = studio.tvStatusSub;
        LinearLayout photoContent = new LinearLayout(this);
        photoContent.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        phLp.setMargins(dpInt(10), dpInt(10), dpInt(10), dpInt(10));
        studio.card.setLayoutParams(phLp);
        photoContent.addView(studio.card);
        if (RomProfile.isOriginOs(this)) {
            LinearLayout vivoUnbanSheet = createMachinedSheet();
            addVivoUnbanRows(vivoUnbanSheet);
            LinearLayout.LayoutParams vuLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            vuLp.setMargins(dpInt(10), 0, dpInt(10), dpInt(10));
            vivoUnbanSheet.setLayoutParams(vuLp);
            photoContent.addView(vivoUnbanSheet);
        }
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(
                this, dp, EliteUiComponents.ICON_PROMPT_SPARK, EliteUiComponents.PAL_ROSE,
                "AI Photo Studio", "Eraser, passers-by, blur & background", false, photoContent));

        LinearLayout swatchGrid = ModernShellRenderer.buildShellSwatchGrid(
                this, dp, new ModernShellRenderer.OnShellModeSelectedListener() {
                    @Override
                    public void onShellModeSelected(String mode) {
                        applyUiShellModeAndReload(mode);
                    }
                });
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        swLp.setMargins(dpInt(10), dpInt(10), dpInt(10), dpInt(8));
        swatchGrid.setLayoutParams(swLp);

        LinearLayout styleContent = new LinearLayout(this);
        styleContent.setOrientation(LinearLayout.VERTICAL);
        LinearLayout studioCardInner = ModernShellRenderer.buildStyleStudioShowcaseCard(this, dp, false, REQUEST_PERSONALIZATION);
        LinearLayout.LayoutParams scInLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        scInLp.setMargins(dpInt(10), dpInt(10), dpInt(10), dpInt(4));
        studioCardInner.setLayoutParams(scInLp);
        styleContent.addView(studioCardInner);
        styleContent.addView(swatchGrid);
        styleContent.addView(createThemeSelectorRow());
        styleContent.addView(createRowDivider(dpInt(16)));
        styleContent.addView(createGlassStudioRow());

        int curBg = getSavedBgTheme();
        int curGlass = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_GLASS_PRESET, EliteUiComponents.GLASS_BALANCED);
        String themeLbl = getBgThemeDisplayName(curBg);
        String glassLbl = (curGlass == EliteUiComponents.GLASS_LIGHT) ? "Light"
                : (curGlass == EliteUiComponents.GLASS_CONTRAST ? "Contrast" : "Balanced");
        LinearLayout styleCollapsible = ModernShellRenderer.createChromaticCollapsibleSheet(
                this, dp, EliteUiComponents.ICON_PALETTE_GLASS, EliteUiComponents.PAL_AMETHYST,
                "Appearance",
                "Style Studio · " + themeLbl + " · " + glassLbl,
                getIntent() != null && getIntent().getBooleanExtra(EXTRA_LAB_STYLE_OPEN, false), styleContent);
        labStyleContent = styleContent;
        if (styleCollapsible.getTag() instanceof TextView) {
            tvStyleSheetSub = (TextView) styleCollapsible.getTag();
        }
        page.addView(styleCollapsible);

        // SECTION 2: Interactive Live Hardware Telemetry HUD (1 tap opens live Charging & Hardware Monitor)
        LinearLayout liveStrip = new LinearLayout(this);
        liveStrip.setOrientation(LinearLayout.VERTICAL);
        EliteUiComponents.BentoAtmosphereDrawable.attach(
                liveStrip, dp, EliteUiComponents.COL_CARD_RADIUS_DP,
                EliteUiComponents.PAL_CYAN[2], 0.50f, 0.0f, 0.22f);
        liveStrip.setClickable(true);
        EliteUiComponents.attachPressPhysics(liveStrip, 0.97f);
        liveStrip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                OriginOsLabDialogs.showBatteryHardwareDialog(InfoActivity.this);
            }
        });
        LinearLayout.LayoutParams lsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lsLp.setMargins(0, dpInt(2), 0, dpInt(4));
        liveStrip.setLayoutParams(lsLp);

        LinearLayout stripRow = new LinearLayout(this);
        stripRow.setOrientation(LinearLayout.HORIZONTAL);
        stripRow.setPadding(dpInt(12), dpInt(14), dpInt(12), dpInt(14));
        tvLabBatVal = new TextView(this);
        stripRow.addView(createTelemetryCell("Battery", tvLabBatVal, null));
        stripRow.addView(createVerticalHairline());
        tvLabRamVal = new TextView(this);
        stripRow.addView(createTelemetryCell("Free RAM", tvLabRamVal, null));
        stripRow.addView(createVerticalHairline());
        tvLabHzVal = new TextView(this);
        stripRow.addView(createTelemetryCell("Screen / DNS", tvLabHzVal, null));
        liveStrip.addView(stripRow);

        View tileCloudDiag = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_CLOUD_DIAG, EliteUiComponents.PAL_SAPPHIRE,
                "Network diagnostics", "DNS, TLS and HTTPS", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showAiCloudDiagnosticsDialog(InfoActivity.this, new Runnable() {
                            @Override public void run() { refreshLabMiniDashboard(); }
                        });
                    }
                });
        View tileRadar = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_PING_RADAR, EliteUiComponents.PAL_CYAN,
                "Port check", "HTTPS and DNS over TLS", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showNetworkRadarDialog(InfoActivity.this);
                    }
                });
        View tileAgps = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_GPS_SAT, EliteUiComponents.PAL_EMERALD,
                "A-GPS and XTRA", "Satellites without Shizuku", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        openAgpsDialogWithPermission();
                    }
                });
        View tilePush = ModernShellRenderer.createChromaticTileCard(
                this, dp, EliteUiComponents.ICON_BELL_BOOST, EliteUiComponents.PAL_AMBER,
                "Push & Permissions",
                "Any apps · background & net",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showPushBoosterDialog(InfoActivity.this);
                    }
                });
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_DNS_SHIELD, EliteUiComponents.PAL_SAPPHIRE,
                "Network and notifications", "Private DNS, diagnostics and GPS", false,
                toolContent(createPrivateDnsRow(), createCompactGrid2Col(tileCloudDiag, tileRadar, tileAgps, tilePush))));
        View tileBattery = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_BATTERY_BOLT, EliteUiComponents.PAL_AMBER,
                "Charging and battery", "Power and chart", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showBatteryHardwareDialog(InfoActivity.this);
                    }
                });
        View tileDisplay = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_SPEED_120, EliteUiComponents.PAL_SAPPHIRE,
                "Screen and animations", "Refresh rate and scale", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showDisplayTunerDialog(InfoActivity.this);
                    }
                });
        View tileAmoled = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_DISPLAY_AMOLED, EliteUiComponents.PAL_ROSE,
                "AMOLED tester", "5% gray, PWM, dead px", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showAmoledTesterDialog(InfoActivity.this);
                    }
                });
        View tileTurbo = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_BROOM_TURBO, EliteUiComponents.PAL_LIME,
                "Turbo cache and ART", "Trim Caches and dexopt", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showTurboCleanupDialog(InfoActivity.this);
                    }
                });
        View tileHaptics = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_HAPTIC, EliteUiComponents.PAL_CORAL,
                "Vibration", "Response check", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showHapticsStudioDialog(InfoActivity.this);
                    }
                });
        View tileMenus = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_RADIO_5G, EliteUiComponents.PAL_INDIGO,
                "Hidden 5G menus", "CIT, LTE/NR, power", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showHiddenMenusDialog(InfoActivity.this);
                    }
                });
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_DISPLAY_AMOLED, EliteUiComponents.PAL_SAPPHIRE,
                "Device", "Display, battery, firmware & haptics", false,
                toolContent(liveStrip, FirmwareGuide.entry(this),
                        createCompactGrid2Col(tileBattery, tileDisplay, tileAmoled, tileTurbo, tileHaptics, tileMenus))));

        LinearLayout optSheet = new LinearLayout(this);
        optSheet.setOrientation(LinearLayout.VERTICAL);
        tvDebloatSub = new TextView(this);
        if (RomProfile.isOriginOs(this)) {
            optSheet.addView(ModernShellRenderer.createChromaticSheetNavRow(this,dp,
                    EliteUiComponents.ICON_LAYERS,EliteUiComponents.PAL_SAPPHIRE,
                    "Regional apps","Remove and disable one by one",true,
                    v -> startActivity(new Intent(this,GlobalReviewActivity.class))));
            optSheet.addView(createRowDivider(dpInt(64)));
        }
        optSheet.addView(createDebloatNavRow());
        optSheet.addView(createRowDivider(dpInt(68)));
        tvBlacklistSub = new TextView(this);
        optSheet.addView(createBlacklistNavRow());
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_LOCK_SHIELD, EliteUiComponents.PAL_SAPPHIRE,
                "Apps", "App disabling and exclusions", false, optSheet, this::refreshAppAudit));

        sv.addView(page);
        labScrollView = sv;
        final int restoreY = getIntent() != null ? getIntent().getIntExtra(EXTRA_LAB_SCROLL_Y, 0) : 0;
        if (restoreY > 0) {
            sv.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                private int tries = 0;
                @Override public void onGlobalLayout() {
                    View child = labScrollView.getChildAt(0);
                    if (child != null && child.getHeight() > 0 && labScrollView.getHeight() > 0) {
                        labScrollView.scrollTo(0, restoreY);
                        if (labScrollView.getScrollY() >= restoreY - 2 || ++tries > 6) {
                            labScrollView.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        }
                    }
                }
            });
        }
        return sv;
    }

    private LinearLayout createPermissionAlertCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpInt(14), dpInt(12), dpInt(14), dpInt(12));
        card.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 16f, 0xCC1E1610, 0xCC140F0B,
                0x66FBBF24, 0x26FFFFFF, 0x16FFFFFF
        ));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 0, dpInt(12));
        card.setLayoutParams(lp);
        card.setVisibility(View.GONE);
        return card;
    }

    private View buildOverlayPermissionBanner() {
        LinearLayout card = createPermissionAlertCard();
        TextView title = new TextView(this);
        title.setText(L10n.tr("Floating windows are off"));
        title.setTypeface(AppTypography.semiBold(this));
        title.setTextColor(EliteUiComponents.COL_LED_AMBER);
        title.setTextSize(15f);
        card.addView(title);

        TextView hint = new TextView(this);
        hint.setText(L10n.tr(OverlayPermission.guidance(RomProfile.isOriginOs(this))));
        hint.setTextSize(13f);
        hint.setTextColor(EliteUiComponents.COL_PLATINUM);
        hint.setPadding(0, dpInt(5), 0, dpInt(10));
        card.addView(hint);

        TextView open = createDialogPillButton(L10n.tr(OverlayPermission.GRANT), true);
        open.setMinHeight(dpInt(48));
        open.setOnClickListener(v -> {
            HapticEngine.playClick(this, v);
            OverlayPermission.openSettings(this);
        });
        card.addView(open);
        overlayPermissionBanner = card;
        card.setVisibility(OverlayPermission.granted(this) ? View.GONE : View.VISIBLE);
        return card;
    }

    private View buildGestureServiceBanner() {
        LinearLayout card = createPermissionAlertCard();

        TextView tvTitle = new TextView(this);
        tvTitle.setText("Gesture service disconnected");
        tvTitle.setTextSize(13.2f);
        tvTitle.setTypeface(AppTypography.semiBold(this));
        tvTitle.setTextColor(EliteUiComponents.COL_LED_AMBER);
        card.addView(tvTitle);

        gestureServiceHint = new TextView(this);
        gestureServiceHint.setTextSize(11.6f);
        gestureServiceHint.setTextColor(EliteUiComponents.COL_PLATINUM);
        gestureServiceHint.setPadding(0, dpInt(4), 0, dpInt(9));
        card.addView(gestureServiceHint);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView openGestureSettings = new TextView(this);
        openGestureSettings.setText("Accessibility");
        openGestureSettings.setTextSize(12f);
        openGestureSettings.setTypeface(AppTypography.semiBold(this));
        openGestureSettings.setTextColor(0xFF0A0D14);
        openGestureSettings.setPadding(dpInt(13), dpInt(7), dpInt(13), dpInt(7));
        GradientDrawable primBg = new GradientDrawable();
        primBg.setColor(EliteUiComponents.COL_LED_AMBER);
        primBg.setCornerRadius(dpInt(10));
        openGestureSettings.setBackground(primBg);
        openGestureSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                openAccessibilitySettings();
            }
        });
        btnRow.addView(openGestureSettings);

        TextView btnBat = new TextView(this);
        btnBat.setText("Battery ↗");
        btnBat.setTextSize(11.6f);
        btnBat.setTypeface(AppTypography.medium());
        btnBat.setTextColor(EliteUiComponents.COL_INK);
        btnBat.setPadding(dpInt(12), dpInt(7), dpInt(12), dpInt(7));
        GradientDrawable secBg = new GradientDrawable();
        secBg.setColor(0x22FFFFFF);
        secBg.setCornerRadius(dpInt(10));
        btnBat.setBackground(secBg);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.setMargins(dpInt(8), 0, 0, 0);
        btnBat.setLayoutParams(bLp);
        btnBat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                try {
                    Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(details);
                } catch (Throwable ignored) {
                    openAccessibilitySettings();
                }
            }
        });
        btnRow.addView(btnBat);

        card.addView(btnRow);
        gestureServiceBanner = card;
        return card;
    }

    private void updateWalletView() {
        if (tvPowerCtsDiagStatus == null || tvWalletWarning == null) return;
        boolean color = RomProfile.isColorOs(this);
        boolean warn = WalletRecovery.warning(cachedWalletState, color);
        String notice;
        switch (cachedWalletState) {
            case DISABLED:
                notice = "Wallet or a component is disabled. Tap to restore.";
                break;
            case REMOVED:
                notice = "Wallet or a component was removed for this user. Tap to restore.";
                break;
            case UNKNOWN:
                notice = "Wallet status is unknown. Tap to check.";
                break;
            default:
                notice = "The system wallet is not visible on ColorOS. Tap to check.";
        }
        boolean enabled = GeminiPowerService.isPrefEnabled(this, GeminiPowerService.PREF_WALLET_CTS, true);
        tvWalletWarning.setVisibility(warn && enabled ? View.VISIBLE : View.GONE);
        tvWalletWarning.setText(L10n.tr(notice));
        tvPowerCtsDiagStatus.setText(warn ? L10n.tr(notice) : L10n.tr(GeminiPowerService.getLastCtsDiagnosticSummary()));
        tvPowerCtsDiagStatus.setTextColor(warn ? EliteUiComponents.COL_LED_AMBER : EliteUiComponents.COL_PLATINUM);
    }

    private void refreshWalletAsync() {
        if (walletCheckInFlight || tvPowerCtsDiagStatus == null) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (lastWalletCheck != 0L && now - lastWalletCheck < 15000L) return;
        lastWalletCheck = now;
        walletCheckInFlight = true;
        final Context app = getApplicationContext();
        UI_BG_EXEC.execute(() -> {
            WalletRecovery.State status;
            try {
                status = OriginOsTweaksEngine.inspectPowerWallet(app);
            } catch (RuntimeException unavailable) {
                status = WalletRecovery.State.UNKNOWN;
            }
            final WalletRecovery.State result = status;
            runOnUiThread(() -> {
                walletCheckInFlight = false;
                if (isFinishing() || isDestroyed()) return;
                cachedWalletState = result;
                updateWalletView();
                if (lastWalletCheck == 0L) refreshWalletAsync();
            });
        });
    }

    private void openWalletSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_SETTINGS));
        } catch (RuntimeException unavailable) {
            RomProfile.openPowerKeySettings(this);
        }
    }

    private void showWalletHelp() {
        boolean color = RomProfile.isColorOs(this);
        boolean canRepair = ShizukuHelper.isBinderAlive() && ShizukuHelper.hasPermission()
                && OemDriverRegistry.getActiveDriver(this).getWalletPackagesToUnfreeze().length > 0;
        String text = color
                ? L10n.tr("On ColorOS, double press uses the card shortcut. If the screen just locks, restore the built-in wallet (钱包) in system apps and enable the double press shortcut (双击电源键).")
                : "Check if double-press Power quick wallet launch is enabled. If Wallet was disabled, open system app recovery.";
        text += "\n\n" + (canRepair
                ? L10n.tr("Tap Restore to let Shizuku reinstall available built-in wallet components for the current user and enable disabled ones. Nothing will be downloaded.")
                : L10n.tr("Automatic recovery requires Shizuku running with permission for Reroute. You can also restore Wallet manually."));
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(L10n.tr("Wallet and power button")).setMessage(text)
                .setNeutralButton(L10n.tr("Apps"), (dialog, which) -> openWalletSettings())
                .setNegativeButton(L10n.tr("Cancel"), null);
        if (canRepair) {
            b.setPositiveButton(L10n.tr("Restore"), (dialog, which) -> repairWallet());
        } else {
            b.setPositiveButton(L10n.tr("Power button"), (dialog, which) -> RomProfile.openPowerKeySettings(this));
        }
        L10n.show(b.create());
    }

    private void repairWallet() {
        showObsidianBanner(L10n.tr("Checking wallet components…"), true);
        OriginOsTweaksEngine.repairPowerWalletPackages(this, new OriginOsTweaksEngine.OpCallback() {
            @Override public void onProgress(String msg) {}
            @Override public void onComplete(boolean ok, String summary) {
                if (isFinishing() || isDestroyed()) return;
                lastWalletCheck = 0L;
                refreshWalletAsync();
                AlertDialog.Builder b = new AlertDialog.Builder(InfoActivity.this)
                        .setTitle(L10n.tr("Wallet and power button")).setMessage(L10n.tr(summary))
                        .setNegativeButton(L10n.tr("Close"), null);
                if (ok) b.setPositiveButton(L10n.tr("Power button"),
                        (dialog, which) -> RomProfile.openPowerKeySettings(InfoActivity.this));
                else b.setPositiveButton(L10n.tr("Apps"), (dialog, which) -> openWalletSettings());
                L10n.show(b.create());
            }
        });
    }

    private void refreshLabMiniDashboard() {
        if (modernShellActive && currentTab != 2) return;
        if (tvLabBatVal == null || tvLabRamVal == null || tvLabHzVal == null || labSnapshotInFlight) {
            return;
        }
        labSnapshotInFlight = true;
        final Context appCtx = getApplicationContext();
        UI_BG_EXEC.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final OriginOsTweaksEngine.HardwareSnapshot s = OriginOsTweaksEngine.readHardwareSnapshot(appCtx);
                    final int dnsPreset = OriginOsTweaksEngine.getCurrentPrivateDnsPreset(appCtx);
                    final String dnsLabel = OriginOsTweaksEngine.getCurrentPrivateDnsLabel(appCtx);
                    final String dnsTag = (dnsPreset == OriginOsTweaksEngine.DNS_OFF) ? "Off"
                            : (dnsPreset == OriginOsTweaksEngine.DNS_CLOUDFLARE ? "Cloudflare"
                            : (dnsPreset == OriginOsTweaksEngine.DNS_ADGUARD ? "AdGuard"
                            : (dnsPreset == OriginOsTweaksEngine.DNS_CUSTOM ? "Custom" : "Auto")));
                    final int barTarget = (dnsPreset == OriginOsTweaksEngine.DNS_CUSTOM) ? -1 : dnsPreset;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            try {
                                if (tvLabBatVal != null) {
                                    tvLabBatVal.setText(String.format(Locale.US, "%d%% · %.1f°", s.batteryLevel, s.batteryTempC));
                                }
                                if (tvLabRamVal != null) {
                                    tvLabRamVal.setText(L10n.tr(String.format(Locale.US, "%.1f GB", s.ramFreeGb)));
                                }
                                if (tvLabHzVal != null) {
                                    tvLabHzVal.setText(L10n.tr(s.refreshRateHz + " Hz · " + dnsTag));
                                }
                                if (tvPrivateDnsCur != null) {
                                    tvPrivateDnsCur.setText(L10n.tr("Current: " + dnsLabel));
                                }
                                if (dnsPresetBar != null && dnsPresetBar.getSelectedIndex() != barTarget) {
                                    dnsPresetBar.setSelectedIndex(barTarget, true);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                } catch (Throwable ignored) {
                } finally {
                    labSnapshotInFlight = false;
                }
            }
        });
    }

    /**
     * TAB 4: Compact System Privileges, Shizuku, Backup/Diagnostics, OTA & OriginOS Keys
     */
    private View buildSystemTab() {
        if (modernShellActive) {
            return buildModernSystemTab();
        }
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        page.addView(createSectionCaption("Shizuku and quick start"));

        LinearLayout shizukuSheet = createMachinedSheet();
        LinearLayout privHeader = new LinearLayout(this);
        privHeader.setOrientation(LinearLayout.HORIZONTAL);
        privHeader.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));

        secureDot = createLedDot(EliteUiComponents.COL_LED_GREEN);
        tvSecureState = new TextView(this);
        privHeader.addView(createTelemetryCell("System recording", tvSecureState, secureDot));
        privHeader.addView(createVerticalHairline());

        shizukuDot = createLedDot(EliteUiComponents.COL_SECONDARY);
        tvShizukuState = new TextView(this);
        privHeader.addView(createTelemetryCell("Shizuku server", tvShizukuState, shizukuDot));
        shizukuSheet.addView(privHeader);

        shizukuActionSlot = new LinearLayout(this);
        shizukuActionSlot.setOrientation(LinearLayout.VERTICAL);
        shizukuSheet.addView(shizukuActionSlot);
        shizukuSheet.addView(createRowDivider(0));
        shizukuSheet.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_LOCK_SHIELD, EliteUiComponents.PAL_SAPPHIRE,
                "Privacy and permissions", "Review and manage access in Android",
                false, v -> PrivacyActivity.open(this, false)));
        page.addView(shizukuSheet);

        tvSystemGuideSub = new TextView(this);
        View tileGuide = createCompactTileCard(
                EliteUiComponents.ICON_BOOK_GUIDE,
                "Wizard " + RomProfile.getOsShortLabel(this),
                "Permission check and 3 CTS methods",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        openSetupGuide(SetupGuideDialog.TAB_STEPS);
                    }
                }
        );
        View tileScript = createCompactTileCard(
                EliteUiComponents.ICON_TERMINAL_BOLT,
                "PC / ADB script",
                "Copy ADB commands",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        openSetupGuide(SetupGuideDialog.TAB_SCRIPT);
                    }
                }
        );
        page.addView(createCompactGrid2Col(tileGuide, tileScript));

        // Anti-Sleep & Background Resilience Sheet (collapsible)
        String osNameSys = RomProfile.getOsShortLabel(this);
        LinearLayout antiSleepSheet = new LinearLayout(this);
        antiSleepSheet.setOrientation(LinearLayout.VERTICAL);

        LinearLayout shieldRow = new LinearLayout(this);
        shieldRow.setOrientation(LinearLayout.HORIZONTAL);
        shieldRow.setGravity(Gravity.CENTER_VERTICAL);
        shieldRow.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        shieldRow.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_LOCK_SHIELD, 34, true));

        LinearLayout shieldCol = new LinearLayout(this);
        shieldCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        shLp.setMargins(dpInt(14), 0, dpInt(10), 0);
        shieldCol.setLayoutParams(shLp);

        TextView tvShieldTitle = new TextView(this);
        tvShieldTitle.setText("Unload shield (" + RomProfile.getOsShortLabel(this) + " " + getShortKillerLabel() + ")");
        AppTypography.applyRowTitle(tvShieldTitle);
        shieldCol.addView(tvShieldTitle);

        tvKeepAliveShieldSub = new TextView(this);
        tvKeepAliveShieldSub.setText(shieldSummary());
        AppTypography.applyBody(tvKeepAliveShieldSub);
        tvKeepAliveShieldSub.setPadding(0, dpInt(2), 0, 0);
        shieldCol.addView(tvKeepAliveShieldSub);
        shieldRow.addView(shieldCol);

        swKeepAliveShield = new EliteUiComponents.PrecisionSwitchView(
                this, GeminiPowerService.isKeepAliveShieldEnabled(this)
        );
        swKeepAliveShield.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                HapticEngine.playClick(InfoActivity.this);
                GeminiPowerService.setKeepAliveShieldEnabled(InfoActivity.this, checked);
                updateStatusIndicators();
                showObsidianBanner(
                        checked ? "Sleep shield activated" : "Sleep shield disabled",
                        checked
                );
            }
        });
        shieldRow.addView(swKeepAliveShield);
        shieldRow.setClickable(true);
        shieldRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (GestureProtection.supportsAuto(OemDriverRegistry.getActiveDriver(InfoActivity.this).getDriverId())) {
                    showProtectionMode();
                    return;
                }
                boolean next = !swKeepAliveShield.isChecked();
                swKeepAliveShield.setChecked(next, true);
                HapticEngine.playClick(InfoActivity.this, v);
                GeminiPowerService.setKeepAliveShieldEnabled(InfoActivity.this, next);
                updateStatusIndicators();
                showObsidianBanner(
                        next ? "Sleep shield activated" : "Sleep shield disabled",
                        next
                );
            }
        });
        antiSleepSheet.addView(shieldRow);
        antiSleepSheet.addView(createRowDivider(dpInt(64)));
        addServiceChannels(antiSleepSheet, false);

        LinearLayout batRow = new LinearLayout(this);
        batRow.setOrientation(LinearLayout.HORIZONTAL);
        batRow.setGravity(Gravity.CENTER_VERTICAL);
        batRow.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        batRow.setClickable(true);
        batRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                RomProfile.requestIgnoreBatteryOptimizations(InfoActivity.this);
            }
        });
        batRow.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_BATTERY_BOLT, 34, false));

        LinearLayout batCol = new LinearLayout(this);
        batCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams batLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        batLp.setMargins(dpInt(14), 0, dpInt(8), 0);
        batCol.setLayoutParams(batLp);

        TextView tvBatTitle = new TextView(this);
        tvBatTitle.setText("Unrestricted battery and autostart");
        AppTypography.applyRowTitle(tvBatTitle);
        batCol.addView(tvBatTitle);

        tvBatteryOptSub = new TextView(this);
        tvBatteryOptSub.setText(RomProfile.isIgnoringBatteryOptimizations(this)
                ? "Doze disabled ✓ · tap to check autostart " + osNameSys
                : "Restricted by the system — tap to allow background work");
        AppTypography.applyBody(tvBatteryOptSub);
        tvBatteryOptSub.setPadding(0, dpInt(2), 0, 0);
        batCol.addView(tvBatteryOptSub);
        batRow.addView(batCol);

        TextView batChev = new TextView(this);
        batChev.setText("›");
        batChev.setTextSize(20f);
        batChev.setTextColor(EliteUiComponents.COL_TERTIARY);
        batRow.addView(batChev);
        antiSleepSheet.addView(batRow);
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_BATTERY_BOLT,
                "Anti-sleep & service shield",
                "Keep-alive shield & battery " + osNameSys,
                false,
                antiSleepSheet
        ));

        String shortCurVer = AppUpdateManager.getShortCurrentVersion(this);
        LinearLayout updateSheet = new LinearLayout(this);
        updateSheet.setOrientation(LinearLayout.VERTICAL);
        updateSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_READINESS_SHIELD,
                "Gemini Doctor and log",
                "Permission checks, service status and launch history",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        GeminiDoctorDialog.show(InfoActivity.this, new Runnable() {
                            @Override
                            public void run() {
                                updateStatusIndicators();
                                refreshLabMiniDashboard();
                            }
                        });
                    }
                }
        ));
        updateSheet.addView(createRowDivider(dpInt(64)));
        updateSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_EXPORT,
                "Diagnostics report and JSON profile",
                "Copy diagnostics without ID or a settings backup",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showBackupRestoreDialog(InfoActivity.this, new Runnable() {
                            @Override
                            public void run() {
                                updateStatusIndicators();
                                refreshLabMiniDashboard();
                            }
                        });
                    }
                }
        ));
        if (!BuildFlavor.IS_FDROID) {
            tvUpdateTitle = new TextView(this);
            tvUpdateSub = new TextView(this);
            updateSheet.addView(createUpdateCheckRow());
            updateSheet.addView(createRowDivider(dpInt(64)));
            updateSheet.addView(createAutoUpdateToggleRow());
            updateSheet.addView(createRowDivider(dpInt(64)));
            updateSheet.addView(createUpdateNotifCheckRow());
            updateSheet.addView(createRowDivider(dpInt(64)));
        }
        updateSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_INFO_STUDIO,
                "What's new in v" + shortCurVer,
                "Release changelog",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        InfoModalsHelper.showWhatsNewDialog(InfoActivity.this);
                    }
                }
        ));
        updateSheet.addView(createRowDivider(dpInt(64)));
        updateSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_LOCK_SHIELD,
                "Terms and privacy",
                "Terms, permissions and local diagnostics",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        showLegalConsentDialog(true);
                    }
                }
        ));
        updateSheet.addView(createRowDivider(dpInt(64)));
        updateSheet.addView(createSheetNavRow(
                EliteUiComponents.ICON_BOOK_GUIDE,
                "Software licenses and trademarks",
                "Apache 2.0, MIT, CreativeML OpenRAIL-M and rights holders",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        LegalDialogs.showOpenSourceLicensesDialog(InfoActivity.this);
                    }
                }
        ));
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_INFO_STUDIO,
                "Diagnostics & OTA",
                "Version " + shortCurVer + " · Gemini Doctor & backup",
                false,
                updateSheet
        ));

        View permGoogle = createCompactTileCard(
                EliteUiComponents.ICON_LOCK_SHIELD,
                "Google on lock screen",
                "Overlay over password",
                true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openOriginPermissions("com.google.android.googlequicksearchbox");
                    }
                }
        );
        View permApp = createCompactTileCard(
                EliteUiComponents.ICON_LAYERS,
                "Reroute background",
                "Autostart and background windows",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openOriginPermissions(getPackageName());
                    }
                }
        );
        View permA11y = createCompactTileCard(
                EliteUiComponents.ICON_SLIDERS,
                "Accessibility",
                "Power hook service",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openAccessibilitySettings();
                    }
                }
        );
        View permUnblock = createCompactTileCard(
                EliteUiComponents.ICON_TERMINAL_BOLT,
                "Remove block (⋮)",
                "Allow special APK settings",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            showObsidianBanner("Tap ⋮ at the top → \"Allow restricted settings\"", true);
                            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            i.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Throwable ignored) {
                        }
                    }
                }
        );
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_SLIDERS,
                "System permissions",
                "Accessibility, Google & unblock (4)",
                false,
                toolContent(createCompactGrid2Col(
                        permGoogle, permApp,
                        permA11y, permUnblock
                ))
        ));

        String osShort = RomProfile.getOsShortLabel(this);
        String voiceAssist = RomProfile.getVoiceAssistantName(this);

        LinearLayout specContent = new LinearLayout(this);
        specContent.setOrientation(LinearLayout.VERTICAL);
        specContent.addView(createSpecKeyValRow("Power hold 0.5 s", voiceAssist, true));
        specContent.addView(createSpecKeyValRow("Double Back Tap", "Reroute", true));
        specContent.addView(createSheetNavRow(
                EliteUiComponents.ICON_GEAR,
                "Open system settings",
                "Buttons, gestures and accessibility",
                false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        RomProfile.openPowerKeySettings(InfoActivity.this);
                    }
                }
        ));
        page.addView(createCollapsibleSheet(
                EliteUiComponents.ICON_GEAR,
                "Keys " + osShort + " and settings",
                voiceAssist + " (0.5 s) · Back tap",
                false,
                specContent
        ));

        View authorSupport = AuthorSupport.createCard(this, dp, false);
        if (authorSupport != null) page.addView(authorSupport);

        View communityFooter = AuthorSupport.createCommunityFooter(this, dp, false);
        if (communityFooter != null) page.addView(communityFooter);

        // Clean borderless colophon on canvas
        LinearLayout colophon = new LinearLayout(this);
        colophon.setOrientation(LinearLayout.VERTICAL);
        colophon.setGravity(Gravity.CENTER_HORIZONTAL);
        colophon.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(8));
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        colLp.setMargins(0, dpInt(6), 0, dpInt(6));
        colophon.setLayoutParams(colLp);

        String appVerShort = AppUpdateManager.getShortCurrentVersion(this);
        TextView tvCol = new TextView(this);
        tvCol.setText("Reroute Project · Version " + appVerShort + "\nIndependent utility · Not affiliated with Google LLC or Vivo");
        AppTypography.applyCaption(tvCol);
        tvCol.setTextSize(11f);
        tvCol.setLineSpacing(dpInt(2), 1f);
        tvCol.setGravity(Gravity.CENTER);
        colophon.addView(tvCol);

        page.addView(colophon);
        sv.addView(page);
        systemScrollView = sv;
        attachScrollRestore(sv, getIntent() != null ? getIntent().getIntExtra(EXTRA_SYS_SCROLL_Y, 0) : 0);
        return sv;
    }

    private View buildModernSystemTab() {
        ScrollView sv = createCleanScrollView();
        LinearLayout page = createStageColumn();

        String shortCurVer = AppUpdateManager.getShortCurrentVersion(this);
        String osNameSys = RomProfile.getOsShortLabel(this);

        // 1. LUXURY DEVICE PASSPORT HERO CARD (Reroute + Titanium Version Badge + Status Row)
        LinearLayout heroSys = new LinearLayout(this);
        heroSys.setOrientation(LinearLayout.VERTICAL);
        EliteUiComponents.BentoAtmosphereDrawable.attach(
                heroSys, dp, EliteUiComponents.COL_HERO_RADIUS_DP,
                EliteUiComponents.PAL_EMERALD[2], 0.88f, 0.14f, 0.18f);
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hsLp.setMargins(0, dpInt(4), 0, dpInt(14));
        heroSys.setLayoutParams(hsLp);

        LinearLayout idBanner = new LinearLayout(this);
        idBanner.setOrientation(LinearLayout.HORIZONTAL);
        idBanner.setGravity(Gravity.CENTER_VERTICAL);
        idBanner.setPadding(dpInt(18), dpInt(18), dpInt(18), dpInt(15));

        LinearLayout verCol = new LinearLayout(this);
        verCol.setOrientation(LinearLayout.VERTICAL);
        verCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvSysTitle = new TextView(this);
        tvSysTitle.setText("Reroute");
        tvSysTitle.setTextSize(21f);
        tvSysTitle.setTypeface(AppTypography.bold(this));
        tvSysTitle.setLetterSpacing(-0.025f);
        tvSysTitle.setTextColor(EliteUiComponents.COL_INK);
        tvSysTitle.setSingleLine(true);
        titleRow.addView(tvSysTitle);

        TextView tvVerBadge = new TextView(this);
        tvVerBadge.setText(shortCurVer);
        tvVerBadge.setTextSize(10.5f);
        tvVerBadge.setTypeface(AppTypography.monoSemiBold(this));
        tvVerBadge.setTextColor(0xE8D8E0F0);
        tvVerBadge.setPadding(dpInt(7), dpInt(2), dpInt(7), dpInt(2));
        GradientDrawable vbBg = new GradientDrawable();
        vbBg.setCornerRadius(dpInt(99));
        vbBg.setColor(0x1CFFFFFF);
        vbBg.setStroke(Math.max(1, (int) (0.75f * dp + 0.5f)), 0x26FFFFFF);
        tvVerBadge.setBackground(vbBg);
        LinearLayout.LayoutParams vbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vbLp.setMargins(dpInt(8), 0, 0, 0);
        tvVerBadge.setLayoutParams(vbLp);
        titleRow.addView(tvVerBadge);
        verCol.addView(titleRow);

        tvSysRomDriver = new TextView(this);
        tvSysRomDriver.setText(formatSystemDriverPassportLine());
        tvSysRomDriver.setTextSize(11.4f);
        tvSysRomDriver.setTypeface(AppTypography.regular(this));
        tvSysRomDriver.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvSysRomDriver.setSingleLine(true);
        tvSysRomDriver.setEllipsize(TextUtils.TruncateAt.END);
        tvSysRomDriver.setPadding(0, dpInt(3), 0, 0);
        verCol.addView(tvSysRomDriver);
        idBanner.addView(verCol);

        heroSys.addView(idBanner);
        heroSys.addView(createRowDivider(dpInt(18)));

        LinearLayout privHeader = new LinearLayout(this);
        privHeader.setOrientation(LinearLayout.HORIZONTAL);
        privHeader.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        secureDot = createLedDot(EliteUiComponents.COL_LED_GREEN);
        tvSecureState = new TextView(this);
        privHeader.addView(createTelemetryCell("System permissions", tvSecureState, secureDot));
        privHeader.addView(createVerticalHairline());
        shizukuDot = createLedDot(EliteUiComponents.COL_SECONDARY);
        tvShizukuState = new TextView(this);
        privHeader.addView(createTelemetryCell("Shizuku", tvShizukuState, shizukuDot));
        heroSys.addView(privHeader);

        shizukuActionSlot = new LinearLayout(this);
        shizukuActionSlot.setOrientation(LinearLayout.VERTICAL);
        heroSys.addView(shizukuActionSlot);
        heroSys.addView(createRowDivider(0));
        heroSys.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_LOCK_SHIELD, EliteUiComponents.PAL_SAPPHIRE,
                "Privacy and permissions", "Review and manage access in Android",
                false, v -> PrivacyActivity.open(this, false)));
        page.addView(heroSys);


        LinearLayout maintenanceSheet = createMachinedSheet();
        if (!BuildFlavor.IS_FDROID) {
            LinearLayout otaRow = ModernShellRenderer.createChromaticSheetNavRow(
                    this, dp, EliteUiComponents.ICON_DOWNLOAD_UPDATE, EliteUiComponents.PAL_INDIGO,
                    "OTA updates", "Version " + shortCurVer + " · " + OTA_EDITION, true, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            HapticEngine.playClick(InfoActivity.this, v);
                            if (latestUpdateInfo != null && latestUpdateInfo.updateAvailable) {
                                openUpdateDialog(latestUpdateInfo);
                            } else {
                                checkUpdatesAndApplyUi(true);
                            }
                        }
                    });
            tvUpdateTitle = findTitleTextView(otaRow);
            tvUpdateSub = findSubtitleTextView(otaRow);
            refreshUpdateChoice();
            maintenanceSheet.addView(otaRow);
        }
        maintenanceSheet.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_EXPORT, EliteUiComponents.PAL_LIME,
                "Backup", "Save and restore", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        OriginOsLabDialogs.showBackupRestoreDialog(InfoActivity.this, new Runnable() {
                            @Override public void run() {
                                updateStatusIndicators();
                                refreshLabMiniDashboard();
                            }
                        });
                    }
                }));
        page.addView(maintenanceSheet);
        LinearLayout antiSleepSheet = new LinearLayout(this);
        antiSleepSheet.setOrientation(LinearLayout.VERTICAL);

        LinearLayout shieldRow = new LinearLayout(this);
        shieldRow.setOrientation(LinearLayout.HORIZONTAL);
        shieldRow.setGravity(Gravity.CENTER_VERTICAL);
        shieldRow.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        shieldRow.addView(new EliteUiComponents.ChromaticSquircleIconView(
                this, EliteUiComponents.ICON_LOCK_SHIELD, 36, EliteUiComponents.PAL_ROSE));

        LinearLayout shieldCol = new LinearLayout(this);
        shieldCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        shLp.setMargins(dpInt(14), 0, dpInt(10), 0);
        shieldCol.setLayoutParams(shLp);

        TextView tvShieldTitle = new TextView(this);
        tvShieldTitle.setText("Unload protection");
        AppTypography.applyRowTitle(tvShieldTitle);
        shieldCol.addView(tvShieldTitle);

        tvKeepAliveShieldSub = new TextView(this);
        tvKeepAliveShieldSub.setText(shieldSummary());
        AppTypography.applyBody(tvKeepAliveShieldSub);
        tvKeepAliveShieldSub.setPadding(0, dpInt(2), 0, 0);
        shieldCol.addView(tvKeepAliveShieldSub);
        shieldRow.addView(shieldCol);

        swKeepAliveShield = new EliteUiComponents.PrecisionSwitchView(
                this, GeminiPowerService.isKeepAliveShieldEnabled(this));
        swKeepAliveShield.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                HapticEngine.playClick(InfoActivity.this);
                GeminiPowerService.setKeepAliveShieldEnabled(InfoActivity.this, checked);
                updateStatusIndicators();
                showObsidianBanner(checked ? "Sleep shield activated" : "Sleep shield disabled", checked);
            }
        });
        shieldRow.addView(swKeepAliveShield);
        shieldRow.setClickable(true);
        shieldRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (GestureProtection.supportsAuto(OemDriverRegistry.getActiveDriver(InfoActivity.this).getDriverId())) {
                    showProtectionMode();
                    return;
                }
                boolean next = !swKeepAliveShield.isChecked();
                swKeepAliveShield.setChecked(next, true);
                HapticEngine.playClick(InfoActivity.this, v);
                GeminiPowerService.setKeepAliveShieldEnabled(InfoActivity.this, next);
                updateStatusIndicators();
                showObsidianBanner(next ? "Sleep shield activated" : "Sleep shield disabled", next);
            }
        });
        antiSleepSheet.addView(shieldRow);
        antiSleepSheet.addView(createRowDivider(dpInt(68)));
        addServiceChannels(antiSleepSheet, true);

        LinearLayout batRow = new LinearLayout(this);
        batRow.setOrientation(LinearLayout.HORIZONTAL);
        batRow.setGravity(Gravity.CENTER_VERTICAL);
        batRow.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        batRow.setClickable(true);
        batRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                RomProfile.requestIgnoreBatteryOptimizations(InfoActivity.this);
            }
        });
        batRow.addView(new EliteUiComponents.ChromaticSquircleIconView(
                this, EliteUiComponents.ICON_BATTERY_BOLT, 36, EliteUiComponents.PAL_AMBER));

        LinearLayout batCol = new LinearLayout(this);
        batCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams batLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        batLp.setMargins(dpInt(14), 0, dpInt(8), 0);
        batCol.setLayoutParams(batLp);

        TextView tvBatTitle = new TextView(this);
        tvBatTitle.setText("Autostart, background and battery");
        AppTypography.applyRowTitle(tvBatTitle);
        batCol.addView(tvBatTitle);

        tvBatteryOptSub = new TextView(this);
        tvBatteryOptSub.setText(RomProfile.isIgnoringBatteryOptimizations(this)
                ? "Doze disabled ✓ · tap for autostart " + osNameSys
                : "Restricted by the system — allow background work");
        AppTypography.applyBody(tvBatteryOptSub);
        tvBatteryOptSub.setPadding(0, dpInt(2), 0, 0);
        batCol.addView(tvBatteryOptSub);
        batRow.addView(batCol);

        TextView batChev = new TextView(this);
        batChev.setText("›");
        batChev.setTextSize(20f);
        batChev.setTextColor(EliteUiComponents.COL_TERTIARY);
        batRow.addView(batChev);
        antiSleepSheet.addView(batRow);
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_BATTERY_BOLT, EliteUiComponents.PAL_SAPPHIRE,
                "Background operation", "Autostart and battery usage", false, antiSleepSheet));
        View permA11y = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_SLIDERS, EliteUiComponents.PAL_EMERALD,
                "Accessibility", "Hook service", new View.OnClickListener() {
                    @Override public void onClick(View v) { openAccessibilitySettings(); }
                });
        View permGoogle = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_LOCK_SHIELD, EliteUiComponents.PAL_SAPPHIRE,
                "Google access", "Lock screen", new View.OnClickListener() {
                    @Override public void onClick(View v) { openOriginPermissions("com.google.android.googlequicksearchbox"); }
                });
        View permUnblock = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_TERMINAL_BOLT, EliteUiComponents.PAL_CORAL,
                "Remove block", "Restricted settings", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try {
                            showObsidianBanner("Tap ⋮ at the top → \"Allow restricted settings\"", true);
                            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            i.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } catch (Throwable ignored) {
                        }
                    }
                });
        View tileScript = ModernShellRenderer.createChromaticTileCard(this, dp, EliteUiComponents.ICON_COPY, EliteUiComponents.PAL_CYAN,
                "ADB PC script", "Auto-setup from PC", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        openSetupGuide(SetupGuideDialog.TAB_SCRIPT);
                    }
                });
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_SLIDERS, EliteUiComponents.PAL_SAPPHIRE,
                "Permissions", "Gesture service, Google and PC setup", false,
                toolContent(createCompactGrid2Col(permA11y, permGoogle, permUnblock, tileScript))));

        LinearLayout diagnostics = new LinearLayout(this);
        diagnostics.setOrientation(LinearLayout.VERTICAL);
        diagnostics.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_READINESS_SHIELD, EliteUiComponents.PAL_EMERALD,
                "Check and fix", "Gemini diagnostics and gesture log", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        GeminiDoctorDialog.show(InfoActivity.this, new Runnable() {
                            @Override public void run() {
                                updateStatusIndicators();
                                refreshLabMiniDashboard();
                            }
                        });
                    }
                }));
        LinearLayout profileRow = ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_CLOUD_DIAG, EliteUiComponents.PAL_CYAN,
                "Cloud hook profile", formatProfileRowSubtitle(), false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        HapticEngine.playClick(InfoActivity.this, v);
                        showRemoteProfileDialog();
                    }
                });
        tvProfileRowSub = findSubtitleTextView(profileRow);
        diagnostics.addView(profileRow);
        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_GEAR, EliteUiComponents.PAL_SAPPHIRE,
                "Diagnostics", "Gesture log and device profile", false, diagnostics));
        LinearLayout extraSysContent = new LinearLayout(this);
        extraSysContent.setOrientation(LinearLayout.VERTICAL);
        extraSysContent.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_BOOK_GUIDE, EliteUiComponents.PAL_SAPPHIRE,
                "Reroute Guide", "Quick start, features and help", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        startActivityForResult(new Intent(InfoActivity.this, FullGuideActivity.class), FullGuideActivity.REQUEST_GUIDE);
                    }
                }));
        extraSysContent.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_INFO_STUDIO, EliteUiComponents.PAL_CYAN,
                "What's new in " + shortCurVer, "Release changelog", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        InfoModalsHelper.showWhatsNewDialog(InfoActivity.this);
                    }
                }));
        if (!BuildFlavor.IS_FDROID) {
            extraSysContent.addView(createAutoUpdateToggleRow());
            extraSysContent.addView(createRowDivider(dpInt(64)));
            extraSysContent.addView(createUpdateNotifCheckRow());
            extraSysContent.addView(createRowDivider(dpInt(64)));
        }
        extraSysContent.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_LOCK_SHIELD, EliteUiComponents.PAL_AMBER,
                "Agreement and personal data", "Local diagnostics and updates", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        showLegalConsentDialog(true);
                    }
                }));
        extraSysContent.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_BOOK_GUIDE, EliteUiComponents.PAL_INDIGO,
                "Licenses and rights holders", "Apache 2.0, MIT, OpenRAIL-M", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        GeminiPowerService.performHaptic(InfoActivity.this);
                        LegalDialogs.showOpenSourceLicensesDialog(InfoActivity.this);
                    }
                }));

        page.addView(ModernShellRenderer.createChromaticCollapsibleSheet(this, dp,
                EliteUiComponents.ICON_INFO_STUDIO, EliteUiComponents.PAL_SAPPHIRE,
                "About & updates", "What's new, notifications & privacy", false, extraSysContent));

        View authorSupport = AuthorSupport.createCard(this, dp, true);
        if (authorSupport != null) page.addView(authorSupport);

        View communityFooter = AuthorSupport.createCommunityFooter(this, dp, true);
        if (communityFooter != null) page.addView(communityFooter);

        LinearLayout colophon = new LinearLayout(this);
        colophon.setOrientation(LinearLayout.VERTICAL);
        colophon.setGravity(Gravity.CENTER_HORIZONTAL);
        colophon.setPadding(dpInt(16), dpInt(10), dpInt(16), dpInt(8));
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        colLp.setMargins(0, dpInt(4), 0, dpInt(6));
        colophon.setLayoutParams(colLp);

        TextView tvCol = new TextView(this);
        tvCol.setText("Independent Reroute Project app");
        AppTypography.applyCaption(tvCol);
        tvCol.setTextSize(11f);
        tvCol.setLineSpacing(dpInt(2), 1f);
        tvCol.setGravity(Gravity.CENTER);
        colophon.addView(tvCol);

        page.addView(colophon);
        sv.addView(page);
        systemScrollView = sv;
        attachScrollRestore(sv, getIntent() != null ? getIntent().getIntExtra(EXTRA_SYS_SCROLL_Y, 0) : 0);
        return sv;
    }

    private View createUpdateNotifCheckRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(13), dpInt(16), dpInt(13));
        row.setClickable(true);

        row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_BELL_BOOST, 34, false));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(14), 0, dpInt(8), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText("Update push notifications");
        AppTypography.applyRowTitle(tvT);
        col.addView(tvT);

        tvNotifStateSub = new TextView(this);
        boolean ok = UpdateNotificationHelper.hasNotificationPermission(this);
        tvNotifStateSub.setText(ok
                ? "Allowed · background check every 25–30 min (tap — test)"
                : "Blocked by the system · tap to enable");
        AppTypography.applyBody(tvNotifStateSub);
        tvNotifStateSub.setTextColor(ok ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
        tvNotifStateSub.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvNotifStateSub);
        row.addView(col);

        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(20f);
        chev.setTextColor(EliteUiComponents.COL_TERTIARY);
        row.addView(chev);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                if (!UpdateNotificationHelper.hasRuntimeNotificationPermission(InfoActivity.this)
                        && Build.VERSION.SDK_INT >= 33) {
                    try {
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_POST_NOTIFICATIONS);
                    } catch (Throwable ignored) {
                    }
                    showObsidianBanner("Allow notifications in the system dialog (or we will open settings)", true);
                    return;
                }
                if (!UpdateNotificationHelper.hasNotificationPermission(InfoActivity.this)) {
                    showObsidianBanner("Enable notifications and banners for Reroute", false);
                    UpdateNotificationHelper.openNotificationSettings(InfoActivity.this);
                    return;
                }
                boolean sent = UpdateNotificationHelper.sendTestNotification(InfoActivity.this);
                showObsidianBanner(
                        sent ? "Test notification sent to the shade!" : "Failed to send — check notification settings",
                        sent
                );
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                UpdateNotificationHelper.openNotificationSettings(InfoActivity.this);
                return true;
            }
        });
        return row;
    }

    private ScrollView createCleanScrollView() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setFillViewport(true);
        sv.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        return sv;
    }

    private LinearLayout createStageColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipToPadding(false);
        col.setClipChildren(false);
        int side = dpInt(modernShellActive ? 16 : 18);
        col.setPadding(side, dpInt(6), side, dpInt(modernShellActive ? 124 : 114));
        return col;
    }

    private TextView createSectionCaption(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        if (modernShellActive) {
            tv.setTypeface(AppTypography.medium(this));
            tv.setTextSize(13.5f);
            tv.setTextColor(EliteUiComponents.COL_SECONDARY);
        } else {
            AppTypography.applySectionLabel(tv);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        int side = dpInt(modernShellActive ? 6 : 4);
        lp.setMargins(side, dpInt(modernShellActive ? 18 : 16), side, dpInt(modernShellActive ? 7 : 8));
        tv.setLayoutParams(lp);
        return tv;
    }

    private LinearLayout createMachinedSheet() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(card, dp, EliteUiComponents.COL_CARD_RADIUS_DP, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 0, dpInt(modernShellActive ? 12 : 10));
        card.setLayoutParams(lp);
        return card;
    }

    /** Packs compact tiles into a crisp 2-column grid (12dp in Modern Bento, 8dp in Classic). */
    private LinearLayout createCompactGrid2Col(View... cards) {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        gLp.setMargins(0, 0, 0, dpInt(modernShellActive ? 0 : 2));
        grid.setLayoutParams(gLp);

        int halfGap = dpInt(modernShellActive ? 6 : 4);
        int rowGap = dpInt(modernShellActive ? 12 : 8);
        for (int i = 0; i < cards.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipToPadding(false);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rLp.setMargins(0, 0, 0, rowGap);
            row.setLayoutParams(rLp);

            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            leftLp.setMargins(0, 0, halfGap, 0);
            cards[i].setLayoutParams(leftLp);
            row.addView(cards[i]);

            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            rightLp.setMargins(halfGap, 0, 0, 0);
            if (i + 1 < cards.length) {
                cards[i + 1].setLayoutParams(rightLp);
                row.addView(cards[i + 1]);
            } else {
                View spacer = new View(this);
                spacer.setLayoutParams(rightLp);
                row.addView(spacer);
            }
            grid.addView(row);
        }
        return grid;
    }

    /** Builds a compact optical obsidian 2-column action/tool cell. */
    private LinearLayout createCompactTileCard(int iconType, String title, String subtitle,
                                               boolean accentGlow, View.OnClickListener onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dpInt(13), dpInt(12), dpInt(13), dpInt(12));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(tile, dp, 18f, accentGlow);
        tile.setClickable(true);
        EliteUiComponents.attachPressPhysics(tile, 0.97f);
        if (onClick != null) {
            tile.setOnClickListener(onClick);
        }

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new EliteUiComponents.MonochromeIconWell(this, iconType, 30, accentGlow));

        View flex = new View(this);
        flex.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(flex);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(16f);
        chevron.setTextColor(accentGlow ? EliteUiComponents.COL_ACCENT : EliteUiComponents.COL_TERTIARY);
        top.addView(chevron);
        tile.addView(top);

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextSize(13f);
        tvT.setTypeface(AppTypography.semiBold(this));
        tvT.setTextColor(EliteUiComponents.COL_INK);
        tvT.setMaxLines(1);
        tvT.setEllipsize(TextUtils.TruncateAt.END);
        tvT.setPadding(0, dpInt(9), 0, dpInt(2));
        tile.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText(subtitle);
        tvS.setTextSize(11f);
        tvS.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvS.setMaxLines(1);
        tvS.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(tvS);
        tile.setTag(tvS);
        return tile;
    }

    /** Wraps inner views in a machined sheet that collapses/expands with 1 tap. */
    private LinearLayout createCollapsibleSheet(int iconType, String title, String summary,
                                                boolean startExpanded, final View innerContent) {
        LinearLayout sheet = createMachinedSheet();

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dpInt(16), dpInt(13), dpInt(16), dpInt(13));
        hdr.setClickable(true);
        hdr.addView(new EliteUiComponents.MonochromeIconWell(this, iconType, 32, false));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dpInt(12), 0, dpInt(8), 0);
        txt.setLayoutParams(tLp);

        TextView tvT = new TextView(this);
        tvT.setText(title);
        AppTypography.applyRowTitle(tvT);
        txt.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText(summary);
        AppTypography.applyBody(tvS);
        tvS.setTextColor(EliteUiComponents.COL_ACCENT);
        txt.addView(tvS);
        hdr.addView(txt);

        final TextView tvArrow = new TextView(this);
        tvArrow.setText(startExpanded ? "▾" : "›");
        tvArrow.setTextSize(18f);
        tvArrow.setTextColor(EliteUiComponents.COL_SECONDARY);
        hdr.addView(tvArrow);

        final View div = createRowDivider(dpInt(16));
        innerContent.setVisibility(startExpanded ? View.VISIBLE : View.GONE);
        div.setVisibility(startExpanded ? View.VISIBLE : View.GONE);

        hdr.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playDockTick(InfoActivity.this, v);
                boolean open = innerContent.getVisibility() != View.VISIBLE;
                innerContent.setVisibility(open ? View.VISIBLE : View.GONE);
                div.setVisibility(open ? View.VISIBLE : View.GONE);
                tvArrow.setText(open ? "▾" : "›");
            }
        });

        sheet.addView(hdr);
        sheet.addView(div);
        sheet.addView(innerContent);
        return sheet;
    }

    /** Compact inline toggle bar inside trigger rows to reveal/hide sliders & live meters. */
    private LinearLayout createCollapsibleSubToggle(String label, final LinearLayout contentPanel, boolean startExpanded) {
        contentPanel.setVisibility(startExpanded ? View.VISIBLE : View.GONE);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dpInt(16), dpInt(2), dpInt(16), dpInt(12));
        if (modernShellActive) bar.setMinimumHeight(dpInt(42));
        bar.setClickable(true);

        TextView tvLbl = new TextView(this);
        tvLbl.setText(label);
        tvLbl.setTextSize(modernShellActive ? 12.5f : 11.6f);
        tvLbl.setTypeface(AppTypography.medium(this));
        tvLbl.setTextColor(modernShellActive ? EliteUiComponents.COL_SECONDARY : EliteUiComponents.COL_ACCENT);
        tvLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(tvLbl);

        final TextView tvArrow = new TextView(this);
        tvArrow.setTag("sub_toggle_arrow");
        tvArrow.setText(startExpanded ? "Collapse ▴" : "Configure ▾");
        tvArrow.setTextSize(modernShellActive ? 12.5f : 11f);
        tvArrow.setTypeface(AppTypography.medium(this));
        if (modernShellActive) {
            tvArrow.setTextColor(EliteUiComponents.COL_CYAN_ICE);
            tvArrow.setPadding(dpInt(6), dpInt(3), dpInt(2), dpInt(3));
        } else {
            tvArrow.setTextColor(EliteUiComponents.COL_SECONDARY);
        }
        bar.addView(tvArrow);

        bar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playDockTick(InfoActivity.this, v);
                boolean open = contentPanel.getVisibility() != View.VISIBLE;
                contentPanel.setVisibility(open ? View.VISIBLE : View.GONE);
                tvArrow.setText(open ? "Collapse ▴" : "Configure ▾");
            }
        });
        return bar;
    }

    private LinearLayout createTelemetryCell(String label, TextView tvVal, View optionalLed) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvLbl = new TextView(this);
        tvLbl.setText(label);
        tvLbl.setTextSize(modernShellActive ? 10.0f : 10.5f);
        tvLbl.setTypeface(AppTypography.medium(this));
        tvLbl.setLetterSpacing(modernShellActive ? 0.03f : 0f);
        tvLbl.setTextColor(modernShellActive ? 0x7AFFFFFF : EliteUiComponents.COL_TERTIARY);
        tvLbl.setGravity(Gravity.CENTER);
        tvLbl.setSingleLine(true);
        cell.addView(tvLbl);

        LinearLayout valRow = new LinearLayout(this);
        valRow.setOrientation(LinearLayout.HORIZONTAL);
        valRow.setGravity(Gravity.CENTER);
        valRow.setPadding(0, dpInt(modernShellActive ? 5 : 4), 0, 0);

        if (optionalLed != null) {
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dpInt(6), dpInt(6));
            dLp.setMargins(0, 0, dpInt(6), 0);
            optionalLed.setLayoutParams(dLp);
            valRow.addView(optionalLed);
        }

        AppTypography.applyMonoData(tvVal, modernShellActive ? 14.5f : 12.5f, false);
        tvVal.setTypeface(AppTypography.monoMedium(this));
        tvVal.setTextColor(EliteUiComponents.COL_INK);
        tvVal.setSingleLine(true);
        valRow.addView(tvVal);

        cell.addView(valRow);
        return cell;
    }

    private View createVerticalHairline() {
        View v = new View(this);
        v.setBackgroundColor(modernShellActive ? 0x1AFFFFFF : EliteUiComponents.COL_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(1, dpInt(26));
        lp.gravity = Gravity.CENTER_VERTICAL;
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout createSwitchRow(int iconType, String title, String subtitle,
                                         final String prefKey, boolean defaultValue, boolean showDivider) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));

        row.addView(new EliteUiComponents.MonochromeIconWell(this, iconType, 34, false));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(14), 0, dpInt(12), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText(title);
        AppTypography.applyRowTitle(tvT);
        col.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText(subtitle);
        AppTypography.applyBody(tvS);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);

        row.addView(col);

        boolean cur = GeminiPowerService.isPrefEnabled(this, prefKey, defaultValue);
        final EliteUiComponents.PrecisionSwitchView sw = new EliteUiComponents.PrecisionSwitchView(this, cur);
        sw.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                GeminiPowerService.setPrefEnabled(InfoActivity.this, prefKey, checked);
                GeminiPowerService.performHaptic(InfoActivity.this);
            }
        });
        row.addView(sw);

        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !sw.isChecked();
                sw.setChecked(next, true);
                GeminiPowerService.setPrefEnabled(InfoActivity.this, prefKey, next);
                GeminiPowerService.performHaptic(InfoActivity.this);
            }
        });

        wrapper.addView(row);
        if (showDivider) {
            wrapper.addView(createRowDivider(dpInt(64)));
        }
        return wrapper;
    }

    private LinearLayout createTileAdderRow(String title, String sub, boolean showDivider, View.OnClickListener onClick) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        row.setClickable(true);
        row.setOnClickListener(onClick);

        row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_TILE, 34, false));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(14), 0, dpInt(12), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText(title);
        AppTypography.applyRowTitle(tvT);
        col.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText(sub);
        AppTypography.applyBody(tvS);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);
        row.addView(col);

        TextView pill = new TextView(this);
        pill.setText("Add");
        AppTypography.applyButtonLabel(pill, 12f);
        pill.setTextColor(EliteUiComponents.COL_ACCENT);
        pill.setPadding(dpInt(12), dpInt(7), dpInt(12), dpInt(7));
        pill.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 999f, EliteUiComponents.COL_ACCENT_SOFT, EliteUiComponents.COL_ACCENT_SOFT,
                0x365B95FF, 0x365B95FF, 0x365B95FF
        ));
        row.addView(pill);

        wrapper.addView(row);
        if (showDivider) {
            wrapper.addView(createRowDivider(dpInt(64)));
        }
        return wrapper;
    }

    private void showProtectionMode() {
        int selected = !GeminiPowerService.getPrefs(this).contains(GeminiPowerService.PREF_KEEP_ALIVE_SHIELD)
                ? 0 : GeminiPowerService.isKeepAliveShieldEnabled(this) ? 1 : 2;
        String[] choices = {L10n.tr("Auto · after two memory evictions in 24 hours"),
                L10n.tr("Whenever gestures are enabled"), L10n.tr("Off")};
        L10n.show(new android.app.AlertDialog.Builder(this).setTitle(L10n.tr("Unload protection"))
                .setSingleChoiceItems(choices, selected, (dialog, index) -> {
                    dialog.dismiss();
                    if (index == 0) GestureProtection.selectAuto(this);
                    else GeminiPowerService.setKeepAliveShieldEnabled(this, index == 1);
                    updateStatusIndicators();
                }).setNegativeButton(L10n.tr("Cancel"), null).create());
    }

    private String shieldSummary() {
        boolean enabled = GeminiPowerService.isKeepAliveShieldEnabled(this);
        if (!enabled) {
            if (GestureProtection.supportsAuto(OemDriverRegistry.getActiveDriver(this).getDriverId())
                    && !GeminiPowerService.getPrefs(this).contains(GeminiPowerService.PREF_KEEP_ALIVE_SHIELD)) {
                return L10n.tr("Auto · after two memory evictions in 24 hours");
            }
            return L10n.tr("Protection off");
        }
        if (!GeminiPowerService.isMasterEnabled(this)) return L10n.tr("Paused with gestures");
        if (!KeepAliveShieldService.isRunning()) return L10n.tr("Enabled · the service has not started yet");
        return L10n.tr(GestureProtection.automatic(this)
                ? "Auto · active after repeated memory evictions"
                : "Protection active");
    }

    private void addServiceChannels(LinearLayout sheet, boolean modern) {
        String guardSub = L10n.tr("Service status and disconnect alert");
        View.OnClickListener guard = v -> ServiceGuardDialog.show(this);
        sheet.addView(modern ? ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_READINESS_SHIELD, EliteUiComponents.PAL_SAPPHIRE,
                "ServiceGuard", guardSub, true, guard)
                : createSheetNavRow(EliteUiComponents.ICON_READINESS_SHIELD, "ServiceGuard", guardSub, true, guard));

        String checkTitle = L10n.tr("Gestures and app stops");
        String checkSub = L10n.tr("Check the service and view the past 24 hours on this phone");
        View.OnClickListener check = v -> LocalServiceDialog.show(this);
        sheet.addView(modern ? ModernShellRenderer.createChromaticSheetNavRow(
                this, dp, EliteUiComponents.ICON_READINESS_SHIELD, EliteUiComponents.PAL_EMERALD,
                checkTitle, checkSub, true, check)
                : createSheetNavRow(EliteUiComponents.ICON_READINESS_SHIELD, checkTitle, checkSub, true, check));

        for (String id : new String[]{ServiceChannels.SHIELD, ServiceChannels.VOICE}) {
            boolean voice = ServiceChannels.VOICE.equals(id);
            if (voice && BuildFlavor.IS_LITE) continue;
            String title = L10n.tr(voice ? "Voice notification" : "Protection notification");
            String sub = L10n.tr(voice
                    ? "To hide the notification, turn off only Voice Launch in the list of categories."
                    : "To hide the notification, turn off only Sleep shield (background protection) in the list of categories.");
            int icon = voice ? EliteUiComponents.ICON_VOICE_WAVE : EliteUiComponents.ICON_BELL_BOOST;
            View.OnClickListener tap = v -> ServiceChannels.open(this, id);
            sheet.addView(modern ? ModernShellRenderer.createChromaticSheetNavRow(
                    this, dp, icon, EliteUiComponents.PAL_SAPPHIRE, title, sub, true, tap)
                    : createSheetNavRow(icon, title, sub, true, tap));
        }
    }

    private LinearLayout createSheetNavRow(int iconType, String title, String sub,
                                           boolean showDivider, View.OnClickListener onClick) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        row.setClickable(true);
        row.setOnClickListener(onClick);

        row.addView(new EliteUiComponents.MonochromeIconWell(this, iconType, 34, false));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(14), 0, dpInt(8), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText(title);
        AppTypography.applyRowTitle(tvT);
        col.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText(sub);
        AppTypography.applyBody(tvS);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);
        row.addView(col);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(20f);
        chevron.setTextColor(EliteUiComponents.COL_TERTIARY);
        row.addView(chevron);

        wrapper.addView(row);
        if (showDivider) {
            wrapper.addView(createRowDivider(dpInt(64)));
        }
        return wrapper;
    }

    private LinearLayout createSpecKeyValRow(String key, String val, boolean showDivider) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(13), dpInt(16), dpInt(13));

        TextView tvK = new TextView(this);
        tvK.setText(key);
        AppTypography.applyBody(tvK);
        tvK.setTextSize(13.5f);
        tvK.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tvK);

        TextView tvV = new TextView(this);
        tvV.setText(val);
        AppTypography.applyMonoData(tvV, 12f, false);
        tvV.setTextColor(EliteUiComponents.COL_PLATINUM);
        tvV.setPadding(dpInt(10), dpInt(5), dpInt(10), dpInt(5));
        tvV.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 8f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                0x18FFFFFF, 0x18FFFFFF, 0x18FFFFFF
        ));
        row.addView(tvV);

        wrapper.addView(row);
        if (showDivider) {
            wrapper.addView(createRowDivider(dpInt(16)));
        }
        return wrapper;
    }

    private View createRowDivider(int leftMarginPx) {
        View d = new View(this);
        d.setBackgroundColor(EliteUiComponents.COL_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1
        );
        lp.setMargins(leftMarginPx, 0, 0, 0);
        d.setLayoutParams(lp);
        return d;
    }

    private View createLedDot(int color) {
        View dot = new View(this);
        setLedColor(dot, color);
        return dot;
    }

    private void setLedColor(View dot, int color) {
        if (dot == null) {
            return;
        }
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        dot.setBackground(gd);
    }

    private final Runnable[] binderRetryCallbacks = new Runnable[]{
            new Runnable() {
                @Override
                public void run() {
                    runBinderRetryCheck();
                }
            },
            new Runnable() {
                @Override
                public void run() {
                    runBinderRetryCheck();
                }
            },
            new Runnable() {
                @Override
                public void run() {
                    runBinderRetryCheck();
                }
            }
    };

    private void runBinderRetryCheck() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        ShizukuHelper.requestBinderAsync(this);
        ShizukuHelper.ensureCopilotWatcherAsync(this);
        TriggerActivity.ensureSystemSettingsIfPermitted(this);
        KeepAliveShieldService.syncState(this);
        GeminiPowerService.reloadTriggerConfigs();
        updateStatusIndicators();
        SetupGuideDialog.refreshIfShowing();
    }

    @Override
    protected void onResume() {
        super.onResume();
        lastWalletCheck = 0L;
        if (videoBgView != null) {
            videoBgView.onHostResume();
        }
        EliteUiComponents.TiltLightController.start(this);
        GeminiPowerService.statusListener = serviceStateCallback;
        GeminiPowerService.setBackTapPulseListener(backTapPulseListener);
        ShizukuHelper.requestBinderAsync(this);
        ShizukuHelper.ensureCopilotWatcherAsync(this);
        TriggerActivity.ensureSystemSettingsIfPermitted(this);
        GeminiPowerService.reloadTriggerConfigs();
        updateStatusIndicators();
        SetupGuideDialog.refreshIfShowing();
        refreshLabMiniDashboard();
        refreshNotificationPermissionRowUi();
        if (autoPowerSwitch != null) autoPowerSwitch.setChecked(RestoreScope.vivoAuto(this), false);
        newsEntry.refresh(UI_BG_EXEC);
        final Context resumeAppCtx = getApplicationContext();
        UI_BG_EXEC.execute(() -> {
            try {
                KeepAliveShieldService.syncState(resumeAppCtx);
                RerouteWidgetProvider.requestUpdate(resumeAppCtx);
            } catch (Throwable ignored) {}
        });
        refreshUpdateChoice();
        if (AppUpdateManager.isAutoCheckEnabled(this)) {
            AppUpdateManager.UpdateInfo cachedUpd = AppUpdateManager.getCachedUpdate(this);
            if (cachedUpd != null) {
                latestUpdateInfo = cachedUpd;
                applyUpdateUi(cachedUpd, false, false);
            }
            checkUpdatesAndApplyUi(false);
        }
        refreshAiEraserUi();
        binderRetryHandler.removeCallbacksAndMessages(null);
        // Handle async Shizuku binder delivery delay on OriginOS (3 staggered checks: 450ms, 900ms, 1400ms)
        binderRetryHandler.postDelayed(binderRetryCallbacks[0], 450L);
        binderRetryHandler.postDelayed(binderRetryCallbacks[1], 900L);
        binderRetryHandler.postDelayed(binderRetryCallbacks[2], 1400L);
    }

    @Override
    protected void onPause() {
        GeminiPowerService.setBackTapPulseListener(null);
        binderRetryHandler.removeCallbacksAndMessages(null);
        EliteUiComponents.attachBreathingPulse(masterStatusDot, false);
        EliteUiComponents.TiltLightController.stop();
        if (videoBgView != null) {
            videoBgView.onHostPause();
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        GeminiPowerService.setBackTapPulseListener(null);
        binderRetryHandler.removeCallbacksAndMessages(null);
        EliteUiComponents.attachBreathingPulse(masterStatusDot, false);
        EliteUiComponents.TiltLightController.stop();
        if (videoBgView != null) {
            videoBgView.onHostStop();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        OemDriverRegistry.removeConfigUpdateListener(uiProfileListener);
        if (newsEntry != null) newsEntry.dismiss();
        binderRetryHandler.removeCallbacksAndMessages(null);
        EliteUiComponents.attachBreathingPulse(masterStatusDot, false);
        EliteUiComponents.TiltLightController.stop();
        if (videoBgView != null) {
            videoBgView.onHostDestroy();
        }
        if (GeminiPowerService.statusListener == serviceStateCallback) {
            GeminiPowerService.statusListener = null;
        }
        super.onDestroy();
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
            Shizuku.removeRequestPermissionResultListener(requestPermissionResultListener);
        } catch (Throwable ignored) {
        }
    }

    private void applyMasterSwitchFromUi(boolean enabled) {
        HapticEngine.playReactorIgnite(this, enabled);
        GeminiPowerService.setMasterEnabled(this, enabled);
        if (videoBgView != null) {
            int bgStyle = getSavedBgTheme();
            boolean wantVideo = enabled && bgStyle != CinematicVideoBgView.THEME_STUDIO_MATTE;
            videoBgView.setLiveVideoEnabled(wantVideo);
            videoBgView.setActiveEnergy(enabled);
        }
        updateVideoToggleIcon();
        if (!enabled) {
            // Hint GC when pausing so RAM is freed immediately for heavy offline AI models
            Runtime.getRuntime().gc();
        }
        updateStatusIndicators();
        L10n.makeToast(
                this,
                enabled ? "App is active — all features restored" : "Pause: hooks, overlays, sensors and video stopped",
                Toast.LENGTH_SHORT
        ).show();
    }

    private LinearLayout createBlacklistNavRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(15), dpInt(13), dpInt(15), dpInt(13));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                OriginOsLabDialogs.showAppBlacklistDialog(InfoActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        updateStatusIndicators();
                    }
                });
            }
        });

        if (modernShellActive) {
            row.addView(new EliteUiComponents.ChromaticSquircleIconView(
                    this, EliteUiComponents.ICON_APP_SHIELD, 36, EliteUiComponents.PAL_CORAL));
        } else {
            row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_APP_SHIELD, 34, true));
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(13), 0, dpInt(8), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText("App exclusions (Offline AI)");
        tvT.setTextSize(14f);
        tvT.setTypeface(AppTypography.medium());
        tvT.setTextColor(EliteUiComponents.COL_INK);
        col.addView(tvT);

        int count = GeminiPowerService.getExcludedPackages(this).size();
        tvBlacklistSub.setText("Auto-pause of hooks and sensors (" + count + " in list)");
        tvBlacklistSub.setTextSize(11.5f);
        tvBlacklistSub.setTextColor(EliteUiComponents.COL_GOLD);
        tvBlacklistSub.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvBlacklistSub);
        row.addView(col);

        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(20f);
        chev.setTextColor(EliteUiComponents.COL_GOLD);
        row.addView(chev);
        return row;
    }

    private void openAgpsDialogWithPermission() {
        OriginOsLabDialogs.showAgpsDialog(this, new Runnable() {
            @Override
            public void run() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    requestPermissions(new String[]{
                            "android.permission.ACCESS_FINE_LOCATION",
                            "android.permission.ACCESS_COARSE_LOCATION"
                    }, REQ_LOCATION_AGPS);
                }
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(EXTRA_OPEN_UPDATE_DIALOG, false)) {
            openUpdateDialogOnResult = true;
            if (latestUpdateInfo != null && latestUpdateInfo.updateAvailable) {
                openUpdateDialog(latestUpdateInfo);
                openUpdateDialogOnResult = false;
            } else {
                checkUpdatesAndApplyUi(true);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION_AGPS) {
            boolean granted = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                openAgpsDialogWithPermission();
            } else {
                L10n.makeToast(this, "Without location access the satellite monitor and XTRA are unavailable", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_POST_NOTIFICATIONS) {
            refreshNotificationPermissionRowUi();
            if (latestUpdateInfo != null) {
                applyUpdateUi(latestUpdateInfo, false, false);
                if (latestUpdateInfo.updateAvailable && UpdateNotificationHelper.hasNotificationPermission(this)) {
                    UpdateNotificationHelper.showUpdateNotification(this, latestUpdateInfo, true);
                }
            }
        }
    }

    private void refreshNotificationPermissionRowUi() {
        if (tvNotifStateSub == null) {
            return;
        }
        String blockReason = UpdateNotificationHelper.getNotificationBlockReason(this);
        if (blockReason == null) {
            tvNotifStateSub.setText("Allowed · background check every 25–30 min (tap — test)");
            tvNotifStateSub.setTextColor(EliteUiComponents.COL_LED_GREEN);
        } else {
            tvNotifStateSub.setText(blockReason + " · tap to enable");
            tvNotifStateSub.setTextColor(EliteUiComponents.COL_LED_AMBER);
        }
    }

    private void updateStatusIndicators() {
        if (headerStatusText == null) {
            return;
        }
        boolean masterOn = GeminiPowerService.isMasterEnabled(this);
        GestureSetupCheck.State access = GestureSetupCheck.read(this);
        GestureSetupCheck.result(access);
        boolean a11yActive = access.ready() && !GestureSetupCheck.checking();
        boolean waitingForService = !a11yActive && masterOn && (access.listed || !access.readable || GestureSetupCheck.checking());
        boolean effectiveActive = masterOn && a11yActive;
        boolean shizukuInstalled = ShizukuHelper.isShizukuInstalled(this);
        boolean shizukuRunning = GeminiPowerService.isShizukuRunning(this);
        boolean shizukuPerm = ShizukuHelper.hasPermission();
        boolean hasWriteSecure = checkCallingOrSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == PackageManager.PERMISSION_GRANTED;
        int triggers = GeminiPowerService.getTriggerCount();

        // Sync 1-Click Master Switch Card & Video Background with QS Tile / Prefs
        refreshActionLabels();
        if (masterSwitch != null && masterSwitch.isChecked() != masterOn) {
            masterSwitch.setChecked(masterOn, false);
        }
        if (masterStatusDot != null) {
            boolean dotActive = modernShellActive ? effectiveActive : masterOn;
            setLedColor(masterStatusDot, dotActive ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
            EliteUiComponents.attachBreathingPulse(masterStatusDot, modernShellActive && effectiveActive);
        }
        if (tvMasterTitle != null) {
            tvMasterTitle.setText(masterOn ? "App is active" : "Paused · 0% load");
            tvMasterTitle.setTextColor(masterOn ? EliteUiComponents.COL_INK : EliteUiComponents.COL_LED_AMBER);
        }
        if (tvMasterSub != null) {
            tvMasterSub.setText(masterOn
                    ? "1-tap pause for offline AI and camera"
                    : "Hooks, sensors and overlays stopped");
        }
        if (videoBgView != null) {
            int bgStyle = getSavedBgTheme();
            boolean wantVideo = masterOn && bgStyle != CinematicVideoBgView.THEME_STUDIO_MATTE;
            if (videoBgView.isLiveVideoEnabled() != wantVideo) {
                videoBgView.setLiveVideoEnabled(wantVideo);
            }
            videoBgView.setActiveEnergy(masterOn);
        }
        updateVideoToggleIcon();
        if (tvBatteryOptSub != null) {
            boolean dozeOk = RomProfile.isIgnoringBatteryOptimizations(this);
            if (modernShellActive) {
                tvBatteryOptSub.setText(dozeOk
                        ? "Doze disabled ✓ · autostart " + RomProfile.getOsShortLabel(this)
                        : "Restricted by the system · allow background");
            } else {
                tvBatteryOptSub.setText(dozeOk
                        ? "Doze disabled ✓ · tap to check autostart " + RomProfile.getOsShortLabel(this)
                        : "Restricted by the system — tap to allow background work");
            }
            tvBatteryOptSub.setTextColor(dozeOk ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
        }
        if (swKeepAliveShield != null) {
            boolean shieldOn = GeminiPowerService.isKeepAliveShieldEnabled(this);
            if (swKeepAliveShield.isChecked() != shieldOn) {
                swKeepAliveShield.setChecked(shieldOn, false);
            }
            if (tvKeepAliveShieldSub != null) {
                tvKeepAliveShieldSub.setText(shieldSummary());
            }
        }
        if (tvBlacklistSub != null) {
            int blkCount = GeminiPowerService.getExcludedPackages(this).size();
            tvBlacklistSub.setText("Auto-pause of hooks and sensors (" + blkCount + " in list)");
        }
        if (tvNotifStateSub != null) {
            boolean notifOk = UpdateNotificationHelper.hasNotificationPermission(this);
            tvNotifStateSub.setText(notifOk
                    ? "Allowed · background check every 25–30 min (tap — test)"
                    : "Blocked by the system · tap to enable");
            tvNotifStateSub.setTextColor(notifOk ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
        }
        if (gestureServiceBanner != null) {
            boolean showAlert = masterOn && !a11yActive;
            gestureServiceBanner.setVisibility(showAlert ? View.VISIBLE : View.GONE);
            if (showAlert && gestureServiceHint != null) {
                gestureServiceHint.setText(L10n.tr(ShizukuHelper.accessibilityHint(this)));
            }
        }
        updateWalletView();
        refreshWalletAsync();

        // Top Bar Status Pill (LED signals state; label stays clean platinum)
        setLedColor(headerStatusDot, effectiveActive ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
        headerStatusText.setText(!masterOn ? "Paused" : (a11yActive ? "Active" : waitingForService ? "Standby" : "Off"));
        headerStatusText.setTextColor(EliteUiComponents.COL_PLATINUM);

        // Cockpit Dial / Modern Bento Readouts
        if (triggerDial != null) {
            triggerDial.setServiceActive(effectiveActive);
        }
        if (tvCockpitHeadline != null) {
            tvCockpitHeadline.setText(!masterOn
                    ? "Full pause mode"
                    : (a11yActive ? "Voice bridge ready" : waitingForService ? "Gesture service disconnected" : "Hook service is off"));
            tvCockpitHeadline.setTextColor(EliteUiComponents.COL_INK);
        }
        if (tvCockpitSubline != null) {
            tvCockpitSubline.setText(!masterOn
                    ? "Turn on the main switch at the top or the shade tile"
                    : (a11yActive
                            ? "Power hold 0.5 s · " + (shizukuRunning && shizukuPerm ? "Shizuku ready" : "Triggers active")
                            : L10n.tr(ShizukuHelper.accessibilityHint(this))));
        }

        // Cockpit Telemetry Bar (Classic mode only; null-safe in Modern)
        if (metricBridgeDot != null) {
            setLedColor(metricBridgeDot, a11yActive ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_RED);
        }
        if (tvMetricBridge != null) {
            tvMetricBridge.setText(a11yActive ? "Active" : waitingForService ? "No connection" : "Off");
        }
        if (tvMetricSessions != null) {
            tvMetricSessions.setText(String.format(Locale.US, "%02d", triggers));
        }

        // Update Hero Readiness Pill (Classic) & Readiness Atomic Card (Modern)
        refreshAiEraserUi();
        SetupGuideDialog.DiagnosticSummary guideDiag = SetupGuideDialog.inspect(this);
        if (overlayPermissionBanner != null) {
            overlayPermissionBanner.setVisibility(guideDiag.overlayGranted ? View.GONE : View.VISIBLE);
        }
        if (heroReadinessDot != null || tvHeroReadinessPill != null) {
            OriginOsTweaksEngine.ReadinessAudit readiness =
                    OriginOsTweaksEngine.evaluateReadiness(this, guideDiag.overlayGranted);
            if (heroReadinessDot != null) {
                setLedColor(heroReadinessDot,
                        readiness.showGreen() ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
            }
            if (tvHeroReadinessPill != null) {
                tvHeroReadinessPill.setText(readiness.scorePercent == 100
                        ? ("Readiness " + readiness.romLabel + ": 100%  ›")
                        : ("Readiness " + readiness.romLabel + ": " + readiness.scorePercent + "% · Configure ›"));
            }
        }

        // Live Setup Guide progress telemetry
        int readySteps = guideDiag.getReadyCount();
        if (tvCockpitGuideSub != null) {
            if (readySteps == SetupGuideDialog.TOTAL_AUTO_CHECKS) {
                tvCockpitGuideSub.setText(modernShellActive
                        ? "Instructions and answers to questions"
                        : "All 4 checks passed · Gestures, script and FAQ");
                tvCockpitGuideSub.setTextColor(EliteUiComponents.COL_SECONDARY);
            } else {
                tvCockpitGuideSub.setText(modernShellActive
                        ? (readySteps + " of " + SetupGuideDialog.TOTAL_AUTO_CHECKS + " ready · Configure")
                        : ("Passed " + readySteps + " of " + SetupGuideDialog.TOTAL_AUTO_CHECKS + " · Shizuku Auto-setup #1"));
                tvCockpitGuideSub.setTextColor(modernShellActive ? EliteUiComponents.COL_CYAN_ICE : EliteUiComponents.COL_ACCENT);
            }
        }
        if (tvSystemGuideSub != null) {
            if (readySteps == SetupGuideDialog.TOTAL_AUTO_CHECKS) {
                tvSystemGuideSub.setText("Done (4/4) · Gesture help, CTS and FAQ");
                tvSystemGuideSub.setTextColor(EliteUiComponents.COL_LED_GREEN);
            } else {
                tvSystemGuideSub.setText("Passed " + readySteps + " of " + SetupGuideDialog.TOTAL_AUTO_CHECKS + " · Live checklist (#1 Shizuku)");
                tvSystemGuideSub.setTextColor(EliteUiComponents.COL_ACCENT);
            }
        }

        // System Tab Privileges (unified finite-state machine matching Step #1)
        setLedColor(secureDot, hasWriteSecure ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_LED_AMBER);
        if (tvSecureState != null) {
            tvSecureState.setText(modernShellActive ? (hasWriteSecure ? "Granted" : "Restricted")
                    : (hasWriteSecure ? "Granted" : "Restricted"));
        }

        final ShizukuHelper.State sState = ShizukuHelper.getState(this);
        final boolean configDone = ShizukuHelper.isFullyConfigured(this);
        if (tvShizukuState != null) {
            if (sState == ShizukuHelper.State.NOT_INSTALLED) {
                setLedColor(shizukuDot, EliteUiComponents.COL_TERTIARY);
                tvShizukuState.setText("Not installed");
            } else if (sState == ShizukuHelper.State.NOT_RUNNING) {
                setLedColor(shizukuDot, configDone ? EliteUiComponents.COL_TERTIARY : EliteUiComponents.COL_LED_AMBER);
                tvShizukuState.setText("Not running");
            } else if (sState == ShizukuHelper.State.NO_PERMISSION) {
                setLedColor(shizukuDot, EliteUiComponents.COL_ACCENT);
                tvShizukuState.setText("Awaiting access");
            } else {
                setLedColor(shizukuDot, EliteUiComponents.COL_LED_GREEN);
                tvShizukuState.setText("Connected");
            }
        }

        if (shizukuActionSlot != null) {
            shizukuActionSlot.removeAllViews();
            shizukuActionSlot.addView(createRowDivider(0));
            String actionTitle;
            String actionSub;
            actionTitle = "Selective Shizuku setup";
            actionSub = configDone ? "Gesture service connected · Select actions"
                    : "Choose settings to change";
            if (modernShellActive) {
                shizukuActionSlot.addView(ModernShellRenderer.createChromaticSheetNavRow(
                        this, dp,
                        EliteUiComponents.ICON_TERMINAL_BOLT,
                        configDone ? EliteUiComponents.PAL_EMERALD : EliteUiComponents.PAL_AMBER,
                        actionTitle,
                        actionSub,
                        false,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                HapticEngine.playClick(InfoActivity.this, v);
                                handleShizukuStepClick();
                            }
                        }
                ));
            } else {
                shizukuActionSlot.addView(createSheetNavRow(
                        EliteUiComponents.ICON_TERMINAL_BOLT,
                        actionTitle,
                        actionSub,
                        false,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                HapticEngine.playClick(InfoActivity.this, v);
                                handleShizukuStepClick();
                            }
                        }
                ));
            }
        }

        if (!modernShellActive || (tvDebloatSub != null && tvDebloatSub.isShown())) {
            refreshAppAudit();
        }
    }

    private boolean appAuditRunning;

    private void refreshAppAudit() {
        if (tvDebloatSub != null && !appAuditRunning) {
            appAuditRunning = true;
            final boolean shizukuReady = ShizukuHelper.isBinderAlive() && ShizukuHelper.hasPermission();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final OriginOsDebloatEngine.AuditReport report;
                    try {
                        report = OriginOsDebloatEngine.scanSystem(InfoActivity.this);
                    } catch (RuntimeException error) {
                        runOnUiThread(() -> {
                            appAuditRunning = false;
                            if (!isFinishing() && !isDestroyed()) tvDebloatSub.setText("App check error");
                        });
                        return;
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            appAuditRunning = false;
                            if (tvDebloatSub == null || isFinishing() || isDestroyed()) {
                                return;
                            }
                            int activeDisableCount = report.level1Active.size()
                                    + report.getLevel2EligibleCount()
                                    + report.getLevel3Count();
                            if (activeDisableCount > 0) {
                                tvDebloatSub.setText(L10n.tr(
                                        "Found to clean: " + activeDisableCount
                                                + (report.bgMuteActive.isEmpty() ? "" : " · Background: " + report.bgMuteActive.size())
                                                + (shizukuReady ? " · Done" : " · Shizuku required")
                                ));
                            } else if (report.getTotalUndoAvailable() > 0) {
                                tvDebloatSub.setText(L10n.tr("Packages disabled: " + report.getTotalUndoAvailable() + " · Rollback available"));
                            } else {
                                tvDebloatSub.setText(L10n.tr("No active packages from the list found"));
                            }
                        }
                    });
                }
            }).start();
        }
        L10n.translateTree(topBar);
        L10n.translateTree(stageContainer);
    }

    private void configureEdgeToEdgeWindow() {
        try {
            Window w = getWindow();
            if (w == null) {
                return;
            }
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.setDecorFitsSystemWindows(false);
                WindowInsetsController ic = w.getInsetsController();
                if (ic != null) {
                    ic.setSystemBarsAppearance(
                            0,
                            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    );
                }
            } else {
                w.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                );
            }
        } catch (Throwable ignored) {
        }
    }

    private void handleShizukuStepClick() {
        PrivacyActivity.open(this, true);
    }

    private void openOrDownloadShizuku() {
        try {
            if (ShizukuHelper.isShizukuInstalled(this)) {
                Intent i = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
                if (i != null) {
                    startActivity(i);
                    return;
                }
            }
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app")));
        } catch (Throwable ignored) {
        }
    }

    private void openAccessibilitySettings() {
        GestureSetupCheck.watchSettings(this);
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Throwable ignored) {
        }
    }

    private void requestAddTile(Class<?> tileServiceClass, final String tileLabel) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                StatusBarManager sbm = (StatusBarManager) getSystemService(Context.STATUS_BAR_SERVICE);
                if (sbm != null) {
                    ComponentName comp = new ComponentName(this, tileServiceClass);
                    int tileIconRes = CircleTileService.class.equals(tileServiceClass)
                            ? R.drawable.ic_qs_circle
                            : (MasterToggleTileService.class.equals(tileServiceClass)
                                    ? R.drawable.ic_qs_power
                                    : (DnsToggleTileService.class.equals(tileServiceClass)
                                            ? R.drawable.ic_qs_dns
                                            : R.drawable.ic_qs_gemini));
                    sbm.requestAddTileService(
                            comp,
                            tileLabel,
                            Icon.createWithResource(this, tileIconRes),
                            getMainExecutor(),
                            new Consumer<Integer>() {
                                @Override
                                public void accept(Integer result) {
                                    if (result != null && result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                                        showObsidianBanner("Tile added to the shade", true);
                                    }
                                }
                            }
                    );
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        showObsidianBanner("Open the shade → Edit → \"" + tileLabel + "\"", true);
    }

    private void openOriginPermissions(String packageName) {
        RomProfile.openBackgroundPermissions(this, packageName);
        String message = getPackageName().equals(packageName)
                ? "Enable Autostart, Background windows and Lock screen"
                : "Allow background mode and lock screen for Google";
        showObsidianBanner(message, true);
    }

    private LinearLayout createDebloatNavRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(15), dpInt(13), dpInt(15), dpInt(13));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDebloatSheetDialog();
            }
        });

        if (modernShellActive) {
            row.addView(new EliteUiComponents.ChromaticSquircleIconView(
                    this, EliteUiComponents.ICON_CLEAN_SHIELD, 36, EliteUiComponents.PAL_AMETHYST));
        } else {
            row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_CLEAN_SHIELD, 34, true));
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(13), 0, dpInt(8), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText("System apps " + RomProfile.getOsShortLabel(this));
        tvT.setTextSize(14f);
        tvT.setTypeface(AppTypography.medium());
        tvT.setTextColor(EliteUiComponents.COL_INK);
        col.addView(tvT);

        tvDebloatSub.setText("Auditing OriginOS components...");
        tvDebloatSub.setTextSize(11.5f);
        tvDebloatSub.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvDebloatSub.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvDebloatSub);
        row.addView(col);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(20f);
        chevron.setTextColor(EliteUiComponents.COL_GOLD);
        row.addView(chevron);
        return row;
    }

    private void openDebloatSheetDialog() {
        final OriginOsDebloatEngine.AuditReport report = OriginOsDebloatEngine.scanSystem(this);
        final boolean shizukuRunning = GeminiPowerService.isShizukuRunning(this);
        final boolean shizukuPerm = ShizukuHelper.hasPermission();
        final boolean shizukuReady = shizukuRunning && shizukuPerm;

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dpInt(16), dpInt(16), dpInt(16), dpInt(16));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpInt(18), dpInt(18), dpInt(18), dpInt(18));
        card.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 22f,
                EliteUiComponents.COL_SOLID_SURFACE_TOP, EliteUiComponents.COL_SOLID_SURFACE_BOT,
                0x35D6B370, 0x16FFFFFF, 0x0AFFFFFF
        ));

        // Dialog Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_CLEAN_SHIELD, 38, true));

        LinearLayout hdrTxt = new LinearLayout(this);
        hdrTxt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hdrLp.setMargins(dpInt(12), 0, 0, 0);
        hdrTxt.setLayoutParams(hdrLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("Cleanup " + RomProfile.getOsShortLabel(this));
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(AppTypography.medium());
        tvTitle.setTextColor(EliteUiComponents.COL_INK);
        hdrTxt.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText("Group actions · " + RomProfile.getOsShortLabel(this));
        tvSub.setTextSize(11.5f);
        tvSub.setTextColor(EliteUiComponents.COL_SECONDARY);
        hdrTxt.addView(tvSub);
        hdr.addView(hdrTxt);
        card.addView(hdr);

        View div1 = createRowDivider(0);
        LinearLayout.LayoutParams divLp1 = (LinearLayout.LayoutParams) div1.getLayoutParams();
        divLp1.setMargins(0, dpInt(14), 0, dpInt(10));
        card.addView(div1);

        // Toggle 1: Level 1 + Background Mute
        final boolean[] selLvl1 = new boolean[]{false};
        final EliteUiComponents.PrecisionSwitchView sw1 = new EliteUiComponents.PrecisionSwitchView(this, selLvl1[0]);
        card.addView(createDebloatOptionRow(
                "vivo feeds, widgets and services",
                "Found " + report.level1Active.size() + " disabled · " + report.bgMuteActive.size() + " in background (HiBoard, Quick Apps, widgets)",
                sw1,
                selLvl1
        ));

        // Toggle 2: Replaceable built-in (with alternative summary)
        int l2Count = report.getLevel2EligibleCount();
        StringBuilder altDesc = new StringBuilder();
        if (report.altBrowserLabel != null && report.browserActive) {
            altDesc.append(report.altBrowserLabel);
        }
        if (report.altImeId != null && !report.chineseImesActive.isEmpty()) {
            if (altDesc.length() > 0) altDesc.append(" · ");
            altDesc.append(report.altImeLabel);
        }
        if (report.altStoreLabel != null && report.appStoreActive) {
            if (altDesc.length() > 0) altDesc.append(" · ");
            altDesc.append(report.altStoreLabel);
        }
        final boolean l2Available = l2Count > 0;
        final boolean[] selLvl2 = new boolean[]{false};
        final EliteUiComponents.PrecisionSwitchView sw2 = new EliteUiComponents.PrecisionSwitchView(this, selLvl2[0]);
        sw2.setEnabled(l2Available);
        card.addView(createDebloatOptionRow(
                "Vivo Browser, keyboards and V-Appstore",
                l2Available ? ("Found " + l2Count + " · Replacement: " + altDesc) : "Protected or already optimized",
                sw2,
                l2Available ? selLvl2 : new boolean[]{false}
        ));

        // Toggle 3: Preloaded Chinese Media/Promo
        final boolean[] selLvl3 = new boolean[]{false};
        final EliteUiComponents.PrecisionSwitchView sw3 = new EliteUiComponents.PrecisionSwitchView(this, selLvl3[0]);
        card.addView(createDebloatOptionRow(
                "Chinese videos, readers and promos",
                report.getLevel3Count() > 0
                        ? ("Found " + report.getLevel3Count() + " (Douyin, Kuaishou, Sohu, readers)")
                        : "Not found or already disabled",
                sw3,
                selLvl3
        ));

        // Selective per-package inspector (collapsible list inside scroll well)
        final List<OriginOsDebloatEngine.DebloatPackageItem> detailedItems =
                OriginOsDebloatEngine.scanDetailedPackages(this);
        final TextView tvStatusBox = new TextView(this);
        final TextView btnRestore = createDialogPillButton("Rollback (" + report.getTotalUndoAvailable() + ")", false);

        if (!detailedItems.isEmpty()) {
            final LinearLayout selContainer = new LinearLayout(this);
            selContainer.setOrientation(LinearLayout.VERTICAL);
            selContainer.setVisibility(View.GONE);

            ScrollView selScroll = new ScrollView(this);
            selScroll.setVerticalScrollBarEnabled(false);
            selScroll.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dpInt(215)
            ));
            final LinearLayout selListBox = new LinearLayout(this);
            selListBox.setOrientation(LinearLayout.VERTICAL);
            selListBox.setPadding(dpInt(10), dpInt(6), dpInt(10), dpInt(6));
            selListBox.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                    dp, 12f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                    0x1EFFFFFF, 0x0CFFFFFF, 0x06FFFFFF
            ));
            selScroll.addView(selListBox);
            selContainer.addView(selScroll);

            final Runnable[] renderSelRef = new Runnable[1];
            renderSelRef[0] = new Runnable() {
                @Override
                public void run() {
                    selListBox.removeAllViews();
                    List<OriginOsDebloatEngine.DebloatPackageItem> fresh =
                            OriginOsDebloatEngine.scanDetailedPackages(InfoActivity.this);
                    for (int i = 0; i < fresh.size(); i++) {
                        final OriginOsDebloatEngine.DebloatPackageItem item = fresh.get(i);
                        if (i > 0) {
                            View d = createRowDivider(0);
                            selListBox.addView(d);
                        }
                        LinearLayout pRow = new LinearLayout(InfoActivity.this);
                        pRow.setOrientation(LinearLayout.HORIZONTAL);
                        pRow.setGravity(Gravity.CENTER_VERTICAL);
                        pRow.setPadding(dpInt(2), dpInt(7), dpInt(2), dpInt(7));

                        LinearLayout pCol = new LinearLayout(InfoActivity.this);
                        pCol.setOrientation(LinearLayout.VERTICAL);
                        pCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                        TextView tvName = new TextView(InfoActivity.this);
                        tvName.setText(item.label);
                        tvName.setTextSize(12.2f);
                        tvName.setTypeface(AppTypography.medium(InfoActivity.this));
                        tvName.setTextColor(EliteUiComponents.COL_INK);
                        pCol.addView(tvName);

                        boolean disabledOrMuted = !item.enabled || (item.bgMuteOnly && item.mutedInPrefs);
                        String st = !item.enabled ? "Disabled"
                                : (item.bgMuteOnly && item.mutedInPrefs ? "Frozen (background)" : "Active");
                        TextView tvMeta = new TextView(InfoActivity.this);
                        tvMeta.setText("Lv." + item.level + (item.bgMuteOnly ? " · Background" : "") + " · " + st);
                        tvMeta.setTextSize(10f);
                        tvMeta.setTextColor(disabledOrMuted ? EliteUiComponents.COL_LED_AMBER : EliteUiComponents.COL_SECONDARY);
                        pCol.addView(tvMeta);
                        pRow.addView(pCol);

                        final TextView actBtn = new TextView(InfoActivity.this);
                        actBtn.setText(disabledOrMuted ? "Enable" : (item.bgMuteOnly ? "To sleep" : "Off"));
                        actBtn.setTextSize(11f);
                        actBtn.setTypeface(AppTypography.semiBold(InfoActivity.this));
                        actBtn.setTextColor(disabledOrMuted ? EliteUiComponents.COL_LED_GREEN : EliteUiComponents.COL_ACCENT);
                        actBtn.setPadding(dpInt(10), dpInt(5), dpInt(10), dpInt(5));
                        actBtn.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                                dp, 999f, 0x22FFFFFF, 0x16FFFFFF, 0x28FFFFFF, 0x12FFFFFF, 0x06FFFFFF
                        ));
                        final boolean restoreTarget = disabledOrMuted;
                        actBtn.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                GeminiPowerService.performHaptic(InfoActivity.this);
                                actBtn.setEnabled(false);
                                OriginOsDebloatEngine.toggleSinglePackage(
                                        InfoActivity.this,
                                        item.pkg,
                                        restoreTarget,
                                        new OriginOsDebloatEngine.DebloatCallback() {
                                            @Override
                                            public void onProgress(String statusText) {
                                                tvStatusBox.setText(statusText);
                                            }

                                            @Override
                                            public void onComplete(boolean success, String summaryMessage) {
                                                tvStatusBox.setText(summaryMessage);
                                                OriginOsDebloatEngine.AuditReport after =
                                                        OriginOsDebloatEngine.scanSystem(InfoActivity.this);
                                                int u = after.getTotalUndoAvailable();
                                                if (u > 0 && shizukuReady) {
                                                    btnRestore.setText("Rollback (" + u + ")");
                                                    btnRestore.setVisibility(View.VISIBLE);
                                                } else if (u == 0) {
                                                    btnRestore.setVisibility(View.GONE);
                                                }
                                                renderSelRef[0].run();
                                                updateStatusIndicators();
                                            }
                                        }
                                );
                            }
                        });
                        pRow.addView(actBtn);
                        selListBox.addView(pRow);
                    }
                }
            };

            LinearLayout selBar = new LinearLayout(this);
            selBar.setOrientation(LinearLayout.HORIZONTAL);
            selBar.setGravity(Gravity.CENTER_VERTICAL);
            selBar.setPadding(0, dpInt(6), 0, dpInt(4));
            selBar.setClickable(true);

            TextView tvSelTitle = new TextView(this);
            tvSelTitle.setText("Selectively by package (" + detailedItems.size() + ")");
            tvSelTitle.setTextSize(12f);
            tvSelTitle.setTypeface(AppTypography.semiBold(this));
            tvSelTitle.setTextColor(EliteUiComponents.COL_ACCENT);
            tvSelTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            selBar.addView(tvSelTitle);

            final TextView tvSelArrow = new TextView(this);
            tvSelArrow.setText("List ▾");
            tvSelArrow.setTextSize(11.5f);
            tvSelArrow.setTypeface(AppTypography.semiBold(this));
            tvSelArrow.setTextColor(EliteUiComponents.COL_SECONDARY);
            selBar.addView(tvSelArrow);

            selBar.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    HapticEngine.playDockTick(InfoActivity.this, v);
                    boolean open = selContainer.getVisibility() != View.VISIBLE;
                    if (open) {
                        renderSelRef[0].run();
                    }
                    selContainer.setVisibility(open ? View.VISIBLE : View.GONE);
                    tvSelArrow.setText(open ? "Hide ▴" : "List ▾");
                }
            });
            card.addView(selBar);
            card.addView(selContainer);
        }

        // Status / Live Progress Box
        tvStatusBox.setTextSize(11.5f);
        tvStatusBox.setTextColor(EliteUiComponents.COL_PLATINUM);
        tvStatusBox.setPadding(dpInt(12), dpInt(10), dpInt(12), dpInt(10));
        tvStatusBox.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 12f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                0x1AFFFFFF, 0x0CFFFFFF, 0x06FFFFFF
        ));
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        stLp.setMargins(0, dpInt(10), 0, dpInt(14));
        tvStatusBox.setLayoutParams(stLp);
        if (!shizukuRunning) {
            tvStatusBox.setText("To run cleanup, start the Shizuku server. Already disabled in the system: " + report.alreadyDisabledCount);
        } else if (!shizukuPerm) {
            tvStatusBox.setText("The Shizuku server is running — grant the app access for cleanup.");
        } else {
            tvStatusBox.setText("Choose groups manually. Rollback only affects Reroute actions. Previously disabled apps can be restored one by one.");
        }
        card.addView(tvStatusBox);

        // Action Bar
        LinearLayout btnBar = new LinearLayout(this);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        btnBar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        final TextView btnClose = createDialogPillButton("Close", false);
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        btnBar.addView(btnClose);

        final int undoTotal = report.getTotalUndoAvailable();
        if (undoTotal <= 0 || !shizukuReady) {
            btnRestore.setVisibility(View.GONE);
        } else {
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rLp.setMargins(dpInt(8), 0, 0, 0);
            btnRestore.setLayoutParams(rLp);
        }
        btnBar.addView(btnRestore);

        String primaryLabel;
        if (!shizukuRunning) {
            primaryLabel = ShizukuHelper.isShizukuInstalled(this) ? "Open Shizuku" : "Download Shizuku";
        } else if (!shizukuPerm) {
            primaryLabel = "Grant access";
        } else {
            primaryLabel = "Clear";
        }

        final TextView btnPrimary = createDialogPillButton(primaryLabel, true);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        pLp.setMargins(dpInt(8), 0, 0, 0);
        btnPrimary.setLayoutParams(pLp);
        btnBar.addView(btnPrimary);

        btnRestore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btnPrimary.setEnabled(false);
                btnRestore.setEnabled(false);
                btnClose.setEnabled(false);
                OriginOsDebloatEngine.runRestore(InfoActivity.this, new OriginOsDebloatEngine.DebloatCallback() {
                    @Override
                    public void onProgress(String statusText) {
                        tvStatusBox.setText(statusText);
                    }

                    @Override
                    public void onComplete(boolean success, String summaryMessage) {
                        tvStatusBox.setText(summaryMessage);
                        btnRestore.setVisibility(View.GONE);
                        btnPrimary.setEnabled(true);
                        btnClose.setEnabled(true);
                        updateStatusIndicators();
                    }
                });
            }
        });

        btnPrimary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!shizukuRunning) {
                    dialog.dismiss();
                    openOrDownloadShizuku();
                    return;
                }
                if (!shizukuPerm) {
                    dialog.dismiss();
                    ShizukuHelper.requestPermission(ShizukuHelper.SHIZUKU_REQ_CODE);
                    return;
                }
                if (!selLvl1[0] && !selLvl2[0] && !selLvl3[0]) {
                    L10n.makeToast(InfoActivity.this, "Select at least one cleanup level", Toast.LENGTH_SHORT).show();
                    return;
                }
                btnPrimary.setEnabled(false);
                btnRestore.setEnabled(false);
                btnClose.setEnabled(false);
                dialog.setCancelable(false);

                OriginOsDebloatEngine.runDebloat(
                        InfoActivity.this, selLvl1[0], selLvl2[0], selLvl3[0],
                        new OriginOsDebloatEngine.DebloatCallback() {
                            @Override
                            public void onProgress(String statusText) {
                                tvStatusBox.setText(statusText);
                            }

                            @Override
                            public void onComplete(boolean success, String summaryMessage) {
                                dialog.setCancelable(true);
                                tvStatusBox.setText(summaryMessage);
                                btnPrimary.setVisibility(View.GONE);
                                OriginOsDebloatEngine.AuditReport after = OriginOsDebloatEngine.scanSystem(InfoActivity.this);
                                if (after.getTotalUndoAvailable() > 0) {
                                    btnRestore.setText("Rollback (" + after.getTotalUndoAvailable() + ")");
                                    btnRestore.setVisibility(View.VISIBLE);
                                    btnRestore.setEnabled(true);
                                }
                                btnClose.setText("Done");
                                btnClose.setEnabled(true);
                                updateStatusIndicators();
                            }
                        }
                );
            }
        });

        card.addView(btnBar);
        outer.addView(card);
        ScrollView outerScroll = new ScrollView(this);
        outerScroll.setVerticalScrollBarEnabled(false);
        outerScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        outerScroll.addView(outer);
        dialog.setContentView(outerScroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
        }
        L10n.show(dialog);
    }

    private LinearLayout createDebloatOptionRow(String title, String subtitle,
                                                final EliteUiComponents.PrecisionSwitchView sw,
                                                final boolean[] flagHolder) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dpInt(8), 0, dpInt(8));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(0, 0, dpInt(12), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextSize(13.5f);
        tvT.setTypeface(AppTypography.medium());
        tvT.setTextColor(EliteUiComponents.COL_INK);
        col.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText(subtitle);
        tvS.setTextSize(11f);
        tvS.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);
        row.addView(col);

        sw.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                flagHolder[0] = checked;
                GeminiPowerService.performHaptic(InfoActivity.this);
            }
        });
        row.addView(sw);
        if (sw.isEnabled()) {
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean next = !sw.isChecked();
                    sw.setChecked(next, true);
                    flagHolder[0] = next;
                    GeminiPowerService.performHaptic(InfoActivity.this);
                }
            });
        }
        return row;
    }

    private TextView createDialogPillButton(String label, boolean primaryCta) {
        TextView btn = new TextView(this);
        btn.setText(label);
        AppTypography.applyButtonLabel(btn, 13f);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dpInt(18), dpInt(11), dpInt(18), dpInt(11));
        if (primaryCta) {
            btn.setTextColor(EliteUiComponents.COL_CTA_INK);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.RECTANGLE);
            gd.setCornerRadius(999f);
            gd.setColor(EliteUiComponents.COL_CTA_BG);
            btn.setBackground(gd);
        } else {
            btn.setTextColor(EliteUiComponents.COL_PLATINUM);
            btn.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                    dp, 999f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                    0x1EFFFFFF, 0x1EFFFFFF, 0x1EFFFFFF
            ));
        }
        btn.setClickable(true);
        EliteUiComponents.attachPressPhysics(btn, 0.96f);
        return btn;
    }

    private LinearLayout createUpdateCheckRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(15), dpInt(13), dpInt(15), dpInt(13));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (latestUpdateInfo != null && latestUpdateInfo.updateAvailable) {
                    openUpdateDialog(latestUpdateInfo);
                } else {
                    checkUpdatesAndApplyUi(true);
                }
            }
        });

        row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_DOWNLOAD_UPDATE, 34, false));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(13), 0, dpInt(8), 0);
        col.setLayoutParams(colLp);

        tvUpdateTitle.setText("Check for updates");
        tvUpdateTitle.setTextSize(14f);
        tvUpdateTitle.setTypeface(AppTypography.medium());
        tvUpdateTitle.setTextColor(EliteUiComponents.COL_INK);
        col.addView(tvUpdateTitle);

        tvUpdateSub.setText("Build " + AppUpdateManager.getShortCurrentVersion(this) + " · " + OTA_EDITION);
        refreshUpdateChoice();
        tvUpdateSub.setTextSize(11.5f);
        tvUpdateSub.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvUpdateSub.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvUpdateSub);
        row.addView(col);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(20f);
        chevron.setTextColor(EliteUiComponents.COL_TERTIARY);
        row.addView(chevron);
        return row;
    }

    private LinearLayout createAutoUpdateToggleRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(15), dpInt(13), dpInt(15), dpInt(13));

        row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_SLIDERS, 34, false));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(13), 0, dpInt(10), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText("Auto-check for updates");
        tvT.setTextSize(14f);
        tvT.setTypeface(AppTypography.medium());
        tvT.setTextColor(EliteUiComponents.COL_INK);
        col.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText("Background checks for versions, news and profiles");
        tvS.setTextSize(11.5f);
        tvS.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);
        row.addView(col);

        boolean enabled = AppUpdateManager.isAutoCheckEnabled(this);
        final EliteUiComponents.PrecisionSwitchView sw = new EliteUiComponents.PrecisionSwitchView(this, enabled);
        autoUpdatesSwitch = sw;
        sw.setOnToggleListener(this::changeAutomaticUpdates);
        row.addView(sw);
        row.setOnClickListener(v -> changeAutomaticUpdates(!sw.isChecked()));
        return row;
    }

    private void changeAutomaticUpdates(boolean checked) {
        GeminiPowerService.performHaptic(this);
        if (checked && !UpdateConsent.allowed(this)) {
            autoUpdatesSwitch.setChecked(false, false);
            UpdateConsent.ask(this, () -> {
                if (UpdateConsent.allowed(this)) changeAutomaticUpdates(true);
                else refreshUpdateChoice();
            });
            return;
        }
        AppUpdateManager.setAutoCheckEnabled(this, checked);
        refreshUpdateChoice();
        if (checked) checkUpdatesAndApplyUi(false);
    }

    private void refreshUpdateChoice() {
        if (autoUpdatesSwitch != null) autoUpdatesSwitch.setChecked(AppUpdateManager.isAutoCheckEnabled(this), false);
        if (!UpdateConsent.allowed(this)) {
            openUpdateDialogOnResult = false;
            latestUpdateInfo = null;
            if (bottomDock != null) bottomDock.setTabBadge(3, false);
            if (cockpitUpdateBanner != null) cockpitUpdateBanner.setVisibility(View.GONE);
            if (tvUpdateTitle != null) {
                tvUpdateTitle.setText(modernShellActive ? "OTA updates" : "Check for updates");
                tvUpdateTitle.setTextColor(EliteUiComponents.COL_INK);
            }
            if (tvUpdateSub != null) {
                tvUpdateSub.setText((L10n.isEnglish() ? "Off · v" : "Off · v")
                        + AppUpdateManager.getShortCurrentVersion(this) + " · " + OTA_EDITION);
                tvUpdateSub.setTextColor(EliteUiComponents.COL_SECONDARY);
            }
        } else if (!AppUpdateManager.isAutoCheckEnabled(this) && tvUpdateSub != null && latestUpdateInfo == null) {
            tvUpdateSub.setText((L10n.isEnglish() ? "Manual · v" : "Manual · v")
                    + AppUpdateManager.getShortCurrentVersion(this) + " · " + OTA_EDITION);
        }
    }

    private String getShortKillerLabel() {
        String raw = OemDriverRegistry.getActiveDriver(this).getBatteryAndAntiSleepSpec().killerName;
        if (raw == null || raw.isEmpty()) return "Doze";
        int slash = raw.indexOf('/');
        return slash > 0 ? raw.substring(0, slash).trim() : raw;
    }

    private String formatSystemDriverPassportLine() {
        OemDriverRegistry.ResolutionResult res = OemDriverRegistry.ensureInitialized(this);
        EffectiveDriverConfig cfg = OemDriverRegistry.getActiveConfig(this);
        return res.driver.getCompactDriverBadge(res.fingerprint) + " · Profile v" + cfg.profileVersion;
    }

    private String formatProfileRowSubtitle() {
        EffectiveDriverConfig cfg = OemDriverRegistry.getActiveConfig(this);
        String srcLabel = "cloud".equals(cfg.source) ? "Cloud Drive" : "Built-in";
        return "v" + cfg.profileVersion + " · " + srcLabel + " · update or reset";
    }

    private void refreshDriverProfileBadges() {
        if (tvSysRomDriver != null) {
            tvSysRomDriver.setText(formatSystemDriverPassportLine());
        }
        if (tvProfileRowSub != null) {
            tvProfileRowSub.setText(formatProfileRowSubtitle());
        }
    }

    private static TextView findTitleTextView(View root) {
        try {
            ViewGroup wrap = (ViewGroup) root;
            ViewGroup row = (ViewGroup) wrap.getChildAt(0);
            ViewGroup col = (ViewGroup) row.getChildAt(1);
            View title = col.getChildAt(0);
            if (title instanceof TextView) {
                return (TextView) title;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static TextView findSubtitleTextView(View root) {
        try {
            ViewGroup wrap = (ViewGroup) root;
            ViewGroup row = (ViewGroup) wrap.getChildAt(0);
            ViewGroup col = (ViewGroup) row.getChildAt(1);
            View sub = col.getChildAt(1);
            if (sub instanceof TextView) {
                return (TextView) sub;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void showRemoteProfileDialog() {
        OemDriverRegistry.ResolutionResult res = OemDriverRegistry.ensureInitialized(this);
        EffectiveDriverConfig cfg = OemDriverRegistry.getActiveConfig(this);
        String srcLabel = "cloud".equals(cfg.source) ? "Cloud cache" : "Built-in reference APK";
        String msg = "Driver: " + res.driver.getCompactDriverBadge(res.fingerprint)
                + " (" + res.driver.getClass().getSimpleName() + ")\n"
                + "Profile: v" + cfg.profileVersion + " · " + srcLabel + "\n"
                + "Model patches: " + cfg.formatOverridesSummary() + "\n"
                + "Hook · " + AssistantTiming.read(this, cfg).summary() + "\n"
                + "OEM Profile: mic=" + cfg.micWaitMs + " ms · settle=" + cfg.assistantSettleMs
                + " ms · lock=" + cfg.lockscreenTimeoutMs + " ms";
        L10n.attachDialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("OEM hook profile")
                .setMessage(msg)
                .setPositiveButton("Update", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (!UpdateConsent.allowed(InfoActivity.this)) {
                            checkUpdatesAndApplyUi(true);
                            return;
                        }
                        RemoteProfileManager.syncIfDueAsync(InfoActivity.this, true, new RemoteProfileManager.SyncCallback() {
                            @Override
                            public void onComplete(boolean updated, EffectiveDriverConfig activeConfig, String statusNote) {
                                if (isFinishing() || isDestroyed()) return;
                                refreshDriverProfileBadges();
                                showObsidianBanner(statusNote, updated);
                            }
                        });
                    }
                })
                .setNeutralButton("Reset cache", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        RemoteProfileManager.resetToBundledDefaultsAsync(InfoActivity.this, new RemoteProfileManager.SyncCallback() {
                            @Override
                            public void onComplete(boolean updated, EffectiveDriverConfig activeConfig, String statusNote) {
                                if (isFinishing() || isDestroyed()) return;
                                refreshDriverProfileBadges();
                                showObsidianBanner(statusNote, true);
                            }
                        });
                    }
                })
                .setNegativeButton("Close", null)
                .show());
    }

    private void checkUpdatesAndApplyUi(final boolean forceManual) {
        refreshUpdateChoice();
        if (!UpdateConsent.allowed(this)) {
            if (forceManual) UpdateConsent.ask(this, () -> {
                if (UpdateConsent.allowed(this)) checkUpdatesAndApplyUi(true);
                else refreshUpdateChoice();
            });
            return;
        }
        if (!forceManual && !AppUpdateManager.isAutoCheckEnabled(this)) return;
        if (forceManual && tvUpdateSub != null) {
            tvUpdateSub.setText("Checking for updates…");
        }
        RemoteProfileManager.syncIfDueAsync(this, forceManual, new RemoteProfileManager.SyncCallback() {
            @Override
            public void onComplete(boolean updated, EffectiveDriverConfig activeConfig, String statusNote) {
                if (isFinishing() || isDestroyed()) return;
                refreshDriverProfileBadges();
            }
        });
        AppUpdateManager.checkForUpdates(this, forceManual, forceManual ? "man" : "ui", new AppUpdateManager.CheckCallback() {
            @Override
            public void onResult(boolean ok, AppUpdateManager.UpdateInfo info, String errorMessage) {
                if (!UpdateConsent.allowed(InfoActivity.this)) return;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!ok) {
                    if (forceManual) {
                        if (tvUpdateSub != null) {
                            tvUpdateSub.setText(errorMessage != null ? errorMessage : "Failed to check for updates");
                        }
                        L10n.makeToast(InfoActivity.this,
                                errorMessage != null ? errorMessage : "Failed to check for updates",
                                Toast.LENGTH_SHORT).show();
                    }
                    return;
                }
                newsEntry.refresh(UI_BG_EXEC);
                latestUpdateInfo = info;
                applyUpdateUi(info, forceManual);
            }
        });
    }

    private void applyUpdateUi(AppUpdateManager.UpdateInfo info, boolean openDialogIfAvailable) {
        applyUpdateUi(info, openDialogIfAvailable, true);
    }

    private void applyUpdateUi(AppUpdateManager.UpdateInfo info, boolean openDialogIfAvailable, boolean allowAutoPopup) {
        if (!UpdateConsent.allowed(this)) return;
        String curVer = AppUpdateManager.getShortCurrentVersion(this);
        if (info != null && info.updateAvailable) {
            String verLabel = TextUtils.isEmpty(info.shortVersion) ? info.remoteVersionName : info.shortVersion;
            if (bottomDock != null) {
                bottomDock.setTabBadge(3, true);
            }
            if (cockpitUpdateBanner != null) {
                cockpitUpdateBanner.setVisibility(View.VISIBLE);
            }
            if (tvCockpitUpdateText != null) {
                tvCockpitUpdateText.setText("Update available v" + verLabel + " · " + formatByteSize(info.apkSizeBytes));
            }
            if (tvUpdateTitle != null) {
                tvUpdateTitle.setText("Available v" + verLabel);
                tvUpdateTitle.setTextColor(modernShellActive ? EliteUiComponents.COL_CYAN_ICE : EliteUiComponents.COL_GOLD);
            }
            if (tvUpdateSub != null) {
                tvUpdateSub.setText(modernShellActive
                        ? ("Install · " + OTA_EDITION + " · " + formatByteSize(info.apkSizeBytes))
                        : ("Current " + curVer + " → New " + verLabel + " (" + formatByteSize(info.apkSizeBytes) + ") · Install"));
                tvUpdateSub.setTextColor(EliteUiComponents.COL_SECONDARY);
            }
            UpdateNotificationHelper.showUpdateNotification(this, info, false);
            long curCode = AppUpdateManager.getCurrentVersionCode(this);
            boolean introPending = !LocalUsagePrefs.isLegalAccepted(this)
                    || GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_WELCOME_SHOWN_CODE, 0) < 19
                    || (curCode > 0 && GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_WHATS_NEW_SHOWN_CODE, 0) < (int) curCode);
            boolean shouldPop = openDialogIfAvailable
                    || openUpdateDialogOnResult
                    || (allowAutoPopup && !introPending && UpdateNotificationHelper.shouldAutoOpenInAppPopup(this, info.remoteVersionCode));
            openUpdateDialogOnResult = false;
            if (shouldPop && (activeUpdateDialog == null || !activeUpdateDialog.isShowing())) {
                if (openUpdateDialog(info)) {
                    UpdateNotificationHelper.markInAppPopupShown(this, info.remoteVersionCode);
                }
            }
        } else {
            openUpdateDialogOnResult = false;
            UpdateNotificationHelper.cancelUpdateNotification(this);
            if (bottomDock != null) {
                bottomDock.setTabBadge(3, false);
            }
            if (cockpitUpdateBanner != null) {
                cockpitUpdateBanner.setVisibility(View.GONE);
            }
            if (tvUpdateTitle != null) {
                tvUpdateTitle.setText(modernShellActive ? "OTA updates" : "Check for updates");
                tvUpdateTitle.setTextColor(EliteUiComponents.COL_INK);
            }
            if (tvUpdateSub != null) {
                String notifWarn = AppUpdateManager.isAutoCheckEnabled(this)
                        ? UpdateNotificationHelper.getNotificationBlockReason(this)
                        : null;
                if (notifWarn != null) {
                    tvUpdateSub.setText(modernShellActive
                            ? ("Push disabled · v" + curVer + " · " + OTA_EDITION)
                            : ("v" + curVer + " · " + OTA_EDITION + " · " + notifWarn));
                    tvUpdateSub.setTextColor(EliteUiComponents.COL_LED_AMBER);
                } else {
                    tvUpdateSub.setText(modernShellActive
                            ? ("Up to date · v" + curVer + " · " + OTA_EDITION)
                            : ("The latest build is installed " + curVer + " · " + OTA_EDITION));
                    tvUpdateSub.setTextColor(EliteUiComponents.COL_SECONDARY);
                }
            }
            if (openDialogIfAvailable) {
                L10n.makeToast(this, "The latest version is installed " + curVer, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private boolean openUpdateDialog(final AppUpdateManager.UpdateInfo info) {
        if (!UpdateConsent.allowed(this)) return false;
        if (info == null || isFinishing() || isDestroyed()) {
            return false;
        }
        if (activeUpdateDialog != null && activeUpdateDialog.isShowing()) {
            return false;
        }
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setDimAmount(0.70f);
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    dialog.getWindow().getAttributes().setBlurBehindRadius(36);
                } catch (Throwable ignored) {
                }
            }
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dpInt(16), dpInt(16), dpInt(16), dpInt(16));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpInt(18), dpInt(18), dpInt(18), dpInt(18));
        card.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, modernShellActive ? EliteUiComponents.COL_HERO_RADIUS_DP : 22f,
                EliteUiComponents.COL_SOLID_SURFACE_TOP, EliteUiComponents.COL_SOLID_SURFACE_BOT,
                modernShellActive ? EliteUiComponents.COL_RIM_ACCENT : 0x48D6B370, 0x1AFFFFFF, 0x0AFFFFFF
        ));

        // Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        if (modernShellActive) {
            hdr.addView(new EliteUiComponents.ChromaticSquircleIconView(
                    this, EliteUiComponents.ICON_DOWNLOAD_UPDATE, 38, EliteUiComponents.PAL_INDIGO));
        } else {
            hdr.addView(new EliteUiComponents.MonochromeIconWell(
                    this, EliteUiComponents.ICON_DOWNLOAD_UPDATE, 38, true));
        }

        LinearLayout hdrTxt = new LinearLayout(this);
        hdrTxt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hdrLp.setMargins(dpInt(12), 0, 0, 0);
        hdrTxt.setLayoutParams(hdrLp);

        String verLabel = TextUtils.isEmpty(info.shortVersion) ? info.remoteVersionName : info.shortVersion;
        TextView tvTitle = new TextView(this);
        tvTitle.setText("Update v" + verLabel);
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(AppTypography.medium());
        tvTitle.setTextColor(EliteUiComponents.COL_INK);
        hdrTxt.addView(tvTitle);

        TextView tvMeta = new TextView(this);
        tvMeta.setText(OTA_EDITION + "  ·  " + formatByteSize(info.apkSizeBytes) + "  ·  SHA-256");
        tvMeta.setTextSize(11.5f);
        tvMeta.setTextColor(EliteUiComponents.COL_SECONDARY);
        hdrTxt.addView(tvMeta);
        hdr.addView(hdrTxt);
        card.addView(hdr);

        View div = createRowDivider(0);
        LinearLayout.LayoutParams divLp = (LinearLayout.LayoutParams) div.getLayoutParams();
        divLp.setMargins(0, dpInt(14), 0, dpInt(12));
        card.addView(div);

        // Changelog Box (strip raw markdown markers cleanly for native reading)
        String rawNotes = TextUtils.isEmpty(info.changelog)
                ? "• Stability and OriginOS compatibility improvements"
                : cleanOtaMarkdown(info.changelog);
        TextView tvNotes = new TextView(this);
        tvNotes.setText(rawNotes);
        tvNotes.setTextSize(12.5f);
        tvNotes.setLineSpacing(dpInt(3), 1f);
        tvNotes.setTextColor(EliteUiComponents.COL_PLATINUM);
        tvNotes.setPadding(dpInt(12), dpInt(11), dpInt(12), dpInt(11));
        tvNotes.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 12f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                0x1AFFFFFF, 0x0CFFFFFF, 0x06FFFFFF
        ));
        tvNotes.setLinkTextColor(0xFF34D399);
        try {
            android.text.util.Linkify.addLinks(tvNotes, android.text.util.Linkify.WEB_URLS);
            tvNotes.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        } catch (Throwable ignored) {
        }
        card.addView(tvNotes);

        // Permanent Community & Voluntary Support Footer shown on every OTA update
        TextView tvOtaCommunity = new TextView(this);
        tvOtaCommunity.setText(
                "• Thank you for installing and using Reroute! Seeing nearly 200 downloads already honestly means a lot — I'm really glad it's helping make OriginOS and ColorOS feel right at home. If you've been enjoying it, a quick star on GitHub takes 2 seconds and helps other people (and open-source catalogs) find the project: https://github.com/lkeen553A/reroute\n\n"
                + "• Questions, ROM feedback & release updates on our English Telegram channel: https://t.me/reroute_app\n\n"
                + "• 100% Free & Independent Open-Source Project: Reroute is still an early-stage independent MIT project with zero telemetry, no ads, and no paywalls — every feature stays free for everyone. If it saves you time on your phone and you'd like to help support ongoing development, voluntary donations via DonationAlerts are always warmly appreciated (never required): https://www.donationalerts.com/r/reroute_app\n\n"
                + "• Direct crypto (BTC, USDT TRC20, TON, ETH/BSC, SOL): https://lkeen553a.github.io/reroute/#support"
        );
        tvOtaCommunity.setTextSize(12f);
        tvOtaCommunity.setLineSpacing(dpInt(2), 1f);
        tvOtaCommunity.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvOtaCommunity.setPadding(dpInt(12), dpInt(10), dpInt(12), dpInt(10));
        tvOtaCommunity.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 12f, 0xFF0E1D19, 0xFF0B1416,
                0x3634D399, 0x10FFFFFF, 0x06FFFFFF
        ));
        tvOtaCommunity.setLinkTextColor(0xFF6EE7B7);
        try {
            android.text.util.Linkify.addLinks(tvOtaCommunity, android.text.util.Linkify.WEB_URLS);
            tvOtaCommunity.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams ocLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        ocLp.topMargin = dpInt(10);
        tvOtaCommunity.setLayoutParams(ocLp);
        card.addView(tvOtaCommunity);

        // Progress Bar + Status (initially hidden until download starts)
        final LinearLayout progWrap = new LinearLayout(this);
        progWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams pwLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        pwLp.setMargins(0, dpInt(12), 0, 0);
        progWrap.setLayoutParams(pwLp);
        progWrap.setVisibility(View.GONE);

        final TextView tvProg = new TextView(this);
        tvProg.setTextSize(11.5f);
        tvProg.setTextColor(EliteUiComponents.COL_GOLD);
        progWrap.addView(tvProg);

        FrameLayout track = new FrameLayout(this);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(999f);
        trackBg.setColor(0xFF1A1D24);
        track.setBackground(trackBg);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpInt(5)
        );
        trLp.setMargins(0, dpInt(6), 0, 0);
        track.setLayoutParams(trLp);

        final View fill = new View(this);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(999f);
        fillBg.setColor(EliteUiComponents.COL_GOLD);
        fill.setBackground(fillBg);
        fill.setLayoutParams(new FrameLayout.LayoutParams(0, FrameLayout.LayoutParams.MATCH_PARENT));
        track.addView(fill);
        progWrap.addView(track);
        card.addView(progWrap);

        // Action Bar
        LinearLayout btnBar = new LinearLayout(this);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        btnBar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bbLp.setMargins(0, dpInt(16), 0, 0);
        btnBar.setLayoutParams(bbLp);

        final TextView btnSkip = createDialogPillButton("Skip", false);
        btnSkip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppUpdateManager.setSkippedVersionCode(InfoActivity.this, info.remoteVersionCode);
                dialog.dismiss();
            }
        });
        btnBar.addView(btnSkip);

        final TextView btnLater = createDialogPillButton("Later", false);
        LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        ltLp.setMargins(dpInt(6), 0, 0, 0);
        btnLater.setLayoutParams(ltLp);
        btnLater.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        btnBar.addView(btnLater);

        final TextView btnUpdate = createDialogPillButton("Update", true);
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        upLp.setMargins(dpInt(8), 0, 0, 0);
        btnUpdate.setLayoutParams(upLp);
        btnBar.addView(btnUpdate);

        btnUpdate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btnUpdate.setEnabled(false);
                btnLater.setEnabled(false);
                btnSkip.setEnabled(false);
                dialog.setCancelable(false);
                progWrap.setVisibility(View.VISIBLE);
                tvProg.setTextColor(EliteUiComponents.COL_GOLD);
                tvProg.setText("Preparing download...");

                AppUpdateManager.downloadAndVerifyApk(InfoActivity.this, info, new AppUpdateManager.DownloadCallback() {
                    @Override
                    public void onProgress(int percent, long downloadedBytes, long totalBytes, String statusText) {
                        if (isFinishing() || isDestroyed()) return;
                        tvProg.setText(statusText);
                        int trackW = track.getWidth();
                        if (trackW > 0) {
                            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) fill.getLayoutParams();
                            flp.width = Math.max(dpInt(6), (trackW * percent) / 100);
                            fill.setLayoutParams(flp);
                        }
                    }

                    @Override
                    public void onComplete(boolean ok, String errorMessage) {
                        if (isFinishing() || isDestroyed()) return;
                        dialog.setCancelable(true);
                        if (!ok) {
                            tvProg.setTextColor(EliteUiComponents.COL_LED_RED);
                            tvProg.setText(errorMessage != null ? errorMessage : "Failed to download the update");
                            btnUpdate.setText("Retry");
                            btnUpdate.setEnabled(true);
                            btnLater.setEnabled(true);
                            btnSkip.setEnabled(true);
                            return;
                        }
                        dialog.dismiss();
                        if (!AppUpdateManager.launchPackageInstaller(InfoActivity.this)) {
                            L10n.makeToast(InfoActivity.this, "Could not open Reroute Installer", Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });

        card.addView(btnBar);
        outer.addView(card);
        ScrollView outerScroll = new ScrollView(this);
        outerScroll.setVerticalScrollBarEnabled(false);
        outerScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        outerScroll.addView(outer);
        dialog.setContentView(outerScroll);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
        }
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (activeUpdateDialog == dialog) {
                    activeUpdateDialog = null;
                }
            }
        });
        activeUpdateDialog = dialog;
        L10n.show(dialog);
        return true;
    }

    /** Terms and local diagnostics. No optional data collection. */
    private void showLegalConsentDialog(final boolean readOnlyView) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(readOnlyView);
        dialog.setCanceledOnTouchOutside(readOnlyView);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setDimAmount(0.82f);
        }

        final boolean[] termsChecked = new boolean[]{ readOnlyView && LocalUsagePrefs.isLegalAccepted(this) };

        ScrollView scrollOuter = new ScrollView(this);
        scrollOuter.setVerticalScrollBarEnabled(false);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dpInt(16), dpInt(18), dpInt(16), dpInt(18));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpInt(20), dpInt(20), dpInt(20), dpInt(18));
        card.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 24f,
                EliteUiComponents.COL_SOLID_SURFACE_TOP, EliteUiComponents.COL_SOLID_SURFACE_BOT,
                0x488AB4F8, 0x22FFFFFF, 0x18FFFFFF
        ));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("Terms and privacy");
        AppTypography.applyModalTitle(tvTitle);
        tvTitle.setTextSize(18f);
        tvTitle.setLineSpacing(dpInt(3), 1f);
        card.addView(tvTitle);

        tvTitle.setPadding(0, 0, 0, dpInt(8));
        addDisclosure(card, "User agreement",
                "The app and PC scripts are provided \"AS IS\", without warranties. Reroute Project is not responsible for OS and firmware failures, granting of system permissions (ADB, Shizuku, Accessibility, WRITE_SECURE), package cleanup, DNS and A-GPS changes, or third-party services. Reroute is not affiliated with Google LLC or Vivo.");
        addDisclosure(card, "Diagnostics and updates",
                "Gesture logs and errors stay on your device. OTA, news and profiles require separate permission. Local features work either way.");
        addDisclosure(card, "Free access",
                "All features in your edition are available without activation. Reroute does not create an installation ID or contact a license server. Contributions are optional.");
        LinearLayout linksRow = new LinearLayout(this);
        linksRow.setOrientation(LinearLayout.HORIZONTAL);
        linksRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lrLp.setMargins(0, dpInt(4), 0, dpInt(10));
        linksRow.setLayoutParams(lrLp);

        linksRow.addView(createLegalLinkText("Agreement ↗", LocalUsagePrefs.TERMS_URL));
        linksRow.addView(createLegalLinkText("Privacy policy ↗", LocalUsagePrefs.PRIVACY_URL));
        card.addView(linksRow);

        // Primary CTA declared early so checkboxes can update its visual readiness
        final TextView btnAccept = new TextView(this);
        btnAccept.setText(readOnlyView ? "Close" : "Continue");
        AppTypography.applyButtonLabel(btnAccept, 14f);
        btnAccept.setTextColor(EliteUiComponents.COL_CTA_INK);
        btnAccept.setGravity(Gravity.CENTER);
        btnAccept.setSingleLine(true);
        btnAccept.setPadding(dpInt(16), dpInt(13), dpInt(16), dpInt(13));
        btnAccept.setBackground(new EliteUiComponents.ShimmerCtaDrawable(dp, true, true));
        btnAccept.setClickable(true);
        EliteUiComponents.attachPressPhysics(btnAccept, 0.965f);

        final Runnable updateAcceptBtnState = new Runnable() {
            @Override
            public void run() {
                boolean ready = readOnlyView || termsChecked[0];
                btnAccept.setAlpha(ready ? 1f : 0.42f);
            }
        };

        // User agreement only.
        card.addView(createLegalCheckboxRow(
                "I accept the user agreement",
                termsChecked,
                readOnlyView,
                updateAcceptBtnState
        ));

        updateAcceptBtnState.run();

        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        acLp.setMargins(0, dpInt(6), 0, readOnlyView ? 0 : dpInt(8));
        btnAccept.setLayoutParams(acLp);
        btnAccept.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                if (!readOnlyView && !termsChecked[0]) {
                    L10n.makeToast(
                            InfoActivity.this,
                            "To continue, accept the User Agreement",
                            Toast.LENGTH_SHORT
                    ).show();
                    return;
                }
                if (!readOnlyView) {
                    LocalUsagePrefs.markLegalAccepted(InfoActivity.this);
                    AppUpdateManager.onPackageReplaced(InfoActivity.this);
                    if (AppUpdateManager.isAutoCheckEnabled(InfoActivity.this) && Build.VERSION.SDK_INT >= 33 && !UpdateNotificationHelper.hasRuntimeNotificationPermission(InfoActivity.this)) {
                        try {
                            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_POST_NOTIFICATIONS);
                        } catch (Throwable ignored) {
                        }
                    }
                    checkUpdatesAndApplyUi(false);
                }
                dialog.dismiss();
                if (!readOnlyView && getWindow() != null && getWindow().getDecorView() != null) {
                    showPostConsentIntroIfNeeded(getWindow().getDecorView());
                }
            }
        });
        card.addView(btnAccept);

        if (!readOnlyView) {
            TextView btnDecline = new TextView(this);
            btnDecline.setText("Disagree — exit");
            btnDecline.setTextSize(13f);
            btnDecline.setTypeface(AppTypography.medium(this));
            btnDecline.setTextColor(EliteUiComponents.COL_SECONDARY);
            btnDecline.setGravity(Gravity.CENTER);
            btnDecline.setPadding(dpInt(14), dpInt(11), dpInt(14), dpInt(11));
            btnDecline.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                    dp, 999f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                    0x24FFFFFF, 0x1AFFFFFF, 0x14FFFFFF
            ));
            btnDecline.setClickable(true);
            btnDecline.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ));
            btnDecline.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    finish();
                }
            });
            card.addView(btnDecline);
        }

        outer.addView(card);
        scrollOuter.addView(outer);
        dialog.setContentView(scrollOuter);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
        L10n.show(dialog);
    }

    private void addDisclosure(LinearLayout card, String title, String detail) {
        TextView heading = new TextView(this);
        AppTypography.applyRowTitle(heading);
        heading.setText(title);
        heading.setPadding(0, dpInt(8), 0, dpInt(4));
        card.addView(heading);
        TextView body = new TextView(this);
        AppTypography.applyBody(body);
        body.setTextColor(EliteUiComponents.COL_PLATINUM);
        body.setLineSpacing(dpInt(2), 1f);
        body.setText(detail);
        card.addView(body);
    }

    private TextView createLegalLinkText(String label, final String url) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(11.5f);
        tv.setTypeface(AppTypography.medium(this));
        tv.setTextColor(EliteUiComponents.COL_CYAN_ICE);
        tv.setPadding(dpInt(7), dpInt(6), dpInt(7), dpInt(6));
        tv.setClickable(true);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Throwable ignored) {
                }
            }
        });
        return tv;
    }

    private LinearLayout createLegalCheckboxRow(String text, final boolean[] stateHolder, final boolean locked, final Runnable onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(12), dpInt(10), dpInt(12), dpInt(10));
        row.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 14f, EliteUiComponents.COL_WELL, EliteUiComponents.COL_WELL,
                0x2AFFFFFF, 0x14FFFFFF, 0x0CFFFFFF
        ));
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rLp.setMargins(0, 0, 0, dpInt(8));
        row.setLayoutParams(rLp);

        final TextView box = new TextView(this);
        box.setGravity(Gravity.CENTER);
        box.setTextSize(13f);
        box.setTypeface(AppTypography.bold(this));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dpInt(22), dpInt(22));
        bLp.setMargins(0, 0, dpInt(11), 0);
        box.setLayoutParams(bLp);

        TextView lbl = new TextView(this);
        lbl.setText(text);
        lbl.setTextSize(11.8f);
        lbl.setTypeface(AppTypography.medium(this));
        lbl.setLineSpacing(dpInt(2), 1f);
        lbl.setTextColor(locked ? EliteUiComponents.COL_SECONDARY : EliteUiComponents.COL_INK);
        lbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final Runnable render = new Runnable() {
            @Override
            public void run() {
                boolean checked = stateHolder[0];
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dpInt(6));
                if (checked) {
                    bg.setColor(locked ? 0x665B95FF : 0xFF5B95FF);
                    box.setText("✓");
                    box.setTextColor(Color.WHITE);
                } else {
                    bg.setColor(0xFF0A0D14);
                    bg.setStroke(dpInt(1), 0x66FFFFFF);
                    box.setText("");
                }
                box.setBackground(bg);
            }
        };
        render.run();

        row.addView(box);
        row.addView(lbl);
        if (!locked) {
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    GeminiPowerService.performHaptic(InfoActivity.this);
                    stateHolder[0] = !stateHolder[0];
                    render.run();
                    if (onChange != null) {
                        onChange.run();
                    }
                }
            });
        }
        return row;
    }

    /**
     * Cinematic Reroute Project Welcome Modal shown once on first launch of a new version
     * and re-openable anytime from the About button in the top header bar.
     */
    private void showRerouteWelcomeDialog(boolean manualOpen) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setDimAmount(0.74f);
        }

        final int verCodeToSave = (int) Math.max(52L, AppUpdateManager.getCurrentVersionCode(this));
        final Runnable markShown = new Runnable() {
            @Override
            public void run() {
                GeminiPowerService.setPrefInt(InfoActivity.this, GeminiPowerService.PREF_WELCOME_SHOWN_CODE, verCodeToSave);
                GeminiPowerService.setPrefInt(InfoActivity.this, GeminiPowerService.PREF_WHATS_NEW_SHOWN_CODE, verCodeToSave);
            }
        };

        dialog.setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(android.content.DialogInterface d) {
                markShown.run();
            }
        });

        ScrollView scrollOuter = new ScrollView(this);
        scrollOuter.setVerticalScrollBarEnabled(false);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dpInt(16), dpInt(18), dpInt(16), dpInt(18));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpInt(20), dpInt(20), dpInt(20), dpInt(18));
        card.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 24f,
                EliteUiComponents.COL_SOLID_SURFACE_TOP, EliteUiComponents.COL_SOLID_SURFACE_BOT,
                0x4834D399, 0x22FFFFFF, 0x18FFFFFF
        ));
        EliteUiComponents.TiltLightController.registerView(card);

        // Top brand header with volumetric halo behind Reroute Project monogram
        LinearLayout crestRow = new LinearLayout(this);
        crestRow.setOrientation(LinearLayout.HORIZONTAL);
        crestRow.setGravity(Gravity.CENTER_VERTICAL);
        crestRow.addView(new EliteUiComponents.BrandMonogramView(this, 36, true));

        TextView tvBadge = new TextView(this);
        tvBadge.setText("Reroute Project");
        AppTypography.applyCardTitle(tvBadge);
        tvBadge.setTextSize(16f);
        tvBadge.setPadding(dpInt(10), 0, 0, 0);
        tvBadge.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        crestRow.addView(tvBadge);

        TextView tvVerTag = new TextView(this);
        tvVerTag.setText("v" + AppUpdateManager.getShortCurrentVersion(this));
        AppTypography.applyMonoData(tvVerTag, 11.5f, false);
        tvVerTag.setTextColor(EliteUiComponents.COL_CYAN_ICE);
        crestRow.addView(tvVerTag);
        card.addView(crestRow);

        // Main Headline
        TextView tvHeadline = new TextView(this);
        tvHeadline.setText("Reroute Quick Start");
        AppTypography.applyModalTitle(tvHeadline);
        tvHeadline.setLineSpacing(dpInt(3), 1f);
        tvHeadline.setPadding(0, dpInt(12), 0, dpInt(4));
        card.addView(tvHeadline);

        TextView tvLead = new TextView(this);
        tvLead.setText("Free rootless utility for OriginOS & ColorOS. Quick setup from scratch:");
        AppTypography.applyBody(tvLead);
        tvLead.setLineSpacing(dpInt(2), 1f);
        tvLead.setPadding(0, 0, 0, dpInt(12));
        card.addView(tvLead);

        View topDiv = createRowDivider(0);
        LinearLayout.LayoutParams tdLp = (LinearLayout.LayoutParams) topDiv.getLayoutParams();
        tdLp.setMargins(0, 0, 0, dpInt(10));
        card.addView(topDiv);

        card.addView(createWelcomePillarRow(EliteUiComponents.ICON_TERMINAL_BOLT,
                "1. Permissions in 15 sec (Shizuku or PC)",
                "Use Selective Shizuku setup in the System tab, or copy the one-click ADB script for PC."));
        card.addView(createWelcomePillarRow(EliteUiComponents.ICON_POWER,
                "2. Power button & ROM background",
                "Keep power hold set to " + RomProfile.getVoiceAssistantName(this)
                        + " (Reroute intercepts it automatically), and enable Autostart & Lock screen for Google and Reroute."));
        card.addView(createWelcomePillarRow(EliteUiComponents.ICON_BELL_BOOST,
                "3. Notifications and appearance",
                "Open Push & Permissions on Home to configure notifications. In Full, choose icons and fonts in Style Studio."));

        // Primary CTA: Interactive Step-by-Step Setup Wizard
        TextView btnWizard = new TextView(this);
        btnWizard.setText("Open Setup Wizard");
        AppTypography.applyButtonLabel(btnWizard, 13.5f);
        btnWizard.setTextColor(EliteUiComponents.COL_CTA_INK);
        btnWizard.setGravity(Gravity.CENTER);
        btnWizard.setSingleLine(true);
        btnWizard.setPadding(dpInt(16), dpInt(12), dpInt(16), dpInt(12));
        btnWizard.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 999f, EliteUiComponents.COL_CTA_BG, EliteUiComponents.COL_CTA_BG,
                0x00000000, 0x00000000, 0x00000000
        ));
        btnWizard.setClickable(true);
        EliteUiComponents.attachPressPhysics(btnWizard, 0.97f);
        LinearLayout.LayoutParams bwLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bwLp.topMargin = dpInt(10);
        btnWizard.setLayoutParams(bwLp);
        btnWizard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                markShown.run();
                dialog.dismiss();
                openSetupGuide(SetupGuideDialog.TAB_STEPS);
            }
        });
        card.addView(btnWizard);

        // Offline handbook
        TextView btnFullGuide = new TextView(this);
        btnFullGuide.setText("Reroute Guide");
        btnFullGuide.setTextSize(13f);
        btnFullGuide.setTypeface(AppTypography.semiBold(this));
        btnFullGuide.setTextColor(EliteUiComponents.COL_CYAN_ICE);
        btnFullGuide.setGravity(Gravity.CENTER);
        btnFullGuide.setSingleLine(true);
        btnFullGuide.setPadding(dpInt(16), dpInt(11), dpInt(16), dpInt(11));
        btnFullGuide.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                dp, 999f, 0x225B95FF, 0x1A5B95FF,
                0x5267E8F9, 0x22FFFFFF, 0x18FFFFFF
        ));
        btnFullGuide.setClickable(true);
        EliteUiComponents.attachPressPhysics(btnFullGuide, 0.97f);
        LinearLayout.LayoutParams bgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bgLp.topMargin = dpInt(8);
        btnFullGuide.setLayoutParams(bgLp);
        btnFullGuide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                markShown.run();
                dialog.dismiss();
                startActivityForResult(new Intent(InfoActivity.this, FullGuideActivity.class), FullGuideActivity.REQUEST_GUIDE);
            }
        });
        card.addView(btnFullGuide);

        // Quiet Dismiss Link
        TextView btnContinue = new TextView(this);
        btnContinue.setText(manualOpen ? "Close" : "Continue to app");
        btnContinue.setTextSize(12.8f);
        btnContinue.setTypeface(AppTypography.medium(this));
        btnContinue.setTextColor(EliteUiComponents.COL_SECONDARY);
        btnContinue.setGravity(Gravity.CENTER);
        btnContinue.setSingleLine(true);
        btnContinue.setPadding(dpInt(16), dpInt(12), dpInt(16), dpInt(4));
        btnContinue.setClickable(true);
        btnContinue.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        btnContinue.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                markShown.run();
                dialog.dismiss();
                if (!manualOpen) offerUpdateConsent();
            }
        });
        card.addView(btnContinue);

        outer.addView(card);
        scrollOuter.addView(outer);
        dialog.setContentView(scrollOuter);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
        }
        L10n.show(dialog);
    }

    private LinearLayout createWelcomePillarRow(int iconType, String title, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dpInt(6), 0, dpInt(8));

        EliteUiComponents.MonochromeIconWell icon = new EliteUiComponents.MonochromeIconWell(this, iconType, 34, true);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dpInt(34), dpInt(34));
        iLp.setMargins(0, dpInt(2), dpInt(12), 0);
        icon.setLayoutParams(iLp);
        row.addView(icon);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextSize(13.5f);
        tvT.setTypeface(AppTypography.medium());
        tvT.setTextColor(EliteUiComponents.COL_INK);
        col.addView(tvT);

        TextView tvD = new TextView(this);
        tvD.setText(desc);
        tvD.setTextSize(11.8f);
        tvD.setLineSpacing(dpInt(2), 1f);
        tvD.setTextColor(EliteUiComponents.COL_SECONDARY);
        tvD.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvD);

        row.addView(col);
        return row;
    }

    private static final int REQUEST_PERSONALIZATION = 634;

    private LinearLayout createPersonalizationRow() {
        return ModernShellRenderer.createChromaticSheetNavRow(this, dp,
                EliteUiComponents.ICON_LAYERS, EliteUiComponents.PAL_AMETHYST,
                "Style Studio", "Wallpapers, icons and fonts", true, v ->
                        startActivityForResult(new Intent(this, PersonalizationActivity.class), REQUEST_PERSONALIZATION));
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FullGuideActivity.REQUEST_GUIDE && resultCode == RESULT_OK) {
            openSetupGuide(SetupGuideDialog.TAB_STEPS);
            return;
        }
        if (requestCode == REQUEST_PERSONALIZATION && resultCode == RESULT_OK) {
            reloadActivityCleanly(true);
        }
    }

    private LinearLayout createThemeSelectorRow() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));

        TextView tvT = new TextView(this);
        tvT.setText("Optical background and scene");
        AppTypography.applyRowTitle(tvT);
        box.addView(tvT);

        int activeStyle = EliteUiComponents.getActiveResolvedStyle();
        String agslChoice = (activeStyle == UiShellTheme.RESOLVED_ORIGIN7) ? "Obsidian"
                : (activeStyle == UiShellTheme.RESOLVED_COLOR17 ? "Jade" : "Graphite");
        TextView tvS = new TextView(this);
        tvS.setText("\"" + agslChoice + "\" — GPU shader reacting to gyroscope · auto-pause in battery saver");
        AppTypography.applyBody(tvS);
        tvS.setPadding(0, dpInt(2), 0, dpInt(10));
        box.addView(tvS);

        int savedTheme = getSavedBgTheme();
        int pickerIdx = (savedTheme == CinematicVideoBgView.THEME_CARBON_GLOW) ? 1
                : (savedTheme == CinematicVideoBgView.THEME_STUDIO_MATTE ? 2 : 0);
        EliteUiComponents.SegmentedChoiceView picker = new EliteUiComponents.SegmentedChoiceView(
                this,
                new String[]{agslChoice, "Carbon Glow", "Matte"},
                pickerIdx
        );
        picker.setOnChoiceSelectedListener(new EliteUiComponents.SegmentedChoiceView.OnChoiceSelectedListener() {
            @Override
            public void onChoiceSelected(int index) {
                int mapped = (index == 1) ? CinematicVideoBgView.THEME_CARBON_GLOW
                        : (index == 2 ? CinematicVideoBgView.THEME_STUDIO_MATTE : CinematicVideoBgView.THEME_GRAPHITE);
                saveBgTheme(mapped);
                HapticEngine.playClick(InfoActivity.this);
                if (videoBgView != null) {
                    videoBgView.setBackgroundTheme(mapped);
                    boolean masterOn = GeminiPowerService.isMasterEnabled(InfoActivity.this);
                    videoBgView.setLiveVideoEnabled(masterOn && mapped != CinematicVideoBgView.THEME_STUDIO_MATTE);
                    videoBgView.setActiveEnergy(masterOn);
                }
                if (tvStyleSheetSub != null) {
                    int g = GeminiPowerService.getPrefInt(InfoActivity.this, GeminiPowerService.PREF_GLASS_PRESET, EliteUiComponents.GLASS_BALANCED);
                    String gLbl = (g == EliteUiComponents.GLASS_LIGHT) ? "Light"
                            : (g == EliteUiComponents.GLASS_CONTRAST ? "Contrast" : "Balanced");
                    tvStyleSheetSub.setText("Style Studio · " + getBgThemeDisplayName(mapped) + " · " + gLbl);
                }
                updateVideoToggleIcon();
            }
        });
        box.addView(picker, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpInt(38)));
        return box;
    }

    private LinearLayout createPushBoosterRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                OriginOsLabDialogs.showPushBoosterDialog(InfoActivity.this);
            }
        });

        row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_BELL_BOOST, 34, true));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(14), 0, dpInt(8), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText("Notification and sleep fix " + RomProfile.getOsShortLabel(this));
        AppTypography.applyRowTitle(tvT);
        col.addView(tvT);

        int cachedFound = OriginOsTweaksEngine.getCachedPushAppsCountAsync(this, null);
        final TextView tvS = new TextView(this);
        final String killerName = RomProfile.getOsShortLabel(this) + " " + getShortKillerLabel();
        tvS.setText(cachedFound >= 0
                ? ("Remove sleep restriction " + killerName + " for messengers, banking apps, and Reroute (" + cachedFound + " found)")
                : ("Remove sleep restriction " + killerName + " for messengers, banking apps, and Reroute"));
        if (cachedFound < 0) {
            OriginOsTweaksEngine.getCachedPushAppsCountAsync(this, new OriginOsTweaksEngine.IntCallback() {
                @Override
                public void onResult(int count) {
                    if (isFinishing() || isDestroyed()) return;
                    tvS.setText("Remove sleep restriction " + killerName + " for messengers, banking apps, and Reroute (" + count + " found)");
                }
            });
        }
        AppTypography.applyBody(tvS);
        tvS.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvS);
        row.addView(col);

        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(20f);
        chev.setTextColor(EliteUiComponents.COL_TERTIARY);
        row.addView(chev);
        return row;
    }

    private LinearLayout createGlassStudioRow() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpInt(16), dpInt(14), dpInt(16), dpInt(14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_PALETTE_GLASS, 34, false));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dpInt(14), 0, 0, 0);
        txt.setLayoutParams(tLp);

        TextView tvT = new TextView(this);
        tvT.setText("Surface density");
        AppTypography.applyRowTitle(tvT);
        txt.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText("Card transparency when the 3D background is on");
        AppTypography.applyBody(tvS);
        txt.addView(tvS);
        head.addView(txt);
        box.addView(head);

        int savedGlass = GeminiPowerService.getPrefInt(this, GeminiPowerService.PREF_GLASS_PRESET, EliteUiComponents.GLASS_BALANCED);
        EliteUiComponents.SegmentedChoiceView glassBar = new EliteUiComponents.SegmentedChoiceView(
                this,
                new String[]{"Light", "Balanced", "Contrast"},
                savedGlass
        );
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpInt(38));
        gLp.setMargins(0, dpInt(10), 0, dpInt(12));
        glassBar.setOnChoiceSelectedListener(new EliteUiComponents.SegmentedChoiceView.OnChoiceSelectedListener() {
            @Override
            public void onChoiceSelected(int index) {
                GeminiPowerService.setPrefInt(InfoActivity.this, GeminiPowerService.PREF_GLASS_PRESET, index);
                GeminiPowerService.performHaptic(InfoActivity.this);
                EliteUiComponents.applyGlassPreset(index);
                reloadActivityCleanly(false);
            }
        });
        box.addView(glassBar, gLp);

        // 3D Gyroscope Parallax Toggle
        LinearLayout gyroRow = new LinearLayout(this);
        gyroRow.setOrientation(LinearLayout.HORIZONTAL);
        gyroRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout gyroCol = new LinearLayout(this);
        gyroCol.setOrientation(LinearLayout.VERTICAL);
        gyroCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvGT = new TextView(this);
        tvGT.setText("Gyroscope parallax");
        AppTypography.applyRowTitle(tvGT);
        tvGT.setTextSize(13.5f);
        gyroCol.addView(tvGT);

        TextView tvGS = new TextView(this);
        tvGS.setText("Soft shift of the 3D background when tilting the phone");
        AppTypography.applyBody(tvGS);
        tvGS.setTextSize(11.5f);
        gyroCol.addView(tvGS);
        gyroRow.addView(gyroCol);

        final EliteUiComponents.PrecisionSwitchView swGyro = new EliteUiComponents.PrecisionSwitchView(
                this, GeminiPowerService.isPrefEnabled(this, GeminiPowerService.PREF_GYRO_PARALLAX_V391, true)
        );
        swGyro.setOnToggleListener(new EliteUiComponents.PrecisionSwitchView.OnToggleListener() {
            @Override
            public void onToggle(boolean checked) {
                GeminiPowerService.setPrefEnabled(InfoActivity.this, GeminiPowerService.PREF_GYRO_PARALLAX_V391, checked);
                HapticEngine.playClick(InfoActivity.this);
                if (videoBgView != null) {
                    videoBgView.setGyroParallaxEnabled(checked);
                }
            }
        });
        gyroRow.addView(swGyro);
        gyroRow.setClickable(true);
        gyroRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !swGyro.isChecked();
                swGyro.setChecked(next, true);
                GeminiPowerService.setPrefEnabled(InfoActivity.this, GeminiPowerService.PREF_GYRO_PARALLAX_V391, next);
                HapticEngine.playClick(InfoActivity.this, v);
                if (videoBgView != null) {
                    videoBgView.setGyroParallaxEnabled(next);
                }
            }
        });
        box.addView(gyroRow);
        return box;
    }

    private LinearLayout createPrivateDnsRow() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dpInt(15), dpInt(13), dpInt(15), dpInt(13));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (modernShellActive) {
            head.addView(new EliteUiComponents.ChromaticSquircleIconView(
                    this, EliteUiComponents.ICON_DNS_SHIELD, 36, EliteUiComponents.PAL_CYAN));
        } else {
            head.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_DNS_SHIELD, 32, false));
        }

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dpInt(11), 0, 0, 0);
        txt.setLayoutParams(tLp);

        TextView tvT = new TextView(this);
        tvT.setText("Private DNS (system DoT)");
        tvT.setTextSize(13.5f);
        tvT.setTypeface(AppTypography.medium());
        tvT.setTextColor(EliteUiComponents.COL_INK);
        txt.addView(tvT);

        final TextView tvCur = new TextView(this);
        tvPrivateDnsCur = tvCur;
        tvCur.setText("Current: " + OriginOsTweaksEngine.getCurrentPrivateDnsLabel(this));
        tvCur.setTextSize(11f);
        tvCur.setTextColor(EliteUiComponents.COL_GOLD);
        txt.addView(tvCur);
        head.addView(txt);

        TextView btnCustomDns = new TextView(this);
        btnCustomDns.setText("Custom DoT");
        AppTypography.applyButtonLabel(btnCustomDns, modernShellActive ? 11.2f : 11f);
        if (modernShellActive) {
            btnCustomDns.setTextColor(0xE8EEF4FF);
            btnCustomDns.setPadding(dpInt(11), dpInt(6), dpInt(11), dpInt(6));
            GradientDrawable dnsBtnBg = new GradientDrawable();
            dnsBtnBg.setCornerRadius(dpInt(999));
            dnsBtnBg.setColor(0x80121622);
            dnsBtnBg.setStroke(Math.max(1, (int) (0.75f * dp + 0.5f)), 0x24FFFFFF);
            btnCustomDns.setBackground(dnsBtnBg);
        } else {
            btnCustomDns.setTextColor(EliteUiComponents.COL_ACCENT);
            btnCustomDns.setPadding(dpInt(10), dpInt(6), dpInt(10), dpInt(6));
            btnCustomDns.setBackground(new EliteUiComponents.MachinedGlassDrawable(
                    dp, 999f, EliteUiComponents.COL_ACCENT_SOFT, EliteUiComponents.COL_ACCENT_SOFT,
                    0x3634D399, 0x2234D399, 0x1634D399
            ));
        }
        btnCustomDns.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                OriginOsLabDialogs.showCustomDnsDialog(InfoActivity.this, new Runnable() {
                    @Override
                    public void run() {
                        refreshLabMiniDashboard();
                    }
                });
            }
        });
        head.addView(btnCustomDns);
        box.addView(head);

        int curPreset = OriginOsTweaksEngine.getCurrentPrivateDnsPreset(this);
        int barIdx = (curPreset == OriginOsTweaksEngine.DNS_CUSTOM) ? -1 : curPreset;
        EliteUiComponents.SegmentedChoiceView dnsBar = new EliteUiComponents.SegmentedChoiceView(
                this,
                new String[]{"Auto", "Off", "Cloudflare", "AdGuard"},
                barIdx
        );
        dnsPresetBar = dnsBar;
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpInt(36));
        dLp.setMargins(0, dpInt(9), 0, 0);
        dnsBar.setOnChoiceSelectedListener(new EliteUiComponents.SegmentedChoiceView.OnChoiceSelectedListener() {
            @Override
            public void onChoiceSelected(final int index) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                boolean ok = OriginOsTweaksEngine.applyPrivateDnsPreset(InfoActivity.this, index);
                if (ok) {
                    tvCur.setText("Current: " + OriginOsTweaksEngine.getPrivateDnsLabelForPreset(index));
                    refreshLabMiniDashboard();
                    tvCur.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && !isDestroyed()) {
                                refreshLabMiniDashboard();
                            }
                        }
                    }, 400L);
                } else {
                    int actual = OriginOsTweaksEngine.getCurrentPrivateDnsPreset(InfoActivity.this);
                    if (dnsPresetBar != null) {
                        dnsPresetBar.setSelectedIndex(actual, true);
                    }
                    L10n.makeToast(InfoActivity.this, "WRITE_SECURE_SETTINGS permission or an active Shizuku is required", Toast.LENGTH_LONG).show();
                }
            }
        });
        box.addView(dnsBar, dLp);
        return box;
    }

    private LinearLayout createGuideSheetRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dpInt(15), dpInt(13), dpInt(15), dpInt(13));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GeminiPowerService.performHaptic(InfoActivity.this);
                openSetupGuide(SetupGuideDialog.TAB_STEPS);
            }
        });

        row.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_BOOK_GUIDE, 34, true));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMargins(dpInt(13), 0, dpInt(8), 0);
        col.setLayoutParams(colLp);

        TextView tvT = new TextView(this);
        tvT.setText("Step-by-step OriginOS guide");
        tvT.setTextSize(14f);
        tvT.setTypeface(AppTypography.medium());
        tvT.setTextColor(EliteUiComponents.COL_INK);
        col.addView(tvT);

        tvSystemGuideSub.setText("Live permission check, 3 CTS methods and FAQ");
        tvSystemGuideSub.setTextSize(11.5f);
        tvSystemGuideSub.setTextColor(EliteUiComponents.COL_GOLD);
        tvSystemGuideSub.setPadding(0, dpInt(2), 0, 0);
        col.addView(tvSystemGuideSub);
        row.addView(col);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextSize(20f);
        chevron.setTextColor(EliteUiComponents.COL_GOLD);
        row.addView(chevron);
        return row;
    }

    private void openSetupGuide(int initialTab) {
        SetupGuideDialog.show(this, new SetupGuideDialog.HostActions() {
            @Override
            public void openAccessibilitySettings() {
                InfoActivity.this.openAccessibilitySettings();
            }

            @Override
            public void openOriginPermissions(String packageName) {
                InfoActivity.this.openOriginPermissions(packageName);
            }

            @Override
            public void openOrDownloadShizuku() {
                InfoActivity.this.openOrDownloadShizuku();
            }

            @Override
            public void triggerShizukuAction() {
                InfoActivity.this.handleShizukuStepClick();
            }

            @Override
            public void triggerShizukuAutoConfig() {
                InfoActivity.this.handleShizukuStepClick();
            }

            @Override
            public void switchToGesturesTab() {
                if (bottomDock != null) {
                    bottomDock.selectTab(1, true);
                }
                switchStageTab(1);
            }
        }, initialTab);
    }

    private LinearLayout buildAiEraserStudioCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dpInt(16), dpInt(15), dpInt(16), dpInt(15));
        EliteUiComponents.MachinedGlassDrawable.attachSpatial(card, dp, 22f, true);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardLp.setMargins(0, dpInt(12), 0, dpInt(4));
        card.setLayoutParams(cardLp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClickable(true);
        header.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                startActivity(new Intent(InfoActivity.this, AiEraserActivity.class));
            }
        });

        header.addView(new EliteUiComponents.MonochromeIconWell(this, EliteUiComponents.ICON_DESIGN_CRAFT, 38, true));

        LinearLayout txtCol = new LinearLayout(this);
        txtCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.setMargins(dpInt(13), 0, dpInt(8), 0);
        txtCol.setLayoutParams(txtLp);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("AI Photo Studio");
        AppTypography.applyCardTitle(tvTitle);
        tvTitle.setSingleLine(true);
        titleRow.addView(tvTitle);

        tvEraserBadge = new TextView(this);
        tvEraserBadge.setText("AI");
        tvEraserBadge.setTextSize(10.5f);
        tvEraserBadge.setTypeface(AppTypography.monoSemiBold(this));
        tvEraserBadge.setPadding(dpInt(8), dpInt(2), dpInt(8), dpInt(2));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.setMargins(dpInt(8), 0, 0, 0);
        tvEraserBadge.setLayoutParams(bLp);
        titleRow.addView(tvEraserBadge);
        txtCol.addView(titleRow);

        tvEraserStatusSub = new TextView(this);
        tvEraserStatusSub.setText("Eraser · Background replace · Object replace · Looks (100% offline)");
        AppTypography.applyBody(tvEraserStatusSub);
        tvEraserStatusSub.setPadding(0, dpInt(3), 0, 0);
        txtCol.addView(tvEraserStatusSub);
        header.addView(txtCol);

        card.addView(header);

        // Action row: Launch Studio (Primary) + Pro Key (Secondary)
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpInt(42));
        brLp.setMargins(0, dpInt(13), 0, 0);
        btnRow.setLayoutParams(brLp);

        TextView btnOpen = new TextView(this);
        btnOpen.setText("Open studio");
        btnOpen.setGravity(Gravity.CENTER);
        btnOpen.setSingleLine(true);
        btnOpen.setTextSize(13f);
        btnOpen.setTypeface(AppTypography.bold(this));
        btnOpen.setTextColor(EliteUiComponents.COL_CTA_INK);
        GradientDrawable openBg = new GradientDrawable();
        openBg.setCornerRadius(dpInt(999));
        openBg.setColor(EliteUiComponents.COL_CTA_BG);
        btnOpen.setBackground(openBg);
        btnOpen.setClickable(true);
        EliteUiComponents.attachPressPhysics(btnOpen, 0.96f);
        btnOpen.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HapticEngine.playClick(InfoActivity.this, v);
                startActivity(new Intent(InfoActivity.this, AiEraserActivity.class));
            }
        });
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.25f);
        btnOpen.setLayoutParams(openLp);
        btnRow.addView(btnOpen);

        card.addView(btnRow);
        refreshAiEraserUi();
        return card;
    }

    private void refreshAiEraserUi() {
        if (BuildFlavor.IS_LITE || tvEraserBadge == null || tvEraserStatusSub == null) {
            return;
        }
        boolean modelReady = AiModelManager.isSuiteReady(this);
        boolean ultraReady = AiModelManager.isUltraReady(this);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dpInt(99));
        tvEraserBadge.setText(ultraReady ? "ULTRA" : "AI");
        tvEraserBadge.setTextColor(modernShellActive ? 0xFF6EE7B7 : EliteUiComponents.COL_LED_GREEN);
        badgeBg.setColor(modernShellActive ? 0x460D2A24 : 0x2632D583);
        if (modernShellActive) badgeBg.setStroke(dpInt(1), 0x6634D399);
        tvEraserBadge.setBackground(badgeBg);
        tvEraserStatusSub.setText(ultraReady ? "Object removal and background replacement"
                : modelReady ? "Editor ready · Ultra can be downloaded"
                : "Open the studio to download the model");
    }

    private void openNewsAction(StudioNews.Action action) {
        switch (action) {
            case accessibility: openAccessibilitySettings(); break;
            case badges: startActivity(new Intent(this, IconBadgesActivity.class)); break;
            case gestures:
                bottomDock.selectTab(1, true);
                switchStageTab(1);
                break;
            case guide:
                startActivityForResult(new Intent(this, FullGuideActivity.class), FullGuideActivity.REQUEST_GUIDE);
                break;
            case telegram:
                AuthorSupport.openTelegramChannel(this);
                break;
            case support:
                AuthorSupport.showDialog(this);
                break;
            case none: break;
        }
    }

    private static String cleanOtaMarkdown(String raw) {
        if (raw == null) return "";
        String s = raw.replace("\r\n", "\n");
        int dlIdx = s.indexOf("### Downloads");
        if (dlIdx > 0) s = s.substring(0, dlIdx).trim();
        s = s.replaceAll("(?m)^#{1,4}\\s*", "");
        s = s.replace("**", "").replace("`", "");
        s = s.replaceAll("(?m)^\\s*-\\s+", "• ");
        s = s.replaceAll("\\*([^\\n*]+)\\*", "$1");
        return s.trim();
    }

    private String formatByteSize(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
        }
        long kb = Math.max(1L, bytes / 1024L);
        return kb + " KB";
    }

    private void addVivoUnbanRows(LinearLayout sheet) {
        sheet.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp,
                EliteUiComponents.ICON_PROMPT_SPARK, EliteUiComponents.PAL_ROSE,
                "Vivo offline AI models",
                "2-min intercept pause · download OriginOS offline models",
                true,
                v -> {
                    HapticEngine.playClick(InfoActivity.this, v);
                    VivoNativeAiHelper.openVivoOfflineModelsScreen(InfoActivity.this);
                }
        ));
        sheet.addView(ModernShellRenderer.createChromaticSheetNavRow(
                this, dp,
                EliteUiComponents.ICON_DESIGN_CRAFT, EliteUiComponents.PAL_CYAN,
                "Vivo eraser (native NPU, no VPN)",
                "Launch native on-device photo object removal in one tap",
                false,
                v -> {
                    HapticEngine.playClick(InfoActivity.this, v);
                    VivoNativeAiHelper.launchVivoNativeEraser(InfoActivity.this, null);
                }
        ));
    }

    private TextView findSheetNavSubtitleTextView(LinearLayout wrap) {
        if (wrap == null || wrap.getChildCount() == 0) return null;
        View row = wrap.getChildAt(0);
        if (!(row instanceof LinearLayout)) return null;
        LinearLayout r = (LinearLayout) row;
        if (r.getChildCount() < 2) return null;
        View col = r.getChildAt(1);
        if (!(col instanceof LinearLayout)) return null;
        LinearLayout c = (LinearLayout) col;
        if (c.getChildCount() < 2) return null;
        View sub = c.getChildAt(1);
        return (sub instanceof TextView) ? (TextView) sub : null;
    }

    private int dpInt(int v) {
        return (int) (v * dp + 0.5f);
    }
}
