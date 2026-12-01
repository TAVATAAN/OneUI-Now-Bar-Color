package io.github.tavataan.nowbarcolor;

import android.view.View;

/**
 * Isolated adapter for One UI 9+ (Android 17 / SDK 37+, AOD_Service 8.9.65+).
 *
 * <p>Supports MPSM backdrop containers, {@code baseClearContainerBgMethod},
 * {@code baseAodDrawableMethod}, and One UI 9 fallback fields when synthetic
 * or stripped test views lack resource IDs.</p>
 */
public final class OneUi9Adapter extends NowBarCardAdapter {
    public static final OneUi9Adapter INSTANCE = new OneUi9Adapter();

    private OneUi9Adapter() {
    }

    @Override
    public String getAdapterName() {
        return "OneUI 9+";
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
        View v = resolveByGetterOrEntry(card, "getCardViewMpsmBackground", "nowbar_cardview_mpsm_background");
        if (v != null) return v;
        if (hasNoArgMethod(card, "getCardViewMpsmBackground")) return null;
        return resolveCardViewFallback(card, "K");
    }

    @Override
    public View resolveNormalTextContainer(View card) {
        View v = super.resolveNormalTextContainer(card);
        return v != null ? v : getViewField(card, "H1");
    }

    @Override
    public View resolveChronometerView(View card) {
        View v = super.resolveChronometerView(card);
        return v != null ? v : getViewField(card, "s1");
    }

    @Override
    public View resolveAiPresenceContainer(View card) {
        View v = super.resolveAiPresenceContainer(card);
        return v != null ? v : getViewField(card, "J1");
    }

    @Override
    public View resolveAiPresenceView(View card) {
        View v = super.resolveAiPresenceView(card);
        return v != null ? v : getViewField(card, "K1");
    }

    @Override
    public View resolveBatteryProgressBar(View card) {
        View v = super.resolveBatteryProgressBar(card);
        return v != null ? v : getViewField(card, "q1");
    }

    @Override
    public View resolveBriefBackgroundView(View card) {
        View v = super.resolveBriefBackgroundView(card);
        return v != null ? v : resolveCardViewFallback(card, "s1");
    }

    @Override
    public View resolveMediaPillSurface(View card) {
        View v = super.resolveMediaPillSurface(card);
        return v != null ? v : resolveCardViewFallback(card, "p1");
    }

    @Override
    public View resolveMediaBackdropSurface(View card) {
        View v = super.resolveMediaBackdropSurface(card);
        return v != null ? v : resolveCardViewFallback(card, "o1");
    }

    @Override
    public View resolveMediaSettingBgSurface(View card) {
        View v = super.resolveMediaSettingBgSurface(card);
        return v != null ? v : resolveCardViewFallback(card, "t1");
    }

    @Override
    public View resolveMediaShaderView(View card) {
        View v = super.resolveMediaShaderView(card);
        return v != null ? v : getViewField(card, "v1");
    }

    @Override
    public View resolveMediaShaderParent(View card) {
        View v = super.resolveMediaShaderParent(card);
        return v != null ? v : getViewField(card, "w1");
    }

    @Override
    public View resolveCardContainer(View card) {
        View v = super.resolveCardContainer(card);
        if (v != null) return v;
        if (hasNoArgMethod(card, "getCardViewContainer")) return null;
        return resolveCardViewFallback(card, "J");
    }

    @Override
    public View resolveGuidingBgView(View card) {
        View v = super.resolveGuidingBgView(card);
        if (v != null) return v;
        if (hasNoArgMethod(card, "getCardBGViewForGuidingEffect")) return null;
        View legacy = getViewField(card, "F");
        if (legacy == null || legacy == card) return null;
        String clsName = legacy.getClass().getName();
        if (clsName.contains("NowBar") || clsName.contains("CardView")
                || "nowbar_item_root_view".equals(getResourceEntryNameSafe(legacy))) {
            return null;
        }
        return legacy;
    }

    @Override
    public View resolveGradientBgView(View card) {
        View v = super.resolveGradientBgView(card);
        if (v != null) return v;
        if (hasNoArgMethod(card, "getGradientBgView")) return null;
        View legacy = getViewField(card, "x0");
        return (legacy != null && legacy.getClass().getName().contains("Gradient")) ? legacy : null;
    }

