package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/**
 * Immutable semantic color palette for the companion app UI, supporting Samsung One UI 8.5
 * Dark Mode (pixel-for-pixel identical to the original dark theme) and Light Mode.
 */
public final class OneUiThemePalette {

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public final boolean isDark;

    public final int windowBackground;
    public final int cardSurface;
    public final int cardStroke;
    public final int secondarySurface;
    public final int secondaryStroke;
    public final int elevatedSurface;
    public final int elevatedStroke;

    public final int textPrimary;
    public final int textSecondary;
    public final int textTertiary;
    public final int divider;

    public final int accentBlue;
    public final int accentBlueSoftBg;

    public final int switchBarOnBg;
    public final int switchBarOffBg;
    public final int switchTrackOff;
    public final int switchStrokeOff;
    public final int switchThumbOff;

    public final int backChevronColor;
    public final int floatingBackCircleBg;
    public final int floatingBackCircleStroke;
    public final int topScrimStart;
    public final int topScrimEnd;
    public final int rippleColor;

    public final int floatingBarBg;
    public final int floatingBarBorder;
    public final int floatingBarActivePill;
    public final int floatingBarActiveBorder;
    public final int floatingBarIconTint;
    public final int floatingBarActiveIconTint;

    public final int toolbarPillBg;
    public final int toolbarPillStroke;
    public final int iconContainerBg;
    public final int iconTint;

    public final int codeViewerBg;
    public final int codeViewerText;

    public final int successPillBg;
    public final int successPillText;
    public final int warningPillBg;
    public final int warningPillText;
    public final int dangerPillBg;
    public final int dangerPillText;

    public final int inputBg;
    public final int inputStroke;

    public final int winterSnowColor;
    public final int winterFrostFill;
    public final int winterFrostStroke;
    public final int winterSleighTint;

    private static final OneUiThemePalette DARK = new OneUiThemePalette(
            true,
            0xFF000000, // windowBackground
            0xFF17171A, // cardSurface
            0xFF2C2C2E, // cardStroke
            0xFF252528, // secondarySurface
            0xFF3A3A3E, // secondaryStroke
            0xFF1E1E22, // elevatedSurface
            0xFF333338, // elevatedStroke
            0xFFFFFFFF, // textPrimary
            0xFF9EA0A6, // textSecondary
            0xFF7A7C84, // textTertiary
            0x45FFFFFF, // divider
            0xFF1E88E5, // accentBlue
            0x331E88E5, // accentBlueSoftBg
            0xFF1A2A42, // switchBarOnBg
            0xFF17171A, // switchBarOffBg
            0xFF4E4E53, // switchTrackOff
            0xFF636368, // switchStrokeOff
            0xFFE0E0E5, // switchThumbOff
            0xFFFAFAFA, // backChevronColor
            0xFF17171A, // floatingBackCircleBg
            0x1EFFFFFF, // floatingBackCircleStroke
            0xCC000000, // topScrimStart
            0x00000000, // topScrimEnd
            0x22FFFFFF, // rippleColor
            0xE63A3A3D, // floatingBarBg
            0x24FFFFFF, // floatingBarBorder
            0x28FFFFFF, // floatingBarActivePill
            0x20FFFFFF, // floatingBarActiveBorder
            0xFFFFFFFF, // floatingBarIconTint
            0xFFFFFFFF, // floatingBarActiveIconTint
            0x22FFFFFF, // toolbarPillBg
            0x44FFFFFF, // toolbarPillStroke
            0xFF26262A, // iconContainerBg
            0xFFFFFFFF, // iconTint
            0xFF101013, // codeViewerBg
            0xFFD8DAE0, // codeViewerText
            0x3322C55E, // successPillBg
            0xFF86EFAC, // successPillText
            0x33F59E0B, // warningPillBg
            0xFFFDE68A, // warningPillText
            0x33EF4444, // dangerPillBg
            0xFFFCA5A5, // dangerPillText
            0xFF222226, // inputBg
            0xFF38383E, // inputStroke
            0xFFFFFFFF, // winterSnowColor
            0xFFE6F4FF, // winterFrostFill
            0x66FFFFFF, // winterFrostStroke
            0x00000000  // winterSleighTint (none in dark)
    );

