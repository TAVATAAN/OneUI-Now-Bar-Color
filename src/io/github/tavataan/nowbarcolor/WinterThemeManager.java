package io.github.tavataan.nowbarcolor;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Centralized seasonal winter theme controller.
 * Toggle individual seasonal effects cleanly from this single configuration point.
 */
public final class WinterThemeManager {

    public static final boolean IS_WINTER_EFFECT_ENABLED = true;
    public static final boolean ENABLE_SANTA_SLEIGH = true;
    public static final boolean ENABLE_SNOWMEN_PARADE = true;

    private WinterThemeManager() {
    }

    public static boolean areSystemAnimationsEnabled(Context context) {
        if (context == null) {
            return true;
        }
        try {
            ContentResolver cr = context.getContentResolver();
            if (cr == null) {
                return true;
            }
            return Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f) > 0f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean isSantaSleighActive(Context context) {
        return IS_WINTER_EFFECT_ENABLED
                && ENABLE_SANTA_SLEIGH
                && areSystemAnimationsEnabled(context);
    }

    public static boolean isSnowmenParadeActive(Context context) {
        return IS_WINTER_EFFECT_ENABLED
                && ENABLE_SNOWMEN_PARADE
                && areSystemAnimationsEnabled(context);
    }

    public static SantaSleighBackgroundView createSantaSleighBackground(Context context) {
        if (!IS_WINTER_EFFECT_ENABLED || !ENABLE_SANTA_SLEIGH || context == null) {
            return null;
        }
        return new SantaSleighBackgroundView(context);
    }

    /**
     * Attaches a non-interactive vector snowfall overlay above all screens inside {@code rootFrame}.
     */
    public static SnowfallOverlayView attachSnowfall(FrameLayout rootFrame) {
        if (!IS_WINTER_EFFECT_ENABLED || rootFrame == null) {
            return null;
        }
        Context ctx = rootFrame.getContext();
        SnowfallOverlayView snow = new SnowfallOverlayView(ctx);
        float zPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 24f, ctx.getResources().getDisplayMetrics());
        snow.setOutlineProvider(null);
        snow.setTranslationZ(zPx);
        rootFrame.addView(snow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return snow;
    }

    /**
     * Attaches a single continuous {@link SnowmenParadeView} at {@code translationZPx}
     * above base/detail pages and strictly below floating navigation pills.
     */
    public static SnowmenParadeView attachSnowmenParade(FrameLayout container, float translationZPx) {
        if (!IS_WINTER_EFFECT_ENABLED || !ENABLE_SNOWMEN_PARADE || container == null) {
            return null;
        }
        SnowmenParadeView parade = new SnowmenParadeView(container.getContext());
        parade.setOutlineProvider(null);
        parade.setElevation(0f);
        parade.setTranslationZ(translationZPx);
        container.addView(parade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return parade;
    }

    public static void applyFrostToFirstIsland(View cardView, float cornerRadiusPx) {
        if (cardView == null) {
            return;
        }
        if (!IS_WINTER_EFFECT_ENABLED) {
            SeasonalFrostHelper.clear(cardView);
            return;
        }
        SeasonalFrostHelper.applyToFirstIsland(cardView, cornerRadiusPx);
    }
}
