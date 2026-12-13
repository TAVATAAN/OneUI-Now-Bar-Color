package io.github.tavataan.nowbarcolor;

/**
 * Pure Java evaluator determining per-capsule Neon Border render state ({@link NeonRenderState})
 * inside Samsung's {@code NowBarCardStackView} (AODService &amp; ClockPack) without any Android
 * Framework dependencies so host unit tests can exercise every stack, swipe, AOD, and visibility edge case.
 */
public final class NeonStackVisibilityEvaluator {

    /** Minimum uncovered fraction (0..1) during a stack swipe before a behind card wakes up to ANIMATING. */
    public static final float EXPOSED_AREA_THRESHOLD = 0.10f;

    /** Minimum alpha on an in-front card to consider it an opaque occluder of buried cards behind it. */
    public static final float OCCLUDER_MIN_ALPHA = 0.92f;

    /** Minimum view alpha for a card to be allowed to animate. */
    public static final float MIN_VISIBLE_ALPHA = 0.02f;

    private static final int GRID_STEPS = 8;

    public enum NeonRenderState {
        DISABLED,
        STATIC,
        ANIMATING
    }

    /**
     * Mutable card snapshot passed in batches (reusable to avoid per-frame allocations inside hooks).
     */
    public static final class StackCardInput {
        public int childIndex;
        public float translationZ;
        public boolean reportedTopCard;
        public boolean hiding;
        public boolean featureEnabled;
        public boolean expanded;
        public boolean attachedToWindow;
        public float effectiveVisibility;
        public boolean dozing;
        public boolean hideOnAod;
        public boolean screenOn;
        public boolean userPresent;
        public boolean windowVisible;
        public boolean viewVisible;
        public float alpha;
        public int widthPx;
        public int heightPx;
        public float visualLeft;
        public float visualTop;
        public float visualRight;
        public float visualBottom;

        public int resolvedDepth = -1;
        public boolean exposedInStack;
        public NeonRenderState resolvedState = NeonRenderState.DISABLED;

        public void reset() {
            childIndex = 0;
            translationZ = 0f;
            reportedTopCard = false;
            hiding = false;
            featureEnabled = false;
            expanded = false;
            attachedToWindow = false;
            effectiveVisibility = 0f;
            dozing = false;
            hideOnAod = false;
            screenOn = false;
            userPresent = false;
            windowVisible = false;
            viewVisible = false;
            alpha = 0f;
            widthPx = 0;
            heightPx = 0;
            visualLeft = 0f;
            visualTop = 0f;
            visualRight = 0f;
            visualBottom = 0f;
            resolvedDepth = -1;
            exposedInStack = false;
            resolvedState = NeonRenderState.DISABLED;
        }

        public void setBounds(float left, float top, float width, float height) {
            this.widthPx = Math.round(width);
            this.heightPx = Math.round(height);
            this.visualLeft = left;
            this.visualTop = top;
            this.visualRight = left + width;
            this.visualBottom = top + height;
        }

        public void setVisualBounds(
                float left, float top, float right, float bottom,
                float translationX, float translationY, float scaleX, float scaleY) {
            float rawW = Math.max(0f, right - left);
            float rawH = Math.max(0f, bottom - top);
            this.widthPx = Math.round(rawW);
            this.heightPx = Math.round(rawH);
            float cx = (left + right) * 0.5f + translationX;
            float cy = (top + bottom) * 0.5f + translationY;
            float halfW = rawW * 0.5f * Math.max(0f, scaleX);
            float halfH = rawH * 0.5f * Math.max(0f, scaleY);
            this.visualLeft = cx - halfW;
            this.visualTop = cy - halfH;
            this.visualRight = cx + halfW;
            this.visualBottom = cy + halfH;
        }
    }

    private NeonStackVisibilityEvaluator() {}

