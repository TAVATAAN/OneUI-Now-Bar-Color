package io.github.tavataan.nowbarcolor;

import android.view.View;

/**
 * Isolated adapter for One UI 9.5+ (Android 17 / SDK 37+, AOD_Service 8.9.81+).
 *
 * <p>Resolves One UI 9.5 views via public getters and resource IDs, maps shifted
 * obfuscated fallback fields (such as {@code t1} for {@code NowBarBriefCardView}),
 * and avoids One UI 9.0-only no-arg helpers whose obfuscated names changed.</p>
 */
public final class OneUi95Adapter extends NowBarCardAdapter {
    public static final OneUi95Adapter INSTANCE = new OneUi95Adapter();

    private OneUi95Adapter() {
    }

    @Override
    public String getAdapterName() {
        return "OneUI 9.5";
    }

    @Override
    public boolean supportsMpsmContainer() {
        return true;
    }

    @Override
    public boolean supportsBaseClearContainerBg() {
        return true;
    }

    @Override
    public boolean supportsBaseAodDrawable() {
        return true;
    }

    private static View resolveCardViewFallback(View card, String fieldName) {
        View legacy = getViewField(card, fieldName);
        if (legacy == null || legacy == card || !legacy.getClass().getName().contains("CardView")) {
            return null;
        }
        return legacy;
    }

    @Override
    public View resolveMpsmContainer(View card) {
        return resolveByGetterOrEntry(card, "getCardViewMpsmBackground", "nowbar_cardview_mpsm_background");
    }

    @Override
    public View resolveBriefBackgroundView(View card) {
        View v = super.resolveBriefBackgroundView(card);
        return v != null ? v : resolveCardViewFallback(card, "t1");
    }

    @Override
    public float resolveCardRadius(View card, float fallback) {
        float direct = callFloatGetter(card, "getCardRadius", -1f);
        if (direct > 0f) return direct;
        direct = callFloatGetter(card, "getNormalCardRadius", -1f);
        if (direct > 0f) return direct;
        direct = callFloatGetter(card, "getCurrentRadius", -1f);
        return direct > 0f ? direct : fallback;
    }

    @Override
    public float resolveMediaBlackAodRadius(View card, float fallback) {
        float direct = callFloatGetter(card, "getNormalCardRadius", -1f);
        if (direct > 0f) return direct;
        direct = callFloatGetter(card, "getCurrentRadius", -1f);
        return direct > 0f ? direct : fallback;
    }

    @Override
    public float readDarkAmountFallback(View card) {
        float direct = callFloatGetter(card, "getDarkAmount", -1.0f);
        return direct >= 0.0f ? direct : 0.0f;
    }

    @Override
    public int readCardStateFallback(View card) {
        int direct = callIntGetter(card, "getCardState", Integer.MIN_VALUE);
        return direct != Integer.MIN_VALUE ? direct : 0;
    }

    @Override
    public Boolean readExpandedFallback(View card) {
        Boolean direct = callBooleanGetter(card, "isExpanded");
        if (direct != null) return direct;
        direct = callBooleanGetter(card, "getExpanded");
        if (direct != null) return direct;
        HookMap map = NowBarHook.getHookMap();
        if (map != null && map.baseExpandField != null) {
            Boolean resolved = getBooleanField(card, map.baseExpandField);
            if (resolved != null) return resolved;
        }
        return getBooleanField(card, "g0");
    }

    @Override
    public void restoreBriefCardExtra(View card, HookMap map, float darkAmount) {
        super.restoreBriefCardExtra(card, map, darkAmount);
    }

    @Override
    public void triggerShapeRefresh(View card, HookMap map) {
        if (card == null) return;
        String method = (map != null && map.baseShapeMethod != null) ? map.baseShapeMethod : "I";
        callMethodNoArgs(card, method);
    }
}
