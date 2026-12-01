package io.github.tavataan.nowbarcolor;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.util.Log;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.WeakHashMap;
import io.github.libxposed.api.XposedInterface;

final class NativeCardResourceIds {
    static volatile String status = "NOT_INSTALLED";
    private final WeakHashMap<Resources, Entry> entries = new WeakHashMap<>();

    private static final class Entry {
        final Configuration configuration;
        final HashMap<String, Integer> ids = new HashMap<>();
        Entry(Resources resources) {
            configuration = new Configuration(resources.getConfiguration());
        }
    }

    static void install(ClassLoader loader, HookMap map) {
        String slotStatus = map != null && map.slotStatuses != null
                ? map.slotStatuses.get("optimization.resourceId")
                : null;
        if (slotStatus != null && slotStatus.startsWith(HookMap.STATUS_NA_PREFIX)) {
            status = slotStatus;
            return;
        }
        try {
            Class<?> card = loader.loadClass(
                    map.optimization("ongoingClass"));
            Method lookup = card.getDeclaredMethod(map.optimization("resourceId"), String.class);
            if (lookup.getReturnType() != int.class) return;
            Method resources = card.getMethod("getRes");
            Method hook = NowBarHook.class.getDeclaredMethod(
                    "hookExecutable", java.lang.reflect.Executable.class, XposedInterface.Hooker.class);
            hook.setAccessible(true);
            NativeCardResourceIds cache = new NativeCardResourceIds();
            Object installed = hook.invoke(null, lookup, (XposedInterface.Hooker) chain -> {
                Resources res = (Resources) resources.invoke(chain.getThisObject());
                if (res == null) return chain.proceed();
                String name = (String) chain.getArgs().get(0);
                synchronized (cache.entries) {
                    Entry entry = cache.entries.get(res);
                    if (entry == null || !entry.configuration.equals(res.getConfiguration())) {
                        entry = new Entry(res);
                        cache.entries.put(res, entry);
                    }
                    Integer id = entry.ids.get(name);
                    if (id != null) return id;
                    Object result = chain.proceed();
                    entry.ids.put(name, (Integer) result);
                    return result;
                }
            });
            if (installed == null) throw new IllegalStateException("Hook installation failed");
            status = "ACTIVE";
            Log.i("NativeCardResourceIds", "installed");
        } catch (ReflectiveOperationException | IllegalStateException e) {
            status = "SKIPPED: " + e.getMessage();
            Log.w("NativeCardResourceIds", "Unsupported card implementation", e);
        }
    }
}
