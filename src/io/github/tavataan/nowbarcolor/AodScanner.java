package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.matchers.MethodsMatcher;
import org.luckypray.dexkit.result.ClassData;
import org.luckypray.dexkit.result.ClassDataList;
import org.luckypray.dexkit.result.FieldData;
import org.luckypray.dexkit.result.MethodData;
import org.luckypray.dexkit.result.MethodDataList;
import org.luckypray.dexkit.result.UsingFieldData;

import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Scans installed AOD_Service APK bytecode using DexKit with strict 1-match validation,
 * detailed per-slot status reporting (OK / MISSING / AMBIGUOUS), and package-scoped queries.
 * MUST ONLY be called from the companion app process (MainActivity / NowBarConfigProvider),
 * never inside SystemUI or AOD_Service.
 */
public final class AodScanner {
    public static final String AOD_PKG = "com.samsung.android.app.aodservice";
    public static final String CLOCKPACK_PKG = "com.samsung.android.app.clockpack";
    private static final String[] TARGET_PKGS = { AOD_PKG, CLOCKPACK_PKG };
    private static final String SEARCH_PKG = "com.samsung.android.app";
    private static final Object SCAN_LOCK = new Object();

    private static boolean sNativeLoaded = false;

    private static synchronized void ensureNativeLoaded() {
        if (!sNativeLoaded) {
            System.loadLibrary("dexkit");
            sNativeLoaded = true;
        }
    }

    public static final class ScanResult {
        public final HookMap map;
        public final String error;

        ScanResult(HookMap map, String error) {
            this.map = map;
            this.error = error;
        }
    }

    public static PackageInfo resolveTargetPackageInfo(Context ctx) {
        if (ctx == null) return null;
        PackageManager pm = ctx.getPackageManager();
        if (pm == null) return null;
        for (String pkg : TARGET_PKGS) {
            try {
                PackageInfo pi = pm.getPackageInfo(pkg, 0);
                if (pi != null) return pi;
            } catch (PackageManager.NameNotFoundException ignored) {
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public static ScanResult scanInstalledAod(Context ctx) {
        synchronized (SCAN_LOCK) {
            PackageInfo pi = resolveTargetPackageInfo(ctx);
            if (pi == null) {
                return new ScanResult(null, "AOD_Service / ClockPack not installed");
            }

            String targetPkg = (pi.packageName != null && !pi.packageName.isEmpty()) ? pi.packageName : AOD_PKG;
            String apkPath = pi.applicationInfo != null ? pi.applicationInfo.sourceDir : null;
            if (apkPath == null || apkPath.isEmpty()) {
                return new ScanResult(null, targetPkg + " sourceDir unavailable");
            }

            long verCode = pi.getLongVersionCode();
            String verName = pi.versionName != null ? pi.versionName : "";
            long lastUpdate = pi.lastUpdateTime;

            try {
                ensureNativeLoaded();
            } catch (Throwable t) {
                return new ScanResult(null, "Failed to load libdexkit.so: " + t.getMessage());
            }

            Map<String, String> statuses = new LinkedHashMap<>();

            try (DexKitBridge bridge = DexKitBridge.create(apkPath)) {
                if (bridge == null) {
                    return new ScanResult(null, "Unable to open DEX: " + apkPath);
                }

                // 1. Media card & full superclass-chain walk for baseCardClass
                ClassData mediaCd = findUniqueClass(bridge, FindClass.create()
                        .searchPackages(SEARCH_PKG)
                        .matcher(new ClassMatcher().className(".NowBarMediaCardView", StringMatchType.EndsWith, false)),
                        "mediaCardClass", statuses);
                String mediaCardClass = mediaCd != null ? mediaCd.getName() : null;

                ClassData baseCd = resolveBaseCardClass(bridge, mediaCd, statuses);
                String baseCardClass = baseCd != null ? baseCd.getName() : null;

                // 2. Core + Wake/Transition methods on baseCardClass (using ClassData.findMethod)
                String baseBindMethod = null;
                String baseBlurMethod = null;
                String baseColorMethod = null;
                String baseShapeMethod = null;
                String baseProgressBgMethod = null;
                String baseStateMethod = null;
                String baseExpandMethod = null;
                String baseSetExpandStateMethod = null;
                String baseDarkModeMethod = null;
                String baseClearContainerBgMethod = null;
                String baseAodDrawableMethod = null;
                String baseLockscreenModeField = null;
                String baseDozingField = null;
                String baseExpandField = null;

                if (baseCd != null) {
                    baseBindMethod = findUniqueMethod(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .returnType("void")
                                    .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "java.lang.Integer")),
                            "baseBindMethod", statuses);

                    MethodData blurMd = findUniqueMethodData(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .returnType("void")
                                    .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "android.view.View", "float", "int")),
                            "baseBlurMethod", statuses);
                    if (blurMd == null && "MISSING(0)".equals(statuses.get("baseBlurMethod"))) {
                        blurMd = findUniqueMethodData(baseCd, FindMethod.create()
                                .matcher(new MethodMatcher()
                                        .returnType("void")
                                        .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "androidx.cardview.widget.CardView", "float", "int")),
                                "baseBlurMethod", statuses);
                    }
                    baseBlurMethod = blurMd != null ? blurMd.getMethodName() : null;

                    baseColorMethod = findUniqueMethod(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("int")
                                    .paramTypes("float", "float")
                                    .invokeMethods(MethodsMatcher.create().add(
                                            new MethodMatcher().declaredClass("android.graphics.Color").name("argb")))),
                            "baseColorMethod", statuses);

                    baseShapeMethod = findUniqueMethod(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramCount(0)
                                    .usingStrings("onShapeAnimationValueChanged skipped radius")),
                            "baseShapeMethod", statuses);