    /**
     * Resolves a single capsule's render state given global lifecycle flags, view visibility signals,
     * and its pre-evaluated stack depth / exposure.
     *
     * <p>Policy:
     * <ul>
     *   <li>{@code stackDepth == 0} (frontmost card): {@code ANIMATING} when active.</li>
     *   <li>{@code stackDepth == 1} (incoming 2nd card): {@code ANIMATING} ONLY while actively
     *       dragging ({@code stackTransitioning == true}) and meaningfully uncovered
     *       ({@code exposedInStack == true}).</li>
     *   <li>{@code stackDepth >= 2} (3rd+ backmost card) or post-release demoted cards:
     *       always {@code STATIC} so a swiped front card never carries its animation into the
     *       3rd stack slot or flickers upon settling/eviction.</li>
     * </ul>
     */
    public static NeonRenderState resolveCapsuleState(
            boolean featureEnabled,
            boolean expanded,
            boolean attachedToWindow,
            float effectiveVisibility,
            boolean dozing,
            boolean hideOnAod,
            boolean screenOn,
            boolean userPresent,
            boolean windowVisible,
            boolean viewVisible,
            float alpha,
            int widthPx,
            int heightPx,
            int stackDepth,
            boolean stackTransitioning,
            boolean exposedInStack) {
        if (!featureEnabled || expanded || !attachedToWindow || effectiveVisibility <= 0.005f) {
            return NeonRenderState.DISABLED;
        }
        if (dozing && hideOnAod) {
            return NeonRenderState.DISABLED;
        }
        if (!screenOn || userPresent || dozing || !windowVisible
                || !viewVisible || alpha <= MIN_VISIBLE_ALPHA || widthPx <= 0 || heightPx <= 0) {
            return NeonRenderState.STATIC;
        }
        if (stackDepth == 0) {
            return NeonRenderState.ANIMATING;
        }
        if (stackDepth == 1 && stackTransitioning && exposedInStack) {
            return NeonRenderState.ANIMATING;
        }
        return NeonRenderState.STATIC;
    }

    /**
     * Resolves whether a secondary animated layer (such as a GIF/WebP background) on a stack card
     * already evaluated by {@link #evaluateStack} should actively animate right now.
     *
     * <p>Independent of {@code card.featureEnabled} (which reflects Neon Border) so GIF backgrounds
     * follow identical depth-0 / drag-exposed depth-1 rules even when Neon Border is disabled.
     * Always freezes on AOD/dozing ({@code hideOnAod = true}).
     */
    public static boolean shouldAnimateInStack(
            StackCardInput card, boolean gifFeatureEnabled, boolean stackTransitioning) {
        if (card == null || !gifFeatureEnabled || card.hiding || card.resolvedDepth < 0) {
            return false;
        }
        return resolveCapsuleState(
                true,
                card.expanded,
                card.attachedToWindow,
                card.effectiveVisibility,
                card.dozing,
                true,
                card.screenOn,
                card.userPresent,
                card.windowVisible,
                card.viewVisible,
                card.alpha,
                card.widthPx,
                card.heightPx,
                card.resolvedDepth,
                stackTransitioning,
                card.exposedInStack) == NeonRenderState.ANIMATING;
    }

    /** Maximum solid-mode opacity (%) on the frontmost card at which buried cards' content can bleed through. */
    public static final int TRANSPARENT_FRONT_MAX_OPACITY = 85;

    /**
     * Returns {@code true} when a buried stack card's collapsed foreground content
     * ({@code normal_content_rootview}) should be hidden to prevent bleed-through behind a
     * transparent or semi-transparent frontmost capsule.
     *
     * <p>Never hides the frontmost card ({@code resolvedDepth <= 0}), the incoming 2nd card
     * while actively dragging ({@code resolvedDepth == 1 && stackTransitioning}), or expanded cards.
     * Buried cards stay hidden on AOD/dozing as well so screen off/on transitions never restore
     * buried content behind a transparent front card.
     */
    public static boolean shouldHideBuriedCardContent(
            StackCardInput card, boolean frontCardTransparent, boolean stackTransitioning) {
        if (card == null || !frontCardTransparent || card.expanded || card.hiding) {
            return false;
        }
        if (card.resolvedDepth <= 0) {
            return false;
        }
        if (card.resolvedDepth == 1 && stackTransitioning) {
            return false;
        }
        return true;
    }

