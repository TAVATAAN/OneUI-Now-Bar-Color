package io.github.tavataan.nowbarcolor;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.WindowMetrics;

/**
 * Immutable One UI 8.5 adaptive window layout contract for phones, foldables, tablets, and DeX.
 * Core calculation methods are pure Java with zero Android UI dependencies so host tests can verify
 * every breakpoint and edge case directly.
 */
public final class OneUiWindowLayoutSpec {

    public enum WindowSizeClass {
        COMPACT,
        MEDIUM,
        EXPANDED
    }

    public enum HeaderMode {
        STANDARD,
        REDUCED,
        COMPACT_ONLY
    }

    public static final int BREAKPOINT_MEDIUM_DP = 600;
    public static final int BREAKPOINT_EXPANDED_DP = 840;
    public static final int RAIL_COMPACT_EXTENDED_WIDTH_DP = 148;
    public static final int COLLAPSED_BAR_HEIGHT_DP = 56;
    public static final int COMPACT_HEIGHT_THRESHOLD_DP = 500;
    public static final int STANDARD_HEIGHT_THRESHOLD_DP = 600;
    public static final int MEDIUM_SINGLE_COLUMN_MAX_DP = 680;
    public static final int LARGE_PREVIEW_CAPSULE_MAX_DP = 390;
    public static final int LARGE_DIALOG_MAX_WIDTH_DP = 460;

    public final int windowWidthDp;
    public final int windowHeightDp;
    public final WindowSizeClass sizeClass;
    public final HeaderMode headerMode;
    public final boolean useNavigationRail;
    public final boolean alwaysExtendedRail;
    public final boolean showRailToggle;
    public final boolean showBottomFloatingBar;
    public final int railWidthDp;
    public final boolean useTwoColumnGlobal;
    public final boolean useCatalogListDetail;
    public final int globalLeftPaneWidthDp;
    public final int catalogListPaneWidthDp;
    public final int singleColumnMaxWidthDp;
    public final int capsulePreviewMaxWidthDp;
    public final int dialogMaxWidthDp;
    public final boolean useCompactHeaderOnly;
    public final int expandedHeaderHeightDp;

    private OneUiWindowLayoutSpec(int windowWidthDp, int windowHeightDp) {
        this.windowWidthDp = Math.max(1, windowWidthDp);
        this.windowHeightDp = Math.max(1, windowHeightDp);
        this.sizeClass = classifyWidth(this.windowWidthDp);
        this.useNavigationRail = (this.sizeClass != WindowSizeClass.COMPACT);
        this.alwaysExtendedRail = this.useNavigationRail;
        this.showRailToggle = false;
        this.showBottomFloatingBar = !this.useNavigationRail;
        this.railWidthDp = this.useNavigationRail ? RAIL_COMPACT_EXTENDED_WIDTH_DP : 0;
        this.useTwoColumnGlobal = (this.sizeClass == WindowSizeClass.EXPANDED);
        this.useCatalogListDetail = (this.sizeClass == WindowSizeClass.EXPANDED);

        if (this.sizeClass == WindowSizeClass.EXPANDED) {
            int availableAfterRail = Math.max(0, this.windowWidthDp - RAIL_COMPACT_EXTENDED_WIDTH_DP);
            this.globalLeftPaneWidthDp = clamp(Math.round(availableAfterRail * 0.40f), 320, 400);
            this.catalogListPaneWidthDp = clamp(Math.round(availableAfterRail * 0.34f), 300, 360);
        } else {
            this.globalLeftPaneWidthDp = 0;
            this.catalogListPaneWidthDp = 0;
        }

        this.singleColumnMaxWidthDp = (this.sizeClass == WindowSizeClass.MEDIUM)
                ? MEDIUM_SINGLE_COLUMN_MAX_DP
                : 0;
        this.capsulePreviewMaxWidthDp = (this.sizeClass == WindowSizeClass.COMPACT)
                ? 0
                : LARGE_PREVIEW_CAPSULE_MAX_DP;
        this.dialogMaxWidthDp = (this.sizeClass == WindowSizeClass.COMPACT)
                ? 0
                : LARGE_DIALOG_MAX_WIDTH_DP;

        this.headerMode = computeHeaderMode(this.windowHeightDp);
        this.useCompactHeaderOnly = (this.headerMode == HeaderMode.COMPACT_ONLY);
        this.expandedHeaderHeightDp = computeExpandedHeaderHeightDp(this.windowHeightDp);
    }

    public static OneUiWindowLayoutSpec fromDp(int windowWidthDp, int windowHeightDp) {
        return new OneUiWindowLayoutSpec(windowWidthDp, windowHeightDp);
    }

    public static WindowSizeClass classifyWidth(int windowWidthDp) {
        if (windowWidthDp >= BREAKPOINT_EXPANDED_DP) {
            return WindowSizeClass.EXPANDED;
        }
        if (windowWidthDp >= BREAKPOINT_MEDIUM_DP) {
            return WindowSizeClass.MEDIUM;
        }
        return WindowSizeClass.COMPACT;
    }

