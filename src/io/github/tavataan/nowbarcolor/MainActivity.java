package io.github.tavataan.nowbarcolor;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Build;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.HotReloadResult;
import io.github.libxposed.service.XposedService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.Locale;

public class MainActivity extends Activity {

    // Wide 24-color curated palette (One UI vibrant, pastel, neon & deep dark tones)
    private static final int[] PRESET_PALETTE = new int[]{
            0xFF1E88E5, // One UI Blue
            0xFF00ACC1, // Cyan
            0xFF00897B, // Teal
            0xFF43A047, // Emerald Green
            0xFF7CB342, // Lime Green
            0xFFFDD835, // Amber Gold
            0xFFFB8C00, // Vivid Orange
            0xFFE53935, // Crimson Red
            0xFFD81B60, // Rose Pink
            0xFF8E24AA, // Deep Purple
            0xFF5E35B1, // Royal Violet
            0xFF3949AB, // Indigo
            0xFF0D47A1, // Midnight Blue
            0xFF004D40, // Forest Pine
            0xFF1B5E20, // Dark Moss
            0xFF880E4F, // Burgundy Wine
            0xFF4A148C, // Cosmic Purple
            0xFF311B92, // Deep Space
            0xFF263238, // Slate Charcoal
            0xFF1C1C1E, // Pure Dark Graphite
            0xFF000000, // True Pitch Black
            0xFF607D8B, // Cool Steel
            0xFF795548, // Warm Espresso
            0xFFFF4081  // Neon Magenta
    };

    private ConfigManager.Config mConfig;
    private OneUiThemePalette mTheme;
    private WallpaperColorHelper.PaletteResult mWallpaperPalette;
    private Dialog activeSendConsentDialog;

    // UI References for live updates
    private OneUIMediaCapsuleView mPreviewMediaCapsule;
    private CapsulePreviewStage mLockscreenStage;
    private LockableCardLayout mGlobalColorCard;
    private LockableCardLayout mGlobalStyleCard;
    private LockableCardLayout mCatalogCard;

    private Button mBtnFixedMode;
    private Button mBtnWallpaperMode;
    private Button mBtnGradientMode;
    private Button mBtnImageMode;
    private Button mBtnShortsMode;
    private LinearLayout mFixedPaletteContainer;
    private LinearLayout mWallpaperModeContainer;
    private LinearLayout mGradientModeContainer;
    private LinearLayout mImageModeContainer;
    private LinearLayout mShortsModeContainer;
    private CapsuleShortsPanelHelper.PanelHandles mGlobalShortsPanel;
    private CapsuleImagePanelHelper.PanelController mGlobalImagePanel;
    private final List<View> mPaletteSwatchViews = new ArrayList<>();
    private final List<View> mGradientPaletteSwatchViews = new ArrayList<>();
    private final List<LinearLayout> mWallpaperVariantCards = new ArrayList<>();

    // Global gradient subtabs
    private static final class GradientSubtabsRow {
        LinearLayout row;
        LinearLayout btnStart;
        View dotStart;
        LinearLayout btnRotate;
        ImageView iconRotate;
        LinearLayout btnEnd;
        View dotEnd;
    }

    private TextView mGlobalGradInfoText;
    private GradientSubtabsRow mGlobalGradRow;
    private boolean mGlobalGradEditingEnd = false; // false = Start Color, true = End Color
    private boolean mGlobalGradAnimatePending = false;

    private TextView mFinishCardTitle;
    private View mFinishCardDivider;
    private LinearLayout mColorFinishControlsContainer;
    private LinearLayout mImageFinishControlsContainer;
    private Button mBtnStyleSolid;
    private Button mBtnStyleBlur;
    private TextView mOpacityTitle;
    private TextView mFinishDescription;
    private SeekBar mOpacitySeekBar;
    private TextView mOpacityValueText;
    private LinearLayout mBlurTintContainer;
    private SeekBar mBlurTintSeekBar;
    private TextView mBlurTintValueText;
    private boolean mUpdatingSliders = false;
    private OneUISwitch mHideBgAodSwitch;
    private OneUISwitch mExtendTimeoutSwitch;
    private OneUISwitch mExtendTimeoutMediaOnlySwitch;
    private LinearLayout mExtendTimeoutSubContainer;
    private NeonBorderPanelHelper mNeonBorderPanel;
    private LyricsPanelHelper mLyricsPanel;

    private static final int REQ_PICK_CAPSULE_IMAGE = 7001;
    private static final int REQ_PICK_CAPSULE_VIDEO = 7002;
    private final Map<String, Bitmap> mUiImageBitmaps = new HashMap<>();
    private final List<String> mUiImageLoadsInFlight = new ArrayList<>();
    private final Map<String, AnimatedImageDrawable> mUiAnimDrawables = new HashMap<>();
    private final List<String> mUiAnimLoadsInFlight = new ArrayList<>();
    private String mPendingPickSlot;
    private CapsuleImagePanelHelper.HostCallbacks mPendingPickCallbacks;
    private String mPendingVideoSlot;
    private long mPendingVideoStartMs;
    private long mPendingVideoEndMs;
    private int mPendingVideoFps = CapsuleVideoSpec.DEFAULT_FPS;
    private float mPendingVideoZoom = 1.0f;
    private float mPendingVideoPanX = 0.5f;
    private float mPendingVideoPanY = 0.5f;
    private String mLastPickedVideoUri = "";
    private CapsuleVideoTrimDialog.Callback mPendingVideoCallback;