    /**
     * Evaluates an entire {@code NowBarCardStackView} snapshot from frontmost to backmost without allocating.
     *
     * @param cards              array of card inputs (size &gt;= count)
     * @param count              number of valid entries in {@code cards}
     * @param stackTransitioning true ONLY while the user is actively dragging to uncover the 2nd card
     * @param scratchOrder       optional pre-sized {@code int[]} buffer (&gt;= count) to avoid allocation
     * @param scratchOccluders   optional pre-sized {@code int[]} buffer (&gt;= count) to avoid allocation
     */
    public static void evaluateStack(
            StackCardInput[] cards,
            int count,
            boolean stackTransitioning,
            int[] scratchOrder,
            int[] scratchOccluders) {
        if (cards == null || count <= 0) return;
        int n = Math.min(count, cards.length);
        int[] order = (scratchOrder != null && scratchOrder.length >= n) ? scratchOrder : new int[n];
        int[] occluders = (scratchOccluders != null && scratchOccluders.length >= n) ? scratchOccluders : new int[n];

        for (int i = 0; i < n; i++) {
            order[i] = i;
            StackCardInput c = cards[i];
            if (c != null) {
                c.resolvedDepth = -1;
                c.exposedInStack = false;
                c.resolvedState = NeonRenderState.DISABLED;
            }
        }

        // Insertion sort front-to-back (n is small, typically <= 10, zero heap allocations).
        for (int i = 1; i < n; i++) {
            int key = order[i];
            int j = i - 1;
            while (j >= 0 && comesBeforeInFrontToBack(cards[key], cards[order[j]])) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = key;
        }

        int visibleDepth = 0;
        int occluderCount = 0;

        for (int s = 0; s < n; s++) {
            int idx = order[s];
            StackCardInput c = cards[idx];
            if (c == null) continue;

            boolean potentiallyVisible = !c.hiding
                    && c.viewVisible
                    && c.alpha > MIN_VISIBLE_ALPHA
                    && c.widthPx > 0
                    && c.heightPx > 0
                    && !c.expanded
                    && c.attachedToWindow;

            if (c.hiding) {
                // Fading/exiting cards stay frozen in STATIC (never steal depth 0 or waste Choreographer ticks).
                c.resolvedDepth = -1;
                c.exposedInStack = false;
                if (!c.featureEnabled || c.expanded || !c.attachedToWindow || c.effectiveVisibility <= 0.005f
                        || (c.dozing && c.hideOnAod)) {
                    c.resolvedState = NeonRenderState.DISABLED;
                } else {
                    c.resolvedState = NeonRenderState.STATIC;
                }
                continue;
            }

            if (!potentiallyVisible) {
                c.resolvedDepth = visibleDepth;
                c.exposedInStack = false;
                c.resolvedState = resolveCapsuleState(
                        c.featureEnabled, c.expanded, c.attachedToWindow, c.effectiveVisibility,
                        c.dozing, c.hideOnAod, c.screenOn, c.userPresent, c.windowVisible,
                        c.viewVisible, c.alpha, c.widthPx, c.heightPx,
                        c.resolvedDepth, stackTransitioning, false);
                continue;
            }

            int depth = visibleDepth++;
            c.resolvedDepth = depth;

            boolean exposed;
            if (depth == 0) {
                exposed = true;
            } else if (depth == 1 && stackTransitioning) {
                float uncovered = computeUncoveredFraction(c, cards, occluders, occluderCount);
                exposed = uncovered >= EXPOSED_AREA_THRESHOLD;
            } else {
                // Only depth 0 (frontmost) and depth 1 actively emerging under drag can animate.
                // Depth >= 2 (the 3rd backmost slot) and any card after finger release stay STATIC.
                exposed = false;
            }
            c.exposedInStack = exposed;

            c.resolvedState = resolveCapsuleState(
                    c.featureEnabled, c.expanded, c.attachedToWindow, c.effectiveVisibility,
                    c.dozing, c.hideOnAod, c.screenOn, c.userPresent, c.windowVisible,
                    c.viewVisible, c.alpha, c.widthPx, c.heightPx,
                    depth, stackTransitioning, exposed);

            if (c.alpha >= OCCLUDER_MIN_ALPHA && hasValidVisualBounds(c)) {
                occluders[occluderCount++] = idx;
            }
        }
    }