    public static HeaderMode computeHeaderMode(int windowHeightDp) {
        if (windowHeightDp < COMPACT_HEIGHT_THRESHOLD_DP) {
            return HeaderMode.COMPACT_ONLY;
        }
        if (windowHeightDp < STANDARD_HEIGHT_THRESHOLD_DP) {
            return HeaderMode.REDUCED;
        }
        return HeaderMode.STANDARD;
    }

    public static int computeExpandedHeaderHeightDp(int windowHeightDp) {
        if (windowHeightDp < COMPACT_HEIGHT_THRESHOLD_DP) {
            return COLLAPSED_BAR_HEIGHT_DP;
        }
        if (windowHeightDp < STANDARD_HEIGHT_THRESHOLD_DP) {
            return clamp(Math.round(windowHeightDp * 0.24f), 120, 160);
        }
        return clamp(Math.round(windowHeightDp * 0.35f), 190, 290);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Measures the real active window size (supporting DeX, split-screen, and foldables).
     */
    public static OneUiWindowLayoutSpec fromContext(Context ctx) {
        if (ctx == null || ctx.getResources() == null) {
            return fromDp(390, 844);
        }
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        float density = (dm != null && dm.density > 0f) ? dm.density : 3f;

        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowManager wm = (ctx instanceof Activity)
                        ? ((Activity) ctx).getWindowManager()
                        : ctx.getSystemService(WindowManager.class);
                if (wm != null) {
                    WindowMetrics metrics = wm.getCurrentWindowMetrics();
                    if (metrics != null) {
                        Rect b = metrics.getBounds();
                        if (b != null && b.width() > 0 && b.height() > 0) {
                            float effDensity = density;
                            if (Build.VERSION.SDK_INT >= 34 && metrics.getDensity() > 0f) {
                                effDensity = metrics.getDensity();
                            }
                            int wDp = Math.max(1, Math.round(b.width() / effDensity));
                            int hDp = Math.max(1, Math.round(b.height() / effDensity));
                            return fromDp(wDp, hDp);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }

        Configuration cfg = ctx.getResources().getConfiguration();
        if (cfg != null && cfg.screenWidthDp > 0 && cfg.screenHeightDp > 0) {
            return fromDp(cfg.screenWidthDp, cfg.screenHeightDp);
        }
        if (dm != null && dm.widthPixels > 0 && dm.heightPixels > 0) {
            return fromDp(Math.round(dm.widthPixels / density), Math.round(dm.heightPixels / density));
        }
        return fromDp(390, 844);
    }

    /**
     * Computes window layout width in pixels for custom dialogs so they stay compact on tablets/DeX.
     *
     * @param compactCapDp optional max width (dp) in COMPACT class, or {@code <= 0} to fill with margin.
     */
    public static int resolveDialogWidthPx(Context ctx, int compactCapDp) {
        if (ctx == null || ctx.getResources() == null) {
            return -1;
        }
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        float density = (dm != null && dm.density > 0f) ? dm.density : 3f;
        OneUiWindowLayoutSpec spec = fromContext(ctx);
        int windowWidthPx = Math.max(Math.round(spec.windowWidthDp * density), Math.round(280f * density));
        int horizontalMarginPx = Math.round(32f * density);
        int availablePx = Math.max(Math.round(240f * density), windowWidthPx - horizontalMarginPx);

        if (spec.dialogMaxWidthDp > 0) {
            return Math.min(availablePx, Math.round(spec.dialogMaxWidthDp * density));
        }
        if (compactCapDp > 0) {
            return Math.min(availablePx, Math.round(compactCapDp * density));
        }
        return -1; // ViewGroup.LayoutParams.MATCH_PARENT on COMPACT phones
    }

    public boolean differsStructurallyFrom(OneUiWindowLayoutSpec other) {
        if (other == null) return true;
        return this.sizeClass != other.sizeClass
                || this.useCompactHeaderOnly != other.useCompactHeaderOnly;
    }

    public boolean sameLayoutProfile(OneUiWindowLayoutSpec other) {
        if (other == null) return false;
        return this.sizeClass == other.sizeClass
                && this.useCompactHeaderOnly == other.useCompactHeaderOnly
                && this.globalLeftPaneWidthDp == other.globalLeftPaneWidthDp
                && this.catalogListPaneWidthDp == other.catalogListPaneWidthDp;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OneUiWindowLayoutSpec)) return false;
        OneUiWindowLayoutSpec other = (OneUiWindowLayoutSpec) o;
        return windowWidthDp == other.windowWidthDp
                && windowHeightDp == other.windowHeightDp;
    }

    @Override
    public int hashCode() {
        return 31 * windowWidthDp + windowHeightDp;
    }
}
