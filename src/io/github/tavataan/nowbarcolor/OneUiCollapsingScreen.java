package io.github.tavataan.nowbarcolor;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Reusable One UI 8.5 3-phase collapsing header screen in pure Java Views.
 *
 * <p>Uses a single {@link ScrollView} with a top spacer and overlayed header layers so
 * scroll-driven updates only mutate layer properties (translation/alpha/scale) at 120 fps
 * with zero per-frame allocations or layout passes.</p>
 */
public class OneUiCollapsingScreen extends FrameLayout {

    private static final float EXPANDED_SCREEN_FRACTION = 0.36f;
    private static final float MIN_EXPANDED_DP = 190f;
    private static final float MAX_EXPANDED_DP = 310f;
    private static final float COLLAPSED_BAR_DP = 56f;
    private static final float FLOATING_ENTER_DP = 18f;
    private static final float FLOATING_EXIT_DP = 10f;
    private static final long FLOATING_ANIM_MS = 190L;

    private final float density;
    private final int collapsedBarHeightPx;
    private final int floatingEnterPx;
    private final int floatingExitPx;
    private final PathInterpolator floatingEasing = new PathInterpolator(0.22f, 0.25f, 0.0f, 1.0f);

    private final OneUiScrollView scrollView;
    private final LinearLayout scrollRoot;
    private final View topSpacer;
    private final LinearLayout contentContainer;

    private final View topScrim;
    private final FrameLayout largeTitleLayer;
    private final TextView largeTitleView;
    private final Rect hatTextBounds = new Rect();
    private Drawable titleHatDrawable;
    private TitleHatSpec titleHatSpec;
    private String pairSeedKey;
    private Drawable pairFirstDrawable;
    private TitleHatSpec pairFirstSpec;
    private Drawable pairSecondDrawable;
    private TitleHatSpec pairSecondSpec;
    private int[] pairCharIndices;
    private final LinearLayout toolbarLayer;
    private final FrameLayout backButton;
    private final View backCircleBg;
    private final TextView smallTitleView;
    private final LinearLayout toolbarEndContainer;

    private int insetLeft = 0;
    private int insetTop = 0;
    private int insetRight = 0;
    private int insetBottom = 0;
    private int extraBottomPaddingPx;

    private int expandedHeaderHeightPx;
    private int collapseRangePx;
    private int contentMaxWidthPx = 0;
    private boolean showBackButton = true;
    private boolean isFloatingMode = false;
    private boolean smallTitleAnimating = false;
    private Runnable onBackClickListener;
    private OneUiThemePalette palette;
    private final View backChevronView;