                    if (baseColorMethod != null && baseBlurMethod != null) {
                        baseProgressBgMethod = findUniqueMethod(baseCd, FindMethod.create()
                                .matcher(new MethodMatcher()
                                        .modifiers(Modifier.PUBLIC)
                                        .returnType("void")
                                        .paramTypes("float")
                                        .invokeMethods(MethodsMatcher.create().add(
                                                new MethodMatcher().declaredClass(baseCardClass).name(baseColorMethod))
                                                .add(new MethodMatcher().declaredClass(baseCardClass).name(baseBlurMethod)))),
                                "baseProgressBgMethod", statuses);
                        if (baseProgressBgMethod == null
                                && verCode > 0L && verCode < NowBarAdapterFactory.ONE_UI_85_AOD_MIN_VERSION
                                && "MISSING(0)".equals(statuses.get("baseProgressBgMethod"))) {
                            statuses.put("baseProgressBgMethod", HookMap.STATUS_NA_PREFIX + " (OneUI <8.5)");
                        }
                    } else {
                        statuses.put("baseProgressBgMethod", "SKIPPED(baseColor/Blur missing)");
                    }

                    baseStateMethod = findUniqueMethod(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramTypes("int", "boolean", "boolean")
                                    .usingStrings("setCardSettingViewState state ")),
                            "baseStateMethod", statuses);
                    if (baseStateMethod == null && "MISSING(0)".equals(statuses.get("baseStateMethod"))) {
                        baseStateMethod = findUniqueMethod(baseCd, FindMethod.create()
                                .matcher(new MethodMatcher()
                                        .modifiers(Modifier.PUBLIC)
                                        .returnType("void")
                                        .paramTypes("int", "boolean")
                                        .usingStrings("setCardSettingViewState state ")),
                                "baseStateMethod", statuses);
                    }

                    baseExpandMethod = findUniqueMethod(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramTypes("boolean")
                                    .usingStrings("onExpandStateChanged isExpanded ")),
                            "baseExpandMethod", statuses);

                    baseSetExpandStateMethod = findUniqueMethod(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "boolean", "boolean")
                                    .usingStrings("setExpandState ")),
                            "baseSetExpandStateMethod", statuses);
                    if (baseSetExpandStateMethod == null) {
                        baseSetExpandStateMethod = findUniqueMethod(baseCd, FindMethod.create()
                                .matcher(new MethodMatcher()
                                        .modifiers(Modifier.PUBLIC)
                                        .returnType("void")
                                        .paramTypes("boolean", "boolean", "com.android.systemui.plugins.keyguardstatusview.NowBarItem")
                                        .usingStrings("setExpandState ")),
                                "baseSetExpandStateMethod", statuses);
                    }

                    baseDarkModeMethod = findUniqueMethod(baseCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramTypes("boolean", "boolean", "boolean")),
                            "baseDarkModeMethod", statuses);

                    baseClearContainerBgMethod = resolveBaseClearContainerMethod(
                            blurMd, baseCardClass, verCode, statuses);

                    baseAodDrawableMethod = resolveBaseAodDrawableMethod(baseCd, statuses);

                    baseLockscreenModeField = resolveWrittenBooleanField(
                            baseCd, baseCardClass, "setLockscreenViewMode", "baseLockscreenModeField", statuses);
                    baseDozingField = resolveWrittenBooleanField(
                            baseCd, baseCardClass, "setDozing", "baseDozingField", statuses);
                    baseExpandField = resolveWrittenBooleanField(
                            baseCd, baseCardClass, "setExpanded", "baseExpandField", statuses);
                } else {
                    statuses.put("baseBindMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseBlurMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseColorMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseShapeMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseProgressBgMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseStateMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseExpandMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseSetExpandStateMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseDarkModeMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseClearContainerBgMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseAodDrawableMethod", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseLockscreenModeField", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseDozingField", "SKIPPED(baseCardClass missing)");
                    statuses.put("baseExpandField", "SKIPPED(baseCardClass missing)");
                }

                // 3. NowBarCardStackView & refreshAllViews(CopyOnWriteArrayList)
                ClassData stackCd = findUniqueClass(bridge, FindClass.create()
                        .searchPackages(SEARCH_PKG)
                        .matcher(new ClassMatcher().className(".NowBarCardStackView", StringMatchType.EndsWith, false)),
                        "stackViewClass", statuses);
                String stackViewClass = stackCd != null ? stackCd.getName() : null;
                String stackRefreshMethod = null;
                if (stackCd != null) {
                    stackRefreshMethod = findUniqueMethod(stackCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramTypes("java.util.concurrent.CopyOnWriteArrayList")),
                            "stackRefreshMethod", statuses);
                    if (stackRefreshMethod == null) {
                        stackRefreshMethod = findUniqueMethod(stackCd, FindMethod.create()
                                .matcher(new MethodMatcher()
                                        .modifiers(Modifier.PUBLIC)
                                        .returnType("void")
                                        .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "java.util.concurrent.CopyOnWriteArrayList")
                                        .usingStrings("refreshAllViews")),
                                "stackRefreshMethod", statuses);
                    }
                } else {
                    statuses.put("stackRefreshMethod", "SKIPPED(stackViewClass missing)");
                }

                // 4. Enhancements layer (strict 1-match with semantic constraints)
                String mediaForegroundMethod = null;
                String mediaBlackAodMethod = null;
                if (mediaCd != null) {
                    mediaForegroundMethod = findUniqueMethod(mediaCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramTypes("int", "float", "int", "int")
                                    .invokeMethods(MethodsMatcher.create().add(
                                            new MethodMatcher().declaredClass("android.view.View").name("setForeground")))),
                            "mediaForegroundMethod", statuses);
                    if (mediaForegroundMethod == null
                            && verCode > 0L && verCode < NowBarAdapterFactory.ONE_UI_85_AOD_MIN_VERSION
                            && "MISSING(0)".equals(statuses.get("mediaForegroundMethod"))) {
                        statuses.put("mediaForegroundMethod", HookMap.STATUS_NA_PREFIX + " (OneUI <8.5)");
                    }

                    mediaBlackAodMethod = findUniqueMethod(mediaCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .returnType("void")
                                    .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "float")
                                    .invokeMethods(MethodsMatcher.create().add(
                                            new MethodMatcher().declaredClass(mediaCardClass).name("getBgColorForBlackAod")))),
                            "mediaBlackAodMethod", statuses);
                } else {
                    statuses.put("mediaForegroundMethod", "SKIPPED(mediaCardClass missing)");
                    statuses.put("mediaBlackAodMethod", "SKIPPED(mediaCardClass missing)");
                }

                ClassData briefCd = findUniqueClass(bridge, FindClass.create()
                        .searchPackages(SEARCH_PKG)
                        .matcher(new ClassMatcher().className(".NowBarBriefCardView", StringMatchType.EndsWith, false)),
                        "briefCardClass", statuses);
                String briefCardClass = briefCd != null ? briefCd.getName() : null;
                String briefBgColorMethod = null;
                String briefResetBgMethod = null;
                if (briefCd != null) {
                    MethodMatcher briefBgMatcher = new MethodMatcher()
                            .modifiers(Modifier.PUBLIC)
                            .returnType("int")
                            .paramTypes("float");
                    if (baseCardClass != null && baseColorMethod != null) {
                        briefBgMatcher.invokeMethods(MethodsMatcher.create().add(
                                new MethodMatcher().declaredClass(baseCardClass).name(baseColorMethod)));
                    } else {
                        briefBgMatcher.invokeMethods(MethodsMatcher.create().add(
                                new MethodMatcher().name("getItem")));
                    }
                    briefBgColorMethod = findUniqueMethod(briefCd, FindMethod.create().matcher(briefBgMatcher),
                            "briefBgColorMethod", statuses);

                    briefResetBgMethod = findUniqueMethod(briefCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.STATIC)
                                    .returnType("void")
                                    .paramTypes(briefCardClass, "boolean")
                                    .usingStrings("applyBlurToSettingCard isBlur:")),
                            "briefResetBgMethod", statuses);
                    if (briefResetBgMethod == null) {
                        briefResetBgMethod = findUniqueMethod(briefCd, FindMethod.create()
                                .matcher(new MethodMatcher()
                                        .modifiers(Modifier.PUBLIC)
                                        .returnType("void")
                                        .paramTypes("float", "boolean")
                                        .usingStrings("applyBlurToSettingCard isBlur:")),
                                "briefResetBgMethod", statuses);
                    }
                } else if (verCode > 0L && verCode < NowBarAdapterFactory.ONE_UI_85_AOD_MIN_VERSION
                        && "MISSING(0)".equals(statuses.get("briefCardClass"))) {
                    String naReason = HookMap.STATUS_NA_PREFIX + " (OneUI <8.5)";
                    statuses.put("briefCardClass", naReason);
                    statuses.put("briefBgColorMethod", naReason);
                    statuses.put("briefResetBgMethod", naReason);
                } else {
                    statuses.put("briefBgColorMethod", "SKIPPED(briefCardClass missing)");
                    statuses.put("briefResetBgMethod", "SKIPPED(briefCardClass missing)");
                }

                ClassData gradCd = findUniqueClass(bridge, FindClass.create()
                        .searchPackages(SEARCH_PKG)
                        .matcher(new ClassMatcher().className(".NowBarCardGradientView", StringMatchType.EndsWith, false)),
                        "gradViewClass", statuses);
                String gradViewClass = gradCd != null ? gradCd.getName() : null;
                String gradHideMethod = null;
                if (gradCd != null) {
                    gradHideMethod = findUniqueMethod(gradCd, FindMethod.create()
                            .matcher(new MethodMatcher()
                                    .modifiers(Modifier.PUBLIC)
                                    .returnType("void")
                                    .paramTypes("int", "int")
                                    .usingStrings("showGradientView  adjustX :")),
                            "gradHideMethod", statuses);
                    if (gradHideMethod == null) {
                        gradHideMethod = findUniqueMethod(gradCd, FindMethod.create()
                                .matcher(new MethodMatcher()
                                        .modifiers(Modifier.PUBLIC)
                                        .returnType("void")
                                        .paramTypes("float", "float", "boolean")
                                        .usingStrings("glow card=")),
                                "gradHideMethod", statuses);
                    }
                } else {
                    statuses.put("gradHideMethod", "SKIPPED(gradViewClass missing)");
                }

                ClassData settingsCd = findUniqueClass(bridge, FindClass.create()
                        .searchPackages(SEARCH_PKG)
                        .matcher(new ClassMatcher().className(".SettingsHelper", StringMatchType.EndsWith, false)),
                        "settingsHelperClass", statuses);
                String settingsHelperClass = settingsCd != null ? settingsCd.getName() : null;
                String showNotiLockscreenMethod = resolveShowNotiLockscreenMethod(
                        bridge, settingsCd, settingsHelperClass, statuses);

                Map<String, String> optimizationSymbols = new LinkedHashMap<>();
                ClassData ongoing = findUniqueClass(bridge, FindClass.create()
                        .searchPackages(SEARCH_PKG)
                        .matcher(new ClassMatcher().className(".NowBarOngoingCardView", StringMatchType.EndsWith, false)),
                        "optimization.ongoingClass", statuses);
                if (ongoing != null) {
                    optimizationSymbols.put("ongoingClass", ongoing.getName());
                    optimizationSymbols.put("applyContent", findUniqueMethod(ongoing, FindMethod.create()
                            .matcher(new MethodMatcher().returnType("void").paramCount(0)
                                    .usingStrings("applyCardContent nowBarItem = ")), "optimization.applyContent", statuses));
                    String expandedColorMethod = findUniqueMethod(ongoing, FindMethod.create()
                            .matcher(new MethodMatcher().returnType("void").paramTypes("float")
                                    .usingStrings("setOngoingExpandViewDividerColor e = ")), "optimization.expandedColor", statuses);
                    if (expandedColorMethod == null
                            && "MISSING(0)".equals(statuses.get("optimization.expandedColor"))) {
                        expandedColorMethod = findUniqueMethod(ongoing, FindMethod.create()
                                .matcher(new MethodMatcher().returnType("void").paramTypes("float")
                                        .usingStrings("expandSecondary")), "optimization.expandedColor", statuses);
                    }
                    optimizationSymbols.put("expandedColor", expandedColorMethod);

                    String resourceIdMethod = findUniqueMethod(ongoing, FindMethod.create()
                            .matcher(new MethodMatcher().returnType("int").paramTypes("java.lang.String")
                                    .invokeMethods(MethodsMatcher.create().add(new MethodMatcher()
                                            .declaredClass("android.content.res.Resources").name("getIdentifier")))),
                            "optimization.resourceId", statuses);
                    if (resourceIdMethod == null
                            && verCode > 0L && verCode < NowBarAdapterFactory.ONE_UI_85_AOD_MIN_VERSION
                            && "MISSING(0)".equals(statuses.get("optimization.resourceId"))) {
                        statuses.put("optimization.resourceId", HookMap.STATUS_NA_PREFIX + " (OneUI <8.5)");
                    }
                    optimizationSymbols.put("resourceId", resourceIdMethod);
                }
                if (stackCd != null) {
                    optimizationSymbols.put("touchStart", findUniqueMethod(stackCd, FindMethod.create()
                            .matcher(new MethodMatcher().returnType("void").paramTypes("android.view.MotionEvent")
                                    .invokeMethods(MethodsMatcher.create().add(new MethodMatcher()
                                            .declaredClass("android.view.VelocityTracker").name("obtain")))),
                            "optimization.touchStart", statuses));
                    optimizationSymbols.put("cardClick", findUniqueMethod(stackCd, FindMethod.create()
                            .matcher(new MethodMatcher().returnType("void")
                                    .paramTypes(stackViewClass, "android.view.View")
                                    .usingStrings("onClick skipped: NowBarConstants.Companion.CardViewStyle.CHARGING_VI")),
                            "optimization.cardClick", statuses));
                }
                optimizationSymbols.values().removeIf(java.util.Objects::isNull);

                Map<String, String> batterySymbols = resolveBatteryPersistenceSymbols(bridge, statuses);
                batterySymbols.values().removeIf(java.util.Objects::isNull);

                HookMap map = new HookMap(
                        HookMap.SCHEMA_VERSION,
                        targetPkg,
                        verCode,
                        verName,
                        lastUpdate,
                        baseCardClass,
                        baseBindMethod,
                        baseBlurMethod,
                        baseColorMethod,
                        stackViewClass,
                        stackRefreshMethod,
                        baseShapeMethod,
                        baseProgressBgMethod,
                        baseStateMethod,
                        baseExpandMethod,
                        baseSetExpandStateMethod,
                        baseDarkModeMethod,
                        baseClearContainerBgMethod,
                        baseAodDrawableMethod,
                        baseLockscreenModeField,
                        baseDozingField,
                        baseExpandField,
                        mediaCardClass,
                        mediaForegroundMethod,
                        mediaBlackAodMethod,
                        briefCardClass,
                        briefBgColorMethod,
                        briefResetBgMethod,
                        gradViewClass,
                        gradHideMethod,
                        settingsHelperClass,
                        showNotiLockscreenMethod,
                        statuses
                );
                return new ScanResult(
                        map.withOptimizations(optimizationSymbols).withBatterySlots(batterySymbols),
                        null);
            } catch (Throwable t) {
                return new ScanResult(null, t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
    }

    private static ClassData resolveBaseCardClass(
            DexKitBridge bridge, ClassData mediaCd, Map<String, String> statuses) {
        ClassData firstNonFrameworkSuper = null;
        if (mediaCd != null) {
            ClassData cur = mediaCd.getSuperClass();
            while (cur != null) {
                String name = cur.getName();
                if (name == null || name.startsWith("android.") || name.startsWith("androidx.")
                        || "java.lang.Object".equals(name)) {
                    break;
                }
                if (firstNonFrameworkSuper == null) {
                    firstNonFrameworkSuper = cur;
                }
                MethodDataList bindHits = cur.findMethod(FindMethod.create().matcher(new MethodMatcher()
                        .returnType("void")
                        .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "java.lang.Integer")));
                if (bindHits != null && bindHits.size() == 1) {
                    statuses.put("baseCardClass", "OK");
                    return cur;
                }
                cur = cur.getSuperClass();
            }
        }

        ClassData fallback = findUniqueClass(bridge, FindClass.create()
                .searchPackages(SEARCH_PKG)
                .matcher(new ClassMatcher()
                        .superClass("androidx.constraintlayout.widget.ConstraintLayout", StringMatchType.Equals, false)
                        .usingStrings("getCardViewContainer")),
                "baseCardClass", statuses);
        if (fallback != null) {
            return fallback;
        }
        if (firstNonFrameworkSuper != null) {
            statuses.put("baseCardClass", "OK");
            return firstNonFrameworkSuper;
        }
        return null;
    }

    private static String resolveUniqueFieldByType(
            ClassData cls, String expectedType, String slotKey, Map<String, String> statuses) {
        if (cls == null) {
            statuses.put(slotKey, "SKIPPED(class missing)");
            return null;
        }
        Set<String> candidates = new LinkedHashSet<>();
        List<FieldData> fields = cls.getFields();
        if (fields != null) {
            for (int i = 0; i < fields.size(); i++) {
                FieldData f = fields.get(i);
                if (f != null && expectedType.equals(f.getTypeName())) {
                    candidates.add(f.getFieldName());
                }
            }
        }
        return selectUniqueCandidate(candidates, slotKey, statuses);
    }

    private static Map<String, String> resolveBatteryPersistenceSymbols(
            DexKitBridge bridge, Map<String, String> statuses) {
        Map<String, String> out = new LinkedHashMap<>();
        ClassData battMgrCd = findUniqueClass(bridge, FindClass.create()
                .searchPackages("com.samsung.android.uniform.widget.battery")
                .matcher(new ClassMatcher().className(".AODBatteryManager", StringMatchType.EndsWith, false)),
                "battery.batteryMgrClass", statuses);
        if (battMgrCd == null) {
            battMgrCd = findUniqueClass(bridge, FindClass.create()
                    .matcher(new ClassMatcher().usingStrings("AODBatteryManager", "saveBatteryData : ")),
                    "battery.batteryMgrClass", statuses);
        }
        String battMgrType = battMgrCd != null
                ? battMgrCd.getName()
                : "com.samsung.android.uniform.widget.battery.AODBatteryManager";
        if (battMgrCd != null) {
            out.put("batteryMgrClass", battMgrCd.getName());
            out.put("batteryMgrRefreshMethod", findUniqueMethod(battMgrCd, FindMethod.create()
                    .matcher(new MethodMatcher()
                            .returnType("void")
                            .paramCount(0)
                            .usingStrings("android.intent.action.BATTERY_CHANGED")),
                    "battery.batteryMgrRefreshMethod", statuses));
            out.put("batteryMgrDataField", resolveUniqueFieldByType(
                    battMgrCd, "com.samsung.android.uniform.widget.battery.BatteryData",
                    "battery.batteryMgrDataField", statuses));
        } else {
            statuses.put("battery.batteryMgrRefreshMethod", "SKIPPED(batteryMgrClass missing)");
            statuses.put("battery.batteryMgrDataField", "SKIPPED(batteryMgrClass missing)");
        }

        ClassData itemMgrCd = findUniqueClass(bridge, FindClass.create()
                .searchPackages(SEARCH_PKG)
                .matcher(new ClassMatcher().className(".NowBarItemManager", StringMatchType.EndsWith, false)),
                "battery.itemManagerClass", statuses);
        if (itemMgrCd != null) {
            out.put("itemManagerClass", itemMgrCd.getName());
            out.put("itemManagerRemovedMethod", findUniqueMethod(itemMgrCd, FindMethod.create()
                    .matcher(new MethodMatcher()
                            .returnType("void")
                            .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem")
                            .usingStrings("onNowBarItemRemoved CHARGING_VI > start BATTERY")),
                    "battery.itemManagerRemovedMethod", statuses));
            out.put("itemManagerRemoveTopMethod", findUniqueMethod(itemMgrCd, FindMethod.create()
                    .matcher(new MethodMatcher()
                            .returnType("void")
                            .paramTypes("com.android.systemui.plugins.keyguardstatusview.NowBarItem", "boolean")
                            .usingStrings("removeTopItem item is null")),
                    "battery.itemManagerRemoveTopMethod", statuses));
            out.put("itemManagerForceUpdateMethod", findUniqueMethod(itemMgrCd, FindMethod.create()
                    .matcher(new MethodMatcher()
                            .returnType("void")
                            .paramCount(0)
                            .usingStrings("notifyForceUpdate")),
                    "battery.itemManagerForceUpdateMethod", statuses));
            out.put("itemManagerUpdateObserversMethod", findUniqueMethod(itemMgrCd, FindMethod.create()
                    .matcher(new MethodMatcher()
                            .returnType("void")
                            .paramCount(0)
                            .usingStrings("notifyUpdateObservers size = ")),
                    "battery.itemManagerUpdateObserversMethod", statuses));
            out.put("itemManagerFilterMethod", findUniqueMethod(itemMgrCd, FindMethod.create()
                    .matcher(new MethodMatcher()
                            .returnType("java.util.concurrent.CopyOnWriteArrayList")
                            .paramTypes("java.util.concurrent.CopyOnWriteArrayList")
                            .usingStrings("filterVisibleList blocked  = ")),
                    "battery.itemManagerFilterMethod", statuses));
            out.put("itemManagerListField", resolveUniqueFieldByType(
                    itemMgrCd, "java.util.concurrent.CopyOnWriteArrayList",
                    "battery.itemManagerListField", statuses));
            out.put("itemManagerBatteryMgrField", resolveUniqueFieldByType(
                    itemMgrCd, battMgrType,
                    "battery.itemManagerBatteryMgrField", statuses));
        } else {
            statuses.put("battery.itemManagerRemovedMethod", "SKIPPED(itemManagerClass missing)");
            statuses.put("battery.itemManagerRemoveTopMethod", "SKIPPED(itemManagerClass missing)");
            statuses.put("battery.itemManagerForceUpdateMethod", "SKIPPED(itemManagerClass missing)");
            statuses.put("battery.itemManagerUpdateObserversMethod", "SKIPPED(itemManagerClass missing)");
            statuses.put("battery.itemManagerFilterMethod", "SKIPPED(itemManagerClass missing)");
            statuses.put("battery.itemManagerListField", "SKIPPED(itemManagerClass missing)");
            statuses.put("battery.itemManagerBatteryMgrField", "SKIPPED(itemManagerClass missing)");
        }
        return out;
    }

    private static String selectUniqueCandidate(
            Set<String> candidates, String slotKey, Map<String, String> statuses) {
        if (candidates.size() == 1) {
            statuses.put(slotKey, "OK");
            return candidates.iterator().next();
        } else if (candidates.isEmpty()) {
            statuses.put(slotKey, "MISSING(0)");
            return null;
        } else {
            statuses.put(slotKey, formatAmbiguous(candidates.toArray(new String[0])));
            return null;
        }
    }

    private static String resolveWrittenBooleanField(
            ClassData baseCd, String baseCardClass, String setterName, String slotKey, Map<String, String> statuses) {
        MethodDataList setters = baseCd.findMethod(FindMethod.create()
                .matcher(new MethodMatcher()
                        .name(setterName)
                        .returnType("void")
                        .paramTypes("boolean")));
        if (setters == null || setters.isEmpty()) {
            statuses.put(slotKey, "MISSING(setter " + setterName + ")");
            return null;
        }
        Set<String> writes = new LinkedHashSet<>();
        for (int i = 0; i < setters.size(); i++) {
            List<UsingFieldData> used = setters.get(i).getUsingFields();
            if (used == null) continue;
            for (UsingFieldData uf : used) {
                FieldData f = uf.getField();
                if (f != null
                        && uf.getUsingType() != null && uf.getUsingType().isWrite()
                        && baseCardClass.equals(f.getDeclaredClassName())
                        && "boolean".equals(f.getTypeName())) {
                    writes.add(f.getFieldName());
                }
            }
        }
        return selectUniqueCandidate(writes, slotKey, statuses);
    }

    private static String resolveBaseClearContainerMethod(
            MethodData blurMd, String baseCardClass, long verCode, Map<String, String> statuses) {
        if (blurMd == null || baseCardClass == null) {
            statuses.put("baseClearContainerBgMethod", "SKIPPED(baseBlurMethod missing)");
            return null;
        }
        MethodDataList invokes = blurMd.getInvokes();
        Set<String> candidates = new LinkedHashSet<>();
        if (invokes != null) {
            for (int i = 0; i < invokes.size(); i++) {
                MethodData inv = invokes.get(i);
                if (baseCardClass.equals(inv.getDeclaredClassName())
                        && "void".equals(inv.getReturnTypeName())
                        && inv.getParamCount() == 0) {
                    candidates.add(inv.getMethodName());
                }
            }
        }
        if (candidates.isEmpty() && verCode > 0L && verCode < NowBarAdapterFactory.ONE_UI_9_AOD_MIN_VERSION) {
            statuses.put("baseClearContainerBgMethod", HookMap.STATUS_NA_PREFIX + " (OneUI <9)");
            return null;
        }
        return selectUniqueCandidate(candidates, "baseClearContainerBgMethod", statuses);
    }

    /**
     * Resolves presentation.a.M()V (AOD black GradientDrawable setup) while excluding a.Z()
     * which builds GradientDrawable strokes with Color.argb / setStroke.
     */
    private static String resolveBaseAodDrawableMethod(
            ClassData baseCd, Map<String, String> statuses) {
        if (baseCd == null) {
            statuses.put("baseAodDrawableMethod", "SKIPPED(baseCardClass missing)");
            return null;
        }
        MethodDataList list = baseCd.findMethod(FindMethod.create()
                .matcher(new MethodMatcher()
                        .modifiers(Modifier.PUBLIC)
                        .returnType("void")
                        .paramCount(0)
                        .invokeMethods(MethodsMatcher.create()
                                .add(new MethodMatcher().declaredClass("android.graphics.drawable.GradientDrawable").name("setCornerRadius"))
                                .add(new MethodMatcher().declaredClass("android.view.View").name("setBackground"))
                                .add(new MethodMatcher().declaredClass("android.view.View").name("setVisibility")))));
        Set<String> candidates = new LinkedHashSet<>();
        Set<String> finalCandidates = new LinkedHashSet<>();
        if (list != null) {
            for (int i = 0; i < list.size(); i++) {
                MethodData md = list.get(i);
                MethodDataList invokes = md.getInvokes();
                boolean hasStrokeOrArgb = false;
                if (invokes != null) {
                    for (int j = 0; j < invokes.size(); j++) {
                        MethodData inv = invokes.get(j);
                        String cls = inv.getDeclaredClassName();
                        String mName = inv.getMethodName();
                        if (("android.graphics.drawable.GradientDrawable".equals(cls) && "setStroke".equals(mName))
                                || ("android.graphics.Color".equals(cls) && "argb".equals(mName))) {
                            hasStrokeOrArgb = true;
                            break;
                        }
                    }
                }
                if (!hasStrokeOrArgb) {
                    candidates.add(md.getMethodName());
                    if (Modifier.isFinal(md.getModifiers())) {
                        finalCandidates.add(md.getMethodName());
                    }
                }
            }
        }
        if (candidates.size() == 1) {
            statuses.put("baseAodDrawableMethod", "OK");
            return candidates.iterator().next();
        } else if (candidates.isEmpty()) {
            statuses.put("baseAodDrawableMethod", "MISSING(0)");
            return null;
        } else if (finalCandidates.size() == 1) {
            statuses.put("baseAodDrawableMethod", "OK");
            return finalCandidates.iterator().next();
        } else {
            statuses.put("baseAodDrawableMethod", formatAmbiguous(candidates.toArray(new String[0])));
            return null;
        }
    }

    /**
     * Resolves {@code SettingsHelper}'s zero-arg boolean lockscreen notification check ({@code A()}),
     * tracing the {@code LOCK_SCREEN_SHOW_NOTIFICATIONS} key field initialized in
     * {@code SettingsHelper.<clinit>} and intersecting with NowBar/AOD notification callers when
     * multiple aliases (e.g. Phone vs SubUI/NIO getters) read the same key.
     */
    static String resolveShowNotiLockscreenMethod(
            DexKitBridge bridge, ClassData settingsCd, String settingsHelperClass, Map<String, String> statuses) {
        if (settingsHelperClass == null || settingsCd == null) {
            statuses.put("showNotiLockscreenMethod", "SKIPPED(settingsHelperClass missing)");
            return null;
        }
        Set<String> tracedCandidates = resolveShowNotiLockscreenByKeyField(
                bridge, settingsCd, settingsHelperClass);
        if (tracedCandidates.size() == 1) {
            statuses.put("showNotiLockscreenMethod", "OK");
            return tracedCandidates.iterator().next();
        }

        Set<String> firstAmbiguous = tracedCandidates.size() > 1 ? tracedCandidates : null;
        String[] callerMarkers = {
                "isAODNotificationEnabled: AOD - ",
                "registerItemUpdateReceiver",
                "com.samsung.android.intent.action.NOW_BAR_CONTENTS",
                "lock_screen_show_notifications_on_keyguard"
        };
        for (int m = 0; m < callerMarkers.length; m++) {
            Set<String> candidates = findNoArgBooleanInvokesByCallerMarker(
                    bridge, callerMarkers[m], settingsHelperClass, m == 0);
            if (!tracedCandidates.isEmpty()) {
                candidates.retainAll(tracedCandidates);
            }
            if (candidates.size() == 1) {
                statuses.put("showNotiLockscreenMethod", "OK");
                return candidates.iterator().next();
            }
            if (candidates.size() > 1 && firstAmbiguous == null) {
                firstAmbiguous = candidates;
            }
        }

        if (firstAmbiguous != null) {
            return selectUniqueCandidate(firstAmbiguous, "showNotiLockscreenMethod", statuses);
        }
        statuses.put("showNotiLockscreenMethod", "MISSING(0)");
        return null;
    }

    private static Set<String> findNoArgBooleanInvokesByCallerMarker(
            DexKitBridge bridge, String marker, String targetClass, boolean allowGlobalFallback) {
        MethodDataList callers = bridge.findMethod(FindMethod.create()
                .searchPackages(SEARCH_PKG)
                .matcher(new MethodMatcher().usingStrings(marker)));
        if ((callers == null || callers.isEmpty()) && allowGlobalFallback) {
            callers = bridge.findMethod(FindMethod.create()
                    .matcher(new MethodMatcher().usingStrings(marker)));
        }
        return collectNoArgBooleanInvokes(callers, targetClass);
    }

    private static Set<String> resolveShowNotiLockscreenByKeyField(
            DexKitBridge bridge, ClassData settingsCd, String settingsHelperClass) {
        MethodDataList keyInitMethods = bridge.findMethod(FindMethod.create()
                .matcher(new MethodMatcher().usingStrings("LOCK_SCREEN_SHOW_NOTIFICATIONS")));
        Set<String> holderWrittenFields = collectWrittenStringFieldKeys(keyInitMethods);
        if (holderWrittenFields.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Set<String> pairedShFields = findSettingsFieldsPairedWithHolder(
                settingsCd, settingsHelperClass, holderWrittenFields);
        if (pairedShFields.isEmpty()) {
            return new LinkedHashSet<>();
        }

        MethodDataList getters = settingsCd.findMethod(FindMethod.create()
                .matcher(new MethodMatcher().returnType("boolean").paramCount(0)));
        if (getters == null || getters.isEmpty()) {
            return new LinkedHashSet<>();
        }

        Map<String, Set<String>> gettersByField = new LinkedHashMap<>();
        Set<String> excludedShFields = new LinkedHashSet<>();
        Set<String> positiveShFields = new LinkedHashSet<>();
        for (int i = 0; i < getters.size(); i++) {
            MethodData getter = getters.get(i);
            String readField = findFirstReadSettingsStringField(getter, settingsHelperClass, pairedShFields);
            if (readField == null) continue;
            gettersByField.computeIfAbsent(readField, k -> new LinkedHashSet<>()).add(getter.getMethodName());

            int classification = classifySettingsGetterCallers(getter);
            if (classification < 0) {
                excludedShFields.add(readField);
            } else if (classification > 0) {
                positiveShFields.add(readField);
            }
        }

        Set<String> targetFields = new LinkedHashSet<>();
        for (String shField : gettersByField.keySet()) {
            if (!excludedShFields.contains(shField)
                    && (positiveShFields.isEmpty() || positiveShFields.contains(shField))) {
                targetFields.add(shField);
            }
        }
        if (targetFields.isEmpty()) {
            for (String shField : gettersByField.keySet()) {
                if (!excludedShFields.contains(shField)) {
                    targetFields.add(shField);
                }
            }
        }

        Set<String> candidates = new LinkedHashSet<>();
        for (String shField : targetFields) {
            Set<String> methods = gettersByField.get(shField);
            if (methods != null) {
                candidates.addAll(methods);
            }
        }
        return candidates;
    }

    private static Set<String> collectWrittenStringFieldKeys(MethodDataList methods) {
        Set<String> written = new LinkedHashSet<>();
        if (methods == null) return written;
        for (int i = 0; i < methods.size(); i++) {
            MethodData md = methods.get(i);
            String owner = md.getDeclaredClassName();
            List<UsingFieldData> fields = md.getUsingFields();
            if (fields == null) continue;
            for (int j = 0; j < fields.size(); j++) {
                UsingFieldData uf = fields.get(j);
                FieldData fd = uf.getField();
                if (uf.getUsingType().isWrite()
                        && owner.equals(fd.getDeclaredClassName())
                        && "java.lang.String".equals(fd.getTypeName())) {
                    written.add(fd.getDeclaredClassName() + "#" + fd.getFieldName());
                }
            }
        }
        return written;
    }

    private static Set<String> findSettingsFieldsPairedWithHolder(
            ClassData settingsCd, String settingsHelperClass, Set<String> holderWrittenFields) {
        Set<String> paired = new LinkedHashSet<>();
        MethodDataList clinits = settingsCd.findMethod(FindMethod.create()
                .matcher(new MethodMatcher().name("<clinit>")));
        if (clinits == null || clinits.isEmpty()) return paired;

        for (int i = 0; i < clinits.size(); i++) {
            List<UsingFieldData> fields = clinits.get(i).getUsingFields();
            if (fields == null) continue;
            boolean sawHolderRead = false;
            for (int j = 0; j < fields.size(); j++) {
                UsingFieldData uf = fields.get(j);
                FieldData fd = uf.getField();
                if (uf.getUsingType().isRead()) {
                    String key = fd.getDeclaredClassName() + "#" + fd.getFieldName();
                    sawHolderRead = holderWrittenFields.contains(key);
                } else if (uf.getUsingType().isWrite()) {
                    if (sawHolderRead
                            && settingsHelperClass.equals(fd.getDeclaredClassName())
                            && "java.lang.String".equals(fd.getTypeName())) {
                        paired.add(fd.getFieldName());
                    }
                    sawHolderRead = false;
                }
            }
        }
        return paired;
    }

    private static String findFirstReadSettingsStringField(
            MethodData getter, String settingsHelperClass, Set<String> candidateFields) {
        List<UsingFieldData> fields = getter.getUsingFields();
        if (fields == null) return null;
        for (int i = 0; i < fields.size(); i++) {
            UsingFieldData uf = fields.get(i);
            FieldData fd = uf.getField();
            if (uf.getUsingType().isRead()
                    && settingsHelperClass.equals(fd.getDeclaredClassName())
                    && "java.lang.String".equals(fd.getTypeName())
                    && candidateFields.contains(fd.getFieldName())) {
                return fd.getFieldName();
            }
        }
        return null;
    }

    /**
     * Classifies a getter reading a {@code SettingsHelper} holder-initialized string field:
     * {@code -1} if called by clock-contrast/battery/setup paths, {@code +1} if called by
     * lockscreen/AOD notification paths, or {@code 0} if ambiguous/callerless.
     */
    private static int classifySettingsGetterCallers(MethodData getter) {
        MethodDataList callers = getter.getCallers();
        if (callers == null || callers.isEmpty()) return 0;
        boolean hasNoti = false;
        for (int i = 0; i < callers.size(); i++) {
            MethodData caller = callers.get(i);
            String cls = caller.getDeclaredClassName();
            if ("com.samsung.android.app.facewidget.utils.KeyguardClockProvider".equals(cls)
                    || cls.startsWith("com.samsung.android.uniform.widget.battery.")) {
                return -1;
            }
            List<String> strs = caller.getUsingStrings();
            if (strs != null) {
                for (int s = 0; s < strs.size(); s++) {
                    String st = strs.get(s);
                    if (st.startsWith("calculateIsClockBlurEffectEnabled")
                            || st.contains("isNotPaletteInHighContrastFont")
                            || st.contains("user_setup_complete")) {
                        return -1;
                    }
                    if ("onChange: lockScreenShowNotifications=".equals(st)
                            || "subscreen_show_notification".equals(st)
                            || "cover_screen_show_notification".equals(st)
                            || "isAODNotificationEnabled: AOD - ".equals(st)
                            || "com.samsung.android.intent.action.NOW_BAR_CONTENTS".equals(st)) {
                        hasNoti = true;
                    }
                }
            }
            if ("com.samsung.android.app.facewidget.nio.FaceWidgetKeyguardNIOController".equals(cls)
                    || "com.samsung.android.app.subui.ui.util.SubUiSettingsHelper".equals(cls)) {
                hasNoti = true;
            }
        }
        return hasNoti ? 1 : 0;
    }

    private static Set<String> collectNoArgBooleanInvokes(MethodDataList callers, String targetClass) {
        Set<String> candidates = new LinkedHashSet<>();
        if (callers == null || targetClass == null) {
            return candidates;
        }
        for (int i = 0; i < callers.size(); i++) {
            MethodData caller = callers.get(i);
            MethodDataList invokes = caller.getInvokes();
            if (invokes == null) continue;
            for (int j = 0; j < invokes.size(); j++) {
                MethodData inv = invokes.get(j);
                if (targetClass.equals(inv.getDeclaredClassName())
                        && "boolean".equals(inv.getReturnTypeName())
                        && inv.getParamCount() == 0) {
                    candidates.add(inv.getMethodName());
                }
            }
        }
        return candidates;
    }

    private static ClassData findUniqueClass(
            DexKitBridge bridge, FindClass query, String slotKey, Map<String, String> statuses) {
        ClassDataList list = bridge.findClass(query);
        int count = list != null ? list.size() : 0;
        if (count == 1) {
            statuses.put(slotKey, "OK");
            return list.get(0);
        } else if (count == 0) {
            statuses.put(slotKey, "MISSING(0)");
            return null;
        } else {
            String[] names = new String[Math.min(count, 4)];
            for (int i = 0; i < names.length; i++) {
                names[i] = list.get(i).getName();
            }
            statuses.put(slotKey, "AMBIGUOUS(" + count + ": " + joinSamples(names, count) + ")");
            return null;
        }
    }

    private static String findUniqueMethod(
            ClassData cls, FindMethod query, String slotKey, Map<String, String> statuses) {
        MethodData md = findUniqueMethodData(cls, query, slotKey, statuses);
        return md != null ? md.getMethodName() : null;
    }

    private static MethodData findUniqueMethodData(
            ClassData cls, FindMethod query, String slotKey, Map<String, String> statuses) {
        MethodDataList list = cls.findMethod(query);
        int count = list != null ? list.size() : 0;
        if (count == 1) {
            statuses.put(slotKey, "OK");
            return list.get(0);
        } else if (count == 0) {
            statuses.put(slotKey, "MISSING(0)");
            return null;
        } else {
            String[] names = new String[Math.min(count, 4)];
            for (int i = 0; i < names.length; i++) {
                MethodData md = list.get(i);
                names[i] = DiagnosticsTelemetryHelper.formatMethodCandidate(
                        md.getMethodName(), md.getParamTypeNames(), md.getReturnTypeName());
            }
            statuses.put(slotKey, "AMBIGUOUS(" + count + ": " + joinSamples(names, count) + ")");
            return null;
        }
    }

    private static String formatAmbiguous(String[] names) {
        return "AMBIGUOUS(" + names.length + ": " + joinSamples(names, names.length) + ")";
    }

    private static String joinSamples(String[] samples, int totalCount) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < samples.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(samples[i]);
        }
        if (totalCount > samples.length) sb.append(", ...");
        return sb.toString();
    }
}
