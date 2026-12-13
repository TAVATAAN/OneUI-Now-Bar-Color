package io.github.tavataan.nowbarcolor;

import android.view.View;

import java.util.WeakHashMap;

/**
 * Helper attaching vector {@link IslandFrostDrawable} cleanly via {@link android.view.ViewOverlay}
 * to the top edge of the first island card on each screen without duplicating views or leaking listeners.
 */
public final class SeasonalFrostHelper {

    private static final class FrostBinding {
        final IslandFrostDrawable drawable;
        final View.OnLayoutChangeListener layoutListener;

        FrostBinding(IslandFrostDrawable drawable, View.OnLayoutChangeListener layoutListener) {
            this.drawable = drawable;
            this.layoutListener = layoutListener;
        }
    }

    private static final WeakHashMap<View, FrostBinding> BINDINGS = new WeakHashMap<>();

    private SeasonalFrostHelper() {
    }

    public static void applyToFirstIsland(final View cardView, float cornerRadiusPx) {
        if (cardView == null) {
            return;
        }
        clear(cardView);
        if (!WinterThemeManager.IS_WINTER_EFFECT_ENABLED) {
            return;
        }

        float density = cardView.getResources().getDisplayMetrics().density;
        boolean isDark = OneUiThemePalette.of(cardView.getContext()).isDark;
        final IslandFrostDrawable frost = new IslandFrostDrawable(density, cornerRadiusPx, isDark);
        if (cardView.getWidth() > 0 && cardView.getHeight() > 0) {
            frost.setBounds(0, 0, cardView.getWidth(), cardView.getHeight());
        }
        cardView.getOverlay().add(frost);

        View.OnLayoutChangeListener listener = new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(
                    View v, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                int w = Math.max(0, right - left);
                int h = Math.max(0, bottom - top);
                frost.setBounds(0, 0, w, h);
            }
        };
        cardView.addOnLayoutChangeListener(listener);

        synchronized (BINDINGS) {
            BINDINGS.put(cardView, new FrostBinding(frost, listener));
        }
    }

    public static void clear(View cardView) {
        if (cardView == null) {
            return;
        }
        FrostBinding prev;
        synchronized (BINDINGS) {
            prev = BINDINGS.remove(cardView);
        }
        if (prev != null) {
            cardView.removeOnLayoutChangeListener(prev.layoutListener);
            cardView.getOverlay().remove(prev.drawable);
        }
    }
}