    public OneUiCollapsingScreen(Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.collapsedBarHeightPx = dp(COLLAPSED_BAR_DP);
        this.floatingEnterPx = dp(FLOATING_ENTER_DP);
        this.floatingExitPx = dp(FLOATING_EXIT_DP);
        this.extraBottomPaddingPx = dp(28);

        int initHeightPx = resolveWindowHeightPx(context);
        this.expandedHeaderHeightPx = computeAdaptiveExpandedHeaderHeightPx(initHeightPx, density);
        this.collapseRangePx = Math.max(0, expandedHeaderHeightPx - collapsedBarHeightPx);

        this.palette = OneUiThemePalette.of(context);
        setBackgroundColor(palette.windowBackground);
        setClipChildren(false);
        setClipToPadding(false);
        setClickable(true);
        setFocusable(true);

        // 0. Winter background Santa sleigh layer (strictly behind scroll content & islands)
        SantaSleighBackgroundView santaBg = WinterThemeManager.createSantaSleighBackground(context);
        if (santaBg != null) {
            addView(santaBg, new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // 1. Single ScrollView hosting top spacer + scrollable content
        scrollView = new OneUiScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setClipToPadding(false);
        scrollView.setBackgroundColor(0x00000000);
        scrollView.setVerticalScrollBarEnabled(true);

        scrollRoot = new LinearLayout(context);
        scrollRoot.setOrientation(LinearLayout.VERTICAL);

        topSpacer = new View(context);
        scrollRoot.addView(topSpacer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, expandedHeaderHeightPx));

        contentContainer = new LinearLayout(context);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        scrollRoot.addView(contentContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scrollView.addView(scrollRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scrollView, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 2. Top gradient scrim for Phase 3 deep scroll
        topScrim = new View(context);
        topScrim.setClickable(false);
        topScrim.setFocusable(false);
        topScrim.setAlpha(0f);
        topScrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{palette.topScrimStart, palette.topScrimEnd}));
        addView(topScrim, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(68), Gravity.TOP));

        // 3. Large centered title layer (Phase 1 -> fades out in Phase 2)
        largeTitleLayer = new FrameLayout(context) {
            @Override
            protected void dispatchDraw(Canvas canvas) {
                super.dispatchDraw(canvas);
                drawLargeTitleHat(canvas);
            }
        };
        largeTitleLayer.setClickable(false);
        largeTitleLayer.setFocusable(false);
        largeTitleLayer.setClipChildren(false);
        largeTitleLayer.setClipToPadding(false);

        largeTitleView = new TextView(context);
        largeTitleView.setTextColor(palette.textPrimary);
        largeTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 35f);
        largeTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        largeTitleView.setGravity(Gravity.CENTER);
        largeTitleView.setMaxLines(2);
        largeTitleView.setEllipsize(TextUtils.TruncateAt.END);
        largeTitleView.setPadding(dp(24), 0, dp(24), 0);
        largeTitleLayer.addView(largeTitleView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        addView(largeTitleLayer, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, collapseRangePx),
                Gravity.TOP));

        // 4. Fixed-height 56dp toolbar translated smoothly between Phase 1 and Phase 2/3
        toolbarLayer = new LinearLayout(context);
        toolbarLayer.setOrientation(LinearLayout.HORIZONTAL);
        toolbarLayer.setGravity(Gravity.CENTER_VERTICAL);
        toolbarLayer.setClipChildren(false);
        toolbarLayer.setClipToPadding(false);

        backButton = new FrameLayout(context);
        backButton.setClickable(true);
        backButton.setFocusable(true);
        GradientDrawable backRippleMask = new GradientDrawable();
        backRippleMask.setShape(GradientDrawable.OVAL);
        backRippleMask.setColor(0xFFFFFFFF);
        backButton.setBackground(new RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor), null, backRippleMask));

        backCircleBg = new View(context);
        GradientDrawable circleGd = new GradientDrawable();
        circleGd.setShape(GradientDrawable.OVAL);
        circleGd.setColor(palette.floatingBackCircleBg);
        circleGd.setStroke(dp(1), palette.floatingBackCircleStroke);
        backCircleBg.setBackground(circleGd);
        backCircleBg.setElevation(dp(palette.isDark ? 6 : 4));
        backCircleBg.setAlpha(0f);
        backCircleBg.setScaleX(0.92f);
        backCircleBg.setScaleY(0.92f);
        backButton.addView(backCircleBg, new FrameLayout.LayoutParams(
                dp(40), dp(40), Gravity.CENTER));

        backChevronView = new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float cx = getWidth() * 0.5f;
                float cy = getHeight() * 0.5f;
                float arm = dp(6.2f);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2.0f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setColor(palette != null ? palette.backChevronColor : 0xFFFAFAFA);
                path.reset();
                path.moveTo(cx + arm * 0.45f, cy - arm);
                path.lineTo(cx - arm * 0.55f, cy);
                path.lineTo(cx + arm * 0.45f, cy + arm);
                canvas.drawPath(path, paint);
            }
        };
        backChevronView.setOutlineProvider(null);
        backChevronView.setTranslationZ(dp(7));
        backButton.addView(backChevronView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        backButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onBackClickListener != null) {
                    onBackClickListener.run();
                }
            }
        });
        toolbarLayer.addView(backButton, new LinearLayout.LayoutParams(dp(48), dp(48)));

        smallTitleView = new TextView(context);
        smallTitleView.setTextColor(palette.textPrimary);
        smallTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        smallTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        smallTitleView.setMaxLines(1);
        smallTitleView.setEllipsize(TextUtils.TruncateAt.END);
        smallTitleView.setAlpha(0f);
        LinearLayout.LayoutParams smallTitleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        smallTitleLp.leftMargin = dp(4);
        toolbarLayer.addView(smallTitleView, smallTitleLp);

        toolbarEndContainer = new LinearLayout(context);
        toolbarEndContainer.setOrientation(LinearLayout.HORIZONTAL);
        toolbarEndContainer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams endLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        endLp.leftMargin = dp(8);
        toolbarLayer.addView(toolbarEndContainer, endLp);

        addView(toolbarLayer, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, collapsedBarHeightPx, Gravity.TOP));

        largeTitleLayer.setVisibility(collapseRangePx > 0 ? View.VISIBLE : View.GONE);
        syncHeaderGeometryAndPadding();
        applyScrollState(0, false);
    }

    private static int resolveWindowHeightPx(Context context) {
        if (context == null || context.getResources() == null) return 2400;
        float d = context.getResources().getDisplayMetrics().density;
        OneUiWindowLayoutSpec spec = OneUiWindowLayoutSpec.fromContext(context);
        int fromSpec = Math.round(spec.windowHeightDp * (d > 0f ? d : 3f));
        return fromSpec > 0 ? fromSpec : context.getResources().getDisplayMetrics().heightPixels;
    }

    static int computeAdaptiveExpandedHeaderHeightPx(int screenHeightPx, float density) {
        float d = density > 0f ? density : 3f;
        int heightDp = Math.max(1, Math.round(screenHeightPx / d));
        return Math.round(OneUiWindowLayoutSpec.computeExpandedHeaderHeightDp(heightDp) * d);
    }

    static int computeExpandedHeaderHeightPx(int screenHeightPx, float density) {
        float d = density > 0f ? density : 3f;
        int minPx = Math.round(MIN_EXPANDED_DP * d);
        int maxPx = Math.round(MAX_EXPANDED_DP * d);
        int raw = Math.round(screenHeightPx * EXPANDED_SCREEN_FRACTION);
        return Math.max(minPx, Math.min(maxPx, raw));
    }

    static float computeCollapseProgress(int scrollY, int collapseRange) {
        if (collapseRange <= 0) return 1f;
        return Math.max(0f, Math.min(1f, scrollY / (float) collapseRange));
    }

    static float computeLargeTitleAlpha(float progress) {
        if (progress <= 0f) return 1f;
        if (progress >= 0.45f) return 0f;
        return 1f - (progress / 0.45f);
    }

    static float computeSmallTitleAlpha(float progress) {
        if (progress <= 0.55f) return 0f;
        if (progress >= 1.0f) return 1f;
        return (progress - 0.55f) / 0.45f;
    }

    static boolean computeNextFloatingMode(
            boolean currentFloating,
            int deepScrollPx,
            int enterPx,
            int exitPx,
            boolean canScrollPastCollapse) {
        if (!canScrollPastCollapse) return false;
        if (!currentFloating) {
            return deepScrollPx >= enterPx;
        }
        return deepScrollPx > exitPx;
    }

    static int computeSnapTargetScrollY(int scrollY, int collapseRange) {
        if (collapseRange <= 0 || scrollY <= 0 || scrollY >= collapseRange) {
            return -1;
        }
        return (scrollY < collapseRange * 0.5f) ? 0 : collapseRange;
    }

    static boolean shouldAllowExpandOnGestureStart(int startScrollY, int collapseRange, int tolerancePx) {
        return collapseRange <= 0 || startScrollY <= (collapseRange + Math.max(0, tolerancePx));
    }

    static int clampScrollYForTwoStage(int targetScrollY, int collapseRange, boolean allowExpand) {
        if (!allowExpand && collapseRange > 0 && targetScrollY < collapseRange) {
            return collapseRange;
        }
        return targetScrollY;
    }

    public static final class TitleHatSpec {
        public final float widthToCharRatio;
        public final float aspectRatioHeightOverWidth;
        public final float rotationDeg;
        public final float anchorU;
        public final float anchorV;
        public final float charOffsetXRatio;
        public final float charOffsetYRatio;

        public TitleHatSpec(
                float widthToCharRatio,
                float aspectRatioHeightOverWidth,
                float rotationDeg,
                float anchorU,
                float anchorV,
                float charOffsetXRatio,
                float charOffsetYRatio) {
            this.widthToCharRatio = widthToCharRatio;
            this.aspectRatioHeightOverWidth = aspectRatioHeightOverWidth;
            this.rotationDeg = rotationDeg;
            this.anchorU = anchorU;
            this.anchorV = anchorV;
            this.charOffsetXRatio = charOffsetXRatio;
            this.charOffsetYRatio = charOffsetYRatio;
        }
    }

    static final class HatPlacement {
        final int widthPx;
        final int heightPx;
        final int leftPx;
        final int topPx;
        final float pivotX;
        final float pivotY;
        final float rotationDeg;

        HatPlacement(
                int widthPx,
                int heightPx,
                int leftPx,
                int topPx,
                float pivotX,
                float pivotY,
                float rotationDeg) {
            this.widthPx = widthPx;
            this.heightPx = heightPx;
            this.leftPx = leftPx;
            this.topPx = topPx;
            this.pivotX = pivotX;
            this.pivotY = pivotY;
            this.rotationDeg = rotationDeg;
        }
    }

    static HatPlacement computeTitleHatLayout(
            float glyphLeft,
            float glyphTop,
            float glyphWidth,
            float glyphHeight,
            TitleHatSpec spec) {
        return computeTitleDecorationLayout(glyphLeft, glyphTop, glyphWidth, glyphHeight, glyphWidth, spec);
    }

    static HatPlacement computeTitleDecorationLayout(
            float glyphLeft,
            float glyphTop,
            float glyphWidth,
            float glyphHeight,
            float scaleWidthBasis,
            TitleHatSpec spec) {
        if (spec == null || glyphWidth <= 0f || glyphHeight <= 0f || scaleWidthBasis <= 0f) {
            return null;
        }
        int hatW = Math.max(1, Math.round(scaleWidthBasis * spec.widthToCharRatio));
        int hatH = Math.max(1, Math.round(hatW * spec.aspectRatioHeightOverWidth));
        float pivotX = hatW * spec.anchorU;
        float pivotY = hatH * spec.anchorV;
        int leftPx = Math.round((glyphLeft + glyphWidth * spec.charOffsetXRatio) - pivotX);
        int topPx = Math.round((glyphTop + glyphHeight * spec.charOffsetYRatio) - pivotY);
        return new HatPlacement(hatW, hatH, leftPx, topPx, pivotX, pivotY, spec.rotationDeg);
    }

    static int[] pickTwoRandomLetterIndices(String title, String seedKey) {
        if (title == null || title.isEmpty()) {
            return new int[0];
        }
        List<Integer> letters = new ArrayList<>();
        for (int i = 0; i < title.length(); i++) {
            if (Character.isLetter(title.charAt(i))) {
                letters.add(i);
            }
        }
        if (letters.isEmpty()) {
            return new int[0];
        }
        long hash = 0xcbf29ce484222325L;
        if (seedKey != null) {
            for (int i = 0; i < seedKey.length(); i++) {
                hash ^= seedKey.charAt(i);
                hash *= 0x100000001b3L;
            }
        }
        hash ^= '|';
        hash *= 0x100000001b3L;
        for (int i = 0; i < title.length(); i++) {
            hash ^= title.charAt(i);
            hash *= 0x100000001b3L;
        }
        Random rnd = new Random(hash);
        int first = letters.get(rnd.nextInt(letters.size()));
        if (letters.size() == 1) {
            return new int[]{first};
        }
        List<Integer> far = new ArrayList<>();
        for (int idx : letters) {
            if (Math.abs(idx - first) >= 3) {
                far.add(idx);
            }
        }
        if (far.isEmpty()) {
            for (int idx : letters) {
                if (Math.abs(idx - first) >= 2) {
                    far.add(idx);
                }
            }
        }
        if (far.isEmpty()) {
            for (int idx : letters) {
                if (idx != first) {
                    far.add(idx);
                }
            }
        }
        int second = far.get(rnd.nextInt(far.size()));
        return new int[]{first, second};
    }

    private Drawable loadMutableDrawableByName(String drawableName) {
        if (drawableName == null || drawableName.isEmpty()) {
            return null;
        }
        Context ctx = getContext();
        int resId = ctx.getResources().getIdentifier(drawableName, "drawable", ctx.getPackageName());
        if (resId == 0) {
            resId = ctx.getResources().getIdentifier(
                    drawableName, "drawable", ProcessRestartGuard.MODULE_PACKAGE);
        }
        if (resId == 0) {
            return null;
        }
        Drawable loaded = ctx.getResources().getDrawable(resId, ctx.getTheme());
        return (loaded != null) ? loaded.mutate() : null;
    }

    public void setTitleFirstLetterHat(String drawableName, TitleHatSpec spec) {
        this.titleHatSpec = spec;
        this.titleHatDrawable = (spec != null) ? loadMutableDrawableByName(drawableName) : null;
        largeTitleLayer.invalidate();
    }

    public void setTitleRandomFestivePair(
            String seedKey,
            String firstDrawableName,
            TitleHatSpec firstSpec,
            String secondDrawableName,
            TitleHatSpec secondSpec) {
        this.pairSeedKey = seedKey;
        this.pairFirstSpec = firstSpec;
        this.pairSecondSpec = secondSpec;
        this.pairFirstDrawable = (firstSpec != null) ? loadMutableDrawableByName(firstDrawableName) : null;
        this.pairSecondDrawable = (secondSpec != null) ? loadMutableDrawableByName(secondDrawableName) : null;
        recomputePairCharIndices();
        largeTitleLayer.invalidate();
    }

    private void recomputePairCharIndices() {
        if (pairFirstDrawable == null && pairSecondDrawable == null) {
            pairCharIndices = null;
            return;
        }
        CharSequence cs = largeTitleView.getText();
        String text = cs != null ? cs.toString() : "";
        pairCharIndices = pickTwoRandomLetterIndices(text, pairSeedKey);
    }

    private void drawLargeTitleHat(Canvas canvas) {
        if (canvas == null) {
            return;
        }
        CharSequence cs = largeTitleView.getText();
        Layout layout = largeTitleView.getLayout();
        if (cs == null || cs.length() == 0 || layout == null || layout.getLineCount() <= 0) {
            return;
        }
        String text = cs.toString();

        if (this.titleHatDrawable != null && this.titleHatSpec != null) {
            drawDecorationAtChar(canvas, layout, text, 0, this.titleHatDrawable, this.titleHatSpec, false);
        }
        if (pairCharIndices != null) {
            if (pairCharIndices.length >= 1 && pairFirstDrawable != null && pairFirstSpec != null) {
                drawDecorationAtChar(canvas, layout, text, pairCharIndices[0], pairFirstDrawable, pairFirstSpec, true);
            }
            if (pairCharIndices.length >= 2 && pairSecondDrawable != null && pairSecondSpec != null) {
                drawDecorationAtChar(canvas, layout, text, pairCharIndices[1], pairSecondDrawable, pairSecondSpec, true);
            }
        }
    }

    private void drawDecorationAtChar(
            Canvas canvas,
            Layout layout,
            String text,
            int charIndex,
            Drawable drawable,
            TitleHatSpec spec,
            boolean useTextSizeFloor) {
        if (charIndex < 0 || charIndex >= text.length()) {
            return;
        }
        int line = layout.getLineForOffset(charIndex);
        if (line < 0 || line >= layout.getLineCount()) {
            return;
        }
        int lineStart = layout.getLineStart(line);
        int visibleEnd = layout.getLineEnd(line) - layout.getEllipsisCount(line);
        if (charIndex < lineStart || charIndex >= visibleEnd) {
            return;
        }
        float charX = (charIndex == 0) ? layout.getLineLeft(0) : layout.getPrimaryHorizontal(charIndex);
        largeTitleView.getPaint().getTextBounds(text, charIndex, charIndex + 1, hatTextBounds);
        float glyphW = Math.max(1f, hatTextBounds.width());
        float glyphH = Math.max(1f, hatTextBounds.height());
        float glyphLeft = largeTitleView.getLeft()
                + largeTitleView.getTotalPaddingLeft()
                + charX
                + hatTextBounds.left;
        float glyphTop = largeTitleView.getTop()
                + largeTitleView.getTotalPaddingTop()
                + layout.getLineBaseline(line)
                + hatTextBounds.top;

        float basisW = useTextSizeFloor
                ? Math.max(glyphW, largeTitleView.getTextSize() * 0.62f)
                : glyphW;
        HatPlacement placement = computeTitleDecorationLayout(glyphLeft, glyphTop, glyphW, glyphH, basisW, spec);
        if (placement == null) {
            return;
        }
        drawable.setBounds(0, 0, placement.widthPx, placement.heightPx);
        canvas.save();
        canvas.translate(placement.leftPx, placement.topPx);
        canvas.rotate(placement.rotationDeg, placement.pivotX, placement.pivotY);
        drawable.draw(canvas);
        canvas.restore();
    }

    public void setTitle(CharSequence title) {
        CharSequence safe = title != null ? title : "";
        largeTitleView.setText(safe);
        smallTitleView.setText(safe);
        if (pairFirstDrawable != null || pairSecondDrawable != null) {
            recomputePairCharIndices();
        }
        if (titleHatSpec != null || pairFirstDrawable != null || pairSecondDrawable != null) {
            largeTitleLayer.invalidate();
        }
    }

    public void setBackContentDescription(CharSequence cd) {
        backButton.setContentDescription(cd);
    }

    public void setOnBackClickListener(Runnable listener) {
        this.onBackClickListener = listener;
    }

    public void setShowBackButton(boolean show) {
        if (this.showBackButton == show) return;
        this.showBackButton = show;
        backButton.setVisibility(show ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams smallLp = (LinearLayout.LayoutParams) smallTitleView.getLayoutParams();
        if (smallLp != null) {
            smallLp.leftMargin = dp(show ? 4 : 12);
            smallTitleView.setLayoutParams(smallLp);
        }
        if (!show) {
            backCircleBg.animate().cancel();
            backCircleBg.setAlpha(0f);
        }
        syncHeaderGeometryAndPadding();
    }

    public LinearLayout getToolbarEndContainer() {
        return toolbarEndContainer;
    }

    public void setExtraBottomPaddingPx(int px) {
        int clamped = Math.max(0, px);
        if (this.extraBottomPaddingPx != clamped) {
            this.extraBottomPaddingPx = clamped;
            syncHeaderGeometryAndPadding();
        }
    }

    public void setContentMaxWidthPx(int maxWidthPx) {
        int clamped = Math.max(0, maxWidthPx);
        if (this.contentMaxWidthPx != clamped) {
            this.contentMaxWidthPx = clamped;
            syncHeaderGeometryAndPadding();
        }
    }

    public int getContentScrollY() {
        return scrollView.getScrollY();
    }

    public void scrollContentTo(int y) {
        scrollView.scrollToProgrammatic(y);
    }

    public LinearLayout getContentContainer() {
        return contentContainer;
    }

    public void setContentView(View view) {
        contentContainer.removeAllViews();
        if (view != null) {
            contentContainer.addView(view);
        }
    }

    public void applySystemInsets(int left, int top, int right, int bottom) {
        if (insetLeft == left && insetTop == top && insetRight == right && insetBottom == bottom) {
            return;
        }
        insetLeft = left;
        insetTop = top;
        insetRight = right;
        insetBottom = bottom;
        syncHeaderGeometryAndPadding();
        applyScrollState(scrollView.getScrollY(), false);
    }

    public void resetScrollToTop() {
        cancelFloatingAnimations();
        isFloatingMode = false;
        smallTitleAnimating = false;
        scrollView.abortFling();
        scrollView.scrollToProgrammatic(0);
        backCircleBg.setAlpha(0f);
        backCircleBg.setScaleX(0.92f);
        backCircleBg.setScaleY(0.92f);
        topScrim.setAlpha(0f);
        toolbarEndContainer.setAlpha(1f);
        toolbarEndContainer.setVisibility(View.VISIBLE);
        applyScrollState(0, false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        boolean sizeUpdated = false;
        if (h > 0 && h != oldh) {
            int nextExpanded = computeAdaptiveExpandedHeaderHeightPx(h, density);
            expandedHeaderHeightPx = nextExpanded;
            collapseRangePx = Math.max(0, expandedHeaderHeightPx - collapsedBarHeightPx);
            largeTitleLayer.setVisibility(collapseRangePx > 0 ? View.VISIBLE : View.GONE);
            sizeUpdated = true;
        }
        if (w != oldw && contentMaxWidthPx > 0) {
            sizeUpdated = true;
        }
        if (sizeUpdated) {
            syncHeaderGeometryAndPadding();
            applyScrollState(scrollView.getScrollY(), false);
        }
    }

    private void syncHeaderGeometryAndPadding() {
        ViewGroup.LayoutParams spacerLp = topSpacer.getLayoutParams();
        int desiredSpacerH = insetTop + expandedHeaderHeightPx;
        if (spacerLp != null && spacerLp.height != desiredSpacerH) {
            spacerLp.height = desiredSpacerH;
            topSpacer.setLayoutParams(spacerLp);
        }

        LayoutParams largeLp = (LayoutParams) largeTitleLayer.getLayoutParams();
        int desiredLargeH = Math.max(1, collapseRangePx);
        if (largeLp != null && (largeLp.height != desiredLargeH || largeLp.topMargin != insetTop)) {
            largeLp.height = desiredLargeH;
            largeLp.topMargin = insetTop;
            largeTitleLayer.setLayoutParams(largeLp);
        }

        LayoutParams scrimLp = (LayoutParams) topScrim.getLayoutParams();
        int desiredScrimH = insetTop + dp(68);
        if (scrimLp != null && scrimLp.height != desiredScrimH) {
            scrimLp.height = desiredScrimH;
            topScrim.setLayoutParams(scrimLp);
        }

        toolbarLayer.setPadding(dp(showBackButton ? 8 : 6) + insetLeft, 0, dp(16) + insetRight, 0);
        int viewportH = getHeight();
        if (viewportH > 0) {
            int minContentH = Math.max(0, viewportH - insetTop - collapsedBarHeightPx);
            if (contentContainer.getMinimumHeight() != minContentH) {
                contentContainer.setMinimumHeight(minContentH);
            }
        }
        int baseSidePad = dp(18);
        int sidePadLeft = baseSidePad;
        int sidePadRight = baseSidePad;
        int viewportW = getWidth();
        if (viewportW > 0 && contentMaxWidthPx > 0) {
            int availW = Math.max(0, viewportW - insetLeft - insetRight);
            if (availW > contentMaxWidthPx) {
                int extra = (availW - contentMaxWidthPx) / 2;
                sidePadLeft = Math.max(baseSidePad, extra);
                sidePadRight = Math.max(baseSidePad, extra);
            }
        }
        contentContainer.setPadding(
                sidePadLeft + insetLeft,
                dp(4),
                sidePadRight + insetRight,
                extraBottomPaddingPx + insetBottom);
    }

    private void applyScrollState(int scrollY, boolean animateFloating) {
        float progress = computeCollapseProgress(scrollY, collapseRangePx);
        int deepScrollPx = Math.max(0, scrollY - collapseRangePx);

        toolbarLayer.setTranslationY(insetTop + (1f - progress) * collapseRangePx);
        largeTitleLayer.setTranslationY(-scrollY * 0.45f);
        largeTitleLayer.setAlpha(computeLargeTitleAlpha(progress));

        int maxScroll = Math.max(0, scrollRoot.getHeight() - scrollView.getHeight());
        boolean canScrollPastCollapse = maxScroll > (collapseRangePx + floatingEnterPx);
        boolean nextFloating = computeNextFloatingMode(
                isFloatingMode, deepScrollPx, floatingEnterPx, floatingExitPx, canScrollPastCollapse);

        if (nextFloating != isFloatingMode) {
            isFloatingMode = nextFloating;
            if (animateFloating) {
                animateFloatingTransition(nextFloating, progress);
            } else {
                cancelFloatingAnimations();
                if (showBackButton) {
                    backCircleBg.setAlpha(nextFloating ? 1f : 0f);
                    backCircleBg.setScaleX(nextFloating ? 1f : 0.92f);
                    backCircleBg.setScaleY(nextFloating ? 1f : 0.92f);
                } else {
                    backCircleBg.setAlpha(0f);
                }
                topScrim.setAlpha(nextFloating ? 1f : 0f);
                toolbarEndContainer.setAlpha(nextFloating ? 0f : 1f);
                toolbarEndContainer.setVisibility(nextFloating ? View.INVISIBLE : View.VISIBLE);
                smallTitleView.setAlpha(nextFloating ? 0f : computeSmallTitleAlpha(progress));
            }
        } else if (!isFloatingMode && !smallTitleAnimating) {
            smallTitleView.setAlpha(computeSmallTitleAlpha(progress));
        }
    }

    private void animateFloatingTransition(final boolean entering, float currentProgress) {
        backCircleBg.animate().cancel();
        topScrim.animate().cancel();
        toolbarEndContainer.animate().setListener(null);
        toolbarEndContainer.animate().cancel();
        smallTitleView.animate().setListener(null);
        smallTitleView.animate().cancel();

        if (showBackButton) {
            backCircleBg.animate()
                    .alpha(entering ? 1f : 0f)
                    .scaleX(entering ? 1f : 0.92f)
                    .scaleY(entering ? 1f : 0.92f)
                    .setDuration(FLOATING_ANIM_MS)
                    .setInterpolator(floatingEasing)
                    .start();
        } else {
            backCircleBg.setAlpha(0f);
        }

        topScrim.animate()
                .alpha(entering ? 1f : 0f)
                .setDuration(FLOATING_ANIM_MS)
                .setInterpolator(floatingEasing)
                .start();

        if (toolbarEndContainer.getChildCount() > 0) {
            if (!entering) {
                toolbarEndContainer.setVisibility(View.VISIBLE);
            }
            toolbarEndContainer.animate()
                    .alpha(entering ? 0f : 1f)
                    .setDuration(FLOATING_ANIM_MS)
                    .setInterpolator(floatingEasing)
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (isFloatingMode) {
                                toolbarEndContainer.setVisibility(View.INVISIBLE);
                            }
                        }
                    })
                    .start();
        }

        smallTitleAnimating = true;
        float targetSmallAlpha = entering ? 0f : computeSmallTitleAlpha(currentProgress);
        smallTitleView.animate()
                .alpha(targetSmallAlpha)
                .setDuration(FLOATING_ANIM_MS)
                .setInterpolator(floatingEasing)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        smallTitleAnimating = false;
                        if (!isFloatingMode) {
                            float p = computeCollapseProgress(scrollView.getScrollY(), collapseRangePx);
                            smallTitleView.setAlpha(computeSmallTitleAlpha(p));
                        }
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        smallTitleAnimating = false;
                    }
                })
                .start();
    }

    private void cancelFloatingAnimations() {
        backCircleBg.animate().cancel();
        topScrim.animate().cancel();
        toolbarEndContainer.animate().setListener(null);
        toolbarEndContainer.animate().cancel();
        smallTitleView.animate().setListener(null);
        smallTitleView.animate().cancel();
    }

    private void snapHeaderIfNeeded() {
        int snapTarget = computeSnapTargetScrollY(scrollView.getScrollY(), collapseRangePx);
        if (snapTarget >= 0) {
            scrollView.smoothScrollTo(0, snapTarget);
        }
    }

    private int dp(float dp) {
        return Math.round(dp * density);
    }

    private final class OneUiScrollView extends ScrollView {
        private boolean touchDown = false;
        private boolean flingActive = false;
        private boolean allowExpandInGesture = true;
        private boolean programmaticScrollBypass = false;
        private final Runnable settleCheckRunnable = new Runnable() {
            @Override
            public void run() {
                if (touchDown) return;
                if (flingActive) {
                    flingActive = false;
                    snapHeaderIfNeeded();
                }
            }
        };

        OneUiScrollView(Context context) {
            super(context);
        }

        void abortFling() {
            flingActive = false;
            removeCallbacks(settleCheckRunnable);
        }

        void scrollToProgrammatic(int y) {
            programmaticScrollBypass = true;
            try {
                scrollTo(0, Math.max(0, y));
            } finally {
                programmaticScrollBypass = false;
            }
            allowExpandInGesture = shouldAllowExpandOnGestureStart(getScrollY(), collapseRangePx, dp(4));
        }

        @Override
        public void scrollTo(int x, int y) {
            if (!programmaticScrollBypass) {
                y = clampScrollYForTwoStage(y, collapseRangePx, allowExpandInGesture);
            }
            super.scrollTo(x, y);
        }

        @Override
        protected boolean overScrollBy(
                int deltaX, int deltaY,
                int scrollX, int scrollY,
                int scrollRangeX, int scrollRangeY,
                int maxOverScrollX, int maxOverScrollY,
                boolean isTouchEvent) {
            boolean hitBarrier = false;
            if (!programmaticScrollBypass && !allowExpandInGesture && collapseRangePx > 0) {
                int proposedY = scrollY + deltaY;
                if (proposedY < collapseRangePx) {
                    hitBarrier = true;
                    deltaY = (scrollY > collapseRangePx) ? (collapseRangePx - scrollY) : 0;
                }
            }
            boolean result = super.overScrollBy(
                    deltaX, deltaY, scrollX, scrollY,
                    scrollRangeX, scrollRangeY,
                    maxOverScrollX, maxOverScrollY, isTouchEvent);
            if (hitBarrier) {
                if (getScrollY() != collapseRangePx) {
                    super.scrollTo(scrollX, collapseRangePx);
                }
                applyScrollState(collapseRangePx, true);
                if (!isTouchEvent) {
                    flingActive = false;
                    removeCallbacks(settleCheckRunnable);
                    smoothScrollBy(0, 0);
                }
            }
            return hitBarrier || result;
        }

        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            applyScrollState(t, true);
            if (flingActive && !touchDown) {
                removeCallbacks(settleCheckRunnable);
                postDelayed(settleCheckRunnable, 48L);
            }
        }

        @Override
        public void fling(int velocityY) {
            super.fling(velocityY);
            flingActive = true;
            removeCallbacks(settleCheckRunnable);
            postDelayed(settleCheckRunnable, 80L);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                allowExpandInGesture = shouldAllowExpandOnGestureStart(getScrollY(), collapseRangePx, dp(4));
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                allowExpandInGesture = shouldAllowExpandOnGestureStart(getScrollY(), collapseRangePx, dp(4));
            }
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                touchDown = true;
                flingActive = false;
                removeCallbacks(settleCheckRunnable);
            }
            boolean handled = super.onTouchEvent(ev);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                touchDown = false;
                if (!flingActive) {
                    post(new Runnable() {
                        @Override
                        public void run() {
                            if (!touchDown && !flingActive) {
                                snapHeaderIfNeeded();
                            }
                        }
                    });
                }
            }
            return handled;
        }
    }
}
