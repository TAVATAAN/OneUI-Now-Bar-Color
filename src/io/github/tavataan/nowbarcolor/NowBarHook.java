package io.github.tavataan.nowbarcolor;

import android.app.Application;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.AnimatedImageDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

public class NowBarHook extends XposedModule {
    private static final String TAG = "NowBarColorHook";
    private static final Set<ClassLoader> LAYER1_CLASSLOADERS = Collections.synchronizedSet(new HashSet<ClassLoader>());
    private static final Set<ClassLoader> LAYER2_CLASSLOADERS = Collections.synchronizedSet(new HashSet<ClassLoader>());
    private static final Set<ClassLoader> PENDING_LAYER2_CLASSLOADERS = Collections.synchronizedSet(new HashSet<ClassLoader>());
    private static final Set<ClassLoader> BATTERY_HOOK_CLASSLOADERS = Collections.synchronizedSet(new HashSet<ClassLoader>());
    private static final Set<View> ACTIVE_CARDS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<View, Boolean>()));
    private static final Set<ViewGroup> ACTIVE_STACK_VIEWS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<ViewGroup, Boolean>()));
    private static final Set<Class<?>> HOOKED_STACK_BASE_CLASSES = Collections.synchronizedSet(new HashSet<Class<?>>());
    private static final Set<Class<?>> HOOKED_STACK_MAP_CLASSES = Collections.synchronizedSet(new HashSet<Class<?>>());
    private static final Set<View> ACTIVE_GENUI_BLUR_VIEWS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<View, Boolean>()));
    private static final Set<View> ACTIVE_GENUI_GUIDING_VIEWS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<View, Boolean>()));
    private static final Set<View> MEDIA_BACKDROP_SURFACES = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<View, Boolean>()));
    private static final Set<View> MEDIA_PILL_SURFACES = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<View, Boolean>()));
    private static final Set<View> STANDARD_CARD_SURFACES = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<View, Boolean>()));
    private static final List<XposedInterface.HookHandle> HOOK_HANDLES = new CopyOnWriteArrayList<>();
    private static final Set<Executable> HOOKED_EXECUTABLES = Collections.synchronizedSet(new HashSet<Executable>());

    private static volatile NowBarHook sModuleInstance = null;
    private static volatile String sProcessName = "";
    private static volatile ClassLoader sSysUiBaseClassLoader = null;
    private static volatile boolean sHotReloaded = false;
    private static volatile boolean sLoadClassHooked = false;

    private static volatile ConfigManager.Config sConfig = null;
    private static volatile WallpaperColorHelper.PaletteResult sLivePalette = null;
    private static volatile boolean sReceiverRegistered = false;
    private static volatile Context sSysUiContext = null;
    private static volatile Handler sMainHandler = null;
    private static volatile HandlerThread sIoThread = null;
    private static volatile BroadcastReceiver sBroadcastReceiver = null;
    private static volatile BroadcastReceiver sRestartBroadcastReceiver = null;
    private static volatile Context sRestartReceiverContext = null;
    private static final AtomicBoolean sRestartReceiverRegistered = new AtomicBoolean(false);
    private static final AtomicBoolean sRestartDispatched = new AtomicBoolean(false);
    private static volatile long sProcessHookInitElapsedMs = 0L;
    private static volatile String sLoadedTargetPackage = "";
    private static volatile boolean sAppCreateHooked = false;
    private static volatile ContentObserver sConfigObserver = null;
    private static volatile ContentObserver sReduceTransparencyObserver = null;
    private static volatile WallpaperManager.OnColorsChangedListener sWallpaperColorsListener = null;

    private static volatile long sWakeUntilNs = 0L;
    private static volatile boolean sWakeWatchArmed = false;
    private static volatile long sLastLockDiagPushNs = 0L;
    private static volatile long sLastAodDiagPushNs = 0L;
    private static volatile long sLastExpandedDiagPushNs = 0L;
    private static volatile String sHookTimeContextSource = "NONE";
    private static volatile String sHookMapSource = "NONE";
    private static volatile String sHookMapTarget = "none";
    private static volatile boolean sLayer1Hooked = false;
    private static volatile boolean sSemBlurHookInstalled = false;
    private static volatile boolean sLayer2CoreHooked = false;
    private static volatile int sLayer2WakeCount = 0;
    private static volatile int sLayer3Count = 0;
    private static volatile String sLastCardSummary = "";
    private static volatile String sLastLockSummary = "";
    private static volatile String sLastAodSummary = "";
    private static volatile String sLastAodLeak = "none";
    private static volatile String sLastExpandedLeak = "none";
    private static volatile String sLastLockTreeDump = "";
    private static volatile String sLastExpandedTreeDump = "";
    private static volatile String sLastAodTreeDump = "";
    private static volatile HookMap sHookMap = null;
    private static volatile NowBarCardAdapter sAdapter = NowBarAdapterFactory.fallbackForSdk();
    private static volatile WeakReference<Object> sItemManagerRef = null;
    private static volatile WeakReference<Object> sTimeoutHelperRef = new WeakReference<>(null);
    private static volatile Method sUpdateUserActivityTimeoutMethod = null;
    private static volatile boolean sLockscreenTimeoutHooked = false;
    private static volatile String sLockscreenTimeoutHookStatus = "NOT_HOOKED";
    private static volatile boolean sChargingIndicationHooked = false;
    private static volatile WeakReference<Object> sIndicationPolicyRef = new WeakReference<>(null);
    private static volatile Method sAddIndicationEventMethod = null;
    private static volatile Method sRemoveIndicationEventMethod = null;
    private static volatile Object sIndicationPosDefault = null;
    private static volatile Object sIndicationPosUpper = null;
    private static volatile Object sIndicationTypeBattery = null;
    private static volatile Object sIndicationTypeBatteryResting = null;
    private static volatile Object[] sLastSuppressedBatteryArgs = null;
    private static volatile Object[] sLastSuppressedBatteryRestingArgs = null;
    private static volatile boolean sInIndicationSync = false;
    static final long LOCKSCREEN_TIMEOUT_EXTENSION_MS = 10_000L;
    static final long LOCKSCREEN_POWER_SAVE_MAX_MS = 3_000L;
    static final long LOCKSCREEN_LIVE_DEMO_MIN_MS = 600_000L;
    private static volatile boolean sBatteryDismissedByUser = false;
    private static volatile boolean sIsChargerPlugged = false;
    private static volatile boolean sPlugStateKnown = false;
    private static volatile BatteryCapsulePolicy.VisualSnapshot sLastBatterySnapshot = null;
    private static final DiagnosticsTelemetryHelper.WarningRingBuffer WARN_RING =
            new DiagnosticsTelemetryHelper.WarningRingBuffer(10);
    private static volatile String sConfigSource = "none";
    private static volatile long sConfigLoadedWallMs = 0L;
    private static volatile String sChargingIndicationHookStatus = "not_tried";
    private static volatile String sGenUiBlurHookStatus = "not_tried";
    private static volatile String sGenUiForceWhiteHookStatus = "not_tried";
    private static volatile int sLastBriefImageContrastArgb = Color.BLACK;
    private static final Runnable sPowerConnectedFallbackRunnable = new Runnable() {
        @Override
        public void run() {
            syncPersistentBatteryCapsule(true);
        }
    };

    public NowBarHook() {}

    private static NowBarCardAdapter activeAdapter() {
        NowBarCardAdapter adapter = sAdapter;
        return adapter != null ? adapter : NowBarAdapterFactory.fallbackForSdk();
    }

    private static void logInfo(String msg) {
        logPriority(Log.INFO, msg);
    }

    private static void logWarn(String msg) {
        WARN_RING.record(msg, System.currentTimeMillis());
        logPriority(Log.WARN, msg);
    }

    private static void logPriority(int priority, String msg) {
        NowBarHook mod = sModuleInstance;
        if (mod != null) {
            try {
                mod.log(priority, TAG, msg);
                return;
            } catch (Throwable ignored) {}
        }
        if (priority >= Log.WARN) {
            Log.w(TAG, msg);
        } else {
            Log.i(TAG, msg);
        }
    }

    private static Object argAt(List<Object> args, int idx) {
        return (args != null && idx >= 0 && idx < args.size()) ? args.get(idx) : null;
    }

    private static XposedInterface.HookHandle hookExecutable(
            Executable executable, XposedInterface.Hooker hooker) {
        NowBarHook mod = sModuleInstance;
        if (mod == null || executable == null || hooker == null) return null;
        if (!HOOKED_EXECUTABLES.add(executable)) {
            return null;
        }
        try {
            XposedInterface.HookHandle handle = mod.hook(executable).intercept(hooker);
            if (handle != null) {
                HOOK_HANDLES.add(handle);
            } else {
                HOOKED_EXECUTABLES.remove(executable);
            }
            return handle;
        } catch (Throwable ignored) {
            HOOKED_EXECUTABLES.remove(executable);
            return null;
        }
    }

    /**
     * Installs an optimization hook that may coexist on an {@link Executable} already hooked by
     * Layer 1/Layer 2 without colliding with {@link #HOOKED_EXECUTABLES}.
     */
    static XposedInterface.HookHandle hookOptimizationExecutable(
            Executable executable, XposedInterface.Hooker hooker) {
        NowBarHook mod = sModuleInstance;
        if (mod == null || executable == null || hooker == null) return null;
        try {
            XposedInterface.HookHandle handle = mod.hook(executable).intercept(hooker);
            if (handle != null) {
                HOOK_HANDLES.add(handle);
            }
            return handle;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int hookAllMethods(
            Class<?> targetClass, String methodName, XposedInterface.Hooker hooker) {
        if (targetClass == null || methodName == null || hooker == null) return 0;
        int count = 0;
        for (Method m : targetClass.getDeclaredMethods()) {
            if (!m.getName().equals(methodName)) continue;
            if (Modifier.isAbstract(m.getModifiers())) continue;
            if (hookExecutable(m, hooker) != null) {
                count++;
            }
        }
        return count;
    }

    private static int hookAllConstructors(
            Class<?> targetClass, XposedInterface.Hooker hooker) {
        if (targetClass == null || hooker == null) return 0;
        int count = 0;
        for (Constructor<?> c : targetClass.getDeclaredConstructors()) {
            if (hookExecutable(c, hooker) != null) {
                count++;
            }
        }
        return count;
    }

    private static SharedPreferences getModuleRemotePrefs(String group) {
        NowBarHook mod = sModuleInstance;
        if (mod == null || group == null) return null;
        try {
            if ((mod.getFrameworkProperties() & XposedInterface.PROP_CAP_REMOTE) == 0) {
                return null;
            }
            return mod.getRemotePreferences(group);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // Main-thread request state; slow provider/wallpaper work runs on one worker.
    private static Handler sIoHandler;
    private static int sConfigVersion;
    private static boolean sWallpaperRequested;
    private static boolean sRefreshPosted;
    private static boolean sLoadRunning;
    private static boolean sReloadAfterFlight;

    private static synchronized Handler ensureIoHandler() {
        Handler h = sIoHandler;
        if (h == null) {
            HandlerThread worker = new HandlerThread(
                    "NowBarColor-IO", android.os.Process.THREAD_PRIORITY_BACKGROUND);
            worker.start();
            sIoThread = worker;
            h = new Handler(worker.getLooper());
            sIoHandler = h;
        }
        return h;
    }

    private static final Runnable RELOAD = new Runnable() {
        @Override public void run() {
            final Context context = sSysUiContext;
            if (context == null) return;
            if (sLoadRunning) {
                sReloadAfterFlight = true;
                return;
            }
            sLoadRunning = true;
            final int version = sConfigVersion;
            final boolean wallpaper = sWallpaperRequested || sLivePalette == null;
            sWallpaperRequested = false;
            ensureIoHandler().post(new Runnable() {
                @Override public void run() {
                    ConfigManager.Config loadedConfig = null;
                    WallpaperColorHelper.PaletteResult loadedPalette = null;
                    try {
                        android.content.SharedPreferences remote = getModuleRemotePrefs(ConfigManager.PREFS_NAME);
                        loadedConfig = ConfigManager.loadFromRemotePreferences(remote, context);
                        if (loadedConfig != null) {
                            sConfigSource = (remote != null) ? "RemotePrefs" : "Provider";
                            sConfigLoadedWallMs = System.currentTimeMillis();
                        }
                        if (wallpaper) loadedPalette = WallpaperColorHelper.extractLockWallpaperPalette(context, false);
                    } catch (Throwable t) {
                        logWarn("background config load failed: " + t.getMessage());
                    }
                    final ConfigManager.Config config = loadedConfig;
                    final WallpaperColorHelper.PaletteResult palette = loadedPalette;
                    Handler main = getMainHandler();
                    if (main != null) main.post(new Runnable() {
                        @Override public void run() {
                            // A direct broadcast or newer request must win over an older read.
                            if (config != null && version == sConfigVersion) sConfig = config;
                            if (palette != null) sLivePalette = palette;
                            sLoadRunning = false;
                            refreshAllActiveCards();
                            syncPersistentBatteryCapsule(false);
                            refreshLockscreenChargingIndication();
                            refreshLockscreenTimeout();
                            if (sReloadAfterFlight) {
                                sReloadAfterFlight = false;
                                Handler handler = getMainHandler();
                                if (handler != null) {
                                    handler.removeCallbacks(RELOAD);
                                    handler.post(RELOAD);
                                }
                            }
                        }
                    });
                }
            });
        }
    };

    private static Handler getMainHandler() {
        if (sMainHandler == null) {
            Looper mainLooper = Looper.getMainLooper();
            if (mainLooper != null) {
                sMainHandler = new Handler(mainLooper);
            }
        }
        return sMainHandler;
    }

    /** Track only presentation changes, not animation progress or notification text. */
    private static final class MediaPresentation {
        final MediaLayer stack = new MediaLayer();
        final MediaLayer normal = new MediaLayer();
        boolean initialized;
        boolean collapsed;
        float aodProgress;
        boolean hideBgOnAod;

        boolean capture(View card) {
            boolean nowCollapsed = isCollapsedLockscreenCapsule(card);
            float nowAodProgress = getCardAodProgress(card);
            ConfigManager.Config cfg = sConfig;
            boolean nowHideBgOnAod = cfg != null && cfg.hideBgOnAod;
            boolean changed = !initialized || collapsed != nowCollapsed
                    || hideBgOnAod != nowHideBgOnAod
                    || Math.abs(aodProgress - nowAodProgress) > 0.001f;
            initialized = true;
            collapsed = nowCollapsed;
            aodProgress = nowAodProgress;
            hideBgOnAod = nowHideBgOnAod;
            boolean inspectStackGradient = nowCollapsed && (!nowHideBgOnAod || nowAodProgress < 0.995f);
            boolean inspectBackdrop = shouldCustomizeCatMedia();
            // Evaluate both even when another part has changed.
            NowBarCardAdapter adapter = activeAdapter();
            changed |= stack.capture(adapter.resolveMediaPillSurface(card), inspectStackGradient);
            changed |= normal.capture(adapter.resolveMediaBackdropSurface(card), inspectBackdrop);
            return changed;
        }
    }

    private static final class MediaLayer {
        WeakReference<View> viewRef;
        WeakReference<android.graphics.drawable.Drawable> backgroundRef;
        WeakReference<Object> blurRef;
        int visibility = -1;
        boolean hasAlpha;
        int cardBgColor;

        boolean capture(View view, boolean inspectGradient) {
            View previous = viewRef == null ? null : viewRef.get();
            android.graphics.drawable.Drawable background = view == null ? null : view.getBackground();
            android.graphics.drawable.Drawable oldBackground = backgroundRef == null ? null : backgroundRef.get();
            Object blurInfo = CapsuleStyle.getBlurInfo(view);
            Object oldBlurInfo = blurRef == null ? null : blurRef.get();
            int nextVisibility = view == null ? -1 : view.getVisibility();
            boolean nextAlpha = view != null && view.getAlpha() > 0f;
            int nextCardBg = inspectGradient ? readCardBackgroundColor(view) : 0;
            boolean changed = previous != view || oldBackground != background
                    || oldBlurInfo != blurInfo
                    || visibility != nextVisibility || hasAlpha != nextAlpha
                    || (inspectGradient && cardBgColor != nextCardBg);
            if (previous != view) viewRef = view == null ? null : new WeakReference<>(view);
            if (oldBackground != background) backgroundRef = background == null ? null : new WeakReference<>(background);
            if (oldBlurInfo != blurInfo) blurRef = blurInfo == null ? null : new WeakReference<>(blurInfo);
            visibility = nextVisibility;
            hasAlpha = nextAlpha;
            cardBgColor = nextCardBg;
            return changed || (inspectGradient && CapsuleStyle.needsGradientRepair(view));
        }
    }

    private static int readCardBackgroundColor(View view) {
        if (view == null) return 0;
        Method getter = ReflectionCache.method(view.getClass(), "getCardBackgroundColor");
        if (getter == null) return 0;
        try {
            Object res = getter.invoke(view);
            if (res instanceof android.content.res.ColorStateList) {
                return ((android.content.res.ColorStateList) res).getDefaultColor();
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    /** Coalesce requests. Observes pre-draw state continuously on media or briefly during screen-wake transitions. */
    private static final class CardUpdate implements ViewTreeObserver.OnPreDrawListener,
            View.OnAttachStateChangeListener {
        final WeakReference<View> cardRef;
        WeakReference<ViewGroup> lastStackRef;
        ViewTreeObserver observer;
        boolean applying;
        boolean dirty;
        boolean applyingExpandedColor;
        Method pendingExpandedColor;
        Object pendingDarkAmount;
        final MediaPresentation media;
        final MediaLayer wakeSurface;

        CardUpdate(View card) {
            cardRef = new WeakReference<>(card);
            boolean isMedia = card.getClass().getName().endsWith("NowBarMediaCardView");
            media = isMedia ? new MediaPresentation() : null;
            wakeSurface = isMedia ? null : new MediaLayer();
            card.addOnAttachStateChangeListener(this);
        }

        void request() {
            View card = cardRef.get();
            if (card == null || applying || !card.isAttachedToWindow()) return;
            boolean wasDirty = dirty;
            dirty = true;
            if (observer != null) {
                if (!wasDirty) card.invalidate();
                return;
            }
            ViewTreeObserver tree = card.getViewTreeObserver();
            if (!tree.isAlive()) return;
            observer = tree;
            tree.addOnPreDrawListener(this);
            card.invalidate();
        }

        void remove() {
            if (observer == null) return;
            ViewTreeObserver tree = observer;
            observer = null;
            if (!tree.isAlive()) {
                View card = cardRef.get();
                tree = card == null ? null : card.getViewTreeObserver();
            }
            if (tree != null && tree.isAlive()) tree.removeOnPreDrawListener(this);
        }

        @Override public boolean onPreDraw() {
            View card = cardRef.get();
            if (card == null || !card.isAttachedToWindow()) {
                remove();
                return true;
            }
            Method colorMethod = pendingExpandedColor;
            Object darkAmount = pendingDarkAmount;
            pendingExpandedColor = null;
            pendingDarkAmount = null;
            if (colorMethod != null) {
                applyingExpandedColor = true;
                try {
                    colorMethod.invoke(card, darkAmount);
                } catch (ReflectiveOperationException error) {
                    logInfo("Expanded color update failed: " + error);
                } finally {
                    applyingExpandedColor = false;
                }
            }
            boolean inWakeWatch = isWakeTransitionWatchActive();
            if (media == null && !inWakeWatch) {
                remove();
            } else if (media != null && (!sScreenOn || sUserPresent) && !inWakeWatch && !dirty) {
                remove();
                return true;
            }

            boolean changed = false;
            if (media != null) {
                changed = media.capture(card);
            } else if (inWakeWatch && wakeSurface != null) {
                View surface = resolveStandardWakeSurface(card);
                if (surface != null) {
                    changed = wakeSurface.capture(surface, true);
                }
            }
            if (!dirty && !changed) return true;
            dirty = false;
            applying = true;
            try { applyOrRestoreCardBackground(card); }
            finally {
                applying = false;
                // Ignore our own drawable changes on the next frame.
                if (media != null) media.capture(card);
                else if (inWakeWatch && wakeSurface != null) {
                    View surface = resolveStandardWakeSurface(card);
                    if (surface != null) wakeSurface.capture(surface, true);
                }
            }
            return true;
        }

        @Override public void onViewAttachedToWindow(View view) {
            if (view != null && isCardStackContainer(view.getParent())) {
                ViewGroup stack = (ViewGroup) view.getParent();
                lastStackRef = new WeakReference<>(stack);
                registerStackView(stack);
                requestStackNeonRefresh(stack);
            }
            request();
        }
        @Override public void onViewDetachedFromWindow(View view) {
            pendingExpandedColor = null;
            pendingDarkAmount = null;
            remove();
            CapsuleStyle.stopAndReleaseImageAnimation(view);
            CapsuleStyle.stopAndReleaseImageAnimation(resolveStandardWakeSurface(view));
            detachNeonBorderForCard(view);
            ViewGroup prevStack = lastStackRef != null ? lastStackRef.get() : null;
            lastStackRef = null;
            if (prevStack != null && prevStack.isAttachedToWindow()) {
                requestStackNeonRefresh(prevStack);
            }
            if (MediaLyricsController.isInitialized()) {
                MediaLyricsController.getInstance().onCardDetached(view);
            }
            restoreBuriedCardContentIfNeeded(view);
            if (view != null && view.getClass().getName().endsWith("NowBarMediaCardView")) {
                restoreMediaForegroundVisibility(view);
                NowBarCardAdapter adapter = activeAdapter();
                CapsuleStyle.stopAndReleaseImageAnimation(adapter.resolveMediaPillSurface(view));
                CapsuleStyle.stopAndReleaseImageAnimation(adapter.resolveMediaBackdropSurface(view));
            }
        }

        void dispose() {
            remove();
            lastStackRef = null;
            View card = cardRef.get();
            if (card != null) {
                try {
                    card.removeOnAttachStateChangeListener(this);
                } catch (Throwable ignored) {}
                InstanceTags.set(card, "nb_update", null);
            }
        }
    }

    private static View resolveStandardWakeSurface(View card) {
        if (card == null) return null;
        NowBarCardAdapter adapter = activeAdapter();
        if (card.getClass().getName().endsWith("NowBarBriefCardView")) {
            View briefBg = adapter.resolveBriefBackgroundView(card);
            if (briefBg != null) return briefBg;
        }
        return adapter.resolveCardContainer(card);
    }

    private static boolean isWakeTransitionWatchActive() {
        if (!sWakeWatchArmed) return false;
        if ((sWakeUntilNs - System.nanoTime()) > 0L) {
            return true;
        }
        sWakeWatchArmed = false;
        return false;
    }

    private static void armWakeTransitionWatch(long durationMs) {
        sWakeUntilNs = System.nanoTime() + durationMs * 1_000_000L;
        sWakeWatchArmed = true;
    }

    static void removeOptimizationHook(XposedInterface.HookHandle handle) {
        if (handle == null) return;
        handle.unhook();
        HOOK_HANDLES.remove(handle);
    }

    private static String expandedColorStatus = "NOT_INSTALLED";

    private static void hookExpandedColorUpdates(ClassLoader loader, HookMap map) {
        if (!"com.android.systemui".equals(sProcessName)) return;
        try {
            Class<?> type = loader.loadClass(
                    map.optimization("ongoingClass"));
            final Method method = type.getDeclaredMethod(map.optimization("expandedColor"), float.class);
            if (method.getReturnType() != void.class) return;
            method.setAccessible(true);
            XposedInterface.HookHandle installed = hookExecutable(method, new XposedInterface.Hooker() {
                @Override public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    View card = (View) chain.getThisObject();
                    if (Looper.myLooper() != Looper.getMainLooper() || !card.isAttachedToWindow()) {
                        return chain.proceed();
                    }
                    CardUpdate update = (CardUpdate) InstanceTags.get(card, "nb_update");
                    if (update != null && update.applyingExpandedColor) return chain.proceed();
                    requestCardUpdate(card);
                    update = (CardUpdate) InstanceTags.get(card, "nb_update");
                    if (update == null || update.observer == null) return chain.proceed();
                    update.pendingExpandedColor = method;
                    update.pendingDarkAmount = chain.getArgs().get(0);
                    return null;
                }
            });
            expandedColorStatus = installed == null ? "FAILED" : "ACTIVE";
        } catch (ReflectiveOperationException | IllegalStateException error) {
            expandedColorStatus = "SKIPPED: " + error.getMessage();
            logInfo("Expanded color batching unavailable: " + error);
        }
    }

    private static void requestCardUpdate(final View card) {
        if (card == null) return;
        Handler handler = getMainHandler();
        if (handler == null) return;
        if (Looper.myLooper() != handler.getLooper()) {
            handler.post(new Runnable() {
                @Override public void run() { requestCardUpdate(card); }
            });
            return;
        }
        if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))) return;
        CardUpdate update = (CardUpdate) InstanceTags.get(card, "nb_update");
        if (update == null) {
            update = new CardUpdate(card);
            InstanceTags.set(card, "nb_update", update);
            ACTIVE_CARDS.add(card);
        }
        if (isCardStackContainer(card.getParent())) {
            ViewGroup stack = (ViewGroup) card.getParent();
            update.lastStackRef = new WeakReference<>(stack);
            registerStackView(stack);
        }
        ensureSystemUiListeners(card.getContext());
        update.request();
    }

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        sModuleInstance = this;
        if (sProcessHookInitElapsedMs <= 0L) {
            sProcessHookInitElapsedMs = SystemClock.elapsedRealtime();
        }
        if (param != null) {
            String proc = param.getProcessName();
            if (proc != null) {
                sProcessName = proc;
            }
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        sModuleInstance = this;
        if (param == null) return;

        String pkg = param.getPackageName();
        if (!ProcessRestartGuard.isSupportedTargetPackage(pkg)) {
            return;
        }

        // Skip auxiliary subprocesses (:provider, :screenshot, :edgelighting) in SystemUI, AOD_Service, and ClockPack
        String processName = sProcessName;
        if (processName == null || processName.isEmpty()) {
            ApplicationInfo ai = param.getApplicationInfo();
            if (ai != null && ai.processName != null) {
                processName = ai.processName;
            }
        }
        if (processName != null && processName.contains(":")) {
            return;
        }

        sLoadedTargetPackage = pkg;
        if (sProcessHookInitElapsedMs <= 0L) {
            sProcessHookInitElapsedMs = SystemClock.elapsedRealtime();
        }
        logInfo("Loaded into package " + pkg);
        ensureRestartReceiverSetup();

        if (ProcessRestartGuard.isAodOrClockPackPackage(pkg)) {
            hookAodPluginClassLoader(param.getClassLoader());
            return;
        }

        sSysUiBaseClassLoader = param.getClassLoader();
        hookLockscreenTimeout(sSysUiBaseClassLoader);
        hookLockscreenChargingIndication(sSysUiBaseClassLoader);
        installClassLoaderHook();
    }

    @Override
    public boolean onHotReloading(HotReloadingParam param) {
        Object timeoutHelper = sTimeoutHelperRef.get();
        ClassLoader baseSysUiCl = sSysUiBaseClassLoader;
        Context appCtx = resolveActivityThreadApplication();
        cleanupForHotReload();
        HashMap<String, Object> saved = new HashMap<>();
        saved.put("context", appCtx != null ? appCtx : sSysUiContext);
        saved.put("processName", sProcessName);
        saved.put("loadedTargetPackage", sLoadedTargetPackage);
        saved.put("hookInitElapsedMs", sProcessHookInitElapsedMs);
        if (baseSysUiCl != null) {
            saved.put("sysUiBaseClassLoader", baseSysUiCl);
        }
        if (timeoutHelper != null) {
            saved.put("timeoutHelper", timeoutHelper);
            ClassLoader sysUiCl = timeoutHelper.getClass().getClassLoader();
            if (sysUiCl != null) {
                saved.put("sysUiClassLoader", sysUiCl);
            }
        }
        if (sHookMap != null) {
            String json = sHookMap.toJson();
            if (json != null) saved.put("hookMapJson", json);
        }
        if (sConfig != null) {
            saved.put("configJson", sConfig.toJsonString());
        }
        ArrayList<ClassLoader> classLoaders = new ArrayList<>();
        synchronized (LAYER1_CLASSLOADERS) {
            classLoaders.addAll(LAYER1_CLASSLOADERS);
        }
        synchronized (LAYER2_CLASSLOADERS) {
            for (ClassLoader cl : LAYER2_CLASSLOADERS) {
                if (cl != null && !classLoaders.contains(cl)) classLoaders.add(cl);
            }
        }
        synchronized (PENDING_LAYER2_CLASSLOADERS) {
            for (ClassLoader cl : PENDING_LAYER2_CLASSLOADERS) {
                if (cl != null && !classLoaders.contains(cl)) classLoaders.add(cl);
            }
        }
        saved.put("classLoaders", classLoaders);

        ArrayList<View> cards;
        synchronized (ACTIVE_CARDS) {
            cards = new ArrayList<>(ACTIVE_CARDS);
        }
        saved.put("cards", cards);
        ArrayList<View> styledCards = new ArrayList<>();
        ArrayList<Object[]> cardStates = new ArrayList<>();
        for (View card : cards) {
            if (card == null) continue;
            if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_custom_applied"))) {
                styledCards.add(card);
            }
            cardStates.add(new Object[]{
                    card,
                    InstanceTags.get(card, "nb_lockscreen_mode"),
                    InstanceTags.get(card, "nb_dozing"),
                    InstanceTags.get(card, "nb_initial_dozing"),
                    InstanceTags.get(card, "nb_dark_amount"),
                    InstanceTags.get(card, "nb_expanded"),
                    InstanceTags.get(card, "nb_card_state"),
                    InstanceTags.get(card, "nb_cached_item")
            });
        }
        saved.put("styledCards", styledCards);
        saved.put("cardStates", cardStates);

        ArrayList<View> blurViews;
        synchronized (ACTIVE_GENUI_BLUR_VIEWS) {
            blurViews = new ArrayList<>(ACTIVE_GENUI_BLUR_VIEWS);
        }
        saved.put("blurViews", blurViews);
        ArrayList<Object[]> blurStates = new ArrayList<>();
        for (View bv : blurViews) {
            if (bv == null) continue;
            blurStates.add(new Object[]{
                    bv,
                    InstanceTags.get(bv, "nb_genui_stylebox"),
                    InstanceTags.get(bv, "nb_genui_style"),
                    InstanceTags.get(bv, "nb_genui_blur_applied")
            });
        }
        saved.put("blurStates", blurStates);

        synchronized (ACTIVE_GENUI_GUIDING_VIEWS) {
            saved.put("guidingViews", new ArrayList<>(ACTIVE_GENUI_GUIDING_VIEWS));
        }
        if (param != null) {
            param.setSavedInstanceState(saved);
        }
        return true;
    }

    @Override
    public void onHotReloaded(HotReloadedParam param) {
        sModuleInstance = this;
        sHotReloaded = true;
        if (param != null && param.getProcessName() != null && !param.getProcessName().isEmpty()) {
            sProcessName = param.getProcessName();
        }

        List<ClassLoader> recoveredCls = new ArrayList<>();
        List<ClassLoader> recoveredGenUiCls = new ArrayList<>();
        List<ClassLoader> recoveredSysUiCls = new ArrayList<>();
        if (param != null) {
            List<XposedInterface.HookHandle> oldHandles = param.getOldHookHandles();
            if (oldHandles != null) {
                for (XposedInterface.HookHandle handle : oldHandles) {
                    if (handle == null) continue;
                    try {
                        Executable exec = handle.getExecutable();
                        if (exec != null) {
                            Class<?> decl = exec.getDeclaringClass();
                            if (decl != null) {
                                String declName = decl.getName();
                                ClassLoader cl = decl.getClassLoader();
                                if (cl != null) {
                                    if (isFaceWidgetDeclaringClassName(declName)) {
                                        if (!recoveredCls.contains(cl)) {
                                            recoveredCls.add(cl);
                                        }
                                    } else if (declName.startsWith("com.samsung.android.genui.")) {
                                        if (!recoveredGenUiCls.contains(cl)) {
                                            recoveredGenUiCls.add(cl);
                                        }
                                    } else if (declName.startsWith("com.android.systemui.")) {
                                        if (!recoveredSysUiCls.contains(cl)) {
                                            recoveredSysUiCls.add(cl);
                                        }
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                    try {
                        handle.unhook();
                    } catch (Throwable ignored) {}
                }
            }
            // If framework reloads in-place on shared static class state, start hook tracking clean.
            HOOK_HANDLES.clear();
            HOOKED_EXECUTABLES.clear();
            LAYER1_CLASSLOADERS.clear();
            LAYER2_CLASSLOADERS.clear();
            PENDING_LAYER2_CLASSLOADERS.clear();
            BATTERY_HOOK_CLASSLOADERS.clear();
            HOOKED_STACK_BASE_CLASSES.clear();
            HOOKED_STACK_MAP_CLASSES.clear();
            sLoadClassHooked = false;
            sAppCreateHooked = false;
            sSemBlurHookInstalled = false;

            Object rawSaved = param.getSavedInstanceState();
            if (rawSaved instanceof Map<?, ?>) {
                restoreFromHotReloadState((Map<?, ?>) rawSaved, recoveredCls, recoveredSysUiCls);
            }
        }

        String proc = sProcessName;
        if (proc != null && proc.contains(":")) {
            return;
        }
        Context appCtx = resolveActivityThreadApplication();
        Context ctx = appCtx != null ? appCtx : resolveEarlyContext();
        if (appCtx != null) {
            sSysUiContext = appCtx;
            sHookTimeContextSource = "HotReload";
        }
        addClassLoaderUnique(recoveredSysUiCls, sSysUiBaseClassLoader);
        if (ctx != null) {
            addClassLoaderUnique(recoveredSysUiCls, ctx.getClassLoader());
        }
        if (!ProcessRestartGuard.isAodOrClockPackPackage(proc)) {
            installClassLoaderHook();
            hookLockscreenTimeoutAcrossLoaders(recoveredSysUiCls);
            if (!sLockscreenTimeoutHooked) {
                hookLockscreenTimeoutAcrossLoaders(recoveredCls);
            }
            hookLockscreenChargingIndicationAcrossLoaders(recoveredSysUiCls);
            if (!sChargingIndicationHooked) {
                hookLockscreenChargingIndicationAcrossLoaders(recoveredCls);
            }
        }
        for (ClassLoader cl : recoveredCls) {
            hookAodPluginClassLoader(cl);
        }
        for (ClassLoader genUiCl : recoveredGenUiCls) {
            if (genUiCl != null && !LAYER1_CLASSLOADERS.contains(genUiCl)) {
                hookGenUiClasses(genUiCl);
            }
        }
        if (ctx != null) {
            ensureRestartReceiverRegistered(ctx);
            ensureSystemUiListeners(ctx);
        }
        armWakeTransitionWatch(900L);
        refreshAllActiveCards();
        logInfo("Hot reload complete (classLoaders=" + recoveredCls.size()
                + ", genUiLoaders=" + recoveredGenUiCls.size()
                + ", activeCards=" + ACTIVE_CARDS.size()
                + ", hookHandles=" + HOOK_HANDLES.size() + ")");
    }

    private static void cleanupForHotReload() {
        LazyPanel.cleanup();
        stopAllCapsuleAnimations();
        CapsuleImageCache.evictAllAnimated();
        Handler main = getMainHandler();
        if (main != null) {
            main.removeCallbacks(RELOAD);
        }
        Context ctx = sSysUiContext;
        if (ctx != null) {
            if (sBroadcastReceiver != null) {
                try {
                    ctx.unregisterReceiver(sBroadcastReceiver);
                } catch (Throwable ignored) {}
            }
            if (sConfigObserver != null) {
                try {
                    ctx.getContentResolver().unregisterContentObserver(sConfigObserver);
                } catch (Throwable ignored) {}
            }
            if (sReduceTransparencyObserver != null) {
                try {
                    ctx.getContentResolver().unregisterContentObserver(sReduceTransparencyObserver);
                } catch (Throwable ignored) {}
            }
            if (sWallpaperColorsListener != null) {
                try {
                    WallpaperManager wm = WallpaperManager.getInstance(ctx);
                    if (wm != null) {
                        wm.removeOnColorsChangedListener(sWallpaperColorsListener);
                    }
                } catch (Throwable ignored) {}
            }
        }
        Context restartCtx = sRestartReceiverContext;
        if (restartCtx != null && sRestartBroadcastReceiver != null) {
            try {
                restartCtx.unregisterReceiver(sRestartBroadcastReceiver);
            } catch (Throwable ignored) {}
        }
        sRestartBroadcastReceiver = null;
        sRestartReceiverContext = null;
        sRestartReceiverRegistered.set(false);
        sBroadcastReceiver = null;
        sConfigObserver = null;
        sReduceTransparencyObserver = null;
        sWallpaperColorsListener = null;
        sReceiverRegistered = false;
        sTimeoutHelperRef = new WeakReference<>(null);
        sUpdateUserActivityTimeoutMethod = null;
        sLockscreenTimeoutHooked = false;
        sLockscreenTimeoutHookStatus = "NOT_HOOKED";
        sChargingIndicationHooked = false;
        sIndicationPolicyRef = new WeakReference<>(null);
        sAddIndicationEventMethod = null;
        sRemoveIndicationEventMethod = null;
        sIndicationPosDefault = null;
        sIndicationPosUpper = null;
        sIndicationTypeBattery = null;
        sIndicationTypeBatteryResting = null;
        sLastSuppressedBatteryArgs = null;
        sLastSuppressedBatteryRestingArgs = null;
        sInIndicationSync = false;

        if (sIoHandler != null) {
            try {
                sIoHandler.removeCallbacksAndMessages(null);
            } catch (Throwable ignored) {}
        }
        if (sIoThread != null) {
            try {
                sIoThread.quitSafely();
            } catch (Throwable ignored) {}
        }
        sIoHandler = null;
        sIoThread = null;

        List<View> cards;
        synchronized (ACTIVE_CARDS) {
            cards = new ArrayList<>(ACTIVE_CARDS);
        }
        for (View card : cards) {
            if (card == null) continue;
            Object obj = InstanceTags.get(card, "nb_update");
            if (obj instanceof CardUpdate) {
                ((CardUpdate) obj).dispose();
            }
        }
        cleanupGenUiAttachListeners(ACTIVE_GENUI_BLUR_VIEWS);
        cleanupGenUiAttachListeners(ACTIVE_GENUI_GUIDING_VIEWS);
        cleanupStackViews();
    }

    private static void restoreFromHotReloadState(
            Map<?, ?> saved, List<ClassLoader> recoveredCls, List<ClassLoader> recoveredSysUiCls) {
        Object ctxObj = saved.get("context");
        if (ctxObj instanceof Context) {
            sSysUiContext = (Context) ctxObj;
            sHookTimeContextSource = "HotReload";
        }
        Object timeoutHelperObj = saved.get("timeoutHelper");
        if (timeoutHelperObj != null) {
            sTimeoutHelperRef = new WeakReference<>(timeoutHelperObj);
        }
        Object sysUiClObj = saved.get("sysUiClassLoader");
        if (sysUiClObj instanceof ClassLoader) {
            addClassLoaderUnique(recoveredSysUiCls, (ClassLoader) sysUiClObj);
        }
        Object baseSysUiClObj = saved.get("sysUiBaseClassLoader");
        if (baseSysUiClObj instanceof ClassLoader) {
            sSysUiBaseClassLoader = (ClassLoader) baseSysUiClObj;
            addClassLoaderUnique(recoveredSysUiCls, (ClassLoader) baseSysUiClObj);
        }
        Object procObj = saved.get("processName");
        if ((sProcessName == null || sProcessName.isEmpty()) && procObj instanceof String) {
            sProcessName = (String) procObj;
        }
        Object targetPkgObj = saved.get("loadedTargetPackage");
        if ((sLoadedTargetPackage == null || sLoadedTargetPackage.isEmpty())
                && targetPkgObj instanceof String
                && ProcessRestartGuard.isSupportedTargetPackage((String) targetPkgObj)) {
            sLoadedTargetPackage = (String) targetPkgObj;
        }
        Object initMsObj = saved.get("hookInitElapsedMs");
        if (sProcessHookInitElapsedMs <= 0L && initMsObj instanceof Long && ((Long) initMsObj) > 0L) {
            sProcessHookInitElapsedMs = (Long) initMsObj;
        }
        Object mapJson = saved.get("hookMapJson");
        if (mapJson instanceof String) {
            HookMap restoredMap = HookMap.fromJson((String) mapJson);
            if (restoredMap != null) {
                sHookMap = restoredMap;
                sHookMapSource = "HotReload";
                sHookMapTarget = restoredMap.targetPkg + " | " + restoredMap.aodVersionName
                        + " (" + restoredMap.aodVersionCode + ") ["
                        + restoredMap.countResolvedSlots() + "/" + restoredMap.totalSlotCount() + "]";
            }
        }
        Object cfgJson = saved.get("configJson");
        if (cfgJson instanceof String) {
            sConfig = ConfigManager.Config.fromJsonString((String) cfgJson);
            if (sConfig != null) {
                sConfigSource = "HotReload";
                sConfigLoadedWallMs = System.currentTimeMillis();
            }
        }
        Object clsObj = saved.get("classLoaders");
        if (clsObj instanceof List<?>) {
            for (Object item : (List<?>) clsObj) {
                if (item instanceof ClassLoader && !recoveredCls.contains(item)) {
                    recoveredCls.add((ClassLoader) item);
                }
            }
        }
        Object cardsObj = saved.get("cards");
        if (cardsObj instanceof List<?>) {
            for (Object item : (List<?>) cardsObj) {
                if (item instanceof View) ACTIVE_CARDS.add((View) item);
            }
        }
        Object styledObj = saved.get("styledCards");
        if (styledObj instanceof List<?>) {
            for (Object item : (List<?>) styledObj) {
                if (item instanceof View) InstanceTags.set(item, "nb_custom_applied", Boolean.TRUE);
            }
        }
        Object cardStatesObj = saved.get("cardStates");
        if (cardStatesObj instanceof List<?>) {
            String[] keys = new String[]{
                    "nb_lockscreen_mode", "nb_dozing", "nb_initial_dozing",
                    "nb_dark_amount", "nb_expanded", "nb_card_state", "nb_cached_item"
            };
            for (Object entry : (List<?>) cardStatesObj) {
                if (!(entry instanceof Object[])) continue;
                Object[] row = (Object[]) entry;
                if (row.length < keys.length + 1 || !(row[0] instanceof View)) continue;
                for (int i = 0; i < keys.length; i++) {
                    if (row[i + 1] != null) {
                        InstanceTags.set(row[0], keys[i], row[i + 1]);
                    }
                }
            }
        }
        Object blurObj = saved.get("blurViews");
        if (blurObj instanceof List<?>) {
            for (Object item : (List<?>) blurObj) {
                if (item instanceof View) {
                    View bv = (View) item;
                    ACTIVE_GENUI_BLUR_VIEWS.add(bv);
                    ensureGenUiAttachListener(bv, true);
                }
            }
        }
        Object blurStatesObj = saved.get("blurStates");
        if (blurStatesObj instanceof List<?>) {
            for (Object entry : (List<?>) blurStatesObj) {
                if (!(entry instanceof Object[])) continue;
                Object[] row = (Object[]) entry;
                if (row.length < 4 || !(row[0] instanceof View)) continue;
                if (row[1] != null) InstanceTags.set(row[0], "nb_genui_stylebox", row[1]);
                if (row[2] != null) InstanceTags.set(row[0], "nb_genui_style", row[2]);
                if (Boolean.TRUE.equals(row[3])) InstanceTags.set(row[0], "nb_genui_blur_applied", Boolean.TRUE);
            }
        }
        Object guidingObj = saved.get("guidingViews");
        if (guidingObj instanceof List<?>) {
            for (Object item : (List<?>) guidingObj) {
                if (item instanceof View) {
                    View gv = (View) item;
                    ACTIVE_GENUI_GUIDING_VIEWS.add(gv);
                    ensureGenUiAttachListener(gv, false);
                }
            }
        }
    }

    private static synchronized void installClassLoaderHook() {
        if (sLoadClassHooked) return;
        try {
            Method loadClass = ClassLoader.class.getDeclaredMethod("loadClass", String.class, boolean.class);
            if (hookExecutable(loadClass, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object res = chain.proceed();
                    if (res instanceof Class<?>) {
                        Object nameObj = argAt(chain.getArgs(), 0);
                        String name = nameObj instanceof String ? (String) nameObj : null;
                        if ("com.samsung.android.app.facewidget.pages.music.FaceWidgetMusicViewModel".equals(name)
                                || "com.samsung.android.app.facewidget.presentation.NowBarBriefCardView".equals(name)
                                || "com.samsung.android.app.facewidget.presentation.NowBarMediaCardView".equals(name)
                                || "com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView".equals(name)
                                || "com.samsung.android.app.facewidget.presentation.NowBarExternalViewCardView".equals(name)
                                || "com.samsung.android.app.facewidget.utils.NowBarCardStackView".equals(name)) {
                            final ClassLoader cl = ((Class<?>) res).getClassLoader();
                            if (cl != null && (!LAYER1_CLASSLOADERS.contains(cl) || !LAYER2_CLASSLOADERS.contains(cl))) {
                                Handler h = getMainHandler();
                                if (h != null) {
                                    h.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            hookAodPluginClassLoader(cl);
                                        }
                                    });
                                } else {
                                    hookAodPluginClassLoader(cl);
                                }
                            }
                        }
                    }
                    return res;
                }
            }) != null) {
                sLoadClassHooked = true;
            }
        } catch (Throwable t) {
            logWarn("ClassLoader.loadClass hook error: " + t.getMessage());
        }
    }

    private static synchronized void ensureRestartReceiverSetup() {
        Context early = resolveEarlyContext();
        if (early != null) {
            ensureRestartReceiverRegistered(early);
        }
        if (sAppCreateHooked) {
            return;
        }
        try {
            Method onCreate = Application.class.getDeclaredMethod("onCreate");
            if (hookExecutable(onCreate, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object res = chain.proceed();
                    Object self = chain.getThisObject();
                    if (self instanceof Context) {
                        ensureRestartReceiverRegistered((Context) self);
                    }
                    return res;
                }
            }) != null) {
                sAppCreateHooked = true;
            }
        } catch (Throwable t) {
            logWarn("Application.onCreate hook error: " + t.getMessage());
        }
    }

    private static String resolveHostProcessPackage(Context appCtx) {
        if (ProcessRestartGuard.isSupportedTargetPackage(sLoadedTargetPackage)) {
            return sLoadedTargetPackage;
        }
        try {
            String procName = Application.getProcessName();
            if (ProcessRestartGuard.isSupportedTargetPackage(procName)) {
                sLoadedTargetPackage = procName;
                return procName;
            }
        } catch (Throwable ignored) {}
        if (ProcessRestartGuard.isSupportedTargetPackage(sProcessName)) {
            sLoadedTargetPackage = sProcessName;
            return sProcessName;
        }
        if (appCtx != null) {
            String pkg = appCtx.getPackageName();
            if (ProcessRestartGuard.isSupportedTargetPackage(pkg)) {
                return pkg;
            }
        }
        return "";
    }

    private static void ensureRestartReceiverRegistered(Context context) {
        if (context == null || sRestartReceiverRegistered.get()) {
            return;
        }
        final Context appCtx = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        if (appCtx == null) return;
        synchronized (NowBarHook.class) {
            if (sRestartReceiverRegistered.get()) {
                return;
            }
            String procPkg = resolveHostProcessPackage(appCtx);
            if (!ProcessRestartGuard.isSupportedTargetPackage(procPkg)) {
                return;
            }
            if (sProcessHookInitElapsedMs <= 0L) {
                sProcessHookInitElapsedMs = SystemClock.elapsedRealtime();
            }
            if (ProcessRestartGuard.PKG_SYSTEMUI.equals(procPkg)) {
                try {
                    Settings.System.putLong(
                            appCtx.getContentResolver(),
                            ProcessRestartGuard.SETTING_SYSUI_HOOK_INIT_MS,
                            sProcessHookInitElapsedMs);
                } catch (Throwable ignored) {}
            }
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(ProcessRestartGuard.ACTION_RESTART_PROCESS);
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        handleProcessRestartBroadcast(appCtx, intent);
                    }
                };
                if (Build.VERSION.SDK_INT >= 33) {
                    appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    appCtx.registerReceiver(receiver, filter);
                }
                sRestartBroadcastReceiver = receiver;
                sRestartReceiverContext = appCtx;
                sRestartReceiverRegistered.set(true);
                logInfo("Process restart receiver registered for " + procPkg);
            } catch (Throwable t) {
                logWarn("Restart receiver registration error: " + t.getMessage());
            }
        }
    }

    private static void handleProcessRestartBroadcast(Context appCtx, Intent intent) {
        if (appCtx == null || intent == null) {
            return;
        }
        String action = intent.getAction();
        String targetPackage = intent.getStringExtra(ProcessRestartGuard.EXTRA_TARGET_PACKAGE);
        long sentElapsedMs = intent.getLongExtra(ProcessRestartGuard.EXTRA_SENT_ELAPSED_MS, -1L);

        PendingIntent token;
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                token = intent.getParcelableExtra(
                        ProcessRestartGuard.EXTRA_CALLER_TOKEN, PendingIntent.class);
            } else {
                @SuppressWarnings("deprecation")
                PendingIntent legacy = intent.getParcelableExtra(ProcessRestartGuard.EXTRA_CALLER_TOKEN);
                token = legacy;
            }
        } catch (Throwable t) {
            logWarn("Ignored process restart request (token_read_error)");
            return;
        }

        String creatorPackage = (token != null) ? token.getCreatorPackage() : null;
        int creatorUid = (token != null) ? token.getCreatorUid() : -1;

        int expectedModuleUid = -1;
        try {
            PackageManager pm = appCtx.getPackageManager();
            if (pm != null) {
                expectedModuleUid = pm.getPackageUid(ProcessRestartGuard.MODULE_PACKAGE, 0);
            }
        } catch (PackageManager.NameNotFoundException e) {
            logWarn("Ignored process restart request (module_not_installed)");
            return;
        } catch (Throwable t) {
            logWarn("Ignored process restart request (uid_lookup_error)");
            return;
        }

        String receiverPkg = resolveHostProcessPackage(appCtx);
        long nowElapsedMs = SystemClock.elapsedRealtime();

        ProcessRestartGuard.ValidationResult result = ProcessRestartGuard.validate(
                action,
                targetPackage,
                receiverPkg,
                creatorPackage,
                creatorUid,
                expectedModuleUid,
                sentElapsedMs,
                nowElapsedMs,
                sProcessHookInitElapsedMs,
                sRestartDispatched);

        if (!result.allowed) {
            logWarn("Ignored process restart request (" + result.rejectReason + ")");
            return;
        }

        final int pid = android.os.Process.myPid();
        logInfo("Authorized process restart for " + receiverPkg + "; terminating pid=" + pid);
        Runnable killTask = new Runnable() {
            @Override
            public void run() {
                android.os.Process.killProcess(pid);
            }
        };
        Handler main = getMainHandler();
        if (main != null) {
            main.postDelayed(killTask, ProcessRestartGuard.KILL_DELAY_MS);
        } else {
            Looper mainLooper = Looper.getMainLooper();
            if (mainLooper != null) {
                new Handler(mainLooper).postDelayed(killTask, ProcessRestartGuard.KILL_DELAY_MS);
            } else {
                killTask.run();
            }
        }
    }

    private static Context resolveActivityThreadApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method curApp = at.getMethod("currentApplication");
            Object app = curApp.invoke(null);
            if (app instanceof Context) {
                Context ctx = ((Context) app).getApplicationContext();
                return ctx != null ? ctx : (Context) app;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isFaceWidgetDeclaringClassName(String declName) {
        return declName != null && (declName.startsWith("com.samsung.android.app.facewidget.")
                || declName.startsWith("com.samsung.android.app.aodservice.")
                || declName.startsWith("com.samsung.android.uniform."));
    }

    private static void addClassLoaderUnique(List<ClassLoader> list, ClassLoader cl) {
        if (list != null && cl != null && !list.contains(cl)) {
            list.add(cl);
        }
    }

    private static void hookLockscreenTimeoutAcrossLoaders(List<ClassLoader> loaders) {
        if (loaders == null || sLockscreenTimeoutHooked) return;
        for (ClassLoader cl : loaders) {
            for (ClassLoader cur = cl; cur != null && !sLockscreenTimeoutHooked; cur = cur.getParent()) {
                hookLockscreenTimeout(cur);
            }
            if (sLockscreenTimeoutHooked) return;
        }
    }

    private static void hookLockscreenChargingIndicationAcrossLoaders(List<ClassLoader> loaders) {
        if (loaders == null || sChargingIndicationHooked) return;
        for (ClassLoader cl : loaders) {
            for (ClassLoader cur = cl; cur != null && !sChargingIndicationHooked; cur = cur.getParent()) {
                hookLockscreenChargingIndication(cur);
            }
            if (sChargingIndicationHooked) return;
        }
    }

    private static Context resolveEarlyContext() {
        if (sSysUiContext != null) {
            if ("NONE".equals(sHookTimeContextSource)) sHookTimeContextSource = "sSysUiContext";
            return sSysUiContext;
        }
        Context app = resolveActivityThreadApplication();
        if (app != null) {
            sSysUiContext = app;
            sHookTimeContextSource = "ActivityThread";
            return app;
        }
        sHookTimeContextSource = "NONE";
        return null;
    }

    static HookMap getHookMap() {
        return sHookMap;
    }

    private static String formatHookMapTarget(HookMap map) {
        if (map == null) return "NONE";
        return map.targetPkg + " | " + map.aodVersionName + " (" + map.aodVersionCode + ") ["
                + map.countResolvedSlots() + "/" + map.totalSlotCount() + "]";
    }

    private static HookMap resolveVerifiedHookMap(Context ctx) {
        PackageInfo targetPi = AodScanner.resolveTargetPackageInfo(ctx);
        String targetPkg = targetPi != null ? targetPi.packageName : null;

        HookMap rmap = HookMap.loadFromRemotePrefs(getModuleRemotePrefs(HookMap.PREF_NAME));
        if (rmap != null) {
            if (targetPi == null || rmap.matchesTarget(
                    targetPkg, targetPi.getLongVersionCode(), targetPi.lastUpdateTime)) {
                sHookMapSource = "RemotePrefs";
                sHookMapTarget = formatHookMapTarget(rmap);
                return rmap;
            }
        }

        if (ctx != null) {
            HookMap pmap = HookMap.loadFromProvider(ctx);
            if (pmap != null) {
                if (targetPi == null || pmap.matchesTarget(
                        targetPkg, targetPi.getLongVersionCode(), targetPi.lastUpdateTime)) {
                    sHookMapSource = "Provider";
                    sHookMapTarget = formatHookMapTarget(pmap);
                    return pmap;
                }
            }
        }

        if (sHookMap != null) {
            if (targetPi == null || sHookMap.matchesTarget(
                    targetPkg, targetPi.getLongVersionCode(), targetPi.lastUpdateTime)) {
                return sHookMap;
            }
        }

        sHookMapSource = (rmap != null) ? "STALE_REMOTE" : "NULL";
        return null;
    }

    private static void schedulePendingLayer2Install(final Context ctx) {
        if (ctx == null || PENDING_LAYER2_CLASSLOADERS.isEmpty()) {
            return;
        }
        ensureIoHandler().post(new Runnable() {
            @Override
            public void run() {
                final HookMap map = resolveVerifiedHookMap(ctx);
                if (map == null) return;
                Handler main = getMainHandler();
                Runnable apply = new Runnable() {
                    @Override
                    public void run() {
                        List<ClassLoader> pending;
                        synchronized (PENDING_LAYER2_CLASSLOADERS) {
                            pending = new ArrayList<>(PENDING_LAYER2_CLASSLOADERS);
                            PENDING_LAYER2_CLASSLOADERS.clear();
                        }
                        for (ClassLoader pcl : pending) {
                            if (pcl != null) {
                                installLayer2And3Hooks(pcl, map);
                            }
                        }
                        armWakeTransitionWatch(900L);
                        refreshAllActiveCards();
                        pushSystemUiTelemetryOnly(ctx);
                    }
                };
                if (main != null) {
                    main.post(apply);
                } else {
                    apply.run();
                }
            }
        });
    }

    private static boolean isFaceWidgetPluginClassLoader(ClassLoader cl, HookMap map) {
        if (cl == null) return false;
        if (map != null && map.baseCardClass != null
                && ReflectionCache.findClass(map.baseCardClass, cl) != null) {
            return true;
        }
        return ReflectionCache.findClass("com.samsung.android.app.facewidget.utils.NowBarCardStackView", cl) != null
                || ReflectionCache.findClass("com.samsung.android.app.facewidget.presentation.NowBarMediaCardView", cl) != null
                || ReflectionCache.findClass("com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView", cl) != null
                || ReflectionCache.findClass("com.samsung.android.app.facewidget.presentation.NowBarBriefCardView", cl) != null;
    }

    private static synchronized void hookAodPluginClassLoader(final ClassLoader cl) {
        if (cl == null) return;

        Context ctx = resolveEarlyContext();
        HookMap map = resolveVerifiedHookMap(ctx);
        if (!isFaceWidgetPluginClassLoader(cl, map)) {
            logInfo("Skipping non-FaceWidget ClassLoader: " + cl);
            return;
        }

        // Layer 1 + GenUI hooks (idempotent per ClassLoader, never depends on HookMap)
        if (LAYER1_CLASSLOADERS.add(cl)) {
            logInfo("Installing Layer-1 NowBar hooks in ClassLoader: " + cl);
            installLayer1Hooks(cl);
            hookGenUiClasses(cl);
        }

        if (LAYER2_CLASSLOADERS.contains(cl)) {
            return;
        }

        if (map != null) {
            PENDING_LAYER2_CLASSLOADERS.remove(cl);
            installLayer2And3Hooks(cl, map);
            if (ctx != null) {
                pushSystemUiTelemetryOnly(ctx);
            }
        } else {
            PENDING_LAYER2_CLASSLOADERS.add(cl);
            logInfo("HookMap deferred (" + sHookMapSource + "); queued ClassLoader for retry.");
            if (ctx != null) {
                schedulePendingLayer2Install(ctx);
            }
        }
    }

    private static Class<?>[] resolveKnownCardClasses(ClassLoader cl, HookMap map) {
        Class<?> mediaCardClass = ReflectionCache.findClass(
                map != null && map.mediaCardClass != null
                        ? map.mediaCardClass
                        : "com.samsung.android.app.facewidget.presentation.NowBarMediaCardView", cl);
        Class<?> batteryCardClass = ReflectionCache.findClass(
                "com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView", cl);
        Class<?> briefCardClass = ReflectionCache.findClass(
                map != null && map.briefCardClass != null
                        ? map.briefCardClass
                        : "com.samsung.android.app.facewidget.presentation.NowBarBriefCardView", cl);
        Class<?> ongoingCardClass = ReflectionCache.findClass(
                "com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView", cl);
        Class<?> externalCardClass = ReflectionCache.findClass(
                "com.samsung.android.app.facewidget.presentation.NowBarExternalViewCardView", cl);
        Class<?> appSearchCardClass = ReflectionCache.findClass(
                "com.samsung.android.app.facewidget.presentation.NowBarAppSearchCardView", cl);
        Class<?> callCardClass = ReflectionCache.findClass(
                "com.samsung.android.app.facewidget.presentation.NowBarCallCardView", cl);
        Class<?> modeCardClass = ReflectionCache.findClass(
                "com.samsung.android.app.facewidget.presentation.NowBarModeCardView", cl);
        Class<?> contactCardClass = ReflectionCache.findClass(
                "com.samsung.android.app.facewidget.presentation.NowBarContactCardView", cl);

        Class<?> baseCardClass = (map != null && map.baseCardClass != null)
                ? ReflectionCache.findClass(map.baseCardClass, cl)
                : null;
        if (baseCardClass == null && mediaCardClass != null) {
            for (Class<?> sup = mediaCardClass.getSuperclass();
                 sup != null && !sup.getName().startsWith("android.") && !sup.getName().startsWith("androidx.");
                 sup = sup.getSuperclass()) {
                baseCardClass = sup;
                break;
            }
        }
        return new Class<?>[]{
                baseCardClass, mediaCardClass, batteryCardClass, briefCardClass,
                ongoingCardClass, externalCardClass, appSearchCardClass,
                callCardClass, modeCardClass, contactCardClass
        };
    }

    private static void installLayer1Hooks(final ClassLoader cl) {
        try {
            Class<?>[] allCardClasses = resolveKnownCardClasses(cl, null);
            XposedInterface.Hooker cardUpdateHook = new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object res = chain.proceed();
                    Object self = chain.getThisObject();
                    Object arg0 = argAt(chain.getArgs(), 0);
                    View card = null;
                    if (self instanceof View) {
                        card = (View) self;
                    } else if (arg0 instanceof View) {
                        card = (View) arg0;
                    }
                    if (card != null) {
                        requestCardUpdate(card);
                    }
                    return res;
                }
            };

            XposedInterface.Hooker expandHook = new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object self = chain.getThisObject();
                    Object arg0 = argAt(chain.getArgs(), 0);
                    if (self instanceof View) {
                        Boolean next = (arg0 instanceof Boolean) ? (Boolean) arg0 : null;
                        handleExpandTransition((View) self, next, true);
                    }
                    Object res = chain.proceed();
                    if (self instanceof View) {
                        Boolean next = (arg0 instanceof Boolean) ? (Boolean) arg0 : null;
                        handleExpandTransition((View) self, next, false);
                    }
                    return res;
                }
            };

            String[] androidBoundaryMethods = new String[]{
                    "onLayout", "onAttachedToWindow", "onFinishInflate", "onVisibilityChanged",
                    "setViewMode"
            };
            for (Class<?> cardCls : allCardClasses) {
                if (cardCls == null) continue;
                hookAllConstructors(cardCls, cardUpdateHook);
                hookAllMethods(cardCls, "setExpanded", expandHook);
                for (String mName : androidBoundaryMethods) {
                    hookAllMethods(cardCls, mName, cardUpdateHook);
                }
            }
            hookAodStateSetters(allCardClasses);
            installMediaSurfaceGuardHooks(cl);

            Class<?> stackViewClass = ReflectionCache.findClass(
                    "com.samsung.android.app.facewidget.utils.NowBarCardStackView", cl);
            installStackBaseHooks(stackViewClass);
            sLayer1Hooked = true;
        } catch (Throwable t) {
            logWarn("Error installing Layer-1 hooks: " + t);
        }
    }

    private static XposedInterface.Hooker createAodSetterHook(
            final String fieldKey, final Class<?> expectedType, final boolean wakeTransition) {
        return new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object self = chain.getThisObject();
                Object arg0 = argAt(chain.getArgs(), 0);
                if (self instanceof View && expectedType.isInstance(arg0)) {
                    InstanceTags.set(self, fieldKey, arg0);
                }
                Object res = chain.proceed();
                if (self instanceof View) {
                    View card = (View) self;
                    if (expectedType.isInstance(arg0)) {
                        InstanceTags.set(card, fieldKey, arg0);
                    }
                    if (wakeTransition) {
                        armWakeTransitionWatch(700L);
                    }
                    syncOrKeepMediaOnTransition(card);
                    requestCardUpdate(card);
                }
                return res;
            }
        };
    }

    private static void hookAodStateSetters(Class<?>[] cardClasses) {
        hookAcrossCardHierarchy(cardClasses, "setLockscreenViewMode",
                createAodSetterHook("nb_lockscreen_mode", Boolean.class, true));
        hookAcrossCardHierarchy(cardClasses, "setInitialDozing",
                createAodSetterHook("nb_initial_dozing", Boolean.class, false));
        hookAcrossCardHierarchy(cardClasses, "setDozing",
                createAodSetterHook("nb_dozing", Boolean.class, true));
        hookAcrossCardHierarchy(cardClasses, "setDarkAmount",
                createAodSetterHook("nb_dark_amount", Float.class, true));
    }

    private static void installMediaSurfaceGuardHooks(ClassLoader cl) {
        Class<?> cardViewClass = ReflectionCache.findClass("androidx.cardview.widget.CardView", cl);
        if (cardViewClass != null) {
            XposedInterface.Hooker cardBgGuard = new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object self = chain.getThisObject();
                    if (CapsuleStyle.isApplyingInternalStyle() || !(self instanceof View)) {
                        return chain.proceed();
                    }
                    View v = (View) self;
                    boolean isBackdrop = MEDIA_BACKDROP_SURFACES.contains(v);
                    boolean isPill = !isBackdrop && MEDIA_PILL_SURFACES.contains(v);
                    boolean isCustomSurface = !isBackdrop && !isPill && CapsuleStyle.isCustomBackgroundActive(v);
                    if (!isBackdrop && !isPill && !isCustomSurface) {
                        return chain.proceed();
                    }
                    View card = findEnclosingNowBarCard(v);
                    if (isBackdrop || isPill) {
                        if (card == null || !shouldCustomizeCatMedia() || isCardInSettingMode(card)) {
                            MEDIA_BACKDROP_SURFACES.remove(v);
                            MEDIA_PILL_SURFACES.remove(v);
                            return chain.proceed();
                        }
                    } else {
                        ConfigManager.Config cfg = sConfig;
                        ConfigManager.CategoryConfig catCfg = (cfg != null && card != null)
                                ? cfg.getCategory(resolveCategoryForCard(card)) : null;
                        if (card == null || cfg == null || !cfg.masterEnabled
                                || catCfg == null || !catCfg.enabled
                                || !isCollapsedLockscreenCapsule(card)) {
                            return chain.proceed();
                        }
                    }
                    List<Object> args = chain.getArgs();
                    if (args != null && args.size() >= 1) {
                        boolean isCsl = args.get(0) instanceof ColorStateList;
                        if (!isBackdrop && (isCustomSurface || isCollapsedLockscreenCapsule(card))) {
                            return null;
                        }
                        Object[] newArgs = args.toArray();
                        newArgs[0] = isCsl ? ColorStateList.valueOf(Color.TRANSPARENT) : Color.TRANSPARENT;
                        return chain.proceed(newArgs);
                    }
                    return chain.proceed();
                }
            };
            hookAllMethods(cardViewClass, "setCardBackgroundColor", cardBgGuard);
        }

        if (!sSemBlurHookInstalled) {
            Method setBlur = CapsuleStyle.getBlurSetterMethod();
            if (setBlur != null && hookExecutable(setBlur, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object self = chain.getThisObject();
                    if (CapsuleStyle.isApplyingInternalStyle()
                            || (MEDIA_BACKDROP_SURFACES.isEmpty()
                                    && MEDIA_PILL_SURFACES.isEmpty()
                                    && STANDARD_CARD_SURFACES.isEmpty())
                            || !(self instanceof View)) {
                        return chain.proceed();
                    }
                    View v = (View) self;
                    boolean isBackdrop = MEDIA_BACKDROP_SURFACES.contains(v);
                    boolean isPill = !isBackdrop && MEDIA_PILL_SURFACES.contains(v);
                    boolean isStandard = !isBackdrop && !isPill && STANDARD_CARD_SURFACES.contains(v);
                    if (!isBackdrop && !isPill && !isStandard) {
                        return chain.proceed();
                    }
                    View card = findEnclosingNowBarCard(v);
                    if (isStandard) {
                        ConfigManager.Config cfg = sConfig;
                        String catId = card != null ? resolveCategoryForCard(card) : null;
                        ConfigManager.CategoryConfig catCfg = (cfg != null && catId != null)
                                ? cfg.getCategory(catId) : null;
                        if (card == null || cfg == null || !cfg.masterEnabled
                                || catCfg == null || !catCfg.enabled) {
                            STANDARD_CARD_SURFACES.remove(v);
                            return chain.proceed();
                        }
                        if (!isCollapsedLockscreenCapsule(card)) {
                            return chain.proceed();
                        }
                        List<Object> args = chain.getArgs();
                        if (args != null && args.size() >= 1) {
                            boolean isImageMode = cfg.isImageActiveForCategory(catId);
                            boolean useBlur = !isImageMode && (cfg.styleMode == ConfigManager.STYLE_BLUR);
                            if (useBlur && getCardEffectiveVisibility(card, false) > 0.005f) {
                                return null;
                            }
                            Object[] newArgs = args.toArray();
                            newArgs[0] = null;
                            return chain.proceed(newArgs);
                        }
                        return chain.proceed();
                    }
                    if (card == null || !shouldCustomizeCatMedia() || isCardInSettingMode(card)) {
                        MEDIA_BACKDROP_SURFACES.remove(v);
                        MEDIA_PILL_SURFACES.remove(v);
                        return chain.proceed();
                    }
                    List<Object> args = chain.getArgs();
                    if (args != null && args.size() >= 1) {
                        if (!isBackdrop && isCollapsedLockscreenCapsule(card)) {
                            ConfigManager.Config cfg = sConfig;
                            boolean useBlur = (cfg != null
                                    && !cfg.isImageActiveForCategory(ConfigManager.CAT_MEDIA)
                                    && cfg.styleMode == ConfigManager.STYLE_BLUR);
                            if (useBlur && getCardAodVisibility(card) > 0.005f) {
                                // Prevent cz4.onAnimationEnd or native resets from clearing Blur mid-collapse.
                                return null;
                            }
                        }
                        Object[] newArgs = args.toArray();
                        newArgs[0] = null;
                        return chain.proceed(newArgs);
                    }
                    return chain.proceed();
                }
            }) != null) {
                sSemBlurHookInstalled = true;
            }
        }
    }

    private static void hookAcrossCardHierarchy(
            Class<?>[] cardClasses, String methodName, XposedInterface.Hooker hooker) {
        if (cardClasses == null || methodName == null || hooker == null) return;
        for (Class<?> cls : cardClasses) {
            if (cls == null) continue;
            hookAllMethods(cls, methodName, hooker);
        }
    }

    private static synchronized void installLayer2And3Hooks(final ClassLoader cl, final HookMap map) {
        if (cl == null || map == null) {
            return;
        }
        Class<?>[] cardClasses = resolveKnownCardClasses(cl, map);
        if (cardClasses[0] == null && cardClasses[1] == null && cardClasses[4] == null) {
            logInfo("Skipping Layer-2/3 install for non-FaceWidget ClassLoader: " + cl);
            return;
        }
        if (!LAYER2_CLASSLOADERS.add(cl)) {
            return;
        }
        sHookMap = map;
        try {
            final Class<?> baseCardClass = cardClasses[0];
            final Class<?> mediaCardClass = cardClasses[1];
            final Class<?> briefCardClass = cardClasses[3];
            final NowBarCardAdapter adapter = NowBarAdapterFactory.resolve(baseCardClass, map);
            sAdapter = adapter;
            hookAodStateSetters(cardClasses);
            String ongoingClassName = map.optimization("ongoingClass");
            boolean canRunOngoingOptimizations = (cardClasses[4] != null)
                    || (ongoingClassName != null && ReflectionCache.findClass(ongoingClassName, cl) != null);
            boolean canRunLazyPanel = canRunOngoingOptimizations
                    && (map.stackViewClass != null && ReflectionCache.findClass(map.stackViewClass, cl) != null);
            if (canRunOngoingOptimizations) {
                hookExpandedColorUpdates(cl, map);
                if ("com.android.systemui".equals(sProcessName)) NativeCardResourceIds.install(cl, map);
            }
            if (canRunLazyPanel) {
                LazyPanel.install(cl, map);
            }

            final XposedInterface.Hooker wakeCardUpdateHook = new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object res = chain.proceed();
                    Object self = chain.getThisObject();
                    if (self instanceof View) {
                        View card = (View) self;
                        armWakeTransitionWatch(1200L);
                        syncMediaBeforeCardUpdate(card);
                        requestCardUpdate(card);
                    }
                    return res;
                }
            };

            // =========================================================================
            // LAYER 2 — CORE + WAKE/TRANSITION (Decoupled per-slot dynamic HookMap)
            // =========================================================================
            boolean coreOk = false;
            if (baseCardClass != null) {
                int coreHookCount = 0;
                if (map.baseBindMethod != null) {
                    if (hookAllMethods(baseCardClass, map.baseBindMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object res = chain.proceed();
                            Object self = chain.getThisObject();
                            if (self instanceof View) {
                                View card = (View) self;
                                Object arg0 = argAt(chain.getArgs(), 0);
                                Object arg1 = argAt(chain.getArgs(), 1);
                                if (arg0 != null) {
                                    InstanceTags.set(card, "nb_cached_item", arg0);
                                }
                                InstanceTags.set(card, "nb_bound_depth",
                                        (arg1 instanceof Integer) ? (Integer) arg1 : null);
                                syncMediaBeforeCardUpdate(card);
                                requestCardUpdate(card);
                            }
                            return res;
                        }
                    }) > 0) {
                        coreHookCount++;
                    }
                }

                if (map.baseBlurMethod != null) {
                    if (hookAllMethods(baseCardClass, map.baseBlurMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object self = chain.getThisObject();
                            List<Object> args = chain.getArgs();
                            Object arg0 = argAt(args, 0);
                            Object arg1 = argAt(args, 1);
                            boolean skipOriginal = false;
                            if (self instanceof View) {
                                View card = (View) self;
                                if (arg0 != null) {
                                    InstanceTags.set(card, "nb_cached_item", arg0);
                                }
                                ConfigManager.Config cfg = sConfig;
                                String catId = resolveCategoryForCard(card);
                                ConfigManager.CategoryConfig catCfg = cfg != null ? cfg.getCategory(catId) : null;
                                boolean enabledForCard = (cfg != null && cfg.masterEnabled && catCfg != null && catCfg.enabled);
                                boolean restoring = Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"));
                                View targetView = (arg1 instanceof View) ? (View) arg1 : null;
                                if (!restoring && enabledForCard && isCollapsedLockscreenCapsule(card)) {
                                    boolean useBlur = !cfg.isImageActiveForCategory(catId)
                                            && (cfg.styleMode == ConfigManager.STYLE_BLUR);
                                    if (!useBlur && targetView != null) {
                                        clearBlurInfo(targetView);
                                    }
                                    View container = adapter.resolveCardContainer(card);
                                    if (targetView != null && targetView == container
                                            && adapter.supportsBaseClearContainerBg()
                                            && map.baseClearContainerBgMethod != null) {
                                        callMethodNoArgs(card, map.baseClearContainerBgMethod);
                                    }
                                    // CapsuleStyle owns the blur curve, radius, and tint.
                                    skipOriginal = true;
                                } else if (enabledForCard && card.getClass().getName().endsWith("NowBarMediaCardView")
                                        && !isCardInSettingMode(card) && targetView != null
                                        && (targetView == adapter.resolveMediaBackdropSurface(card)
                                                || targetView == adapter.resolveMediaPillSurface(card)
                                                || targetView == adapter.resolveMediaSettingBgSurface(card))) {
                                    clearBlurInfo(targetView);
                                    skipOriginal = true;
                                }
                            }
                            Object res = skipOriginal ? null : chain.proceed();
                            if (self instanceof View) {
                                View card = (View) self;
                                if (arg0 != null) {
                                    InstanceTags.set(card, "nb_cached_item", arg0);
                                }
                                armWakeTransitionWatch(900L);
                                syncMediaBeforeCardUpdate(card);
                                requestCardUpdate(card);
                            }
                            return res;
                        }
                    }) > 0) {
                        coreHookCount++;
                    }
                }

                if (map.baseColorMethod != null) {
                    if (hookAllMethods(baseCardClass, map.baseColorMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object self = chain.getThisObject();
                            if (self instanceof View) {
                                View card = (View) self;
                                ConfigManager.Config cfg = sConfig;
                                String catId = resolveCategoryForCard(card);
                                ConfigManager.CategoryConfig catCfg = cfg != null ? cfg.getCategory(catId) : null;
                                if (!Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))
                                        && cfg != null && cfg.masterEnabled && catCfg != null && catCfg.enabled) {
                                    if (isCollapsedLockscreenCapsule(card)
                                            || (card.getClass().getName().endsWith("NowBarMediaCardView")
                                                    && !isCardInSettingMode(card))) {
                                        return Color.TRANSPARENT;
                                    }
                                }
                            }
                            return chain.proceed();
                        }
                    }) > 0) {
                        coreHookCount++;
                    }
                }
                coreOk = (coreHookCount > 0);

                // Hook wake / transition methods across baseCardClass & subclasses so AOD -> Screen-ON
                // background/blur repaints are always re-intercepted cleanly.
                String[] wakeMethods = new String[]{
                        map.baseShapeMethod, map.baseProgressBgMethod, map.baseDarkModeMethod
                };
                int wakeCount = 0;
                for (String wMethod : wakeMethods) {
                    if (wMethod == null) continue;
                    hookAcrossCardHierarchy(cardClasses, wMethod, wakeCardUpdateHook);
                    wakeCount++;
                }
                if (map.baseExpandMethod != null) {
                    XposedInterface.Hooker baseExpandHook = new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object self = chain.getThisObject();
                            Object arg0 = argAt(chain.getArgs(), 0);
                            if (self instanceof View) {
                                View card = (View) self;
                                Boolean nativeExp = readNativeExpandedState(card);
                                Boolean next = nativeExp != null ? nativeExp
                                        : ((arg0 instanceof Boolean) ? (Boolean) arg0 : null);
                                handleExpandTransition(card, next, true);
                            }
                            Object res = chain.proceed();
                            if (self instanceof View) {
                                View card = (View) self;
                                Boolean nativeExp = readNativeExpandedState(card);
                                Boolean next = nativeExp != null ? nativeExp
                                        : ((arg0 instanceof Boolean) ? (Boolean) arg0 : null);
                                handleExpandTransition(card, next, false);
                            }
                            return res;
                        }
                    };
                    hookAcrossCardHierarchy(cardClasses, map.baseExpandMethod, baseExpandHook);
                    wakeCount++;
                }
                if (map.baseSetExpandStateMethod != null) {
                    XposedInterface.Hooker setExpandStateHook = new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object res = chain.proceed();
                            Object self = chain.getThisObject();
                            if (self instanceof View) {
                                View card = (View) self;
                                Boolean nativeExp = readNativeExpandedState(card);
                                handleExpandTransition(card, nativeExp, false);
                            }
                            return res;
                        }
                    };
                    hookAcrossCardHierarchy(cardClasses, map.baseSetExpandStateMethod, setExpandStateHook);
                    wakeCount++;
                }
                if (map.baseStateMethod != null) {
                    XposedInterface.Hooker baseStateHook = new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object self = chain.getThisObject();
                            Object arg0 = argAt(chain.getArgs(), 0);
                            if (self instanceof View && arg0 instanceof Integer) {
                                InstanceTags.set(self, "nb_card_state", (Integer) arg0);
                            }
                            Object res = chain.proceed();
                            if (self instanceof View) {
                                View card = (View) self;
                                if (arg0 instanceof Integer) {
                                    InstanceTags.set(card, "nb_card_state", (Integer) arg0);
                                }
                                armWakeTransitionWatch(1200L);
                                syncMediaBeforeCardUpdate(card);
                                requestCardUpdate(card);
                            }
                            return res;
                        }
                    };
                    hookAcrossCardHierarchy(cardClasses, map.baseStateMethod, baseStateHook);
                    wakeCount++;
                }
                if (adapter.supportsBaseAodDrawable() && map.baseAodDrawableMethod != null) {
                    XposedInterface.Hooker aodDrawableHook = new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object res = chain.proceed();
                            Object self = chain.getThisObject();
                            if (self instanceof View) {
                                View card = (View) self;
                                if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))) {
                                    return res;
                                }
                                armWakeTransitionWatch(1200L);
                                syncMediaBeforeCardUpdate(card);
                                requestCardUpdate(card);
                            }
                            return res;
                        }
                    };
                    hookAcrossCardHierarchy(cardClasses, map.baseAodDrawableMethod, aodDrawableHook);
                    wakeCount++;
                }
                sLayer2WakeCount = wakeCount;
            }
            sLayer2CoreHooked = coreOk;

            installStackMapHooks(cl, map);

            // =========================================================================
            // LAYER 3 — ENHANCEMENTS (Independent failure; Core keeps running)
            // =========================================================================
            int enhCount = 0;
            if (mediaCardClass != null) {
                if (adapter.supportsMediaForegroundLighting() && map.mediaForegroundMethod != null) {
                    if (hookAllMethods(mediaCardClass, map.mediaForegroundMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            if (shouldCustomizeCatMedia()) {
                                Object self = chain.getThisObject();
                                if (self instanceof View && isCollapsedLockscreenCapsule((View) self)) {
                                    return null;
                                }
                                List<Object> args = chain.getArgs();
                                if (args != null && args.size() >= 4) {
                                    Object[] newArgs = args.toArray();
                                    newArgs[3] = Integer.MAX_VALUE;
                                    return chain.proceed(newArgs);
                                }
                            }
                            return chain.proceed();
                        }
                    }) > 0) {
                        enhCount++;
                    }
                }
                hookAllMethods(mediaCardClass, "getBgColorForBlackAod", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object self = chain.getThisObject();
                        if (self instanceof View) {
                            View card = (View) self;
                            ConfigManager.Config cfg = sConfig;
                            if (cfg != null && cfg.masterEnabled && cfg.hideBgOnAod
                                    && shouldCustomizeCatMedia()
                                    && isCollapsedLockscreenCapsule(card)
                                    && getCardAodVisibility(card) <= 0.005f) {
                                return Color.TRANSPARENT;
                            }
                        }
                        return chain.proceed();
                    }
                });
                if (map.mediaBlackAodMethod != null) {
                    if (hookAllMethods(mediaCardClass, map.mediaBlackAodMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object self = chain.getThisObject();
                            if (self instanceof View) {
                                keepExpandedMediaBackdropIfNeeded((View) self);
                            }
                            Object res = chain.proceed();
                            if (self instanceof View) {
                                View card = (View) self;
                                if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))) {
                                    return res;
                                }
                                armWakeTransitionWatch(800L);
                                syncOrKeepMediaOnTransition(card);
                                requestCardUpdate(card);
                            }
                            return res;
                        }
                    }) > 0) {
                        enhCount++;
                    }
                }
                if (hookAllMethods(mediaCardClass, "setBgColor", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object self = chain.getThisObject();
                        boolean skipOriginal = false;
                        if (self instanceof View) {
                            View card = (View) self;
                            if (shouldCustomizeCatMedia() && !isCardInSettingMode(card)) {
                                syncMediaSurfaceProtection(card);
                                ConfigManager.Config cfg = sConfig;
                                boolean useBlur = (cfg != null
                                        && !cfg.isImageActiveForCategory(ConfigManager.CAT_MEDIA)
                                        && cfg.styleMode == ConfigManager.STYLE_BLUR);
                                boolean collapsed = isCollapsedLockscreenCapsule(card);
                                boolean aodHidden = collapsed && getCardAodVisibility(card) <= 0.005f;
                                NowBarCardAdapter cardAdapter = activeAdapter();
                                View o1 = cardAdapter.resolveMediaBackdropSurface(card);
                                View t1 = cardAdapter.resolveMediaSettingBgSurface(card);
                                View p1 = cardAdapter.resolveMediaPillSurface(card);
                                clearBackdropSurface(o1, aodHidden);
                                clearBackdropSurface(t1, false);
                                if (p1 != null) {
                                    if (!collapsed || !useBlur) {
                                        clearBlurInfo(p1);
                                    }
                                    if (!collapsed) {
                                        setCardBackgroundColor(p1, Color.TRANSPARENT);
                                    }
                                }
                                skipOriginal = true;
                            }
                        }
                        Object res = skipOriginal ? null : chain.proceed();
                        if (self instanceof View) {
                            View card = (View) self;
                            ACTIVE_CARDS.add(card);
                            ensureSystemUiListeners(card.getContext());
                            syncMediaSurfaceProtection(card);
                            if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))) {
                                return res;
                            }
                            syncOrKeepMediaOnTransition(card);
                            requestCardUpdate(card);
                        }
                        return res;
                    }
                }) > 0) {
                    enhCount++;
                }
                hookAllMethods(mediaCardClass, "setSettingBgColor", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object self = chain.getThisObject();
                        if (self instanceof View) {
                            View card = (View) self;
                            if (shouldCustomizeCatMedia() && !isCardInSettingMode(card)) {
                                syncMediaSurfaceProtection(card);
                                View t1 = activeAdapter().resolveMediaSettingBgSurface(card);
                                clearBackdropSurface(t1, false);
                                return null;
                            }
                        }
                        return chain.proceed();
                    }
                });
            }

            if (adapter.supportsBriefCardView() && briefCardClass != null) {
                if (map.briefBgColorMethod != null) {
                    if (hookAllMethods(briefCardClass, map.briefBgColorMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object res = chain.proceed();
                            Object self = chain.getThisObject();
                            if (self instanceof View) {
                                View card = (View) self;
                                ACTIVE_CARDS.add(card);
                                ensureSystemUiListeners(card.getContext());
                                if (isCollapsedLockscreenCapsule(card) && shouldCustomizeCatBrief()) {
                                    ConfigManager.Config cfg = sConfig;
                                    float vis = getCardAodVisibility(card);
                                    int[] grad = cfg != null ? cfg.resolveGradientArgbForCategory(ConfigManager.CAT_BRIEF) : null;
                                    if (vis <= 0.005f || grad != null || (cfg != null && cfg.styleMode == ConfigManager.STYLE_BLUR)) {
                                        return Color.TRANSPARENT;
                                    } else {
                                        Integer liveWall = getLiveWallpaperColorForConfig(cfg);
                                        int customArgb = cfg.resolveFinalArgbForCategory(ConfigManager.CAT_BRIEF, liveWall);
                                        return ConfigManager.scaleAlpha(customArgb, vis);
                                    }
                                }
                            }
                            return res;
                        }
                    }) > 0) {
                        enhCount++;
                    }
                }
                if (map.briefResetBgMethod != null) {
                    if (hookAllMethods(briefCardClass, map.briefResetBgMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object target = chain.getThisObject();
                            if (!(target instanceof View)) {
                                target = argAt(chain.getArgs(), 0);
                            }
                            if (target instanceof View) {
                                View card = (View) target;
                                if (!Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))
                                        && isCollapsedLockscreenCapsule(card)
                                        && shouldCustomizeCatBrief()) {
                                    return null;
                                }
                            }
                            return chain.proceed();
                        }
                    }) > 0) {
                        enhCount++;
                    }
                }
            }

            if (map.settingsHelperClass != null && map.showNotiLockscreenMethod != null) {
                Class<?> settingsHelperClass = ReflectionCache.findClass(map.settingsHelperClass, cl);
                if (settingsHelperClass != null) {
                    if (hookAllMethods(settingsHelperClass, map.showNotiLockscreenMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) {
                            return Boolean.TRUE;
                        }
                    }) > 0) {
                        enhCount++;
                    }
                }
            }

            Class<?> gradViewClass = ReflectionCache.findClass(
                    map.gradViewClass != null
                            ? map.gradViewClass
                            : "com.samsung.android.app.facewidget.presentation.NowBarCardGradientView", cl);
            if (gradViewClass != null) {
                XposedInterface.Hooker blockGradHook = new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object self = chain.getThisObject();
                        if (self instanceof View) {
                            View gradView = (View) self;
                            View card = findEnclosingNowBarCard(gradView);
                            if (card != null && isCollapsedLockscreenCapsule(card)) {
                                ConfigManager.Config cfg = sConfig;
                                String catId = resolveCategoryForCard(card);
                                ConfigManager.CategoryConfig catCfg = cfg != null ? cfg.getCategory(catId) : null;
                                if (!Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))
                                        && cfg != null && cfg.masterEnabled && catCfg != null && catCfg.enabled) {
                                    gradView.setVisibility(View.GONE);
                                    gradView.setAlpha(0.0f);
                                    return null;
                                }
                            }
                        }
                        return chain.proceed();
                    }
                };
                for (String m : new String[]{"setGradientBackgroundVisible", "setGradientColor"}) {
                    hookAllMethods(gradViewClass, m, blockGradHook);
                }
                if (map.gradHideMethod != null) {
                    if (hookAllMethods(gradViewClass, map.gradHideMethod, blockGradHook) > 0) {
                        enhCount++;
                    }
                }
            }
            try {
                Class<?> ongoingCls = ReflectionCache.findClass(map.optimization("ongoingClass"), cl);
                String applyContentMethod = map.optimization("applyContent");
                if (ongoingCls != null && applyContentMethod != null) {
                    if (hookAllMethods(ongoingCls, applyContentMethod, new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object res = chain.proceed();
                            Object self = chain.getThisObject();
                            if (self instanceof View) {
                                View card = (View) self;
                                Object liveItem = activeAdapter().resolveCardItem(card);
                                InstanceTags.set(card, "nb_cached_item", liveItem);
                                if (isCollapsedLockscreenCapsule(card)) {
                                    requestCardUpdate(card);
                                }
                            }
                            return res;
                        }
                    }) > 0) {
                        enhCount++;
                    }
                }
            } catch (Throwable ignored) {}

            sLayer3Count = enhCount;
            installBatteryPersistenceHooks(cl, map);

            logInfo("Installed Layer-2/3 NowBar hooks (Core=" + sLayer2CoreHooked
                    + ", Wake=" + sLayer2WakeCount + ", Enh=" + sLayer3Count + ")");
        } catch (Throwable t) {
            logWarn("Error installing Layer-2/3 hooks: " + t);
        }
    }

    private static void installBatteryPersistenceHooks(final ClassLoader cl, final HookMap map) {
        if (cl == null || map == null) return;
        if (!map.isBatteryPersistenceReady()) {
            logInfo("Battery persistence hooks skipped (HookMap slots incomplete)");
            return;
        }
        if (!BATTERY_HOOK_CLASSLOADERS.add(cl)) return;
        try {
            Class<?> itemMgrClass = ReflectionCache.findClass(map.batterySlot("itemManagerClass"), cl);
            if (itemMgrClass == null) {
                BATTERY_HOOK_CLASSLOADERS.remove(cl);
                return;
            }

            hookAllConstructors(itemMgrClass, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object res = chain.proceed();
                    Object self = chain.getThisObject();
                    if (self != null) {
                        sItemManagerRef = new WeakReference<>(self);
                        Handler main = getMainHandler();
                        if (main != null) {
                            main.post(new Runnable() {
                                @Override
                                public void run() {
                                    syncPersistentBatteryCapsule(false);
                                }
                            });
                        }
                    }
                    return res;
                }
            });

            hookAllMethods(itemMgrClass, map.batterySlot("itemManagerRemovedMethod"), new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object self = chain.getThisObject();
                    if (self != null) {
                        sItemManagerRef = new WeakReference<>(self);
                    }
                    Object removedItem = argAt(chain.getArgs(), 0);
                    int style = getNowBarViewStyleReflect(removedItem);
                    Object res = chain.proceed();
                    if (style == BatteryCapsulePolicy.NOWBAR_STYLE_CHARGING_VI) {
                        Handler main = getMainHandler();
                        if (main != null) {
                            main.removeCallbacks(sPowerConnectedFallbackRunnable);
                            main.post(new Runnable() {
                                @Override
                                public void run() {
                                    syncPersistentBatteryCapsule(true);
                                }
                            });
                        }
                    }
                    return res;
                }
            });

            hookAllMethods(itemMgrClass, map.batterySlot("itemManagerRemoveTopMethod"), new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object self = chain.getThisObject();
                    if (self != null) {
                        sItemManagerRef = new WeakReference<>(self);
                    }
                    Object item = argAt(chain.getArgs(), 0);
                    Object swappedObj = argAt(chain.getArgs(), 1);
                    boolean isSwapped = Boolean.TRUE.equals(swappedObj);
                    if (item != null
                            && BatteryCapsulePolicy.PERSISTENT_BATTERY_KEY.equals(getNowBarKeyReflect(item))
                            && !isSwapped) {
                        sBatteryDismissedByUser = true;
                        sLastBatterySnapshot = null;
                    }
                    return chain.proceed();
                }
            });

            String filterMethod = map.batterySlot("itemManagerFilterMethod");
            if (filterMethod != null) {
                hookAllMethods(itemMgrClass, filterMethod, new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object self = chain.getThisObject();
                        if (self != null) {
                            sItemManagerRef = new WeakReference<>(self);
                        }
                        Object res = chain.proceed();
                        if (!(res instanceof CopyOnWriteArrayList)) {
                            return res;
                        }
                        @SuppressWarnings("unchecked")
                        CopyOnWriteArrayList<Object> visible = (CopyOnWriteArrayList<Object>) res;
                        if (!shouldKeepPersistentBatteryNow()) {
                            boolean removedVisible = false;
                            for (int i = visible.size() - 1; i >= 0; i--) {
                                if (BatteryCapsulePolicy.PERSISTENT_BATTERY_KEY.equals(
                                        getNowBarKeyReflect(visible.get(i)))) {
                                    visible.remove(i);
                                    removedVisible = true;
                                }
                            }
                            if (removedVisible || hasPersistentBatteryInItemManager()) {
                                Handler main = getMainHandler();
                                if (main != null) {
                                    main.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            removePersistentBatteryCapsule();
                                        }
                                    });
                                }
                            }
                            return res;
                        }
                        if (findPersistentBatteryIndexInList(visible, null) >= 0) {
                            return res;
                        }
                        Object rawListObj = ReflectionCache.getFieldValue(self, map.batterySlot("itemManagerListField"));
                        if (rawListObj instanceof List) {
                            @SuppressWarnings("unchecked")
                            List<Object> rawList = (List<Object>) rawListObj;
                            int idx = findPersistentBatteryIndexInList(rawList, null);
                            if (idx >= 0) {
                                visible.add(0, rawList.get(idx));
                            }
                        }
                        return res;
                    }
                });
            }
            logInfo("Installed persistent battery capsule hooks");
        } catch (Throwable t) {
            BATTERY_HOOK_CLASSLOADERS.remove(cl);
            logWarn("Error installing battery persistence hooks: " + t);
        }
    }

    private static boolean isCurrentlyPlugged() {
        if (sPlugStateKnown) {
            return sIsChargerPlugged;
        }
        return refreshPluggedStateFromSticky();
    }

    private static boolean refreshPluggedStateFromSticky() {
        Context ctx = sSysUiContext;
        if (ctx == null) return sIsChargerPlugged;
        try {
            Intent sticky = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (sticky != null) {
                boolean plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                sIsChargerPlugged = plugged;
                sPlugStateKnown = true;
                return plugged;
            }
        } catch (Throwable ignored) {}
        return sIsChargerPlugged;
    }

    private static boolean hasPersistentBatteryInItemManager() {
        Object itemMgr = sItemManagerRef != null ? sItemManagerRef.get() : null;
        HookMap map = sHookMap;
        if (itemMgr == null || map == null || !map.isBatteryPersistenceReady()) return false;
        try {
            Object rawListObj = ReflectionCache.getFieldValue(itemMgr, map.batterySlot("itemManagerListField"));
            if (rawListObj instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> backingList = (List<Object>) rawListObj;
                return findPersistentBatteryIndexInList(backingList, null) >= 0;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean shouldKeepPersistentBatteryNow() {
        return BatteryCapsulePolicy.shouldKeepChargingCapsule(
                sConfig, isCurrentlyPlugged(), sBatteryDismissedByUser);
    }

    private static int getNowBarViewStyleReflect(Object item) {
        if (item == null) return -1;
        Object val = ReflectionCache.callMethod(item, "getNowBarViewStyle");
        return val instanceof Integer ? (Integer) val : -1;
    }

    private static String getNowBarKeyReflect(Object item) {
        if (item == null) return null;
        Object val = ReflectionCache.callMethod(item, "getNowBarKey");
        return val instanceof String ? (String) val : null;
    }

    private static int findPersistentBatteryIndexInList(
            List<Object> list, List<Integer> duplicateIndicesOut) {
        if (list == null) return -1;
        List<String> keys = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            keys.add(getNowBarKeyReflect(list.get(i)));
        }
        return BatteryCapsulePolicy.findPersistentIndexAndDuplicates(keys, duplicateIndicesOut);
    }

    private static boolean hasChargingViItem(List<Object> list) {
        if (list == null) return false;
        for (int i = 0; i < list.size(); i++) {
            if (getNowBarViewStyleReflect(list.get(i)) == BatteryCapsulePolicy.NOWBAR_STYLE_CHARGING_VI) {
                return true;
            }
        }
        return false;
    }

    private static void syncPersistentBatteryCapsule(final boolean initialPlugIn) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler main = getMainHandler();
            if (main != null) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        syncPersistentBatteryCapsule(initialPlugIn);
                    }
                });
            }
            return;
        }
        if (!shouldKeepPersistentBatteryNow()) {
            removePersistentBatteryCapsule();
            return;
        }
        Object itemMgr = sItemManagerRef != null ? sItemManagerRef.get() : null;
        HookMap map = sHookMap;
        if (itemMgr == null || map == null || !map.isBatteryPersistenceReady()) return;

        try {
            Object rawListObj = ReflectionCache.getFieldValue(itemMgr, map.batterySlot("itemManagerListField"));
            if (!(rawListObj instanceof List)) return;
            @SuppressWarnings("unchecked")
            List<Object> backingList = (List<Object>) rawListObj;

            if (hasChargingViItem(backingList)) {
                return;
            }

            Object battMgr = ReflectionCache.getFieldValue(itemMgr, map.batterySlot("itemManagerBatteryMgrField"));
            if (battMgr == null) return;
            ReflectionCache.callMethod(battMgr, map.batterySlot("batteryMgrRefreshMethod"));
            Object battData = ReflectionCache.getFieldValue(battMgr, map.batterySlot("batteryMgrDataField"));
            if (battData == null) return;
            Object clonedData = ReflectionCache.callMethod(battData, "clone");
            if (clonedData == null) {
                clonedData = battData;
            }

            Object pluggedObj = ReflectionCache.callMethod(clonedData, "isBatteryPlugged");
            Object levelObj = ReflectionCache.callMethod(clonedData, "getBatteryLevel");
            Object statusObj = ReflectionCache.callMethod(clonedData, "getBatteryStatus");
            Object typeObj = ReflectionCache.callMethod(clonedData, "getBatteryChargingType");
            Object remObj = ReflectionCache.callMethod(clonedData, "getRemainingChargeTime");
            boolean dataPlugged = pluggedObj instanceof Boolean ? (Boolean) pluggedObj : isCurrentlyPlugged();
            if (!dataPlugged) {
                sIsChargerPlugged = false;
                sPlugStateKnown = true;
                removePersistentBatteryCapsule();
                return;
            }
            int level = levelObj instanceof Integer ? (Integer) levelObj : 0;
            int status = statusObj instanceof Integer ? (Integer) statusObj : -1;
            int chargingType = typeObj instanceof Integer ? (Integer) typeObj : 0;
            long remainingMs = remObj instanceof Long ? (Long) remObj : 0L;

            BatteryCapsulePolicy.VisualSnapshot snapshot = new BatteryCapsulePolicy.VisualSnapshot(
                    dataPlugged, level, status, chargingType, remainingMs);

            List<Integer> dupIndices = new ArrayList<>();
            int existingIdx = findPersistentBatteryIndexInList(backingList, dupIndices);
            for (int i = 0; i < dupIndices.size(); i++) {
                int dupIdx = dupIndices.get(i);
                if (dupIdx >= 0 && dupIdx < backingList.size()) {
                    backingList.remove(dupIdx);
                }
            }

            if (existingIdx >= 0) {
                if (!snapshot.hasVisibleChange(sLastBatterySnapshot)) {
                    return;
                }
                sLastBatterySnapshot = snapshot;
                Object existingItem = backingList.get(existingIdx);
                ReflectionCache.callMethod(existingItem, "setPrimaryInfo",
                        BatteryCapsulePolicy.primaryInfoFor(false));
                ReflectionCache.callMethod(existingItem, "setObject", clonedData);
                ReflectionCache.callMethod(itemMgr, map.batterySlot("itemManagerUpdateObserversMethod"));
                refreshActiveBatteryCards(existingItem, map);
                return;
            }

            Class<?> nowBarItemCls = ReflectionCache.findClass(
                    "com.android.systemui.plugins.keyguardstatusview.NowBarItem",
                    itemMgr.getClass().getClassLoader());
            if (nowBarItemCls == null) return;
            Object newItem = nowBarItemCls.getDeclaredConstructor().newInstance();
            ReflectionCache.callMethod(newItem, "setNowBarViewStyle", BatteryCapsulePolicy.NOWBAR_STYLE_BATTERY);
            ReflectionCache.callMethod(newItem, "setNowBarKey", BatteryCapsulePolicy.PERSISTENT_BATTERY_KEY);
            ReflectionCache.callMethod(newItem, "setNowBarPackage", BatteryCapsulePolicy.PERSISTENT_BATTERY_PKG);
            ReflectionCache.callMethod(newItem, "setPrimaryInfo",
                    BatteryCapsulePolicy.primaryInfoFor(initialPlugIn));
            ReflectionCache.callMethod(newItem, "setObject", clonedData);

            sLastBatterySnapshot = snapshot;
            backingList.add(0, newItem);
            ReflectionCache.callMethod(itemMgr, map.batterySlot("itemManagerForceUpdateMethod"));
        } catch (Throwable t) {
            logWarn("syncPersistentBatteryCapsule error: " + t.getMessage());
        }
    }

    private static void refreshActiveBatteryCards(Object batteryItem, HookMap map) {
        if (batteryItem == null || map == null || map.baseBindMethod == null) return;
        List<View> cards;
        synchronized (ACTIVE_CARDS) {
            cards = new ArrayList<>(ACTIVE_CARDS);
        }
        for (int i = 0; i < cards.size(); i++) {
            View card = cards.get(i);
            if (card != null && card.getClass().getName().endsWith("NowBarBatteryCardView")) {
                ReflectionCache.callMethod(card, map.baseBindMethod, batteryItem, null);
            }
        }
    }

    private static void removePersistentBatteryCapsule() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler main = getMainHandler();
            if (main != null) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        removePersistentBatteryCapsule();
                    }
                });
            }
            return;
        }
        sLastBatterySnapshot = null;
        Object itemMgr = sItemManagerRef != null ? sItemManagerRef.get() : null;
        HookMap map = sHookMap;
        if (itemMgr == null || map == null || !map.isBatteryPersistenceReady()) return;
        try {
            Object rawListObj = ReflectionCache.getFieldValue(itemMgr, map.batterySlot("itemManagerListField"));
            if (!(rawListObj instanceof List)) return;
            @SuppressWarnings("unchecked")
            List<Object> backingList = (List<Object>) rawListObj;
            List<Object> removedItems = new ArrayList<>();
            for (int i = backingList.size() - 1; i >= 0; i--) {
                Object item = backingList.get(i);
                if (BatteryCapsulePolicy.PERSISTENT_BATTERY_KEY.equals(getNowBarKeyReflect(item))) {
                    removedItems.add(item);
                    backingList.remove(i);
                }
            }
            if (!removedItems.isEmpty()) {
                for (int i = 0; i < removedItems.size(); i++) {
                    ReflectionCache.callMethod(itemMgr, map.batterySlot("itemManagerRemovedMethod"),
                            removedItems.get(i));
                }
                ReflectionCache.callMethod(itemMgr, map.batterySlot("itemManagerUpdateObserversMethod"));
                ReflectionCache.callMethod(itemMgr, map.batterySlot("itemManagerForceUpdateMethod"));
            }
        } catch (Throwable t) {
            logWarn("removePersistentBatteryCapsule error: " + t.getMessage());
        }
    }

    private static void pushSystemUiTelemetryOnly(Context ctx) {
        if (ctx == null) return;
        StringBuilder sb = new StringBuilder();
        appendSystemUiTelemetry(sb);
        sb.append("\n=== Live NowBar View Tree ===\n<Waiting for first card render>");
        pushDiagnosticsDumpAsync(ctx, sb.toString());
    }

    private static void hookGenUiClasses(final ClassLoader cl) {
        try {
            // 6a. StyleBox.updateBlur(View, Context, BaseStyle) -> applies SemBlurInfo with preset 54/62 to the GenUI FrameLayout pill
            final Class<?> styleBoxClass = ReflectionCache.findClass(
                    "com.samsung.android.genui.kit.nodes.StyleBox", cl);
            if (styleBoxClass != null) {
                sGenUiBlurHookStatus = "OK";
                hookAllMethods(styleBoxClass, "updateBlur", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) {
                        Object res = null;
                        try {
                            res = chain.proceed();
                        } catch (Throwable ignored) {}
                        List<Object> args = chain.getArgs();
                        Object arg0 = argAt(args, 0);
                        if (arg0 instanceof View) {
                            View blurView = (View) arg0;
                            if (Boolean.TRUE.equals(InstanceTags.get(blurView, "nb_restoring_blur"))) {
                                return res;
                            }
                            ACTIVE_GENUI_BLUR_VIEWS.add(blurView);
                            ensureSystemUiListeners(blurView.getContext());
                            ensureGenUiAttachListener(blurView, true);
                            Object self = chain.getThisObject();
                            if (self != null) {
                                InstanceTags.set(blurView, "nb_genui_stylebox", self);
                            }
                            Object arg2 = argAt(args, 2);
                            if (arg2 != null) {
                                InstanceTags.set(blurView, "nb_genui_style", arg2);
                            }
                            applyOrRestoreGenUiBlurView(blurView);
                        }
                        return res;
                    }
                });
            }

            // 6b. GuidingLightEffectLayout -> draws animated opaque AI shader on top of the GenUI pill
            final Class<?> guidingLightClass = ReflectionCache.findClass(
                    "com.samsung.android.genui.kit.nodes.GuidingLightEffectLayout", cl);
            if (guidingLightClass != null) {
                XposedInterface.Hooker glHook = new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object res = chain.proceed();
                        Object self = chain.getThisObject();
                        if (self instanceof View) {
                            View glView = (View) self;
                            ACTIVE_GENUI_GUIDING_VIEWS.add(glView);
                            ensureSystemUiListeners(glView.getContext());
                            ensureGenUiAttachListener(glView, false);
                            applyOrRestoreGenUiGuidingView(glView);
                        }
                        return res;
                    }
                };
                String[] glMethods = new String[]{"setConfig", "updateAnimationState", "onAttachedToWindow"};
                for (String mName : glMethods) {
                    hookAllMethods(guidingLightClass, mName, glHook);
                }
            }

            // 6b2. GenUIModifier.getForceWhiteTextColor() ->
            // On One UI 8.5+ (aodservice 8.9.65.48+), NowBarBriefCardView renders via GenUI nodes
            // instead of android.widget.TextView. When lightTheme=true and the Brief item transitions
            // out of ONBOARDING/DEFAULT_TYPE (e.g. on FlashlightChanged), GenUIModifier returns null/false
            // and GenUIStyleKit applies black text (0xFF010102). Force white/dark contrast to match our background.
            final Class<?> genUiModifierClass = ReflectionCache.findClass(
                    "com.samsung.android.genui.model.GenUIModifier", cl);
            if (genUiModifierClass != null) {
                int hookedForceWhite = hookAllMethods(genUiModifierClass, "getForceWhiteTextColor", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object orig = chain.proceed();
                        Object self = chain.getThisObject();
                        ConfigManager.Config cfg = sConfig;
                        if (self == null || cfg == null) {
                            return orig;
                        }
                        Object typeObj = callMethodNoArgs(self, "getType");
                        String typeStr = typeObj != null ? String.valueOf(typeObj) : null;
                        if (!"SECURE_SUGGESTION_COLLAPSE".equals(typeStr)) {
                            return orig;
                        }
                        boolean isImageMode = cfg.isImageActiveForCategory(ConfigManager.CAT_BRIEF);
                        boolean useBlur = !isImageMode && cfg.styleMode == ConfigManager.STYLE_BLUR;
                        float vis = resolveBriefVisibility(null, isImageMode);
                        int startArgb = 0;
                        int endArgb = 0;
                        if (!isImageMode) {
                            int[] grad = useBlur
                                    ? cfg.resolveBlurGradientArgbForCategory(ConfigManager.CAT_BRIEF)
                                    : cfg.resolveGradientArgbForCategory(ConfigManager.CAT_BRIEF);
                            int targetArgb = useBlur
                                    ? resolveBlurTargetArgbForCategory(ConfigManager.CAT_BRIEF)
                                    : resolveTargetArgbForCategory(ConfigManager.CAT_BRIEF);
                            startArgb = (grad != null && grad.length >= 2) ? grad[0] : targetArgb;
                            endArgb = (grad != null && grad.length >= 2) ? grad[1] : targetArgb;
                        }
                        Boolean override = OneUiBlurSpec.resolveGenUiForceWhiteText(
                                typeStr,
                                shouldCustomizeCatBrief(),
                                isAnyBriefCardCollapsed(),
                                cfg.hideBgOnAod,
                                vis,
                                isImageMode,
                                sLastBriefImageContrastArgb,
                                useBlur,
                                startArgb,
                                endArgb);
                        return override != null ? override : orig;
                    }
                });
                sGenUiForceWhiteHookStatus = hookedForceWhite > 0 ? "OK" : "missing";
            } else if ("not_tried".equals(sGenUiForceWhiteHookStatus)) {
                sGenUiForceWhiteHookStatus = "missing";
            }

            // 6c. BaseStyle.getBackgroundColor(), getBackgroundDarkColor() & getBackgroundAlpha() ->
            // Supply user's custom capsule color (targetArgb) directly to Compose Modifier.background,
            // while preserving small inner icon/action backgrounds untouched!
            final Class<?> baseStyleClass = ReflectionCache.findClass(
                    "com.samsung.android.genui.model.style.BaseStyle", cl);
            if (baseStyleClass != null) {
                XposedInterface.Hooker bgListHook = new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object orig = chain.proceed();
                        if (!(orig instanceof List) || ((List<?>) orig).isEmpty()) {
                            return orig;
                        }
                        Object self = chain.getThisObject();
                        if (shouldCustomizeCatBrief() && isCapsuleRootBaseStyle(self) && isAnyBriefCardCollapsed()) {
                            ConfigManager.Config gcfg = sConfig;
                            float vis = resolveBriefVisibility(null);
                            if ((gcfg != null && gcfg.styleMode == ConfigManager.STYLE_BLUR)
                                    || (gcfg != null && gcfg.hideBgOnAod && vis < 0.995f)
                                    || hasAnyAttachedGenUiView()) {
                                return Arrays.asList(Color.TRANSPARENT, Color.TRANSPARENT);
                            }
                            int[] grad = gcfg != null ? gcfg.resolveGradientArgbForCategory(ConfigManager.CAT_BRIEF) : null;
                            if (grad != null) {
                                return Arrays.asList(grad[0], grad[1]);
                            }
                            int targetArgb = resolveTargetArgbForCategory(ConfigManager.CAT_BRIEF);
                            return Arrays.asList(targetArgb, targetArgb);
                        }
                        return orig;
                    }
                };
                hookAllMethods(baseStyleClass, "getBackgroundColor", bgListHook);
                hookAllMethods(baseStyleClass, "getBackgroundDarkColor", bgListHook);
                hookAllMethods(baseStyleClass, "getBackgroundStyle", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object res = chain.proceed();
                        Object self = chain.getThisObject();
                        if (shouldCustomizeCatBrief() && isCapsuleRootBaseStyle(self) && isAnyBriefCardCollapsed()) {
                            ConfigManager.Config gcfg = sConfig;
                            int[] grad = gcfg != null ? gcfg.resolveGradientArgbForCategory(ConfigManager.CAT_BRIEF) : null;
                            if (grad != null) {
                                return "background_gradient";
                            }
                        }
                        return res;
                    }
                });
                hookAllMethods(baseStyleClass, "getBackgroundAlpha", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object res = chain.proceed();
                        Object self = chain.getThisObject();
                        if (shouldCustomizeCatBrief() && isCapsuleRootBaseStyle(self) && isAnyBriefCardCollapsed()) {
                            return null;
                        }
                        return res;
                    }
                });
                hookAllMethods(baseStyleClass, "getStrokeStyle", new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object res = chain.proceed();
                        ConfigManager.Config gcfg = sConfig;
                        Object self = chain.getThisObject();
                        if (gcfg != null && gcfg.hideBgOnAod
                                && shouldCustomizeCatBrief()
                                && isCapsuleRootBaseStyle(self)
                                && isAnyBriefCardCollapsed()
                                && resolveBriefVisibility(null) < 0.995f) {
                            return "without_stroke";
                        }
                        return res;
                    }
                });
                XposedInterface.Hooker strokeColorHook = new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object orig = chain.proceed();
                        if (!(orig instanceof List) || ((List<?>) orig).isEmpty()) {
                            return orig;
                        }
                        ConfigManager.Config gcfg = sConfig;
                        Object self = chain.getThisObject();
                        if (gcfg != null && gcfg.hideBgOnAod
                                && shouldCustomizeCatBrief()
                                && isCapsuleRootBaseStyle(self)
                                && isAnyBriefCardCollapsed()
                                && resolveBriefVisibility(null) < 0.995f) {
                            return Arrays.asList(Color.TRANSPARENT, Color.TRANSPARENT);
                        }
                        return orig;
                    }
                };
                hookAllMethods(baseStyleClass, "getStrokeColor", strokeColorHook);
                hookAllMethods(baseStyleClass, "getStrokeDarkColor", strokeColorHook);
            } else if ("not_tried".equals(sGenUiBlurHookStatus)) {
                sGenUiBlurHookStatus = "missing";
            }
        } catch (Throwable t) {
            sGenUiBlurHookStatus = "error:" + t.getClass().getSimpleName();
            if ("not_tried".equals(sGenUiForceWhiteHookStatus)) {
                sGenUiForceWhiteHookStatus = "error:" + t.getClass().getSimpleName();
            }
            logWarn("Error hooking GenUI classes: " + t.getMessage());
        }
    }

    private static void ensureSystemUiListeners(Context context) {
        if (context == null) return;
        ensureRestartReceiverRegistered(context);
        if (sReceiverRegistered) return;
        synchronized (NowBarHook.class) {
            if (sReceiverRegistered) return;
            final Context sysUiApp = !ProcessRestartGuard.isAodOrClockPackPackage(resolveHostProcessPackage(context))
                    ? resolveActivityThreadApplication() : null;
            final Context ctxBase = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            final Context appCtx = sysUiApp != null ? sysUiApp : ctxBase;
            sSysUiContext = appCtx;
            sReceiverRegistered = true;
            CapsuleStyle.refreshAccessibility(appCtx);

            // Load initial config and wallpaper colors
            reloadConfigAndRefreshAll(appCtx, true);

            // Install any deferred Layer-2/3 hooks if hookAodPluginClassLoader ran before Context/HookMap was ready
            schedulePendingLayer2Install(appCtx);

            final Handler h = getMainHandler();
            if (h == null) return;

            h.post(new Runnable() {
                @Override
                public void run() {
                    if (!sReceiverRegistered || appCtx != sSysUiContext) return;

                    // 1. Register BroadcastReceiver for instant updates from app, wallpaper, & screen wake/sleep
                    try {
                        IntentFilter filter = new IntentFilter();
                        filter.addAction(ConfigManager.ACTION_CONFIG_UPDATED);
                        filter.addAction(Intent.ACTION_WALLPAPER_CHANGED);
                        filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
                        filter.addAction(Intent.ACTION_SCREEN_ON);
                        filter.addAction(Intent.ACTION_SCREEN_OFF);
                        filter.addAction(Intent.ACTION_USER_PRESENT);
                        filter.addAction(Intent.ACTION_POWER_CONNECTED);
                        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
                        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
                        BroadcastReceiver receiver = new BroadcastReceiver() {
                            @Override
                            public void onReceive(Context ctx, Intent intent) {
                                if (intent == null) return;
                                String action = intent.getAction();
                                if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                                    sIsChargerPlugged = true;
                                    sPlugStateKnown = true;
                                    sBatteryDismissedByUser = false;
                                    sLastBatterySnapshot = null;
                                    Handler main = getMainHandler();
                                    if (main != null) {
                                        main.removeCallbacks(sPowerConnectedFallbackRunnable);
                                        main.postDelayed(sPowerConnectedFallbackRunnable,
                                                BatteryCapsulePolicy.POWER_CONNECTED_FALLBACK_DELAY_MS);
                                    }
                                    return;
                                }
                                if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
                                    sIsChargerPlugged = false;
                                    sPlugStateKnown = true;
                                    sBatteryDismissedByUser = false;
                                    sLastBatterySnapshot = null;
                                    sLastSuppressedBatteryArgs = null;
                                    sLastSuppressedBatteryRestingArgs = null;
                                    Handler main = getMainHandler();
                                    if (main != null) {
                                        main.removeCallbacks(sPowerConnectedFallbackRunnable);
                                    }
                                    removePersistentBatteryCapsule();
                                    return;
                                }
                                if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                                    boolean plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                                    boolean wasPlugged = sIsChargerPlugged;
                                    boolean firstKnown = !sPlugStateKnown;
                                    sIsChargerPlugged = plugged;
                                    sPlugStateKnown = true;
                                    if (!firstKnown && plugged == wasPlugged
                                            && !BatteryCapsulePolicy.shouldKeepChargingCapsule(
                                                    sConfig, plugged, sBatteryDismissedByUser)) {
                                        return;
                                    }
                                    if (!plugged) {
                                        sBatteryDismissedByUser = false;
                                        sLastBatterySnapshot = null;
                                        sLastSuppressedBatteryArgs = null;
                                        sLastSuppressedBatteryRestingArgs = null;
                                        Handler main = getMainHandler();
                                        if (main != null) {
                                            main.removeCallbacks(sPowerConnectedFallbackRunnable);
                                        }
                                        if (wasPlugged || hasPersistentBatteryInItemManager()) {
                                            removePersistentBatteryCapsule();
                                        }
                                    } else {
                                        syncPersistentBatteryCapsule(false);
                                    }
                                    return;
                                }
                                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                                    sScreenOn = false;
                                    stopAllCapsuleAnimations();
                                    armWakeTransitionWatch(2000L);
                                    refreshAllActiveCards();
                                    return;
                                }
                                if (Intent.ACTION_USER_PRESENT.equals(action)) {
                                    sUserPresent = true;
                                    stopAllCapsuleAnimations();
                                    armWakeTransitionWatch(2000L);
                                    refreshAllActiveCards();
                                    return;
                                }
                                if (Intent.ACTION_SCREEN_ON.equals(action)) {
                                    sScreenOn = true;
                                    sUserPresent = false;
                                    if (!refreshPluggedStateFromSticky() && hasPersistentBatteryInItemManager()) {
                                        removePersistentBatteryCapsule();
                                    }
                                    armWakeTransitionWatch(2000L);
                                    syncAllCapsuleAnimations();
                                    refreshAllActiveCards();
                                    refreshLockscreenTimeout();
                                    return;
                                }
                                if (Intent.ACTION_CONFIGURATION_CHANGED.equals(action)) {
                                    refreshAllActiveCards();
                                    return;
                                }
                                if (ConfigManager.ACTION_CONFIG_UPDATED.equals(action)) {
                                    String json = intent.getStringExtra("config_json");
                                    if (json != null && !json.isEmpty()) {
                                        sConfigVersion++;
                                        sConfig = ConfigManager.Config.fromJsonString(json);
                                        if (sConfig != null) {
                                            sConfigSource = "Broadcast";
                                            sConfigLoadedWallMs = System.currentTimeMillis();
                                        }
                                        if (MediaLyricsController.isInitialized()) {
                                            MediaLyricsController.getInstance().onConfigUpdated(sConfig);
                                        }
                                        refreshAllActiveCards();
                                        syncPersistentBatteryCapsule(false);
                                        refreshLockscreenChargingIndication();
                                        refreshLockscreenTimeout();
                                        return;
                                    }
                                }
                                reloadConfigAndRefreshAll(appCtx, Intent.ACTION_WALLPAPER_CHANGED.equals(action));
                            }
                        };
                        if (Build.VERSION.SDK_INT >= 33) {
                            appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                        } else {
                            appCtx.registerReceiver(receiver, filter);
                        }
                        sBroadcastReceiver = receiver;
                    } catch (Throwable t) {
                        logWarn("BroadcastReceiver registration error: " + t.getMessage());
                    }

                    // 2. Register ContentObserver on NowBarConfigProvider
                    try {
                        ContentObserver observer = new ContentObserver(h) {
                            @Override
                            public void onChange(boolean selfChange, Uri uri) {
                                reloadConfigAndRefreshAll(appCtx, false);
                            }
                        };
                        appCtx.getContentResolver().registerContentObserver(
                                NowBarConfigProvider.CONTENT_URI,
                                true,
                                observer
                        );
                        sConfigObserver = observer;
                    } catch (Throwable t) {
                        logWarn("ContentObserver registration error: " + t.getMessage());
                    }

                    try {
                        ContentObserver rtObserver = new ContentObserver(h) {
                            @Override public void onChange(boolean selfChange) {
                                CapsuleStyle.refreshAccessibility(appCtx);
                                refreshAllActiveCards();
                            }
                        };
                        appCtx.getContentResolver().registerContentObserver(
                                Settings.System.getUriFor("accessibility_reduce_transparency"),
                                false,
                                rtObserver);
                        sReduceTransparencyObserver = rtObserver;
                    } catch (Throwable ignored) {}

                    // 3. Register WallpaperManager.OnColorsChangedListener for live Lockscreen Wallpaper updates
                    try {
                        WallpaperManager wm = WallpaperManager.getInstance(appCtx);
                        if (wm != null) {
                            WallpaperManager.OnColorsChangedListener wpListener = new WallpaperManager.OnColorsChangedListener() {
                                @Override
                                public void onColorsChanged(WallpaperColors colors, int which) {
                                    reloadConfigAndRefreshAll(appCtx, true);
                                }
                            };
                            wm.addOnColorsChangedListener(wpListener, h);
                            sWallpaperColorsListener = wpListener;
                        }
                    } catch (Throwable ignored) {}
                }
            });
        }
    }

    private static void reloadConfigAndRefreshAll(Context context, boolean refreshWallpaper) {
        Handler main = getMainHandler();
        if (main == null || context == null) return;
        sConfigVersion++;
        sWallpaperRequested |= refreshWallpaper;
        main.removeCallbacks(RELOAD);
        main.postDelayed(RELOAD, 32);
    }

    private static void refreshAllActiveCards() {
        Handler h = getMainHandler();
        if (h == null) return;
        if (sRefreshPosted) return;
        sRefreshPosted = true;
        h.post(new Runnable() {
            @Override
            public void run() {
                sRefreshPosted = false;
                List<View> cards;
                synchronized (ACTIVE_CARDS) {
                    cards = new ArrayList<>(ACTIVE_CARDS);
                }
                for (View card : cards) {
                    if (card != null && card.isAttachedToWindow()) {
                        requestCardUpdate(card);
                    }
                }

                List<View> blurViews;
                synchronized (ACTIVE_GENUI_BLUR_VIEWS) {
                    blurViews = new ArrayList<>(ACTIVE_GENUI_BLUR_VIEWS);
                }
                for (View bv : blurViews) {
                    if (bv != null && bv.isAttachedToWindow()) {
                        applyOrRestoreGenUiBlurView(bv);
                    }
                }

                List<View> guidingViews;
                synchronized (ACTIVE_GENUI_GUIDING_VIEWS) {
                    guidingViews = new ArrayList<>(ACTIVE_GENUI_GUIDING_VIEWS);
                }
                for (View gv : guidingViews) {
                    if (gv != null && gv.isAttachedToWindow()) {
                        applyOrRestoreGenUiGuidingView(gv);
                    }
                }
                refreshAllStackNeonVisibility();
            }
        });
    }

    private static Integer getLiveWallpaperColorForConfig(ConfigManager.Config cfg) {
        WallpaperColorHelper.PaletteResult pal = sLivePalette;
        if (pal != null) {
            return WallpaperColorHelper.resolveForVariant(pal, cfg.wallpaperVariant);
        }
        return null;
    }

    private static boolean shouldCustomizeCatBrief() {
        ConfigManager.Config cfg = sConfig;
        if (cfg == null || !cfg.masterEnabled) return false;
        ConfigManager.CategoryConfig catCfg = cfg.getCategory(ConfigManager.CAT_BRIEF);
        return catCfg != null && catCfg.enabled;
    }

    private static boolean shouldCustomizeCatMedia() {
        ConfigManager.Config cfg = sConfig;
        if (cfg == null || !cfg.masterEnabled) return false;
        ConfigManager.CategoryConfig catCfg = cfg.getCategory(ConfigManager.CAT_MEDIA);
        return catCfg != null && catCfg.enabled;
    }

    private static Integer resolveLiveWallpaperColorForCategory(ConfigManager.Config cfg, String categoryId) {
        if (cfg == null) return null;
        ConfigManager.CategoryConfig catCfg = cfg.getCategory(categoryId);
        return (cfg.colorMode == ConfigManager.MODE_LOCK_WALLPAPER
                && (catCfg == null || !catCfg.useCustomColor))
                ? getLiveWallpaperColorForConfig(cfg)
                : null;
    }

    private static int resolveTargetArgbForCategory(String categoryId) {
        ConfigManager.Config cfg = sConfig;
        if (cfg == null) return 0xE61E293B;
        return cfg.resolveFinalArgbForCategory(categoryId, resolveLiveWallpaperColorForCategory(cfg, categoryId));
    }

    private static int resolveBlurTargetArgbForCategory(String categoryId) {
        ConfigManager.Config cfg = sConfig;
        if (cfg == null) return OneUiBlurSpec.applyTintOpacity(0x1E293B, OneUiBlurSpec.DEFAULT_TINT_OPACITY);
        return cfg.resolveBlurFinalArgbForCategory(categoryId, resolveLiveWallpaperColorForCategory(cfg, categoryId));
    }

    private static int resolveConfiguredBlurRadiusPx(ConfigManager.Config cfg) {
        return cfg != null
                ? cfg.resolveBlurRadiusPx()
                : OneUiBlurSpec.radiusPxFromPercent(OneUiBlurSpec.DEFAULT_BLUR_INTENSITY);
    }

    private static void applyResolvedSurfaceStyle(
            View surface,
            ImageStyleSpec imgSpec,
            int targetArgb,
            boolean useBlur,
            int blurRadiusPx,
            float radius,
            int[] grad,
            boolean gradVertical,
            float vis,
            boolean drawBorderInFg) {
        if (surface == null) return;
        if (imgSpec != null) {
            setCardViewImageAndStyle(surface, imgSpec, radius, vis, drawBorderInFg);
        } else {
            setCardViewColorAndStyle(surface, targetArgb, useBlur, blurRadiusPx, radius, grad, gradVertical, vis, drawBorderInFg);
        }
    }

    private static View findCollapsedBriefCard() {
        synchronized (ACTIVE_CARDS) {
            for (View card : ACTIVE_CARDS) {
                if (card != null && card.getClass().getName().endsWith("NowBarBriefCardView")) {
                    if (isCollapsedLockscreenCapsule(card)) return card;
                }
            }
        }
        return null;
    }

    private static boolean isAnyBriefCardCollapsed() {
        boolean foundBriefCard = false;
        synchronized (ACTIVE_CARDS) {
            for (View card : ACTIVE_CARDS) {
                if (card != null && card.getClass().getName().endsWith("NowBarBriefCardView")) {
                    foundBriefCard = true;
                    if (isCollapsedLockscreenCapsule(card)) return true;
                }
            }
        }
        return !foundBriefCard;
    }

    private static void scheduleAodZeroFallbackCheck(final View card) {
        if (card == null || Boolean.TRUE.equals(InstanceTags.get(card, "nb_doze_zero_scheduled"))) {
            return;
        }
        Handler h = getMainHandler();
        if (h == null) return;
        InstanceTags.set(card, "nb_doze_zero_scheduled", Boolean.TRUE);
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                InstanceTags.set(card, "nb_doze_zero_scheduled", Boolean.FALSE);
                if (card.isAttachedToWindow()) {
                    requestCardUpdate(card);
                }
            }
        }, 190L);
    }

    /**
     * Returns 0.0f when fully awake on the Lockscreen, 1.0f when fully in AOD, or an
     * intermediate fraction synchronized frame-by-frame to Samsung's darkAmount (0.0 <-> 1.0).
     * Always returns 0.0f when hideBgOnAod is disabled.
     */
    private static boolean readAodBooleanState(
            View card, String trackedKey, String getterName, String setterName,
            String resolvedField, String legacyField, boolean defVal) {
        if (card == null) return defVal;
        if (getterName != null) {
            Object direct = callMethodNoArgs(card, getterName);
            if (direct instanceof Boolean) {
                return (Boolean) direct;
            }
        }
        if (resolvedField != null) {
            Boolean resolved = NowBarCardAdapter.getBooleanField(card, resolvedField);
            if (resolved != null) {
                return resolved;
            }
        }
        Object tracked = InstanceTags.get(card, trackedKey);
        if (tracked instanceof Boolean) {
            return (Boolean) tracked;
        }
        if (legacyField != null && (setterName == null
                || ReflectionCache.method(card.getClass(), setterName, boolean.class) == null)) {
            Boolean legacy = NowBarCardAdapter.getBooleanField(card, legacyField);
            if (legacy != null) {
                return legacy;
            }
        }
        return defVal;
    }

    private static boolean readCardLockscreenMode(View card) {
        HookMap map = sHookMap;
        return readAodBooleanState(card, "nb_lockscreen_mode", "getLockscreenViewMode",
                "setLockscreenViewMode", map != null ? map.baseLockscreenModeField : null, "M", true);
    }

    private static boolean readCardDozing(View card) {
        HookMap map = sHookMap;
        return readAodBooleanState(card, "nb_dozing", "getDozing",
                "setDozing", map != null ? map.baseDozingField : null, "C", false);
    }

    private static boolean readCardInitialDozing(View card) {
        if (readAodBooleanState(card, "nb_initial_dozing", "getInitialDozing",
                "setInitialDozing", null, null, false)) {
            return true;
        }
        return activeAdapter().readInitialDozingFallback(card);
    }

    private static float readCardDarkAmount(View card) {
        if (card == null) return 0.0f;
        Object direct = callMethodNoArgs(card, "getDarkAmount");
        if (direct instanceof Float) return (Float) direct;
        Object tracked = InstanceTags.get(card, "nb_dark_amount");
        if (tracked instanceof Float) return (Float) tracked;
        return activeAdapter().readDarkAmountFallback(card);
    }

    private static float computeRawCardAodProgress(View card) {
        if (card == null) return 0.0f;
        float darkAmount = readCardDarkAmount(card);
        if (darkAmount < 0.0f) darkAmount = 0.0f;
        if (darkAmount > 1.0f) darkAmount = 1.0f;
        if (darkAmount > 0.0f) {
            InstanceTags.set(card, "nb_doze_zero_since", null);
            return darkAmount;
        }
        boolean dozing = readCardDozing(card);
        boolean initialDozing = readCardInitialDozing(card);
        boolean lockscreenMode = readCardLockscreenMode(card);
        if (!lockscreenMode && (isCollapsedLockscreenCapsule(card) || dozing || initialDozing)) {
            return 1.0f;
        }
        if (!card.isAttachedToWindow()) {
            return (dozing || initialDozing) ? 1.0f : 0.0f;
        }
        boolean briefScreenOn = true;
        if (card.getClass().getName().endsWith("NowBarBriefCardView")) {
            briefScreenOn = activeAdapter().resolveBriefScreenOn(card);
        }
        if (!dozing && briefScreenOn) {
            InstanceTags.set(card, "nb_doze_zero_since", null);
            return 0.0f;
        }
        Long sinceNs = (Long) InstanceTags.get(card, "nb_doze_zero_since");
        long nowNs = System.nanoTime();
        if (sinceNs == null) {
            InstanceTags.set(card, "nb_doze_zero_since", nowNs);
            scheduleAodZeroFallbackCheck(card);
            return 0.0f;
        }
        long elapsedMs = (nowNs - sinceNs) / 1_000_000L;
        return elapsedMs >= 180L ? 1.0f : 0.0f;
    }

    private static float getCardAodProgress(View card) {
        ConfigManager.Config cfg = sConfig;
        if (card == null || cfg == null || !cfg.masterEnabled || !cfg.hideBgOnAod) {
            return 0.0f;
        }
        return computeRawCardAodProgress(card);
    }

    private static float getCardAodVisibility(View card) {
        return Math.max(0.0f, Math.min(1.0f, 1.0f - getCardAodProgress(card)));
    }

    private static float getCardEffectiveVisibility(View card, boolean isImageMode) {
        ConfigManager.Config cfg = sConfig;
        if (card == null || cfg == null || !cfg.masterEnabled) return 1.0f;
        if (cfg.hideBgOnAod) {
            return getCardAodVisibility(card);
        }
        if (!isImageMode) {
            return 1.0f;
        }
        float raw = computeRawCardAodProgress(card);
        return Math.max(ConfigManager.AOD_IMAGE_DIM_VISIBILITY,
                Math.min(1.0f, 1.0f - raw * (1.0f - ConfigManager.AOD_IMAGE_DIM_VISIBILITY)));
    }

    private static volatile boolean sScreenOn = true;
    private static volatile boolean sUserPresent = false;

    private static void stopAllCapsuleAnimations() {
        Handler main = getMainHandler();
        if (main != null && Looper.myLooper() != main.getLooper()) {
            main.post(new Runnable() {
                @Override public void run() { stopAllCapsuleAnimations(); }
            });
            return;
        }
        for (View card : new ArrayList<>(ACTIVE_CARDS)) {
            if (card == null) continue;
            CapsuleStyle.setImageAnimationActive(card, false);
            CapsuleStyle.setImageAnimationActive(resolveStandardWakeSurface(card), false);
            if (card.getClass().getName().endsWith("NowBarMediaCardView")) {
                NowBarCardAdapter adapter = activeAdapter();
                CapsuleStyle.setImageAnimationActive(adapter.resolveMediaPillSurface(card), false);
                CapsuleStyle.setImageAnimationActive(adapter.resolveMediaBackdropSurface(card), false);
            }
        }
        synchronized (ACTIVE_GENUI_BLUR_VIEWS) {
            for (View bv : ACTIVE_GENUI_BLUR_VIEWS) {
                CapsuleStyle.setImageAnimationActive(bv, false);
                NeonBorderController.pause(bv);
            }
        }
        refreshAllStackNeonVisibility();
        NeonBorderController.pauseAll();
        if (MediaLyricsController.isInitialized()) {
            MediaLyricsController.getInstance().pauseAll();
        }
    }

    private static void syncAllCapsuleAnimations() {
        Handler main = getMainHandler();
        if (main != null && Looper.myLooper() != main.getLooper()) {
            main.post(new Runnable() {
                @Override public void run() { syncAllCapsuleAnimations(); }
            });
            return;
        }
        for (View card : new ArrayList<>(ACTIVE_CARDS)) {
            if (card != null && card.isAttachedToWindow()) {
                requestCardUpdate(card);
            }
        }
        List<View> genUi;
        synchronized (ACTIVE_GENUI_BLUR_VIEWS) {
            genUi = new ArrayList<>(ACTIVE_GENUI_BLUR_VIEWS);
        }
        for (View bv : genUi) {
            if (bv != null && bv.isAttachedToWindow()) {
                applyOrRestoreGenUiBlurView(bv);
            }
        }
        List<View> glViews;
        synchronized (ACTIVE_GENUI_GUIDING_VIEWS) {
            glViews = new ArrayList<>(ACTIVE_GENUI_GUIDING_VIEWS);
        }
        for (View gv : glViews) {
            if (gv != null && gv.isAttachedToWindow()) {
                applyOrRestoreGenUiGuidingView(gv);
            }
        }
        refreshAllStackNeonVisibility();
        NeonBorderController.syncAll();
    }

    private static volatile PowerManager sCachedPowerManager;
    private static volatile KeyguardManager sCachedKeyguardManager;
    private static boolean sEvaluatingStack = false;

    private static final int MAX_STACK_TRACKED_CARDS = 16;
    private static final long STACK_SETTLE_IDLE_NS = 120_000_000L;
    private static final long STACK_SETTLE_MAX_NS = 520_000_000L;
    private static final long STACK_SETTLE_DELAY_MS = 480L;

    private static final class StackState implements ViewTreeObserver.OnPreDrawListener,
            View.OnLayoutChangeListener, View.OnAttachStateChangeListener {
        final WeakReference<ViewGroup> stackRef;
        final NeonStackVisibilityEvaluator.StackCardInput[] cardInputs =
                new NeonStackVisibilityEvaluator.StackCardInput[MAX_STACK_TRACKED_CARDS];
        final int[] scratchOrder = new int[MAX_STACK_TRACKED_CARDS];
        final int[] scratchOccluders = new int[MAX_STACK_TRACKED_CARDS];
        final float[] lastTx = new float[MAX_STACK_TRACKED_CARDS];
        final float[] lastTy = new float[MAX_STACK_TRACKED_CARDS];
        final float[] lastSx = new float[MAX_STACK_TRACKED_CARDS];
        final float[] lastAlpha = new float[MAX_STACK_TRACKED_CARDS];
        final float[] lastTz = new float[MAX_STACK_TRACKED_CARDS];
        int lastSnapshotCount = 0;

        boolean listenersAttached = false;
        boolean watcherAttached = false;
        ViewTreeObserver watcherObserver = null;
        boolean refreshPosted = false;
        boolean dragging = false;
        boolean settling = false;
        long lastChangeNs = 0L;
        long settleDeadlineNs = 0L;

        final Runnable settleRunnable = new Runnable() {
            @Override
            public void run() {
                settling = false;
                if (!dragging) {
                    detachPreDrawWatcher();
                }
                ViewGroup stack = stackRef.get();
                if (stack != null && stack.isAttachedToWindow()) {
                    refreshStackNeonVisibility(stack);
                }
            }
        };

        final Runnable refreshRunnable = new Runnable() {
            @Override
            public void run() {
                refreshPosted = false;
                ViewGroup stack = stackRef.get();
                if (stack != null && stack.isAttachedToWindow()) {
                    refreshStackNeonVisibility(stack);
                }
            }
        };

        StackState(ViewGroup stack) {
            this.stackRef = new WeakReference<>(stack);
            for (int i = 0; i < MAX_STACK_TRACKED_CARDS; i++) {
                cardInputs[i] = new NeonStackVisibilityEvaluator.StackCardInput();
            }
        }

        void ensureListenersAttached(ViewGroup stack) {
            if (!listenersAttached && stack != null) {
                stack.addOnLayoutChangeListener(this);
                stack.addOnAttachStateChangeListener(this);
                listenersAttached = true;
            }
        }

        void captureSnapshot(ViewGroup stack) {
            int n = stack == null ? 0 : Math.min(MAX_STACK_TRACKED_CARDS, stack.getChildCount());
            lastSnapshotCount = n;
            for (int i = 0; i < n; i++) {
                View c = stack.getChildAt(i);
                if (c != null) {
                    lastTx[i] = c.getTranslationX();
                    lastTy[i] = c.getTranslationY();
                    lastSx[i] = c.getScaleX();
                    lastAlpha[i] = c.getAlpha();
                    lastTz[i] = c.getTranslationZ();
                }
            }
        }

        boolean didSnapshotChange(ViewGroup stack) {
            int n = stack == null ? 0 : Math.min(MAX_STACK_TRACKED_CARDS, stack.getChildCount());
            if (n != lastSnapshotCount) return true;
            for (int i = 0; i < n; i++) {
                View c = stack.getChildAt(i);
                if (c == null) continue;
                if (Math.abs(lastTx[i] - c.getTranslationX()) > 0.25f
                        || Math.abs(lastTy[i] - c.getTranslationY()) > 0.25f
                        || Math.abs(lastSx[i] - c.getScaleX()) > 0.005f
                        || Math.abs(lastAlpha[i] - c.getAlpha()) > 0.01f
                        || Math.abs(lastTz[i] - c.getTranslationZ()) > 0.01f) {
                    return true;
                }
            }
            return false;
        }

        void attachPreDrawWatcher(ViewGroup stack) {
            if (watcherAttached || stack == null || !stack.isAttachedToWindow()) return;
            ViewTreeObserver vto = stack.getViewTreeObserver();
            if (vto != null && vto.isAlive()) {
                captureSnapshot(stack);
                lastChangeNs = System.nanoTime();
                watcherObserver = vto;
                vto.addOnPreDrawListener(this);
                watcherAttached = true;
            }
        }

        void detachPreDrawWatcher() {
            if (!watcherAttached) return;
            watcherAttached = false;
            ViewTreeObserver vto = watcherObserver;
            watcherObserver = null;
            if (vto == null || !vto.isAlive()) {
                ViewGroup stack = stackRef.get();
                vto = stack != null ? stack.getViewTreeObserver() : null;
            }
            if (vto != null && vto.isAlive()) {
                try {
                    vto.removeOnPreDrawListener(this);
                } catch (Throwable ignored) {}
            }
        }

        void dispose() {
            dragging = false;
            settling = false;
            refreshPosted = false;
            Handler main = getMainHandler();
            if (main != null) {
                main.removeCallbacks(settleRunnable);
                main.removeCallbacks(refreshRunnable);
            }
            detachPreDrawWatcher();
            ViewGroup stack = stackRef.get();
            if (stack != null && listenersAttached) {
                try { stack.removeOnLayoutChangeListener(this); } catch (Throwable ignored) {}
                try { stack.removeOnAttachStateChangeListener(this); } catch (Throwable ignored) {}
                listenersAttached = false;
                InstanceTags.set(stack, "nb_stack_state", null);
            }
        }

        @Override
        public boolean onPreDraw() {
            ViewGroup stack = stackRef.get();
            if (stack == null || !stack.isAttachedToWindow() || !sScreenOn || (!dragging && !settling)) {
                dragging = false;
                settling = false;
                detachPreDrawWatcher();
                if (stack != null) {
                    refreshStackNeonVisibility(stack);
                }
                return true;
            }
            long nowNs = System.nanoTime();
            if (didSnapshotChange(stack)) {
                captureSnapshot(stack);
                lastChangeNs = nowNs;
                refreshStackNeonVisibility(stack);
            } else if (!dragging && settling
                    && (nowNs - lastChangeNs >= STACK_SETTLE_IDLE_NS || nowNs >= settleDeadlineNs)) {
                settling = false;
                Handler main = getMainHandler();
                if (main != null) {
                    main.removeCallbacks(settleRunnable);
                }
                detachPreDrawWatcher();
                refreshStackNeonVisibility(stack);
            }
            return true;
        }

        @Override
        public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
            if (v instanceof ViewGroup) {
                refreshStackNeonVisibility((ViewGroup) v);
            }
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            if (v instanceof ViewGroup) {
                requestStackNeonRefresh((ViewGroup) v);
            }
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            dragging = false;
            settling = false;
            Handler main = getMainHandler();
            if (main != null) {
                main.removeCallbacks(settleRunnable);
                main.removeCallbacks(refreshRunnable);
            }
            refreshPosted = false;
            detachPreDrawWatcher();
        }
    }

    private static StackState getOrCreateStackState(ViewGroup stack) {
        if (stack == null) return null;
        Object existing = InstanceTags.get(stack, "nb_stack_state");
        if (existing instanceof StackState) {
            return (StackState) existing;
        }
        StackState created = new StackState(stack);
        InstanceTags.set(stack, "nb_stack_state", created);
        return created;
    }

    private static void registerStackView(ViewGroup stack) {
        if (stack == null) return;
        ACTIVE_STACK_VIEWS.add(stack);
        StackState state = getOrCreateStackState(stack);
        if (state != null) {
            state.ensureListenersAttached(stack);
        }
    }

    private static void cleanupStackViews() {
        List<ViewGroup> stacks;
        synchronized (ACTIVE_STACK_VIEWS) {
            stacks = new ArrayList<>(ACTIVE_STACK_VIEWS);
        }
        for (ViewGroup stack : stacks) {
            if (stack == null) continue;
            Object obj = InstanceTags.get(stack, "nb_stack_state");
            if (obj instanceof StackState) {
                ((StackState) obj).dispose();
            }
        }
        ACTIVE_STACK_VIEWS.clear();
    }

    private static void installStackBaseHooks(Class<?> stackCls) {
        if (stackCls == null || !HOOKED_STACK_BASE_CLASSES.add(stackCls)) return;
        XposedInterface.Hooker registerAndRefreshHook = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object res = chain.proceed();
                Object self = chain.getThisObject();
                if (self instanceof ViewGroup) {
                    ViewGroup stack = (ViewGroup) self;
                    registerStackView(stack);
                    requestStackNeonRefresh(stack);
                }
                return res;
            }
        };
        XposedInterface.Hooker stateResetAndRefreshHook = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object res = chain.proceed();
                Object self = chain.getThisObject();
                if (self instanceof ViewGroup) {
                    ViewGroup stack = (ViewGroup) self;
                    registerStackView(stack);
                    StackState st = getOrCreateStackState(stack);
                    if (st != null && st.dragging) {
                        st.dragging = false;
                    }
                    requestStackNeonRefresh(stack);
                }
                return res;
            }
        };
        hookAllConstructors(stackCls, new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object res = chain.proceed();
                Object self = chain.getThisObject();
                if (self instanceof ViewGroup) {
                    registerStackView((ViewGroup) self);
                }
                return res;
            }
        });
        hookAllMethods(stackCls, "onAttachedToWindow", registerAndRefreshHook);
        hookAllMethods(stackCls, "onLayout", registerAndRefreshHook);
        hookAllMethods(stackCls, "setExpandedCardState", stateResetAndRefreshHook);
        hookAllMethods(stackCls, "setNowBarViewMode", stateResetAndRefreshHook);
        hookAllMethods(stackCls, "addView", new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object res = chain.proceed();
                Object self = chain.getThisObject();
                Object arg0 = argAt(chain.getArgs(), 0);
                if (self instanceof ViewGroup) {
                    ViewGroup stack = (ViewGroup) self;
                    registerStackView(stack);
                    if (arg0 instanceof View) {
                        View card = (View) arg0;
                        if (looksLikeNowBarCardTree(card)) {
                            requestCardUpdate(card);
                        }
                    }
                    requestStackNeonRefresh(stack);
                }
                return res;
            }
        });
        XposedInterface.Hooker removeHook = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object res = chain.proceed();
                Object self = chain.getThisObject();
                if (self instanceof ViewGroup) {
                    ViewGroup stack = (ViewGroup) self;
                    registerStackView(stack);
                    refreshStackNeonVisibility(stack);
                }
                return res;
            }
        };
        hookAllMethods(stackCls, "removeView", removeHook);
        hookAllMethods(stackCls, "removeViewAt", removeHook);
        hookAllMethods(stackCls, "onTouchEvent", new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object self = chain.getThisObject();
                Object arg0 = argAt(chain.getArgs(), 0);
                MotionEvent ev = (arg0 instanceof MotionEvent) ? (MotionEvent) arg0 : null;
                int action = ev != null ? ev.getActionMasked() : -1;
                Object res = chain.proceed();
                if (self instanceof ViewGroup && ev != null) {
                    ViewGroup stack = (ViewGroup) self;
                    registerStackView(stack);
                    if (action == MotionEvent.ACTION_DOWN) {
                        StackState st = getOrCreateStackState(stack);
                        if (st != null && st.dragging) {
                            st.dragging = false;
                            refreshStackNeonVisibility(stack);
                        }
                    } else if (action == MotionEvent.ACTION_MOVE) {
                        markStackTransitionActive(stack, true);
                        refreshStackNeonVisibility(stack);
                    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        markStackTransitionSettling(stack);
                        refreshStackNeonVisibility(stack);
                    }
                }
                return res;
            }
        });
    }

    private static void installStackMapHooks(ClassLoader cl, HookMap map) {
        if (cl == null || map == null || map.stackViewClass == null) return;
        Class<?> stackCls = ReflectionCache.findClass(map.stackViewClass, cl);
        if (stackCls == null) return;
        installStackBaseHooks(stackCls);
        if (!HOOKED_STACK_MAP_CLASSES.add(stackCls)) return;

        if (map.stackRefreshMethod != null) {
            hookAllMethods(stackCls, map.stackRefreshMethod, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object res = chain.proceed();
                    Object self = chain.getThisObject();
                    if (self instanceof ViewGroup) {
                        ViewGroup stack = (ViewGroup) self;
                        ensureSystemUiListeners(stack.getContext());
                        registerStackView(stack);
                        // Several reorders can precede a draw. Resolve each card's
                        // final item and surfaces in its coalesced pre-draw update.
                        for (int i = 0; i < stack.getChildCount(); i++) {
                            requestCardUpdate(stack.getChildAt(i));
                        }
                        requestStackNeonRefresh(stack);
                    }
                    return res;
                }
            });
        }
        try {
            String touchStartMethod = map.optimization("touchStart");
            if (touchStartMethod != null) {
                hookAllMethods(stackCls, touchStartMethod, new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object res = chain.proceed();
                        Object self = chain.getThisObject();
                        if (self instanceof ViewGroup) {
                            ViewGroup stack = (ViewGroup) self;
                            registerStackView(stack);
                            markStackTransitionActive(stack, true);
                            refreshStackNeonVisibility(stack);
                        }
                        return res;
                    }
                });
            }
        } catch (Throwable ignored) {}
    }

    static void markStackTransitionActive(ViewGroup stack, boolean dragging) {
        StackState state = getOrCreateStackState(stack);
        if (state == null) return;
        Handler main = getMainHandler();
        if (main != null) {
            main.removeCallbacks(state.settleRunnable);
        }
        state.dragging = dragging;
        state.settling = false;
        if (dragging) {
            state.attachPreDrawWatcher(stack);
        } else {
            state.detachPreDrawWatcher();
        }
    }

    static void markStackTransitionSettling(ViewGroup stack) {
        StackState state = getOrCreateStackState(stack);
        if (state == null) return;
        state.dragging = false;
        state.settling = true;
        state.settleDeadlineNs = System.nanoTime() + STACK_SETTLE_MAX_NS;
        state.attachPreDrawWatcher(stack);
        Handler main = getMainHandler();
        if (main != null) {
            main.removeCallbacks(state.settleRunnable);
            main.postDelayed(state.settleRunnable, STACK_SETTLE_DELAY_MS);
        }
    }

    private static void requestStackNeonRefresh(ViewGroup stack) {
        StackState state = getOrCreateStackState(stack);
        if (state == null) return;
        Handler main = getMainHandler();
        if (main == null) {
            refreshStackNeonVisibility(stack);
            return;
        }
        if (state.refreshPosted) return;
        state.refreshPosted = true;
        main.post(state.refreshRunnable);
    }

    private static void refreshAllStackNeonVisibility() {
        List<ViewGroup> stacks;
        synchronized (ACTIVE_STACK_VIEWS) {
            stacks = new ArrayList<>(ACTIVE_STACK_VIEWS);
        }
        for (ViewGroup stack : stacks) {
            if (stack != null && stack.isAttachedToWindow()) {
                refreshStackNeonVisibility(stack);
            }
        }
    }

    static boolean isCardStackContainer(ViewParent parent) {
        return parent instanceof ViewGroup
                && parent.getClass().getName().endsWith("NowBarCardStackView");
    }

    private static View resolveNeonSurfaceForCard(View card) {
        if (card == null) return null;
        Object tagged = InstanceTags.get(card, "nb_neon_surface");
        if (tagged instanceof View) {
            return (View) tagged;
        }
        if (NeonBorderController.getController(card) != null) {
            return card;
        }
        return null;
    }

    private static void populateStackCardInput(
            NeonStackVisibilityEvaluator.StackCardInput out,
            View child,
            int childIndex,
            Object topCard,
            ConfigManager.Config cfg,
            Context stackContext) {
        out.reset();
        if (child == null) return;
        out.childIndex = childIndex;
        out.translationZ = child.getTranslationZ();
        out.reportedTopCard = (child == topCard);
        out.hiding = (out.translationZ < -0.1f) || "expandItemRemoved".equals(child.getTag());

        String cachedCat = (String) InstanceTags.get(child, "nb_last_category");
        if (cachedCat == null || cachedCat.isEmpty()) {
            cachedCat = resolveCategoryForCard(child);
            InstanceTags.set(child, "nb_last_category", cachedCat);
        }
        ConfigManager.CategoryConfig catCfg = (cfg != null) ? cfg.getCategory(cachedCat) : null;
        boolean isImageMode = (cfg != null) && cfg.isImageActiveForCategory(cachedCat);
        float vis = getCardEffectiveVisibility(child, isImageMode);

        out.featureEnabled = (cfg != null && cfg.masterEnabled && cfg.neonEnabled
                && catCfg != null && catCfg.enabled);
        out.expanded = isCardExpanded(child) || getCardStateValue(child) != 0;
        out.attachedToWindow = child.isAttachedToWindow();
        out.effectiveVisibility = vis;
        out.dozing = computeRawCardAodProgress(child) > 0.01f;
        out.hideOnAod = (cfg != null && cfg.hideBgOnAod);
        out.screenOn = sScreenOn;
        out.userPresent = sUserPresent || !isLockscreenInteractiveForNeon(
                stackContext != null ? stackContext : child.getContext());
        out.windowVisible = (child.getWindowVisibility() == View.VISIBLE);
        out.viewVisible = (child.getVisibility() == View.VISIBLE);
        out.alpha = child.getAlpha();

        int w = child.getWidth();
        int h = child.getHeight();
        float baseL = (child.getRight() > child.getLeft()) ? child.getLeft() : 0f;
        float baseT = (child.getBottom() > child.getTop()) ? child.getTop() : 0f;
        float baseR = (child.getRight() > child.getLeft()) ? child.getRight() : w;
        float baseB = (child.getBottom() > child.getTop()) ? child.getBottom() : h;
        out.setVisualBounds(baseL, baseT, baseR, baseB,
                child.getTranslationX(), child.getTranslationY(),
                child.getScaleX(), child.getScaleY());
    }

    static void refreshStackNeonVisibility(ViewGroup stack) {
        if (stack == null || sEvaluatingStack) return;
        registerStackView(stack);
        StackState state = getOrCreateStackState(stack);
        if (state == null) return;
        int n = Math.min(MAX_STACK_TRACKED_CARDS, stack.getChildCount());
        if (n <= 0) return;

        ConfigManager.Config cfg = sConfig;
        Object topCard = callMethodNoArgs(stack, "getTopCard");
        Context ctx = stack.getContext();
        // Only expose depth 1 during active finger drag; once released (ACTION_UP -> settling),
        // Samsung has already rotated Z to the new depth 0 and demoted the old top card to the back,
        // so all non-front cards freeze immediately to STATIC before traveling behind the stack.
        boolean allowEmergingSecondCard = state.dragging;

        for (int i = 0; i < n; i++) {
            populateStackCardInput(state.cardInputs[i], stack.getChildAt(i), i, topCard, cfg, ctx);
        }
        NeonStackVisibilityEvaluator.evaluateStack(
                state.cardInputs, n, allowEmergingSecondCard, state.scratchOrder, state.scratchOccluders);
        boolean frontTransparent = isFrontCardTransparentInStack(stack, state.cardInputs, n, cfg);

        sEvaluatingStack = true;
        try {
            for (int i = 0; i < n; i++) {
                View child = stack.getChildAt(i);
                if (child == null) continue;
                NeonStackVisibilityEvaluator.NeonRenderState cardState = state.cardInputs[i].resolvedState;
                InstanceTags.set(child, "nb_neon_state", cardState);
                View neonSurface = resolveNeonSurfaceForCard(child);
                if (neonSurface != null) {
                    NeonStackVisibilityEvaluator.NeonRenderState finalState =
                            applySurfaceGuard(cardState, neonSurface);
                    NeonBorderController.syncSurfaceState(neonSurface, finalState);
                }
                syncStackCardGifAnimation(child, state.cardInputs[i], allowEmergingSecondCard, cfg);
                boolean hideBuried = NeonStackVisibilityEvaluator.shouldHideBuriedCardContent(
                        state.cardInputs[i], frontTransparent, allowEmergingSecondCard);
                syncBuriedCardContentVisibility(child, hideBuried);
            }
        } finally {
            sEvaluatingStack = false;
        }
    }

    private static NeonStackVisibilityEvaluator.NeonRenderState applySurfaceGuard(
            NeonStackVisibilityEvaluator.NeonRenderState cardState, View surface) {
        if (cardState == NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING && surface != null) {
            if (!surface.isAttachedToWindow()
                    || surface.getWindowVisibility() != View.VISIBLE
                    || surface.getVisibility() != View.VISIBLE
                    || surface.getAlpha() <= NeonStackVisibilityEvaluator.MIN_VISIBLE_ALPHA
                    || surface.getWidth() <= 0
                    || surface.getHeight() <= 0) {
                return NeonStackVisibilityEvaluator.NeonRenderState.STATIC;
            }
        }
        return cardState;
    }

    private static NeonStackVisibilityEvaluator.NeonRenderState evaluateCardNeonStateReadOnly(
            View card, View surface) {
        ConfigManager.Config cfg = sConfig;
        if (card == null) {
            return NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
        }
        ViewParent parent = card.getParent();
        if (isCardStackContainer(parent)) {
            ViewGroup stack = (ViewGroup) parent;
            StackState state = getOrCreateStackState(stack);
            int n = Math.min(MAX_STACK_TRACKED_CARDS, stack.getChildCount());
            int targetIdx = -1;
            if (state != null && n > 0) {
                Object topCard = callMethodNoArgs(stack, "getTopCard");
                Context ctx = stack.getContext();
                boolean allowEmergingSecondCard = state.dragging;
                for (int i = 0; i < n; i++) {
                    View child = stack.getChildAt(i);
                    if (child == card) targetIdx = i;
                    populateStackCardInput(state.cardInputs[i], child, i, topCard, cfg, ctx);
                }
                NeonStackVisibilityEvaluator.evaluateStack(
                        state.cardInputs, n, allowEmergingSecondCard, state.scratchOrder, state.scratchOccluders);
                if (targetIdx >= 0) {
                    NeonStackVisibilityEvaluator.NeonRenderState st = state.cardInputs[targetIdx].resolvedState;
                    InstanceTags.set(card, "nb_neon_state", st);
                    return applySurfaceGuard(st, surface);
                }
            }
        }

        // Unparented or pre-addView bind path: honor nb_bound_depth so depth > 0 starts in ATTACHED_STATIC.
        String cachedCat = (String) InstanceTags.get(card, "nb_last_category");
        if (cachedCat == null || cachedCat.isEmpty()) {
            cachedCat = resolveCategoryForCard(card);
        }
        ConfigManager.CategoryConfig catCfg = (cfg != null) ? cfg.getCategory(cachedCat) : null;
        boolean featureEnabled = (cfg != null && cfg.masterEnabled && cfg.neonEnabled
                && catCfg != null && catCfg.enabled);
        boolean isImageMode = (cfg != null) && cfg.isImageActiveForCategory(cachedCat);
        float vis = getCardEffectiveVisibility(card, isImageMode);
        Object boundDepthObj = InstanceTags.get(card, "nb_bound_depth");
        int stackDepth = (boundDepthObj instanceof Integer) ? Math.max(0, (Integer) boundDepthObj) : 0;
        NeonStackVisibilityEvaluator.NeonRenderState st = NeonStackVisibilityEvaluator.resolveCapsuleState(
                featureEnabled,
                isCardExpanded(card) || getCardStateValue(card) != 0,
                card.isAttachedToWindow(),
                vis,
                computeRawCardAodProgress(card) > 0.01f,
                cfg != null && cfg.hideBgOnAod,
                sScreenOn,
                sUserPresent || !isLockscreenInteractiveForNeon(card.getContext()),
                card.getWindowVisibility() == View.VISIBLE,
                card.getVisibility() == View.VISIBLE,
                card.getAlpha(),
                card.getWidth(),
                card.getHeight(),
                stackDepth,
                false,
                stackDepth == 0);
        InstanceTags.set(card, "nb_neon_state", st);
        return applySurfaceGuard(st, surface);
    }

    static NeonBorderController.StateResolver getNeonStateResolver() {
        return NEON_STATE_RESOLVER;
    }

    private static boolean isLockscreenInteractiveForNeon(Context ctx) {
        if (ctx == null) return true;
        try {
            PowerManager pm = sCachedPowerManager;
            if (pm == null) {
                Object svc = ctx.getSystemService(Context.POWER_SERVICE);
                if (svc instanceof PowerManager) {
                    pm = (PowerManager) svc;
                    sCachedPowerManager = pm;
                }
            }
            if (pm != null && !pm.isInteractive()) {
                return false;
            }
        } catch (Throwable ignored) {}
        try {
            KeyguardManager km = sCachedKeyguardManager;
            if (km == null) {
                Object svc = ctx.getSystemService(Context.KEYGUARD_SERVICE);
                if (svc instanceof KeyguardManager) {
                    km = (KeyguardManager) svc;
                    sCachedKeyguardManager = km;
                }
            }
            if (km != null && !km.isKeyguardLocked()) {
                return false;
            }
        } catch (Throwable ignored) {}
        return true;
    }

    private static final NeonBorderController.StateResolver NEON_STATE_RESOLVER =
            new NeonBorderController.StateResolver() {
        @Override
        public NeonStackVisibilityEvaluator.NeonRenderState resolveState(View surface) {
            if (surface == null) return NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
            View card = findEnclosingNowBarCard(surface);
            if (card == null) {
                boolean active = !sUserPresent && isLockscreenInteractiveForNeon(surface.getContext());
                if (!sScreenOn || !active) {
                    return NeonStackVisibilityEvaluator.NeonRenderState.STATIC;
                }
                return (surface.isAttachedToWindow() && surface.isShown()
                        && surface.getWindowVisibility() == View.VISIBLE
                        && surface.getAlpha() > NeonStackVisibilityEvaluator.MIN_VISIBLE_ALPHA
                        && surface.getWidth() > 0 && surface.getHeight() > 0)
                        ? NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING
                        : NeonStackVisibilityEvaluator.NeonRenderState.STATIC;
            }
            return evaluateCardNeonStateReadOnly(card, surface);
        }
    };

    private static final NeonBorderController.AnimationGate NEON_ANIMATION_GATE = new NeonBorderController.AnimationGate() {
        @Override
        public boolean canAnimate(View surface) {
            return NEON_STATE_RESOLVER.resolveState(surface)
                    == NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING;
        }
    };

    private static void detachNeonBorderForCard(View card) {
        if (card == null) return;
        Object prev = InstanceTags.get(card, "nb_neon_surface");
        if (prev instanceof View) {
            NeonBorderController.detach((View) prev);
        }
        InstanceTags.set(card, "nb_neon_surface", null);
        InstanceTags.set(card, "nb_neon_state", null);
    }

    private static void syncNeonBorderForCard(
            View card, View surface, float explicitRadius, int capsuleColor, float vis, boolean enableNeon) {
        Object prevObj = (card != null) ? InstanceTags.get(card, "nb_neon_surface") : null;
        View prevSurface = (prevObj instanceof View) ? (View) prevObj : null;
        if (prevSurface != null && prevSurface != surface) {
            NeonBorderController.detach(prevSurface);
        }
        if (!enableNeon || surface == null || vis <= 0.005f) {
            if (surface != null) {
                NeonBorderController.detach(surface);
            }
            if (card != null) {
                InstanceTags.set(card, "nb_neon_surface", null);
                InstanceTags.set(card, "nb_neon_state", NeonStackVisibilityEvaluator.NeonRenderState.DISABLED);
            }
            return;
        }
        ConfigManager.Config cfg = sConfig;
        if (cfg == null) return;
        if (card != null) {
            InstanceTags.set(card, "nb_neon_surface", surface);
        }
        float density = 3.0f;
        try {
            if (surface.getResources() != null) {
                float d = surface.getResources().getDisplayMetrics().density;
                if (d > 0f) density = d;
            }
        } catch (Throwable ignored) {}
        float thicknessPx = NeonBorderSpec.clampThicknessDp(cfg.neonThicknessDp) * density;
        int[] colors = cfg.resolveNeonPalette(capsuleColor);
        NeonBorderController.attachOrUpdateWithResolver(
                surface,
                false,
                explicitRadius,
                -1,
                cfg.neonMode,
                cfg.neonDirection,
                colors,
                cfg.neonSpeed,
                thicknessPx,
                cfg.neonGlow,
                cfg.neonTail,
                cfg.neonSaturation,
                cfg.neonFps,
                vis,
                NEON_STATE_RESOLVER);
    }

    private static boolean isFrontmostInStack(View card) {
        if (card == null) return false;
        ViewParent vp = card.getParent();
        if (!(vp instanceof ViewGroup)) return true;
        ViewGroup parent = (ViewGroup) vp;
        if (!isCardStackContainer(parent)) return true;
        Object top = callMethodNoArgs(parent, "getTopCard");
        if (top instanceof View) {
            return top == card;
        }
        View best = null;
        float bestZ = -Float.MAX_VALUE;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE || child.getAlpha() <= 0.02f) continue;
            float tz = child.getTranslationZ();
            if (tz < -0.1f || "expandItemRemoved".equals(child.getTag())) continue;
            if (best == null || tz >= bestZ - 0.01f) {
                best = child;
                bestZ = tz;
            }
        }
        return best == null || best == card;
    }

    private static boolean computeShouldAnimateCard(View card, View surface, float visibility) {
        if (!sScreenOn || sUserPresent || visibility <= 0.005f) return false;
        if (surface == null || !surface.isAttachedToWindow()
                || surface.getWindowVisibility() != View.VISIBLE
                || surface.getVisibility() != View.VISIBLE) {
            return false;
        }
        View targetCard = card != null ? card : findEnclosingNowBarCard(surface);
        if (targetCard == null) {
            return true;
        }
        if (computeRawCardAodProgress(targetCard) > 0.01f || isCardExpanded(targetCard) || getCardStateValue(targetCard) != 0) {
            return false;
        }
        if (isFrontmostInStack(targetCard)) {
            return true;
        }
        return isCardStackContainer(targetCard.getParent())
                && Boolean.TRUE.equals(InstanceTags.get(targetCard, "nb_gif_anim_allowed"));
    }

    private static void tagCardGifSurface(View card, View surface, String kind) {
        if (card == null) return;
        InstanceTags.set(card, "nb_gif_surface", surface);
        InstanceTags.set(card, "nb_gif_surface_kind", kind);
    }

    private static View resolveGifSurfaceForCard(View card) {
        if (card == null) return null;
        Object tagged = InstanceTags.get(card, "nb_gif_surface");
        if (tagged instanceof View) {
            return (View) tagged;
        }
        return resolveAnimOwnerSurface(card, card.getClass().getName());
    }

    private static void syncStackCardGifAnimation(
            View card,
            NeonStackVisibilityEvaluator.StackCardInput input,
            boolean allowEmergingSecondCard,
            ConfigManager.Config cfg) {
        if (card == null || input == null) return;
        String cat = (String) InstanceTags.get(card, "nb_last_category");
        boolean gifEnabled = (cfg != null && cfg.masterEnabled && cat != null
                && cfg.isImageActiveForCategory(cat) && cfg.isImageAnimatedForCategory(cat));
        boolean shouldAnim = NeonStackVisibilityEvaluator.shouldAnimateInStack(
                input, gifEnabled, allowEmergingSecondCard);
        View gifSurface = resolveGifSurfaceForCard(card);
        if (shouldAnim && gifSurface != null) {
            if (!gifSurface.isAttachedToWindow()
                    || gifSurface.getWindowVisibility() != View.VISIBLE
                    || gifSurface.getVisibility() != View.VISIBLE
                    || gifSurface.getAlpha() <= NeonStackVisibilityEvaluator.MIN_VISIBLE_ALPHA
                    || gifSurface.getWidth() <= 0
                    || gifSurface.getHeight() <= 0) {
                shouldAnim = false;
            }
        }
        Boolean prevAllowed = (Boolean) InstanceTags.get(card, "nb_gif_anim_allowed");
        InstanceTags.set(card, "nb_gif_anim_allowed", shouldAnim ? Boolean.TRUE : Boolean.FALSE);
        if (gifSurface == null) return;
        if (shouldAnim) {
            if (CapsuleStyle.hasAttachedAnimatedImage(gifSurface)) {
                CapsuleStyle.setImageAnimationActive(gifSurface, true);
            } else if (!Boolean.TRUE.equals(prevAllowed)) {
                String kind = (String) InstanceTags.get(card, "nb_gif_surface_kind");
                if ("genui_blur".equals(kind)) {
                    applyOrRestoreGenUiBlurView(gifSurface);
                } else if ("genui_gl".equals(kind)) {
                    applyOrRestoreGenUiGuidingView(gifSurface);
                } else {
                    requestCardUpdate(card);
                }
            }
        } else {
            CapsuleStyle.setImageAnimationActive(gifSurface, false);
        }
    }

    private static boolean isFrontCardTransparentInStack(
            ViewGroup stack,
            NeonStackVisibilityEvaluator.StackCardInput[] inputs,
            int count,
            ConfigManager.Config cfg) {
        if (stack == null || inputs == null || cfg == null
                || !cfg.masterEnabled || cfg.styleMode != ConfigManager.STYLE_SOLID) {
            return false;
        }
        int n = Math.min(count, Math.min(inputs.length, stack.getChildCount()));
        for (int i = 0; i < n; i++) {
            NeonStackVisibilityEvaluator.StackCardInput inp = inputs[i];
            if (inp == null || inp.resolvedDepth != 0) continue;
            View frontChild = stack.getChildAt(i);
            if (frontChild == null) return false;
            String frontCat = (String) InstanceTags.get(frontChild, "nb_last_category");
            if (frontCat == null || frontCat.isEmpty()) {
                frontCat = resolveCategoryForCard(frontChild);
            }
            if (frontCat == null || frontCat.isEmpty()) return false;
            ConfigManager.CategoryConfig cc = cfg.getCategory(frontCat);
            if (cc != null && !cc.enabled) return false;
            if (cfg.isImageActiveForCategory(frontCat)) return false;
            return cfg.resolveOpacityForCategory(frontCat)
                    < NeonStackVisibilityEvaluator.TRANSPARENT_FRONT_MAX_OPACITY;
        }
        return false;
    }

    private static void syncBuriedCardContentVisibility(View card, boolean hide) {
        if (card == null) return;
        View normalRoot = findViewByEntryName(card, "normal_content_rootview");
        if (normalRoot == null) {
            normalRoot = findViewByEntryName(card, "normal_content_childview");
        }
        if (normalRoot == null) return;
        boolean wasHidden = Boolean.TRUE.equals(InstanceTags.get(normalRoot, "nb_buried_fg_hidden"));
        if (hide) {
            if (!wasHidden) {
                InstanceTags.set(normalRoot, "nb_orig_buried_vis", normalRoot.getVisibility());
                InstanceTags.set(normalRoot, "nb_buried_fg_hidden", Boolean.TRUE);
            }
            if (normalRoot.getVisibility() != View.INVISIBLE) {
                normalRoot.setVisibility(View.INVISIBLE);
            }
        } else if (wasHidden) {
            Object orig = InstanceTags.get(normalRoot, "nb_orig_buried_vis");
            int restoreVis = (orig instanceof Integer) ? (Integer) orig : View.VISIBLE;
            if (normalRoot.getVisibility() != restoreVis) {
                normalRoot.setVisibility(restoreVis);
            }
            InstanceTags.set(normalRoot, "nb_orig_buried_vis", null);
            InstanceTags.set(normalRoot, "nb_buried_fg_hidden", Boolean.FALSE);
        }
    }

    private static void restoreBuriedCardContentIfNeeded(View card) {
        syncBuriedCardContentVisibility(card, false);
    }

    private static final class ImageStyleSpec {
        final Bitmap bitmap;
        final AnimatedImageDrawable animDrawable;
        final int domColor;
        final int scrimPercent;
        final int scrimMode;
        final int contrastArgb;
        final boolean animated;
        final boolean animPrebaked;
        final float cropZoom;
        final float cropPanX;
        final float cropPanY;
        final int style;
        final int duotonePreset;
        final int wallPrimary;
        final int wallAccent;
        final boolean shouldAnimate;

        ImageStyleSpec(
                Bitmap bitmap, AnimatedImageDrawable animDrawable,
                int domColor, int scrimPercent, int scrimMode, int contrastArgb,
                boolean animated, boolean animPrebaked, float cropZoom, float cropPanX, float cropPanY,
                int style, int duotonePreset, int wallPrimary, int wallAccent,
                boolean shouldAnimate) {
            this.bitmap = bitmap;
            this.animDrawable = animDrawable;
            this.domColor = domColor;
            this.scrimPercent = scrimPercent;
            this.scrimMode = scrimMode;
            this.contrastArgb = contrastArgb;
            this.animated = animated;
            this.animPrebaked = animPrebaked;
            this.cropZoom = cropZoom;
            this.cropPanX = cropPanX;
            this.cropPanY = cropPanY;
            this.style = style;
            this.duotonePreset = duotonePreset;
            this.wallPrimary = wallPrimary;
            this.wallAccent = wallAccent;
            this.shouldAnimate = shouldAnimate;
        }
    }

    private static ImageStyleSpec resolveImageStyleForCategory(
            ConfigManager.Config cfg, String categoryId, Context ctx,
            final View refreshTarget, final boolean isGenUiTarget,
            View surfaceForOwner, boolean shouldAnimate) {
        if (cfg == null || !cfg.isImageActiveForCategory(categoryId)) return null;
        String slot = cfg.resolveImageSlotForCategory(categoryId);
        long rev = cfg.resolveImageRevForCategory(categoryId);
        if (slot == null || rev <= 0L) return null;

        Context loadCtx = ctx != null ? ctx : sSysUiContext;
        if (loadCtx == null && refreshTarget != null) {
            loadCtx = refreshTarget.getContext();
        }
        Runnable reloadCb = new Runnable() {
            @Override
            public void run() {
                if (refreshTarget == null) return;
                if (isGenUiTarget) {
                    applyOrRestoreGenUiBlurView(refreshTarget);
                } else {
                    requestCardUpdate(refreshTarget);
                }
            }
        };
        Bitmap bmp = CapsuleImageCache.getOrLoadAsync(loadCtx, slot, rev, reloadCb);
        boolean isAnim = cfg.isImageAnimatedForCategory(categoryId);
        AnimatedImageDrawable anim = null;
        if (isAnim && shouldAnimate && surfaceForOwner != null) {
            long ownerId = CapsuleStyle.getOrCreateImageOwnerId(surfaceForOwner);
            anim = CapsuleImageCache.getOrLoadAnimatedAsync(loadCtx, ownerId, slot, rev, reloadCb);
        }
        return new ImageStyleSpec(
                bmp,
                anim,
                cfg.resolveImageDomColorForCategory(categoryId),
                cfg.resolveImageScrimPercentForCategory(categoryId),
                cfg.resolveImageScrimModeForCategory(categoryId),
                cfg.resolveImageContrastArgbForCategory(categoryId),
                isAnim,
                cfg.isImageAnimPrebakedForCategory(categoryId),
                cfg.resolveImageCropZoomForCategory(categoryId),
                cfg.resolveImageCropPanXForCategory(categoryId),
                cfg.resolveImageCropPanYForCategory(categoryId),
                cfg.resolveImageStyleForCategory(categoryId),
                cfg.resolveImageDuotonePresetForCategory(categoryId),
                cfg.cachedWallpaperPrimary,
                cfg.cachedWallpaperAccent,
                shouldAnimate);
    }

    private static float resolveBriefVisibility(View genUiChildView) {
        return resolveBriefVisibility(genUiChildView, false);
    }

    private static float resolveBriefVisibility(View genUiChildView, boolean isImageMode) {
        View card = genUiChildView != null ? findEnclosingNowBarCard(genUiChildView) : null;
        if (card == null) {
            card = findCollapsedBriefCard();
        }
        return card != null ? getCardEffectiveVisibility(card, isImageMode) : 1.0f;
    }

    private static void applyBorderStroke(View card, boolean useBlur, float corner, float alpha) {
        applyBorderStroke(card, useBlur, corner, alpha, 0);
    }

    private static void applyBorderStroke(View card, boolean enableGlassBorder, float corner, float alpha, int dominantAccentRgb) {
        if (card == null) return;
        View border = activeAdapter().resolveBorderStrokeView(card);
        if (border == null) return;
        CapsuleStyle.applyGlassBorder(border, enableGlassBorder, corner, dominantAccentRgb);
        float clamped = alpha <= 0.005f ? 0.0f : (alpha >= 0.995f ? 1.0f : alpha);
        if (clamped >= 0.995f) {
            if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_border_faded"))) {
                border.setAlpha(1.0f);
                InstanceTags.set(card, "nb_border_faded", Boolean.FALSE);
            }
        } else {
            border.setAlpha(clamped);
            InstanceTags.set(card, "nb_border_faded", Boolean.TRUE);
        }
    }

    private static void applyAdaptiveContentContrast(View card, int startArgb, int endArgb, boolean useBlur, float vis) {
        if (card == null) return;
        if (vis <= 0.005f) {
            restoreAdaptiveContentContrast(card);
            return;
        }
        boolean applyDark = OneUiBlurSpec.needsDarkForeground(startArgb, endArgb, useBlur);
        boolean applyLight = !applyDark;
        boolean applyShadow = applyLight && OneUiBlurSpec.needsContrastShadow(startArgb, endArgb, useBlur);
        InstanceTags.set(card, "nb_contrast_applied", Boolean.TRUE);
        View normalRoot = findViewByEntryName(card, "normal_content_rootview");
        View targetRoot = normalRoot != null ? normalRoot : card;
        float density = 3.0f;
        try {
            if (card.getResources() != null) {
                float d = card.getResources().getDisplayMetrics().density;
                if (d > 0f) density = d;
            }
        } catch (Throwable ignored) {}
        ColorStateList contentTint = ColorStateList.valueOf(
                applyDark ? OneUiBlurSpec.DARK_CONTENT_COLOR : Color.WHITE);
        applyContrastRecursive(targetRoot, 0, applyDark, applyLight, applyShadow, density, contentTint);
    }

    private static void restoreAdaptiveContentContrast(View card) {
        if (card == null) return;
        if (!Boolean.TRUE.equals(InstanceTags.get(card, "nb_contrast_applied"))) {
            return;
        }
        InstanceTags.set(card, "nb_contrast_applied", Boolean.FALSE);
        View normalRoot = findViewByEntryName(card, "normal_content_rootview");
        View targetRoot = normalRoot != null ? normalRoot : card;
        applyContrastRecursive(targetRoot, 0, false, false, false, 3.0f, null);
    }

    private static boolean shouldSkipContrastSubtree(String entryName) {
        return "expand_content_rootview".equals(entryName)
                || "setting_content_rootview".equals(entryName)
                || "album_art_container".equals(entryName)
                || "stack_pip_app_icon_parent_layout".equals(entryName)
                || "background_shader_parent".equals(entryName);
    }

    private static boolean isMonochromeControlImage(String entryName) {
        if (entryName == null || entryName.isEmpty()) return false;
        if (entryName.contains("album") || entryName.contains("app_icon") || entryName.contains("battery_icon")
                || entryName.contains("icon") || entryName.contains("torch")
                || entryName.contains("flashlight") || entryName.contains("weather")
                || entryName.contains("brief") || entryName.contains("logo")
                || entryName.contains("badge") || entryName.contains("avatar")
                || entryName.contains("thumb")) {
            return false;
        }
        return entryName.contains("button")
                || entryName.contains("play")
                || entryName.contains("pause")
                || entryName.contains("prev")
                || entryName.contains("next")
                || entryName.contains("skip")
                || entryName.equals("ongoing_action")
                || entryName.equals("ongoing_sec_action");
    }

    private static void applyContrastRecursive(
            View node, int depth, boolean applyDark, boolean applyLight, boolean applyShadow,
            float density, ColorStateList contentTint) {
        if (node == null || depth > 12) return;
        String entry = getResourceEntryNameSafe(node);
        if (shouldSkipContrastSubtree(entry)) return;

        boolean applyingCustom = applyDark || applyLight;
        if (node instanceof TextView) {
            TextView tv = (TextView) node;
            Object savedFlag = InstanceTags.get(tv, "nb_contrast_saved");
            if (applyingCustom && !Boolean.TRUE.equals(savedFlag)) {
                InstanceTags.set(tv, "nb_orig_text_colors", tv.getTextColors());
                InstanceTags.set(tv, "nb_contrast_saved", Boolean.TRUE);
            }
            if (applyDark) {
                tv.setTextColor(OneUiBlurSpec.DARK_CONTENT_COLOR);
                tv.setShadowLayer(0f, 0f, 0f, 0);
            } else if (applyLight) {
                tv.setTextColor(Color.WHITE);
                if (applyShadow) {
                    tv.setShadowLayer(2.2f * density, 0f, 0.7f * density, OneUiBlurSpec.CONTRAST_SHADOW_COLOR);
                } else {
                    tv.setShadowLayer(0f, 0f, 0f, 0);
                }
            } else if (Boolean.TRUE.equals(savedFlag)) {
                Object orig = InstanceTags.get(tv, "nb_orig_text_colors");
                if (orig instanceof ColorStateList) {
                    tv.setTextColor((ColorStateList) orig);
                }
                tv.setShadowLayer(0f, 0f, 0f, 0);
                InstanceTags.set(tv, "nb_orig_text_colors", null);
                InstanceTags.set(tv, "nb_contrast_saved", Boolean.FALSE);
            }
        } else if (depth <= 5 && node instanceof ImageView && isMonochromeControlImage(entry)) {
            ImageView iv = (ImageView) node;
            Object savedFlag = InstanceTags.get(iv, "nb_img_contrast_saved");
            if (applyingCustom) {
                if (!Boolean.TRUE.equals(savedFlag)) {
                    InstanceTags.set(iv, "nb_orig_img_tint", iv.getImageTintList());
                    InstanceTags.set(iv, "nb_img_contrast_saved", Boolean.TRUE);
                }
                iv.setImageTintList(contentTint);
            } else if (Boolean.TRUE.equals(savedFlag)) {
                ColorStateList origTint = (ColorStateList) InstanceTags.get(iv, "nb_orig_img_tint");
                iv.setImageTintList(origTint);
                InstanceTags.set(iv, "nb_orig_img_tint", null);
                InstanceTags.set(iv, "nb_img_contrast_saved", Boolean.FALSE);
            }
        }

        if (node instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) node;
            int count = vg.getChildCount();
            for (int i = 0; i < count; i++) {
                applyContrastRecursive(
                        vg.getChildAt(i), depth + 1, applyDark, applyLight, applyShadow, density, contentTint);
            }
        }
    }

    private static View findEnclosingNowBarCard(View view) {
        ViewParent curr = view != null ? view.getParent() : null;
        while (curr instanceof View) {
            View v = (View) curr;
            String name = v.getClass().getName();
            if (name.startsWith("com.samsung.android.app.facewidget.presentation.NowBar")
                    || "com.samsung.android.app.facewidget.presentation.a".equals(name)) {
                return v;
            }
            curr = v.getParent();
        }
        return null;
    }

    private static boolean isBriefViewCollapsed(View genUiChildView) {
        View card = findEnclosingNowBarCard(genUiChildView);
        if (card != null) {
            return isCollapsedLockscreenCapsule(card);
        }
        return isAnyBriefCardCollapsed();
    }

    private static boolean isCapsuleRootBaseStyle(Object baseStyle) {
        if (baseStyle == null) return false;
        try {
            Object gl = callMethodNoArgs(baseStyle, "getGuidingLightEffect");
            if (Boolean.TRUE.equals(gl)) return true;
            Object ng = callMethodNoArgs(baseStyle, "getNudgeGlowEffect");
            if (Boolean.TRUE.equals(ng)) return true;
            Object bs = callMethodNoArgs(baseStyle, "getBlurStyle");
            if (bs != null) return true;

            float radius = 0f;
            Object rObj = callMethodNoArgs(baseStyle, "getRadius");
            if (rObj instanceof Number) {
                radius = ((Number) rObj).floatValue();
            } else {
                rObj = callMethodNoArgs(baseStyle, "getCornerRadius");
                if (rObj instanceof Number) radius = ((Number) rObj).floatValue();
            }

            float w = 0f;
            Object wObj = callMethodNoArgs(baseStyle, "getWidth");
            if (wObj instanceof Number) w = ((Number) wObj).floatValue();

            float h = 0f;
            Object hObj = callMethodNoArgs(baseStyle, "getHeight");
            if (hObj instanceof Number) h = ((Number) hObj).floatValue();

            // Root capsule pills use rounded corners (>= 16dp) and are not small square icon circles (<= 46dp x 46dp)
            if (radius >= 16f && !(w > 0f && w <= 46f && h > 0f && h <= 46f)) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void applyOrRestoreGenUiBlurView(View blurView) {
        if (blurView == null) return;
        try {
            boolean shouldCustom = shouldCustomizeCatBrief() && isBriefViewCollapsed(blurView);
            if (shouldCustom) {
                ConfigManager.Config cfg = sConfig;
                View card = findEnclosingNowBarCard(blurView);
                float vis = resolveBriefVisibility(blurView, cfg != null && cfg.isImageActiveForCategory(ConfigManager.CAT_BRIEF));
                boolean shouldAnim = computeShouldAnimateCard(card, blurView, vis);
                ImageStyleSpec imgSpec = resolveImageStyleForCategory(
                        cfg, ConfigManager.CAT_BRIEF, blurView.getContext(), blurView, true, blurView, shouldAnim);
                boolean isImageMode = (imgSpec != null);
                if (isImageMode) {
                    sLastBriefImageContrastArgb = imgSpec.contrastArgb;
                }
                boolean useBlur = !isImageMode && (cfg != null && cfg.styleMode == ConfigManager.STYLE_BLUR);
                int targetArgb = isImageMode ? imgSpec.domColor
                        : (useBlur ? resolveBlurTargetArgbForCategory(ConfigManager.CAT_BRIEF)
                                   : resolveTargetArgbForCategory(ConfigManager.CAT_BRIEF));
                int[] grad = isImageMode ? null
                        : (useBlur ? cfg.resolveBlurGradientArgbForCategory(ConfigManager.CAT_BRIEF)
                                   : (cfg != null ? cfg.resolveGradientArgbForCategory(ConfigManager.CAT_BRIEF) : null));
                boolean gradVertical = !isImageMode && cfg != null && cfg.resolveGradientVerticalForCategory(ConfigManager.CAT_BRIEF);
                int blurRadiusPx = useBlur ? resolveConfiguredBlurRadiusPx(cfg) : 0;

                float cornerDp = 34.0f;
                Object baseStyle = InstanceTags.get(blurView, "nb_genui_style");
                if (baseStyle != null) {
                    Object rObj = callMethodNoArgs(baseStyle, "getRadius");
                    if (rObj instanceof Number && ((Number) rObj).floatValue() > 0f) {
                        cornerDp = ((Number) rObj).floatValue();
                    } else {
                        rObj = callMethodNoArgs(baseStyle, "getCornerRadius");
                        if (rObj instanceof Number && ((Number) rObj).floatValue() > 0f) {
                            cornerDp = ((Number) rObj).floatValue();
                        }
                    }
                }
                float density = blurView.getContext().getResources().getDisplayMetrics().density;
                float cornerPx = cornerDp * (density > 0f ? density : 3.0f);
                if (cornerPx <= 0f) cornerPx = 100.0f;

                boolean neonActive = (cfg != null && cfg.masterEnabled && cfg.neonEnabled
                        && vis > 0.005f && (card == null || isCollapsedLockscreenCapsule(card)));
                boolean drawBorderFg = !neonActive && (activeAdapter().resolveBorderStrokeView(card) == null);
                InstanceTags.set(blurView, "nb_genui_blur_applied", Boolean.TRUE);
                tagCardGifSurface(card, (isImageMode && imgSpec.animated) ? blurView : null,
                        (isImageMode && imgSpec.animated) ? "genui_blur" : null);
                applyResolvedSurfaceStyle(blurView, imgSpec, targetArgb, useBlur, blurRadiusPx, cornerPx, grad, gradVertical, vis, drawBorderFg);
                if (neonActive && card != null) {
                    applyBorderStroke(card, false, cornerPx, 0.0f, 0);
                }
                syncNeonBorderForCard(card, blurView, cornerPx, targetArgb, vis, neonActive);
                if (card != null && isCollapsedLockscreenCapsule(card)) {
                    int contrastStart = isImageMode ? imgSpec.contrastArgb : ((grad != null && grad.length >= 2) ? grad[0] : targetArgb);
                    int contrastEnd = isImageMode ? imgSpec.contrastArgb : ((grad != null && grad.length >= 2) ? grad[1] : targetArgb);
                    applyAdaptiveContentContrast(card, contrastStart, contrastEnd, useBlur, vis);
                }
            } else {
                tagCardGifSurface(findEnclosingNowBarCard(blurView), null, null);
                NeonBorderController.detach(blurView);
                Object applied = InstanceTags.get(blurView, "nb_genui_blur_applied");
                if (Boolean.TRUE.equals(applied)) {
                    InstanceTags.set(blurView, "nb_genui_blur_applied", Boolean.FALSE);
                    InstanceTags.set(blurView, "nb_restoring_blur", Boolean.TRUE);
                    try {
                        CapsuleStyle.restoreElevation(blurView);
                        restoreGradientIfNeeded(blurView);
                        blurView.setBackground(null);
                        Object styleBox = InstanceTags.get(blurView, "nb_genui_stylebox");
                        Object baseStyle = InstanceTags.get(blurView, "nb_genui_style");
                        if (styleBox != null && baseStyle != null) {
                            ReflectionCache.callMethod(styleBox, "updateBlur", blurView, blurView.getContext(), baseStyle);
                        } else {
                            clearBlurInfo(blurView);
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        InstanceTags.set(blurView, "nb_restoring_blur", Boolean.FALSE);
                    }
                }
            }
        } catch (Throwable t) {
            logWarn("applyOrRestoreGenUiBlurView error: " + t.getMessage());
        }
    }

    private static void ensureGenUiAttachListener(View view, final boolean isBlurNode) {
        if (view == null) return;
        if (Boolean.TRUE.equals(InstanceTags.get(view, "nb_genui_attach_listener"))) {
            return;
        }
        View.OnAttachStateChangeListener listener = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                if (isBlurNode) {
                    applyOrRestoreGenUiBlurView(v);
                } else {
                    applyOrRestoreGenUiGuidingView(v);
                }
                View card = findEnclosingNowBarCard(v);
                if (card != null) {
                    requestCardUpdate(card);
                }
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                if (!isBlurNode) return;
                Handler h = getMainHandler();
                if (h == null) return;
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        List<View> glSnapshot;
                        synchronized (ACTIVE_GENUI_GUIDING_VIEWS) {
                            glSnapshot = new ArrayList<>(ACTIVE_GENUI_GUIDING_VIEWS);
                        }
                        for (View gv : glSnapshot) {
                            if (gv != null && gv.isAttachedToWindow()) {
                                applyOrRestoreGenUiGuidingView(gv);
                                View card = findEnclosingNowBarCard(gv);
                                if (card != null) {
                                    requestCardUpdate(card);
                                }
                            }
                        }
                    }
                });
            }
        };
        InstanceTags.set(view, "nb_genui_attach_listener", Boolean.TRUE);
        InstanceTags.set(view, "nb_genui_attach_obj", listener);
        view.addOnAttachStateChangeListener(listener);
    }

    private static void cleanupGenUiAttachListeners(Set<View> views) {
        if (views == null) return;
        List<View> snapshot;
        synchronized (views) {
            snapshot = new ArrayList<>(views);
        }
        for (View v : snapshot) {
            if (v == null) continue;
            Object obj = InstanceTags.get(v, "nb_genui_attach_obj");
            if (obj instanceof View.OnAttachStateChangeListener) {
                try {
                    v.removeOnAttachStateChangeListener((View.OnAttachStateChangeListener) obj);
                } catch (Throwable ignored) {}
            }
            InstanceTags.set(v, "nb_genui_attach_obj", null);
            InstanceTags.set(v, "nb_genui_attach_listener", null);
        }
    }

    private static boolean hasActiveAttachedView(Set<View> trackedViews, View rootCard) {
        List<View> snapshot;
        synchronized (trackedViews) {
            snapshot = new ArrayList<>(trackedViews);
        }
        for (View v : snapshot) {
            if (v == null || !OneUiBlurSpec.isSurfaceEffectivelyVisible(
                    v.isAttachedToWindow(), v.getVisibility(), v.getAlpha())) {
                continue;
            }
            if (rootCard == null || findEnclosingNowBarCard(v) == rootCard) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasActiveGenUiBlurViewForCard(View rootCard) {
        return hasActiveAttachedView(ACTIVE_GENUI_BLUR_VIEWS, rootCard);
    }

    private static boolean hasAnyAttachedGenUiView() {
        return hasActiveAttachedView(ACTIVE_GENUI_BLUR_VIEWS, null)
                || hasActiveAttachedView(ACTIVE_GENUI_GUIDING_VIEWS, null);
    }

    private static void applyOrRestoreGenUiGuidingView(View glView) {
        if (glView == null) return;
        try {
            boolean shouldCustom = shouldCustomizeCatBrief() && isBriefViewCollapsed(glView);
            if (shouldCustom) {
                ConfigManager.Config cfg = sConfig;
                View card = findEnclosingNowBarCard(glView);
                float vis = resolveBriefVisibility(glView, cfg != null && cfg.isImageActiveForCategory(ConfigManager.CAT_BRIEF));
                boolean shouldAnim = computeShouldAnimateCard(card, glView, vis);
                ImageStyleSpec imgSpec = resolveImageStyleForCategory(
                        cfg, ConfigManager.CAT_BRIEF, glView.getContext(), card != null ? card : glView, card == null, glView, shouldAnim);
                boolean isImageMode = (imgSpec != null);
                if (isImageMode) {
                    sLastBriefImageContrastArgb = imgSpec.contrastArgb;
                }
                boolean useBlur = !isImageMode && (cfg != null && cfg.styleMode == ConfigManager.STYLE_BLUR);
                int targetArgb = isImageMode ? imgSpec.domColor
                        : (useBlur ? resolveBlurTargetArgbForCategory(ConfigManager.CAT_BRIEF)
                                   : resolveTargetArgbForCategory(ConfigManager.CAT_BRIEF));
                int[] grad = isImageMode ? null
                        : (useBlur ? cfg.resolveBlurGradientArgbForCategory(ConfigManager.CAT_BRIEF)
                                   : (cfg != null ? cfg.resolveGradientArgbForCategory(ConfigManager.CAT_BRIEF) : null));
                boolean gradVertical = !isImageMode && cfg != null && cfg.resolveGradientVerticalForCategory(ConfigManager.CAT_BRIEF);
                int blurRadiusPx = useBlur ? resolveConfiguredBlurRadiusPx(cfg) : 0;
                boolean neonActive = (cfg != null && cfg.masterEnabled && cfg.neonEnabled
                        && vis > 0.005f && (card == null || isCollapsedLockscreenCapsule(card)));
                float density = glView.getContext().getResources().getDisplayMetrics().density;
                float cornerPx = 34.0f * (density > 0f ? density : 3.0f);

                InstanceTags.set(glView, "nb_genui_gl_applied", Boolean.TRUE);

                // Stop Samsung's opaque RuntimeShader on GuidingLightEffectLayout so our solid or blur pill shows cleanly.
                if (Build.VERSION.SDK_INT >= 31) {
                    try {
                        glView.setRenderEffect(null);
                    } catch (Throwable ignored) {}
                }
                try {
                    Object gle = ReflectionCache.getFieldValue(glView, "guidingLightEffect");
                    if (gle != null) {
                        ReflectionCache.callMethod(gle, "j");
                    }
                } catch (Throwable ignored) {}

                // GenUIRenderer skips StyleBox.Blur when strokeStyle is "without_stroke" on GuidingLight pills,
                // leaving GuidingLightEffectLayout (glView) as the ONLY Android View for the Now Brief capsule.
                // When a separate StyleBox.Blur sibling view is attached, blurView handles all modes cleanly.
                boolean hasBlurSibling = hasActiveGenUiBlurViewForCard(card);
                if (hasBlurSibling) {
                    if (card != null && InstanceTags.get(card, "nb_gif_surface") == glView) {
                        tagCardGifSurface(card, null, null);
                    }
                    NeonBorderController.detach(glView);
                    glView.setAlpha(0.0f);
                    CapsuleStyle.transparent(glView);
                } else {
                    glView.setAlpha(1.0f);
                    tagCardGifSurface(card, (isImageMode && imgSpec.animated) ? glView : null,
                            (isImageMode && imgSpec.animated) ? "genui_gl" : null);
                    boolean drawBorderFg = !neonActive && (activeAdapter().resolveBorderStrokeView(card) == null);
                    applyResolvedSurfaceStyle(glView, imgSpec, targetArgb, useBlur, blurRadiusPx, cornerPx, grad, gradVertical, vis, drawBorderFg);
                    syncNeonBorderForCard(card, glView, cornerPx, targetArgb, vis, neonActive);
                }
            } else {
                tagCardGifSurface(findEnclosingNowBarCard(glView), null, null);
                NeonBorderController.detach(glView);
                Object applied = InstanceTags.get(glView, "nb_genui_gl_applied");
                if (Boolean.TRUE.equals(applied)) {
                    InstanceTags.set(glView, "nb_genui_gl_applied", Boolean.FALSE);
                    CapsuleStyle.restoreElevation(glView);
                    glView.setAlpha(1.0f);
                    restoreGradientIfNeeded(glView);
                    glView.setBackground(null);
                    clearBlurInfo(glView);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static Boolean readNativeExpandedState(View card) {
        if (card == null) return null;
        Object direct = callMethodNoArgs(card, "isExpanded");
        if (direct instanceof Boolean) return (Boolean) direct;
        Object getter = callMethodNoArgs(card, "getExpanded");
        if (getter instanceof Boolean) return (Boolean) getter;
        HookMap map = sHookMap;
        if (map != null && map.baseExpandField != null) {
            Boolean resolved = NowBarCardAdapter.getBooleanField(card, map.baseExpandField);
            if (resolved != null) return resolved;
        }
        return activeAdapter().readExpandedFallback(card);
    }

    private static boolean isCardExpanded(View card) {
        if (card == null) return false;
        Boolean nativeExp = readNativeExpandedState(card);
        if (Boolean.TRUE.equals(nativeExp)) {
            return true;
        }
        if (card.getClass().getName().endsWith("NowBarBatteryCardView")) {
            View expandRoot = activeAdapter().resolveExpandRootView(card);
            if (expandRoot != null
                    && expandRoot.getVisibility() == View.VISIBLE
                    && (expandRoot.getAlpha() > 0.05f || expandRoot.getHeight() > 0)) {
                return true;
            }
        }
        if (nativeExp != null) {
            return nativeExp;
        }
        Object tracked = InstanceTags.get(card, "nb_expanded");
        if (tracked instanceof Boolean) {
            return (Boolean) tracked;
        }
        return false;
    }

    private static void handleExpandTransition(View card, Boolean nextExpanded, boolean beforeCall) {
        if (card == null) return;
        if (nextExpanded != null) {
            InstanceTags.set(card, "nb_expanded", nextExpanded);
        }
        if (Boolean.TRUE.equals(nextExpanded)) {
            restoreBuriedCardContentIfNeeded(card);
            CapsuleStyle.setImageAnimationActive(card, false);
            CapsuleStyle.setImageAnimationActive(resolveStandardWakeSurface(card), false);
            detachNeonBorderForCard(card);
            if (MediaLyricsController.isInitialized()) {
                MediaLyricsController.getInstance().onCardDetached(card);
            }
            if (card.getClass().getName().endsWith("NowBarMediaCardView")) {
                restoreMediaForegroundVisibility(card);
                CapsuleStyle.setImageAnimationActive(activeAdapter().resolveMediaPillSurface(card), false);
            }
        }
        if (beforeCall) {
            if (isCollapsedLockscreenCapsule(card)) {
                syncOrKeepMediaOnTransition(card);
            } else {
                keepExpandedMediaBackdropIfNeeded(card);
            }
            return;
        }
        armWakeTransitionWatch(1200L);
        syncOrKeepMediaOnTransition(card);
        requestCardUpdate(card);
        if (Boolean.FALSE.equals(nextExpanded)) {
            syncAllCapsuleAnimations();
        }
        if (card.getClass().getName().endsWith("NowBarMediaCardView") && !isCollapsedLockscreenCapsule(card)) {
            captureExpandedTreeDiagnosticsDelayed(card);
        }
    }

    private static int getCardStateValue(View card) {
        if (card == null) return 0;
        Object stateObj = callMethodNoArgs(card, "getCardState");
        if (stateObj instanceof Integer) {
            return (Integer) stateObj;
        }
        Object tracked = InstanceTags.get(card, "nb_card_state");
        if (tracked instanceof Integer) {
            return (Integer) tracked;
        }
        return activeAdapter().readCardStateFallback(card);
    }

    private static boolean isCardInSettingMode(View card) {
        return getCardStateValue(card) == 2;
    }

    /**
     * Checks if the NowBar capsule is currently in its small/collapsed state on the Lockscreen
     * (!isExpanded, cardState == 0). Keeps style pre-applied at all times (including screen-off/AOD)
     * so that upon screen-on it appears instantly with 0 ms delay.
     */
    private static boolean isCollapsedLockscreenCapsule(View card) {
        return card != null && !isCardExpanded(card) && getCardStateValue(card) == 0;
    }

    private static boolean shouldKeepExpandedMediaBackdropTransparent(View card) {
        return card != null
                && card.getClass().getName().endsWith("NowBarMediaCardView")
                && shouldCustomizeCatMedia()
                && !isCardInSettingMode(card);
    }

    private static void syncMediaSurfaceProtection(View card) {
        if (card == null || !card.getClass().getName().endsWith("NowBarMediaCardView")) return;
        NowBarCardAdapter adapter = activeAdapter();
        View p1 = adapter.resolveMediaPillSurface(card);
        View o1 = adapter.resolveMediaBackdropSurface(card);
        View t1 = adapter.resolveMediaSettingBgSurface(card);
        boolean active = shouldCustomizeCatMedia() && !isCardInSettingMode(card);
        if (active) {
            if (o1 != null) MEDIA_BACKDROP_SURFACES.add(o1);
            if (t1 != null) MEDIA_BACKDROP_SURFACES.add(t1);
            if (p1 != null) MEDIA_PILL_SURFACES.add(p1);
        } else {
            if (o1 != null) MEDIA_BACKDROP_SURFACES.remove(o1);
            if (t1 != null) MEDIA_BACKDROP_SURFACES.remove(t1);
            if (p1 != null) MEDIA_PILL_SURFACES.remove(p1);
        }
    }

    private static void clearBackdropSurface(View surface, boolean aodHidden) {
        if (surface == null) return;
        if (Build.VERSION.SDK_INT >= 23 && surface.getForeground() != null) {
            surface.setForeground(null);
        }
        clearBlurInfo(surface);
        if (aodHidden) {
            CapsuleStyle.transparent(surface);
        } else {
            CapsuleStyle.restoreGradient(surface);
            if (surface.getBackgroundTintList() != null) {
                surface.setBackgroundTintList(null);
            }
            android.graphics.drawable.Drawable bg = surface.getBackground();
            if (bg instanceof android.graphics.drawable.GradientDrawable
                    || bg instanceof android.graphics.drawable.ColorDrawable) {
                surface.setBackground(null);
            }
            CapsuleStyle.setElevationScale(surface, 0f);
            setCardBackgroundColor(surface, Color.TRANSPARENT);
        }
    }

    private static void keepExpandedMediaBackdropIfNeeded(View card) {
        if (!shouldKeepExpandedMediaBackdropTransparent(card)) return;
        if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_applying"))
                || Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))) {
            return;
        }
        InstanceTags.set(card, "nb_applying", Boolean.TRUE);
        try {
            applyExpandedMediaBackdropClear(card);
        } finally {
            InstanceTags.set(card, "nb_applying", Boolean.FALSE);
        }
    }

    private static void applyExpandedMediaBackdropClear(View card) {
        syncMediaSurfaceProtection(card);
        if (!shouldKeepExpandedMediaBackdropTransparent(card)) return;
        NowBarCardAdapter adapter = activeAdapter();
        View v1 = adapter.resolveMediaShaderView(card);
        View w1 = adapter.resolveMediaShaderParent(card);
        View p1 = adapter.resolveMediaPillSurface(card);
        View o1 = adapter.resolveMediaBackdropSurface(card);
        View t1 = adapter.resolveMediaSettingBgSurface(card);
        if (v1 != null) v1.setAlpha(0.0f);
        if (w1 != null) w1.setAlpha(0.0f);
        if (o1 != null && p1 != null) {
            clearBackdropSurface(o1, false);
        }
        if (t1 != null) {
            clearBackdropSurface(t1, false);
        }
        if (p1 != null && !isCollapsedLockscreenCapsule(card)) {
            if (Build.VERSION.SDK_INT >= 23 && p1.getForeground() != null) {
                p1.setForeground(null);
            }
            clearBlurInfo(p1);
            setCardBackgroundColor(p1, Color.TRANSPARENT);
        }
    }

    // Native media setters can clear the backdrop inside a transition.
    // Other cards reconcile their final surfaces in the pending pre-draw callback.
    private static void syncMediaBeforeCardUpdate(View card) {
        if (card.getClass().getName().endsWith("NowBarMediaCardView")) {
            syncOrKeepMediaOnTransition(card);
        }
    }

    private static void syncOrKeepMediaOnTransition(View card) {
        if (card == null
                || Boolean.TRUE.equals(InstanceTags.get(card, "nb_applying"))
                || Boolean.TRUE.equals(InstanceTags.get(card, "nb_restoring"))) {
            return;
        }
        ConfigManager.Config cfg = sConfig;
        if (cfg == null) return;
        if (isCollapsedLockscreenCapsule(card)) {
            if (cfg.masterEnabled) {
                String catId = resolveCategoryForCard(card);
                ConfigManager.CategoryConfig catCfg = cfg.getCategory(catId);
                if (catCfg != null && catCfg.enabled) {
                    applyOrRestoreCardBackground(card);
                    return;
                }
            }
            if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_custom_applied"))) {
                applyOrRestoreCardBackground(card);
            }
            return;
        }
        if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_custom_applied"))) {
            applyOrRestoreCardBackground(card);
        } else {
            keepExpandedMediaBackdropIfNeeded(card);
            if (card.getClass().getName().endsWith("NowBarMediaCardView")) {
                captureExpandedTreeDiagnosticsIfNeeded(card);
            }
        }
    }

    private static String collectCardText(View view) {
        StringBuilder out = new StringBuilder();
        appendCardText(view, out);
        return out.toString();
    }

    private static void appendCardText(View view, StringBuilder out) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) out.append(text).append(' ');
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = Math.min(group.getChildCount(), 15);
            for (int i = 0; i < count; i++) appendCardText(group.getChildAt(i), out);
        }
    }

    private static String notificationPart(String id, int index) {
        if (id == null) return "";
        int start = 0;
        for (int i = 0; i < index; i++) {
            int separator = id.indexOf('|', start);
            if (separator < 0) return "";
            start = separator + 1;
        }
        int end = id.indexOf('|', start);
        return id.substring(start, end < 0 ? id.length() : end).toLowerCase(Locale.ROOT).trim();
    }

    private static String extractPackageFromNotiId(String id) { return notificationPart(id, 1); }
    private static String extractIdFromNotiId(String id) { return notificationPart(id, 2); }
    private static String extractTagFromNotiId(String id) { return notificationPart(id, 3); }

    private static String resolveCategoryForCard(View card) {
        if (card == null) return ConfigManager.CAT_OTHER_ONGOING;
        String clsName = card.getClass().getName();
        if (clsName.endsWith("NowBarMediaCardView")) return ConfigManager.CAT_MEDIA;
        Object item = activeAdapter().resolveCardItem(card);

        String pkg = "";
        String notiId = "";
        String notiPkg = "";
        String notiNumericId = "";
        String notiTag = "";
        String actualPkg = "";
        String nowBarKey = "";
        String primaryInfo = "";
        String secondaryInfo = "";
        String nowbarPrimaryInfo = "";
        String nowbarSecondaryInfo = "";
        int viewStyle = -1;
        boolean isCall = false;

        if (item != null) {
            Object pkgObj = callMethodNoArgs(item, "getNowBarPackage");
            if (pkgObj instanceof String) pkg = ((String) pkgObj).toLowerCase(Locale.ROOT).trim();

            Object notiIdObj = callMethodNoArgs(item, "getNotiID");
            if (notiIdObj instanceof String) {
                notiId = ((String) notiIdObj).trim();
                notiPkg = extractPackageFromNotiId(notiId);
                notiNumericId = extractIdFromNotiId(notiId);
                notiTag = extractTagFromNotiId(notiId);
            }

            Object keyObj = callMethodNoArgs(item, "getNowBarKey");
            if (keyObj instanceof String) nowBarKey = ((String) keyObj).toLowerCase(Locale.ROOT).trim();

            Object pInfoObj = callMethodNoArgs(item, "getPrimaryInfo");
            if (pInfoObj instanceof String) primaryInfo = ((String) pInfoObj).toLowerCase(Locale.ROOT).trim();

            Object sInfoObj = callMethodNoArgs(item, "getSecondaryInfo");
            if (sInfoObj instanceof String) secondaryInfo = ((String) sInfoObj).toLowerCase(Locale.ROOT).trim();

            Object npInfoObj = callMethodNoArgs(item, "getNowbarPrimaryInfo");
            if (npInfoObj instanceof String) nowbarPrimaryInfo = ((String) npInfoObj).toLowerCase(Locale.ROOT).trim();

            Object nsInfoObj = callMethodNoArgs(item, "getNowbarSecondaryInfo");
            if (nsInfoObj instanceof String) nowbarSecondaryInfo = ((String) nsInfoObj).toLowerCase(Locale.ROOT).trim();

            Object extraDataObj = callMethodNoArgs(item, "getExtraData");
            if (extraDataObj instanceof android.os.Bundle) {
                android.os.Bundle b = (android.os.Bundle) extraDataObj;
                String ap = b.getString("nowbar_key_actual_package_name");
                if (ap != null) actualPkg = ap.toLowerCase(Locale.ROOT).trim();
                int callType = b.getInt("nowbar_key_call_type", 0);
                if (callType == 1 || callType == 2) isCall = true;
            }

            Object styleObj = callMethodNoArgs(item, "getNowBarViewStyle");
            if (styleObj instanceof Integer) viewStyle = (Integer) styleObj;

            Object callObj = callMethodNoArgs(item, "isCall");
            if (callObj instanceof Boolean && (Boolean) callObj) isCall = true;
        }

        String cardText = collectCardText(card).toLowerCase(Locale.ROOT);
        String allMeta = (pkg + " " + notiId.toLowerCase(Locale.ROOT) + " " + notiPkg + " " + notiTag + " " + actualPkg + " "
                + nowBarKey + " " + primaryInfo + " " + secondaryInfo + " "
                + nowbarPrimaryInfo + " " + nowbarSecondaryInfo + " " + cardText).trim();

        String category;

        // 1. Media Capsule (Spotify, YouTube Music, Samsung Music, etc.)
        if (clsName.endsWith("NowBarMediaCardView") || viewStyle == 1 || (item != null && callMethodNoArgs(item, "getFaceWidgetMediaData") != null)) {
            category = ConfigManager.CAT_MEDIA;
        }
        // 2. Battery & Charging
        else if (clsName.endsWith("NowBarBatteryCardView") || viewStyle == 4 || viewStyle == 6) {
            category = ConfigManager.CAT_BATTERY;
        }
        // 3. Now Brief, Galaxy AI, Smart Suggestions, App Search
        else if (clsName.endsWith("NowBarBriefCardView")
                || clsName.endsWith("NowBarAppSearchCardView")
                || clsName.endsWith("NowBarExternalViewCardView")
                || viewStyle == 3 || viewStyle == 7 || viewStyle == 8
                || nowBarKey.contains("now_brief")
                || allMeta.contains("smartsuggestions")
                || allMeta.contains("aisuggestion")
                || allMeta.contains("brief")
                || allMeta.contains("intelligence")
                || allMeta.contains("rubin")
                || allMeta.contains("mcfds")
                || allMeta.contains("bixby")
                || allMeta.contains("gemini")
                || allMeta.contains("bard")) {
            category = ConfigManager.CAT_BRIEF;
        }
        // 4. Calls
        else if (clsName.endsWith("NowBarCallCardView") || isCall
                || notiPkg.contains("incallui") || notiPkg.contains("dialer") || notiPkg.contains("telecom")
                || actualPkg.contains("incallui") || actualPkg.contains("dialer")
                || allMeta.contains("incallui") || allMeta.contains("dialer") || allMeta.contains("llamada")) {
            category = ConfigManager.CAT_CALL;
        }
        // 5. Modes & Routines
        else if (clsName.endsWith("NowBarModeCardView") || viewStyle == 2
                || notiPkg.contains("routines") || actualPkg.contains("routines")
                || allMeta.contains("routin") || allMeta.contains("modes") || allMeta.contains("rutina")) {
            category = ConfigManager.CAT_MODES;
        }
        // 6. Flashlight (Linterna) - Matches SystemUI flashlight tag/ID 4660 or Torch/Linterna label
        else if (notiTag.contains("flashlight")
                || notiTag.contains("torch")
                || ("4660".equals(notiNumericId)
                        && ("com.android.systemui".equals(notiPkg)
                                || "com.android.systemui".equals(actualPkg)
                                || "com.android.systemui".equals(pkg)))
                || allMeta.contains("flashlight")
                || allMeta.contains("linterna")
                || allMeta.contains("torch")
                || allMeta.contains("lanterna")) {
            category = ConfigManager.CAT_FLASHLIGHT;
        }
        // 7. Voice Recorder (Grabadora de Voz / Notas de audio)
        else if (notiPkg.contains("voicenote") || notiPkg.contains("voicerecorder") || notiPkg.contains("soundrecorder")
                || actualPkg.contains("voicenote") || actualPkg.contains("voicerecorder")
                || allMeta.contains("voicenote") || allMeta.contains("voicerecorder") || allMeta.contains("soundrecorder")
                || allMeta.contains("grabadora") || allMeta.contains("grabacion") || allMeta.contains("grabación")
                || allMeta.contains("nota de voz") || allMeta.contains("voice_note")) {
            category = ConfigManager.CAT_RECORDER;
        }
        // 8. Sports, Maps & Samsung Health
        else if (nowbarPrimaryInfo.contains("sports") || nowbarPrimaryInfo.contains("commute") || nowbarPrimaryInfo.contains("finance")
                || notiPkg.contains("shealth") || notiPkg.contains("health") || notiPkg.contains("fitness") || notiPkg.contains("maps")
                || actualPkg.contains("shealth") || actualPkg.contains("health") || actualPkg.contains("maps")
                || allMeta.contains("shealth") || allMeta.contains("samsung health") || allMeta.contains("google maps")
                || allMeta.contains("sports") || allMeta.contains("navegación") || allMeta.contains("navigation")) {
            category = ConfigManager.CAT_SPORTS_MAPS_HEALTH;
        }
        // 9. Clock / Timer / Stopwatch / Alarm
        else if (notiPkg.contains("clockpackage") || notiPkg.contains("deskclock")
                || actualPkg.contains("clockpackage") || actualPkg.contains("deskclock")
                || pkg.contains("clock") || pkg.contains("reloj") || pkg.contains("timer") || pkg.contains("temporizador") || pkg.contains("cronometro") || pkg.contains("stopwatch")
                || allMeta.contains("clockpackage") || allMeta.contains("deskclock")
                || allMeta.contains("temporizador") || allMeta.contains("timer")
                || allMeta.contains("cronometro") || allMeta.contains("cronómetro") || allMeta.contains("stopwatch")
                || allMeta.contains("reloj") || allMeta.contains("alarma") || allMeta.contains("alarm")) {
            category = ConfigManager.CAT_TIMER_CLOCK;
        }
        // 10. Other Ongoing Activities (Contact cards, Interpreter, Smart View, etc.)
        else {
            category = ConfigManager.CAT_OTHER_ONGOING;
        }

        return category;
    }

    private static void applyOrRestoreCardBackground(View card) {
        if (card == null) return;
        if (Boolean.TRUE.equals(InstanceTags.get(card, "nb_applying"))) {
            return;
        }
        InstanceTags.set(card, "nb_applying", Boolean.TRUE);
        try {
            ConfigManager.Config cfg = sConfig;
            if (cfg == null || !cfg.masterEnabled || !isCollapsedLockscreenCapsule(card)) {
                restoreOriginalCardBackgroundIfNeeded(card);
                applyExpandedMediaBackdropClear(card);
                if (card.getClass().getName().endsWith("NowBarMediaCardView")
                        && (isCardExpanded(card) || isCardInSettingMode(card))) {
                    captureExpandedTreeDiagnosticsIfNeeded(card);
                }
                return;
            }
            String categoryId = resolveCategoryForCard(card);
            InstanceTags.set(card, "nb_last_category", categoryId);
            ConfigManager.CategoryConfig catCfg = cfg.getCategory(categoryId);

            if (catCfg == null || !catCfg.enabled) {
                restoreOriginalCardBackgroundIfNeeded(card);
                return;
            }

            String clsName = card.getClass().getName();
            boolean isImageModeCfg = cfg.isImageActiveForCategory(categoryId);
            float vis = getCardEffectiveVisibility(card, isImageModeCfg);
            View animOwnerSurface = isImageModeCfg ? resolveAnimOwnerSurface(card, clsName) : null;
            boolean shouldAnim = isImageModeCfg && cfg.isImageAnimatedForCategory(categoryId)
                    && computeShouldAnimateCard(card, animOwnerSurface, vis);
            ImageStyleSpec imgSpec = resolveImageStyleForCategory(
                    cfg, categoryId, card.getContext(), card, false, animOwnerSurface, shouldAnim);
            boolean isImageMode = (imgSpec != null);
            if (isImageMode && imgSpec.animated && animOwnerSurface != null) {
                tagCardGifSurface(card, animOwnerSurface, "card");
            } else {
                tagCardGifSurface(card, null, null);
            }
            NowBarCardAdapter adapter = activeAdapter();
            float radius = adapter.resolveCardRadius(card, 100.0f);
            if (radius <= 0f) radius = 100.0f;
            InstanceTags.set(card, "nb_custom_applied", Boolean.TRUE);
            boolean useBlur = !isImageMode && (cfg.styleMode == ConfigManager.STYLE_BLUR);
            int targetArgb = isImageMode ? imgSpec.domColor
                    : (useBlur ? resolveBlurTargetArgbForCategory(categoryId)
                               : resolveTargetArgbForCategory(categoryId));
            int[] grad = isImageMode ? null
                    : (useBlur ? cfg.resolveBlurGradientArgbForCategory(categoryId)
                               : cfg.resolveGradientArgbForCategory(categoryId));
            boolean gradVertical = !isImageMode && cfg.resolveGradientVerticalForCategory(categoryId);
            int blurRadiusPx = useBlur ? resolveConfiguredBlurRadiusPx(cfg) : 0;
            boolean neonActive = cfg.neonEnabled && vis > 0.005f;
            int borderTint = isImageMode ? imgSpec.domColor : 0;
            applyBorderStroke(
                    card,
                    !neonActive && (useBlur || isImageMode) && vis > 0.005f,
                    radius,
                    neonActive ? 0.0f : vis,
                    borderTint);
            int contrastStart = isImageMode ? imgSpec.contrastArgb
                    : ((grad != null && grad.length >= 2) ? grad[0] : targetArgb);
            int contrastEnd = isImageMode ? imgSpec.contrastArgb
                    : ((grad != null && grad.length >= 2) ? grad[1] : targetArgb);
            applyAdaptiveContentContrast(
                    card, contrastStart, contrastEnd, useBlur, vis);

            boolean aodHiddenMode = cfg.hideBgOnAod && vis <= 0.005f;
            sLastCardSummary = "cat=" + categoryId
                    + " vis=" + String.format(Locale.US, "%.2f", vis)
                    + (isImageMode
                        ? (" img=true scrim=" + imgSpec.scrimPercent + "%")
                        : (" blur=" + useBlur))
                    + (useBlur ? (" blurPx=" + blurRadiusPx) : "")
                    + " hideAod=" + cfg.hideBgOnAod
                    + " cls=" + card.getClass().getSimpleName();
            if (aodHiddenMode) {
                sLastAodSummary = sLastCardSummary;
            } else if (vis >= 0.995f) {
                sLastLockSummary = sLastCardSummary;
            }

            boolean drawBorderInFg = !neonActive && (adapter.resolveBorderStrokeView(card) == null);
            if (clsName.endsWith("NowBarMediaCardView")) {
                applyToMediaCard(card, imgSpec, isImageMode, useBlur, blurRadiusPx, targetArgb, grad, gradVertical, radius, vis, neonActive, drawBorderInFg);
            } else {
                applyToStandardCard(card, imgSpec, isImageMode, useBlur, blurRadiusPx, targetArgb, grad, gradVertical, clsName, radius, vis, neonActive, drawBorderInFg);
            }
            ViewParent cardParent = card.getParent();
            if (isCardStackContainer(cardParent)) {
                requestStackNeonRefresh((ViewGroup) cardParent);
            }
            captureTreeDiagnosticsIfNeeded(card, aodHiddenMode, vis);
        } catch (Throwable t) {
            logWarn("applyOrRestoreCardBackground error: " + t.getMessage());
        } finally {
            InstanceTags.set(card, "nb_applying", Boolean.FALSE);
        }
    }

    private static void applyToMediaCard(
            View card, ImageStyleSpec imgSpec, boolean isImageMode, boolean useBlur,
            int blurRadiusPx, int targetArgb, int[] grad, boolean gradVertical, float radius, float vis,
            boolean neonActive, boolean drawBorderInFg) {
        if (Build.VERSION.SDK_INT >= 23) {
            card.setForeground(null);
        }
        syncMediaSurfaceProtection(card);
        NowBarCardAdapter adapter = activeAdapter();
        View p1 = adapter.resolveMediaPillSurface(card);
        View o1 = adapter.resolveMediaBackdropSurface(card);
        View t1 = adapter.resolveMediaSettingBgSurface(card);
        View v1 = adapter.resolveMediaShaderView(card);
        View w1 = adapter.resolveMediaShaderParent(card);

        // Hide the animated shader background while collapsed so custom color is clean,
        // without touching album art, title text, wave, or action buttons.
        if (v1 != null) {
            v1.setAlpha(0.0f);
        }
        if (w1 != null) {
            w1.setAlpha(0.0f);
        }

        // o1 (nowbar_cardview_background) holds expanded card dimensions in NowBarMediaCardView.
        // Always keep it and t1 transparent & elevation-free when p1 exists; otherwise o1 is fallback pill surface.
        if (o1 != null && p1 != null) {
            clearBackdropSurface(o1, vis <= 0.005f);
        }
        if (t1 != null) {
            clearBackdropSurface(t1, vis <= 0.005f);
        }

        View mediaTarget = p1 != null ? p1 : o1;
        if (mediaTarget != null) {
            if (Build.VERSION.SDK_INT >= 23 && (vis <= 0.005f || !useBlur)) {
                mediaTarget.setForeground(null);
            }
            applyResolvedSurfaceStyle(mediaTarget, imgSpec, targetArgb, useBlur, blurRadiusPx, radius, grad, gradVertical, vis, drawBorderInFg);
        }
        int neonBaseColor = isImageMode ? imgSpec.domColor : targetArgb;
        syncNeonBorderForCard(card, mediaTarget, radius, neonBaseColor, vis, neonActive);
        int lyricsTextColor = (grad != null && grad.length >= 2)
                ? (OneUiBlurSpec.needsDarkForeground(grad[0], grad[1], useBlur)
                    ? OneUiBlurSpec.DARK_CONTENT_COLOR : Color.WHITE)
                : (OneUiBlurSpec.needsDarkForeground(neonBaseColor, neonBaseColor, useBlur)
                    ? OneUiBlurSpec.DARK_CONTENT_COLOR : Color.WHITE);
        float neonInsetPx = 0f;
        int lyricsAccent = LyricsBackgroundRenderer.resolveContrastingNeonTint(
                neonBaseColor, neonBaseColor, lyricsTextColor);
        if (neonActive && sConfig != null) {
            float d = 3.0f;
            try { d = card.getResources().getDisplayMetrics().density; } catch (Throwable ignored) {}
            neonInsetPx = NeonBorderSpec.clampThicknessDp(sConfig.neonThicknessDp) * Math.max(1f, d);
            int[] neonPal = sConfig.resolveNeonPalette(neonBaseColor);
            if (neonPal != null && neonPal.length > 0) {
                lyricsAccent = LyricsBackgroundRenderer.resolveContrastingNeonTint(
                        neonPal[0], neonBaseColor, lyricsTextColor);
            }
        }
        syncMediaLyricsForCard(card, mediaTarget, radius, lyricsTextColor, lyricsAccent, neonInsetPx, vis);
        ConfigManager.Config mediaCfg = sConfig;
        boolean sessionActive = MediaLyricsController.isInitialized()
                && MediaLyricsController.getInstance().isLyricsSessionActive(card);
        boolean instPause = MediaLyricsController.isInitialized()
                && MediaLyricsController.getInstance().isInstrumentalPauseActive(card);
        boolean isAod = computeRawCardAodProgress(card) > 0.01f;
        applyMediaForegroundVisibility(
                card,
                shouldHideMediaTitle(mediaCfg, sessionActive, instPause, isAod),
                shouldHideMediaControls(mediaCfg, sessionActive, isAod));
        syncResidualAodContainers(card, vis <= 0.005f, p1, o1);
    }

    private static void applyMediaForegroundVisibility(
            View card, boolean hideTitle, boolean hideControls) {
        if (card == null) return;
        // AOD safeguard: never hide title/controls while AOD is active
        if (computeRawCardAodProgress(card) > 0.01f) {
            hideTitle = false;
            hideControls = false;
        }
        View normalRoot = findViewByEntryName(card, "normal_content_rootview");
        if (normalRoot == null) {
            normalRoot = findViewByEntryName(card, "normal_content_childview");
        }
        if (normalRoot == null) return;

        View titleView = findViewByEntryName(normalRoot, "stack_card_main_text");
        syncSingleMediaForegroundView(
                titleView, hideTitle, "nb_media_title_hidden", "nb_orig_media_title_vis", true);

        View controlsView = findViewByEntryName(normalRoot, "action_button_container");
        syncSingleMediaForegroundView(
                controlsView, hideControls, "nb_media_controls_hidden", "nb_orig_media_controls_vis", false);

        View hTitleView = findViewByEntryName(normalRoot, "stack_card_main_horizontal_text");
        syncSingleMediaForegroundView(
                hTitleView, hideTitle, "nb_media_htitle_hidden", "nb_orig_media_htitle_vis", true);

        View hControlsView = findViewByEntryName(normalRoot, "action_horizontal_container");
        syncSingleMediaForegroundView(
                hControlsView, hideControls, "nb_media_hcontrols_hidden", "nb_orig_media_hcontrols_vis", false);
    }

    private static void restoreMediaForegroundVisibility(View card) {
        applyMediaForegroundVisibility(card, false, false);
    }

    private static void syncSingleMediaForegroundView(
            View target, boolean hide, String flagKey, String origVisKey, boolean smoothFadeOnShow) {
        if (target == null) return;
        boolean wasHidden = Boolean.TRUE.equals(InstanceTags.get(target, flagKey));
        if (hide) {
            if (!wasHidden) {
                InstanceTags.set(target, origVisKey, target.getVisibility());
                InstanceTags.set(target, flagKey, Boolean.TRUE);
            }
            if (target.getVisibility() != View.INVISIBLE) {
                target.setVisibility(View.INVISIBLE);
            }
        } else if (wasHidden) {
            Object orig = InstanceTags.get(target, origVisKey);
            int restoreVis = (orig instanceof Integer) ? (Integer) orig : View.VISIBLE;
            if (target.getVisibility() != restoreVis) {
                if (smoothFadeOnShow && restoreVis == View.VISIBLE) {
                    target.setAlpha(0f);
                    target.setVisibility(View.VISIBLE);
                    target.animate().alpha(1f).setDuration(180L).start();
                } else {
                    target.setVisibility(restoreVis);
                }
            }
            InstanceTags.set(target, origVisKey, null);
            InstanceTags.set(target, flagKey, Boolean.FALSE);
        }
    }

    private static final MediaLyricsController.Gate MEDIA_LYRICS_GATE = new MediaLyricsController.Gate() {
        @Override
        public boolean canAnimateLyrics(View card) {
            if (!sScreenOn || sUserPresent || card == null) return false;
            if (!isLockscreenInteractiveForNeon(card.getContext())) return false;
            if (!card.isAttachedToWindow() || card.getAlpha() <= 0.05f) return false;
            if (computeRawCardAodProgress(card) > 0.01f) return false;
            if (getCardAodVisibility(card) <= 0.005f) return false;
            if (isCardExpanded(card) || getCardStateValue(card) != 0) return false;
            return isFrontmostInStack(card);
        }

        @Override
        public String resolvePackageHint(View card) {
            if (card == null) return "";
            Object item = activeAdapter().resolveCardItem(card);
            if (item != null) {
                Object pkg = callMethodNoArgs(item, "getNowBarPackage");
                if (pkg instanceof String) return (String) pkg;
            }
            return "";
        }

        @Override
        public void onTemporaryTitleVisibilityChanged(View card, boolean showTitle) {
            // Superseded by onForegroundStateChanged; kept for interface compatibility
        }

        @Override
        public void onForegroundStateChanged(
                View card, boolean lyricsSessionActive, boolean instrumentalPauseActive) {
            ConfigManager.Config cfg = sConfig;
            boolean isAod = (card != null && computeRawCardAodProgress(card) > 0.01f);
            applyMediaForegroundVisibility(
                    card,
                    shouldHideMediaTitle(cfg, lyricsSessionActive, instrumentalPauseActive, isAod),
                    shouldHideMediaControls(cfg, lyricsSessionActive, isAod));
        }

        @Override
        public void onPlaybackStateChanged(boolean playing) {
            refreshLockscreenTimeout();
        }
    };

    static boolean shouldHideMediaTitle(
            ConfigManager.Config cfg, boolean lyricsSessionActive, boolean instrumentalPauseActive, boolean isAod) {
        if (cfg == null || !cfg.masterEnabled || !cfg.lyricsEnabled || isAod || !cfg.hideMediaTitle) {
            return false;
        }
        if (!lyricsSessionActive) {
            return false;
        }
        return !(instrumentalPauseActive && cfg.lyricsShowTitleOnInstrumental);
    }

    static boolean shouldHideMediaControls(
            ConfigManager.Config cfg, boolean lyricsSessionActive, boolean isAod) {
        if (cfg == null || !cfg.masterEnabled || !cfg.lyricsEnabled || isAod || !cfg.hideMediaControls) {
            return false;
        }
        return lyricsSessionActive;
    }

    static long computeExtendedLockscreenTimeoutMs(
            long baseMs, ConfigManager.Config cfg, boolean mediaPlaying, boolean powerSaveMode) {
        if (cfg == null || !cfg.masterEnabled || !cfg.extendLockscreenTimeout) {
            return baseMs;
        }
        if (powerSaveMode || baseMs <= LOCKSCREEN_POWER_SAVE_MAX_MS || baseMs >= LOCKSCREEN_LIVE_DEMO_MIN_MS) {
            return baseMs;
        }
        if (cfg.extendLockscreenTimeoutOnlyWithMedia && !mediaPlaying) {
            return baseMs;
        }
        return baseMs + LOCKSCREEN_TIMEOUT_EXTENSION_MS;
    }

    private static boolean isDevicePowerSaveMode(Context ctx) {
        if (ctx == null) return false;
        try {
            Object pm = ctx.getSystemService(Context.POWER_SERVICE);
            if (pm instanceof PowerManager) {
                return ((PowerManager) pm).isPowerSaveMode();
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isMediaCurrentlyPlaying(Context ctx) {
        if (MediaLyricsController.isInitialized()) {
            return MediaLyricsController.getInstance().isMediaPlaying();
        }
        if (ctx != null) {
            try {
                Object am = ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am instanceof AudioManager) {
                    return ((AudioManager) am).isMusicActive();
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static Context resolveTimeoutHelperContext(Object helper) {
        if (sSysUiContext != null) return sSysUiContext;
        if (helper == null) return null;
        try {
            Field f = helper.getClass().getDeclaredField("context");
            f.setAccessible(true);
            Object v = f.get(helper);
            if (v instanceof Context) return (Context) v;
        } catch (Throwable ignored) {}
        return null;
    }

    private static void hookLockscreenTimeout(ClassLoader cl) {
        if (cl == null || sLockscreenTimeoutHooked) return;
        if (sProcessName != null && !sProcessName.isEmpty() && !"com.android.systemui".equals(sProcessName)) {
            return;
        }
        try {
            Class<?> helperCls = cl.loadClass(
                    "com.android.systemui.shade.SecNotificationShadeWindowControllerHelperImpl");
            Method getTimeoutMethod = helperCls.getDeclaredMethod("getUserActivityTimeout");
            Method updateTimeoutMethod = helperCls.getDeclaredMethod("updateUserActivityTimeout", boolean.class);
            updateTimeoutMethod.setAccessible(true);
            sUpdateUserActivityTimeoutMethod = updateTimeoutMethod;

            XposedInterface.HookHandle h1 = hookExecutable(getTimeoutMethod, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object helper = chain.getThisObject();
                    if (helper != null) {
                        sTimeoutHelperRef = new WeakReference<>(helper);
                    }
                    Object res = chain.proceed();
                    if (!(res instanceof Long)) {
                        return res;
                    }
                    long baseMs = (Long) res;
                    Context ctx = resolveTimeoutHelperContext(helper);
                    boolean powerSave = isDevicePowerSaveMode(ctx);
                    boolean mediaPlaying = isMediaCurrentlyPlaying(ctx);
                    return computeExtendedLockscreenTimeoutMs(baseMs, sConfig, mediaPlaying, powerSave);
                }
            });
            hookExecutable(updateTimeoutMethod, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object helper = chain.getThisObject();
                    if (helper != null) {
                        sTimeoutHelperRef = new WeakReference<>(helper);
                    }
                    return chain.proceed();
                }
            });
            if (h1 != null) {
                sLockscreenTimeoutHooked = true;
                sLockscreenTimeoutHookStatus = "OK";
                logInfo("Lockscreen.timeoutHook: OK");
            } else {
                sLockscreenTimeoutHookStatus = "FAILED: hookExecutable null";
            }
        } catch (ClassNotFoundException ignored) {
            // ClassLoader without SystemUI shade classes (e.g. plugin sub-loader)
        } catch (Throwable t) {
            sLockscreenTimeoutHookStatus = "FAILED: " + t.getClass().getSimpleName();
            logWarn("Lockscreen.timeoutHook failed: " + t.getMessage());
        }
    }

    static void refreshLockscreenTimeout() {
        if (!"com.android.systemui".equals(sProcessName)) return;
        Handler h = getMainHandler();
        if (h == null) return;
        h.post(new Runnable() {
            @Override
            public void run() {
                Object helper = sTimeoutHelperRef.get();
                Method m = sUpdateUserActivityTimeoutMethod;
                if (helper == null || m == null) return;
                try {
                    m.invoke(helper, Boolean.FALSE);
                } catch (Throwable ignored) {}
            }
        });
    }

    private static Object findEnumConstantByName(Class<?> enumCls, String name) {
        if (enumCls == null || name == null) return null;
        Object[] constants = enumCls.getEnumConstants();
        if (constants == null) return null;
        for (Object c : constants) {
            if (c instanceof Enum && name.equals(((Enum<?>) c).name())) {
                return c;
            }
        }
        return null;
    }

    private static void hookLockscreenChargingIndication(ClassLoader cl) {
        if (cl == null || sChargingIndicationHooked) return;
        if (sProcessName != null && !sProcessName.isEmpty() && !"com.android.systemui".equals(sProcessName)) {
            return;
        }
        try {
            Class<?> policyCls = cl.loadClass("com.android.systemui.statusbar.KeyguardSecIndicationPolicy");
            Class<?> posCls = cl.loadClass("com.android.systemui.statusbar.IndicationPosition");
            Class<?> typeCls = cl.loadClass("com.android.systemui.statusbar.IndicationEventType");
            sIndicationPosDefault = findEnumConstantByName(posCls, "DEFAULT");
            sIndicationPosUpper = findEnumConstantByName(posCls, "UPPER");
            sIndicationTypeBattery = findEnumConstantByName(typeCls, "BATTERY");
            sIndicationTypeBatteryResting = findEnumConstantByName(typeCls, "BATTERY_RESTING");

            Method addMethod = policyCls.getDeclaredMethod(
                    "addIndicationEvent",
                    posCls, typeCls, CharSequence.class, android.content.res.ColorStateList.class,
                    long.class, boolean.class);
            addMethod.setAccessible(true);
            sAddIndicationEventMethod = addMethod;

            Method removeMethod = policyCls.getDeclaredMethod("removeIndicationEvent", posCls, typeCls);
            removeMethod.setAccessible(true);
            sRemoveIndicationEventMethod = removeMethod;

            XposedInterface.HookHandle hAdd = hookExecutable(addMethod, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object policy = chain.getThisObject();
                    if (policy != null) {
                        sIndicationPolicyRef = new WeakReference<>(policy);
                    }
                    if (sInIndicationSync) {
                        return chain.proceed();
                    }
                    List<Object> args = chain.getArgs();
                    Object arg1 = argAt(args, 1);
                    String typeName = (arg1 instanceof Enum) ? ((Enum<?>) arg1).name() : null;
                    if (BatteryCapsulePolicy.isChargingIndicationEventTypeName(typeName)) {
                        if (args != null && args.size() >= 6) {
                            Object[] copy = args.toArray(new Object[0]);
                            if ("BATTERY".equals(typeName)) {
                                sLastSuppressedBatteryArgs = copy;
                            } else if ("BATTERY_RESTING".equals(typeName)) {
                                sLastSuppressedBatteryRestingArgs = copy;
                            }
                        }
                        if (BatteryCapsulePolicy.shouldSuppressLockscreenChargingIndication(
                                sConfig, sBatteryDismissedByUser)) {
                            Object arg0 = argAt(args, 0);
                            Method rm = sRemoveIndicationEventMethod;
                            if (policy != null && rm != null && arg0 != null && arg1 != null) {
                                boolean prev = sInIndicationSync;
                                sInIndicationSync = true;
                                try {
                                    rm.invoke(policy, arg0, arg1);
                                } catch (Throwable ignored) {
                                } finally {
                                    sInIndicationSync = prev;
                                }
                            }
                            return null;
                        }
                    }
                    return chain.proceed();
                }
            });

            hookExecutable(removeMethod, new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object policy = chain.getThisObject();
                    if (policy != null) {
                        sIndicationPolicyRef = new WeakReference<>(policy);
                    }
                    if (!sInIndicationSync) {
                        Object arg1 = argAt(chain.getArgs(), 1);
                        String typeName = (arg1 instanceof Enum) ? ((Enum<?>) arg1).name() : null;
                        if ("BATTERY".equals(typeName)) {
                            sLastSuppressedBatteryArgs = null;
                        } else if ("BATTERY_RESTING".equals(typeName)) {
                            sLastSuppressedBatteryRestingArgs = null;
                        }
                    }
                    return chain.proceed();
                }
            });

            if (hAdd != null) {
                sChargingIndicationHooked = true;
                sChargingIndicationHookStatus = "OK";
                logInfo("Lockscreen.chargingIndicationHook: OK");
            }
        } catch (ClassNotFoundException ignored) {
            // ClassLoader without SystemUI keyguard classes (e.g. plugin sub-loader)
        } catch (Throwable t) {
            sChargingIndicationHookStatus = "failed:" + t.getClass().getSimpleName();
            logWarn("Lockscreen.chargingIndicationHook failed: " + t.getMessage());
        }
    }

    static void refreshLockscreenChargingIndication() {
        if (!"com.android.systemui".equals(sProcessName)) return;
        Handler h = getMainHandler();
        if (h == null) return;
        h.post(new Runnable() {
            @Override
            public void run() {
                Object policy = sIndicationPolicyRef.get();
                if (policy == null) return;
                boolean suppress = BatteryCapsulePolicy.shouldSuppressLockscreenChargingIndication(
                        sConfig, sBatteryDismissedByUser);
                boolean prev = sInIndicationSync;
                sInIndicationSync = true;
                try {
                    if (suppress) {
                        Method rm = sRemoveIndicationEventMethod;
                        if (rm != null) {
                            Object[] positions = new Object[]{sIndicationPosDefault, sIndicationPosUpper};
                            Object[] types = new Object[]{sIndicationTypeBattery, sIndicationTypeBatteryResting};
                            for (Object pos : positions) {
                                if (pos == null) continue;
                                for (Object type : types) {
                                    if (type == null) continue;
                                    try {
                                        rm.invoke(policy, pos, type);
                                    } catch (Throwable ignored) {}
                                }
                            }
                        }
                    } else if (isCurrentlyPlugged()) {
                        Method add = sAddIndicationEventMethod;
                        if (add != null) {
                            Object[] batArgs = sLastSuppressedBatteryArgs;
                            if (batArgs != null) {
                                try {
                                    add.invoke(policy, batArgs);
                                } catch (Throwable ignored) {}
                            }
                            Object[] restArgs = sLastSuppressedBatteryRestingArgs;
                            if (restArgs != null) {
                                try {
                                    add.invoke(policy, restArgs);
                                } catch (Throwable ignored) {}
                            }
                        }
                    }
                } finally {
                    sInIndicationSync = prev;
                }
            }
        });
    }

    private static void syncMediaLyricsForCard(
            View card, View mediaSurface, float radius, int baseColor, int accentColor, float neonInsetPx, float vis) {
        if (card == null || !"com.android.systemui".equals(sProcessName)) return;
        ConfigManager.Config cfg = sConfig;
        if ((cfg == null || !cfg.masterEnabled || !cfg.lyricsEnabled)
                && !MediaLyricsController.isInitialized()) {
            return;
        }
        int surfaceW = (mediaSurface != null && mediaSurface.getWidth() > 0)
                ? mediaSurface.getWidth() : card.getWidth();
        float maxLeftPx = (surfaceW > 0) ? (surfaceW * 0.45f) : Float.MAX_VALUE;
        View normalRoot = findViewByEntryName(card, "normal_content_rootview");
        View searchRoot = (normalRoot != null) ? normalRoot : card;
        float contentLeftPx = 0f;
        View stackPipIcons = findViewByEntryName(searchRoot, "stack_pip_icons_layout");
        if (stackPipIcons != null && stackPipIcons.getWidth() > 0) {
            float right = stackPipIcons.getRight();
            if (right > 0f && right < maxLeftPx) {
                contentLeftPx = right;
            }
        }
        if (contentLeftPx <= 0f) {
            View titleActions = findViewByEntryName(searchRoot, "media_card_title_actions_container");
            if (titleActions != null && titleActions.getWidth() > 0) {
                float left = titleActions.getLeft();
                if (left > 0f && left < maxLeftPx) {
                    contentLeftPx = left;
                }
            }
        }
        if (contentLeftPx <= 0f) {
            View albumArtContainer = findViewByEntryName(searchRoot, "album_art_container");
            if (albumArtContainer != null && albumArtContainer.getWidth() > 0) {
                float right = albumArtContainer.getRight();
                if (right > 0f && right < maxLeftPx) {
                    contentLeftPx = right;
                }
            }
        }
        MediaLyricsController.getInstance().sync(
                card, mediaSurface, radius, contentLeftPx, neonInsetPx,
                baseColor, accentColor, vis, cfg, MEDIA_LYRICS_GATE);
    }

    private static boolean isDistinctOverlayView(
            View overlay, View card, View cardContainer, View mpsmContainer) {
        return overlay != null
                && overlay != card
                && overlay != cardContainer
                && overlay != mpsmContainer;
    }

    private static void applyToStandardCard(
            View card, ImageStyleSpec imgSpec, boolean isImageMode, boolean useBlur,
            int blurRadiusPx, int targetArgb, int[] grad, boolean gradVertical, String clsName,
            float radius, float vis, boolean neonActive, boolean drawBorderInFg) {
        NowBarCardAdapter adapter = activeAdapter();
        View cardContainer = adapter.resolveCardContainer(card);
        View mpsmContainer = adapter.resolveMpsmContainer(card);
        View guidingBg = adapter.resolveGuidingBgView(card);
        View gradientBg = adapter.resolveGradientBgView(card);
        View outerGlow = adapter.resolveOuterGlowView(card);

        if (isDistinctOverlayView(guidingBg, card, cardContainer, mpsmContainer)) {
            guidingBg.setAlpha(0.0f);
        }
        if (isDistinctOverlayView(gradientBg, card, cardContainer, mpsmContainer)) {
            gradientBg.setAlpha(0.0f);
            gradientBg.setVisibility(View.GONE);
        }
        if (isDistinctOverlayView(outerGlow, card, cardContainer, mpsmContainer)) {
            outerGlow.setAlpha(0.0f);
        }
        if (mpsmContainer != null && (mpsmContainer.getVisibility() == View.VISIBLE || vis <= 0.005f)) {
            STANDARD_CARD_SURFACES.add(mpsmContainer);
            applyResolvedSurfaceStyle(mpsmContainer, imgSpec, targetArgb, useBlur, blurRadiusPx, radius, grad, gradVertical, vis, drawBorderInFg);
        }
        if (cardContainer != null) {
            STANDARD_CARD_SURFACES.add(cardContainer);
            applyResolvedSurfaceStyle(cardContainer, imgSpec, targetArgb, useBlur, blurRadiusPx, radius, grad, gradVertical, vis, drawBorderInFg);
        }
        syncResidualAodContainers(card, vis <= 0.005f, cardContainer, mpsmContainer);

        if (clsName.endsWith("NowBarBatteryCardView")) {
            // Subtle progress fill alpha so the user's chosen capsule background color dominates cleanly
            // and fades to 0 in transparent AOD mode.
            View progressBar = adapter.resolveBatteryProgressBar(card);
            if (progressBar != null) {
                progressBar.setAlpha(vis <= 0.005f ? 0.0f : (0.28f * vis));
            }
        } else if (clsName.endsWith("NowBarOngoingCardView")) {
            // Ensure normal_text_container and chronometer view remain visible (alpha 1.0)
            View normalTextContainer = adapter.resolveNormalTextContainer(card);
            if (normalTextContainer != null && normalTextContainer.getAlpha() < 1.0f) {
                normalTextContainer.setAlpha(1.0f);
            }
            View chronometerView = adapter.resolveChronometerView(card);
            if (chronometerView != null && chronometerView.getAlpha() < 1.0f) {
                chronometerView.setAlpha(1.0f);
            }

            // Hide AI Nudge & AI Presence shader overlays while collapsed so custom color is clean
            View nudgeContainer = adapter.resolveNudgeContainer(card);
            View aiPresenceContainer = adapter.resolveAiPresenceContainer(card);
            View aiPresenceView = adapter.resolveAiPresenceView(card);
            if (nudgeContainer != null) nudgeContainer.setAlpha(0.0f);
            if (aiPresenceContainer != null) aiPresenceContainer.setAlpha(0.0f);
            if (aiPresenceView != null) {
                try {
                    aiPresenceView.animate().cancel();
                } catch (Throwable ignored) {}
                aiPresenceView.setAlpha(0.0f);
            }
        } else if (clsName.endsWith("NowBarBriefCardView")) {
            boolean foundGenUiSurface = updateChildGenUiViews(card);
            View briefBg = adapter.resolveBriefBackgroundView(card);
            if (briefBg != null) {
                try {
                    ReflectionCache.callMethod(briefBg, "setRadius", radius);
                } catch (Throwable ignored) {}
                if (vis <= 0.005f) {
                    restoreGradientIfNeeded(briefBg);
                    CapsuleStyle.transparent(briefBg);
                } else if (foundGenUiSurface) {
                    CapsuleStyle.restoreElevation(briefBg);
                    restoreGradientIfNeeded(briefBg);
                    clearBlurInfo(briefBg);
                    setCardBackgroundColor(briefBg, Color.TRANSPARENT);
                } else {
                    try {
                        ViewGroup.LayoutParams lp = briefBg.getLayoutParams();
                        int normalW = (int) adapter.resolveNormalCardWidth(card);
                        int normalH = (int) adapter.resolveNormalCardHeight(card);
                        if (lp != null && normalW > 0 && normalH > 0 && (lp.width <= 0 || lp.height <= 0)) {
                            lp.width = normalW;
                            lp.height = normalH;
                            if (lp instanceof android.widget.FrameLayout.LayoutParams) {
                                ((android.widget.FrameLayout.LayoutParams) lp).gravity = 81;
                            }
                            briefBg.setLayoutParams(lp);
                        }
                    } catch (Throwable ignored) {}
                    applyResolvedSurfaceStyle(briefBg, imgSpec, targetArgb, useBlur, blurRadiusPx, radius, grad, gradVertical, vis, drawBorderInFg);
                }
            }
            int neonBaseColor = isImageMode ? imgSpec.domColor : targetArgb;
            if (foundGenUiSurface) {
                NeonBorderController.detach(cardContainer);
                NeonBorderController.detach(briefBg);
            } else {
                View briefTarget = briefBg != null ? briefBg : cardContainer;
                syncNeonBorderForCard(card, briefTarget, radius, neonBaseColor, vis, neonActive);
            }
            return;
        }
        View stdNeonTarget = (mpsmContainer != null && mpsmContainer.getVisibility() == View.VISIBLE)
                ? mpsmContainer : cardContainer;
        int stdNeonColor = isImageMode ? imgSpec.domColor : targetArgb;
        syncNeonBorderForCard(card, stdNeonTarget, radius, stdNeonColor, vis, neonActive);
    }

    private static boolean updateChildGenUiViews(View rootCard) {
        boolean foundGenUiSurface = false;
        List<View> blurViews;
        synchronized (ACTIVE_GENUI_BLUR_VIEWS) {
            blurViews = new ArrayList<>(ACTIVE_GENUI_BLUR_VIEWS);
        }
        for (View bv : blurViews) {
            if (bv != null && bv.isAttachedToWindow() && findEnclosingNowBarCard(bv) == rootCard) {
                foundGenUiSurface = true;
                applyOrRestoreGenUiBlurView(bv);
            }
        }
        List<View> glViews;
        synchronized (ACTIVE_GENUI_GUIDING_VIEWS) {
            glViews = new ArrayList<>(ACTIVE_GENUI_GUIDING_VIEWS);
        }
        for (View gv : glViews) {
            if (gv != null && gv.isAttachedToWindow() && findEnclosingNowBarCard(gv) == rootCard) {
                foundGenUiSurface = true;
                applyOrRestoreGenUiGuidingView(gv);
            }
        }
        return foundGenUiSurface;
    }

    private static void restoreOriginalCardBackgroundIfNeeded(View card) {
        Object applied = InstanceTags.get(card, "nb_custom_applied");
        if (!Boolean.TRUE.equals(applied)) {
            return;
        }
        InstanceTags.set(card, "nb_custom_applied", Boolean.FALSE);
        InstanceTags.set(card, "nb_restoring", Boolean.TRUE);
        NowBarCardAdapter adapter = activeAdapter();
        try {
            detachNeonBorderForCard(card);
            if (MediaLyricsController.isInitialized()
                    && card != null && card.getClass().getName().endsWith("NowBarMediaCardView")) {
                MediaLyricsController.getInstance().onCardDetached(card);
            }
            if (card != null && card.getClass().getName().endsWith("NowBarMediaCardView")) {
                restoreMediaForegroundVisibility(card);
            }
            restoreBuriedCardContentIfNeeded(card);
            applyBorderStroke(card, false, 100.0f, 1.0f);
            restoreAdaptiveContentContrast(card);
            syncResidualAodContainers(card, false, null, null);
            syncMediaSurfaceProtection(card);
            String clsName = card.getClass().getName();
            if (clsName.endsWith("NowBarMediaCardView")) {
                View v1 = adapter.resolveMediaShaderView(card);
                View w1 = adapter.resolveMediaShaderParent(card);
                View p1 = adapter.resolveMediaPillSurface(card);
                View o1 = adapter.resolveMediaBackdropSurface(card);
                View t1 = adapter.resolveMediaSettingBgSurface(card);

                boolean isExpanded = isCardExpanded(card);
                boolean isNotNormal = isCardInSettingMode(card);

                if (isExpanded || isNotNormal) {
                    // The card is expanding into full widget view or opening settings.
                    // Keep the animated lighting shader hidden and foreground null so NO light rectangle flashes!
                    if (v1 != null) v1.setAlpha(0.0f);
                    if (w1 != null) w1.setAlpha(0.0f);
                    if (p1 != null) {
                        CapsuleStyle.restoreElevation(p1);
                        if (Build.VERSION.SDK_INT >= 23) {
                            p1.setForeground(null);
                        }
                        restoreGradientIfNeeded(p1);
                        if (!isNotNormal && shouldCustomizeCatMedia()) {
                            clearBlurInfo(p1);
                            setCardBackgroundColor(p1, Color.TRANSPARENT);
                        }
                    }
                    if (Build.VERSION.SDK_INT >= 23) {
                        card.setForeground(null);
                    }
                    if (!isNotNormal && shouldCustomizeCatMedia()) {
                        // Keep o1 and t1 transparent & elevation-free behind the animating expanded music page.
                        if (o1 != null && p1 != null) {
                            clearBackdropSurface(o1, false);
                        }
                        if (t1 != null) {
                            clearBackdropSurface(t1, false);
                        }
                    } else {
                        if (o1 != null) {
                            CapsuleStyle.restoreElevation(o1);
                            if (Build.VERSION.SDK_INT >= 23) {
                                o1.setForeground(null);
                            }
                            restoreGradientIfNeeded(o1);
                        }
                        HookMap activeMap = sHookMap;
                        if (activeMap != null) {
                            adapter.restoreBriefCardExtra(card, activeMap, 0.0f);
                        } else if (adapter instanceof OneUi9Adapter) {
                            try {
                                ReflectionCache.callMethod(card, "h", 0.0f);
                            } catch (Throwable ignored) {}
                        }
                    }
                    return;
                }

                if (v1 != null) v1.setAlpha(1.0f);
                if (w1 != null) w1.setAlpha(1.0f);
                if (p1 != null) {
                    CapsuleStyle.restoreElevation(p1);
                    restoreGradientIfNeeded(p1);
                    clearBlurInfo(p1);
                    setCardBackgroundColor(p1, Color.TRANSPARENT);
                }
                if (o1 != null) {
                    CapsuleStyle.restoreElevation(o1);
                    restoreGradientIfNeeded(o1);
                }
                HookMap activeMap = sHookMap;
                String blackAodMethod = (activeMap != null)
                        ? activeMap.mediaBlackAodMethod
                        : (adapter instanceof OneUi95Adapter ? "n0" : (adapter instanceof OneUi9Adapter ? "i0" : null));
                Object item = adapter.resolveCardItem(card);
                float curRadius = adapter.resolveMediaBlackAodRadius(card, 100.0f);
                if (item != null && blackAodMethod != null) {
                    try {
                        ReflectionCache.callMethod(card, blackAodMethod, item, curRadius);
                    } catch (Throwable ignored) {}
                }
                if (activeMap != null) {
                    adapter.restoreBriefCardExtra(card, activeMap, 0.0f);
                } else if (adapter instanceof OneUi9Adapter) {
                    try {
                        ReflectionCache.callMethod(card, "h", 0.0f);
                    } catch (Throwable ignored) {}
                }
                adapter.triggerShapeRefresh(card, activeMap);
            } else {
                View cardContainer = adapter.resolveCardContainer(card);
                View mpsmContainer = adapter.resolveMpsmContainer(card);
                if (cardContainer != null) STANDARD_CARD_SURFACES.remove(cardContainer);
                if (mpsmContainer != null) STANDARD_CARD_SURFACES.remove(mpsmContainer);
                CapsuleStyle.restoreElevation(cardContainer);
                CapsuleStyle.restoreElevation(mpsmContainer);
                clearBlurInfo(cardContainer);
                clearBlurInfo(mpsmContainer);
                restoreGradientIfNeeded(cardContainer);
                restoreGradientIfNeeded(mpsmContainer);

                View guidingBg = adapter.resolveGuidingBgView(card);
                View gradientBg = adapter.resolveGradientBgView(card);
                View outerGlow = adapter.resolveOuterGlowView(card);
                if (isDistinctOverlayView(guidingBg, card, cardContainer, mpsmContainer)) {
                    guidingBg.setAlpha(1.0f);
                }
                if (isDistinctOverlayView(gradientBg, card, cardContainer, mpsmContainer)) {
                    gradientBg.setVisibility(View.VISIBLE);
                    gradientBg.setAlpha(1.0f);
                }
                if (isDistinctOverlayView(outerGlow, card, cardContainer, mpsmContainer)) {
                    outerGlow.setAlpha(1.0f);
                }

                if (clsName.endsWith("NowBarBatteryCardView")) {
                    View progressBar = adapter.resolveBatteryProgressBar(card);
                    if (progressBar != null) progressBar.setAlpha(1.0f);
                } else if (clsName.endsWith("NowBarOngoingCardView")) {
                    View normalTextContainer = adapter.resolveNormalTextContainer(card);
                    if (normalTextContainer != null) normalTextContainer.setAlpha(1.0f);
                    View chronometerView = adapter.resolveChronometerView(card);
                    if (chronometerView != null) chronometerView.setAlpha(1.0f);

                    View nudgeContainer = adapter.resolveNudgeContainer(card);
                    View aiPresenceContainer = adapter.resolveAiPresenceContainer(card);
                    View aiPresenceView = adapter.resolveAiPresenceView(card);
                    if (nudgeContainer != null) nudgeContainer.setAlpha(1.0f);
                    if (aiPresenceContainer != null) aiPresenceContainer.setAlpha(1.0f);
                    if (aiPresenceView != null) aiPresenceView.setAlpha(1.0f);
                } else if (clsName.endsWith("NowBarBriefCardView")) {
                    View briefBg = adapter.resolveBriefBackgroundView(card);
                    CapsuleStyle.restoreElevation(briefBg);
                    clearBlurInfo(briefBg);
                    restoreGradientIfNeeded(briefBg);
                    updateChildGenUiViews(card);
                    adapter.restoreBriefCardExtra(card, sHookMap, readCardDarkAmount(card));
                }

                adapter.triggerShapeRefresh(card, sHookMap);
            }
        } finally {
            InstanceTags.set(card, "nb_restoring", Boolean.FALSE);
        }
    }

    private static void setCardViewColorAndStyle(View cardView, int argbColor, boolean useBlur, float radius) {
        setCardViewColorAndStyle(cardView, argbColor, useBlur, radius, null, 1.0f);
    }

    private static void setCardViewColorAndStyle(View cardView, int argbColor, boolean useBlur, float radius, int[] grad) {
        setCardViewColorAndStyle(cardView, argbColor, useBlur, radius, grad, 1.0f);
    }

    private static View resolveAnimOwnerSurface(View card, String clsName) {
        if (card == null) return null;
        NowBarCardAdapter adapter = activeAdapter();
        if (clsName != null && clsName.endsWith("NowBarMediaCardView")) {
            View p1 = adapter.resolveMediaPillSurface(card);
            return p1 != null ? p1 : adapter.resolveMediaBackdropSurface(card);
        }
        View mpsm = adapter.resolveMpsmContainer(card);
        if (mpsm != null && mpsm.getVisibility() == View.VISIBLE) return mpsm;
        View cc = adapter.resolveCardContainer(card);
        if (cc != null) return cc;
        return card;
    }

    private static void setCardViewImageAndStyle(
            View view, ImageStyleSpec spec, float radius, float visibility, boolean drawBorderInForeground) {
        if (view == null || spec == null) return;
        if (visibility <= 0.005f) {
            CapsuleStyle.setImageAnimationActive(view, false);
            CapsuleStyle.transparent(view);
            return;
        }
        if (spec.animated) {
            CapsuleStyle.imageAnimated(
                    view,
                    spec.bitmap,
                    spec.animDrawable,
                    spec.domColor,
                    radius,
                    spec.scrimPercent,
                    spec.scrimMode,
                    visibility,
                    drawBorderInForeground,
                    spec.cropZoom,
                    spec.cropPanX,
                    spec.cropPanY,
                    spec.style,
                    spec.duotonePreset,
                    spec.wallPrimary,
                    spec.wallAccent,
                    spec.shouldAnimate,
                    spec.animPrebaked);
        } else {
            CapsuleStyle.image(
                    view,
                    spec.bitmap,
                    spec.domColor,
                    radius,
                    spec.scrimPercent,
                    spec.scrimMode,
                    visibility,
                    drawBorderInForeground);
        }
    }

    private static void setCardViewColorAndStyle(View cardView, int argbColor, boolean useBlur, float radius, int[] grad, float visibility) {
        int fallbackRadiusPx = useBlur ? OneUiBlurSpec.radiusPx(argbColor) : 0;
        int tintArgb = useBlur ? OneUiBlurSpec.tint(argbColor) : argbColor;
        int[] tintGrad = (useBlur && grad != null && grad.length >= 2)
                ? new int[]{OneUiBlurSpec.tint(grad[0]), OneUiBlurSpec.tint(grad[1])}
                : grad;
        setCardViewColorAndStyle(cardView, tintArgb, useBlur, fallbackRadiusPx, radius, tintGrad, false, visibility, false);
    }

    private static void setCardViewColorAndStyle(
            View cardView, int argbColor, boolean useBlur, int blurRadiusPx,
            float radius, int[] grad, float visibility, boolean drawBorderInForeground) {
        setCardViewColorAndStyle(cardView, argbColor, useBlur, blurRadiusPx, radius, grad, false, visibility, drawBorderInForeground);
    }

    private static void setCardViewColorAndStyle(
            View cardView, int argbColor, boolean useBlur, int blurRadiusPx,
            float radius, int[] grad, boolean gradVertical, float visibility, boolean drawBorderInForeground) {
        if (cardView == null) return;
        if (visibility <= 0.005f) {
            CapsuleStyle.transparent(cardView);
            return;
        }
        if (grad != null && grad.length >= 2) {
            setCardViewGradientAndStyle(
                    cardView, grad[0], grad[1], gradVertical, useBlur, blurRadiusPx, radius, visibility, drawBorderInForeground);
            return;
        }
        if (useBlur) {
            CapsuleStyle.glass(cardView, argbColor, argbColor, false, blurRadiusPx, radius, visibility, drawBorderInForeground);
        } else {
            clearBlurInfo(cardView);
            setCardBackgroundColor(cardView, ConfigManager.scaleAlpha(argbColor, visibility), radius);
            CapsuleStyle.setElevationScale(cardView, visibility);
        }
    }

    private static void setCardViewGradientAndStyle(
            View view, int start, int end, boolean gradVertical, boolean blur, int blurRadiusPx,
            float radius, float visibility, boolean drawBorderInForeground) {
        if (visibility <= 0.005f) {
            CapsuleStyle.transparent(view);
            return;
        }
        if (blur) {
            CapsuleStyle.glass(view, start, end, gradVertical, blurRadiusPx, radius, visibility, drawBorderInForeground);
        } else {
            clearBlurInfo(view);
            CapsuleStyle.gradient(view,
                    ConfigManager.scaleAlpha(start, visibility),
                    ConfigManager.scaleAlpha(end, visibility),
                    gradVertical,
                    radius);
            CapsuleStyle.setElevationScale(view, visibility);
        }
    }

    private static void restoreGradientIfNeeded(View view) {
        CapsuleStyle.restoreGradient(view);
        CapsuleStyle.releaseBlur(view);
    }

    private static void setCardBackgroundColor(View view, int color) {
        setCardBackgroundColor(view, color, 100f);
    }

    private static void setCardBackgroundColor(View view, int color, float radius) {
        CapsuleStyle.solid(view, color, radius);
    }

    private static void clearBlurInfo(View view) { CapsuleStyle.clearBlur(view); }

    // --- Layer 1: Immutable ResourceEntryName Lookup & Diagnostics ---

    private static final Set<String> DUMPED_CARD_CLASSES = Collections.synchronizedSet(new HashSet<String>());

    private static View findViewByEntryName(View root, String entryName) {
        return NowBarCardAdapter.findViewByEntryName(root, entryName);
    }

    private static String getResourceEntryNameSafe(View v) {
        return NowBarCardAdapter.getResourceEntryNameSafe(v);
    }

    private static boolean looksLikeNowBarCardTree(View v) {
        if (!(v instanceof ViewGroup)) return false;
        String cls = v.getClass().getName();
        if (cls.contains("NowBar") && cls.endsWith("CardView")) return true;
        return findViewByEntryName(v, "stack_background_cardview") != null
                || findViewByEntryName(v, "nowbar_cardview_background") != null
                || findViewByEntryName(v, "nowbar_cardview_background_for_now_brief") != null;
    }

    private static void syncResidualAodContainers(View card, boolean clearForAod, View primaryA, View primaryB) {
        if (card == null) return;
        syncResidualAodTarget(card, clearForAod);
        View mpsm = findViewByEntryName(card, "nowbar_cardview_mpsm_background");
        if (mpsm != null && mpsm != primaryA && mpsm != primaryB) {
            syncResidualAodTarget(mpsm, clearForAod);
        }
        View briefBg = findViewByEntryName(card, "nowbar_cardview_background_for_now_brief");
        if (briefBg != null && briefBg != primaryA && briefBg != primaryB) {
            syncResidualAodTarget(briefBg, clearForAod);
        }
        syncNamedBackgroundDescendants(card, 0, clearForAod, primaryA, primaryB);
    }

    private static void syncResidualAodTarget(View target, boolean clearForAod) {
        if (target == null) return;
        if (clearForAod) {
            boolean hasBg = target.getBackground() != null;
            boolean hasFg = Build.VERSION.SDK_INT >= 23 && target.getForeground() != null;
            boolean hasStyle = InstanceTags.get(target, "nb_style") != null;
            if (hasBg || hasFg || hasStyle) {
                CapsuleStyle.transparent(target);
            }
        } else if (InstanceTags.get(target, "nb_style") != null) {
            CapsuleStyle.restoreElevation(target);
            restoreGradientIfNeeded(target);
        }
    }

    private static void syncNamedBackgroundDescendants(
            View node, int depth, boolean clearForAod, View primaryA, View primaryB) {
        if (!(node instanceof ViewGroup) || depth > 2) return;
        ViewGroup vg = (ViewGroup) node;
        int count = Math.min(vg.getChildCount(), 16);
        for (int i = 0; i < count; i++) {
            View child = vg.getChildAt(i);
            if (child == null) continue;
            if (child != primaryA && child != primaryB) {
                String entry = getResourceEntryNameSafe(child);
                if (isCapsuleBackgroundEntry(entry)) {
                    syncResidualAodTarget(child, clearForAod);
                }
            }
            if (child instanceof ViewGroup && depth < 2) {
                syncNamedBackgroundDescendants(child, depth + 1, clearForAod, primaryA, primaryB);
            }
        }
    }

    private static boolean isCapsuleBackgroundEntry(String entry) {
        if (entry == null || entry.isEmpty()) return false;
        if (entry.contains("shader") || entry.contains("icon") || entry.contains("badge")
                || entry.contains("button") || entry.contains("progress")
                || entry.contains("album") || entry.contains("art")
                || entry.contains("setting") || entry.contains("expand")) {
            return false;
        }
        return entry.contains("cardview_background")
                || entry.contains("background_cardview")
                || entry.endsWith("_background");
    }

    private static void captureExpandedTreeDiagnosticsDelayed(final View card) {
        if (card == null) return;
        captureExpandedTreeDiagnosticsIfNeeded(card, false);
        Handler h = getMainHandler();
        if (h == null) return;
        final WeakReference<View> ref = new WeakReference<>(card);
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                View c = ref.get();
                if (c != null && c.isAttachedToWindow() && !isCollapsedLockscreenCapsule(c)) {
                    captureExpandedTreeDiagnosticsIfNeeded(c, true);
                }
            }
        }, 320L);
    }

    private static void captureExpandedTreeDiagnosticsIfNeeded(final View card) {
        captureExpandedTreeDiagnosticsIfNeeded(card, false);
    }

    private static void captureExpandedTreeDiagnosticsIfNeeded(final View card, boolean bypassThrottle) {
        if (card == null) return;
        try {
            long now = System.nanoTime();
            boolean first = sLastExpandedTreeDump.isEmpty();
            String expLeak = inspectMediaExpandedLeak(card);
            boolean leakChanged = !expLeak.equals(sLastExpandedLeak);
            sLastExpandedLeak = expLeak;
            if (!bypassThrottle && !first && !leakChanged && (now - sLastExpandedDiagPushNs) < 1_000_000_000L) {
                return;
            }
            sLastExpandedDiagPushNs = now;
            StringBuilder treeSb = new StringBuilder();
            Object rawTracked = InstanceTags.get(card, "nb_expanded");
            Boolean nativeExp = readNativeExpandedState(card);
            float vis = getCardAodVisibility(card);
            ConfigManager.Config cfg = sConfig;
            treeSb.append("Card: ").append(card.getClass().getName())
                  .append(" (id=").append(getResourceEntryNameSafe(card))
                  .append(" vis=").append(String.format(Locale.US, "%.2f", vis))
                  .append(" hideAod=").append(cfg != null && cfg.hideBgOnAod)
                  .append(" lockMode=").append(readCardLockscreenMode(card))
                  .append(" dozing=").append(readCardDozing(card))
                  .append(" dark=").append(String.format(Locale.US, "%.2f", readCardDarkAmount(card)))
                  .append(" nativeExp=").append(nativeExp)
                  .append(" trackedExp=").append(rawTracked)
                  .append(" state=").append(getCardStateValue(card))
                  .append(" styled=").append(InstanceTags.get(card, "nb_custom_applied"))
                  .append(" leak=").append(expLeak)
                  .append(")\n");
            appendViewTree(treeSb, card, 1, 14);
            sLastExpandedTreeDump = treeSb.toString();
            pushDiagnosticsReport(card);
        } catch (Throwable ignored) {}
    }

    private static void captureTreeDiagnosticsIfNeeded(final View card, boolean aodHiddenMode, float vis) {
        if (card == null) return;
        try {
            final String clsName = card.getClass().getName();
            boolean isNewClass = DUMPED_CARD_CLASSES.add(clsName);
            long now = System.nanoTime();
            boolean shouldPush = false;

            if (aodHiddenMode) {
                String leak = inspectAodSurfaceLeak(card);
                boolean leakChanged = !leak.equals(sLastAodLeak);
                sLastAodLeak = leak;
                if (sLastAodTreeDump.isEmpty() || leakChanged || (now - sLastAodDiagPushNs) >= 2_000_000_000L) {
                    sLastAodDiagPushNs = now;
                    StringBuilder treeSb = new StringBuilder();
                    treeSb.append("Card: ").append(clsName).append(" (id=").append(getResourceEntryNameSafe(card))
                          .append(" vis=").append(String.format(Locale.US, "%.2f", vis))
                          .append(" lockMode=").append(readCardLockscreenMode(card))
                          .append(" dozing=").append(readCardDozing(card))
                          .append(" leak=").append(leak).append(")\n");
                    appendViewTree(treeSb, card, 1, 6);
                    sLastAodTreeDump = treeSb.toString();
                    shouldPush = true;
                }
            } else {
                View expandRoot = clsName.endsWith("NowBarMediaCardView")
                        ? findViewByEntryName(card, "expand_content_rootview") : null;
                boolean midCollapse = expandRoot != null
                        && expandRoot.getVisibility() == View.VISIBLE
                        && expandRoot.getAlpha() > 0.05f;
                if (sLastLockTreeDump.isEmpty()
                        || (!midCollapse && (isNewClass
                                || (vis >= 0.995f && (now - sLastLockDiagPushNs) >= 3_000_000_000L)))) {
                    sLastLockDiagPushNs = now;
                    StringBuilder treeSb = new StringBuilder();
                    treeSb.append("Card: ").append(clsName).append(" (id=").append(getResourceEntryNameSafe(card))
                          .append(" vis=").append(String.format(Locale.US, "%.2f", vis))
                          .append(" lockMode=").append(readCardLockscreenMode(card))
                          .append(" dozing=").append(readCardDozing(card)).append(")\n");
                    appendViewTree(treeSb, card, 1, 6);
                    sLastLockTreeDump = treeSb.toString();
                    shouldPush = true;
                }
            }

            if (shouldPush) {
                pushDiagnosticsReport(card);
            }
        } catch (Throwable ignored) {}
    }

    private static void pushDiagnosticsReport(View card) {
        if (card == null) return;
        final Context ctx = card.getContext() != null ? card.getContext().getApplicationContext() : sSysUiContext;
        if (ctx == null) return;

        final StringBuilder sb = new StringBuilder();
        appendSystemUiTelemetry(sb);
        sb.append("\n=== Live NowBar View Tree (Lockscreen) ===\n");
        sb.append(sLastLockTreeDump.isEmpty() ? "<Waiting for Lockscreen card render>\n" : sLastLockTreeDump);
        sb.append("\n=== Live NowBar View Tree (Media Expanded) ===\n");
        sb.append(sLastExpandedTreeDump.isEmpty() ? "<No Media Expanded sample captured yet>\n" : sLastExpandedTreeDump);
        sb.append("\n=== Live NowBar View Tree (AOD Hide-Bg) ===\n");
        sb.append(sLastAodTreeDump.isEmpty() ? "<No AOD hideBgOnAod sample captured yet>\n" : sLastAodTreeDump);
        pushDiagnosticsDumpAsync(ctx, sb.toString());
    }

    private static void appendSystemUiTelemetry(StringBuilder sb) {
        sb.append("=== SystemUI Runtime Status ===\n");
        sb.append("expandedColorBatching=").append(expandedColorStatus).append('\n');
        sb.append("resourceIdCache=").append(NativeCardResourceIds.status).append('\n');
        sb.append("deferredExpandedPanel=").append(LazyPanel.status).append('\n');
        NowBarHook mod = sModuleInstance;
        if (mod != null) {
            try {
                sb.append("libxposed: api=").append(mod.getApiVersion())
                  .append(" | fw=").append(mod.getFrameworkName())
                  .append(' ').append(mod.getFrameworkVersion())
                  .append(" | props=0x").append(Long.toHexString(mod.getFrameworkProperties()))
                  .append(" | hotReloaded=").append(sHotReloaded)
                  .append(" | hookHandles=").append(HOOK_HANDLES.size()).append('\n');
            } catch (Throwable ignored) {}
        }
        sb.append("hookTimeContext: ").append(sHookTimeContextSource)
          .append(" | sysUiContextSet=").append(sSysUiContext != null)
          .append(" | adapter=").append(activeAdapter().getAdapterName()).append('\n');
        sb.append("hookMapSource: ").append(sHookMapSource)
          .append(" | hookMapTarget=").append(sHookMapTarget).append('\n');
        sb.append("layer1Hooked=").append(sLayer1Hooked)
          .append(" | Lockscreen.timeoutHook: ").append(sLockscreenTimeoutHookStatus)
          .append(" | layer2CoreHooked=").append(sLayer2CoreHooked)
          .append(" | layer2WakeHooks=").append(sLayer2WakeCount)
          .append(" | layer3Hooks=").append(sLayer3Count)
          .append(" | pendingCLs=").append(PENDING_LAYER2_CLASSLOADERS.size()).append('\n');
        sb.append("activeCards=").append(ACTIVE_CARDS.size())
          .append(" | screenReceiver=").append(sReceiverRegistered)
          .append(" | wakeWatchActive=").append(System.nanoTime() < sWakeUntilNs).append('\n');
        if (sLastCardSummary != null && !sLastCardSummary.isEmpty()) {
            sb.append("lastCard: ").append(sLastCardSummary).append('\n');
        }
        if (sLastLockSummary != null && !sLastLockSummary.isEmpty()) {
            sb.append("lastLock: ").append(sLastLockSummary).append('\n');
        }
        sb.append("lastAod: ").append((sLastAodSummary != null && !sLastAodSummary.isEmpty()) ? sLastAodSummary : "<none>")
          .append(" | aodLeak=").append(sLastAodLeak)
          .append(" | expandedLeak=").append(sLastExpandedLeak).append('\n');

        long nowWallMs = System.currentTimeMillis();
        long procUptimeSec = Math.max(0L, SystemClock.elapsedRealtime() / 1000L);
        long hookAgeSec = sProcessHookInitElapsedMs > 0L
                ? Math.max(0L, (SystemClock.elapsedRealtime() - sProcessHookInitElapsedMs) / 1000L)
                : -1L;
        java.text.SimpleDateFormat utcFmt = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        utcFmt.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        sb.append("dumpMeta: time=").append(utcFmt.format(new java.util.Date(nowWallMs))).append(" UTC")
          .append(" | procUptime=").append(procUptimeSec).append('s')
          .append(" | hookAge=").append(hookAgeSec >= 0L ? (hookAgeSec + "s") : "unknown").append('\n');
        sb.append("configSync: source=").append(sConfigSource)
          .append(" | age=").append(DiagnosticsTelemetryHelper.formatAge(sConfigLoadedWallMs, nowWallMs)).append('\n');
        sb.append("activeConfig:\n");
        String cfgSummary = DiagnosticsTelemetryHelper.formatConfigSummary(sConfig);
        for (String line : cfgSummary.split("\n")) {
            sb.append("  ").append(line).append('\n');
        }

        int neonAnim = 0;
        int neonStatic = 0;
        int neonOff = 0;
        synchronized (ACTIVE_CARDS) {
            for (View c : ACTIVE_CARDS) {
                if (c == null) continue;
                Object st = InstanceTags.get(c, "nb_neon_state");
                if (st == NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING) {
                    neonAnim++;
                } else if (st == NeonStackVisibilityEvaluator.NeonRenderState.STATIC) {
                    neonStatic++;
                } else {
                    neonOff++;
                }
            }
        }
        sb.append("subsystems:\n");
        sb.append("  imageCache: ").append(CapsuleImageCache.getDiagnosticsSummary()).append('\n');
        sb.append("  neon: ").append(NeonBorderDrawable.getBackendDiagnosticsSummary())
          .append(" | cards(anim=").append(neonAnim)
          .append(",static=").append(neonStatic)
          .append(",off=").append(neonOff).append(")\n");
        sb.append("  lyrics: ").append(MediaLyricsController.getDiagnosticsSummary()).append('\n');
        sb.append("  batteryAndGenUi: hooks=").append(!BATTERY_HOOK_CLASSLOADERS.isEmpty())
          .append(" | plugged=").append(sPlugStateKnown ? String.valueOf(sIsChargerPlugged) : "unknown")
          .append(" | itemMgr=").append(sItemManagerRef != null && sItemManagerRef.get() != null)
          .append(" | chargeHideHook=").append(sChargingIndicationHookStatus)
          .append(" | genUiBlurHook=").append(sGenUiBlurHookStatus)
          .append(" | genUiForceWhiteHook=").append(sGenUiForceWhiteHookStatus).append('\n');
        sb.append("recentWarnings:\n").append(WARN_RING.formatLines(nowWallMs)).append('\n');
    }

    private static String inspectAodSurfaceLeak(View card) {
        if (card == null) return "none";
        StringBuilder leaks = new StringBuilder();
        collectAodSurfaceLeaks(card, card, 0, leaks);
        return leaks.length() == 0 ? "clean" : "AOD_BG_LEAK: " + leaks.toString();
    }

    private static String inspectMediaExpandedLeak(View card) {
        if (card == null) return "none";
        if (isCardInSettingMode(card) || !shouldCustomizeCatMedia()) return "skipped";
        NowBarCardAdapter adapter = activeAdapter();
        StringBuilder leaks = new StringBuilder();
        View o1 = adapter.resolveMediaBackdropSurface(card);
        View t1 = adapter.resolveMediaSettingBgSurface(card);
        View p1 = adapter.resolveMediaPillSurface(card);
        View expandRoot = adapter.resolveExpandRootView(card);
        View v1 = adapter.resolveMediaShaderView(card);
        View w1 = adapter.resolveMediaShaderParent(card);
        appendSurfaceLeak(o1, leaks);
        appendSurfaceLeak(t1, leaks);
        appendSurfaceLeak(p1, leaks);
        appendSurfaceLeak(expandRoot, leaks);
        if (v1 != null && v1.getVisibility() == View.VISIBLE && v1.getAlpha() > 0.05f) {
            if (leaks.length() > 0) leaks.append("; ");
            leaks.append("shader[v1].a=").append(String.format(Locale.US, "%.2f", v1.getAlpha()));
        }
        if (w1 != null && w1.getVisibility() == View.VISIBLE && w1.getAlpha() > 0.05f) {
            if (leaks.length() > 0) leaks.append("; ");
            leaks.append("shaderParent[w1].a=").append(String.format(Locale.US, "%.2f", w1.getAlpha()));
        }
        return leaks.length() == 0 ? "clean" : "MEDIA_BG_LEAK: " + leaks.toString();
    }

    private static void appendSurfaceLeak(View v, StringBuilder leaks) {
        if (v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
        String entry = getResourceEntryNameSafe(v);
        String label = entry.isEmpty() ? v.getClass().getSimpleName() : v.getClass().getSimpleName() + "[id/" + entry + "]";
        if (CapsuleStyle.hasBlurInfo(v)) {
            if (leaks.length() > 0) leaks.append("; ");
            leaks.append(label).append(".blur=1");
        }
        String bgLeak = describeOpaqueDrawable(v, v.getBackground(), false);
        if (bgLeak != null) {
            if (leaks.length() > 0) leaks.append("; ");
            leaks.append(label).append('=').append(bgLeak);
        }
        if (Build.VERSION.SDK_INT >= 23) {
            String fgLeak = describeOpaqueDrawable(v, v.getForeground(), true);
            if (fgLeak != null) {
                if (leaks.length() > 0) leaks.append("; ");
                leaks.append(label).append(".fg=").append(fgLeak);
            }
        }
    }

    private static void collectAodSurfaceLeaks(View rootCard, View v, int depth, StringBuilder leaks) {
        if (v == null || depth > 4) return;
        String entry = getResourceEntryNameSafe(v);
        boolean isInnerControl = !entry.isEmpty()
                && (entry.contains("action") || entry.contains("icon") || entry.contains("badge")
                        || entry.contains("button") || entry.contains("progress")
                        || entry.contains("setting") || entry.contains("expand"));
        boolean isSurface = !isInnerControl && ((v == rootCard)
                || isCapsuleBackgroundEntry(entry)
                || v.getClass().getName().contains("CardView"));
        if (isSurface) {
            appendSurfaceLeak(v, leaks);
        }
        if (v instanceof ViewGroup && depth < 4) {
            ViewGroup vg = (ViewGroup) v;
            int count = Math.min(vg.getChildCount(), 16);
            for (int i = 0; i < count; i++) {
                collectAodSurfaceLeaks(rootCard, vg.getChildAt(i), depth + 1, leaks);
            }
        }
    }

    private static String describeOpaqueDrawable(View v, android.graphics.drawable.Drawable d, boolean isForeground) {
        if (d == null) return null;
        int alpha = d.getAlpha();
        if (alpha <= 0) return null;
        if (d instanceof android.graphics.drawable.ColorDrawable) {
            int c = ((android.graphics.drawable.ColorDrawable) d).getColor();
            if ((c >>> 24) == 0) return null;
            return "ColorDrawable#" + Integer.toHexString(c) + "(a=" + alpha + ")";
        }
        if (d instanceof android.graphics.drawable.GradientDrawable) {
            if (Build.VERSION.SDK_INT >= 24) {
                android.content.res.ColorStateList csl = ((android.graphics.drawable.GradientDrawable) d).getColor();
                if (csl != null) {
                    int c = csl.getDefaultColor();
                    if ((c >>> 24) == 0) return null;
                    return "GradientDrawable#" + Integer.toHexString(c) + "(a=" + alpha + ")";
                }
            }
            return "GradientDrawable(a=" + alpha + ")";
        }
        if (!isForeground && v != null) {
            Method cardBgGetter = ReflectionCache.method(v.getClass(), "getCardBackgroundColor");
            if (cardBgGetter != null) {
                try {
                    Object res = cardBgGetter.invoke(v);
                    if (res instanceof android.content.res.ColorStateList) {
                        int c = ((android.content.res.ColorStateList) res).getDefaultColor();
                        if ((c >>> 24) == 0) return null;
                        return d.getClass().getSimpleName() + "/cardBg#" + Integer.toHexString(c) + "(a=" + alpha + ")";
                    }
                } catch (Throwable ignored) {}
            }
        }
        return d.getClass().getSimpleName() + "(a=" + alpha + ")";
    }

    private static void pushDiagnosticsDumpAsync(final Context ctx, final String dump) {
        if (ctx == null || dump == null) return;
        if (sIoHandler != null) {
            sIoHandler.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        Bundle extras = new Bundle();
                        extras.putString("dump", dump);
                        ctx.getContentResolver().call(NowBarConfigProvider.CONTENT_URI, "update_diagnostics", null, extras);
                    } catch (Throwable ignored) {}
                }
            });
        }
    }

    private static void appendDrawableSummary(
            StringBuilder sb, String label, String alphaLabel, android.graphics.drawable.Drawable d) {
        if (d == null) return;
        sb.append(' ').append(label).append('=').append(d.getClass().getSimpleName());
        if (d instanceof android.graphics.drawable.ColorDrawable) {
            sb.append('#').append(Integer.toHexString(((android.graphics.drawable.ColorDrawable) d).getColor()));
        } else if (d instanceof android.graphics.drawable.GradientDrawable && Build.VERSION.SDK_INT >= 24) {
            android.content.res.ColorStateList csl = ((android.graphics.drawable.GradientDrawable) d).getColor();
            if (csl != null) {
                sb.append('#').append(Integer.toHexString(csl.getDefaultColor()));
            }
        }
        sb.append(' ').append(alphaLabel).append('=').append(d.getAlpha());
    }

    private static void appendViewTree(StringBuilder sb, View v, int depth, int maxDepth) {
        if (v == null || depth > maxDepth) return;
        for (int i = 0; i < depth; i++) sb.append("  ");
        sb.append(v.getClass().getSimpleName());
        String entry = getResourceEntryNameSafe(v);
        if (!entry.isEmpty()) sb.append(" [id/").append(entry).append(']');
        sb.append(" sz=").append(v.getWidth()).append('x').append(v.getHeight())
          .append(" vis=").append(v.getVisibility())
          .append(" a=").append(String.format(Locale.US, "%.2f", v.getAlpha()));
        float elev = v.getElevation();
        if (elev > 0.01f) {
            sb.append(" elev=").append(String.format(Locale.US, "%.1f", elev));
        }
        if (CapsuleStyle.hasBlurInfo(v)) {
            sb.append(" blur=1");
        }
        appendDrawableSummary(sb, "bg", "bgA", v.getBackground());
        if (Build.VERSION.SDK_INT >= 23 && v.getForeground() != null) {
            appendDrawableSummary(sb, "fg", "fgA", v.getForeground());
        }
        android.content.res.ColorStateList tint = v.getBackgroundTintList();
        if (tint != null) {
            sb.append(" tint=#").append(Integer.toHexString(tint.getDefaultColor()));
        }
        Method cardBgGetter = ReflectionCache.method(v.getClass(), "getCardBackgroundColor");
        if (cardBgGetter != null) {
            try {
                Object res = cardBgGetter.invoke(v);
                if (res instanceof android.content.res.ColorStateList) {
                    sb.append(" cardBg=#").append(Integer.toHexString(((android.content.res.ColorStateList) res).getDefaultColor()));
                }
            } catch (Throwable ignored) {}
        }
        sb.append('\n');
        if (v instanceof ViewGroup && depth < maxDepth) {
            ViewGroup vg = (ViewGroup) v;
            int count = Math.min(vg.getChildCount(), 16);
            for (int i = 0; i < count; i++) {
                appendViewTree(sb, vg.getChildAt(i), depth + 1, maxDepth);
            }
        }
    }

    // --- Reflection Helpers (delegated to NowBarCardAdapter) ---

    private static Object getFieldValue(Object obj, String fieldName) {
        return NowBarCardAdapter.getFieldValue(obj, fieldName);
    }

    private static Object callMethodNoArgs(Object obj, String methodName) {
        return NowBarCardAdapter.callMethodNoArgs(obj, methodName);
    }
}
