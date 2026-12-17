package io.github.tavataan.nowbarcolor;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserManager;
import android.util.Log;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArraySet;

import io.github.libxposed.service.HookedTarget;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * Direct-Boot-safe Application class managing the libxposed:service connection.
 * Never touches credential-encrypted (CE) storage during onCreate() or before user unlock.
 */
public class NowBarApp extends Application implements XposedServiceHelper.OnServiceListener {
    private static final String TAG = "NowBarApp";

    public interface ServiceStateListener {
        void onServiceStateChanged(XposedService service);
    }

    public static final long SERVICE_BIND_GRACE_MS = 1800L;

    private static volatile XposedService sService;
    private static volatile Context sAppContext;
    private static volatile long sAppStartElapsedMs = 0L;
    private static volatile boolean sServiceEverBound = false;
    private static final CopyOnWriteArraySet<ServiceStateListener> LISTENERS = new CopyOnWriteArraySet<>();

    @Override
    public void onCreate() {
        super.onCreate();
        sAppContext = getApplicationContext();
        sAppStartElapsedMs = SystemClock.elapsedRealtime();
        try {
            XposedServiceHelper.registerListener(this);
        } catch (Throwable t) {
            Log.w(TAG, "XposedServiceHelper.registerListener failed", t);
        }
    }

    @Override
    public void onServiceBind(XposedService service) {
        sServiceEverBound = true;
        sService = service;
        notifyListeners(service);
        if (isUserUnlocked(this)) {
            syncExistingDataToRemote(this, service);
        }
    }

    @Override
    public void onServiceDied(XposedService service) {
        if (sService == service) {
            sService = null;
        }
        notifyListeners(null);
    }

    public static XposedService getService() {
        return sService;
    }

    public static boolean isServiceConnected() {
        return sService != null;
    }

    static boolean isWithinBindGraceWindow(
            boolean serviceConnected, boolean serviceEverBound, long startElapsedMs, long nowElapsedMs) {
        if (serviceConnected || serviceEverBound || startElapsedMs <= 0L) {
            return false;
        }
        long elapsed = nowElapsedMs - startElapsedMs;
        return elapsed >= 0L && elapsed < SERVICE_BIND_GRACE_MS;
    }

    public static boolean isAwaitingInitialServiceBind() {
        return isWithinBindGraceWindow(
                sService != null, sServiceEverBound, sAppStartElapsedMs, SystemClock.elapsedRealtime());
    }

    public static long getRemainingBindGraceMs() {
        if (!isAwaitingInitialServiceBind()) return 0L;
        long remaining = SERVICE_BIND_GRACE_MS - (SystemClock.elapsedRealtime() - sAppStartElapsedMs);
        return Math.max(0L, remaining);
    }

    public static boolean isUserUnlocked(Context context) {
        if (context == null) return false;
        try {
            UserManager um = context.getSystemService(UserManager.class);
            return um == null || um.isUserUnlocked();
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean isRemoteSupported(XposedService service) {
        return service != null && (service.getFrameworkProperties() & XposedService.PROP_CAP_REMOTE) != 0;
    }

    public static boolean hasRequiredScopes() {
        XposedService service = sService;
        if (service == null) return false;
        try {
            List<String> scope = service.getScope();
            boolean hasAodPackage = sAppContext != null
                    ? isPackageInstalled(sAppContext, AodScanner.AOD_PKG)
                    : true;
            return hasRequiredScopesForEnvironment(scope, hasAodPackage);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean hasRequiredScopesForEnvironment(List<String> scope, boolean hasAodPackage) {
        if (scope == null || !scope.contains("com.android.systemui")) {
            return false;
        }
        if (scope.contains(AodScanner.AOD_PKG) || scope.contains(AodScanner.CLOCKPACK_PKG)) {
            return true;
        }
        // ClockPack-only tablets (e.g., Galaxy Tab S10 FE) lack AOD_Service and load
        // the FaceWidget/ClockPack plugin strictly inside com.android.systemui.
        return !hasAodPackage;
    }

    private static boolean isPackageInstalled(Context ctx, String pkg) {
        if (ctx == null || pkg == null) return false;
        try {
            return ctx.getPackageManager().getPackageInfo(pkg, 0) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static List<String> getFrameworkScopeSafe() {
        XposedService service = sService;
        if (service == null) return Collections.emptyList();
        try {
            List<String> scope = service.getScope();
            return scope != null ? scope : Collections.emptyList();
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public static boolean canHotReload() {
        XposedService service = sService;
        if (service == null) return false;
        try {
            List<HookedTarget> targets = service.getRunningTargets();
            return targets != null && !targets.isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean syncRemoteString(String group, String key, String value) {
        XposedService service = sService;
        if (!isRemoteSupported(service) || group == null || key == null || value == null) {
            return false;
        }
        try {
            SharedPreferences prefs = service.getRemotePreferences(group);
            if (prefs == null) return false;
            prefs.edit().putString(key, value).apply();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void syncExistingDataToRemote(final Context context, final XposedService service) {
        if (!isRemoteSupported(service)) return;
        try {
            ConfigManager.Config cfg = ConfigManager.loadFromAppPrefs(context);
            if (cfg != null) {
                syncRemoteString(ConfigManager.PREFS_NAME, ConfigManager.SETTINGS_KEY, cfg.toJsonString());
            }
            HookMap map = HookMap.loadFromApp(context);
            if (map != null) {
                String json = map.toJson();
                if (json != null) {
                    syncRemoteString(HookMap.PREF_NAME, HookMap.KEY_JSON, json);
                }
            }
        } catch (Throwable ignored) {}
    }

    public static void hotReloadRunningTargets(final XposedService.HotReloadCallback callback) {
        XposedService service = sService;
        if (service == null) return;
        try {
            List<HookedTarget> targets = service.getRunningTargets();
            if (targets == null) return;
            for (HookedTarget target : targets) {
                if (target == null) continue;
                try {
                    service.hotReloadModule(target, null, callback);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    public static void addServiceStateListener(ServiceStateListener listener, boolean notifyImmediately) {
        if (listener == null) return;
        LISTENERS.add(listener);
        if (notifyImmediately) {
            listener.onServiceStateChanged(sService);
        }
    }

    public static void removeServiceStateListener(ServiceStateListener listener) {
        if (listener != null) LISTENERS.remove(listener);
    }

    private static void notifyListeners(final XposedService service) {
        Handler main = new Handler(Looper.getMainLooper());
        main.post(new Runnable() {
            @Override
            public void run() {
                for (ServiceStateListener listener : LISTENERS) {
                    try {
                        listener.onServiceStateChanged(service);
                    } catch (Throwable ignored) {}
                }
            }
        });
    }
}
