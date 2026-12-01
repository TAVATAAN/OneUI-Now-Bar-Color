package io.github.tavataan.nowbarcolor;

import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.content.res.Resources;

import java.util.HashMap;
import java.util.WeakHashMap;

final class CardResourceIds {
    private static final WeakHashMap<AssetManager, CardResourceIds> tables = new WeakHashMap<>();
    private final Configuration configuration;
    private final HashMap<String, Integer> ids = new HashMap<>();

    private CardResourceIds(Configuration configuration) {
        this.configuration = new Configuration(configuration);
    }

    static synchronized int resolve(Resources resources, String pkg, String name) {
        AssetManager assets = resources.getAssets();
        Configuration configuration = resources.getConfiguration();
        CardResourceIds table = tables.get(assets);
        if (table == null || !table.configuration.equals(configuration)) {
            table = new CardResourceIds(configuration);
            tables.put(assets, table);
        }
        String key = pkg + ":" + name;
        Integer cached = table.ids.get(key);
        if (cached != null) return cached;

        int id = resources.getIdentifier(name, "id", pkg);
        if (id == 0 && !"com.samsung.android.app.aodservice".equals(pkg)) {
            id = resources.getIdentifier(name, "id", "com.samsung.android.app.aodservice");
        }
        if (id == 0 && !"com.samsung.android.app.clockpack".equals(pkg)) {
            id = resources.getIdentifier(name, "id", "com.samsung.android.app.clockpack");
        }
        if (id == 0 && !"com.android.systemui".equals(pkg)) {
            id = resources.getIdentifier(name, "id", "com.android.systemui");
        }
        table.ids.put(key, id);
        return id;
    }
}
