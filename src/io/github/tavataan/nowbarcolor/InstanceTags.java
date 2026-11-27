package io.github.tavataan.nowbarcolor;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Weakly keyed per-instance metadata store replacing legacy XposedHelpers additional fields.
 * Safe across app, SystemUI, AOD_Service, and host unit test environments without leaking views.
 */
public final class InstanceTags {
    private static final WeakHashMap<Object, Map<String, Object>> STORE = new WeakHashMap<>();

    private InstanceTags() {}

    public static Object get(Object instance, String key) {
        if (instance == null || key == null) return null;
        synchronized (STORE) {
            Map<String, Object> map = STORE.get(instance);
            return map != null ? map.get(key) : null;
        }
    }

    public static Object set(Object instance, String key, Object value) {
        if (instance == null || key == null) return null;
        synchronized (STORE) {
            Map<String, Object> map = STORE.get(instance);
            if (map == null) {
                if (value == null) return null;
                map = new HashMap<>();
                STORE.put(instance, map);
            }
            if (value == null) {
                Object prev = map.remove(key);
                if (map.isEmpty()) STORE.remove(instance);
                return prev;
            }
            return map.put(key, value);
        }
    }

    public static void clear(Object instance) {
        if (instance == null) return;
        synchronized (STORE) {
            STORE.remove(instance);
        }
    }

    public static void clearAll() {
        synchronized (STORE) {
            STORE.clear();
        }
    }
}
