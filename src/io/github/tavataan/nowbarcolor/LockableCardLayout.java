package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/**
 * Section card container that dims to disabled One UI opacity and intercepts all
 * descendant touch/focus interactions while locked (leaving parent vertical scrolling intact).
 */
final class LockableCardLayout extends LinearLayout {

    private boolean mLocked = false;
    private boolean mLockStyleInitialized = false;

    LockableCardLayout(Context context) {
        super(context);
        setOrientation(VERTICAL);
    }

    boolean isLocked() {
        return mLocked;
    }

    void setLocked(boolean locked, OneUiThemePalette theme, int cornerRadiusPx) {
        if (theme == null) return;
        setLocked(locked, theme, cornerRadiusPx, theme.cardSurface, theme.cardStroke);
    }

    void setLocked(
            boolean locked,
            OneUiThemePalette theme,
            int cornerRadiusPx,
            int normalFill,
            int normalStroke) {
        if (theme == null) return;
        if (mLockStyleInitialized && mLocked == locked) {
            return;
        }
        mLockStyleInitialized = true;
        mLocked = locked;
        if (locked) {
            setAlpha(0.35f);
            setBackground(createRoundRect(
                    theme.isDark ? 0xFF101012 : theme.secondarySurface,
                    cornerRadiusPx,
                    1,
                    theme.isDark ? 0xFF202022 : theme.cardStroke));
            setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        } else {
            setAlpha(1.0f);
            setBackground(createRoundRect(normalFill, cornerRadiusPx, 1, normalStroke));
            setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        return mLocked || super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return mLocked || super.onTouchEvent(event);
    }

    private static GradientDrawable createRoundRect(
            int fill, int radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) {
            d.setStroke(strokeWidthPx, strokeColor);
        }
        return d;
    }
}