    private static final int TAB_GLOBAL = 0;
    private static final int TAB_INDIVIDUALS = 1;
    private static final String STATE_CURRENT_TAB = "state_current_tab";
    private static final String STATE_SELECTED_CAT = "state_selected_cat";
    private static final String STATE_OPEN_CAT = "state_open_cat";
    private static final String STATE_MEDIA_DETAIL_TAB = "state_media_detail_tab";
    private static final PathInterpolator TAB_SWITCH_EASING =
            new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);
    private static final PathInterpolator ONE_UI_PAGE_EASING =
            new PathInterpolator(0.22f, 0.25f, 0.0f, 1.0f);

    private LinearLayout mCategoriesListContainer;

    private OneUiWindowLayoutSpec mLayoutSpec;
    private String mSelectedCatalogCategoryId = ConfigManager.CAT_MEDIA;
    private boolean mWorkspaceRebuilding = false;
    private final Runnable mLayoutRecheckRunnable = new Runnable() {
        @Override
        public void run() {
            checkAndApplyWindowLayoutChange();
        }
    };

    private FrameLayout mRootFrame;
    private LinearLayout mWorkspaceRow;
    private OneUiNavigationRail mNavRail;
    private FrameLayout mContentHostFrame;
    private OneUiCollapsingScreen mGlobalScreen;
    private OneUiCollapsingScreen mIndividualsScreen;
    private LinearLayout mGlobalCol;
    private LinearLayout mIndividualsCol;
    private FrameLayout mExpandedGlobalView;
    private ScrollView mExpandedGlobalLeftScroll;
    private LinearLayout mExpandedGlobalLeftCol;
    private LinearLayout mExpandedGlobalRightCol;
    private FrameLayout mExpandedCatalogView;
    private ScrollView mExpandedCatalogLeftScroll;
    private LinearLayout mExpandedCatalogLeftCol;
    private ScrollView mExpandedCatalogRightScroll;
    private LinearLayout mExpandedCatalogRightCol;
    private TextView mExpandedDetailTitleTv;
    private LinearLayout mExpandedDetailBody;
    private View mBottomScrim;
    private SnowmenParadeView mRootSnowmenParade;
    private SnowfallOverlayView mSnowfallOverlay;
    private OneUIFloatingBar mFloatingBar;
    private int mCurrentTab = TAB_GLOBAL;

    private OneUiCollapsingScreen mCategoryDetailScreen;
    private LinearLayout mCategoryDetailContent;
    private View mMediaDetailBottomScrim;
    private OneUIFloatingBar mMediaDetailFloatingBar;
    private IgnoredAppsScreenController mIgnoredAppsController;
    private int mMediaDetailTab = 0;
    private View mMediaSectionStyleView;
    private View mMediaSectionLyricsView;
    private Runnable mActiveDetailPreviewSync;
    private Runnable mMediaSegmentedSyncRunnable;
    private String mOpenCategoryId = null;
    private boolean mCategoryTransitionRunning = false;
    private Insets mLastSystemInsets = Insets.NONE;
    private Object mBackInvokedCallback;
    private boolean mBackCallbackRegistered = false;

    private final ExecutorService mScanExecutor = Executors.newSingleThreadExecutor();
    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    private final Runnable mBindGraceTimeoutRunnable = new Runnable() {
        @Override
        public void run() {
            updateStatusBadge();
        }
    };
    private TextView mStatusBadge;
    private static final String LSPOSED_COMPATIBLE_URL = "https://github.com/LSPosed/LSPosed";
    private View mLsposedInactiveBanner;
    private FrameLayout mRebootBtn;
    private ImageView mRebootBtnIcon;
    private FrameLayout mUpdateBtn;
    private ImageView mUpdateBtnIcon;
    private AppUpdateChecker.UpdateInfo mAvailableUpdate;
    private boolean mRebootCooldownActive = false;
    private Runnable mRebootCooldownResetRunnable;
    private TextView mCompatTitleText;
    private TextView mCompatDetailText;
    private volatile HookMap mCachedHookMap;
    private volatile String mLastScanError;
    private volatile boolean mScanningAod = false;
    private volatile String mCachedOneUiVersion = null;
    private final NowBarApp.ServiceStateListener mServiceListener = new NowBarApp.ServiceStateListener() {
        @Override
        public void onServiceStateChanged(XposedService service) {
            updateStatusBadge();
        }
    };

    private void showLanguageSelectionDialog() {
        final String[] langCodes = new String[]{
                I18n.LANG_AUTO,
                I18n.LANG_EN,
                I18n.LANG_ES,
                I18n.LANG_PT
        };
        final String[] langNames = new String[]{
                I18n.get(this, "lang_auto"),
                I18n.get(this, "lang_en"),
                I18n.get(this, "lang_es"),
                I18n.get(this, "lang_pt")
        };
        String current = I18n.getLanguage(this);
        int checkedItem = 0;
        for (int i = 0; i < langCodes.length; i++) {
            if (langCodes[i].equals(current)) {
                checkedItem = i;
                break;
            }
        }
        AlertDialog dlg = new AlertDialog.Builder(this, mTheme != null && !mTheme.isDark
                ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(I18n.get(this, "select_lang_title"))
                .setSingleChoiceItems(langNames, checkedItem, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        I18n.setLanguage(MainActivity.this, langCodes[which]);
                        dialog.dismiss();
                        rebuildFullUi();
                    }
                })
                .setNegativeButton(I18n.get(this, "cancel"), null)
                .show();
        OneUiThemePalette.applyDialogSystemBarAppearance(dlg.getWindow(), mTheme);
    }

    private void rebuildFullUi() {
        boolean newDark = OneUiThemePalette.of(this).isDark;
        if (mTheme == null || newDark != mTheme.isDark) {
            recreateShellPreservingState();
            return;
        }
        mTheme = OneUiThemePalette.of(this);
        mLayoutSpec = OneUiWindowLayoutSpec.fromContext(this);
        syncSystemBarAppearance();
        applyAdaptiveChromeAndScreens();
    }

    private void recreateShellPreservingState() {
        boolean ignoredWasOpen = (mIgnoredAppsController != null && mIgnoredAppsController.isOpen());
        String savedOpenCat = mOpenCategoryId;
        int savedMediaTab = mMediaDetailTab;

        if (mRootFrame != null) {
            mRootFrame.removeCallbacks(mLayoutRecheckRunnable);
        }
        if (mIgnoredAppsController != null) {
            mIgnoredAppsController.destroy();
            mIgnoredAppsController = null;
        }
        unregisterDetailBackCallback();
        stopActiveDetailPreview();
        mNeonBorderPanel = null;
        mLyricsPanel = null;
        mOpenCategoryId = null;

        mTheme = OneUiThemePalette.of(this);
        mLayoutSpec = OneUiWindowLayoutSpec.fromContext(this);
        buildUiShell();
        setContentView(mRootFrame);
        syncSystemBarAppearance();
        mRootFrame.requestApplyInsets();

        mMediaDetailTab = savedMediaTab;
        if (mLayoutSpec.useCatalogListDetail) {
            if (savedOpenCat != null) {
                mSelectedCatalogCategoryId = savedOpenCat;
            }
            applyAdaptiveChromeAndScreens();
            if (ignoredWasOpen && mIgnoredAppsController != null) {
                mCurrentTab = TAB_INDIVIDUALS;
                switchToTab(TAB_INDIVIDUALS, false);
                mIgnoredAppsController.open();
            }
        } else {
            applyAdaptiveChromeAndScreens();
            if (savedOpenCat != null) {
                ConfigManager.CategoryMeta meta = findCategoryMeta(savedOpenCat);
                if (meta != null) {
                    openCategoryDetailScreenImmediate(meta, savedMediaTab);
                }
            } else if (ignoredWasOpen) {
                ConfigManager.CategoryMeta mediaMeta = findCategoryMeta(ConfigManager.CAT_MEDIA);
                if (mediaMeta != null) {
                    openCategoryDetailScreenImmediate(mediaMeta, 1);
                    if (mIgnoredAppsController != null) {
                        mIgnoredAppsController.open();
                    }
                }
            }
        }
        refreshEntireUi(false);
    }

    private ConfigManager.CategoryMeta findCategoryMeta(String categoryId) {
        if (categoryId != null) {
            for (int i = 0; i < ConfigManager.ALL_CATEGORIES.size(); i++) {
                ConfigManager.CategoryMeta meta = ConfigManager.ALL_CATEGORIES.get(i);
                if (categoryId.equals(meta.id)) {
                    return meta;
                }
            }
        }
        return ConfigManager.ALL_CATEGORIES.isEmpty() ? null : ConfigManager.ALL_CATEGORIES.get(0);
    }

    private void checkAndApplyWindowLayoutChange() {
        if (mWorkspaceRebuilding || mRootFrame == null) return;
        OneUiThemePalette newTheme = OneUiThemePalette.of(this);
        OneUiWindowLayoutSpec newSpec = OneUiWindowLayoutSpec.fromContext(this);
        if (mTheme == null || newTheme.isDark != mTheme.isDark) {
            recreateShellPreservingState();
            return;
        }
        if (mLayoutSpec == null || newSpec.differsStructurallyFrom(mLayoutSpec)) {
            mLayoutSpec = newSpec;
            applyAdaptiveChromeAndScreens();
            return;
        }
        if (!newSpec.sameLayoutProfile(mLayoutSpec)) {
            mLayoutSpec = newSpec;
            syncExpandedPaneWidthsAndConstraints();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (mRootFrame != null) {
            mRootFrame.removeCallbacks(mLayoutRecheckRunnable);
            mRootFrame.post(mLayoutRecheckRunnable);
        } else {
            checkAndApplyWindowLayoutChange();
        }
    }

    private static class CategoryRowHolder {
        String categoryId;
        ConfigManager.CategoryMeta meta;
        ConfigManager.CategoryConfig config;
        LinearLayout rootCard;
        FrameLayout iconWrap;
        FrameLayout iconSlot;
        int iconSizePx;
        TextView titleView;
        OneUISwitch toggleSwitch;
    }
    private final List<CategoryRowHolder> mCategoryRowHolders = new ArrayList<>();
    private OneUIMediaCapsuleView mActiveDetailPreview;

    private void stopActiveDetailPreview() {
        if (mActiveDetailPreview != null) {
            mActiveDetailPreview.stopWaveAnimation();
            mActiveDetailPreview = null;
        }
    }

    public boolean isModuleActiveInLsposed() {
        return NowBarApp.isServiceConnected();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mTheme = OneUiThemePalette.of(this);
        mLayoutSpec = OneUiWindowLayoutSpec.fromContext(this);
        setupThemedWindow();

        String restoreOpenCat = null;
        if (savedInstanceState != null) {
            mCurrentTab = savedInstanceState.getInt(STATE_CURRENT_TAB, TAB_GLOBAL);
            String savedSel = savedInstanceState.getString(STATE_SELECTED_CAT, ConfigManager.CAT_MEDIA);
            if (savedSel != null && !savedSel.isEmpty()) {
                mSelectedCatalogCategoryId = savedSel;
            }
            restoreOpenCat = savedInstanceState.getString(STATE_OPEN_CAT, null);
            mMediaDetailTab = savedInstanceState.getInt(STATE_MEDIA_DETAIL_TAB, 0);
        }

        mConfig = ConfigManager.loadFromAppPrefs(this);
        mScanExecutor.execute(new Runnable() {
            @Override
            public void run() {
                CapsuleImageProcessor.syncExistingBakedImagesToDe(MainActivity.this);
            }
        });
        mWallpaperPalette = WallpaperColorHelper.extractLockWallpaperPalette(this, true);
        updateCachedWallpaperInConfig();

        buildUiShell();
        setContentView(mRootFrame);
        syncSystemBarAppearance();
        mRootFrame.requestApplyInsets();
        applyAdaptiveChromeAndScreens();
        if (restoreOpenCat != null && !mLayoutSpec.useCatalogListDetail) {
            ConfigManager.CategoryMeta meta = findCategoryMeta(restoreOpenCat);
            if (meta != null) {
                openCategoryDetailScreenImmediate(meta, mMediaDetailTab);
            }
        }
        refreshEntireUi(true);
        NowBarApp.addServiceStateListener(mServiceListener, true);
        AppUpdateChecker.checkForUpdateAsync(this, new AppUpdateChecker.Callback() {
            @Override
            public void onResult(AppUpdateChecker.UpdateInfo info) {
                if (isFinishing() || isDestroyed()) return;
                mAvailableUpdate = info;
                updateUpdateButtonVisibility();
            }
        });
    }

    private void buildUiShell() {
        final int baseBottomScrollPad = dp(104);
        final int baseBarBottomMargin = dp(18);
        final int baseBottomScrimH = dp(96);

        FrameLayout rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(mTheme.windowBackground);
        mRootFrame = rootFrame;

        mWorkspaceRow = new LinearLayout(this);
        mWorkspaceRow.setOrientation(LinearLayout.HORIZONTAL);
        mWorkspaceRow.setBaselineAligned(false);
        rootFrame.addView(mWorkspaceRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mNavRail = new OneUiNavigationRail(this);
        mNavRail.updateLabels(
                I18n.get(this, "nav_tab_global"),
                I18n.get(this, "nav_tab_capsules"));
        mNavRail.setOnTabSelectedListener(new OneUiNavigationRail.OnTabSelectedListener() {
            @Override
            public void onTabSelected(int tabIndex) {
                switchToTab(tabIndex, true);
            }
        });
        mWorkspaceRow.addView(mNavRail, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mContentHostFrame = new FrameLayout(this);
        mContentHostFrame.setClipChildren(true);
        mContentHostFrame.setClipToPadding(true);
        mWorkspaceRow.addView(mContentHostFrame, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        mGlobalScreen = new OneUiCollapsingScreen(this);
        mGlobalScreen.setTitle(I18n.get(this, "app_title"));
        mGlobalScreen.setTitleFirstLetterHat(
                "ic_sombrero_navidad_1",
                new OneUiCollapsingScreen.TitleHatSpec(
                        1.52f,
                        200f / 240f,
                        -18f,
                        0.34f,
                        0.61f,
                        0.45f,
                        0.06f));
        mGlobalScreen.setShowBackButton(false);
        mGlobalScreen.setExtraBottomPaddingPx(baseBottomScrollPad);
        mGlobalCol = mGlobalScreen.getContentContainer();
        mContentHostFrame.addView(mGlobalScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mIndividualsScreen = new OneUiCollapsingScreen(this);
        mIndividualsScreen.setTitle(I18n.get(this, "sec_catalog_title"));
        mIndividualsScreen.setTitleFirstLetterHat(
                "ic_sombrero_navidad_2",
                new OneUiCollapsingScreen.TitleHatSpec(
                        1.62f,
                        1.0f,
                        -24f,
                        0.42f,
                        0.54f,
                        0.50f,
                        0.06f));
        mIndividualsScreen.setShowBackButton(false);
        mIndividualsScreen.setExtraBottomPaddingPx(baseBottomScrollPad);
        mIndividualsCol = mIndividualsScreen.getContentContainer();
        mContentHostFrame.addView(mIndividualsScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildExpandedGlobalContainer();
        mContentHostFrame.addView(mExpandedGlobalView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildExpandedCatalogContainer();
        mContentHostFrame.addView(mExpandedCatalogView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildCategoryDetailOverlay();
        mCategoryDetailScreen.setTranslationZ(dp(2));
        mContentHostFrame.addView(mCategoryDetailScreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildIgnoredAppsOverlay();
        if (mIgnoredAppsController != null) {
            mIgnoredAppsController.getRootView().setTranslationZ(dp(4));
            mContentHostFrame.addView(mIgnoredAppsController.getRootView(), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        final View bottomScrim = new View(this);
        bottomScrim.setClickable(false);
        bottomScrim.setFocusable(false);
        bottomScrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shiftAlpha(mTheme.windowBackground, 0), shiftAlpha(mTheme.windowBackground, 0xCC)}));
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, baseBottomScrimH, Gravity.BOTTOM);
        rootFrame.addView(bottomScrim, scrimLp);
        mBottomScrim = bottomScrim;

        mFloatingBar = new OneUIFloatingBar(this);
        mFloatingBar.setTranslationZ(dp(10));
        mFloatingBar.updateContentDescriptions(
                I18n.get(this, "tab_global_cd"),
                I18n.get(this, "tab_individual_cd"));
        mFloatingBar.setOnTabSelectedListener(new OneUIFloatingBar.OnTabSelectedListener() {
            @Override
            public void onTabSelected(int tabIndex) {
                switchToTab(tabIndex, true);
            }
        });
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        barLp.bottomMargin = baseBarBottomMargin;
        rootFrame.addView(mFloatingBar, barLp);

        mRootSnowmenParade = WinterThemeManager.attachSnowmenParade(rootFrame, dp(6));

        if (mMediaDetailFloatingBar != null) {
            mMediaDetailFloatingBar.setTranslationZ(dp(12));
            FrameLayout.LayoutParams mBarLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            mBarLp.bottomMargin = baseBarBottomMargin;
            rootFrame.addView(mMediaDetailFloatingBar, mBarLp);
        }

        mSnowfallOverlay = WinterThemeManager.attachSnowfall(rootFrame);

        rootFrame.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Insets sys = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                mLastSystemInsets = sys;
                applyAllWindowInsets();
                return insets;
            }
        });

        rootFrame.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(
                    View v, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                    rootFrame.removeCallbacks(mLayoutRecheckRunnable);
                    rootFrame.post(mLayoutRecheckRunnable);
                }
            }
        });
    }

    private void buildExpandedGlobalContainer() {
        mExpandedGlobalView = new FrameLayout(this);
        mExpandedGlobalView.setBackgroundColor(mTheme.windowBackground);
        mExpandedGlobalView.setVisibility(View.GONE);

        SantaSleighBackgroundView santaBg = WinterThemeManager.createSantaSleighBackground(this);
        if (santaBg != null) {
            mExpandedGlobalView.addView(santaBg, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        cols.setBaselineAligned(false);
        mExpandedGlobalView.addView(cols, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mExpandedGlobalLeftScroll = new ScrollView(this);
        mExpandedGlobalLeftScroll.setClipToPadding(false);
        mExpandedGlobalLeftScroll.setVerticalScrollBarEnabled(false);
        mExpandedGlobalLeftScroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        mExpandedGlobalLeftCol = new LinearLayout(this);
        mExpandedGlobalLeftCol.setOrientation(LinearLayout.VERTICAL);
        mExpandedGlobalLeftScroll.addView(mExpandedGlobalLeftCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int leftW = mLayoutSpec != null && mLayoutSpec.globalLeftPaneWidthDp > 0
                ? dp(mLayoutSpec.globalLeftPaneWidthDp)
                : dp(360);
        cols.addView(mExpandedGlobalLeftScroll, new LinearLayout.LayoutParams(
                leftW, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView rightScroll = new ScrollView(this);
        rightScroll.setTag("expanded_global_right_scroll");
        rightScroll.setClipToPadding(false);
        rightScroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        mExpandedGlobalRightCol = new LinearLayout(this);
        mExpandedGlobalRightCol.setOrientation(LinearLayout.VERTICAL);
        rightScroll.addView(mExpandedGlobalRightCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cols.addView(rightScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    }

    private void buildExpandedCatalogContainer() {
        mExpandedCatalogView = new FrameLayout(this);
        mExpandedCatalogView.setBackgroundColor(mTheme.windowBackground);
        mExpandedCatalogView.setVisibility(View.GONE);

        SantaSleighBackgroundView santaBg = WinterThemeManager.createSantaSleighBackground(this);
        if (santaBg != null) {
            mExpandedCatalogView.addView(santaBg, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        cols.setBaselineAligned(false);
        mExpandedCatalogView.addView(cols, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mExpandedCatalogLeftScroll = new ScrollView(this);
        mExpandedCatalogLeftScroll.setClipToPadding(false);
        mExpandedCatalogLeftScroll.setVerticalScrollBarEnabled(true);
        mExpandedCatalogLeftCol = new LinearLayout(this);
        mExpandedCatalogLeftCol.setOrientation(LinearLayout.VERTICAL);
        mExpandedCatalogLeftScroll.addView(mExpandedCatalogLeftCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int listW = mLayoutSpec != null && mLayoutSpec.catalogListPaneWidthDp > 0
                ? dp(mLayoutSpec.catalogListPaneWidthDp)
                : dp(320);
        cols.addView(mExpandedCatalogLeftScroll, new LinearLayout.LayoutParams(
                listW, ViewGroup.LayoutParams.MATCH_PARENT));

        mExpandedCatalogRightScroll = new ScrollView(this);
        mExpandedCatalogRightScroll.setClipToPadding(false);
        mExpandedCatalogRightScroll.setVerticalScrollBarEnabled(true);
        mExpandedCatalogRightCol = new LinearLayout(this);
        mExpandedCatalogRightCol.setOrientation(LinearLayout.VERTICAL);

        mExpandedDetailTitleTv = new TextView(this);
        mExpandedDetailTitleTv.setTextColor(mTheme.textPrimary);
        mExpandedDetailTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        mExpandedDetailTitleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        mExpandedDetailTitleTv.setMaxLines(2);
        mExpandedDetailTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        mExpandedDetailTitleTv.setPadding(dp(4), 0, dp(4), dp(12));
        mExpandedCatalogRightCol.addView(mExpandedDetailTitleTv);

        mExpandedDetailBody = new LinearLayout(this);
        mExpandedDetailBody.setOrientation(LinearLayout.VERTICAL);
        mExpandedCatalogRightCol.addView(mExpandedDetailBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mExpandedCatalogRightScroll.addView(mExpandedCatalogRightCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cols.addView(mExpandedCatalogRightScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    }

    private void applyAllWindowInsets() {
        Insets sys = mLastSystemInsets != null ? mLastSystemInsets : Insets.NONE;
        boolean useRail = (mLayoutSpec != null && mLayoutSpec.useNavigationRail);
        int contentLeftInset = useRail ? 0 : sys.left;

        if (mNavRail != null) {
            mNavRail.applySystemInsets(sys.left, sys.top, sys.bottom);
        }
        if (mGlobalScreen != null) {
            mGlobalScreen.applySystemInsets(contentLeftInset, sys.top, sys.right, sys.bottom);
        }
        if (mIndividualsScreen != null) {
            mIndividualsScreen.applySystemInsets(contentLeftInset, sys.top, sys.right, sys.bottom);
        }
        applyCategoryDetailInsets();
        if (mIgnoredAppsController != null) {
            mIgnoredAppsController.applySystemInsets(contentLeftInset, sys.top, sys.right, sys.bottom);
        }

        if (mExpandedGlobalLeftScroll != null) {
            mExpandedGlobalLeftScroll.setPadding(dp(18), sys.top + dp(12), dp(10), sys.bottom + dp(24));
        }
        View rightGlobalScroll = mExpandedGlobalView != null
                ? mExpandedGlobalView.findViewWithTag("expanded_global_right_scroll")
                : null;
        if (rightGlobalScroll != null) {
            rightGlobalScroll.setPadding(dp(10), sys.top + dp(12), dp(18) + sys.right, sys.bottom + dp(24));
        }
        if (mExpandedCatalogLeftScroll != null) {
            mExpandedCatalogLeftScroll.setPadding(dp(18), sys.top + dp(12), dp(10), sys.bottom + dp(24));
        }
        if (mExpandedCatalogRightScroll != null) {
            mExpandedCatalogRightScroll.setPadding(dp(10), sys.top + dp(12), dp(18) + sys.right, sys.bottom + dp(24));
        }

        if (mBottomScrim != null) {
            FrameLayout.LayoutParams bScrimLp = (FrameLayout.LayoutParams) mBottomScrim.getLayoutParams();
            if (bScrimLp != null) {
                bScrimLp.height = dp(96) + sys.bottom;
                mBottomScrim.setLayoutParams(bScrimLp);
            }
        }
        if (mFloatingBar != null) {
            FrameLayout.LayoutParams bLp = (FrameLayout.LayoutParams) mFloatingBar.getLayoutParams();
            if (bLp != null) {
                bLp.bottomMargin = dp(18) + sys.bottom;
                mFloatingBar.setLayoutParams(bLp);
            }
        }
        if (mRootSnowmenParade != null) {
            mRootSnowmenParade.setBottomInsetPx(sys.bottom);
        }
    }

    private void syncExpandedPaneWidthsAndConstraints() {
        if (mLayoutSpec == null) return;
        int singleMaxPx = mLayoutSpec.singleColumnMaxWidthDp > 0 ? dp(mLayoutSpec.singleColumnMaxWidthDp) : 0;
        if (mGlobalScreen != null) {
            mGlobalScreen.setContentMaxWidthPx(singleMaxPx);
            mGlobalScreen.setExtraBottomPaddingPx(mLayoutSpec.showBottomFloatingBar ? dp(104) : dp(28));
        }
        if (mIndividualsScreen != null) {
            mIndividualsScreen.setContentMaxWidthPx(singleMaxPx);
            mIndividualsScreen.setExtraBottomPaddingPx(mLayoutSpec.showBottomFloatingBar ? dp(104) : dp(28));
        }
        if (mCategoryDetailScreen != null) {
            mCategoryDetailScreen.setContentMaxWidthPx(singleMaxPx);
            boolean isMedia = ConfigManager.CAT_MEDIA.equals(mOpenCategoryId);
            mCategoryDetailScreen.setExtraBottomPaddingPx(
                    (isMedia && mLayoutSpec.showBottomFloatingBar) ? dp(104) : dp(28));
        }
        if (mIgnoredAppsController != null) {
            mIgnoredAppsController.setContentMaxWidthPx(singleMaxPx);
        }
        if (mExpandedGlobalLeftScroll != null && mLayoutSpec.globalLeftPaneWidthDp > 0) {
            ViewGroup.LayoutParams lp = mExpandedGlobalLeftScroll.getLayoutParams();
            int targetW = dp(mLayoutSpec.globalLeftPaneWidthDp);
            if (lp != null && lp.width != targetW) {
                lp.width = targetW;
                mExpandedGlobalLeftScroll.setLayoutParams(lp);
            }
        }
        if (mExpandedCatalogLeftScroll != null && mLayoutSpec.catalogListPaneWidthDp > 0) {
            ViewGroup.LayoutParams lp = mExpandedCatalogLeftScroll.getLayoutParams();
            int targetW = dp(mLayoutSpec.catalogListPaneWidthDp);
            if (lp != null && lp.width != targetW) {
                lp.width = targetW;
                mExpandedCatalogLeftScroll.setLayoutParams(lp);
            }
        }
        int capCapsulePx = mLayoutSpec.capsulePreviewMaxWidthDp > 0 ? dp(mLayoutSpec.capsulePreviewMaxWidthDp) : 0;
        if (mLockscreenStage != null) {
            mLockscreenStage.setMaxCapsuleWidthPx(capCapsulePx);
        }
    }

    private void applyAdaptiveChromeAndScreens() {
        if (mLayoutSpec == null) {
            mLayoutSpec = OneUiWindowLayoutSpec.fromContext(this);
        }
        mWorkspaceRebuilding = true;
        try {
            if (mNavRail != null) {
                mNavRail.updateLabels(
                        I18n.get(this, "nav_tab_global"),
                        I18n.get(this, "nav_tab_capsules"));
                mNavRail.setVisibility(mLayoutSpec.useNavigationRail ? View.VISIBLE : View.GONE);
                if (mLayoutSpec.useNavigationRail) {
                    mNavRail.setSelectedTab(mCurrentTab, false);
                }
            }

            if (mFloatingBar != null) {
                mFloatingBar.updateContentDescriptions(
                        I18n.get(this, "tab_global_cd"),
                        I18n.get(this, "tab_individual_cd"));
                mFloatingBar.setSelectedTab(mCurrentTab, false);
            }
            if (mMediaDetailFloatingBar != null) {
                mMediaDetailFloatingBar.updateContentDescriptions(
                        I18n.get(this, "tab_media_style_cd"),
                        I18n.get(this, "tab_media_lyrics_cd"));
            }
            if (mCategoryDetailScreen != null) {
                mCategoryDetailScreen.setBackContentDescription(I18n.get(this, "nav_back_cd"));
            }
            mLyricsPanel = null;
            if (mIgnoredAppsController != null) {
                mIgnoredAppsController.refreshLanguage();
            }

            boolean ignoredOpen = (mIgnoredAppsController != null && mIgnoredAppsController.isOpen());
            if (mLayoutSpec.useCatalogListDetail && mOpenCategoryId != null) {
                mSelectedCatalogCategoryId = mOpenCategoryId;
                closeCategoryDetailScreen(false, false);
            }

            syncExpandedPaneWidthsAndConstraints();
            populateGlobalTab();
            populateIndividualsTab();

            if (!mLayoutSpec.useCatalogListDetail) {
                if (mOpenCategoryId != null) {
                    ConfigManager.CategoryMeta meta = findCategoryMeta(mOpenCategoryId);
                    if (meta != null) {
                        openCategoryDetailScreenImmediate(meta, mMediaDetailTab);
                    }
                } else if (ignoredOpen) {
                    ConfigManager.CategoryMeta mediaMeta = findCategoryMeta(ConfigManager.CAT_MEDIA);
                    if (mediaMeta != null) {
                        openCategoryDetailScreenImmediate(mediaMeta, 1);
                    }
                }
            }

            applyAllWindowInsets();
            switchToTab(mCurrentTab, false);
            setFloatingChromeVisible(mOpenCategoryId == null && !ignoredOpen, false);
            if (!mLayoutSpec.showBottomFloatingBar) {
                setMediaDetailFloatingChromeVisible(false, false);
            } else if (mOpenCategoryId != null && ConfigManager.CAT_MEDIA.equals(mOpenCategoryId) && !ignoredOpen) {
                setMediaDetailFloatingChromeVisible(true, false);
            }
            refreshEntireUi(false);
        } finally {
            mWorkspaceRebuilding = false;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && mTheme != null) {
            OneUiThemePalette.applySystemBarAppearance(getWindow(), mTheme);
        }
    }

    @Override
    protected void onDestroy() {
        if (mIgnoredAppsController != null) {
            mIgnoredAppsController.destroy();
        }
        unregisterDetailBackCallback();
        stopActiveDetailPreview();
        if (mRebootCooldownResetRunnable != null) {
            mUiHandler.removeCallbacks(mRebootCooldownResetRunnable);
            mRebootCooldownResetRunnable = null;
        }
        mUiHandler.removeCallbacks(mBindGraceTimeoutRunnable);
        NowBarApp.removeServiceStateListener(mServiceListener);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (mIgnoredAppsController != null && mIgnoredAppsController.isOpen()) {
            mIgnoredAppsController.close(true);
            return;
        }
        if (mOpenCategoryId != null) {
            closeCategoryDetailScreen(true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_CURRENT_TAB, mCurrentTab);
        if (mSelectedCatalogCategoryId != null) {
            outState.putString(STATE_SELECTED_CAT, mSelectedCatalogCategoryId);
        }
        if (mOpenCategoryId != null) {
            outState.putString(STATE_OPEN_CAT, mOpenCategoryId);
        }
        outState.putInt(STATE_MEDIA_DETAIL_TAB, mMediaDetailTab);
    }

    private void launchImagePicker(String slot, CapsuleImagePanelHelper.HostCallbacks cb) {
        mPendingPickSlot = slot;
        mPendingPickCallbacks = cb;
        Intent pickIntent = null;
        if (Build.VERSION.SDK_INT >= 33) {
            pickIntent = new Intent(MediaStore.ACTION_PICK_IMAGES);
            pickIntent.setType("image/*");
        }
        if (pickIntent != null) {
            try {
                startActivityForResult(pickIntent, REQ_PICK_CAPSULE_IMAGE);
                return;
            } catch (Throwable ignored) {}
        }
        Intent docIntent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        docIntent.addCategory(Intent.CATEGORY_OPENABLE);
        docIntent.setType("image/*");
        docIntent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png", "image/webp", "image/gif"});
        try {
            startActivityForResult(docIntent, REQ_PICK_CAPSULE_IMAGE);
        } catch (Throwable ignored) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("image/*");
            fallback.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png", "image/webp", "image/gif"});
            try {
                startActivityForResult(fallback, REQ_PICK_CAPSULE_IMAGE);
            } catch (Throwable t) {
                Toast.makeText(this, I18n.get(this, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void launchVideoPicker(
            String slot,
            long startMs, long endMs, int fps, float zoom, float panX, float panY,
            CapsuleVideoTrimDialog.Callback cb) {
        mPendingVideoSlot = slot;
        mPendingVideoStartMs = startMs;
        mPendingVideoEndMs = endMs;
        mPendingVideoFps = fps;
        mPendingVideoZoom = zoom;
        mPendingVideoPanX = panX;
        mPendingVideoPanY = panY;
        mPendingVideoCallback = cb;

        Intent samsungGallery = new Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        samsungGallery.setType("video/*");
        samsungGallery.setPackage("com.sec.android.gallery3d");
        samsungGallery.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(samsungGallery, REQ_PICK_CAPSULE_VIDEO);
            return;
        } catch (Throwable ignored) {}

        if (Build.VERSION.SDK_INT >= 33) {
            Intent photoPicker = new Intent(MediaStore.ACTION_PICK_IMAGES);
            photoPicker.setType("video/*");
            try {
                startActivityForResult(photoPicker, REQ_PICK_CAPSULE_VIDEO);
                return;
            } catch (Throwable ignored) {}
        }

        Intent docIntent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        docIntent.addCategory(Intent.CATEGORY_OPENABLE);
        docIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        docIntent.setType("video/*");
        docIntent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"video/mp4", "video/*"});
        try {
            startActivityForResult(docIntent, REQ_PICK_CAPSULE_VIDEO);
        } catch (Throwable ignored) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("video/*");
            try {
                startActivityForResult(fallback, REQ_PICK_CAPSULE_VIDEO);
            } catch (Throwable t) {
                Toast.makeText(this, I18n.get(this, "shorts_error_decode"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openVideoTrimOrPicker(
            String uriStr, String slot,
            long startMs, long endMs, int fps, float zoom, float panX, float panY,
            CapsuleVideoTrimDialog.Callback cb) {
        if (uriStr != null && !uriStr.trim().isEmpty()) {
            try {
                Uri u = Uri.parse(uriStr);
                CapsuleVideoProcessor.VideoProbe probe = CapsuleVideoProcessor.probeVideo(this, u);
                if (probe.valid) {
                    CapsuleVideoTrimDialog.showForUri(
                            this, u, slot, startMs, endMs, fps, zoom, panX, panY, mScanExecutor, cb);
                    return;
                }
            } catch (Throwable ignored) {}
            Toast.makeText(this, I18n.get(this, "shorts_source_missing"), Toast.LENGTH_SHORT).show();
        }
        launchVideoPicker(slot, startMs, endMs, fps, zoom, panX, panY, cb);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_CAPSULE_IMAGE && resultCode == RESULT_OK
                && data != null && data.getData() != null && mPendingPickCallbacks != null) {
            final Uri uri = data.getData();
            final String slot = mPendingPickSlot != null ? mPendingPickSlot : CapsuleImageProcessor.slotForGlobal();
            final CapsuleImagePanelHelper.HostCallbacks cb = mPendingPickCallbacks;
            CapsuleCropDialog.showForUri(
                    this, uri, slot,
                    cb.getStyle(), cb.getBlurPercent(), cb.getDuotonePreset(),
                    cb.getWallPrimary(), cb.getWallAccent(),
                    mScanExecutor,
                    new CapsuleCropDialog.Callback() {
                        @Override
                        public void onBaked(CapsuleImageProcessor.BakeResult result) {
                            cb.onBaked(result);
                        }
                    });
        } else if (requestCode == REQ_PICK_CAPSULE_VIDEO && resultCode == RESULT_OK
                && data != null && data.getData() != null && mPendingVideoCallback != null) {
            final Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {}
            final String slot = mPendingVideoSlot != null
                    ? mPendingVideoSlot : CapsuleImageProcessor.slotForGlobalShort();
            final CapsuleVideoTrimDialog.Callback cb = mPendingVideoCallback;
            mLastPickedVideoUri = uri.toString();
            CapsuleVideoTrimDialog.showForUri(
                    this, uri, slot,
                    mPendingVideoStartMs, mPendingVideoEndMs, mPendingVideoFps,
                    mPendingVideoZoom, mPendingVideoPanX, mPendingVideoPanY,
                    mScanExecutor,
                    new CapsuleVideoTrimDialog.Callback() {
                        @Override
                        public void onBaked(CapsuleVideoProcessor.ShortBakeResult result) {
                            if (result != null) {
                                if (CapsuleImageProcessor.slotForGlobalShort().equals(slot)) {
                                    mConfig.shortSourceUri = uri.toString();
                                }
                                cb.onBaked(result);
                            }
                        }
                    });
        }
    }

    private void cacheBakedBitmapInUi(String slot, long rev, Bitmap bmp) {
        if (slot == null || rev <= 0L || bmp == null) return;
        String prefix = slot + "@";
        Iterator<String> it = mUiImageBitmaps.keySet().iterator();
        while (it.hasNext()) {
            if (it.next().startsWith(prefix)) it.remove();
        }
        mUiImageBitmaps.put(prefix + rev, bmp);
    }

    private Bitmap resolveBakedBitmapForUi(final String slot, final long rev, final Runnable onLoaded) {
        if (slot == null || rev <= 0L) return null;
        final String key = slot + "@" + rev;
        Bitmap cached = mUiImageBitmaps.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        if (mUiImageLoadsInFlight.contains(key)) {
            return null;
        }
        mUiImageLoadsInFlight.add(key);
        mScanExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap loaded = CapsuleImageProcessor.loadBakedBitmap(MainActivity.this, slot);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        mUiImageLoadsInFlight.remove(key);
                        if (loaded != null) {
                            cacheBakedBitmapInUi(slot, rev, loaded);
                            if (onLoaded != null) onLoaded.run();
                        }
                    }
                });
            }
        });
        return null;
    }

    private void invalidateUiAnimatedSlot(String slot) {
        if (slot == null) return;
        String prefix = slot + "@";
        Iterator<String> it = mUiAnimDrawables.keySet().iterator();
        while (it.hasNext()) {
            String k = it.next();
            if (k.startsWith(prefix)) {
                AnimatedImageDrawable d = mUiAnimDrawables.get(k);
                if (Build.VERSION.SDK_INT >= 28 && d != null) {
                    try {
                        if (d.isRunning()) d.stop();
                        d.setCallback(null);
                    } catch (Throwable ignored) {}
                }
                it.remove();
            }
        }
    }

    private AnimatedImageDrawable resolveAnimatedDrawableForUi(
            final String slot, final long rev, final Runnable onLoaded) {
        if (Build.VERSION.SDK_INT < 28 || slot == null || rev <= 0L) return null;
        final String key = slot + "@" + rev;
        AnimatedImageDrawable cached = mUiAnimDrawables.get(key);
        if (cached != null) return cached;
        if (mUiAnimLoadsInFlight.contains(key)) return null;
        mUiAnimLoadsInFlight.add(key);
        mScanExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final AnimatedImageDrawable loaded = CapsuleImageProcessor.decodeAnimatedDrawableFromFile(
                        CapsuleImageProcessor.getAnimatedImageFile(MainActivity.this, slot));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        mUiAnimLoadsInFlight.remove(key);
                        if (loaded != null) {
                            invalidateUiAnimatedSlot(slot);
                            mUiAnimDrawables.put(key, loaded);
                            if (onLoaded != null) onLoaded.run();
                        }
                    }
                });
            }
        });
        return null;
    }

    private int activeWallpaperPrimary() {
        return mWallpaperPalette != null ? mWallpaperPalette.primaryColor : mConfig.cachedWallpaperPrimary;
    }

    private int activeWallpaperAccent() {
        return mWallpaperPalette != null ? mWallpaperPalette.monetAccentColor : mConfig.cachedWallpaperAccent;
    }

    private CapsuleImagePanelHelper.HostCallbacks createGlobalImageCallbacks() {
        return new CapsuleImagePanelHelper.HostCallbacks() {
            @Override public int getStyle() { return mConfig.imageStyle; }
            @Override public void setStyle(int style) {
                mConfig.imageStyle = ConfigManager.clampImageStyle(style);
                refreshEntireUi(true);
            }
            @Override public int getBlurPercent() { return mConfig.imageBlurPercent; }
            @Override public void setBlurPercent(int blurPercent) { mConfig.imageBlurPercent = ConfigManager.clampImageBlurPercent(blurPercent); }
            @Override public int getScrimPercent() { return mConfig.imageScrimPercent; }
            @Override public void setScrimPercent(int scrimPercent) { mConfig.imageScrimPercent = ConfigManager.clampImageScrimPercent(scrimPercent); }
            @Override public int getScrimMode() { return mConfig.imageScrimMode; }
            @Override public void setScrimMode(int scrimMode) { mConfig.imageScrimMode = ConfigManager.clampScrimMode(scrimMode); }
            @Override public int getDuotonePreset() { return mConfig.imageDuotonePreset; }
            @Override public void setDuotonePreset(int preset) {
                mConfig.imageDuotonePreset = ConfigManager.clampDuotonePreset(preset);
                refreshEntireUi(true);
            }
            @Override public long getImageRev() { return mConfig.imageRev; }
            @Override public boolean isAnimated() { return mConfig.imageAnimated; }
            @Override public boolean isAnimPrebaked() { return mConfig.imageAnimPrebaked; }
            @Override public float getCropZoom() { return mConfig.imageCropZoom; }
            @Override public float getCropPanX() { return mConfig.imageCropPanX; }
            @Override public float getCropPanY() { return mConfig.imageCropPanY; }
            @Override public int getWallPrimary() { return activeWallpaperPrimary(); }
            @Override public int getWallAccent() { return activeWallpaperAccent(); }
            @Override
            public void onBaked(CapsuleImageProcessor.BakeResult result) {
                if (result == null) return;
                String gSlot = CapsuleImageProcessor.slotForGlobal();
                mConfig.colorMode = ConfigManager.MODE_IMAGE;
                mConfig.imageDomColor = result.dominantColor;
                mConfig.imageLuma = result.avgLuma;
                mConfig.imageRev = result.revision;
                mConfig.imageAnimated = result.animated;
                mConfig.imageAnimPrebaked = result.animPrebaked;
                mConfig.imageCropZoom = result.cropZoom;
                mConfig.imageCropPanX = result.cropPanX;
                mConfig.imageCropPanY = result.cropPanY;
                if (result.animated && !result.animPrebaked) {
                    mConfig.imageStyle = ConfigManager.normalizeAnimatedStyle(mConfig.imageStyle);
                }
                invalidateUiAnimatedSlot(gSlot);
                cacheBakedBitmapInUi(gSlot, result.revision, result.bitmap);
                refreshEntireUi(true);
            }
            @Override
            public void onScrimChanged(boolean liveOnly) {
                if (liveOnly) refreshPreviewOnly();
                else refreshEntireUi(true);
            }
            @Override
            public void onRequestPickPhoto() {
                launchImagePicker(CapsuleImageProcessor.slotForGlobal(), this);
            }
        };
    }

    private void populateGlobalTab() {
        boolean twoCol = (mLayoutSpec != null && mLayoutSpec.useTwoColumnGlobal);
        if (mGlobalCol != null) mGlobalCol.removeAllViews();
        if (mExpandedGlobalLeftCol != null) mExpandedGlobalLeftCol.removeAllViews();
        if (mExpandedGlobalRightCol != null) mExpandedGlobalRightCol.removeAllViews();
        ensureNeonBorderPanel();

        if (!twoCol) {
            if (mGlobalScreen != null) {
                mGlobalScreen.setTitle(I18n.get(this, "app_title"));
                populateGlobalToolbarActions(mGlobalScreen.getToolbarEndContainer());
            }
            if (mGlobalCol != null) {
                View masterCard = buildMasterSwitchCard();
                WinterThemeManager.applyFrostToFirstIsland(masterCard, dp(26));
                mGlobalCol.addView(masterCard);
                mLsposedInactiveBanner = buildLsposedInactiveBanner();
                mGlobalCol.addView(mLsposedInactiveBanner);
                mGlobalCol.addView(buildCompatibilityCard());
                mGlobalCol.addView(buildLivePreviewCard());
                mGlobalCol.addView(buildColorSelectionCard());
                mGlobalCol.addView(buildStyleAndOpacityCard());
                mGlobalCol.addView(mNeonBorderPanel.buildCard());
            }
        } else {
            if (mGlobalScreen != null && mGlobalScreen.getToolbarEndContainer() != null) {
                mGlobalScreen.getToolbarEndContainer().removeAllViews();
            }
            if (mExpandedGlobalLeftCol != null && mExpandedGlobalRightCol != null) {
                mExpandedGlobalLeftCol.addView(buildExpandedGlobalHeader());
                View masterCard = buildMasterSwitchCard();
                WinterThemeManager.applyFrostToFirstIsland(masterCard, dp(26));
                mExpandedGlobalLeftCol.addView(masterCard);
                mLsposedInactiveBanner = buildLsposedInactiveBanner();
                mExpandedGlobalLeftCol.addView(mLsposedInactiveBanner);
                mExpandedGlobalLeftCol.addView(buildCompatibilityCard());
                mExpandedGlobalLeftCol.addView(buildLivePreviewCard());

                View colorCard = buildColorSelectionCard();
                WinterThemeManager.applyFrostToFirstIsland(colorCard, dp(26));
                mExpandedGlobalRightCol.addView(colorCard);
                mExpandedGlobalRightCol.addView(buildStyleAndOpacityCard());
                mExpandedGlobalRightCol.addView(mNeonBorderPanel.buildCard());
            }
        }
        updateCompatibilityUi();
        syncMasterLockUiState();
    }

    private void ensureNeonBorderPanel() {
        if (mNeonBorderPanel != null) return;
        mNeonBorderPanel = new NeonBorderPanelHelper(this, new NeonBorderPanelHelper.HostCallbacks() {
            @Override
            public ConfigManager.Config getConfig() {
                return mConfig;
            }

            @Override
            public void onLivePreviewChanged() {
                refreshPreviewOnly();
            }

            @Override
            public void onCommitChanged() {
                refreshEntireUi(true);
            }

            @Override
            public void pickColor(String title, int initialColor, final NeonBorderPanelHelper.ColorPickedCallback callback) {
                showCustomColorPickerDialog(title, initialColor, 100, false, new OnColorAndOpacityPickedListener() {
                    @Override
                    public void onColorAndOpacityPicked(int color, int opacity) {
                        if (callback != null) {
                            callback.onColorPicked(color);
                        }
                    }
                });
            }
        });
    }

    private View buildExpandedGlobalHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(4), 0, dp(4), dp(14));

        TextView titleTv = new TextView(this);
        titleTv.setText(I18n.get(this, "app_title"));
        titleTv.setTextColor(mTheme.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(titleTv);

        HorizontalScrollView actionsScroll = new HorizontalScrollView(this);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        actionsScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = dp(8);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);
        populateGlobalToolbarActions(actionsRow);
        actionsScroll.addView(actionsRow);
        header.addView(actionsScroll, scrollLp);
        return header;
    }

    private void openLsposedCompatibleUrl() {
        try {
            Intent browserIntent = new Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(LSPOSED_COMPATIBLE_URL));
            startActivity(browserIntent);
        } catch (Throwable ignored) {}
    }

    private View buildLsposedInactiveBanner() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(roundRect(
                mTheme.warningPillBg,
                dp(26),
                1,
                mTheme.isDark ? 0x55FFD54F : 0x3392400E));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        TextView title = new TextView(this);
        title.setText(I18n.get(this, "lsposed_banner_title"));
        title.setTextColor(mTheme.warningPillText);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(title);

        TextView body = new TextView(this);
        body.setText(I18n.get(this, "lsposed_banner_body"));
        body.setTextColor(mTheme.textSecondary);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        body.setLineSpacing(dp(2), 1f);
        body.setPadding(0, dp(4), 0, dp(10));
        card.addView(body);

        TextView cta = buildDiagRowButton(
                I18n.get(this, "lsposed_banner_btn"),
                0xFFFFFFFF,
                0xFF1477FF,
                0xFF3E91FF,
                0x33FFFFFF);
        cta.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLsposedCompatibleUrl();
            }
        });
        card.addView(cta, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));

        boolean inactive = (NowBarApp.getService() == null && !NowBarApp.isAwaitingInitialServiceBind());
        card.setVisibility(inactive ? View.VISIBLE : View.GONE);
        return card;
    }

    private View buildCompatibilityCard() {
        LinearLayout card = createSectionCard();
        card.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        mCompatTitleText = new TextView(this);
        mCompatTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        mCompatTitleText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        mCompatTitleText.setTextColor(mTheme.textPrimary);
        textCol.addView(mCompatTitleText);

        mCompatDetailText = new TextView(this);
        mCompatDetailText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        mCompatDetailText.setTextColor(mTheme.textSecondary);
        mCompatDetailText.setPadding(0, dp(2), 0, 0);
        textCol.addView(mCompatDetailText);

        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView diagBtn = new TextView(this);
        diagBtn.setText(I18n.get(this, "export_diag_btn"));
        diagBtn.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
        diagBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        diagBtn.setTypeface(Typeface.DEFAULT_BOLD);
        diagBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        diagBtn.setBackground(roundRect(mTheme.accentBlueSoftBg, dp(16), 1,
                mTheme.isDark ? 0x55448AFF : 0x330381FE));
        diagBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiagnosticsDialog();
            }
        });
        row.addView(diagBtn);

        card.addView(row);
        return card;
    }

    private void ensureAodHooksCached(final boolean forceRescan) {
        mScanExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    PackageInfo pi = AodScanner.resolveTargetPackageInfo(MainActivity.this);
                    HookMap cached = HookMap.loadFromApp(MainActivity.this);
                    if (!forceRescan && cached != null && pi != null
                            && cached.matchesTarget(
                                    pi.packageName, pi.getLongVersionCode(), pi.lastUpdateTime)) {
                        mCachedHookMap = cached;
                        mLastScanError = null;
                        mScanningAod = false;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                updateCompatibilityUi();
                            }
                        });
                        return;
                    }
                } catch (Throwable ignored) {}

                mScanningAod = true;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        updateCompatibilityUi();
                    }
                });

                AodScanner.ScanResult res = AodScanner.scanInstalledAod(MainActivity.this);
                if (res.map != null) {
                    HookMap.saveFromApp(MainActivity.this, res.map);
                    mCachedHookMap = res.map;
                }
                mLastScanError = res.error;
                mScanningAod = false;

                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        updateCompatibilityUi();
                    }
                });
            }
        });
    }

    private void updateCompatibilityUi() {
        if (mCompatTitleText == null || mCompatDetailText == null) return;
        if (mScanningAod) {
            mCompatTitleText.setText(I18n.get(this, "aod_compat_scanning"));
            mCompatTitleText.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
            mCompatDetailText.setText("DexKit");
            return;
        }
        if (mLastScanError != null) {
            mCompatTitleText.setText(I18n.get(this, "aod_compat_error"));
            mCompatTitleText.setTextColor(mTheme.dangerPillText);
            mCompatDetailText.setText(mLastScanError);
            return;
        }
        HookMap map = mCachedHookMap != null ? mCachedHookMap : HookMap.loadFromApp(this);
        if (map == null) {
            mCompatTitleText.setText(I18n.get(this, "aod_compat_scanning"));
            mCompatTitleText.setTextColor(mTheme.textSecondary);
            mCompatDetailText.setText("-");
            return;
        }
        int resolved = map.countResolvedSlots();
        int total = map.totalSlotCount();
        if (map.hasCoreHooks()) {
            mCompatTitleText.setText(I18n.get(this, "aod_compat_ok"));
            mCompatTitleText.setTextColor(mTheme.successPillText);
        } else {
            mCompatTitleText.setText(I18n.get(this, "aod_compat_partial"));
            mCompatTitleText.setTextColor(mTheme.warningPillText);
        }
        String targetPrefix = AodScanner.CLOCKPACK_PKG.equals(map.targetPkg) ? "ClockPack " : "";
        mCompatDetailText.setText(targetPrefix + map.aodVersionName + " (" + map.aodVersionCode + ") · " + resolved + "/" + total);
    }

    private void showDiagnosticsDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(mTheme.elevatedSurface, dp(28), 1, mTheme.elevatedStroke));
        card.setPadding(dp(20), dp(20), dp(20), dp(14));

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(12);

        TextView titleView = new TextView(this);
        titleView.setText(I18n.get(this, "diag_dialog_title"));
        titleView.setTextColor(mTheme.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        headerRow.addView(titleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final String report = buildDiagnosticReport();
        final TextView body = new TextView(this);
        body.setText(report);
        body.setTextColor(mTheme.codeViewerText);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        body.setTypeface(Typeface.MONOSPACE);
        body.setPadding(dp(12), dp(10), dp(12), dp(10));
        body.setTextIsSelectable(true);

        if (NowBarApp.canHotReload()) {
            final TextView hotReloadBtn = new TextView(this);
            hotReloadBtn.setText(I18n.get(this, "hot_reload_btn"));
            hotReloadBtn.setTextColor(mTheme.successPillText);
            hotReloadBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            hotReloadBtn.setTypeface(Typeface.DEFAULT_BOLD);
            hotReloadBtn.setMaxLines(1);
            hotReloadBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
            hotReloadBtn.setBackground(roundRect(mTheme.successPillBg, dp(16), 1,
                    mTheme.isDark ? 0x5500E676 : 0x33137333));
            hotReloadBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hotReloadBtn.setEnabled(false);
                    hotReloadBtn.setAlpha(0.55f);
                    NowBarApp.hotReloadRunningTargets(new XposedService.HotReloadCallback() {
                        @Override
                        public void onHotReloadResult(final HookedTarget target, final HotReloadResult result) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    hotReloadBtn.setEnabled(true);
                                    hotReloadBtn.setAlpha(1.0f);
                                    boolean ok = result != null && result.status() == HotReloadResult.Status.SUCCEEDED;
                                    String msg;
                                    if (ok) {
                                        msg = I18n.get(MainActivity.this, "hot_reload_ok");
                                    } else {
                                        String detail = result != null
                                                ? result.status() + (result.message() != null ? " (" + result.message() + ")" : "")
                                                : "null";
                                        msg = I18n.get(MainActivity.this, "hot_reload_failed") + detail;
                                    }
                                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                                    body.setText(buildDiagnosticReport());
                                    updateStatusBadge();
                                }
                            });
                        }
                    });
                }
            });
            LinearLayout.LayoutParams hrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hrLp.leftMargin = dp(8);
            headerRow.addView(hotReloadBtn, hrLp);
        }
        card.addView(headerRow, hdrLp);

        OneUiWindowLayoutSpec diagWinSpec = OneUiWindowLayoutSpec.fromContext(this);
        int diagWinHeightPx = dp(diagWinSpec.windowHeightDp);
        final int maxBodyHeightPx = Math.max(
                dp(150),
                Math.min(dp(380), Math.round(diagWinHeightPx * 0.48f)));
        ScrollView sc = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxBodyHeightPx, MeasureSpec.AT_MOST));
            }
        };
        sc.setBackground(roundRect(mTheme.codeViewerBg, dp(16), 1, mTheme.cardStroke));
        sc.setClipToOutline(true);
        sc.addView(body);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.bottomMargin = dp(14);
        card.addView(sc, scLp);

        HorizontalScrollView actionsScroll = new HorizontalScrollView(this);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        actionsScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        actionsScroll.setFillViewport(true);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        int diagSecText = mTheme.isDark ? 0xFFC6CAD6 : mTheme.textPrimary;
        int diagSecBg = mTheme.isDark ? 0xFF26262C : mTheme.secondarySurface;
        int diagSecStroke = mTheme.isDark ? 0xFF34343B : mTheme.secondaryStroke;
        TextView rescanBtn = buildDiagRowButton(
                I18n.get(this, "rescan_btn"), diagSecText, diagSecBg, diagSecStroke, mTheme.rippleColor);
        rescanBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                ensureAodHooksCached(true);
            }
        });
        actionsRow.addView(rescanBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));

        TextView copyBtn = buildDiagRowButton(
                I18n.get(this, "copy_btn"), diagSecText, diagSecBg, diagSecStroke, mTheme.rippleColor);
        copyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("NowBarColor Diagnostics", body.getText()));
                    Toast.makeText(MainActivity.this, I18n.get(MainActivity.this, "diag_copied_toast"),
                            Toast.LENGTH_SHORT).show();
                }
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        copyLp.leftMargin = dp(6);
        actionsRow.addView(copyBtn, copyLp);

        TextView cancelBtn = buildDiagRowButton(
                I18n.get(this, "cancel"), diagSecText, diagSecBg, diagSecStroke, mTheme.rippleColor);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        cancelLp.leftMargin = dp(6);
        actionsRow.addView(cancelBtn, cancelLp);

        TextView sendBtn = buildDiagRowButton(
                I18n.get(this, "diag_send_btn"), 0xFFFFFFFF, 0xFF1477FF, 0xFF3E91FF, 0x33FFFFFF);
        sendBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CharSequence cs = body.getText();
                String currentReport = cs != null ? cs.toString() : "";
                if (!DiagnosticsReportSanitizer.isValidDiagnosticsReport(currentReport)) {
                    Toast.makeText(MainActivity.this, I18n.get(MainActivity.this, "diag_send_invalid"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (activeSendConsentDialog != null && activeSendConsentDialog.isShowing()) {
                    return;
                }
                if (DiagnosticsUploader.isInFlight()) {
                    Toast.makeText(MainActivity.this, I18n.get(MainActivity.this, "diag_send_sending"),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                int cooldownSec = DiagnosticsUploader.getCooldownRemainingSeconds(MainActivity.this);
                if (cooldownSec > 0) {
                    Toast.makeText(
                            MainActivity.this,
                            String.format(java.util.Locale.getDefault(),
                                    I18n.get(MainActivity.this, "diag_send_cooldown"),
                                    DiagnosticsUploader.formatCooldownRemaining(cooldownSec)),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean moduleActive = NowBarApp.getService() != null || isModuleActiveInLsposed();
                HookMap currentMap = mCachedHookMap != null ? mCachedHookMap : HookMap.loadFromApp(MainActivity.this);
                int missingSlots = (mLastScanError != null || currentMap == null)
                        ? 1
                        : Math.max(0, currentMap.totalSlotCount() - currentMap.countResolvedSlots());
                int oneUiInt = DiagnosticsReportSanitizer.resolveOneUiVersionInt(
                        readSystemProperty("ro.build.version.oneui"), readSemPlatformInt());
                if (DiagnosticsReportSanitizer.shouldBlockInactiveDiagnosticsUpload(moduleActive, missingSlots, oneUiInt)) {
                    showLsposedInactiveUploadBlockedDialog();
                    return;
                }
                showSendDiagnosticsConsentDialog(currentReport);
            }
        });
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(
                0, dp(40), 1f);
        sendLp.leftMargin = dp(6);
        actionsRow.addView(sendBtn, sendLp);

        actionsScroll.addView(actionsRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(actionsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(12), dp(12), dp(12), dp(12));
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(wrapper);
        dialog.show();
        if (win != null) {
            win.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(this, 0),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            OneUiThemePalette.applyDialogSystemBarAppearance(win, mTheme);
        }
    }

    private TextView buildDiagRowButton(
            String text, int textColor, int fillColor, int strokeColor, int rippleColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(10), 0, dp(10), 0);
        GradientDrawable bg = roundRect(fillColor, dp(20), 1, strokeColor);
        tv.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                bg,
                roundRect(0xFFFFFFFF, dp(20), 0, 0)));
        return tv;
    }

    private void showLsposedInactiveUploadBlockedDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(mTheme.elevatedSurface, dp(28), 1, mTheme.elevatedStroke));
        card.setPadding(dp(22), dp(22), dp(22), dp(14));

        TextView titleView = new TextView(this);
        titleView.setText(I18n.get(this, "diag_send_inactive_title"));
        titleView.setTextColor(mTheme.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setPadding(0, 0, 0, dp(10));
        card.addView(titleView);

        TextView bodyView = new TextView(this);
        bodyView.setText(I18n.get(this, "diag_send_inactive_body"));
        bodyView.setTextColor(mTheme.textSecondary);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        bodyView.setLineSpacing(dp(2), 1f);
        bodyView.setPadding(0, 0, 0, dp(16));
        card.addView(bodyView);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        int diagSecText = mTheme.isDark ? 0xFFC6CAD6 : mTheme.textPrimary;
        int diagSecBg = mTheme.isDark ? 0xFF26262C : mTheme.secondarySurface;
        int diagSecStroke = mTheme.isDark ? 0xFF34343B : mTheme.secondaryStroke;
        TextView cancelBtn = buildDiagRowButton(
                I18n.get(this, "cancel"),
                diagSecText,
                diagSecBg,
                diagSecStroke,
                mTheme.rippleColor);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        actionsRow.addView(cancelBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));

        TextView openBtn = buildDiagRowButton(
                I18n.get(this, "lsposed_banner_btn"),
                0xFFFFFFFF,
                0xFF1477FF,
                0xFF3E91FF,
                0x33FFFFFF);
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                openLsposedCompatibleUrl();
            }
        });
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                0, dp(40), 1f);
        openLp.leftMargin = dp(8);
        actionsRow.addView(openBtn, openLp);

        card.addView(actionsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(wrapper);
        dialog.show();
        if (win != null) {
            win.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(this, 0),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            OneUiThemePalette.applyDialogSystemBarAppearance(win, mTheme);
        }
    }

    private void showSendDiagnosticsConsentDialog(final String rawReport) {
        final Dialog consentDialog = new Dialog(this);
        consentDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = consentDialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(mTheme.elevatedSurface, dp(28), 1, mTheme.elevatedStroke));
        card.setPadding(dp(22), dp(22), dp(22), dp(14));

        ScrollView bodyScroll = new ScrollView(this);
        bodyScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout bodyCol = new LinearLayout(this);
        bodyCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(I18n.get(this, "diag_send_dialog_title"));
        titleView.setTextColor(mTheme.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dp(10);
        bodyCol.addView(titleView, titleLp);

        TextView privacyTv = new TextView(this);
        privacyTv.setText(I18n.get(this, "diag_send_privacy_body"));
        privacyTv.setTextColor(mTheme.isDark ? 0xFFC6CAD6 : mTheme.textSecondary);
        privacyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        privacyTv.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams privLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        privLp.bottomMargin = dp(12);
        bodyCol.addView(privacyTv, privLp);

        final EditText noteInput = new EditText(this);
        noteInput.setHint(I18n.get(this, "diag_send_note_hint"));
        noteInput.setHintTextColor(mTheme.textTertiary);
        noteInput.setTextColor(mTheme.textPrimary);
        noteInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        noteInput.setMinLines(2);
        noteInput.setMaxLines(4);
        noteInput.setGravity(Gravity.TOP | Gravity.START);
        noteInput.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(DiagnosticsReportSanitizer.MAX_NOTE_CHARS)
        });
        noteInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        noteInput.setBackground(roundRect(mTheme.inputBg, dp(14), 1, mTheme.inputStroke));
        bodyCol.addView(noteInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView counterTv = new TextView(this);
        counterTv.setText("0 / " + DiagnosticsReportSanitizer.MAX_NOTE_CHARS);
        counterTv.setTextColor(mTheme.textTertiary);
        counterTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        counterTv.setGravity(Gravity.END);
        counterTv.setPadding(0, dp(4), dp(4), dp(10));
        noteInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                int len = (s != null) ? s.length() : 0;
                counterTv.setText(len + " / " + DiagnosticsReportSanitizer.MAX_NOTE_CHARS);
            }
        });
        bodyCol.addView(counterTv);

        bodyScroll.addView(bodyCol);
        card.addView(bodyScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        final TextView cancelBtn = new TextView(this);
        cancelBtn.setText(I18n.get(this, "cancel"));
        cancelBtn.setTextColor(mTheme.isDark ? 0xFFC6CAD6 : mTheme.textSecondary);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        cancelBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setMinimumHeight(dp(42));
        cancelBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(mTheme.rippleColor),
                null,
                roundRect(0xFFFFFFFF, dp(21), 0, 0)));
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                consentDialog.dismiss();
            }
        });
        actionsRow.addView(cancelBtn, new LinearLayout.LayoutParams(0, dp(42), 1f));

        final TextView confirmBtn = buildDiagRowButton(
                I18n.get(this, "diag_send_confirm"),
                0xFFFFFFFF,
                0xFF1477FF,
                0xFF3E91FF,
                0x33FFFFFF);
        confirmBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        LinearLayout.LayoutParams confLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        confLp.leftMargin = dp(8);

        confirmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!confirmBtn.isEnabled() || DiagnosticsUploader.isInFlight()) {
                    return;
                }
                confirmBtn.setEnabled(false);
                cancelBtn.setEnabled(false);
                noteInput.setEnabled(false);
                confirmBtn.setAlpha(0.65f);
                confirmBtn.setText(I18n.get(MainActivity.this, "diag_send_sending"));
                consentDialog.setCancelable(false);

                String rawNote = noteInput.getText() != null ? noteInput.getText().toString() : "";
                DiagnosticsUploader.upload(
                        MainActivity.this,
                        rawReport,
                        rawNote,
                        new DiagnosticsUploader.Callback() {
                            @Override
                            public void onComplete(DiagnosticsUploader.UploadResult result) {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                if (result != null && result.status == DiagnosticsUploader.Status.SUCCESS) {
                                    Toast.makeText(
                                            MainActivity.this,
                                            I18n.get(MainActivity.this, "diag_send_success"),
                                            Toast.LENGTH_SHORT).show();
                                    consentDialog.dismiss();
                                    return;
                                }

                                consentDialog.setCancelable(true);
                                confirmBtn.setEnabled(true);
                                cancelBtn.setEnabled(true);
                                noteInput.setEnabled(true);
                                confirmBtn.setAlpha(1f);
                                confirmBtn.setText(I18n.get(MainActivity.this, "diag_send_confirm"));

                                DiagnosticsUploader.Status st = (result != null)
                                        ? result.status
                                        : DiagnosticsUploader.Status.NETWORK_ERROR;
                                String msg;
                                switch (st) {
                                    case COOLDOWN:
                                        msg = String.format(
                                                java.util.Locale.getDefault(),
                                                I18n.get(MainActivity.this, "diag_send_cooldown"),
                                                DiagnosticsUploader.formatCooldownRemaining(
                                                        Math.max(1L, result.remainingCooldownSeconds)));
                                        break;
                                    case RATE_LIMITED:
                                        msg = I18n.get(MainActivity.this, "diag_send_rate_limited");
                                        break;
                                    case INVALID_REPORT:
                                        msg = I18n.get(MainActivity.this, "diag_send_invalid");
                                        break;
                                    case NOT_CONFIGURED:
                                        msg = I18n.get(MainActivity.this, "diag_send_not_configured");
                                        break;
                                    case NETWORK_ERROR:
                                    default:
                                        msg = I18n.get(MainActivity.this, "diag_send_network_error");
                                        break;
                                }
                                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        });
            }
        });
        actionsRow.addView(confirmBtn, confLp);

        card.addView(actionsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        consentDialog.setContentView(wrapper);
        activeSendConsentDialog = consentDialog;
        consentDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                if (activeSendConsentDialog == consentDialog) {
                    activeSendConsentDialog = null;
                }
            }
        });
        consentDialog.show();
        if (win != null) {
            win.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(this, 0),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            OneUiThemePalette.applyDialogSystemBarAppearance(win, mTheme);
        }
    }

    private String buildDiagnosticReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== NowBarColor Diagnostics ===\n");
        try {
            PackageInfo selfPi = getPackageManager().getPackageInfo(getPackageName(), 0);
            sb.append("App: ").append(selfPi.versionName)
                    .append(" (").append(selfPi.getLongVersionCode()).append(")\n");
        } catch (Throwable ignored) {}
        sb.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("One UI: ").append(resolveOneUiVersionSummary()).append('\n');
        sb.append("Build: ").append(DiagnosticsTelemetryHelper.formatDeviceBuildInfo(
                Build.DISPLAY,
                readSystemProperty("ro.build.PDA"),
                Build.VERSION.SECURITY_PATCH,
                readSemPlatformInt())).append('\n');
        sb.append("Module Active (API 102): ").append(isModuleActiveInLsposed()).append('\n');

        XposedService service = NowBarApp.getService();
        if (service != null) {
            try {
                sb.append("Framework: ").append(service.getFrameworkName())
                        .append(' ').append(service.getFrameworkVersion())
                        .append(" (code=").append(service.getFrameworkVersionCode())
                        .append(", api=").append(service.getApiVersion())
                        .append(", props=0x").append(Long.toHexString(service.getFrameworkProperties()))
                        .append(")\n");
                sb.append("RemotePrefs Supported: ").append(NowBarApp.isRemoteSupported(service)).append('\n');
                sb.append("Scope: ").append(NowBarApp.getFrameworkScopeSafe()).append('\n');
                if (!NowBarApp.hasRequiredScopes()) {
                    sb.append("Warning: ").append(I18n.get(this, "scope_missing_warn")).append('\n');
                }
                List<HookedTarget> targets = service.getRunningTargets();
                if (targets != null && !targets.isEmpty()) {
                    sb.append("Running Targets:\n");
                    for (HookedTarget target : targets) {
                        if (target == null) continue;
                        sb.append("  - ").append(target.getProcessName())
                                .append(" (pid=").append(target.getPid())
                                .append(", state=").append(target.getState())
                                .append(", ver=").append(target.getLoadedVersionCode())
                                .append(")\n");
                    }
                } else {
                    sb.append("Running Targets: <none>\n");
                }
            } catch (Throwable t) {
                sb.append("XposedService Error: ").append(t.getClass().getSimpleName()).append('\n');
            }
        } else {
            sb.append("XposedService: <not bound>\n");
        }

        PackageInfo primaryTarget = AodScanner.resolveTargetPackageInfo(this);
        if (primaryTarget != null) {
            sb.append("AOD_Service: ")
                    .append(primaryTarget.versionName)
                    .append(" (").append(primaryTarget.getLongVersionCode()).append(')');
            if (AodScanner.CLOCKPACK_PKG.equals(primaryTarget.packageName)) {
                sb.append(" [ClockPack]");
            }
            sb.append('\n');
        } else {
            sb.append(describePkg("AOD_Service", AodScanner.AOD_PKG));
        }
        sb.append(describePkg("SystemUI", "com.android.systemui"));
        sb.append('\n');

        try {
            ConfigManager.Config appCfg = mConfig != null ? mConfig : ConfigManager.loadFromAppPrefs(this);
            sb.append("App Config:\n");
            for (String line : DiagnosticsTelemetryHelper.formatConfigSummary(appCfg).split("\n")) {
                sb.append("  ").append(line).append('\n');
            }
            sb.append('\n');
        } catch (Throwable ignored) {}

        HookMap map = mCachedHookMap != null ? mCachedHookMap : HookMap.loadFromApp(this);
        if (map != null) {
            sb.append(map.formatDiagnosticsLines());
        } else {
            sb.append("HookMap: <none> (error=").append(mLastScanError).append(")\n");
        }

        String treeDump = readSysUiDiagnosticsDump();
        if (!treeDump.isEmpty()) {
            sb.append('\n').append(treeDump);
        } else {
            sb.append("\n=== SystemUI Runtime Status ===\n<No SystemUI report received yet>\n");
            sb.append("\n=== Live NowBar View Tree ===\n<No lockscreen card captured yet>");
        }
        return sb.toString();
    }

    private String resolveOneUiVersionSummary() {
        String cached = mCachedOneUiVersion;
        if (cached != null) {
            return cached;
        }
        String rawProp = readSystemProperty("ro.build.version.oneui");
        if (rawProp.isEmpty()) {
            rawProp = readGetProp("ro.build.version.oneui");
        }
        int semInt = readSemPlatformInt();

        String summary = DiagnosticsReportSanitizer.formatOneUiVersionSummary(rawProp, semInt);
        mCachedOneUiVersion = summary;
        return summary;
    }

    private static int readSemPlatformInt() {
        try {
            java.lang.reflect.Field f = Build.VERSION.class.getDeclaredField("SEM_PLATFORM_INT");
            return f.getInt(null);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static String readSystemProperty(String key) {
        try {
            Class<?> spClass = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method getMethod = spClass.getMethod("get", String.class, String.class);
            Object val = getMethod.invoke(null, key, "");
            return (val instanceof String) ? ((String) val).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String readGetProp(String key) {
        Process proc = null;
        try {
            proc = new ProcessBuilder("getprop", key).redirectErrorStream(true).start();
            try (java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(proc.getInputStream()))) {
                String line = br.readLine();
                proc.waitFor(250, java.util.concurrent.TimeUnit.MILLISECONDS);
                return line != null ? line.trim() : "";
            }
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (proc != null) {
                proc.destroyForcibly();
            }
        }
    }

    private String describePkg(String label, String pkg) {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(pkg, 0);
            return label + ": " + pi.versionName + " (" + pi.getLongVersionCode() + ")\n";
        } catch (Throwable t) {
            return label + ": <unavailable: " + t.getClass().getSimpleName() + ">\n";
        }
    }

    private String readSysUiDiagnosticsDump() {
        if (!NowBarApp.isUserUnlocked(this)) return "";
        try {
            return getSharedPreferences(HookMap.PREF_NAME, Context.MODE_PRIVATE)
                    .getString("sysui_diag_dump", "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private void populateIndividualsTab() {
        boolean listDetail = (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail);
        if (mIndividualsCol != null) mIndividualsCol.removeAllViews();
        if (mExpandedCatalogLeftCol != null) mExpandedCatalogLeftCol.removeAllViews();

        if (!listDetail) {
            if (mIndividualsScreen != null) {
                mIndividualsScreen.setTitle(I18n.get(this, "sec_catalog_title"));
            }
            if (mIndividualsCol != null) {
                View catalogCard = buildCategoriesCatalogCard();
                WinterThemeManager.applyFrostToFirstIsland(catalogCard, dp(26));
                mIndividualsCol.addView(catalogCard);
            }
        } else if (mExpandedCatalogLeftCol != null) {
            TextView catTitle = new TextView(this);
            catTitle.setText(I18n.get(this, "sec_catalog_title"));
            catTitle.setTextColor(mTheme.textPrimary);
            catTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            catTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            catTitle.setMaxLines(2);
            catTitle.setEllipsize(TextUtils.TruncateAt.END);
            catTitle.setPadding(dp(4), 0, dp(4), dp(12));
            mExpandedCatalogLeftCol.addView(catTitle);

            View catalogCard = buildCategoriesCatalogCard();
            WinterThemeManager.applyFrostToFirstIsland(catalogCard, dp(26));
            mExpandedCatalogLeftCol.addView(catalogCard);

            selectCatalogCategoryInPane(mSelectedCatalogCategoryId);
        }
        syncMasterLockUiState();
    }

    private void selectCatalogCategoryInPane(String categoryId) {
        ConfigManager.CategoryMeta meta = findCategoryMeta(categoryId);
        if (meta == null) return;
        mSelectedCatalogCategoryId = meta.id;
        updateCatalogSelectionVisuals();
        if (mExpandedDetailTitleTv != null) {
            mExpandedDetailTitleTv.setText(meta.getTitle(this));
        }
        stopActiveDetailPreview();
        mLyricsPanel = null;
        if (!ConfigManager.CAT_MEDIA.equals(meta.id)) {
            mMediaDetailTab = 0;
        }
        if (mExpandedDetailBody != null) {
            populateCategoryDetailEditor(
                    mExpandedDetailBody, meta, mConfig.getCategory(meta.id), false);
            if (mExpandedCatalogRightScroll != null) {
                mExpandedCatalogRightScroll.scrollTo(0, 0);
            }
            if (ConfigManager.CAT_MEDIA.equals(meta.id) && mMediaDetailTab == 1) {
                switchMediaDetailSection(1, false);
            }
            updatePreviewAnimationState();
        }
    }

    private View getActiveTabView(int tabIndex) {
        boolean isIndividuals = (tabIndex == TAB_INDIVIDUALS);
        if (isIndividuals) {
            return (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail)
                    ? mExpandedCatalogView
                    : mIndividualsScreen;
        }
        return (mLayoutSpec != null && mLayoutSpec.useTwoColumnGlobal)
                ? mExpandedGlobalView
                : mGlobalScreen;
    }

    private void switchToTab(int tabIndex, boolean animate) {
        if (mIgnoredAppsController != null && mIgnoredAppsController.isOpen()) {
            mIgnoredAppsController.close(false);
        }
        if (mOpenCategoryId != null) {
            closeCategoryDetailScreen(false);
        }
        final int nextTab = (tabIndex == TAB_INDIVIDUALS) ? TAB_INDIVIDUALS : TAB_GLOBAL;
        boolean changed = (mCurrentTab != nextTab);
        mCurrentTab = nextTab;

        final View incoming = getActiveTabView(nextTab);
        final View outgoing = getActiveTabView(nextTab == TAB_INDIVIDUALS ? TAB_GLOBAL : TAB_INDIVIDUALS);

        if (mNavRail != null && mLayoutSpec != null && mLayoutSpec.useNavigationRail) {
            mNavRail.setSelectedTab(nextTab, animate && changed);
        }
        if (mFloatingBar != null && (mLayoutSpec == null || mLayoutSpec.showBottomFloatingBar)) {
            mFloatingBar.setSelectedTab(nextTab, animate && changed);
        }

        View[] allTabScreens = new View[]{
                mGlobalScreen, mIndividualsScreen, mExpandedGlobalView, mExpandedCatalogView
        };
        for (int i = 0; i < allTabScreens.length; i++) {
            View v = allTabScreens[i];
            if (v != null && v != incoming && v != outgoing) {
                v.animate().cancel();
                v.setVisibility(View.GONE);
                v.setAlpha(1f);
                v.setTranslationX(0f);
            }
        }

        updatePreviewAnimationState();

        if (incoming == null || outgoing == null) return;

        incoming.animate().setListener(null);
        outgoing.animate().setListener(null);
        incoming.animate().cancel();
        outgoing.animate().cancel();

        if (!animate || !changed) {
            incoming.setVisibility(View.VISIBLE);
            incoming.setAlpha(1f);
            incoming.setTranslationX(0f);
            outgoing.setVisibility(View.GONE);
            outgoing.setAlpha(1f);
            outgoing.setTranslationX(0f);
            return;
        }

        final float shift = dp(14) * (nextTab == TAB_INDIVIDUALS ? 1f : -1f);

        outgoing.setVisibility(View.VISIBLE);
        outgoing.animate()
                .alpha(0f)
                .translationX(-shift * 0.5f)
                .setDuration(150L)
                .setInterpolator(TAB_SWITCH_EASING)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (mCurrentTab == nextTab) {
                            outgoing.setVisibility(View.GONE);
                            outgoing.setAlpha(1f);
                            outgoing.setTranslationX(0f);
                        }
                    }
                })
                .start();

        incoming.setVisibility(View.VISIBLE);
        incoming.setAlpha(0f);
        incoming.setTranslationX(shift);
        incoming.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(220L)
                .setInterpolator(TAB_SWITCH_EASING)
                .setListener(null)
                .start();
    }

    private void updatePreviewAnimationState() {
        if (mCurrentTab == TAB_GLOBAL) {
            if (mPreviewMediaCapsule != null) {
                mPreviewMediaCapsule.startWaveAnimation();
            }
            if (mActiveDetailPreview != null) {
                mActiveDetailPreview.stopWaveAnimation();
            }
        } else {
            if (mPreviewMediaCapsule != null) {
                mPreviewMediaCapsule.stopWaveAnimation();
            }
            boolean detailActive = (mOpenCategoryId != null)
                    || (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail);
            if (mActiveDetailPreview != null && detailActive) {
                mActiveDetailPreview.startWaveAnimation();
            } else if (mActiveDetailPreview != null) {
                mActiveDetailPreview.stopWaveAnimation();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePreviewAnimationState();
        ensureAodHooksCached(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final WallpaperColorHelper.PaletteResult fresh =
                        WallpaperColorHelper.extractLockWallpaperPalette(MainActivity.this, true);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        mWallpaperPalette = fresh;
                        updateCachedWallpaperInConfig();
                        refreshEntireUi(false);
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mPreviewMediaCapsule != null) {
            mPreviewMediaCapsule.stopWaveAnimation();
        }
        if (mActiveDetailPreview != null) {
            mActiveDetailPreview.stopWaveAnimation();
        }
    }

    private void updateCachedWallpaperInConfig() {
        if (mWallpaperPalette == null || mConfig == null) return;
        mConfig.cachedWallpaperPrimary = mWallpaperPalette.primaryColor;
        mConfig.cachedWallpaperSecondary = mWallpaperPalette.secondaryColor;
        mConfig.cachedWallpaperAccent = mWallpaperPalette.monetAccentColor;
        mConfig.cachedWallpaperBottom = mWallpaperPalette.bottomAreaColor;
    }

    private int resolveWallpaperBottomColor() {
        if (mWallpaperPalette != null && mWallpaperPalette.bottomAreaColor != 0) {
            return mWallpaperPalette.bottomAreaColor | 0xFF000000;
        }
        if (mConfig != null && mConfig.cachedWallpaperBottom != 0) {
            return mConfig.cachedWallpaperBottom | 0xFF000000;
        }
        return 0xFF1565C0;
    }

    private void setupThemedWindow() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
    }

    private void syncSystemBarAppearance() {
        final Window win = getWindow();
        if (win == null || mTheme == null) return;
        OneUiThemePalette.applySystemBarAppearance(win, mTheme);
        View decor = win.getDecorView();
        if (decor != null) {
            decor.post(new Runnable() {
                @Override
                public void run() {
                    if (mTheme != null) {
                        OneUiThemePalette.applySystemBarAppearance(win, mTheme);
                    }
                }
            });
        }
    }

    private void populateGlobalToolbarActions(LinearLayout container) {
        if (container == null) return;
        container.removeAllViews();

        TextView langBtn = new TextView(this);
        String curPref = I18n.getLanguage(this);
        String langDisplay;
        if (I18n.LANG_AUTO.equals(curPref)) {
            langDisplay = "Auto (" + I18n.getEffectiveLanguage(this).toUpperCase(Locale.ROOT) + ")";
        } else {
            langDisplay = curPref.toUpperCase(Locale.ROOT);
        }
        langBtn.setText(langDisplay);
        langBtn.setTextColor(mTheme.textPrimary);
        langBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        langBtn.setTypeface(Typeface.DEFAULT_BOLD);
        langBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        langBtn.setBackground(roundRect(mTheme.toolbarPillBg, dp(18), 1, mTheme.toolbarPillStroke));
        LinearLayout.LayoutParams langLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        langLp.rightMargin = dp(6);
        langBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLanguageSelectionDialog();
            }
        });
        container.addView(langBtn, langLp);

        mStatusBadge = new TextView(this);
        mStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        mStatusBadge.setTypeface(Typeface.DEFAULT_BOLD);
        mStatusBadge.setPadding(dp(12), dp(6), dp(12), dp(6));
        container.addView(mStatusBadge);

        int rebootSize = dp(32);
        mRebootBtn = new FrameLayout(this);
        mRebootBtn.setBackground(roundRect(mTheme.toolbarPillBg, dp(16), 1, mTheme.toolbarPillStroke));
        GradientDrawable rebootMask = new GradientDrawable();
        rebootMask.setShape(GradientDrawable.OVAL);
        rebootMask.setColor(0xFFFFFFFF);
        mRebootBtn.setForeground(new RippleDrawable(
                ColorStateList.valueOf(mTheme.rippleColor), null, rebootMask));
        mRebootBtn.setClipToOutline(true);
        mRebootBtn.setFocusable(true);
        mRebootBtn.setContentDescription(I18n.get(this, "reboot_sysui_cd"));

        mRebootBtnIcon = new ImageView(this);
        int rebootIconId = getResources().getIdentifier(
                "ic_action_reboot", "drawable", getPackageName());
        if (rebootIconId == 0) {
            rebootIconId = getResources().getIdentifier(
                    "ic_action_reboot", "drawable", ProcessRestartGuard.MODULE_PACKAGE);
        }
        if (rebootIconId != 0) {
            mRebootBtnIcon.setImageResource(rebootIconId);
        }
        mRebootBtnIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mRebootBtnIcon.setColorFilter(new PorterDuffColorFilter(mTheme.iconTint, PorterDuff.Mode.SRC_IN));
        FrameLayout.LayoutParams rIconLp = new FrameLayout.LayoutParams(
                dp(17), dp(17), Gravity.CENTER);
        mRebootBtn.addView(mRebootBtnIcon, rIconLp);

        mRebootBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRebootButtonClicked();
            }
        });
        LinearLayout.LayoutParams rebootLp = new LinearLayout.LayoutParams(rebootSize, rebootSize);
        rebootLp.leftMargin = dp(6);
        container.addView(mRebootBtn, rebootLp);

        mUpdateBtn = new FrameLayout(this);
        mUpdateBtn.setBackground(roundRect(mTheme.accentBlueSoftBg, dp(16), 1, mTheme.accentBlue));
        GradientDrawable updateMask = new GradientDrawable();
        updateMask.setShape(GradientDrawable.OVAL);
        updateMask.setColor(0xFFFFFFFF);
        mUpdateBtn.setForeground(new RippleDrawable(
                ColorStateList.valueOf(mTheme.rippleColor), null, updateMask));
        mUpdateBtn.setClipToOutline(true);
        mUpdateBtn.setFocusable(true);
        mUpdateBtn.setContentDescription(I18n.get(this, "update_btn_cd"));

        mUpdateBtnIcon = new ImageView(this);
        int updateIconId = getResources().getIdentifier(
                "ic_action_update", "drawable", getPackageName());
        if (updateIconId == 0) {
            updateIconId = getResources().getIdentifier(
                    "ic_action_update", "drawable", ProcessRestartGuard.MODULE_PACKAGE);
        }
        if (updateIconId != 0) {
            mUpdateBtnIcon.setImageResource(updateIconId);
        }
        mUpdateBtnIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mUpdateBtnIcon.setColorFilter(new PorterDuffColorFilter(
                mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue, PorterDuff.Mode.SRC_IN));
        FrameLayout.LayoutParams uIconLp = new FrameLayout.LayoutParams(
                dp(17), dp(17), Gravity.CENTER);
        mUpdateBtn.addView(mUpdateBtnIcon, uIconLp);
        mUpdateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mAvailableUpdate != null) {
                    showUpdateAvailableDialog(mAvailableUpdate);
                }
            }
        });
        LinearLayout.LayoutParams updateLp = new LinearLayout.LayoutParams(rebootSize, rebootSize);
        updateLp.leftMargin = dp(6);
        container.addView(mUpdateBtn, updateLp);
        updateUpdateButtonVisibility();

        updateStatusBadge();
    }

    private void updateUpdateButtonVisibility() {
        if (mUpdateBtn == null) return;
        mUpdateBtn.setVisibility(mAvailableUpdate != null ? View.VISIBLE : View.GONE);
    }

    private void showUpdateAvailableDialog(final AppUpdateChecker.UpdateInfo info) {
        if (info == null || isFinishing() || isDestroyed()) return;
        String currentVer = "3.2.0";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                currentVer = pi.versionName.trim();
            }
        } catch (Throwable ignored) {}

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(mTheme.elevatedSurface, dp(28), 1, mTheme.elevatedStroke));
        card.setPadding(dp(24), dp(22), dp(24), dp(14));

        TextView titleView = new TextView(this);
        titleView.setText(I18n.get(this, "update_dialog_title"));
        titleView.setTextColor(mTheme.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dp(10);
        card.addView(titleView, titleLp);

        TextView msgView = new TextView(this);
        msgView.setText(String.format(
                Locale.US,
                I18n.get(this, "update_dialog_msg"),
                "v" + info.versionName,
                "v" + currentVer));
        msgView.setTextColor(mTheme.isDark ? 0xFFC6CAD6 : mTheme.textSecondary);
        msgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        msgView.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msgLp.bottomMargin = dp(18);
        card.addView(msgView, msgLp);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText(I18n.get(this, "cancel"));
        cancelBtn.setTextColor(mTheme.isDark ? 0xFFC6CAD6 : mTheme.textSecondary);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        cancelBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setMinimumHeight(dp(44));
        cancelBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(mTheme.rippleColor),
                null,
                roundRect(0xFFFFFFFF, dp(22), 0, 0)));
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        actionsRow.addView(cancelBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View divider = new View(this);
        divider.setBackgroundColor(mTheme.divider);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), dp(20));
        divLp.leftMargin = dp(6);
        divLp.rightMargin = dp(6);
        actionsRow.addView(divider, divLp);

        TextView confirmBtn = new TextView(this);
        confirmBtn.setText(I18n.get(this, "update_dialog_confirm"));
        confirmBtn.setTextColor(0xFF3E91FF);
        confirmBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        confirmBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        confirmBtn.setGravity(Gravity.CENTER);
        confirmBtn.setMinimumHeight(dp(44));
        confirmBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x333E91FF),
                null,
                roundRect(0xFFFFFFFF, dp(22), 0, 0)));
        confirmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                try {
                    Intent browserIntent = new Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse(info.htmlUrl));
                    startActivity(browserIntent);
                } catch (Throwable ignored) {}
            }
        });
        actionsRow.addView(confirmBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(actionsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(wrapper);

        if (win != null) {
            win.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(this, 420),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
        if (win != null) {
            OneUiThemePalette.applyDialogSystemBarAppearance(win, mTheme);
        }
    }

    private void updateRebootButtonState() {
        if (mRebootBtn == null) return;
        boolean ready = isModuleActiveInLsposed() && !mRebootCooldownActive;
        mRebootBtn.setAlpha(ready ? 1f : 0.45f);
        mRebootBtn.setEnabled(!mRebootCooldownActive);
        mRebootBtn.setClickable(true);
    }

    private int getRemainingSystemUiCooldownSeconds() {
        long hookInitMs = 0L;
        try {
            hookInitMs = android.provider.Settings.System.getLong(
                    getContentResolver(),
                    ProcessRestartGuard.SETTING_SYSUI_HOOK_INIT_MS,
                    0L);
        } catch (Throwable ignored) {
            return 0;
        }
        return ProcessRestartGuard.computeRemainingCooldownSeconds(
                hookInitMs, android.os.SystemClock.elapsedRealtime());
    }

    private void showSystemUiCooldownToast(int remainingSeconds) {
        Toast.makeText(
                this,
                String.format(
                        java.util.Locale.US,
                        I18n.get(this, "reboot_sysui_cooldown_toast"),
                        Math.max(1, remainingSeconds)),
                Toast.LENGTH_LONG).show();
    }

    private void onRebootButtonClicked() {
        if (!isModuleActiveInLsposed()) {
            Toast.makeText(
                    this,
                    I18n.get(this, "reboot_sysui_inactive_toast"),
                    Toast.LENGTH_LONG).show();
            return;
        }
        int remainingCooldown = getRemainingSystemUiCooldownSeconds();
        if (remainingCooldown > 0) {
            showSystemUiCooldownToast(remainingCooldown);
            return;
        }
        if (mRebootCooldownActive) {
            return;
        }
        showRestartSystemUiDialog();
    }

    private void showRestartSystemUiDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(mTheme.elevatedSurface, dp(28), 1, mTheme.elevatedStroke));
        card.setPadding(dp(24), dp(22), dp(24), dp(14));

        TextView titleView = new TextView(this);
        titleView.setText(I18n.get(this, "reboot_sysui_dialog_title"));
        titleView.setTextColor(mTheme.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dp(10);
        card.addView(titleView, titleLp);

        TextView msgView = new TextView(this);
        msgView.setText(I18n.get(this, "reboot_sysui_dialog_msg"));
        msgView.setTextColor(mTheme.isDark ? 0xFFC6CAD6 : mTheme.textSecondary);
        msgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        msgView.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msgLp.bottomMargin = dp(18);
        card.addView(msgView, msgLp);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText(I18n.get(this, "cancel"));
        cancelBtn.setTextColor(mTheme.isDark ? 0xFFC6CAD6 : mTheme.textSecondary);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        cancelBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setMinimumHeight(dp(44));
        cancelBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(mTheme.rippleColor),
                null,
                roundRect(0xFFFFFFFF, dp(22), 0, 0)));
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        actionsRow.addView(cancelBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View divider = new View(this);
        divider.setBackgroundColor(mTheme.divider);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), dp(20));
        divLp.leftMargin = dp(6);
        divLp.rightMargin = dp(6);
        actionsRow.addView(divider, divLp);

        TextView confirmBtn = new TextView(this);
        confirmBtn.setText(I18n.get(this, "reboot_sysui_confirm"));
        confirmBtn.setTextColor(0xFF3E91FF);
        confirmBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        confirmBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        confirmBtn.setGravity(Gravity.CENTER);
        confirmBtn.setMinimumHeight(dp(44));
        confirmBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x333E91FF),
                null,
                roundRect(0xFFFFFFFF, dp(22), 0, 0)));
        confirmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (!isModuleActiveInLsposed()) {
                    Toast.makeText(
                            MainActivity.this,
                            I18n.get(MainActivity.this, "reboot_sysui_inactive_toast"),
                            Toast.LENGTH_LONG).show();
                    return;
                }
                int remainingCooldown = getRemainingSystemUiCooldownSeconds();
                if (remainingCooldown > 0) {
                    showSystemUiCooldownToast(remainingCooldown);
                    return;
                }
                dispatchAuthenticatedProcessRestarts();
            }
        });
        actionsRow.addView(confirmBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(actionsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(wrapper);

        if (win != null) {
            win.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(this, 420),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
        if (win != null) {
            OneUiThemePalette.applyDialogSystemBarAppearance(win, mTheme);
        }
    }

    private void dispatchAuthenticatedProcessRestarts() {
        mRebootCooldownActive = true;
        updateRebootButtonState();
        if (mRebootCooldownResetRunnable != null) {
            mUiHandler.removeCallbacks(mRebootCooldownResetRunnable);
        }
        mRebootCooldownResetRunnable = new Runnable() {
            @Override
            public void run() {
                mRebootCooldownActive = false;
                updateRebootButtonState();
            }
        };
        mUiHandler.postDelayed(mRebootCooldownResetRunnable, ProcessRestartGuard.BUTTON_COOLDOWN_MS);

        final Context appCtx = getApplicationContext();
        final String modulePkg = appCtx.getPackageName();
        Intent tokenIntent = new Intent(ProcessRestartGuard.ACTION_AUTH_TOKEN);
        tokenIntent.setPackage(modulePkg);
        final PendingIntent callerToken = PendingIntent.getBroadcast(
                appCtx,
                0,
                tokenIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        PackageInfo aodTarget = AodScanner.resolveTargetPackageInfo(appCtx);
        String targetAodPkg = (aodTarget != null
                && ProcessRestartGuard.isAodOrClockPackPackage(aodTarget.packageName))
                ? aodTarget.packageName
                : ProcessRestartGuard.PKG_AOD_SERVICE;
        sendAuthenticatedRestartBroadcast(appCtx, targetAodPkg, callerToken);

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                sendAuthenticatedRestartBroadcast(appCtx, ProcessRestartGuard.PKG_SYSTEMUI, callerToken);
            }
        }, ProcessRestartGuard.SYSTEMUI_DELAY_MS);

        Toast.makeText(
                this,
                I18n.get(this, "reboot_sysui_sent_toast"),
                Toast.LENGTH_SHORT).show();
    }

    private static void sendAuthenticatedRestartBroadcast(
            Context appCtx, String targetPackage, PendingIntent callerToken) {
        if (appCtx == null || targetPackage == null || callerToken == null) return;
        try {
            Intent intent = new Intent(ProcessRestartGuard.ACTION_RESTART_PROCESS);
            intent.setPackage(targetPackage);
            intent.putExtra(ProcessRestartGuard.EXTRA_TARGET_PACKAGE, targetPackage);
            intent.putExtra(ProcessRestartGuard.EXTRA_CALLER_TOKEN, callerToken);
            intent.putExtra(ProcessRestartGuard.EXTRA_SENT_ELAPSED_MS, SystemClock.elapsedRealtime());
            appCtx.sendBroadcast(intent);
        } catch (Throwable ignored) {}
    }

    private void updateStatusBadge() {
        if (mStatusBadge == null) return;
        mUiHandler.removeCallbacks(mBindGraceTimeoutRunnable);
        String effLang = I18n.getEffectiveLanguage(this);
        XposedService service = NowBarApp.getService();
        String badgeText;
        int textColor;
        int bgColor;
        int strokeColor;
        if (service != null) {
            mStatusBadge.setVisibility(View.VISIBLE);
            String fw = "API 102";
            try {
                String name = service.getFrameworkName();
                if (name != null && !name.isEmpty()) fw = name;
            } catch (Throwable ignored) {}
            if (NowBarApp.hasRequiredScopes()) {
                badgeText = "es".equals(effLang) ? "● " + fw + " Activo"
                        : ("pt".equals(effLang) ? "● " + fw + " Ativo" : "● " + fw + " Active");
                textColor = mTheme.successPillText;
                bgColor = mTheme.successPillBg;
                strokeColor = mTheme.isDark ? 0x5500E676 : 0x33137333;
            } else {
                badgeText = "es".equals(effLang) ? "● " + fw + " (Sin alcance)"
                        : ("pt".equals(effLang) ? "● " + fw + " (Sem escopo)" : "● " + fw + " (No Scope)");
                textColor = mTheme.warningPillText;
                bgColor = mTheme.warningPillBg;
                strokeColor = mTheme.isDark ? 0x55FFD54F : 0x3392400E;
            }
        } else if (NowBarApp.isAwaitingInitialServiceBind()) {
            mStatusBadge.setVisibility(View.INVISIBLE);
            if (mLsposedInactiveBanner != null) {
                mLsposedInactiveBanner.setVisibility(View.GONE);
            }
            mUiHandler.postDelayed(mBindGraceTimeoutRunnable, NowBarApp.getRemainingBindGraceMs() + 50L);
            updateRebootButtonState();
            return;
        } else {
            mStatusBadge.setVisibility(View.VISIBLE);
            badgeText = I18n.get(this, "lsposed_inactive_badge");
            textColor = mTheme.dangerPillText;
            bgColor = mTheme.dangerPillBg;
            strokeColor = mTheme.isDark ? 0x55FF5252 : 0x33B91C1C;
        }
        mStatusBadge.setText(badgeText);
        mStatusBadge.setTextColor(textColor);
        mStatusBadge.setBackground(roundRect(bgColor, dp(20), 1, strokeColor));
        if (mLsposedInactiveBanner != null) {
            boolean inactive = (service == null && !NowBarApp.isAwaitingInitialServiceBind());
            mLsposedInactiveBanner.setVisibility(inactive ? View.VISIBLE : View.GONE);
        }
        updateRebootButtonState();
    }

    private View buildLivePreviewCard() {
        LinearLayout card = createSectionCard();
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Simulated Lockscreen Wallpaper Backdrop
        mLockscreenStage = new CapsulePreviewStage(this, resolveWallpaperBottomColor());
        mLockscreenStage.setWillNotDraw(false);
        mLockscreenStage.setMaxCapsuleWidthPx(
                (mLayoutSpec != null && mLayoutSpec.capsulePreviewMaxWidthDp > 0)
                        ? dp(mLayoutSpec.capsulePreviewMaxWidthDp) : 0);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLockscreenStage.setMinimumHeight(dp(120));
        mLockscreenStage.setPadding(dp(14), dp(18), dp(14), dp(18));

        // Pixel-Perfect Samsung One UI 7 Media Capsule
        mPreviewMediaCapsule = new OneUIMediaCapsuleView(this);
        FrameLayout.LayoutParams capLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        mLockscreenStage.addView(mPreviewMediaCapsule, capLp);
        card.addView(mLockscreenStage, stageLp);

        return card;
    }

    private View buildMasterSwitchCard() {
        LinearLayout card = createSectionCard();
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        TextView t = new TextView(this);
        t.setText(I18n.get(this, "enable_title"));
        t.setTextColor(mTheme.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, 0, dp(12), 0);
        card.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final OneUISwitch masterSwitch = new OneUISwitch(this);
        masterSwitch.setChecked(mConfig.masterEnabled);
        masterSwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                mConfig.masterEnabled = isChecked;
                refreshEntireUi(true);
            }
        });
        card.addView(masterSwitch);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                masterSwitch.toggleFromUser();
            }
        });

        return card;
    }

    private View buildColorSelectionCard() {
        LockableCardLayout card = createLockableSectionCard();
        mGlobalColorCard = card;

        TextView secTitle = new TextView(this);
        secTitle.setText(I18n.get(this, "sec_color_mode"));
        secTitle.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        secTitle.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(secTitle);

        // Top 3+2 compact mode grid: [ Solid | Wallpaper | Gradient ] / [ Image | Shorts ]
        LinearLayout modeRow1 = new LinearLayout(this);
        modeRow1.setOrientation(LinearLayout.HORIZONTAL);
        modeRow1.setBaselineAligned(false);
        LinearLayout.LayoutParams modeRow1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modeRow1Lp.topMargin = dp(10);
        modeRow1Lp.bottomMargin = dp(6);

        LinearLayout modeRow2 = new LinearLayout(this);
        modeRow2.setOrientation(LinearLayout.HORIZONTAL);
        modeRow2.setBaselineAligned(false);
        LinearLayout.LayoutParams modeRow2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modeRow2Lp.bottomMargin = dp(14);

        boolean isCompact = isCompactScreen();
        float tabSp = isCompact ? 10.5f : 11.5f;

        mBtnFixedMode = new Button(this);
        mBtnFixedMode.setAllCaps(false);
        mBtnFixedMode.setText(I18n.get(this, "tab_solid"));
        mBtnFixedMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, tabSp);
        mBtnFixedMode.setMinimumHeight(dp(42));
        mBtnFixedMode.setPadding(dp(3), dp(6), dp(3), dp(6));
        mBtnFixedMode.setMaxLines(2);
        mBtnFixedMode.setEllipsize(TextUtils.TruncateAt.END);
        mBtnFixedMode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mConfig.colorMode = ConfigManager.MODE_FIXED_COLOR;
                refreshEntireUi(true);
            }
        });

        View spacer1 = new View(this);

        mBtnWallpaperMode = new Button(this);
        mBtnWallpaperMode.setAllCaps(false);
        mBtnWallpaperMode.setText(I18n.get(this, "tab_wallpaper"));
        mBtnWallpaperMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 10f : 11f);
        mBtnWallpaperMode.setMinimumHeight(dp(42));
        mBtnWallpaperMode.setPadding(dp(3), dp(6), dp(3), dp(6));
        mBtnWallpaperMode.setMaxLines(2);
        mBtnWallpaperMode.setEllipsize(TextUtils.TruncateAt.END);
        mBtnWallpaperMode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mConfig.colorMode = ConfigManager.MODE_LOCK_WALLPAPER;
                mWallpaperPalette = WallpaperColorHelper.extractLockWallpaperPalette(MainActivity.this, true);
                updateCachedWallpaperInConfig();
                refreshEntireUi(true);
            }
        });

        View spacer2 = new View(this);

        mBtnGradientMode = new Button(this);
        mBtnGradientMode.setAllCaps(false);
        mBtnGradientMode.setText(I18n.get(this, "tab_gradient"));
        mBtnGradientMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, tabSp);
        mBtnGradientMode.setMinimumHeight(dp(42));
        mBtnGradientMode.setPadding(dp(3), dp(6), dp(3), dp(6));
        mBtnGradientMode.setMaxLines(2);
        mBtnGradientMode.setEllipsize(TextUtils.TruncateAt.END);
        mBtnGradientMode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mConfig.colorMode = ConfigManager.MODE_GRADIENT;
                refreshEntireUi(true);
            }
        });

        View spacer3 = new View(this);

        mBtnImageMode = new Button(this);
        mBtnImageMode.setAllCaps(false);
        mBtnImageMode.setText(I18n.get(this, "tab_image"));
        mBtnImageMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, tabSp);
        mBtnImageMode.setMinimumHeight(dp(42));
        mBtnImageMode.setPadding(dp(3), dp(6), dp(3), dp(6));
        mBtnImageMode.setMaxLines(2);
        mBtnImageMode.setEllipsize(TextUtils.TruncateAt.END);
        mBtnImageMode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mConfig.colorMode = ConfigManager.MODE_IMAGE;
                refreshEntireUi(true);
            }
        });

        mBtnShortsMode = new Button(this);
        mBtnShortsMode.setAllCaps(false);
        mBtnShortsMode.setText(I18n.get(this, "tab_shorts"));
        mBtnShortsMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, tabSp);
        mBtnShortsMode.setMinimumHeight(dp(42));
        mBtnShortsMode.setPadding(dp(3), dp(6), dp(3), dp(6));
        mBtnShortsMode.setMaxLines(2);
        mBtnShortsMode.setEllipsize(TextUtils.TruncateAt.END);
        mBtnShortsMode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mConfig.colorMode = ConfigManager.MODE_SHORTS;
                refreshEntireUi(true);
            }
        });

        modeRow1.addView(mBtnFixedMode, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        modeRow1.addView(spacer1, new LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT));
        modeRow1.addView(mBtnWallpaperMode, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.1f));
        modeRow1.addView(spacer2, new LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT));
        modeRow1.addView(mBtnGradientMode, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        card.addView(modeRow1, modeRow1Lp);

        modeRow2.addView(mBtnImageMode, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        modeRow2.addView(spacer3, new LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT));
        modeRow2.addView(mBtnShortsMode, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        card.addView(modeRow2, modeRow2Lp);

        // Container A: Wide Fixed Color Palette Grid + Custom HSV/HEX Picker Button
        mFixedPaletteContainer = new LinearLayout(this);
        mFixedPaletteContainer.setOrientation(LinearLayout.VERTICAL);

        TextView palLabel = new TextView(this);
        palLabel.setText(I18n.get(this, "palette_label"));
        palLabel.setTextColor(mTheme.textSecondary);
        palLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        palLabel.setPadding(0, 0, 0, dp(10));
        mFixedPaletteContainer.addView(palLabel);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        mPaletteSwatchViews.clear();

        for (int i = 0; i < PRESET_PALETTE.length; i++) {
            final int presetColor = PRESET_PALETTE[i];
            FrameLayout swatchWrap = new FrameLayout(this);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.height = dp(46);
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.setMargins(dp(4), dp(4), dp(4), dp(4));
            swatchWrap.setLayoutParams(glp);

            final View circle = new View(this);
            swatchWrap.addView(circle, new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER));
            circle.setTag(presetColor);
            mPaletteSwatchViews.add(circle);

            swatchWrap.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mConfig.colorMode = ConfigManager.MODE_FIXED_COLOR;
                    mConfig.globalColor = presetColor;
                    refreshEntireUi(true);
                }
            });
            grid.addView(swatchWrap);
        }
        mFixedPaletteContainer.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button btnCustomHex = new Button(this);
        btnCustomHex.setAllCaps(false);
        btnCustomHex.setText(I18n.get(this, "picker_advanced"));
        btnCustomHex.setTextColor(mTheme.textPrimary);
        btnCustomHex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btnCustomHex.setBackground(roundRect(mTheme.secondarySurface, dp(14), 1, mTheme.secondaryStroke));
        LinearLayout.LayoutParams customLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        customLp.topMargin = dp(12);
        btnCustomHex.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCustomColorPickerDialog(
                        I18n.get(MainActivity.this, "dialog_global_color"),
                        mConfig.globalColor,
                        new OnColorPickedListener() {
                            @Override
                            public void onColorPicked(int color) {
                                mConfig.colorMode = ConfigManager.MODE_FIXED_COLOR;
                                mConfig.globalColor = color;
                                refreshEntireUi(true);
                            }
                        }
                );
            }
        });
        mFixedPaletteContainer.addView(btnCustomHex, customLp);
        card.addView(mFixedPaletteContainer);

        // Container B: Dynamic Lockscreen Wallpaper Color Selector
        mWallpaperModeContainer = new LinearLayout(this);
        mWallpaperModeContainer.setOrientation(LinearLayout.VERTICAL);

        TextView wallInfo = new TextView(this);
        wallInfo.setText(I18n.get(this, "wall_info"));
        wallInfo.setTextColor(mTheme.textSecondary);
        wallInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        wallInfo.setPadding(0, 0, 0, dp(10));
        mWallpaperModeContainer.addView(wallInfo);

        String[] variantTitles = new String[]{
                I18n.get(this, "wall_primary_title"),
                I18n.get(this, "wall_secondary_title"),
                I18n.get(this, "wall_monet_title"),
                I18n.get(this, "wall_bottom_title")
        };
        String[] variantSubs = new String[]{
                I18n.get(this, "wall_primary_desc"),
                I18n.get(this, "wall_secondary_desc"),
                I18n.get(this, "wall_monet_desc"),
                I18n.get(this, "wall_bottom_desc")
        };

        mWallpaperVariantCards.clear();
        for (int i = 0; i < 4; i++) {
            final int variantIndex = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            row.setLayoutParams(rlp);

            View colorPreviewDot = new View(this);
            colorPreviewDot.setTag("dot");
            row.addView(colorPreviewDot, new LinearLayout.LayoutParams(dp(34), dp(34)));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(12), 0, dp(8), 0);

            TextView vt = new TextView(this);
            vt.setText(variantTitles[i]);
            vt.setTextColor(mTheme.textPrimary);
            vt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            vt.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            col.addView(vt);

            TextView vs = new TextView(this);
            vs.setText(variantSubs[i]);
            vs.setTextColor(mTheme.textSecondary);
            vs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            col.addView(vs);

            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mConfig.colorMode = ConfigManager.MODE_LOCK_WALLPAPER;
                    mConfig.wallpaperVariant = variantIndex;
                    refreshEntireUi(true);
                }
            });

            mWallpaperVariantCards.add(row);
            mWallpaperModeContainer.addView(row);
        }

        Button btnRefreshWall = new Button(this);
        btnRefreshWall.setAllCaps(false);
        btnRefreshWall.setText(I18n.get(this, "wall_refresh_btn"));
        btnRefreshWall.setTextColor(mTheme.textPrimary);
        btnRefreshWall.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnRefreshWall.setBackground(roundRect(mTheme.secondarySurface, dp(14), 1, mTheme.secondaryStroke));
        btnRefreshWall.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mWallpaperPalette = WallpaperColorHelper.extractLockWallpaperPalette(MainActivity.this, true);
                updateCachedWallpaperInConfig();
                refreshEntireUi(true);
                Toast.makeText(MainActivity.this, I18n.get(MainActivity.this, "wall_updated_toast"), Toast.LENGTH_SHORT).show();
            }
        });
        mWallpaperModeContainer.addView(btnRefreshWall, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        card.addView(mWallpaperModeContainer);

        // Container C: Two-Stop Horizontal Linear Gradient Selector
        mGradientModeContainer = new LinearLayout(this);
        mGradientModeContainer.setOrientation(LinearLayout.VERTICAL);

        mGlobalGradInfoText = new TextView(this);
        mGlobalGradInfoText.setText(I18n.get(this, mConfig.gradientVertical ? "grad_info_vertical" : "grad_info"));
        mGlobalGradInfoText.setTextColor(mTheme.textSecondary);
        mGlobalGradInfoText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mGlobalGradInfoText.setPadding(0, 0, 0, dp(10));
        mGradientModeContainer.addView(mGlobalGradInfoText);

        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.bottomMargin = dp(12);
        mGlobalGradRow = buildGradientSubtabsRow(
                isCompact ? 11.5f : 12.5f,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        mGlobalGradEditingEnd = false;
                        refreshEntireUi(false);
                    }
                },
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        mConfig.colorMode = ConfigManager.MODE_GRADIENT;
                        mConfig.gradientVertical = !mConfig.gradientVertical;
                        mGlobalGradAnimatePending = true;
                        refreshEntireUi(true);
                    }
                },
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        mGlobalGradEditingEnd = true;
                        refreshEntireUi(false);
                    }
                });
        mGradientModeContainer.addView(mGlobalGradRow.row, stlp);

        // Gradient preset palette grid
        GridLayout gradGrid = new GridLayout(this);
        gradGrid.setColumnCount(6);
        mGradientPaletteSwatchViews.clear();

        for (int i = 0; i < PRESET_PALETTE.length; i++) {
            final int presetColor = PRESET_PALETTE[i];
            FrameLayout swatchWrap = new FrameLayout(this);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.height = dp(46);
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.setMargins(dp(4), dp(4), dp(4), dp(4));
            swatchWrap.setLayoutParams(glp);

            final View circle = new View(this);
            swatchWrap.addView(circle, new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER));
            circle.setTag(presetColor);
            mGradientPaletteSwatchViews.add(circle);

            swatchWrap.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mConfig.colorMode = ConfigManager.MODE_GRADIENT;
                    if (mGlobalGradEditingEnd) {
                        mConfig.gradientEndColor = presetColor;
                    } else {
                        mConfig.gradientStartColor = presetColor;
                    }
                    refreshEntireUi(true);
                }
            });
            gradGrid.addView(swatchWrap);
        }
        mGradientModeContainer.addView(gradGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button btnGradCustomHex = new Button(this);
        btnGradCustomHex.setAllCaps(false);
        btnGradCustomHex.setText(I18n.get(this, "picker_advanced"));
        btnGradCustomHex.setTextColor(mTheme.textPrimary);
        btnGradCustomHex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btnGradCustomHex.setBackground(roundRect(mTheme.secondarySurface, dp(14), 1, mTheme.secondaryStroke));
        LinearLayout.LayoutParams gradCustomLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        gradCustomLp.topMargin = dp(12);
        btnGradCustomHex.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String title = mGlobalGradEditingEnd ? I18n.get(MainActivity.this, "grad_color_end") : I18n.get(MainActivity.this, "grad_color_start");
                int curCol = mGlobalGradEditingEnd ? mConfig.gradientEndColor : mConfig.gradientStartColor;
                showCustomColorPickerDialog(
                        title,
                        curCol,
                        new OnColorPickedListener() {
                            @Override
                            public void onColorPicked(int color) {
                                mConfig.colorMode = ConfigManager.MODE_GRADIENT;
                                if (mGlobalGradEditingEnd) {
                                    mConfig.gradientEndColor = color;
                                } else {
                                    mConfig.gradientStartColor = color;
                                }
                                refreshEntireUi(true);
                            }
                        }
                );
            }
        });
        mGradientModeContainer.addView(btnGradCustomHex, gradCustomLp);
        card.addView(mGradientModeContainer);

        // Container D: Global Custom Photo & Artistic Styles
        mGlobalImagePanel = CapsuleImagePanelHelper.createController(
                this, CapsuleImageProcessor.slotForGlobal(), mScanExecutor, createGlobalImageCallbacks());
        mImageModeContainer = CapsuleImagePanelHelper.buildSelectorSection(this, mGlobalImagePanel);
        mImageModeContainer.setVisibility(View.GONE);
        card.addView(mImageModeContainer);

        // Container E: Global Shorts (MP4 -> Animated WebP)
        mGlobalShortsPanel = CapsuleShortsPanelHelper.buildPanel(
                this, mTheme, new CapsuleShortsPanelHelper.HostCallbacks() {
                    @Override public boolean hasShort() { return mConfig.shortRev > 0L; }
                    @Override public long getDurationMs() { return mConfig.shortDurationMs; }
                    @Override public int getFps() { return mConfig.shortFps; }
                    @Override public int getScrimPercent() { return mConfig.shortScrimPercent; }
                    @Override public void onPickVideoRequested() {
                        launchVideoPicker(
                                CapsuleImageProcessor.slotForGlobalShort(),
                                mConfig.shortStartMs, mConfig.shortEndMs, mConfig.shortFps,
                                mConfig.shortCropZoom, mConfig.shortCropPanX, mConfig.shortCropPanY,
                                new CapsuleVideoTrimDialog.Callback() {
                                    @Override
                                    public void onBaked(CapsuleVideoProcessor.ShortBakeResult result) {
                                        applyGlobalShortBakeResult(result);
                                    }
                                });
                    }
                    @Override public void onReeditVideoRequested() {
                        openVideoTrimOrPicker(
                                mConfig.shortSourceUri,
                                CapsuleImageProcessor.slotForGlobalShort(),
                                mConfig.shortStartMs, mConfig.shortEndMs, mConfig.shortFps,
                                mConfig.shortCropZoom, mConfig.shortCropPanX, mConfig.shortCropPanY,
                                new CapsuleVideoTrimDialog.Callback() {
                                    @Override
                                    public void onBaked(CapsuleVideoProcessor.ShortBakeResult result) {
                                        applyGlobalShortBakeResult(result);
                                    }
                                });
                    }
                    @Override public void onScrimChanged(int scrimPercent, boolean fromUser) {
                        mConfig.colorMode = ConfigManager.MODE_SHORTS;
                        mConfig.shortScrimPercent = ConfigManager.clampImageScrimPercent(scrimPercent);
                        if (fromUser) {
                            refreshPreviewOnly();
                        }
                    }
                    @Override public void onScrimStopTracking() {
                        refreshEntireUi(true);
                    }
                });
        mShortsModeContainer = mGlobalShortsPanel.root;
        mShortsModeContainer.setVisibility(View.GONE);
        card.addView(mShortsModeContainer);

        return card;
    }

    private void applyGlobalShortBakeResult(CapsuleVideoProcessor.ShortBakeResult result) {
        if (result == null) return;
        String slot = CapsuleImageProcessor.slotForGlobalShort();
        mConfig.colorMode = ConfigManager.MODE_SHORTS;
        mConfig.shortRev = result.revision;
        mConfig.shortDomColor = result.dominantColor;
        mConfig.shortLuma = result.avgLuma;
        mConfig.shortFps = result.actualFps;
        mConfig.shortDurationMs = result.durationMs;
        mConfig.shortStartMs = result.startMs;
        mConfig.shortEndMs = result.endMs;
        mConfig.shortCropZoom = result.cropZoom;
        mConfig.shortCropPanX = result.cropPanX;
        mConfig.shortCropPanY = result.cropPanY;
        invalidateUiAnimatedSlot(slot);
        cacheBakedBitmapInUi(slot, result.revision, result.frame0Bitmap);
        refreshEntireUi(true);
    }

    private View buildStyleAndOpacityCard() {
        LockableCardLayout card = createLockableSectionCard();
        mGlobalStyleCard = card;

        TextView secTitle = new TextView(this);
        mFinishCardTitle = secTitle;
        secTitle.setText(I18n.get(this, "sec_finish_opacity"));
        secTitle.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        secTitle.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(secTitle);

        mColorFinishControlsContainer = new LinearLayout(this);
        mColorFinishControlsContainer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout styleRow = new LinearLayout(this);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        styleRow.setBaselineAligned(false);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = dp(10);
        srlp.bottomMargin = dp(16);

        boolean isCompact = isCompactScreen();

        mBtnStyleSolid = new Button(this);
        mBtnStyleSolid.setAllCaps(false);
        mBtnStyleSolid.setText(I18n.get(this, "finish_solid_title"));
        mBtnStyleSolid.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 12f : 13f);
        mBtnStyleSolid.setMinimumHeight(dp(42));
        mBtnStyleSolid.setPadding(dp(6), dp(6), dp(6), dp(6));
        mBtnStyleSolid.setMaxLines(2);
        mBtnStyleSolid.setEllipsize(TextUtils.TruncateAt.END);
        mBtnStyleSolid.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mConfig.styleMode = ConfigManager.STYLE_SOLID;
                refreshEntireUi(true);
            }
        });

        View gap = new View(this);

        mBtnStyleBlur = new Button(this);
        mBtnStyleBlur.setAllCaps(false);
        mBtnStyleBlur.setText(I18n.get(this, "finish_blur_title"));
        mBtnStyleBlur.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 12f : 13f);
        mBtnStyleBlur.setMinimumHeight(dp(42));
        mBtnStyleBlur.setPadding(dp(6), dp(6), dp(6), dp(6));
        mBtnStyleBlur.setMaxLines(2);
        mBtnStyleBlur.setEllipsize(TextUtils.TruncateAt.END);
        mBtnStyleBlur.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mConfig.styleMode = ConfigManager.STYLE_BLUR;
                refreshEntireUi(true);
            }
        });

        styleRow.addView(mBtnStyleSolid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        styleRow.addView(gap, new LinearLayout.LayoutParams(dp(10), ViewGroup.LayoutParams.MATCH_PARENT));
        styleRow.addView(mBtnStyleBlur, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        mColorFinishControlsContainer.addView(styleRow, srlp);

        // Primary Opacity / Blur Intensity Header Row
        boolean initialBlur = (mConfig.styleMode == ConfigManager.STYLE_BLUR);
        LinearLayout opHeader = new LinearLayout(this);
        opHeader.setOrientation(LinearLayout.HORIZONTAL);
        opHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView opTitle = new TextView(this);
        mOpacityTitle = opTitle;
        opTitle.setText(I18n.get(this, initialBlur ? "tint_strength_title" : "opacity_title"));
        opTitle.setTextColor(mTheme.textPrimary);
        opTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        opHeader.addView(opTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mOpacityValueText = new TextView(this);
        mOpacityValueText.setText(formatPrimarySliderValue(initialBlur));
        mOpacityValueText.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
        mOpacityValueText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        mOpacityValueText.setTypeface(Typeface.DEFAULT_BOLD);
        opHeader.addView(mOpacityValueText);
        mColorFinishControlsContainer.addView(opHeader);

        mOpacitySeekBar = new SeekBar(this);
        mOpacitySeekBar.setMax(100);
        mOpacitySeekBar.setProgress(initialBlur ? mConfig.blurIntensity : mConfig.opacity);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(6);
        sbLp.bottomMargin = dp(8);
        mOpacitySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (mUpdatingSliders) return;
                boolean isBlurMode = (mConfig.styleMode == ConfigManager.STYLE_BLUR);
                if (isBlurMode) {
                    mConfig.blurIntensity = OneUiBlurSpec.clampBlurIntensity(progress);
                } else {
                    mConfig.opacity = progress;
                }
                mOpacityValueText.setText(formatPrimarySliderValue(isBlurMode));
                if (fromUser) {
                    refreshPreviewOnly();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                refreshEntireUi(true);
            }
        });
        mColorFinishControlsContainer.addView(mOpacitySeekBar, sbLp);

        // Compact Second Slider: Tint Opacity (25%..85%, default 60%) for Color Blur mode
        mBlurTintContainer = new LinearLayout(this);
        mBlurTintContainer.setOrientation(LinearLayout.VERTICAL);
        mBlurTintContainer.setVisibility(initialBlur ? View.VISIBLE : View.GONE);

        LinearLayout tintHeader = new LinearLayout(this);
        tintHeader.setOrientation(LinearLayout.HORIZONTAL);
        tintHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        thLp.topMargin = dp(2);

        TextView tintTitle = new TextView(this);
        tintTitle.setText(I18n.get(this, "blur_tint_opacity_title"));
        tintTitle.setTextColor(mTheme.textPrimary);
        tintTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tintHeader.addView(tintTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mBlurTintValueText = new TextView(this);
        int clampedTint = OneUiBlurSpec.clampTintOpacity(mConfig.blurTintOpacity);
        mBlurTintValueText.setText(clampedTint + "%");
        mBlurTintValueText.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
        mBlurTintValueText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        mBlurTintValueText.setTypeface(Typeface.DEFAULT_BOLD);
        tintHeader.addView(mBlurTintValueText);
        mBlurTintContainer.addView(tintHeader, thLp);

        mBlurTintSeekBar = new SeekBar(this);
        mBlurTintSeekBar.setMax(OneUiBlurSpec.MAX_TINT_OPACITY - OneUiBlurSpec.MIN_TINT_OPACITY);
        mBlurTintSeekBar.setProgress(clampedTint - OneUiBlurSpec.MIN_TINT_OPACITY);
        LinearLayout.LayoutParams tsbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsbLp.topMargin = dp(4);
        tsbLp.bottomMargin = dp(8);
        mBlurTintSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (mUpdatingSliders) return;
                int tintOp = OneUiBlurSpec.clampTintOpacity(OneUiBlurSpec.MIN_TINT_OPACITY + progress);
                mConfig.blurTintOpacity = tintOp;
                if (mBlurTintValueText != null) {
                    mBlurTintValueText.setText(tintOp + "%");
                }
                if (fromUser) {
                    refreshPreviewOnly();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                refreshEntireUi(true);
            }
        });
        mBlurTintContainer.addView(mBlurTintSeekBar, tsbLp);
        mColorFinishControlsContainer.addView(mBlurTintContainer);

        mFinishDescription = new TextView(this);
        mFinishDescription.setTextColor(mTheme.textSecondary);
        mFinishDescription.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        mFinishDescription.setText(I18n.get(this, initialBlur ? "finish_blur_desc" : "finish_solid_desc"));
        mColorFinishControlsContainer.addView(mFinishDescription);
        card.addView(mColorFinishControlsContainer);

        // Contextual Image Legibility & Glass Photo Blur controls (shown when MODE_IMAGE is selected)
        mImageFinishControlsContainer = CapsuleImagePanelHelper.buildLegibilitySection(
                this, mGlobalImagePanel, true);
        mImageFinishControlsContainer.setVisibility(View.GONE);
        card.addView(mImageFinishControlsContainer);

        View divider = new View(this);
        mFinishCardDivider = divider;
        divider.setBackgroundColor(mTheme.divider);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        divLp.topMargin = dp(14);
        divLp.bottomMargin = dp(12);
        card.addView(divider, divLp);

        LinearLayout aodRow = new LinearLayout(this);
        aodRow.setOrientation(LinearLayout.HORIZONTAL);
        aodRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout aodTextCol = new LinearLayout(this);
        aodTextCol.setOrientation(LinearLayout.VERTICAL);
        aodTextCol.setPadding(0, 0, dp(12), 0);

        TextView aodTitle = new TextView(this);
        aodTitle.setText(I18n.get(this, "hide_bg_aod_title"));
        aodTitle.setTextColor(mTheme.textPrimary);
        aodTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 13.5f : 14f);
        aodTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        aodTextCol.addView(aodTitle);

        TextView aodDesc = new TextView(this);
        aodDesc.setText(I18n.get(this, "hide_bg_aod_desc"));
        aodDesc.setTextColor(mTheme.textSecondary);
        aodDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        aodDesc.setPadding(0, dp(3), 0, 0);
        aodTextCol.addView(aodDesc);

        aodRow.addView(aodTextCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mHideBgAodSwitch = new OneUISwitch(this);
        mHideBgAodSwitch.setChecked(mConfig.hideBgOnAod);
        mHideBgAodSwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                mConfig.hideBgOnAod = isChecked;
                refreshEntireUi(true);
            }
        });
        aodRow.addView(mHideBgAodSwitch);

        aodRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mHideBgAodSwitch != null) {
                    mHideBgAodSwitch.toggleFromUser();
                }
            }
        });

        card.addView(aodRow);

        View timeoutDivider = new View(this);
        timeoutDivider.setBackgroundColor(mTheme.divider);
        LinearLayout.LayoutParams timeoutDivLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        timeoutDivLp.topMargin = dp(14);
        timeoutDivLp.bottomMargin = dp(12);
        card.addView(timeoutDivider, timeoutDivLp);

        LinearLayout timeoutRow = new LinearLayout(this);
        timeoutRow.setOrientation(LinearLayout.HORIZONTAL);
        timeoutRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout timeoutTextCol = new LinearLayout(this);
        timeoutTextCol.setOrientation(LinearLayout.VERTICAL);
        timeoutTextCol.setPadding(0, 0, dp(12), 0);

        TextView timeoutTitle = new TextView(this);
        timeoutTitle.setText(I18n.get(this, "extend_lockscreen_timeout_title"));
        timeoutTitle.setTextColor(mTheme.textPrimary);
        timeoutTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 13.5f : 14f);
        timeoutTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        timeoutTextCol.addView(timeoutTitle);

        TextView timeoutDesc = new TextView(this);
        timeoutDesc.setText(I18n.get(this, "extend_lockscreen_timeout_desc"));
        timeoutDesc.setTextColor(mTheme.textSecondary);
        timeoutDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        timeoutDesc.setPadding(0, dp(3), 0, 0);
        timeoutTextCol.addView(timeoutDesc);

        timeoutRow.addView(timeoutTextCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mExtendTimeoutSwitch = new OneUISwitch(this);
        mExtendTimeoutSwitch.setChecked(mConfig.extendLockscreenTimeout);
        mExtendTimeoutSwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                mConfig.extendLockscreenTimeout = isChecked;
                refreshEntireUi(true);
            }
        });
        timeoutRow.addView(mExtendTimeoutSwitch);

        timeoutRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mExtendTimeoutSwitch != null) {
                    mExtendTimeoutSwitch.toggleFromUser();
                }
            }
        });

        card.addView(timeoutRow);

        mExtendTimeoutSubContainer = new LinearLayout(this);
        mExtendTimeoutSubContainer.setOrientation(LinearLayout.VERTICAL);
        mExtendTimeoutSubContainer.setPadding(dp(14), dp(10), 0, 0);
        mExtendTimeoutSubContainer.setVisibility(mConfig.extendLockscreenTimeout ? View.VISIBLE : View.GONE);

        LinearLayout mediaOnlyRow = new LinearLayout(this);
        mediaOnlyRow.setOrientation(LinearLayout.HORIZONTAL);
        mediaOnlyRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout mediaOnlyTextCol = new LinearLayout(this);
        mediaOnlyTextCol.setOrientation(LinearLayout.VERTICAL);
        mediaOnlyTextCol.setPadding(0, 0, dp(12), 0);

        TextView mediaOnlyTitle = new TextView(this);
        mediaOnlyTitle.setText(I18n.get(this, "extend_lockscreen_timeout_media_title"));
        mediaOnlyTitle.setTextColor(mTheme.textPrimary);
        mediaOnlyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 13f : 13.5f);
        mediaOnlyTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        mediaOnlyTextCol.addView(mediaOnlyTitle);

        TextView mediaOnlyDesc = new TextView(this);
        mediaOnlyDesc.setText(I18n.get(this, "extend_lockscreen_timeout_media_desc"));
        mediaOnlyDesc.setTextColor(mTheme.textSecondary);
        mediaOnlyDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        mediaOnlyDesc.setPadding(0, dp(3), 0, 0);
        mediaOnlyTextCol.addView(mediaOnlyDesc);

        mediaOnlyRow.addView(mediaOnlyTextCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mExtendTimeoutMediaOnlySwitch = new OneUISwitch(this);
        mExtendTimeoutMediaOnlySwitch.setChecked(mConfig.extendLockscreenTimeoutOnlyWithMedia);
        mExtendTimeoutMediaOnlySwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                mConfig.extendLockscreenTimeoutOnlyWithMedia = isChecked;
                refreshEntireUi(true);
            }
        });
        mediaOnlyRow.addView(mExtendTimeoutMediaOnlySwitch);

        mediaOnlyRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mExtendTimeoutMediaOnlySwitch != null) {
                    mExtendTimeoutMediaOnlySwitch.toggleFromUser();
                }
            }
        });

        mExtendTimeoutSubContainer.addView(mediaOnlyRow);
        card.addView(mExtendTimeoutSubContainer);

        return card;
    }

    private View buildCategoriesCatalogCard() {
        LockableCardLayout card = createLockableSectionCard();
        mCatalogCard = card;

        TextView secSub = new TextView(this);
        secSub.setText(I18n.get(this, "sec_catalog_desc"));
        secSub.setTextColor(mTheme.textSecondary);
        secSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        secSub.setPadding(0, 0, 0, dp(12));
        card.addView(secSub);

        mCategoriesListContainer = new LinearLayout(this);
        mCategoriesListContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(mCategoriesListContainer);

        rebuildCategoriesList();
        return card;
    }

    private void registerDetailBackCallback() {
        if (Build.VERSION.SDK_INT >= 33 && !mBackCallbackRegistered) {
            try {
                if (mBackInvokedCallback == null) {
                    mBackInvokedCallback = new android.window.OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            if (mIgnoredAppsController != null && mIgnoredAppsController.isOpen()) {
                                mIgnoredAppsController.close(true);
                                return;
                            }
                            if (mOpenCategoryId != null) {
                                closeCategoryDetailScreen(true);
                            } else {
                                unregisterDetailBackCallback();
                            }
                        }
                    };
                }
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                        (android.window.OnBackInvokedCallback) mBackInvokedCallback);
                mBackCallbackRegistered = true;
            } catch (Throwable ignored) {}
        }
    }

    private void unregisterDetailBackCallback() {
        if (Build.VERSION.SDK_INT >= 33 && mBackCallbackRegistered && mBackInvokedCallback != null) {
            try {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                        (android.window.OnBackInvokedCallback) mBackInvokedCallback);
            } catch (Throwable ignored) {}
            mBackCallbackRegistered = false;
        }
    }

    private void applyCategoryDetailInsets() {
        int contentLeftInset = (mLayoutSpec != null && mLayoutSpec.useNavigationRail)
                ? 0
                : mLastSystemInsets.left;
        if (mCategoryDetailScreen != null) {
            mCategoryDetailScreen.applySystemInsets(
                    contentLeftInset,
                    mLastSystemInsets.top,
                    mLastSystemInsets.right,
                    mLastSystemInsets.bottom);
        }
        if (mMediaDetailBottomScrim != null) {
            FrameLayout.LayoutParams sLp =
                    (FrameLayout.LayoutParams) mMediaDetailBottomScrim.getLayoutParams();
            if (sLp != null) {
                sLp.height = dp(96) + mLastSystemInsets.bottom;
                mMediaDetailBottomScrim.setLayoutParams(sLp);
            }
        }
        if (mMediaDetailFloatingBar != null) {
            FrameLayout.LayoutParams bLp =
                    (FrameLayout.LayoutParams) mMediaDetailFloatingBar.getLayoutParams();
            if (bLp != null) {
                bLp.bottomMargin = dp(18) + mLastSystemInsets.bottom;
                mMediaDetailFloatingBar.setLayoutParams(bLp);
            }
        }
    }

    private void buildIgnoredAppsOverlay() {
        mIgnoredAppsController = new IgnoredAppsScreenController(this, new IgnoredAppsScreenController.Host() {
            @Override
            public ConfigManager.Config getConfig() {
                return mConfig;
            }

            @Override
            public void onIgnoredPackagesChanged() {
                ConfigManager.saveAndSync(MainActivity.this, mConfig);
                if (mLyricsPanel != null) {
                    mLyricsPanel.syncFromConfig();
                }
            }

            @Override
            public void onScreenVisibilityWillChange(boolean opening, boolean animate) {
                if (opening) {
                    registerDetailBackCallback();
                } else if (mOpenCategoryId == null) {
                    unregisterDetailBackCallback();
                }
                boolean showMediaBar = !opening
                        && (mLayoutSpec == null || mLayoutSpec.showBottomFloatingBar)
                        && ConfigManager.CAT_MEDIA.equals(mOpenCategoryId);
                setMediaDetailFloatingChromeVisible(showMediaBar, animate);
            }

            @Override
            public View getUnderlayScreenView() {
                if (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail && mExpandedCatalogView != null) {
                    return mExpandedCatalogView;
                }
                return mCategoryDetailScreen;
            }

            @Override
            public int getRootWidthPx() {
                int w = (mContentHostFrame != null && mContentHostFrame.getWidth() > 0)
                        ? mContentHostFrame.getWidth()
                        : ((mRootFrame != null && mRootFrame.getWidth() > 0)
                            ? mRootFrame.getWidth()
                            : getResources().getDisplayMetrics().widthPixels);
                return w > 0 ? w : 1080;
            }
        });
        int contentLeftInset = (mLayoutSpec != null && mLayoutSpec.useNavigationRail)
                ? 0
                : mLastSystemInsets.left;
        mIgnoredAppsController.applySystemInsets(
                contentLeftInset, mLastSystemInsets.top, mLastSystemInsets.right, mLastSystemInsets.bottom);
    }

    private void setMediaDetailFloatingChromeVisible(final boolean show, boolean animate) {
        final boolean effectiveShow = show && (mLayoutSpec == null || mLayoutSpec.showBottomFloatingBar);
        if (mMediaDetailFloatingBar != null) {
            mMediaDetailFloatingBar.animate().setListener(null);
            mMediaDetailFloatingBar.animate().cancel();
            if (!animate) {
                mMediaDetailFloatingBar.setVisibility(effectiveShow ? View.VISIBLE : View.GONE);
                mMediaDetailFloatingBar.setAlpha(effectiveShow ? 1f : 0f);
                mMediaDetailFloatingBar.setTranslationY(0f);
                mMediaDetailFloatingBar.setClickable(effectiveShow);
            } else {
                if (effectiveShow) {
                    mMediaDetailFloatingBar.setVisibility(View.VISIBLE);
                    mMediaDetailFloatingBar.setAlpha(0f);
                    mMediaDetailFloatingBar.setTranslationY(dp(20));
                    mMediaDetailFloatingBar.setClickable(true);
                } else {
                    mMediaDetailFloatingBar.setClickable(false);
                }
                mMediaDetailFloatingBar.animate()
                        .alpha(effectiveShow ? 1f : 0f)
                        .translationY(effectiveShow ? 0f : dp(24))
                        .setDuration(effectiveShow ? 220L : 160L)
                        .setInterpolator(ONE_UI_PAGE_EASING)
                        .setListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (!effectiveShow && mMediaDetailFloatingBar != null) {
                                    mMediaDetailFloatingBar.setVisibility(View.GONE);
                                    mMediaDetailFloatingBar.setTranslationY(0f);
                                }
                            }
                        })
                        .start();
            }
        }
        if (mMediaDetailBottomScrim != null) {
            mMediaDetailBottomScrim.animate().setListener(null);
            mMediaDetailBottomScrim.animate().cancel();
            if (!animate) {
                mMediaDetailBottomScrim.setVisibility(effectiveShow ? View.VISIBLE : View.GONE);
                mMediaDetailBottomScrim.setAlpha(effectiveShow ? 1f : 0f);
            } else {
                if (effectiveShow) {
                    mMediaDetailBottomScrim.setVisibility(View.VISIBLE);
                    mMediaDetailBottomScrim.setAlpha(0f);
                }
                mMediaDetailBottomScrim.animate()
                        .alpha(effectiveShow ? 1f : 0f)
                        .setDuration(effectiveShow ? 220L : 160L)
                        .setInterpolator(ONE_UI_PAGE_EASING)
                        .setListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (!effectiveShow && mMediaDetailBottomScrim != null) {
                                    mMediaDetailBottomScrim.setVisibility(View.GONE);
                                }
                            }
                        })
                        .start();
            }
        }
    }

    private void buildCategoryDetailOverlay() {
        mCategoryDetailScreen = new OneUiCollapsingScreen(this);
        mCategoryDetailScreen.setBackContentDescription(I18n.get(this, "nav_back_cd"));
        mCategoryDetailScreen.setOnBackClickListener(new Runnable() {
            @Override
            public void run() {
                closeCategoryDetailScreen(true);
            }
        });
        mCategoryDetailScreen.setVisibility(View.GONE);
        mCategoryDetailContent = mCategoryDetailScreen.getContentContainer();

        mMediaDetailBottomScrim = new View(this);
        mMediaDetailBottomScrim.setClickable(false);
        mMediaDetailBottomScrim.setFocusable(false);
        mMediaDetailBottomScrim.setVisibility(View.GONE);
        mMediaDetailBottomScrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{shiftAlpha(mTheme.windowBackground, 0), shiftAlpha(mTheme.windowBackground, 0xCC)}));
        mCategoryDetailScreen.addView(mMediaDetailBottomScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(96), Gravity.BOTTOM));

        mMediaDetailFloatingBar = new OneUIFloatingBar(
                this, "ic_tab_individual_brush", "ic_tab_media_lyrics");
        mMediaDetailFloatingBar.setVisibility(View.GONE);
        mMediaDetailFloatingBar.updateContentDescriptions(
                I18n.get(this, "tab_media_style_cd"),
                I18n.get(this, "tab_media_lyrics_cd"));
        mMediaDetailFloatingBar.setOnTabSelectedListener(new OneUIFloatingBar.OnTabSelectedListener() {
            @Override
            public void onTabSelected(int tabIndex) {
                switchMediaDetailSection(tabIndex, true);
            }
        });

        applyCategoryDetailInsets();
    }

    private void switchMediaDetailSection(int tabIndex, boolean animate) {
        final int nextTab = (tabIndex == 1) ? 1 : 0;
        final View incoming = (nextTab == 1) ? mMediaSectionLyricsView : mMediaSectionStyleView;
        final View outgoing = (nextTab == 1) ? mMediaSectionStyleView : mMediaSectionLyricsView;
        boolean changed = (mMediaDetailTab != nextTab);
        mMediaDetailTab = nextTab;
        if (mMediaSegmentedSyncRunnable != null) {
            mMediaSegmentedSyncRunnable.run();
        }
        if (mMediaDetailFloatingBar != null && mMediaDetailFloatingBar.getVisibility() == View.VISIBLE) {
            mMediaDetailFloatingBar.setSelectedTab(nextTab, animate && changed);
        }

        if (incoming == null || outgoing == null) return;

        incoming.animate().setListener(null);
        outgoing.animate().setListener(null);
        incoming.animate().cancel();
        outgoing.animate().cancel();

        if (!animate || !changed) {
            incoming.setVisibility(View.VISIBLE);
            incoming.setAlpha(1f);
            incoming.setTranslationX(0f);
            outgoing.setVisibility(View.GONE);
            outgoing.setAlpha(1f);
            outgoing.setTranslationX(0f);
            return;
        }

        final float shift = dp(14) * (nextTab == 1 ? 1f : -1f);

        outgoing.setVisibility(View.VISIBLE);
        outgoing.animate()
                .alpha(0f)
                .translationX(-shift * 0.5f)
                .setDuration(150L)
                .setInterpolator(TAB_SWITCH_EASING)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (mMediaDetailTab == nextTab) {
                            outgoing.setVisibility(View.GONE);
                            outgoing.setAlpha(1f);
                            outgoing.setTranslationX(0f);
                        }
                    }
                })
                .start();

        incoming.setVisibility(View.VISIBLE);
        incoming.setAlpha(0f);
        incoming.setTranslationX(shift);
        incoming.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(220L)
                .setInterpolator(TAB_SWITCH_EASING)
                .setListener(null)
                .start();
    }

    private void setFloatingChromeVisible(final boolean show, boolean animate) {
        final boolean effectiveShow = show && (mLayoutSpec == null || mLayoutSpec.showBottomFloatingBar);
        if (mFloatingBar == null && mBottomScrim == null) return;
        final float targetAlpha = effectiveShow ? 1f : 0f;
        final float targetTransY = effectiveShow ? 0f : dp(24);
        if (mFloatingBar != null) {
            mFloatingBar.animate().setListener(null);
            mFloatingBar.animate().cancel();
            if (!animate || !effectiveShow && (mLayoutSpec != null && !mLayoutSpec.showBottomFloatingBar)) {
                mFloatingBar.setVisibility(effectiveShow ? View.VISIBLE : View.GONE);
                mFloatingBar.setAlpha(targetAlpha);
                mFloatingBar.setTranslationY(0f);
                mFloatingBar.setClickable(effectiveShow);
            } else {
                if (effectiveShow) {
                    mFloatingBar.setVisibility(View.VISIBLE);
                    mFloatingBar.setAlpha(0f);
                    mFloatingBar.setTranslationY(dp(20));
                    mFloatingBar.setClickable(true);
                } else {
                    mFloatingBar.setClickable(false);
                }
                mFloatingBar.animate()
                        .alpha(targetAlpha)
                        .translationY(targetTransY)
                        .setDuration(effectiveShow ? 220L : 160L)
                        .setInterpolator(ONE_UI_PAGE_EASING)
                        .setListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (!effectiveShow && mFloatingBar != null) {
                                    mFloatingBar.setVisibility(View.GONE);
                                    mFloatingBar.setTranslationY(0f);
                                }
                            }
                        })
                        .start();
            }
        }
        if (mBottomScrim != null) {
            mBottomScrim.animate().setListener(null);
            mBottomScrim.animate().cancel();
            if (!animate || (!effectiveShow && mLayoutSpec != null && !mLayoutSpec.showBottomFloatingBar)) {
                mBottomScrim.setVisibility(effectiveShow ? View.VISIBLE : View.GONE);
                mBottomScrim.setAlpha(targetAlpha);
            } else {
                if (effectiveShow) {
                    mBottomScrim.setVisibility(View.VISIBLE);
                    mBottomScrim.setAlpha(0f);
                }
                mBottomScrim.animate()
                        .alpha(targetAlpha)
                        .setDuration(effectiveShow ? 220L : 160L)
                        .setInterpolator(ONE_UI_PAGE_EASING)
                        .setListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (!effectiveShow && mBottomScrim != null) {
                                    mBottomScrim.setVisibility(View.GONE);
                                }
                            }
                        })
                        .start();
            }
        }
    }

    private void prepareDetailOverlayForCategory(
            ConfigManager.CategoryMeta meta,
            ConfigManager.CategoryConfig cc,
            boolean showMediaBottomBar) {
        mCategoryDetailScreen.setTitle(meta.getTitle(this));
        mCategoryDetailScreen.setTitleRandomFestivePair(
                meta.id,
                "ic_mono_navidad",
                new OneUiCollapsingScreen.TitleHatSpec(
                        1.15f,
                        160f / 200f,
                        -14f,
                        0.49f,
                        0.62f,
                        0.72f,
                        0.08f),
                "barba_navidad",
                new OneUiCollapsingScreen.TitleHatSpec(
                        1.24f,
                        1.0f,
                        0f,
                        0.49f,
                        0.21f,
                        0.50f,
                        0.90f));
        mCategoryDetailScreen.setExtraBottomPaddingPx(showMediaBottomBar ? dp(104) : dp(28));
        if (mMediaDetailBottomScrim != null) {
            mMediaDetailBottomScrim.animate().cancel();
            mMediaDetailBottomScrim.setAlpha(1f);
            mMediaDetailBottomScrim.setVisibility(showMediaBottomBar ? View.VISIBLE : View.GONE);
        }
        applyCategoryDetailInsets();
        mLyricsPanel = null;
        populateCategoryDetailEditor(mCategoryDetailContent, meta, cc, showMediaBottomBar);
        mCategoryDetailScreen.resetScrollToTop();
        registerDetailBackCallback();
    }

    private void openCategoryDetailScreenImmediate(final ConfigManager.CategoryMeta meta, int targetMediaTab) {
        if (meta == null || mCategoryDetailScreen == null) return;
        final ConfigManager.CategoryConfig cc = mConfig.getCategory(meta.id);
        final boolean isMedia = ConfigManager.CAT_MEDIA.equals(meta.id);
        final boolean showMediaBottomBar = isMedia && (mLayoutSpec == null || mLayoutSpec.showBottomFloatingBar);
        mOpenCategoryId = meta.id;
        mCategoryTransitionRunning = false;
        mMediaDetailTab = (isMedia && targetMediaTab == 1) ? 1 : 0;

        stopActiveDetailPreview();
        prepareDetailOverlayForCategory(meta, cc, showMediaBottomBar);
        if (isMedia && mMediaDetailTab == 1) {
            switchMediaDetailSection(1, false);
        }

        if (mMediaDetailFloatingBar != null) {
            mMediaDetailFloatingBar.animate().setListener(null);
            mMediaDetailFloatingBar.animate().cancel();
            boolean ignoredOpen = (mIgnoredAppsController != null && mIgnoredAppsController.isOpen());
            if (showMediaBottomBar && !ignoredOpen) {
                mMediaDetailFloatingBar.setVisibility(View.VISIBLE);
                mMediaDetailFloatingBar.setSelectedTab(mMediaDetailTab, false);
                mMediaDetailFloatingBar.setTranslationX(0f);
                mMediaDetailFloatingBar.setTranslationY(0f);
                mMediaDetailFloatingBar.setAlpha(1f);
                mMediaDetailFloatingBar.setClickable(true);
            } else {
                mMediaDetailFloatingBar.setVisibility(View.GONE);
            }
        }

        setFloatingChromeVisible(false, false);
        mCategoryDetailScreen.animate().setListener(null);
        mCategoryDetailScreen.animate().cancel();
        mCategoryDetailScreen.setVisibility(View.VISIBLE);
        mCategoryDetailScreen.setTranslationX(0f);
        mCategoryDetailScreen.setAlpha(1f);
        updatePreviewAnimationState();
    }

    private void openCategoryDetailScreen(final ConfigManager.CategoryMeta meta) {
        if (meta == null || mConfig == null || !mConfig.masterEnabled) return;
        if (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail) {
            selectCatalogCategoryInPane(meta.id);
            return;
        }
        if (mCategoryDetailScreen == null || mCategoryTransitionRunning) return;
        if (meta.id.equals(mOpenCategoryId)) return;

        final ConfigManager.CategoryConfig cc = mConfig.getCategory(meta.id);
        final boolean isMedia = ConfigManager.CAT_MEDIA.equals(meta.id);
        final boolean showMediaBottomBar = isMedia && (mLayoutSpec == null || mLayoutSpec.showBottomFloatingBar);
        mOpenCategoryId = meta.id;
        mCategoryTransitionRunning = true;
        mMediaDetailTab = 0;

        stopActiveDetailPreview();
        prepareDetailOverlayForCategory(meta, cc, showMediaBottomBar);

        int w = (mContentHostFrame != null && mContentHostFrame.getWidth() > 0)
                ? mContentHostFrame.getWidth()
                : ((mRootFrame != null && mRootFrame.getWidth() > 0)
                    ? mRootFrame.getWidth()
                    : getResources().getDisplayMetrics().widthPixels);
        if (w <= 0) w = 1080;

        if (mMediaDetailFloatingBar != null) {
            mMediaDetailFloatingBar.animate().setListener(null);
            mMediaDetailFloatingBar.animate().cancel();
            if (showMediaBottomBar) {
                mMediaDetailFloatingBar.setVisibility(View.VISIBLE);
                mMediaDetailFloatingBar.setSelectedTab(0, false);
                mMediaDetailFloatingBar.setTranslationY(0f);
                mMediaDetailFloatingBar.setTranslationX(w);
                mMediaDetailFloatingBar.setAlpha(0.88f);
                mMediaDetailFloatingBar.setClickable(true);
                mMediaDetailFloatingBar.animate()
                        .translationX(0f)
                        .alpha(1f)
                        .setDuration(280L)
                        .setInterpolator(ONE_UI_PAGE_EASING)
                        .start();
            } else {
                mMediaDetailFloatingBar.setVisibility(View.GONE);
                mMediaDetailFloatingBar.setTranslationX(0f);
                mMediaDetailFloatingBar.setAlpha(1f);
            }
        }

        mCategoryDetailScreen.animate().setListener(null);
        mCategoryDetailScreen.animate().cancel();
        if (mIndividualsScreen != null) {
            mIndividualsScreen.animate().setListener(null);
            mIndividualsScreen.animate().cancel();
        }

        setFloatingChromeVisible(false, true);
        updatePreviewAnimationState();

        mCategoryDetailScreen.setVisibility(View.VISIBLE);
        mCategoryDetailScreen.setTranslationX(w);
        mCategoryDetailScreen.setAlpha(0.88f);
        mCategoryDetailScreen.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(280L)
                .setInterpolator(ONE_UI_PAGE_EASING)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        mCategoryTransitionRunning = false;
                        if (mIndividualsScreen != null && mOpenCategoryId != null) {
                            mIndividualsScreen.setTranslationX(0f);
                        }
                    }
                })
                .start();

        if (mIndividualsScreen != null) {
            mIndividualsScreen.animate()
                    .translationX(-w * 0.16f)
                    .setDuration(280L)
                    .setInterpolator(ONE_UI_PAGE_EASING)
                    .start();
        }
    }

    private void closeCategoryDetailScreen(boolean animate) {
        closeCategoryDetailScreen(animate, true);
    }

    private void closeCategoryDetailScreen(boolean animate, boolean closeIgnoredOverlay) {
        if (mOpenCategoryId == null || mCategoryDetailScreen == null) return;
        if (animate && mCategoryTransitionRunning) return;
        if (closeIgnoredOverlay && mIgnoredAppsController != null && mIgnoredAppsController.isOpen()) {
            mIgnoredAppsController.close(false);
        }

        stopActiveDetailPreview();
        unregisterDetailBackCallback();
        mActiveDetailPreviewSync = null;
        mMediaSegmentedSyncRunnable = null;
        mMediaSectionStyleView = null;
        mMediaSectionLyricsView = null;

        if (!animate) {
            mCategoryDetailScreen.animate().setListener(null);
            mCategoryDetailScreen.animate().cancel();
            mCategoryDetailScreen.setVisibility(View.GONE);
            mCategoryDetailScreen.setTranslationX(0f);
            mCategoryDetailScreen.setAlpha(1f);
            if (mMediaDetailFloatingBar != null) {
                mMediaDetailFloatingBar.animate().setListener(null);
                mMediaDetailFloatingBar.animate().cancel();
                mMediaDetailFloatingBar.setVisibility(View.GONE);
                mMediaDetailFloatingBar.setTranslationX(0f);
                mMediaDetailFloatingBar.setAlpha(1f);
            }
            if (mCategoryDetailContent != null) {
                mCategoryDetailContent.removeAllViews();
            }
            if (mIndividualsScreen != null) {
                mIndividualsScreen.animate().cancel();
                mIndividualsScreen.setTranslationX(0f);
            }
            setFloatingChromeVisible(true, false);
            mOpenCategoryId = null;
            mCategoryTransitionRunning = false;
            return;
        }

        mCategoryTransitionRunning = true;
        int w = (mContentHostFrame != null && mContentHostFrame.getWidth() > 0)
                ? mContentHostFrame.getWidth()
                : ((mRootFrame != null && mRootFrame.getWidth() > 0)
                    ? mRootFrame.getWidth()
                    : getResources().getDisplayMetrics().widthPixels);
        if (w <= 0) w = 1080;

        setFloatingChromeVisible(true, true);

        if (mIndividualsScreen != null) {
            mIndividualsScreen.animate().setListener(null);
            mIndividualsScreen.animate().cancel();
            mIndividualsScreen.setTranslationX(-w * 0.16f);
            mIndividualsScreen.animate()
                    .translationX(0f)
                    .setDuration(260L)
                    .setInterpolator(ONE_UI_PAGE_EASING)
                    .start();
        }

        mCategoryDetailScreen.animate().setListener(null);
        mCategoryDetailScreen.animate().cancel();
        if (mMediaDetailFloatingBar != null && mMediaDetailFloatingBar.getVisibility() == View.VISIBLE) {
            mMediaDetailFloatingBar.animate().setListener(null);
            mMediaDetailFloatingBar.animate().cancel();
            mMediaDetailFloatingBar.animate()
                    .translationX(w)
                    .alpha(0.88f)
                    .setDuration(260L)
                    .setInterpolator(ONE_UI_PAGE_EASING)
                    .start();
        }
        mCategoryDetailScreen.animate()
                .translationX(w)
                .alpha(0.88f)
                .setDuration(260L)
                .setInterpolator(ONE_UI_PAGE_EASING)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        mCategoryDetailScreen.setVisibility(View.GONE);
                        mCategoryDetailScreen.setTranslationX(0f);
                        mCategoryDetailScreen.setAlpha(1f);
                        if (mMediaDetailFloatingBar != null) {
                            mMediaDetailFloatingBar.setVisibility(View.GONE);
                            mMediaDetailFloatingBar.setTranslationX(0f);
                            mMediaDetailFloatingBar.setAlpha(1f);
                        }
                        if (mCategoryDetailContent != null) {
                            mCategoryDetailContent.removeAllViews();
                        }
                        if (mIndividualsScreen != null) {
                            mIndividualsScreen.setTranslationX(0f);
                        }
                        mOpenCategoryId = null;
                        mCategoryTransitionRunning = false;
                    }
                })
                .start();
    }

    private void rebuildCategoriesList() {
        if (mCategoriesListContainer == null) return;
        final int savedScrollY = (mIndividualsScreen != null) ? mIndividualsScreen.getContentScrollY() : 0;
        final int savedListScrollY = (mExpandedCatalogLeftScroll != null)
                ? mExpandedCatalogLeftScroll.getScrollY() : 0;
        mCategoriesListContainer.removeAllViews();
        mCategoryRowHolders.clear();

        Integer liveWall = WallpaperColorHelper.resolveForVariant(
                mWallpaperPalette, mConfig.wallpaperVariant);

        boolean listDetail = (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail);
        boolean isCompact = isCompactScreen() || listDetail;

        for (int i = 0; i < ConfigManager.ALL_CATEGORIES.size(); i++) {
            final ConfigManager.CategoryMeta meta = ConfigManager.ALL_CATEGORIES.get(i);
            final ConfigManager.CategoryConfig cc = mConfig.getCategory(meta.id);

            // 1. Root Island Container (One UI SwitchPreferenceScreen pill)
            LinearLayout rootIsland = new LinearLayout(this);
            rootIsland.setOrientation(LinearLayout.VERTICAL);
            rootIsland.setClipToOutline(true);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < ConfigManager.ALL_CATEGORIES.size() - 1) {
                rlp.bottomMargin = isCompact ? dp(8) : dp(10);
            }
            rootIsland.setLayoutParams(rlp);

            // 2. Main Row: [ Left Zone (Icon + Title) | Vertical Divider | Right Zone (Switch) ]
            LinearLayout mainRow = new LinearLayout(this);
            mainRow.setOrientation(LinearLayout.HORIZONTAL);
            mainRow.setGravity(Gravity.CENTER_VERTICAL);

            int padH = isCompact ? dp(12) : dp(14);
            int padV = isCompact ? dp(10) : dp(12);

            // Left Zone (opens sub-screen on tap, never toggles switch)
            LinearLayout leftZone = new LinearLayout(this);
            leftZone.setOrientation(LinearLayout.HORIZONTAL);
            leftZone.setGravity(Gravity.CENTER_VERTICAL);
            leftZone.setPadding(padH, padV, dp(12), padV);
            leftZone.setClickable(true);
            leftZone.setFocusable(true);
            GradientDrawable leftMask = new GradientDrawable();
            leftMask.setShape(GradientDrawable.RECTANGLE);
            leftMask.setCornerRadius(dp(24));
            leftMask.setColor(0xFFFFFFFF);
            leftZone.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(mTheme.rippleColor), null, leftMask));

            int resolvedRgb = mConfig.resolveBaseRgbForCategory(meta.id, liveWall);
            int iconSize = isCompact ? dp(42) : dp(46);
            FrameLayout iconSlot = new FrameLayout(this);
            FrameLayout iconWrap = createCategoryIconBadge(meta, cc, resolvedRgb, iconSize);
            iconSlot.addView(iconWrap, new FrameLayout.LayoutParams(iconSize, iconSize));
            leftZone.addView(iconSlot, new LinearLayout.LayoutParams(iconSize, iconSize));

            final TextView title = new TextView(this);
            title.setText(meta.getTitle(this));
            title.setTextColor(cc.enabled ? mTheme.textPrimary : mTheme.textTertiary);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 13.5f : 14.5f);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setPadding(dp(12), 0, 0, 0);
            leftZone.addView(title, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            leftZone.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail) {
                        selectCatalogCategoryInPane(meta.id);
                    } else {
                        openCategoryDetailScreen(meta);
                    }
                }
            });
            mainRow.addView(leftZone, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // One UI vertical divider (1dp x 22dp)
            View vDiv = new View(this);
            vDiv.setBackgroundColor(mTheme.divider);
            mainRow.addView(vDiv, new LinearLayout.LayoutParams(dp(1), dp(22)));

            // Right Zone (Switch only, generous touch target, never opens sub-screen)
            FrameLayout rightZone = new FrameLayout(this);
            rightZone.setPadding(dp(14), padV, padH, padV);
            rightZone.setClickable(true);
            rightZone.setFocusable(true);

            final OneUISwitch sw = new OneUISwitch(this);
            sw.setChecked(cc.enabled);
            sw.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                    cc.enabled = isChecked;
                    title.setTextColor(isChecked ? mTheme.textPrimary : mTheme.textTertiary);
                    ConfigManager.saveAndSync(MainActivity.this, mConfig);
                    refreshPreviewOnly();
                }
            });
            rightZone.addView(sw, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));
            rightZone.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sw.toggleFromUser();
                }
            });
            mainRow.addView(rightZone, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            rootIsland.addView(mainRow);

            CategoryRowHolder holder = new CategoryRowHolder();
            holder.categoryId = meta.id;
            holder.meta = meta;
            holder.config = cc;
            holder.rootCard = rootIsland;
            holder.iconSlot = iconSlot;
            holder.iconWrap = iconWrap;
            holder.iconSizePx = iconSize;
            holder.titleView = title;
            holder.toggleSwitch = sw;
            mCategoryRowHolders.add(holder);

            mCategoriesListContainer.addView(rootIsland);
        }

        updateCatalogSelectionVisuals();

        if (!listDetail && mIndividualsScreen != null && savedScrollY > 0) {
            mIndividualsScreen.post(new Runnable() {
                @Override
                public void run() {
                    if (mIndividualsScreen != null) {
                        mIndividualsScreen.scrollContentTo(savedScrollY);
                    }
                }
            });
        } else if (listDetail && mExpandedCatalogLeftScroll != null && savedListScrollY > 0) {
            mExpandedCatalogLeftScroll.post(new Runnable() {
                @Override
                public void run() {
                    if (mExpandedCatalogLeftScroll != null) {
                        mExpandedCatalogLeftScroll.scrollTo(0, savedListScrollY);
                    }
                }
            });
        }
    }

    private void updateCatalogSelectionVisuals() {
        boolean listDetail = (mLayoutSpec != null && mLayoutSpec.useCatalogListDetail);
        for (int i = 0; i < mCategoryRowHolders.size(); i++) {
            CategoryRowHolder holder = mCategoryRowHolders.get(i);
            boolean selected = listDetail && holder.categoryId.equals(mSelectedCatalogCategoryId);
            if (holder.rootCard != null) {
                holder.rootCard.setBackground(roundRect(
                        selected ? mTheme.accentBlueSoftBg : mTheme.cardSurface,
                        dp(24),
                        selected ? dp(2) : 1,
                        selected ? mTheme.accentBlue : mTheme.cardStroke));
            }
        }
    }

    private void refreshCategoryRowBadge(String categoryId) {
        if (categoryId == null) return;
        Integer liveWall = WallpaperColorHelper.resolveForVariant(
                mWallpaperPalette, mConfig.wallpaperVariant);
        for (int i = 0; i < mCategoryRowHolders.size(); i++) {
            CategoryRowHolder holder = mCategoryRowHolders.get(i);
            if (categoryId.equals(holder.categoryId) && holder.iconSlot != null && holder.meta != null) {
                holder.config = mConfig.getCategory(holder.categoryId);
                int resolvedRgb = mConfig.resolveBaseRgbForCategory(holder.categoryId, liveWall);
                FrameLayout freshBadge = createCategoryIconBadge(
                        holder.meta, holder.config, resolvedRgb, holder.iconSizePx);
                holder.iconSlot.removeAllViews();
                holder.iconSlot.addView(freshBadge, new FrameLayout.LayoutParams(
                        holder.iconSizePx, holder.iconSizePx));
                holder.iconWrap = freshBadge;
                break;
            }
        }
    }

    private LockableCardLayout buildMediaSectionSegmentedPill() {
        LockableCardLayout pillTrack = new LockableCardLayout(this);
        pillTrack.setOrientation(LinearLayout.HORIZONTAL);
        pillTrack.setGravity(Gravity.CENTER_VERTICAL);
        pillTrack.setPadding(dp(4), dp(4), dp(4), dp(4));
        pillTrack.setLocked(false, mTheme, dp(22), mTheme.secondarySurface, mTheme.secondaryStroke);
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        trackLp.bottomMargin = isCompactScreen() ? dp(10) : dp(14);
        pillTrack.setLayoutParams(trackLp);

        final TextView tabStyle = new TextView(this);
        tabStyle.setText(I18n.get(this, "tab_media_style"));
        tabStyle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tabStyle.setGravity(Gravity.CENTER);
        tabStyle.setSingleLine(true);
        tabStyle.setEllipsize(TextUtils.TruncateAt.END);
        tabStyle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchMediaDetailSection(0, true);
            }
        });

        final TextView tabLyrics = new TextView(this);
        tabLyrics.setText(I18n.get(this, "tab_media_lyrics"));
        tabLyrics.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tabLyrics.setGravity(Gravity.CENTER);
        tabLyrics.setSingleLine(true);
        tabLyrics.setEllipsize(TextUtils.TruncateAt.END);
        tabLyrics.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchMediaDetailSection(1, true);
            }
        });

        pillTrack.addView(tabStyle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        View gap = new View(this);
        pillTrack.addView(gap, new LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT));
        pillTrack.addView(tabLyrics, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        mMediaSegmentedSyncRunnable = new Runnable() {
            @Override
            public void run() {
                boolean isLyrics = (mMediaDetailTab == 1);
                tabStyle.setTextColor(!isLyrics ? 0xFFFFFFFF : mTheme.textSecondary);
                tabStyle.setTypeface(Typeface.create("sans-serif-medium", !isLyrics ? Typeface.BOLD : Typeface.NORMAL));
                tabStyle.setBackground(!isLyrics ? roundRect(0xFF1477FF, dp(18), 0, 0) : null);

                tabLyrics.setTextColor(isLyrics ? 0xFFFFFFFF : mTheme.textSecondary);
                tabLyrics.setTypeface(Typeface.create("sans-serif-medium", isLyrics ? Typeface.BOLD : Typeface.NORMAL));
                tabLyrics.setBackground(isLyrics ? roundRect(0xFF1477FF, dp(18), 0, 0) : null);
            }
        };
        mMediaSegmentedSyncRunnable.run();
        return pillTrack;
    }

    private void populateCategoryDetailEditor(
            final ViewGroup targetContainer,
            final ConfigManager.CategoryMeta meta,
            final ConfigManager.CategoryConfig cc,
            final boolean showBottomMediaBar) {
        if (targetContainer == null || meta == null || cc == null) {
            return;
        }
        targetContainer.removeAllViews();
        mMediaSegmentedSyncRunnable = null;

        boolean isCompact = isCompactScreen();
        int rowH = dp(40);

        // Dedicated Fixed Preview Island (stays rigid across Media section switches)
        LinearLayout previewCard = createSectionCard();
        WinterThemeManager.applyFrostToFirstIsland(previewCard, dp(26));
        targetContainer.addView(previewCard);

        CapsulePreviewStage dialogStage = new CapsulePreviewStage(this, resolveWallpaperBottomColor());
        dialogStage.setWillNotDraw(false);
        dialogStage.setMaxCapsuleWidthPx(
                (mLayoutSpec != null && mLayoutSpec.capsulePreviewMaxWidthDp > 0)
                        ? dp(mLayoutSpec.capsulePreviewMaxWidthDp) : 0);
        dialogStage.setPadding(dp(12), dp(16), dp(12), dp(16));
        LinearLayout.LayoutParams dStageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        final OneUIMediaCapsuleView dialogCapsule = new OneUIMediaCapsuleView(this);
        FrameLayout.LayoutParams dclp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        dialogStage.addView(dialogCapsule, dclp);
        previewCard.addView(dialogStage, dStageLp);
        mActiveDetailPreview = dialogCapsule;
        dialogCapsule.startWaveAnimation();

        final Integer liveWall = WallpaperColorHelper.resolveForVariant(mWallpaperPalette, mConfig.wallpaperVariant);
        final int initialGlobalRgb = mConfig.resolveBaseRgbForCategory(meta.id, liveWall);
        final boolean[] isUsingGlobal = new boolean[]{ !cc.useCustomColor };
        final int[] selectedMode = new int[]{ cc.useCustomColor ? cc.customColorMode : mConfig.colorMode };
        final int[] selectedColor = new int[]{ cc.useCustomColor ? cc.customColor : initialGlobalRgb };
        final int[] gradStart = new int[]{ cc.useCustomColor ? cc.customGradientStart : mConfig.gradientStartColor };
        final int[] gradEnd = new int[]{ cc.useCustomColor ? cc.customGradientEnd : mConfig.gradientEndColor };
        final boolean[] gradVertical = new boolean[]{ cc.useCustomColor ? cc.customGradientVertical : mConfig.gradientVertical };
        final boolean[] gradEditingEnd = new boolean[]{ false };
        final boolean[] gradRotateAnimatePending = new boolean[]{ false };
        final boolean[] hasCustomOpacity = new boolean[]{ cc.useCustomOpacity };
        final boolean isBlurDialog = (mConfig.styleMode == ConfigManager.STYLE_BLUR);
        final int defaultDialogOpacity = isBlurDialog
                ? OneUiBlurSpec.clampTintOpacity(mConfig.blurTintOpacity)
                : mConfig.opacity;
        final int[] selectedOpacity = new int[]{ cc.useCustomOpacity
                ? (isBlurDialog ? OneUiBlurSpec.clampTintOpacity(cc.customOpacity) : cc.customOpacity)
                : defaultDialogOpacity };
        final int[] currentTab = new int[]{ cc.useCustomColor
                ? cc.customColorMode
                : (mConfig.colorMode == ConfigManager.MODE_SHORTS ? 4
                    : (mConfig.colorMode == ConfigManager.MODE_IMAGE ? 3
                        : (mConfig.colorMode == ConfigManager.MODE_GRADIENT ? 2
                            : (mConfig.colorMode == ConfigManager.MODE_LOCK_WALLPAPER ? 1 : 0)))) };

        // Battery-only independent compact island ("Keep charging capsule visible")
        final LockableCardLayout batteryKeepCard;
        if (ConfigManager.CAT_BATTERY.equals(meta.id)) {
            batteryKeepCard = createLockableSectionCard();
            int bPadH = isCompact ? dp(14) : dp(18);
            batteryKeepCard.setPadding(bPadH, dp(14), bPadH, dp(14));

            LinearLayout keepRow = new LinearLayout(this);
            keepRow.setOrientation(LinearLayout.HORIZONTAL);
            keepRow.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout keepTextCol = new LinearLayout(this);
            keepTextCol.setOrientation(LinearLayout.VERTICAL);
            keepTextCol.setPadding(0, 0, dp(12), 0);

            TextView keepTitle = new TextView(this);
            keepTitle.setText(I18n.get(this, "keep_charging_capsule_title"));
            keepTitle.setTextColor(mTheme.textPrimary);
            keepTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 13f : 13.5f);
            keepTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            keepTextCol.addView(keepTitle);

            TextView keepDesc = new TextView(this);
            keepDesc.setText(I18n.get(this, "keep_charging_capsule_desc"));
            keepDesc.setTextColor(mTheme.textSecondary);
            keepDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            keepDesc.setPadding(0, dp(2), 0, 0);
            keepTextCol.addView(keepDesc);

            keepRow.addView(keepTextCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final OneUISwitch keepSwitch = new OneUISwitch(this);
            keepSwitch.setChecked(cc.keepChargingCapsuleVisible, false);
            keepSwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                    cc.keepChargingCapsuleVisible = isChecked;
                    ConfigManager.saveAndSync(MainActivity.this, mConfig);
                }
            });
            keepRow.addView(keepSwitch);

            keepRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    keepSwitch.toggleFromUser();
                }
            });

            batteryKeepCard.addView(keepRow);
            targetContainer.addView(batteryKeepCard);
        } else {
            batteryKeepCard = null;
        }

        // Compact "Usar configuración global" Island (replaces old btnResetGlobal)
        final LockableCardLayout globalToggleCard = new LockableCardLayout(this);
        globalToggleCard.setOrientation(LinearLayout.HORIZONTAL);
        globalToggleCard.setGravity(Gravity.CENTER_VERTICAL);
        int gtPadH = isCompact ? dp(14) : dp(18);
        globalToggleCard.setPadding(gtPadH, dp(12), gtPadH, dp(12));
        globalToggleCard.setLocked(false, mTheme, dp(26));
        LinearLayout.LayoutParams gtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gtLp.bottomMargin = isCompact ? dp(10) : dp(14);
        globalToggleCard.setLayoutParams(gtLp);

        ImageView globalIcon = new ImageView(this);
        int globalIconResId = getResources().getIdentifier("ic_global_individual", "drawable", getPackageName());
        if (globalIconResId != 0) {
            globalIcon.setImageResource(globalIconResId);
        }
        globalIcon.setColorFilter(mTheme.iconTint);
        LinearLayout.LayoutParams giLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        globalToggleCard.addView(globalIcon, giLp);

        TextView globalTitle = new TextView(this);
        globalTitle.setText(I18n.get(this, "use_global_config"));
        globalTitle.setTextColor(mTheme.textPrimary);
        globalTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        globalTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        globalTitle.setGravity(Gravity.CENTER);
        globalTitle.setPadding(dp(10), 0, dp(10), 0);
        globalToggleCard.addView(globalTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final OneUISwitch globalSwitch = new OneUISwitch(this);
        globalSwitch.setChecked(isUsingGlobal[0], false);
        globalToggleCard.addView(globalSwitch);
        globalToggleCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                globalSwitch.toggleFromUser();
            }
        });

        // Main Customization Island (dimmed and touch-blocked when masterEnabled is false or isUsingGlobal[0] is true)
        final LockableCardLayout card = new LockableCardLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int cardPad = isCompact ? dp(14) : dp(18);
        card.setPadding(cardPad, cardPad, cardPad, cardPad);
        card.setLocked(false, mTheme, dp(26));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = isCompact ? dp(10) : dp(14);
        card.setLayoutParams(cardLp);

        final LockableCardLayout mediaSegmentedPill;
        final boolean isMediaCategory = ConfigManager.CAT_MEDIA.equals(meta.id);
        if (!isMediaCategory) {
            mediaSegmentedPill = null;
            targetContainer.addView(globalToggleCard);
            targetContainer.addView(card);
        } else {
            if (!showBottomMediaBar) {
                mediaSegmentedPill = buildMediaSectionSegmentedPill();
                targetContainer.addView(mediaSegmentedPill);
            } else {
                mediaSegmentedPill = null;
            }
            FrameLayout sectionHost = new FrameLayout(this);
            targetContainer.addView(sectionHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout mediaStyleGroup = new LinearLayout(this);
            mediaStyleGroup.setOrientation(LinearLayout.VERTICAL);
            mediaStyleGroup.addView(globalToggleCard);
            mediaStyleGroup.addView(card);
            mMediaSectionStyleView = mediaStyleGroup;
            sectionHost.addView(mediaStyleGroup, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            if (mLyricsPanel == null) {
                mLyricsPanel = new LyricsPanelHelper(this, new LyricsPanelHelper.HostCallbacks() {
                    @Override
                    public ConfigManager.Config getConfig() {
                        return mConfig;
                    }

                    @Override
                    public void onLivePreviewChanged() {
                        if (mActiveDetailPreviewSync != null) {
                            mActiveDetailPreviewSync.run();
                        }
                        refreshPreviewOnly();
                    }

                    @Override
                    public void onCommitChanged() {
                        ConfigManager.saveAndSync(MainActivity.this, mConfig);
                        if (mActiveDetailPreviewSync != null) {
                            mActiveDetailPreviewSync.run();
                        }
                        refreshPreviewOnly();
                    }

                    @Override
                    public void onOpenIgnoredApps() {
                        if (mIgnoredAppsController != null) {
                            mIgnoredAppsController.open();
                        }
                    }
                });
            }
            View lyricsCard = mLyricsPanel.buildCard();
            lyricsCard.setVisibility(View.GONE);
            mMediaSectionLyricsView = lyricsCard;
            sectionHost.addView(lyricsCard, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            mLyricsPanel.syncFromConfig();
        }

        final String catSlot = CapsuleImageProcessor.slotForCategory(meta.id);
        final long[] catImgRev = new long[]{ cc.customImageRev };
        final int[] catImgStyle = new int[]{ cc.customImageStyle };
        final int[] catImgBlurPct = new int[]{ cc.customImageBlurPercent };
        final int[] catImgScrimPct = new int[]{ cc.customImageScrimPercent };
        final int[] catImgScrimMode = new int[]{ cc.customImageScrimMode };
        final int[] catImgDuotone = new int[]{ cc.customImageDuotonePreset };
        final int[] catImgDomColor = new int[]{ cc.customImageDomColor };
        final int[] catImgLuma = new int[]{ cc.customImageLuma };
        final boolean[] catImgAnimated = new boolean[]{ cc.customImageAnimated };
        final boolean[] catImgAnimPrebaked = new boolean[]{ cc.customImageAnimPrebaked };
        final float[] catImgZoom = new float[]{ cc.customImageCropZoom };
        final float[] catImgPanX = new float[]{ cc.customImageCropPanX };
        final float[] catImgPanY = new float[]{ cc.customImageCropPanY };
        final String catShortSlot = CapsuleImageProcessor.slotForCategoryShort(meta.id);
        final long[] catShortRev = new long[]{ cc.customShortRev };
        final int[] catShortDomColor = new int[]{ cc.customShortDomColor };
        final int[] catShortLuma = new int[]{ cc.customShortLuma };
        final int[] catShortScrimPct = new int[]{ cc.customShortScrimPercent };
        final int[] catShortFps = new int[]{ cc.customShortFps };
        final long[] catShortDurMs = new long[]{ cc.customShortDurationMs };
        final long[] catShortStartMs = new long[]{ cc.customShortStartMs };
        final long[] catShortEndMs = new long[]{ cc.customShortEndMs };
        final float[] catShortZoom = new float[]{ cc.customShortCropZoom };
        final float[] catShortPanX = new float[]{ cc.customShortCropPanX };
        final float[] catShortPanY = new float[]{ cc.customShortCropPanY };
        final String[] catShortSourceUri = new String[]{ cc.customShortSourceUri != null ? cc.customShortSourceUri : "" };

        final Runnable[] commitCategoryStateRef = new Runnable[1];
        commitCategoryStateRef[0] = new Runnable() {
            @Override
            public void run() {
                if (isUsingGlobal[0]) {
                    cc.useCustomColor = false;
                    cc.useCustomOpacity = false;
                    cc.customColorMode = ConfigManager.MODE_FIXED_COLOR;
                } else {
                    cc.useCustomColor = true;
                    int finalMode = (currentTab[0] == 4) ? ConfigManager.MODE_SHORTS
                            : ((currentTab[0] == 3) ? ConfigManager.MODE_IMAGE
                                : ((currentTab[0] == 2) ? ConfigManager.MODE_GRADIENT
                                    : ((currentTab[0] == 1) ? ConfigManager.MODE_LOCK_WALLPAPER : ConfigManager.MODE_FIXED_COLOR)));
                    cc.customColorMode = finalMode;
                    cc.customColor = selectedColor[0];
                    cc.customGradientStart = gradStart[0];
                    cc.customGradientEnd = gradEnd[0];
                    cc.customGradientVertical = gradVertical[0];
                    cc.customImageRev = catImgRev[0];
                    cc.customImageStyle = catImgStyle[0];
                    cc.customImageBlurPercent = catImgBlurPct[0];
                    cc.customImageScrimPercent = catImgScrimPct[0];
                    cc.customImageScrimMode = catImgScrimMode[0];
                    cc.customImageDuotonePreset = catImgDuotone[0];
                    cc.customImageDomColor = catImgDomColor[0];
                    cc.customImageLuma = catImgLuma[0];
                    cc.customImageAnimated = catImgAnimated[0];
                    cc.customImageAnimPrebaked = catImgAnimPrebaked[0];
                    cc.customImageCropZoom = catImgZoom[0];
                    cc.customImageCropPanX = catImgPanX[0];
                    cc.customImageCropPanY = catImgPanY[0];
                    cc.customShortRev = catShortRev[0];
                    cc.customShortDomColor = catShortDomColor[0];
                    cc.customShortLuma = catShortLuma[0];
                    cc.customShortScrimPercent = catShortScrimPct[0];
                    cc.customShortFps = catShortFps[0];
                    cc.customShortDurationMs = catShortDurMs[0];
                    cc.customShortStartMs = catShortStartMs[0];
                    cc.customShortEndMs = catShortEndMs[0];
                    cc.customShortCropZoom = catShortZoom[0];
                    cc.customShortCropPanX = catShortPanX[0];
                    cc.customShortCropPanY = catShortPanY[0];
                    cc.customShortSourceUri = catShortSourceUri[0];
                    cc.useCustomOpacity = hasCustomOpacity[0];
                    cc.customOpacity = selectedOpacity[0];
                }
                ConfigManager.saveAndSync(MainActivity.this, mConfig);
                refreshCategoryRowBadge(meta.id);
                refreshPreviewOnly();
            }
        };

        // 4. 3+2 Compact Mode Grid: [ Solid | Wallpaper | Gradient ] / [ Image | Shorts ]
        LinearLayout modeRow1 = new LinearLayout(this);
        modeRow1.setOrientation(LinearLayout.HORIZONTAL);
        modeRow1.setBaselineAligned(false);
        LinearLayout.LayoutParams modeRow1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, rowH);
        modeRow1Lp.bottomMargin = dp(6);

        LinearLayout modeRow2 = new LinearLayout(this);
        modeRow2.setOrientation(LinearLayout.HORIZONTAL);
        modeRow2.setBaselineAligned(false);
        LinearLayout.LayoutParams modeRow2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, rowH);
        modeRow2Lp.bottomMargin = dp(12);
        float mTabSp = isCompact ? 10f : 11f;

        final Button btnTabFixed = new Button(this);
        btnTabFixed.setAllCaps(false);
        btnTabFixed.setText(I18n.get(this, "tab_solid"));
        btnTabFixed.setTextSize(TypedValue.COMPLEX_UNIT_SP, mTabSp);
        btnTabFixed.setGravity(Gravity.CENTER);
        btnTabFixed.setMinHeight(0);
        btnTabFixed.setMinimumHeight(0);
        btnTabFixed.setPadding(dp(3), dp(4), dp(3), dp(4));
        btnTabFixed.setMaxLines(2);
        btnTabFixed.setEllipsize(TextUtils.TruncateAt.END);

        View tabSpacer1 = new View(this);

        final Button btnTabWallpaper = new Button(this);
        btnTabWallpaper.setAllCaps(false);
        btnTabWallpaper.setText(I18n.get(this, "tab_wallpaper"));
        btnTabWallpaper.setTextSize(TypedValue.COMPLEX_UNIT_SP, isCompact ? 9.5f : 10.5f);
        btnTabWallpaper.setGravity(Gravity.CENTER);
        btnTabWallpaper.setMinHeight(0);
        btnTabWallpaper.setMinimumHeight(0);
        btnTabWallpaper.setPadding(dp(3), dp(4), dp(3), dp(4));
        btnTabWallpaper.setMaxLines(2);
        btnTabWallpaper.setEllipsize(TextUtils.TruncateAt.END);

        View tabSpacer2 = new View(this);

        final Button btnTabGradient = new Button(this);
        btnTabGradient.setAllCaps(false);
        btnTabGradient.setText(I18n.get(this, "tab_gradient"));
        btnTabGradient.setTextSize(TypedValue.COMPLEX_UNIT_SP, mTabSp);
        btnTabGradient.setGravity(Gravity.CENTER);
        btnTabGradient.setMinHeight(0);
        btnTabGradient.setMinimumHeight(0);
        btnTabGradient.setPadding(dp(3), dp(4), dp(3), dp(4));
        btnTabGradient.setMaxLines(2);
        btnTabGradient.setEllipsize(TextUtils.TruncateAt.END);

        View tabSpacer3 = new View(this);

        final Button btnTabImage = new Button(this);
        btnTabImage.setAllCaps(false);
        btnTabImage.setText(I18n.get(this, "tab_image"));
        btnTabImage.setTextSize(TypedValue.COMPLEX_UNIT_SP, mTabSp);
        btnTabImage.setGravity(Gravity.CENTER);
        btnTabImage.setMinHeight(0);
        btnTabImage.setMinimumHeight(0);
        btnTabImage.setPadding(dp(3), dp(4), dp(3), dp(4));
        btnTabImage.setMaxLines(2);
        btnTabImage.setEllipsize(TextUtils.TruncateAt.END);

        final Button btnTabShorts = new Button(this);
        btnTabShorts.setAllCaps(false);
        btnTabShorts.setText(I18n.get(this, "tab_shorts"));
        btnTabShorts.setTextSize(TypedValue.COMPLEX_UNIT_SP, mTabSp);
        btnTabShorts.setGravity(Gravity.CENTER);
        btnTabShorts.setMinHeight(0);
        btnTabShorts.setMinimumHeight(0);
        btnTabShorts.setPadding(dp(3), dp(4), dp(3), dp(4));
        btnTabShorts.setMaxLines(2);
        btnTabShorts.setEllipsize(TextUtils.TruncateAt.END);

        modeRow1.addView(btnTabFixed, new LinearLayout.LayoutParams(0, rowH, 1f));
        modeRow1.addView(tabSpacer1, new LinearLayout.LayoutParams(dp(4), rowH));
        modeRow1.addView(btnTabWallpaper, new LinearLayout.LayoutParams(0, rowH, 1.1f));
        modeRow1.addView(tabSpacer2, new LinearLayout.LayoutParams(dp(4), rowH));
        modeRow1.addView(btnTabGradient, new LinearLayout.LayoutParams(0, rowH, 1f));
        card.addView(modeRow1, modeRow1Lp);

        modeRow2.addView(btnTabImage, new LinearLayout.LayoutParams(0, rowH, 1f));
        modeRow2.addView(tabSpacer3, new LinearLayout.LayoutParams(dp(4), rowH));
        modeRow2.addView(btnTabShorts, new LinearLayout.LayoutParams(0, rowH, 1f));
        card.addView(modeRow2, modeRow2Lp);

        // 5. Container A: Fixed Palette Grid
        final LinearLayout palContainer = new LinearLayout(this);
        palContainer.setOrientation(LinearLayout.VERTICAL);

        TextView palLabel = new TextView(this);
        palLabel.setText(I18n.get(this, "palette_label"));
        palLabel.setTextColor(mTheme.textSecondary);
        palLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        palLabel.setPadding(0, 0, 0, dp(8));
        palContainer.addView(palLabel);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        final List<View> swatchViews = new ArrayList<>();

        for (int i = 0; i < PRESET_PALETTE.length; i++) {
            final int presetCol = PRESET_PALETTE[i];
            FrameLayout wrap = new FrameLayout(this);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.height = dp(44);
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.setMargins(dp(3), dp(3), dp(3), dp(3));
            wrap.setLayoutParams(glp);

            final View circle = new View(this);
            wrap.addView(circle, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
            circle.setTag(presetCol);
            swatchViews.add(circle);

            grid.addView(wrap);
        }
        palContainer.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(palContainer);

        // 6. Container B: Wallpaper Variants
        final LinearLayout wallContainer = new LinearLayout(this);
        wallContainer.setOrientation(LinearLayout.VERTICAL);
        wallContainer.setVisibility(View.GONE);

        TextView wallInfo = new TextView(this);
        wallInfo.setText(I18n.get(this, "wall_info"));
        wallInfo.setTextColor(mTheme.textSecondary);
        wallInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        wallInfo.setPadding(0, 0, 0, dp(8));
        wallContainer.addView(wallInfo);

        final int[] wallColors = new int[]{
                mWallpaperPalette != null ? mWallpaperPalette.primaryColor : mConfig.cachedWallpaperPrimary,
                mWallpaperPalette != null ? mWallpaperPalette.secondaryColor : mConfig.cachedWallpaperSecondary,
                mWallpaperPalette != null ? mWallpaperPalette.monetAccentColor : mConfig.cachedWallpaperAccent,
                mWallpaperPalette != null ? mWallpaperPalette.bottomAreaColor : mConfig.cachedWallpaperBottom
        };

        String[] variantTitles = new String[]{
                I18n.get(this, "wall_primary_title"),
                I18n.get(this, "wall_secondary_title"),
                I18n.get(this, "wall_monet_title"),
                I18n.get(this, "wall_bottom_title")
        };

        final List<LinearLayout> wallVariantRows = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final int variantCol = wallColors[i];
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);
            row.setTag(variantCol);

            View dot = new View(this);
            dot.setBackground(roundRect(variantCol | 0xFF000000, dp(15), 1, 0x66FFFFFF));
            row.addView(dot, new LinearLayout.LayoutParams(dp(30), dp(30)));

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setPadding(dp(10), 0, dp(6), 0);

            TextView title = new TextView(this);
            title.setText(variantTitles[i]);
            title.setTextColor(mTheme.textPrimary);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            textCol.addView(title);

            row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            wallVariantRows.add(row);
            wallContainer.addView(row);
        }
        card.addView(wallContainer);

        // 7. Container C: Gradient (Degradado) Selector with Subtabs & Dedicated Opacity Slider
        final LinearLayout gradContainer = new LinearLayout(this);
        gradContainer.setOrientation(LinearLayout.VERTICAL);
        gradContainer.setVisibility(View.GONE);

        final TextView gradInfo = new TextView(this);
        gradInfo.setText(I18n.get(this, gradVertical[0] ? "grad_info_vertical" : "grad_info"));
        gradInfo.setTextColor(mTheme.textSecondary);
        gradInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        gradInfo.setPadding(0, 0, 0, dp(8));
        gradContainer.addView(gradInfo);

        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.bottomMargin = dp(10);
        final GradientSubtabsRow dialogGradRow = buildGradientSubtabsRow(
                isCompact ? 11.5f : 12.5f,
                null,
                null,
                null);
        gradContainer.addView(dialogGradRow.row, stlp);

        // Gradient preset palette grid
        GridLayout dGradGrid = new GridLayout(this);
        dGradGrid.setColumnCount(6);
        final List<View> dialogGradSwatchViews = new ArrayList<>();

        for (int i = 0; i < PRESET_PALETTE.length; i++) {
            final int presetCol = PRESET_PALETTE[i];
            FrameLayout wrap = new FrameLayout(this);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.height = dp(44);
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.setMargins(dp(3), dp(3), dp(3), dp(3));
            wrap.setLayoutParams(glp);

            final View circle = new View(this);
            wrap.addView(circle, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
            circle.setTag(presetCol);
            dialogGradSwatchViews.add(circle);

            dGradGrid.addView(wrap);
        }
        gradContainer.addView(dGradGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button btnDialogGradAdvanced = new Button(this);
        btnDialogGradAdvanced.setAllCaps(false);
        btnDialogGradAdvanced.setText(I18n.get(this, "picker_advanced"));
        btnDialogGradAdvanced.setTextColor(mTheme.textPrimary);
        btnDialogGradAdvanced.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnDialogGradAdvanced.setBackground(roundRect(
                mTheme.isDark ? 0xFF2E2E32 : mTheme.secondarySurface,
                dp(14), 1,
                mTheme.isDark ? 0xFF45454A : mTheme.secondaryStroke));
        LinearLayout.LayoutParams dGradAdvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        dGradAdvLp.topMargin = dp(8);
        dGradAdvLp.bottomMargin = dp(10);
        gradContainer.addView(btnDialogGradAdvanced, dGradAdvLp);

        // Opacity Section in Degradado (below palette & advanced)
        LinearLayout opHeader = new LinearLayout(this);
        opHeader.setOrientation(LinearLayout.HORIZONTAL);
        opHeader.setGravity(Gravity.CENTER_VERTICAL);
        opHeader.setPadding(0, dp(4), 0, dp(2));

        TextView opTitle = new TextView(this);
        opTitle.setText(I18n.get(this, isBlurDialog ? "blur_tint_opacity_title" : "opacity_title"));
        opTitle.setTextColor(mTheme.textPrimary);
        opTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        opHeader.addView(opTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView gradOpacityText = new TextView(this);
        gradOpacityText.setText(selectedOpacity[0] + "%");
        gradOpacityText.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
        gradOpacityText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        gradOpacityText.setTypeface(Typeface.DEFAULT_BOLD);
        opHeader.addView(gradOpacityText);
        gradContainer.addView(opHeader);

        final SeekBar gradOpacitySeekBar = new SeekBar(this);
        gradOpacitySeekBar.setMax(isBlurDialog
                ? (OneUiBlurSpec.MAX_TINT_OPACITY - OneUiBlurSpec.MIN_TINT_OPACITY)
                : 100);
        gradOpacitySeekBar.setProgress(isBlurDialog
                ? (OneUiBlurSpec.clampTintOpacity(selectedOpacity[0]) - OneUiBlurSpec.MIN_TINT_OPACITY)
                : selectedOpacity[0]);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(4);
        sbLp.bottomMargin = dp(6);
        gradContainer.addView(gradOpacitySeekBar, sbLp);

        card.addView(gradContainer);

        // Container D: Per-category Photo + Artistic Styles + Legibility
        final Runnable[] updateDialogRef = new Runnable[1];
        final CapsuleImagePanelHelper.PanelController[] catImageCtrlRef = new CapsuleImagePanelHelper.PanelController[1];
        final CapsuleImagePanelHelper.HostCallbacks catImageCallbacks = new CapsuleImagePanelHelper.HostCallbacks() {
            @Override public int getStyle() { return catImgStyle[0]; }
            @Override public void setStyle(int style) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                currentTab[0] = 3;
                catImgStyle[0] = (catImgAnimated[0] && !catImgAnimPrebaked[0])
                        ? ConfigManager.normalizeAnimatedStyle(style)
                        : ConfigManager.clampImageStyle(style);
                if (updateDialogRef[0] != null) updateDialogRef[0].run();
                commitCategoryStateRef[0].run();
            }
            @Override public int getBlurPercent() { return catImgBlurPct[0]; }
            @Override public void setBlurPercent(int blurPercent) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                currentTab[0] = 3;
                catImgBlurPct[0] = ConfigManager.clampImageBlurPercent(blurPercent);
            }
            @Override public int getScrimPercent() { return catImgScrimPct[0]; }
            @Override public void setScrimPercent(int scrimPercent) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                currentTab[0] = 3;
                catImgScrimPct[0] = ConfigManager.clampImageScrimPercent(scrimPercent);
            }
            @Override public int getScrimMode() { return catImgScrimMode[0]; }
            @Override public void setScrimMode(int scrimMode) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                currentTab[0] = 3;
                catImgScrimMode[0] = ConfigManager.clampScrimMode(scrimMode);
                commitCategoryStateRef[0].run();
            }
            @Override public int getDuotonePreset() { return catImgDuotone[0]; }
            @Override public void setDuotonePreset(int preset) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                currentTab[0] = 3;
                catImgDuotone[0] = ConfigManager.clampDuotonePreset(preset);
                if (updateDialogRef[0] != null) updateDialogRef[0].run();
                commitCategoryStateRef[0].run();
            }
            @Override public long getImageRev() { return catImgRev[0]; }
            @Override public boolean isAnimated() { return catImgAnimated[0]; }
            @Override public boolean isAnimPrebaked() { return catImgAnimPrebaked[0]; }
            @Override public float getCropZoom() { return catImgZoom[0]; }
            @Override public float getCropPanX() { return catImgPanX[0]; }
            @Override public float getCropPanY() { return catImgPanY[0]; }
            @Override public int getWallPrimary() { return activeWallpaperPrimary(); }
            @Override public int getWallAccent() { return activeWallpaperAccent(); }
            @Override
            public void onBaked(CapsuleImageProcessor.BakeResult result) {
                if (result == null) return;
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                currentTab[0] = 3;
                catImgDomColor[0] = result.dominantColor;
                catImgLuma[0] = result.avgLuma;
                catImgRev[0] = result.revision;
                catImgAnimated[0] = result.animated;
                catImgAnimPrebaked[0] = result.animPrebaked;
                catImgZoom[0] = result.cropZoom;
                catImgPanX[0] = result.cropPanX;
                catImgPanY[0] = result.cropPanY;
                if (result.animated && !result.animPrebaked) {
                    catImgStyle[0] = ConfigManager.normalizeAnimatedStyle(catImgStyle[0]);
                }
                ConfigManager.CategoryConfig liveCc = mConfig.getCategory(meta.id);
                liveCc.useCustomColor = true;
                liveCc.customColorMode = ConfigManager.MODE_IMAGE;
                liveCc.customImageDomColor = result.dominantColor;
                liveCc.customImageLuma = result.avgLuma;
                liveCc.customImageRev = result.revision;
                liveCc.customImageAnimated = result.animated;
                liveCc.customImageAnimPrebaked = result.animPrebaked;
                liveCc.customImageCropZoom = result.cropZoom;
                liveCc.customImageCropPanX = result.cropPanX;
                liveCc.customImageCropPanY = result.cropPanY;
                liveCc.customImageStyle = catImgStyle[0];
                liveCc.customImageBlurPercent = catImgBlurPct[0];
                liveCc.customImageScrimPercent = catImgScrimPct[0];
                liveCc.customImageScrimMode = catImgScrimMode[0];
                liveCc.customImageDuotonePreset = catImgDuotone[0];
                invalidateUiAnimatedSlot(catSlot);
                cacheBakedBitmapInUi(catSlot, result.revision, result.bitmap);
                if (updateDialogRef[0] != null) updateDialogRef[0].run();
                ConfigManager.saveAndSync(MainActivity.this, mConfig);
                refreshCategoryRowBadge(meta.id);
                refreshPreviewOnly();
            }
            @Override
            public void onScrimChanged(boolean liveOnly) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                currentTab[0] = 3;
                if (updateDialogRef[0] != null) updateDialogRef[0].run();
                if (!liveOnly) {
                    commitCategoryStateRef[0].run();
                }
            }
            @Override
            public void onRequestPickPhoto() {
                launchImagePicker(catSlot, this);
            }
        };
        catImageCtrlRef[0] = CapsuleImagePanelHelper.createController(
                this, catSlot, mScanExecutor, catImageCallbacks);
        final LinearLayout imageContainer = new LinearLayout(this);
        imageContainer.setOrientation(LinearLayout.VERTICAL);
        imageContainer.setVisibility(View.GONE);
        imageContainer.addView(CapsuleImagePanelHelper.buildSelectorSection(this, catImageCtrlRef[0]));
        imageContainer.addView(CapsuleImagePanelHelper.buildLegibilitySection(this, catImageCtrlRef[0], false));
        card.addView(imageContainer);

        // Container E: Per-category Shorts (MP4 -> Animated WebP)
        final CapsuleShortsPanelHelper.PanelHandles[] catShortsPanelRef = new CapsuleShortsPanelHelper.PanelHandles[1];
        final CapsuleShortsPanelHelper.HostCallbacks catShortsCallbacks = new CapsuleShortsPanelHelper.HostCallbacks() {
            @Override public boolean hasShort() { return catShortRev[0] > 0L; }
            @Override public long getDurationMs() { return catShortDurMs[0]; }
            @Override public int getFps() { return catShortFps[0]; }
            @Override public int getScrimPercent() { return catShortScrimPct[0]; }
            private void applyBakedShort(CapsuleVideoProcessor.ShortBakeResult result, String pickedUri) {
                if (result == null) return;
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_SHORTS;
                currentTab[0] = 4;
                catShortRev[0] = result.revision;
                catShortDomColor[0] = result.dominantColor;
                catShortLuma[0] = result.avgLuma;
                catShortFps[0] = result.actualFps;
                catShortDurMs[0] = result.durationMs;
                catShortStartMs[0] = result.startMs;
                catShortEndMs[0] = result.endMs;
                catShortZoom[0] = result.cropZoom;
                catShortPanX[0] = result.cropPanX;
                catShortPanY[0] = result.cropPanY;
                if (pickedUri != null) {
                    catShortSourceUri[0] = pickedUri;
                }
                invalidateUiAnimatedSlot(catShortSlot);
                cacheBakedBitmapInUi(catShortSlot, result.revision, result.frame0Bitmap);
                if (updateDialogRef[0] != null) updateDialogRef[0].run();
                commitCategoryStateRef[0].run();
            }
            @Override public void onPickVideoRequested() {
                launchVideoPicker(
                        catShortSlot,
                        catShortStartMs[0], catShortEndMs[0], catShortFps[0],
                        catShortZoom[0], catShortPanX[0], catShortPanY[0],
                        new CapsuleVideoTrimDialog.Callback() {
                            @Override
                            public void onBaked(CapsuleVideoProcessor.ShortBakeResult result) {
                                applyBakedShort(result, mLastPickedVideoUri);
                            }
                        });
            }
            @Override public void onReeditVideoRequested() {
                openVideoTrimOrPicker(
                        catShortSourceUri[0], catShortSlot,
                        catShortStartMs[0], catShortEndMs[0], catShortFps[0],
                        catShortZoom[0], catShortPanX[0], catShortPanY[0],
                        new CapsuleVideoTrimDialog.Callback() {
                            @Override
                            public void onBaked(CapsuleVideoProcessor.ShortBakeResult result) {
                                applyBakedShort(result, mLastPickedVideoUri);
                            }
                        });
            }
            @Override public void onScrimChanged(int scrimPercent, boolean fromUser) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_SHORTS;
                currentTab[0] = 4;
                catShortScrimPct[0] = ConfigManager.clampImageScrimPercent(scrimPercent);
                if (fromUser && updateDialogRef[0] != null) {
                    updateDialogRef[0].run();
                }
            }
            @Override public void onScrimStopTracking() {
                commitCategoryStateRef[0].run();
            }
        };
        catShortsPanelRef[0] = CapsuleShortsPanelHelper.buildPanel(this, mTheme, catShortsCallbacks);
        final LinearLayout shortsContainer = catShortsPanelRef[0].root;
        shortsContainer.setVisibility(View.GONE);
        card.addView(shortsContainer);

        // 8. State Update Runnable
        final Button[] btnAdvancedRef = new Button[1];
        final Runnable updateDialogState = new Runnable() {
            @Override
            public void run() {
                boolean isBlur = (mConfig.styleMode == ConfigManager.STYLE_BLUR);
                int rawEffOpacity = (hasCustomOpacity[0] && !isUsingGlobal[0])
                        ? selectedOpacity[0]
                        : (isBlur ? mConfig.blurTintOpacity : mConfig.opacity);
                int clampedOpacity = isBlur
                        ? OneUiBlurSpec.clampTintOpacity(rawEffOpacity)
                        : Math.max(0, Math.min(100, rawEffOpacity));
                int alpha = isBlur
                        ? OneUiBlurSpec.tintAlphaFromPercent(clampedOpacity)
                        : Math.round((clampedOpacity / 100.0f) * 255.0f);
                int blurRadiusPx = isBlur ? mConfig.resolveBlurRadiusPx() : 0;
                int strokeColor = isBlur ? 0x26FFFFFF : 0x22FFFFFF;

                final boolean masterActive = mConfig.masterEnabled;
                final Runnable dialogSelfRef = this;
                if (!masterActive) {
                    dialogCapsule.setCapsuleColor(0x99222630, false, 0x33FFFFFF);
                    if (isMediaCategory) {
                        dialogCapsule.setNeonBorder(
                                false, mConfig.neonMode, mConfig.neonDirection, mConfig.neonColors,
                                mConfig.neonSpeed, mConfig.neonThicknessDp, mConfig.neonGlow,
                                mConfig.neonTail, mConfig.neonSaturation, mConfig.neonFps);
                        dialogCapsule.setLyricsPreview(
                                false, mConfig.lyricsStylePreset, mConfig.lyricsBgOpacity,
                                mConfig.lyricsAnimateTransitions, mConfig.lyricsShowTitleOnInstrumental, 0xFF00E5FF);
                        dialogCapsule.setMediaForegroundVisibility(false, false);
                    }
                } else if (isUsingGlobal[0]) {
                    if (mConfig.colorMode == ConfigManager.MODE_SHORTS && mConfig.shortRev > 0L) {
                        String gShortSlot = CapsuleImageProcessor.slotForGlobalShort();
                        Bitmap gBmp = resolveBakedBitmapForUi(gShortSlot, mConfig.shortRev, dialogSelfRef);
                        AnimatedImageDrawable gAnim = resolveAnimatedDrawableForUi(gShortSlot, mConfig.shortRev, dialogSelfRef);
                        dialogCapsule.setCapsuleAnimatedImage(
                                gBmp, gAnim, mConfig.shortDomColor | 0xFF000000, mConfig.shortLuma,
                                mConfig.shortScrimPercent, ConfigManager.SCRIM_UNIFORM,
                                mConfig.shortCropZoom, mConfig.shortCropPanX, mConfig.shortCropPanY,
                                ConfigManager.IMG_STYLE_ORIGINAL, ConfigManager.DUOTONE_MONET,
                                activeWallpaperPrimary(), activeWallpaperAccent(), true);
                    } else if (mConfig.colorMode == ConfigManager.MODE_IMAGE && mConfig.imageRev > 0L) {
                        String gSlot = CapsuleImageProcessor.slotForGlobal();
                        Bitmap gBmp = resolveBakedBitmapForUi(gSlot, mConfig.imageRev, dialogSelfRef);
                        int gDom = mConfig.imageDomColor | 0xFF000000;
                        if (mConfig.imageAnimated) {
                            AnimatedImageDrawable gAnim = resolveAnimatedDrawableForUi(gSlot, mConfig.imageRev, dialogSelfRef);
                            dialogCapsule.setCapsuleAnimatedImage(
                                    gBmp, gAnim, gDom, mConfig.imageLuma,
                                    mConfig.imageScrimPercent, mConfig.imageScrimMode,
                                    mConfig.imageCropZoom, mConfig.imageCropPanX, mConfig.imageCropPanY,
                                    mConfig.imageStyle, mConfig.imageDuotonePreset,
                                    activeWallpaperPrimary(), activeWallpaperAccent(),
                                    mConfig.imageAnimPrebaked);
                        } else {
                            dialogCapsule.setCapsuleImage(
                                    gBmp, gDom, mConfig.imageLuma, mConfig.imageScrimPercent, mConfig.imageScrimMode);
                        }
                    } else if (mConfig.colorMode == ConfigManager.MODE_GRADIENT) {
                        int[] g = isBlur
                                ? mConfig.resolveGlobalBlurGradientArgb()
                                : mConfig.resolveGlobalGradientArgb();
                        if (g != null) {
                            dialogCapsule.setCapsuleGradient(
                                    g[0], g[1], mConfig.gradientVertical, isBlur, blurRadiusPx, strokeColor);
                        }
                    } else {
                        int baseRgb = mConfig.resolveBaseRgbForCategory(meta.id, liveWall);
                        int finalArgb = (alpha << 24) | (baseRgb & 0x00FFFFFF);
                        dialogCapsule.setCapsuleColor(finalArgb, isBlur, blurRadiusPx, strokeColor);
                    }
                } else {
                    if (selectedMode[0] == ConfigManager.MODE_SHORTS) {
                        Bitmap cBmp = catShortRev[0] > 0L
                                ? resolveBakedBitmapForUi(catShortSlot, catShortRev[0], dialogSelfRef)
                                : null;
                        AnimatedImageDrawable cAnim = catShortRev[0] > 0L
                                ? resolveAnimatedDrawableForUi(catShortSlot, catShortRev[0], dialogSelfRef)
                                : null;
                        dialogCapsule.setCapsuleAnimatedImage(
                                cBmp, cAnim, catShortDomColor[0] | 0xFF000000, catShortLuma[0],
                                catShortScrimPct[0], ConfigManager.SCRIM_UNIFORM,
                                catShortZoom[0], catShortPanX[0], catShortPanY[0],
                                ConfigManager.IMG_STYLE_ORIGINAL, ConfigManager.DUOTONE_MONET,
                                activeWallpaperPrimary(), activeWallpaperAccent(), true);
                    } else if (selectedMode[0] == ConfigManager.MODE_IMAGE) {
                        Bitmap cBmp = catImgRev[0] > 0L
                                ? resolveBakedBitmapForUi(catSlot, catImgRev[0], dialogSelfRef)
                                : null;
                        int cDom = catImgDomColor[0] | 0xFF000000;
                        if (catImgAnimated[0] && catImgRev[0] > 0L) {
                            AnimatedImageDrawable cAnim = resolveAnimatedDrawableForUi(catSlot, catImgRev[0], dialogSelfRef);
                            dialogCapsule.setCapsuleAnimatedImage(
                                    cBmp, cAnim, cDom, catImgLuma[0],
                                    catImgScrimPct[0], catImgScrimMode[0],
                                    catImgZoom[0], catImgPanX[0], catImgPanY[0],
                                    catImgStyle[0], catImgDuotone[0],
                                    activeWallpaperPrimary(), activeWallpaperAccent(),
                                    catImgAnimPrebaked[0]);
                        } else {
                            dialogCapsule.setCapsuleImage(
                                    cBmp, cDom, catImgLuma[0], catImgScrimPct[0], catImgScrimMode[0]);
                        }
                    } else if (selectedMode[0] == ConfigManager.MODE_GRADIENT) {
                        int startArgb = (alpha << 24) | (gradStart[0] & 0x00FFFFFF);
                        int endArgb = (alpha << 24) | (gradEnd[0] & 0x00FFFFFF);
                        dialogCapsule.setCapsuleGradient(
                                startArgb, endArgb, gradVertical[0], isBlur, blurRadiusPx, strokeColor);
                    } else {
                        int finalArgb = (alpha << 24) | (selectedColor[0] & 0x00FFFFFF);
                        dialogCapsule.setCapsuleColor(finalArgb, isBlur, blurRadiusPx, strokeColor);
                    }
                }

                // Sync global switch and lock/dim state of customization islands
                if (globalSwitch.isChecked() != isUsingGlobal[0]) {
                    globalSwitch.setChecked(isUsingGlobal[0], false);
                }
                int cardRadius = dp(26);
                globalToggleCard.setLocked(!masterActive, mTheme, cardRadius);
                card.setLocked(!masterActive || isUsingGlobal[0], mTheme, cardRadius);
                if (batteryKeepCard != null) {
                    batteryKeepCard.setLocked(!masterActive, mTheme, cardRadius);
                }
                if (mediaSegmentedPill != null) {
                    mediaSegmentedPill.setLocked(
                            !masterActive, mTheme, dp(22), mTheme.secondarySurface, mTheme.secondaryStroke);
                }
                if (isMediaCategory && mLyricsPanel != null) {
                    mLyricsPanel.setLocked(!masterActive);
                }

                // Update Swatches in Palette
                int ringSel = mTheme.isDark ? 0xFFFFFFFF : 0xFF1C1C1E;
                int ringUnsel = mTheme.isDark ? 0x44FFFFFF : 0x33000000;
                for (View swatch : swatchViews) {
                    int col = (int) swatch.getTag();
                    boolean isSel = !isUsingGlobal[0] && (selectedMode[0] == ConfigManager.MODE_FIXED_COLOR) && (col == (selectedColor[0] | 0xFF000000));
                    swatch.setBackground(roundRect(col, dp(18), isSel ? dp(3) : 1, isSel ? ringSel : ringUnsel));
                }

                // Update Wallpaper Variant rows
                int subSelBg = mTheme.isDark ? 0xFF353538 : mTheme.accentBlueSoftBg;
                int subUnselBg = mTheme.secondarySurface;
                int subUnselStroke = mTheme.secondaryStroke;
                for (LinearLayout row : wallVariantRows) {
                    int col = (int) row.getTag();
                    boolean isSel = !isUsingGlobal[0] && (selectedMode[0] == ConfigManager.MODE_LOCK_WALLPAPER) && (col == (selectedColor[0] | 0xFF000000));
                    row.setBackground(roundRect(
                            isSel ? subSelBg : subUnselBg,
                            dp(12),
                            isSel ? 2 : 1,
                            isSel ? mTheme.accentBlue : subUnselStroke
                    ));
                }

                // Update Gradient Subtabs & Orientation Button
                boolean animateDiagRotate = gradRotateAnimatePending[0];
                gradRotateAnimatePending[0] = false;
                styleGradientControlsRow(
                        gradInfo,
                        dialogGradRow,
                        gradStart[0],
                        gradEnd[0],
                        gradEditingEnd[0],
                        gradVertical[0],
                        animateDiagRotate,
                        12,
                        7);

                int activeGradCol = gradEditingEnd[0] ? gradEnd[0] : gradStart[0];
                for (View swatch : dialogGradSwatchViews) {
                    int col = (int) swatch.getTag();
                    boolean isSel = !isUsingGlobal[0] && (selectedMode[0] == ConfigManager.MODE_GRADIENT) && ((col & 0x00FFFFFF) == (activeGradCol & 0x00FFFFFF));
                    swatch.setBackground(roundRect(col, dp(18), isSel ? dp(3) : 1, isSel ? ringSel : ringUnsel));
                }

                // Update opacity texts and seekbar
                gradOpacityText.setText(clampedOpacity + "%");
                int targetBarProgress = isBlur
                        ? (clampedOpacity - OneUiBlurSpec.MIN_TINT_OPACITY)
                        : clampedOpacity;
                if (gradOpacitySeekBar.getProgress() != targetBarProgress) {
                    gradOpacitySeekBar.setProgress(targetBarProgress);
                }

                // Update Tab buttons & container visibility
                palContainer.setVisibility(currentTab[0] == 0 ? View.VISIBLE : View.GONE);
                wallContainer.setVisibility(currentTab[0] == 1 ? View.VISIBLE : View.GONE);
                gradContainer.setVisibility(currentTab[0] == 2 ? View.VISIBLE : View.GONE);
                imageContainer.setVisibility(currentTab[0] == 3 ? View.VISIBLE : View.GONE);
                shortsContainer.setVisibility(currentTab[0] == 4 ? View.VISIBLE : View.GONE);
                styleSelectableButton(btnTabFixed, currentTab[0] == 0);
                styleSelectableButton(btnTabWallpaper, currentTab[0] == 1);
                styleSelectableButton(btnTabGradient, currentTab[0] == 2);
                styleSelectableButton(btnTabImage, currentTab[0] == 3);
                styleSelectableButton(btnTabShorts, currentTab[0] == 4);

                if (btnAdvancedRef[0] != null) {
                    btnAdvancedRef[0].setVisibility(
                            (currentTab[0] == 3 || currentTab[0] == 4) ? View.GONE : View.VISIBLE);
                }
                catImageCtrlRef[0].refresh();
                catShortsPanelRef[0].syncFrom(MainActivity.this, catShortsCallbacks);
                if (isMediaCategory && masterActive) {
                    applyMediaEffectsToDetailPreview(dialogCapsule, meta, cc, liveWall);
                }
            }
        };
        updateDialogRef[0] = updateDialogState;

        // Wire swatch click in Fixed Palette
        for (final View swatch : swatchViews) {
            final int col = (int) swatch.getTag();
            ((View) swatch.getParent()).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isUsingGlobal[0] = false;
                    selectedMode[0] = ConfigManager.MODE_FIXED_COLOR;
                    selectedColor[0] = col;
                    updateDialogState.run();
                    commitCategoryStateRef[0].run();
                }
            });
        }

        // Wire wallpaper row click
        for (final LinearLayout row : wallVariantRows) {
            final int col = (int) row.getTag();
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isUsingGlobal[0] = false;
                    selectedMode[0] = ConfigManager.MODE_LOCK_WALLPAPER;
                    selectedColor[0] = col;
                    updateDialogState.run();
                    commitCategoryStateRef[0].run();
                }
            });
        }

        // Wire swatch click in Gradient Palette
        for (final View swatch : dialogGradSwatchViews) {
            final int col = (int) swatch.getTag();
            ((View) swatch.getParent()).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isUsingGlobal[0] = false;
                    selectedMode[0] = ConfigManager.MODE_GRADIENT;
                    if (gradEditingEnd[0]) {
                        gradEnd[0] = col;
                    } else {
                        gradStart[0] = col;
                    }
                    updateDialogState.run();
                    commitCategoryStateRef[0].run();
                }
            });
        }

        dialogGradRow.btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gradEditingEnd[0] = false;
                updateDialogState.run();
            }
        });

        dialogGradRow.btnRotate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                isUsingGlobal[0] = false;
                selectedMode[0] = ConfigManager.MODE_GRADIENT;
                gradVertical[0] = !gradVertical[0];
                gradRotateAnimatePending[0] = true;
                updateDialogState.run();
                commitCategoryStateRef[0].run();
            }
        });

        dialogGradRow.btnEnd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                gradEditingEnd[0] = true;
                updateDialogState.run();
            }
        });

        btnDialogGradAdvanced.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String title = gradEditingEnd[0] ? (I18n.get(MainActivity.this, "grad_color_end") + ": " + meta.getTitle(MainActivity.this)) : (I18n.get(MainActivity.this, "grad_color_start") + ": " + meta.getTitle(MainActivity.this));
                int cur = gradEditingEnd[0] ? gradEnd[0] : gradStart[0];
                showCustomColorPickerDialog(title, cur, new OnColorPickedListener() {
                    @Override
                    public void onColorPicked(int color) {
                        isUsingGlobal[0] = false;
                        selectedMode[0] = ConfigManager.MODE_GRADIENT;
                        if (gradEditingEnd[0]) {
                            gradEnd[0] = color;
                        } else {
                            gradStart[0] = color;
                        }
                        updateDialogState.run();
                        commitCategoryStateRef[0].run();
                    }
                });
            }
        });

        gradOpacitySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    selectedOpacity[0] = (mConfig.styleMode == ConfigManager.STYLE_BLUR)
                            ? OneUiBlurSpec.clampTintOpacity(OneUiBlurSpec.MIN_TINT_OPACITY + progress)
                            : progress;
                    hasCustomOpacity[0] = true;
                    isUsingGlobal[0] = false;
                    updateDialogState.run();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                commitCategoryStateRef[0].run();
            }
        });

        btnTabFixed.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentTab[0] = 0;
                selectedMode[0] = ConfigManager.MODE_FIXED_COLOR;
                isUsingGlobal[0] = false;
                updateDialogState.run();
                commitCategoryStateRef[0].run();
            }
        });

        btnTabWallpaper.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentTab[0] = 1;
                selectedMode[0] = ConfigManager.MODE_LOCK_WALLPAPER;
                isUsingGlobal[0] = false;
                updateDialogState.run();
                commitCategoryStateRef[0].run();
            }
        });

        btnTabGradient.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentTab[0] = 2;
                selectedMode[0] = ConfigManager.MODE_GRADIENT;
                isUsingGlobal[0] = false;
                updateDialogState.run();
                commitCategoryStateRef[0].run();
            }
        });

        btnTabImage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentTab[0] = 3;
                selectedMode[0] = ConfigManager.MODE_IMAGE;
                isUsingGlobal[0] = false;
                updateDialogState.run();
                commitCategoryStateRef[0].run();
            }
        });

        btnTabShorts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentTab[0] = 4;
                selectedMode[0] = ConfigManager.MODE_SHORTS;
                isUsingGlobal[0] = false;
                updateDialogState.run();
                commitCategoryStateRef[0].run();
            }
        });

        globalSwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                isUsingGlobal[0] = isChecked;
                updateDialogState.run();
                commitCategoryStateRef[0].run();
            }
        });

        // 9. Bottom Action: [ ✨ Avanzado ] (auto-save eliminates Cancel/Apply buttons)
        Button btnAdvanced = new Button(this);
        btnAdvancedRef[0] = btnAdvanced;
        btnAdvanced.setAllCaps(false);
        btnAdvanced.setText(I18n.get(this, "btn_advanced"));
        btnAdvanced.setTextColor(mTheme.textPrimary);
        btnAdvanced.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btnAdvanced.setGravity(Gravity.CENTER);
        btnAdvanced.setMinHeight(0);
        btnAdvanced.setMinimumHeight(0);
        btnAdvanced.setPadding(dp(12), dp(4), dp(12), dp(4));
        btnAdvanced.setSingleLine(true);
        btnAdvanced.setEllipsize(TextUtils.TruncateAt.END);
        btnAdvanced.setBackground(roundRect(
                mTheme.isDark ? 0xFF2E2E32 : mTheme.secondarySurface,
                dp(14), 1,
                mTheme.isDark ? 0xFF45454A : mTheme.secondaryStroke));
        LinearLayout.LayoutParams advLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, rowH);
        advLp.topMargin = dp(14);
        card.addView(btnAdvanced, advLp);

        btnAdvanced.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentTab[0] == 2) {
                    String title = gradEditingEnd[0] ? (I18n.get(MainActivity.this, "grad_color_end") + ": " + meta.getTitle(MainActivity.this)) : (I18n.get(MainActivity.this, "grad_color_start") + ": " + meta.getTitle(MainActivity.this));
                    int cur = gradEditingEnd[0] ? gradEnd[0] : gradStart[0];
                    showCustomColorPickerDialog(title, cur, new OnColorPickedListener() {
                        @Override
                        public void onColorPicked(int color) {
                            isUsingGlobal[0] = false;
                            selectedMode[0] = ConfigManager.MODE_GRADIENT;
                            if (gradEditingEnd[0]) {
                                gradEnd[0] = color;
                            } else {
                                gradStart[0] = color;
                            }
                            updateDialogState.run();
                            commitCategoryStateRef[0].run();
                        }
                    });
                } else {
                    int fallbackOp = (mConfig.styleMode == ConfigManager.STYLE_BLUR)
                            ? OneUiBlurSpec.clampTintOpacity(mConfig.blurTintOpacity)
                            : mConfig.opacity;
                    showCustomColorPickerDialog(
                            I18n.get(MainActivity.this, "dialog_color_opacity_prefix") + meta.getTitle(MainActivity.this),
                            selectedColor[0],
                            hasCustomOpacity[0] ? selectedOpacity[0] : fallbackOp,
                            true,
                            new OnColorAndOpacityPickedListener() {
                                @Override
                                public void onColorAndOpacityPicked(int color, int opacityPercent) {
                                    isUsingGlobal[0] = false;
                                    selectedMode[0] = (currentTab[0] == 1) ? ConfigManager.MODE_LOCK_WALLPAPER : ConfigManager.MODE_FIXED_COLOR;
                                    selectedColor[0] = color;
                                    hasCustomOpacity[0] = true;
                                    selectedOpacity[0] = (mConfig.styleMode == ConfigManager.STYLE_BLUR)
                                            ? OneUiBlurSpec.clampTintOpacity(opacityPercent)
                                            : opacityPercent;
                                    updateDialogState.run();
                                    commitCategoryStateRef[0].run();
                                }
                            }
                    );
                }
            }
        });

        // 8. Affected Services info below customization controls
        View servicesDivider = new View(this);
        servicesDivider.setBackgroundColor(mTheme.divider);
        LinearLayout.LayoutParams srvDivLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        srvDivLp.topMargin = dp(14);
        srvDivLp.bottomMargin = dp(10);
        card.addView(servicesDivider, srvDivLp);

        TextView appLabel = new TextView(this);
        appLabel.setText(I18n.get(this, "affected_services"));
        appLabel.setTextColor(mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue);
        appLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        appLabel.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(appLabel);

        TextView appDesc = new TextView(this);
        appDesc.setText(meta.getSubtitle(this));
        appDesc.setTextColor(mTheme.textSecondary);
        appDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        appDesc.setPadding(0, dp(3), 0, 0);
        card.addView(appDesc);

        updateDialogState.run();
        mActiveDetailPreviewSync = updateDialogState;
        if (isMediaCategory) {
            applyMediaEffectsToDetailPreview(dialogCapsule, meta, cc, liveWall);
        }
    }

    private void applyMediaEffectsToDetailPreview(
            OneUIMediaCapsuleView capsule,
            ConfigManager.CategoryMeta meta,
            ConfigManager.CategoryConfig cc,
            Integer liveWall) {
        if (capsule == null || !ConfigManager.CAT_MEDIA.equals(meta.id)) return;
        if (!mConfig.masterEnabled) {
            capsule.setNeonBorder(
                    false, mConfig.neonMode, mConfig.neonDirection, mConfig.neonColors,
                    mConfig.neonSpeed, mConfig.neonThicknessDp, mConfig.neonGlow,
                    mConfig.neonTail, mConfig.neonSaturation, mConfig.neonFps);
            capsule.setLyricsPreview(
                    false, mConfig.lyricsStylePreset, mConfig.lyricsBgOpacity,
                    mConfig.lyricsAnimateTransitions, mConfig.lyricsShowTitleOnInstrumental, 0xFF00E5FF);
            capsule.setMediaForegroundVisibility(false, false);
            return;
        }
        int capsuleColor = mConfig.resolveBaseRgbForCategory(meta.id, liveWall);
        boolean isBlur = (mConfig.styleMode == ConfigManager.STYLE_BLUR);
        boolean isImageActive = mConfig.isImageActiveForCategory(meta.id);
        int contrastColor = OneUiBlurSpec.needsDarkForeground(
                capsuleColor, capsuleColor, isBlur && !isImageActive)
                ? OneUiBlurSpec.DARK_CONTENT_COLOR : Color.WHITE;
        int wallSec = mConfig.cachedWallpaperSecondary;
        Integer sec = WallpaperColorHelper.resolveForVariant(mWallpaperPalette, ConfigManager.WALLPAPER_SECONDARY);
        if (sec != null && sec != 0) wallSec = sec;
        int[] palette = mConfig.neonAdaptive
                ? NeonBorderSpec.buildAdaptivePalette(
                        activeWallpaperPrimary(),
                        wallSec,
                        activeWallpaperAccent(),
                        resolveWallpaperBottomColor(),
                        capsuleColor)
                : NeonBorderSpec.sanitizePalette(mConfig.neonColors);
        capsule.setNeonBorder(
                mConfig.neonEnabled,
                mConfig.neonMode,
                mConfig.neonDirection,
                palette,
                mConfig.neonSpeed,
                mConfig.neonThicknessDp,
                mConfig.neonGlow,
                mConfig.neonTail,
                mConfig.neonSaturation,
                mConfig.neonFps);
        int accent = (mConfig.neonEnabled && palette != null && palette.length > 0)
                ? LyricsBackgroundRenderer.resolveContrastingNeonTint(palette[0], capsuleColor, contrastColor)
                : LyricsBackgroundRenderer.resolveContrastingNeonTint(capsuleColor, capsuleColor, contrastColor);
        capsule.setLyricsPreview(
                mConfig.lyricsEnabled,
                mConfig.lyricsStylePreset,
                mConfig.lyricsBgOpacity,
                mConfig.lyricsAnimateTransitions,
                mConfig.lyricsShowTitleOnInstrumental,
                accent);
        capsule.setMediaForegroundVisibility(
                mConfig.masterEnabled && mConfig.lyricsEnabled && mConfig.hideMediaTitle,
                mConfig.masterEnabled && mConfig.lyricsEnabled && mConfig.hideMediaControls);
    }

    private interface OnColorPickedListener {
        void onColorPicked(int color);
    }

    private interface OnColorAndOpacityPickedListener {
        void onColorAndOpacityPicked(int color, int opacityPercent);
    }

    private void showCustomColorPickerDialog(String title, int initialColor, final OnColorPickedListener listener) {
        showCustomColorPickerDialog(title, initialColor, mConfig.opacity, false, new OnColorAndOpacityPickedListener() {
            @Override
            public void onColorAndOpacityPicked(int color, int opacityPercent) {
                if (listener != null) {
                    listener.onColorPicked(color);
                }
            }
        });
    }

    private void showCustomColorPickerDialog(
            String title,
            int initialColor,
            int initialOpacity,
            boolean showOpacity,
            final OnColorAndOpacityPickedListener listener) {
        new OneUiColorPickerDialog(
                this,
                title,
                initialColor,
                initialOpacity,
                showOpacity,
                new OneUiColorPickerDialog.OnColorSelectedListener() {
                    @Override
                    public void onColorSelected(int color, int opacityPercent) {
                        if (listener != null) {
                            listener.onColorAndOpacityPicked(color, opacityPercent);
                        }
                    }
                }
        ).show();
    }

    private String formatPrimarySliderValue(boolean isBlur) {
        if (isBlur) {
            return OneUiBlurSpec.clampBlurIntensity(mConfig.blurIntensity)
                    + "% (" + mConfig.resolveBlurRadiusPx() + "px)";
        }
        return mConfig.opacity + "%";
    }

    private void refreshPreviewOnly() {
        if (mLockscreenStage != null) mLockscreenStage.setBaseColor(resolveWallpaperBottomColor());
        Integer liveWall = WallpaperColorHelper.resolveForVariant(
                mWallpaperPalette, mConfig.wallpaperVariant);

        if (!mConfig.masterEnabled) {
            if (mPreviewMediaCapsule != null) {
                mPreviewMediaCapsule.setCapsuleColor(0x99222630, false, 0x33FFFFFF);
                mPreviewMediaCapsule.setNeonBorder(
                        false, mConfig.neonMode, mConfig.neonDirection, mConfig.neonColors,
                        mConfig.neonSpeed, mConfig.neonThicknessDp, mConfig.neonGlow,
                        mConfig.neonTail, mConfig.neonSaturation, mConfig.neonFps);
                mPreviewMediaCapsule.setLyricsPreview(
                        false, mConfig.lyricsStylePreset, mConfig.lyricsBgOpacity,
                        mConfig.lyricsAnimateTransitions, mConfig.lyricsShowTitleOnInstrumental, 0xFF00E5FF);
                mPreviewMediaCapsule.setMediaForegroundVisibility(false, false);
            }
            return;
        }

        if (mConfig.colorMode == ConfigManager.MODE_SHORTS) {
            String slot = CapsuleImageProcessor.slotForGlobalShort();
            Bitmap bmp = mConfig.shortRev > 0L
                    ? resolveBakedBitmapForUi(slot, mConfig.shortRev, new Runnable() {
                        @Override
                        public void run() {
                            refreshPreviewOnly();
                        }
                    })
                    : null;
            int dom = mConfig.shortDomColor | 0xFF000000;
            if (mPreviewMediaCapsule != null) {
                AnimatedImageDrawable anim = mConfig.shortRev > 0L
                        ? resolveAnimatedDrawableForUi(slot, mConfig.shortRev, new Runnable() {
                            @Override
                            public void run() {
                                refreshPreviewOnly();
                            }
                        })
                        : null;
                mPreviewMediaCapsule.setCapsuleAnimatedImage(
                        bmp, anim, dom, mConfig.shortLuma,
                        mConfig.shortScrimPercent, ConfigManager.SCRIM_UNIFORM,
                        mConfig.shortCropZoom, mConfig.shortCropPanX, mConfig.shortCropPanY,
                        ConfigManager.IMG_STYLE_ORIGINAL, ConfigManager.DUOTONE_MONET,
                        activeWallpaperPrimary(), activeWallpaperAccent(), true);
                applyNeonToPreview(dom);
            }
            if (mLockscreenStage != null) {
                mLockscreenStage.invalidate();
            }
            return;
        }

        if (mConfig.colorMode == ConfigManager.MODE_IMAGE) {
            String slot = CapsuleImageProcessor.slotForGlobal();
            Bitmap bmp = mConfig.imageRev > 0L
                    ? resolveBakedBitmapForUi(slot, mConfig.imageRev, new Runnable() {
                        @Override
                        public void run() {
                            refreshPreviewOnly();
                        }
                    })
                    : null;
            int dom = mConfig.imageDomColor | 0xFF000000;
            if (mPreviewMediaCapsule != null) {
                if (mConfig.imageAnimated && mConfig.imageRev > 0L) {
                    AnimatedImageDrawable anim = resolveAnimatedDrawableForUi(slot, mConfig.imageRev, new Runnable() {
                        @Override
                        public void run() {
                            refreshPreviewOnly();
                        }
                    });
                    mPreviewMediaCapsule.setCapsuleAnimatedImage(
                            bmp, anim, dom, mConfig.imageLuma,
                            mConfig.imageScrimPercent, mConfig.imageScrimMode,
                            mConfig.imageCropZoom, mConfig.imageCropPanX, mConfig.imageCropPanY,
                            mConfig.imageStyle, mConfig.imageDuotonePreset,
                            activeWallpaperPrimary(), activeWallpaperAccent(),
                            mConfig.imageAnimPrebaked);
                } else {
                    mPreviewMediaCapsule.setCapsuleImage(
                            bmp, dom, mConfig.imageLuma, mConfig.imageScrimPercent, mConfig.imageScrimMode);
                }
                applyNeonToPreview(dom);
            }
            if (mLockscreenStage != null) {
                mLockscreenStage.invalidate();
            }
            return;
        }

        boolean isBlur = (mConfig.styleMode == ConfigManager.STYLE_BLUR);
        int blurRadiusPx = isBlur ? mConfig.resolveBlurRadiusPx() : 0;
        int strokeColor = isBlur ? 0x26FFFFFF : 0x22FFFFFF;

        if (mConfig.colorMode == ConfigManager.MODE_GRADIENT) {
            int[] grad = isBlur
                    ? mConfig.resolveGlobalBlurGradientArgb()
                    : mConfig.resolveGlobalGradientArgb();
            if (mPreviewMediaCapsule != null && grad != null) {
                mPreviewMediaCapsule.setCapsuleGradient(
                        grad[0], grad[1], mConfig.gradientVertical, isBlur, blurRadiusPx, strokeColor);
                applyNeonToPreview(ConfigManager.midpointRgb(grad[0], grad[1]));
            }
        } else {
            int finalArgb = isBlur
                    ? mConfig.resolveGlobalBlurFinalArgb(liveWall)
                    : mConfig.resolveGlobalFinalArgb(liveWall);
            if (mPreviewMediaCapsule != null) {
                mPreviewMediaCapsule.setCapsuleColor(finalArgb, isBlur, blurRadiusPx, strokeColor);
                applyNeonToPreview(finalArgb);
            }
        }

        if (mLockscreenStage != null) {
            mLockscreenStage.invalidate();
        }
    }

    private void refreshEntireUi(boolean saveAndBroadcast) {
        if (saveAndBroadcast) {
            updateCachedWallpaperInConfig();
            ConfigManager.saveAndSync(this, mConfig);
        }

        // 1. Update Mode Buttons
        boolean isFixed = (mConfig.colorMode == ConfigManager.MODE_FIXED_COLOR);
        boolean isWall = (mConfig.colorMode == ConfigManager.MODE_LOCK_WALLPAPER);
        boolean isGrad = (mConfig.colorMode == ConfigManager.MODE_GRADIENT);
        boolean isImg = (mConfig.colorMode == ConfigManager.MODE_IMAGE);
        boolean isShorts = (mConfig.colorMode == ConfigManager.MODE_SHORTS);
        styleSelectableButton(mBtnFixedMode, isFixed);
        styleSelectableButton(mBtnWallpaperMode, isWall);
        styleSelectableButton(mBtnGradientMode, isGrad);
        styleSelectableButton(mBtnImageMode, isImg);
        styleSelectableButton(mBtnShortsMode, isShorts);

        mFixedPaletteContainer.setVisibility(isFixed ? View.VISIBLE : View.GONE);
        mWallpaperModeContainer.setVisibility(isWall ? View.VISIBLE : View.GONE);
        mGradientModeContainer.setVisibility(isGrad ? View.VISIBLE : View.GONE);
        if (mImageModeContainer != null) {
            mImageModeContainer.setVisibility(isImg ? View.VISIBLE : View.GONE);
        }
        if (mShortsModeContainer != null) {
            mShortsModeContainer.setVisibility(isShorts ? View.VISIBLE : View.GONE);
        }

        int ringSel = mTheme.isDark ? 0xFFFFFFFF : 0xFF1C1C1E;
        int ringUnsel = mTheme.isDark ? 0x44FFFFFF : 0x33000000;
        int subSelBg = mTheme.isDark ? 0xFF353538 : mTheme.accentBlueSoftBg;
        int subUnselBg = mTheme.secondarySurface;
        int subUnselStroke = mTheme.secondaryStroke;

        // Update Gradient subtabs, orientation button & swatches
        if (mGlobalGradRow != null) {
            boolean animateGlobalRotate = mGlobalGradAnimatePending;
            mGlobalGradAnimatePending = false;
            styleGradientControlsRow(
                    mGlobalGradInfoText,
                    mGlobalGradRow,
                    mConfig.gradientStartColor,
                    mConfig.gradientEndColor,
                    mGlobalGradEditingEnd,
                    mConfig.gradientVertical,
                    animateGlobalRotate,
                    14,
                    8);

            int activeGradCol = mGlobalGradEditingEnd ? mConfig.gradientEndColor : mConfig.gradientStartColor;
            for (View swatch : mGradientPaletteSwatchViews) {
                int col = (Integer) swatch.getTag();
                boolean selected = ((col & 0x00FFFFFF) == (activeGradCol & 0x00FFFFFF));
                swatch.setBackground(roundRect(col, dp(19), selected ? dp(3) : 1, selected ? ringSel : ringUnsel));
            }
        }

        // 2. Update Palette Swatches selection border
        for (View swatch : mPaletteSwatchViews) {
            int col = (Integer) swatch.getTag();
            boolean selected = ((col & 0x00FFFFFF) == (mConfig.globalColor & 0x00FFFFFF));
            swatch.setBackground(roundRect(col, dp(19), selected ? dp(3) : 1, selected ? ringSel : ringUnsel));
        }

        // 3. Update Wallpaper Variant rows
        int[] wallColors = new int[]{
                mWallpaperPalette != null ? mWallpaperPalette.primaryColor : mConfig.cachedWallpaperPrimary,
                mWallpaperPalette != null ? mWallpaperPalette.secondaryColor : mConfig.cachedWallpaperSecondary,
                mWallpaperPalette != null ? mWallpaperPalette.monetAccentColor : mConfig.cachedWallpaperAccent,
                mWallpaperPalette != null ? mWallpaperPalette.bottomAreaColor : mConfig.cachedWallpaperBottom
        };
        for (int i = 0; i < mWallpaperVariantCards.size(); i++) {
            LinearLayout row = mWallpaperVariantCards.get(i);
            boolean sel = (mConfig.wallpaperVariant == i);
            row.setBackground(roundRect(
                    sel ? subSelBg : subUnselBg,
                    dp(14),
                    sel ? 2 : 1,
                    sel ? mTheme.accentBlue : subUnselStroke
            ));
            View dot = row.findViewWithTag("dot");
            if (dot != null) {
                dot.setBackground(roundRect(wallColors[i] | 0xFF000000, dp(17), 2,
                        mTheme.isDark ? 0x88FFFFFF : 0x33000000));
            }
        }

        // 4. Switch Card 2 between Solid/Blur controls vs Image Legibility/Glass Blur controls
        if (mFinishCardTitle != null) {
            mFinishCardTitle.setVisibility(isShorts ? View.GONE : View.VISIBLE);
            mFinishCardTitle.setText(I18n.get(this, isImg ? "img_sec_legibility" : "sec_finish_opacity"));
        }
        if (mFinishCardDivider != null) {
            mFinishCardDivider.setVisibility(isShorts ? View.GONE : View.VISIBLE);
        }
        if (mColorFinishControlsContainer != null) {
            mColorFinishControlsContainer.setVisibility((isImg || isShorts) ? View.GONE : View.VISIBLE);
        }
        if (mImageFinishControlsContainer != null) {
            mImageFinishControlsContainer.setVisibility(isImg ? View.VISIBLE : View.GONE);
        }
        if (mGlobalImagePanel != null) {
            mGlobalImagePanel.refresh();
        }
        if (mGlobalShortsPanel != null) {
            mGlobalShortsPanel.syncFrom(this, new CapsuleShortsPanelHelper.HostCallbacks() {
                @Override public boolean hasShort() { return mConfig.shortRev > 0L; }
                @Override public long getDurationMs() { return mConfig.shortDurationMs; }
                @Override public int getFps() { return mConfig.shortFps; }
                @Override public int getScrimPercent() { return mConfig.shortScrimPercent; }
                @Override public void onPickVideoRequested() {}
                @Override public void onReeditVideoRequested() {}
                @Override public void onScrimChanged(int scrimPercent, boolean fromUser) {}
                @Override public void onScrimStopTracking() {}
            });
        }

        boolean isBlur = (mConfig.styleMode == ConfigManager.STYLE_BLUR);
        styleSelectableButton(mBtnStyleSolid, !isBlur);
        styleSelectableButton(mBtnStyleBlur, isBlur);
        if (mOpacityTitle != null) mOpacityTitle.setText(I18n.get(this,
                isBlur ? "tint_strength_title" : "opacity_title"));
        if (mFinishDescription != null) mFinishDescription.setText(I18n.get(this,
                isBlur ? "finish_blur_desc" : "finish_solid_desc"));
        if (mBlurTintContainer != null) {
            mBlurTintContainer.setVisibility(isBlur ? View.VISIBLE : View.GONE);
        }
        mUpdatingSliders = true;
        try {
            if (mOpacitySeekBar != null) {
                int targetPrimary = isBlur ? OneUiBlurSpec.clampBlurIntensity(mConfig.blurIntensity) : mConfig.opacity;
                if (mOpacitySeekBar.getProgress() != targetPrimary) {
                    mOpacitySeekBar.setProgress(targetPrimary);
                }
            }
            if (mOpacityValueText != null) {
                mOpacityValueText.setText(formatPrimarySliderValue(isBlur));
            }
            int clampedTint = OneUiBlurSpec.clampTintOpacity(mConfig.blurTintOpacity);
            if (mBlurTintSeekBar != null) {
                int targetTintProgress = clampedTint - OneUiBlurSpec.MIN_TINT_OPACITY;
                if (mBlurTintSeekBar.getProgress() != targetTintProgress) {
                    mBlurTintSeekBar.setProgress(targetTintProgress);
                }
            }
            if (mBlurTintValueText != null) {
                mBlurTintValueText.setText(clampedTint + "%");
            }
        } finally {
            mUpdatingSliders = false;
        }
        if (mHideBgAodSwitch != null && mHideBgAodSwitch.isChecked() != mConfig.hideBgOnAod) {
            mHideBgAodSwitch.setChecked(mConfig.hideBgOnAod, false);
        }
        if (mExtendTimeoutSwitch != null && mExtendTimeoutSwitch.isChecked() != mConfig.extendLockscreenTimeout) {
            mExtendTimeoutSwitch.setChecked(mConfig.extendLockscreenTimeout, false);
        }
        if (mExtendTimeoutMediaOnlySwitch != null
                && mExtendTimeoutMediaOnlySwitch.isChecked() != mConfig.extendLockscreenTimeoutOnlyWithMedia) {
            mExtendTimeoutMediaOnlySwitch.setChecked(mConfig.extendLockscreenTimeoutOnlyWithMedia, false);
        }
        if (mExtendTimeoutSubContainer != null) {
            int subVis = mConfig.extendLockscreenTimeout ? View.VISIBLE : View.GONE;
            if (mExtendTimeoutSubContainer.getVisibility() != subVis) {
                mExtendTimeoutSubContainer.setVisibility(subVis);
            }
        }
        if (mNeonBorderPanel != null) {
            mNeonBorderPanel.syncFromConfig();
        }
        if (mLyricsPanel != null) {
            mLyricsPanel.syncFromConfig();
        }

        // 5. Sync Master Lock State, Rebuild Category Catalog rows & Preview
        syncMasterLockUiState();
        rebuildCategoriesList();
        if (mActiveDetailPreviewSync != null) {
            mActiveDetailPreviewSync.run();
        }
        refreshPreviewOnly();
    }

    private void applyNeonToPreview(int capsuleColor) {
        if (mPreviewMediaCapsule == null) return;
        Integer sec = WallpaperColorHelper.resolveForVariant(mWallpaperPalette, ConfigManager.WALLPAPER_SECONDARY);
        int wallSec = (sec != null && sec != 0) ? sec : mConfig.cachedWallpaperSecondary;
        int[] palette = mConfig.neonAdaptive
                ? NeonBorderSpec.buildAdaptivePalette(
                        activeWallpaperPrimary(),
                        wallSec,
                        activeWallpaperAccent(),
                        resolveWallpaperBottomColor(),
                        capsuleColor)
                : NeonBorderSpec.sanitizePalette(mConfig.neonColors);
        mPreviewMediaCapsule.setNeonBorder(
                mConfig.neonEnabled,
                mConfig.neonMode,
                mConfig.neonDirection,
                palette,
                mConfig.neonSpeed,
                mConfig.neonThicknessDp,
                mConfig.neonGlow,
                mConfig.neonTail,
                mConfig.neonSaturation,
                mConfig.neonFps);
        int contrastColor = OneUiBlurSpec.needsDarkForeground(capsuleColor, capsuleColor,
                mConfig.styleMode == ConfigManager.STYLE_BLUR
                        && mConfig.colorMode != ConfigManager.MODE_IMAGE
                        && mConfig.colorMode != ConfigManager.MODE_SHORTS)
                ? OneUiBlurSpec.DARK_CONTENT_COLOR : android.graphics.Color.WHITE;
        int accent = (mConfig.neonEnabled && palette != null && palette.length > 0)
                ? LyricsBackgroundRenderer.resolveContrastingNeonTint(palette[0], capsuleColor, contrastColor)
                : LyricsBackgroundRenderer.resolveContrastingNeonTint(capsuleColor, capsuleColor, contrastColor);
        mPreviewMediaCapsule.setLyricsPreview(
                mConfig.lyricsEnabled,
                mConfig.lyricsStylePreset,
                mConfig.lyricsBgOpacity,
                mConfig.lyricsAnimateTransitions,
                mConfig.lyricsShowTitleOnInstrumental,
                accent);
        mPreviewMediaCapsule.setMediaForegroundVisibility(
                mConfig.masterEnabled && mConfig.lyricsEnabled && mConfig.hideMediaTitle,
                mConfig.masterEnabled && mConfig.lyricsEnabled && mConfig.hideMediaControls);
    }

    private void styleSelectableButton(Button btn, boolean selected) {
        if (btn == null) return;
        btn.setTextColor(selected ? 0xFFFFFFFF : mTheme.textSecondary);
        btn.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        btn.setBackground(roundRect(
                selected ? 0xFF1477FF : mTheme.secondarySurface,
                dp(14),
                1,
                selected ? 0xFF3367B8 : mTheme.secondaryStroke
        ));
    }

    private void syncMasterLockUiState() {
        boolean locked = (mConfig == null || !mConfig.masterEnabled);
        int cardRadius = dp(26);
        if (mGlobalColorCard != null) {
            mGlobalColorCard.setLocked(locked, mTheme, cardRadius);
        }
        if (mGlobalStyleCard != null) {
            mGlobalStyleCard.setLocked(locked, mTheme, cardRadius);
        }
        if (mNeonBorderPanel != null) {
            mNeonBorderPanel.setLocked(locked);
        }
        if (mCatalogCard != null) {
            mCatalogCard.setLocked(locked, mTheme, cardRadius);
        }
    }

    private LockableCardLayout createLockableSectionCard() {
        LockableCardLayout card = new LockableCardLayout(this);
        initSectionCard(card);
        return card;
    }

    private LinearLayout createSectionCard() {
        LinearLayout card = new LinearLayout(this);
        initSectionCard(card);
        return card;
    }

    private void initSectionCard(LinearLayout card) {
        card.setOrientation(LinearLayout.VERTICAL);
        boolean isCompact = isCompactScreen();
        int pad = isCompact ? dp(14) : dp(18);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(roundRect(mTheme.cardSurface, dp(26), 1, mTheme.cardStroke));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = isCompact ? dp(10) : dp(14);
        card.setLayoutParams(lp);
    }

    private GradientDrawable roundRect(int fillColor, int radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) {
            gd.setStroke(strokeWidthPx, strokeColor);
        }
        return gd;
    }

    private Drawable createCategoryIconBackground(String categoryId, ConfigManager.CategoryConfig cc, int resolvedRgb, int radiusPx) {
        if (mConfig.isImageActiveForCategory(categoryId)) {
            String slot = mConfig.resolveImageSlotForCategory(categoryId);
            long rev = mConfig.resolveImageRevForCategory(categoryId);
            int dom = mConfig.resolveImageDomColorForCategory(categoryId);
            Bitmap bmp = resolveBakedBitmapForUi(slot, rev, new Runnable() {
                @Override
                public void run() {
                    rebuildCategoriesList();
                }
            });
            CapsuleImageDrawable imgDrawable = new CapsuleImageDrawable();
            imgDrawable.configure(bmp, dom, radiusPx, 35, ConfigManager.SCRIM_UNIFORM, true, dp(1), 1.0f);
            return imgDrawable;
        }
        boolean isCatGrad = cc.useCustomColor && (cc.customColorMode == ConfigManager.MODE_GRADIENT);
        boolean isGlobGrad = !cc.useCustomColor && (mConfig.colorMode == ConfigManager.MODE_GRADIENT);
        if (isCatGrad) {
            GradientDrawable gd = new GradientDrawable(
                    cc.customGradientVertical
                            ? GradientDrawable.Orientation.TOP_BOTTOM
                            : GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{cc.customGradientStart | 0xFF000000, cc.customGradientEnd | 0xFF000000});
            gd.setCornerRadius(radiusPx);
            gd.setStroke(dp(1), 0x33FFFFFF);
            return gd;
        } else if (isGlobGrad) {
            GradientDrawable gd = new GradientDrawable(
                    mConfig.gradientVertical
                            ? GradientDrawable.Orientation.TOP_BOTTOM
                            : GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{mConfig.gradientStartColor | 0xFF000000, mConfig.gradientEndColor | 0xFF000000});
            gd.setCornerRadius(radiusPx);
            gd.setStroke(dp(1), 0x33FFFFFF);
            return gd;
        } else {
            return roundRect(resolvedRgb | 0xFF000000, radiusPx, dp(1), 0x33FFFFFF);
        }
    }

    private GradientSubtabsRow buildGradientSubtabsRow(
            float labelSp,
            View.OnClickListener onStartClick,
            View.OnClickListener onRotateClick,
            View.OnClickListener onEndClick) {
        GradientSubtabsRow g = new GradientSubtabsRow();
        LinearLayout subtabsRow = new LinearLayout(this);
        subtabsRow.setOrientation(LinearLayout.HORIZONTAL);
        subtabsRow.setBaselineAligned(false);
        g.row = subtabsRow;

        g.btnStart = new LinearLayout(this);
        g.btnStart.setOrientation(LinearLayout.HORIZONTAL);
        g.btnStart.setGravity(Gravity.CENTER);
        g.btnStart.setMinimumHeight(dp(40));
        g.btnStart.setPadding(dp(6), dp(6), dp(6), dp(6));
        g.dotStart = new View(this);
        g.btnStart.addView(g.dotStart, new LinearLayout.LayoutParams(dp(14), dp(14)));
        TextView txtStart = new TextView(this);
        txtStart.setText(" " + I18n.get(this, "grad_color_start"));
        txtStart.setTextColor(mTheme.textPrimary);
        txtStart.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
        txtStart.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        txtStart.setSingleLine(true);
        txtStart.setEllipsize(TextUtils.TruncateAt.END);
        g.btnStart.addView(txtStart);

        g.btnRotate = new LinearLayout(this);
        g.btnRotate.setOrientation(LinearLayout.HORIZONTAL);
        g.btnRotate.setGravity(Gravity.CENTER);
        g.btnRotate.setMinimumHeight(dp(40));
        g.btnRotate.setPadding(dp(8), dp(6), dp(8), dp(6));
        g.btnRotate.setContentDescription(I18n.get(this, "grad_rotate_cd"));
        g.iconRotate = new ImageView(this);
        int rotResId = getResources().getIdentifier("ic_gradient_rotate", "drawable", getPackageName());
        if (rotResId != 0) {
            g.iconRotate.setImageResource(rotResId);
        }
        g.iconRotate.setScaleType(ImageView.ScaleType.FIT_CENTER);
        g.btnRotate.addView(g.iconRotate, new LinearLayout.LayoutParams(dp(20), dp(20)));

        g.btnEnd = new LinearLayout(this);
        g.btnEnd.setOrientation(LinearLayout.HORIZONTAL);
        g.btnEnd.setGravity(Gravity.CENTER);
        g.btnEnd.setMinimumHeight(dp(40));
        g.btnEnd.setPadding(dp(6), dp(6), dp(6), dp(6));
        g.dotEnd = new View(this);
        g.btnEnd.addView(g.dotEnd, new LinearLayout.LayoutParams(dp(14), dp(14)));
        TextView txtEnd = new TextView(this);
        txtEnd.setText(" " + I18n.get(this, "grad_color_end"));
        txtEnd.setTextColor(mTheme.textPrimary);
        txtEnd.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
        txtEnd.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        txtEnd.setSingleLine(true);
        txtEnd.setEllipsize(TextUtils.TruncateAt.END);
        g.btnEnd.addView(txtEnd);

        if (onStartClick != null) g.btnStart.setOnClickListener(onStartClick);
        if (onRotateClick != null) g.btnRotate.setOnClickListener(onRotateClick);
        if (onEndClick != null) g.btnEnd.setOnClickListener(onEndClick);

        subtabsRow.addView(g.btnStart, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        subtabsRow.addView(new View(this), new LinearLayout.LayoutParams(dp(6), ViewGroup.LayoutParams.MATCH_PARENT));
        subtabsRow.addView(g.btnRotate, new LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.MATCH_PARENT));
        subtabsRow.addView(new View(this), new LinearLayout.LayoutParams(dp(6), ViewGroup.LayoutParams.MATCH_PARENT));
        subtabsRow.addView(g.btnEnd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return g;
    }

    private void styleGradientControlsRow(
            TextView infoTv,
            GradientSubtabsRow row,
            int startColor,
            int endColor,
            boolean editingEnd,
            boolean isVertical,
            boolean animateRotate,
            int pillRadiusDp,
            int dotRadiusDp) {
        if (row == null) return;
        int subSelBg = mTheme.isDark ? 0xFF353538 : mTheme.accentBlueSoftBg;
        int subUnselBg = mTheme.secondarySurface;
        int subUnselStroke = mTheme.secondaryStroke;
        int dotStroke = mTheme.isDark ? 0x88FFFFFF : 0x33000000;

        if (infoTv != null) {
            infoTv.setText(I18n.get(this, isVertical ? "grad_info_vertical" : "grad_info"));
        }

        boolean editStart = !editingEnd;
        row.btnStart.setBackground(roundRect(
                editStart ? subSelBg : subUnselBg,
                dp(pillRadiusDp),
                editStart ? 2 : 1,
                editStart ? mTheme.accentBlue : subUnselStroke));
        row.dotStart.setBackground(roundRect(startColor | 0xFF000000, dp(dotRadiusDp), 1, dotStroke));

        row.btnRotate.setBackground(roundRect(
                isVertical ? subSelBg : subUnselBg,
                dp(pillRadiusDp),
                isVertical ? 2 : 1,
                isVertical ? mTheme.accentBlue : subUnselStroke));
        if (row.iconRotate != null) {
            row.iconRotate.setColorFilter(isVertical
                    ? (mTheme.isDark ? 0xFF82B1FF : mTheme.accentBlue)
                    : mTheme.textPrimary);
            float targetDeg = isVertical ? 90f : 0f;
            if (animateRotate) {
                row.iconRotate.animate()
                        .rotation(targetDeg)
                        .setDuration(200L)
                        .setInterpolator(TAB_SWITCH_EASING)
                        .start();
            } else {
                row.iconRotate.animate().cancel();
                row.iconRotate.setRotation(targetDeg);
            }
        }

        row.btnEnd.setBackground(roundRect(
                editingEnd ? subSelBg : subUnselBg,
                dp(pillRadiusDp),
                editingEnd ? 2 : 1,
                editingEnd ? mTheme.accentBlue : subUnselStroke));
        row.dotEnd.setBackground(roundRect(endColor | 0xFF000000, dp(dotRadiusDp), 1, dotStroke));
    }

    private FrameLayout createCategoryIconBadge(ConfigManager.CategoryMeta meta, ConfigManager.CategoryConfig cc, int resolvedRgb, int sizePx) {
        FrameLayout iconWrap = new FrameLayout(this);
        View iconBg = new View(this);
        int radius = Math.round(sizePx * (14f / 48f));
        iconBg.setBackground(createCategoryIconBackground(meta.id, cc, resolvedRgb, radius));
        iconWrap.addView(iconBg, new FrameLayout.LayoutParams(sizePx, sizePx));

        ImageView iconImg = new ImageView(this);
        int resId = meta.getIconResId(this);
        if (resId != 0) {
            iconImg.setImageResource(resId);
        }
        iconImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconImg.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
        int innerIconSize = Math.round(sizePx * (28f / 48f));
        FrameLayout.LayoutParams imgLp = new FrameLayout.LayoutParams(innerIconSize, innerIconSize);
        imgLp.gravity = Gravity.CENTER;
        iconWrap.addView(iconImg, imgLp);

        if (!cc.enabled) {
            iconWrap.setAlpha(0.55f);
        }
        return iconWrap;
    }

    private FrameLayout createCategoryIconBadge(ConfigManager.CategoryMeta meta, ConfigManager.CategoryConfig cc, int resolvedRgb) {
        return createCategoryIconBadge(meta, cc, resolvedRgb, dp(48));
    }

    private int shiftAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    private boolean isCompactScreen() {
        android.content.res.Configuration cfg = getResources().getConfiguration();
        return cfg.screenWidthDp < 360 || cfg.fontScale > 1.15f;
    }

    private int dp(float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }
}
