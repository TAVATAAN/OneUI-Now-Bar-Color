package io.github.tavataan.nowbarcolor;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Compact, permanently-extended Samsung One UI 8.5 side Navigation Rail for MEDIUM and EXPANDED
 * window classes. Sizes itself and its active selection pill snugly around its icon+label content
 * without a hamburger toggle button.
 */
public class OneUiNavigationRail extends LinearLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(int tabIndex);
    }

    private static final long ANIM_DURATION_MS = 240L;
    private static final float ACTIVE_ALPHA = 1.0f;
    private static final float INACTIVE_ALPHA = 0.62f;
    private static final PathInterpolator ONE_UI_EASING =
            new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);

    private final float density;
    private final int itemHeightPx;
    private final int itemGapPx;
    private final int iconSizePx;

    private final LinearLayout contentColumn;
    private final FrameLayout itemsHost;
    private final View selectionPill;
    private final LinearLayout slotsCol;
    private final LinearLayout[] itemRows = new LinearLayout[2];
    private final ImageView[] itemIcons = new ImageView[2];
    private final TextView[] itemLabels = new TextView[2];

    private final OneUiThemePalette palette;
    private int selectedTab = 0;
    private int insetLeftPx = 0;
    private int insetTopPx = 0;
    private int insetBottomPx = 0;

    private ValueAnimator slideAnimator;
    private OnTabSelectedListener tabListener;

    public OneUiNavigationRail(Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.palette = OneUiThemePalette.of(context);
        this.itemHeightPx = dp(44);
        this.itemGapPx = dp(8);
        this.iconSizePx = dp(22);

        setOrientation(HORIZONTAL);
        setBackgroundColor(palette.windowBackground);
        setClipChildren(true);
        setClipToPadding(true);

        contentColumn = new LinearLayout(context);
        contentColumn.setOrientation(VERTICAL);
        contentColumn.setClipChildren(true);
        contentColumn.setClipToPadding(true);
        addView(contentColumn, new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        itemsHost = new FrameLayout(context);
        contentColumn.addView(itemsHost, new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        selectionPill = new View(context);
        selectionPill.setBackground(createActivePillDrawable());
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(
                dp(96), itemHeightPx, Gravity.TOP | Gravity.START);
        itemsHost.addView(selectionPill, pillLp);

        slotsCol = new LinearLayout(context);
        slotsCol.setOrientation(VERTICAL);
        slotsCol.addOnLayoutChangeListener(new OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(
                    View v, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (slideAnimator == null || !slideAnimator.isRunning()) {
                    syncPillGeometry(selectedTab);
                }
            }
        });
        itemsHost.addView(slotsCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String[] iconNames = new String[]{"ic_tab_global_sphere", "ic_tab_individual_brush"};
        String pkgName = context.getPackageName();

        for (int i = 0; i < 2; i++) {
            final int tabIndex = i;
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), 0, dp(14), 0);
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(createPillRipple());

            ImageView icon = new ImageView(context);
            int resId = context.getResources().getIdentifier(iconNames[i], "drawable", pkgName);
            if (resId == 0) {
                resId = context.getResources().getIdentifier(
                        iconNames[i], "drawable", ProcessRestartGuard.MODULE_PACKAGE);
            }
            if (resId != 0) {
                icon.setImageResource(resId);
            }
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LayoutParams iconLp = new LayoutParams(iconSizePx, iconSizePx);
            iconLp.rightMargin = dp(8);
            row.addView(icon, iconLp);

            TextView label = new TextView(context);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setMaxWidth(dp(120));
            row.addView(label, new LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            row.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (selectedTab != tabIndex) {
                        setSelectedTab(tabIndex, true);
                    }
                    if (tabListener != null) {
                        tabListener.onTabSelected(tabIndex);
                    }
                }
            });

            LayoutParams rowLp = new LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, itemHeightPx);
            if (i > 0) {
                rowLp.topMargin = itemGapPx;
            }
            slotsCol.addView(row, rowLp);
            itemRows[i] = row;
            itemIcons[i] = icon;
            itemLabels[i] = label;
        }

        syncColumnPadding();
        applyImmediateTabState(0);
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        this.tabListener = listener;
    }

    public void updateLabels(String tab0Text, String tab1Text) {
        itemLabels[0].setText(tab0Text);
        itemLabels[1].setText(tab1Text);
        itemRows[0].setContentDescription(tab0Text);
        itemRows[1].setContentDescription(tab1Text);
        applyItemVisualState(0, selectedTab == 0, false);
        applyItemVisualState(1, selectedTab == 1, false);
        requestLayout();
        post(new Runnable() {
            @Override
            public void run() {
                if (slideAnimator == null || !slideAnimator.isRunning()) {
                    syncPillGeometry(selectedTab);
                }
            }
        });
    }

    public void applySystemInsets(int left, int top, int bottom) {
        if (insetLeftPx == left && insetTopPx == top && insetBottomPx == bottom) {
            return;
        }
        insetLeftPx = Math.max(0, left);
        insetTopPx = Math.max(0, top);
        insetBottomPx = Math.max(0, bottom);
        syncColumnPadding();
        requestLayout();
    }

    public void setSelectedTab(int tabIndex, boolean animate) {
        int clamped = (tabIndex == 1) ? 1 : 0;
        boolean changed = (clamped != selectedTab);
        selectedTab = clamped;

        if (!animate || !changed) {
            if (slideAnimator != null) {
                slideAnimator.cancel();
                slideAnimator = null;
            }
            applyImmediateTabState(clamped);
            return;
        }

        if (slideAnimator != null) {
            slideAnimator.cancel();
        }
        final float startY = selectionPill.getTranslationY();
        final float targetY = targetTranslationY(clamped);
        final int startW = selectionPill.getWidth() > 0
                ? selectionPill.getWidth()
                : resolveRowWidthPx(clamped == 1 ? 0 : 1);
        final int targetW = resolveRowWidthPx(clamped);

        slideAnimator = ValueAnimator.ofFloat(0f, 1f);
        slideAnimator.setDuration(ANIM_DURATION_MS);
        slideAnimator.setInterpolator(ONE_UI_EASING);
        slideAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float f = (Float) animation.getAnimatedValue();
                selectionPill.setTranslationY(startY + (targetY - startY) * f);
                ViewGroup.LayoutParams lp = selectionPill.getLayoutParams();
                if (lp != null) {
                    int w = Math.round(startW + (targetW - startW) * f);
                    if (lp.width != w) {
                        lp.width = w;
                        selectionPill.setLayoutParams(lp);
                    }
                }
            }
        });
        slideAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                syncPillGeometry(selectedTab);
            }
        });
        slideAnimator.start();

        for (int i = 0; i < 2; i++) {
            applyItemVisualState(i, i == clamped, true);
        }
    }

    private void syncColumnPadding() {
        contentColumn.setPadding(
                insetLeftPx + dp(10),
                insetTopPx + dp(18),
                dp(10),
                insetBottomPx + dp(16));
    }

    private void applyImmediateTabState(int activeIndex) {
        for (int i = 0; i < 2; i++) {
            applyItemVisualState(i, i == activeIndex, false);
        }
        syncPillGeometry(activeIndex);
    }

    private void syncPillGeometry(int index) {
        selectionPill.setTranslationY(targetTranslationY(index));
        int w = resolveRowWidthPx(index);
        ViewGroup.LayoutParams lp = selectionPill.getLayoutParams();
        if (lp != null && lp.width != w) {
            lp.width = w;
            selectionPill.setLayoutParams(lp);
        }
    }

    private int resolveRowWidthPx(int index) {
        LinearLayout row = itemRows[index];
        if (row.getWidth() > 0) {
            return row.getWidth();
        }
        if (row.getMeasuredWidth() > 0) {
            return row.getMeasuredWidth();
        }
        CharSequence text = itemLabels[index].getText();
        float textW = (text != null && text.length() > 0)
                ? itemLabels[index].getPaint().measureText(text, 0, text.length())
                : dp(48);
        return Math.round(dp(12) + iconSizePx + dp(8) + Math.min(textW, dp(120)) + dp(14));
    }

    private void applyItemVisualState(int index, boolean active, boolean animate) {
        itemRows[index].setSelected(active);
        ImageView icon = itemIcons[index];
        TextView label = itemLabels[index];
        if (palette.isDark) {
            icon.clearColorFilter();
        } else {
            icon.setColorFilter(active ? palette.floatingBarActiveIconTint : palette.floatingBarIconTint);
        }
        label.setTextColor(active
                ? (palette.isDark ? palette.textPrimary : palette.accentBlue)
                : palette.textSecondary);
        label.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));

        float targetAlpha = active ? ACTIVE_ALPHA : INACTIVE_ALPHA;
        float targetScale = active ? 1.0f : 0.94f;
        if (animate) {
            icon.animate()
                    .alpha(targetAlpha)
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .setDuration(ANIM_DURATION_MS)
                    .setInterpolator(ONE_UI_EASING)
                    .start();
        } else {
            icon.animate().cancel();
            icon.setAlpha(targetAlpha);
            icon.setScaleX(targetScale);
            icon.setScaleY(targetScale);
        }
    }

    private float targetTranslationY(int tabIndex) {
        if (tabIndex == 1 && itemRows[1] != null && itemRows[1].getTop() > 0) {
            return itemRows[1].getTop();
        }
        return tabIndex == 1 ? (itemHeightPx + itemGapPx) : 0f;
    }

    private GradientDrawable createActivePillDrawable() {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(palette.floatingBarActivePill);
        gd.setCornerRadius(itemHeightPx * 0.5f);
        gd.setStroke(Math.max(1, dp(1)), palette.floatingBarActiveBorder);
        return gd;
    }

    private RippleDrawable createPillRipple() {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(itemHeightPx * 0.5f);
        return new RippleDrawable(ColorStateList.valueOf(palette.rippleColor), null, mask);
    }

    private int dp(float v) {
        return Math.round(v * (density > 0f ? density : 3f));
    }
}