    private static final OneUiThemePalette LIGHT = new OneUiThemePalette(
            false,
            0xFFF6F6F8, // windowBackground
            0xFFFFFFFF, // cardSurface
            0x0F000000, // cardStroke
            0xFFEAECEF, // secondarySurface
            0x14000000, // secondaryStroke
            0xFFFFFFFF, // elevatedSurface
            0x14000000, // elevatedStroke
            0xFF010102, // textPrimary
            0xFF636366, // textSecondary
            0xFF8E8E93, // textTertiary
            0x1F000000, // divider
            0xFF0381FE, // accentBlue
            0xFFE6F1FF, // accentBlueSoftBg
            0xFFE6F1FF, // switchBarOnBg
            0xFFE6E6EA, // switchBarOffBg
            0xFFC7C7CC, // switchTrackOff
            0xFFB5B5BA, // switchStrokeOff
            0xFFFFFFFF, // switchThumbOff
            0xFF1C1C1E, // backChevronColor
            0xFFFFFFFF, // floatingBackCircleBg
            0x14000000, // floatingBackCircleStroke
            0xE6F6F6F8, // topScrimStart
            0x00F6F6F8, // topScrimEnd
            0x14000000, // rippleColor
            0xF2FFFFFF, // floatingBarBg
            0x14000000, // floatingBarBorder
            0xFFE5F1FF, // floatingBarActivePill
            0x1F0381FE, // floatingBarActiveBorder
            0xFF1C1C1E, // floatingBarIconTint
            0xFF0381FE, // floatingBarActiveIconTint
            0xFFEAECEF, // toolbarPillBg
            0x14000000, // toolbarPillStroke
            0xFFF0F1F4, // iconContainerBg
            0xFF1C1C1E, // iconTint
            0xFFF0F1F4, // codeViewerBg
            0xFF1C1C1E, // codeViewerText
            0xFFE3F5EC, // successPillBg
            0xFF137333, // successPillText
            0xFFFEF3C7, // warningPillBg
            0xFF92400E, // warningPillText
            0xFFFEE2E2, // dangerPillBg
            0xFFB91C1C, // dangerPillText
            0xFFEAECEF, // inputBg
            0x1A000000, // inputStroke
            0xFF7EB6E8, // winterSnowColor
            0xFFDDEAF7, // winterFrostFill
            0x557EB6E8, // winterFrostStroke
            0xFF5A6B80  // winterSleighTint
    );

    private OneUiThemePalette(
            boolean isDark,
            int windowBackground, int cardSurface, int cardStroke,
            int secondarySurface, int secondaryStroke,
            int elevatedSurface, int elevatedStroke,
            int textPrimary, int textSecondary, int textTertiary, int divider,
            int accentBlue, int accentBlueSoftBg,
            int switchBarOnBg, int switchBarOffBg,
            int switchTrackOff, int switchStrokeOff, int switchThumbOff,
            int backChevronColor, int floatingBackCircleBg, int floatingBackCircleStroke,
            int topScrimStart, int topScrimEnd, int rippleColor,
            int floatingBarBg, int floatingBarBorder,
            int floatingBarActivePill, int floatingBarActiveBorder,
            int floatingBarIconTint, int floatingBarActiveIconTint,
            int toolbarPillBg, int toolbarPillStroke,
            int iconContainerBg, int iconTint,
            int codeViewerBg, int codeViewerText,
            int successPillBg, int successPillText,
            int warningPillBg, int warningPillText,
            int dangerPillBg, int dangerPillText,
            int inputBg, int inputStroke,
            int winterSnowColor, int winterFrostFill,
            int winterFrostStroke, int winterSleighTint) {
        this.isDark = isDark;
        this.windowBackground = windowBackground;
        this.cardSurface = cardSurface;
        this.cardStroke = cardStroke;
        this.secondarySurface = secondarySurface;
        this.secondaryStroke = secondaryStroke;
        this.elevatedSurface = elevatedSurface;
        this.elevatedStroke = elevatedStroke;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.textTertiary = textTertiary;
        this.divider = divider;
        this.accentBlue = accentBlue;
        this.accentBlueSoftBg = accentBlueSoftBg;
        this.switchBarOnBg = switchBarOnBg;
        this.switchBarOffBg = switchBarOffBg;
        this.switchTrackOff = switchTrackOff;
        this.switchStrokeOff = switchStrokeOff;
        this.switchThumbOff = switchThumbOff;
        this.backChevronColor = backChevronColor;
        this.floatingBackCircleBg = floatingBackCircleBg;
        this.floatingBackCircleStroke = floatingBackCircleStroke;
        this.topScrimStart = topScrimStart;
        this.topScrimEnd = topScrimEnd;
        this.rippleColor = rippleColor;
        this.floatingBarBg = floatingBarBg;
        this.floatingBarBorder = floatingBarBorder;
        this.floatingBarActivePill = floatingBarActivePill;
        this.floatingBarActiveBorder = floatingBarActiveBorder;
        this.floatingBarIconTint = floatingBarIconTint;
        this.floatingBarActiveIconTint = floatingBarActiveIconTint;
        this.toolbarPillBg = toolbarPillBg;
        this.toolbarPillStroke = toolbarPillStroke;
        this.iconContainerBg = iconContainerBg;
        this.iconTint = iconTint;
        this.codeViewerBg = codeViewerBg;
        this.codeViewerText = codeViewerText;
        this.successPillBg = successPillBg;
        this.successPillText = successPillText;
        this.warningPillBg = warningPillBg;
        this.warningPillText = warningPillText;
        this.dangerPillBg = dangerPillBg;
        this.dangerPillText = dangerPillText;
        this.inputBg = inputBg;
        this.inputStroke = inputStroke;
        this.winterSnowColor = winterSnowColor;
        this.winterFrostFill = winterFrostFill;
        this.winterFrostStroke = winterFrostStroke;
        this.winterSleighTint = winterSleighTint;
    }