    @Override
    public View resolveOuterGlowView(View card) {
        View v = super.resolveOuterGlowView(card);
        if (v != null) return v;
        if (hasNoArgMethod(card, "getCardOuterGlowView") || hasNoArgMethod(card, "getCardGuidingEffectView")) {
            return null;
        }
        View legacy = getViewField(card, "G");
        if (legacy == null || legacy == card) return null;
        String clsName = legacy.getClass().getName();
        return (clsName.contains("OuterGlow") || clsName.contains("GuidingEffect")) ? legacy : null;
    }

    @Override
    public View resolveBorderStrokeView(View card) {
        View v = super.resolveBorderStrokeView(card);
        if (v != null) return v;
        if (hasNoArgMethod(card, "getBorderStrokeView")) return null;
        View legacy = getViewField(card, "P");
        if (legacy == null || legacy == card) return null;
        return getResourceEntryNameSafe(legacy).contains("border") ? legacy : null;
    }

    @Override
    public View resolveNudgeContainer(View card) {
        View v = super.resolveNudgeContainer(card);
        if (v != null) return v;
        if (hasNoArgMethod(card, "getNudgeContianer") || hasNoArgMethod(card, "getNudgeContainer")) {
            return null;
        }
        return getViewField(card, "e0");
    }

    @Override
    public Object resolveCardItem(View card) {
        Object item = super.resolveCardItem(card);
        if (item != null) return item;
        if (hasNoArgMethod(card, "getItem") || hasNoArgMethod(card, "getNowbarItem")) {
            return null;
        }
        Object val = getFieldValue(card, "g0");
        if (val instanceof Number || val instanceof Boolean || val instanceof CharSequence) {
            return null;
        }
        return val;
    }

    @Override
    public float resolveCardRadius(View card, float fallback) {
        float direct = callFloatGetter(card, "getCardRadius", -1f);
        if (direct > 0f) return direct;
        direct = callFloatGetter(card, "getNormalCardRadius", -1f);
        if (direct > 0f) return direct;
        Float raw = getFloatField(card, "w0");
        return (raw != null && raw > 0f) ? raw : fallback;
    }

    @Override
    public float resolveMediaBlackAodRadius(View card, float fallback) {
        float direct = callFloatGetter(card, "getNormalCardRadius", -1f);
        if (direct > 0f) return direct;
        Float raw = getFloatField(card, "w0");
        return (raw != null && raw > 0f) ? raw : fallback;
    }

    @Override
    public float resolveNormalCardWidth(View card) {
        float w = super.resolveNormalCardWidth(card);
        if (w > 0f) return w;
        Float raw = getFloatField(card, "o0");
        return raw != null ? raw : 0f;
    }

    @Override
    public float resolveNormalCardHeight(View card) {
        float h = super.resolveNormalCardHeight(card);
        if (h > 0f) return h;
        Float raw = getFloatField(card, "p0");
        return raw != null ? raw : 0f;
    }

    @Override
    public float readDarkAmountFallback(View card) {
        float direct = callFloatGetter(card, "getDarkAmount", -1.0f);
        if (direct >= 0.0f) return direct;
        Float raw = getFloatField(card, "E");
        return raw != null ? raw : 0.0f;
    }

    @Override
    public boolean readInitialDozingFallback(View card) {
        Boolean direct = callBooleanGetter(card, "getInitialDozing");
        if (direct != null) return direct;
        if (card == null || ReflectionCache.method(card.getClass(), "setInitialDozing", boolean.class) != null) {
            return false;
        }
        Boolean raw = getBooleanField(card, "D");
        return raw != null ? raw : false;
    }

    @Override
    public int readCardStateFallback(View card) {
        int direct = callIntGetter(card, "getCardState", Integer.MIN_VALUE);
        if (direct != Integer.MIN_VALUE) return direct;
        Integer raw = getIntField(card, "j0");
        return raw != null ? raw : 0;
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
        return getBooleanField(card, "l0");
    }

    @Override
    public boolean resolveBriefScreenOn(View card) {
        Boolean raw = getBooleanField(card, "u1");
        return raw != null ? raw : true;
    }

    @Override
    public void restoreBriefCardExtra(View card, HookMap map, float darkAmount) {
        super.restoreBriefCardExtra(card, map, darkAmount);
        if (card == null) return;
        callMethodNoArgs(card, "l0");
    }

    @Override
    public void triggerShapeRefresh(View card, HookMap map) {
        if (card == null) return;
        String method = (map != null && map.baseShapeMethod != null) ? map.baseShapeMethod : "E";
        callMethodNoArgs(card, method);
    }
}