    /** Convenience overload for host tests and simple lists. */
    public static void evaluateStack(StackCardInput[] cards, boolean stackTransitioning) {
        if (cards == null) return;
        evaluateStack(cards, cards.length, stackTransitioning, null, null);
    }

    private static boolean comesBeforeInFrontToBack(StackCardInput a, StackCardInput b) {
        if (a == null) return false;
        if (b == null) return true;
        if (a.hiding != b.hiding) {
            return !a.hiding;
        }
        if (a.reportedTopCard != b.reportedTopCard) {
            return a.reportedTopCard;
        }
        if (Math.abs(a.translationZ - b.translationZ) > 0.01f) {
            return a.translationZ > b.translationZ;
        }
        return a.childIndex > b.childIndex;
    }

    private static boolean hasValidVisualBounds(StackCardInput c) {
        return (c.visualRight > c.visualLeft && c.visualBottom > c.visualTop)
                || (c.widthPx > 0 && c.heightPx > 0);
    }

    static float computeUncoveredFraction(
            StackCardInput target, StackCardInput[] cards, int[] occluders, int occluderCount) {
        if (occluderCount <= 0) return 1.0f;

        float l = target.visualLeft;
        float t = target.visualTop;
        float r = target.visualRight;
        float b = target.visualBottom;
        if (r <= l || b <= t) {
            if (target.widthPx <= 0 || target.heightPx <= 0) return 0f;
            l = 0f;
            t = 0f;
            r = target.widthPx;
            b = target.heightPx;
        }

        float w = r - l;
        float h = b - t;
        // Inset by 6% so rounded corner notches or resting ~5% peeking rims do not false-trigger exposure.
        float insetX = w * 0.06f;
        float insetY = h * 0.06f;
        float spanW = Math.max(1f, w - 2f * insetX);
        float spanH = Math.max(1f, h - 2f * insetY);
        float startX = l + insetX;
        float startY = t + insetY;

        int uncoveredPoints = 0;
        int totalPoints = GRID_STEPS * GRID_STEPS;

        for (int gy = 0; gy < GRID_STEPS; gy++) {
            float py = startY + ((gy + 0.5f) / GRID_STEPS) * spanH;
            for (int gx = 0; gx < GRID_STEPS; gx++) {
                float px = startX + ((gx + 0.5f) / GRID_STEPS) * spanW;
                if (!isPointOccluded(px, py, cards, occluders, occluderCount)) {
                    uncoveredPoints++;
                }
            }
        }
        return uncoveredPoints / (float) totalPoints;
    }

    private static boolean isPointOccluded(
            float px, float py, StackCardInput[] cards, int[] occluders, int occluderCount) {
        for (int i = 0; i < occluderCount; i++) {
            StackCardInput occ = cards[occluders[i]];
            if (occ == null) continue;
            float ol = occ.visualLeft;
            float ot = occ.visualTop;
            float or = occ.visualRight;
            float ob = occ.visualBottom;
            if (or <= ol || ob <= ot) {
                if (occ.widthPx <= 0 || occ.heightPx <= 0) continue;
                ol = 0f;
                ot = 0f;
                or = occ.widthPx;
                ob = occ.heightPx;
            }
            if (px >= ol && px <= or && py >= ot && py <= ob) {
                return true;
            }
        }
        return false;
    }
}