    public static OneUiThemePalette dark() {
        return DARK;
    }

    public static OneUiThemePalette light() {
        return LIGHT;
    }

    public static boolean resolveDarkTheme(int mode, boolean systemIsDark) {
        if (mode == THEME_LIGHT) return false;
        if (mode == THEME_DARK) return true;
        return systemIsDark;
    }

    public static boolean isSystemDark(Context ctx) {
        if (ctx == null || ctx.getResources() == null) return true;
        Configuration cfg = ctx.getResources().getConfiguration();
        if (cfg == null) return true;
        return (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static OneUiThemePalette of(Context ctx) {
        return isSystemDark(ctx) ? DARK : LIGHT;
    }

    public static int computeSystemBarsAppearance(boolean isDark, int lightMask) {
        return isDark ? 0 : lightMask;
    }

    public static void applySystemBarAppearance(Window window, OneUiThemePalette palette) {
        if (window == null || palette == null) return;
        try {
            final View decorView = window.getDecorView();
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                    | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
                window.setStatusBarColor(Color.TRANSPARENT);
                window.setNavigationBarColor(Color.TRANSPARENT);
                applyInsetsControllerAppearance(window, decorView, palette.isDark);
            } else if (decorView != null) {
                int vis = decorView.getSystemUiVisibility();
                int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                if (palette.isDark) {
                    vis &= ~lightFlags;
                } else {
                    vis |= lightFlags;
                }
                decorView.setSystemUiVisibility(vis);
            }
        } catch (Throwable ignored) {}
    }

    public static void applyDialogSystemBarAppearance(final Window window, final OneUiThemePalette palette) {
        if (window == null || palette == null) return;
        try {
            final View decorView = window.getDecorView();
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                    | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            if (Build.VERSION.SDK_INT >= 30) {
                applyInsetsControllerAppearance(window, decorView, palette.isDark);
                if (decorView != null) {
                    decorView.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                applyInsetsControllerAppearance(window, decorView, palette.isDark);
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            } else if (decorView != null) {
                int vis = decorView.getSystemUiVisibility();
                int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                if (palette.isDark) {
                    vis &= ~lightFlags;
                } else {
                    vis |= lightFlags;
                }
                decorView.setSystemUiVisibility(vis);
            }
        } catch (Throwable ignored) {}
    }

    private static void applyInsetsControllerAppearance(Window window, View decorView, boolean isDark) {
        if (Build.VERSION.SDK_INT < 30) return;
        WindowInsetsController ctrl = window.getInsetsController();
        if (ctrl == null && decorView != null) {
            ctrl = decorView.getWindowInsetsController();
        }
        if (ctrl != null) {
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            ctrl.setSystemBarsAppearance(computeSystemBarsAppearance(isDark, mask), mask);
        }
    }
}
