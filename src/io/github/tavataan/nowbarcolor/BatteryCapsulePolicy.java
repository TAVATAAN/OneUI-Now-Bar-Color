package io.github.tavataan.nowbarcolor;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java decision, throttling, and deduplication logic for the persistent
 * Battery & Charging capsule ({@code NowBarBatteryCardView}, {@code viewStyle = 4}).
 * Zero Android/Xposed runtime dependencies so host unit tests can exercise it directly.
 */
public final class BatteryCapsulePolicy {
    public static final String PERSISTENT_BATTERY_KEY = "nowbar_battery_persistent";
    public static final String PERSISTENT_BATTERY_PKG = "com.samsung.android.app.aodservice";
    public static final String PLUGGED_IN_PRIMARY_INFO = "battery_plugged_in";
    public static final int NOWBAR_STYLE_BATTERY = 4;
    public static final int NOWBAR_STYLE_CHARGING_VI = 6;
    public static final long POWER_CONNECTED_FALLBACK_DELAY_MS = 4000L;

    private BatteryCapsulePolicy() {}

    /**
     * Returns {@code true} only when the module is active, the Battery & Charging category
     * is enabled, the persistent charging toggle is enabled, the charger is physically
     * connected, and the user has not manually dismissed the card in this plug session.
     */
    public static boolean shouldKeepChargingCapsule(
            boolean masterEnabled,
            boolean categoryEnabled,
            boolean keepEnabled,
            boolean isPlugged,
            boolean dismissedByUser) {
        return masterEnabled && categoryEnabled && keepEnabled && isPlugged && !dismissedByUser;
    }

    /**
     * Convenience overload reading flags from a {@link ConfigManager.Config}.
     */
    public static boolean shouldKeepChargingCapsule(
            ConfigManager.Config cfg, boolean isPlugged, boolean dismissedByUser) {
        if (cfg == null) return false;
        ConfigManager.CategoryConfig cc = cfg.categories.get(ConfigManager.CAT_BATTERY);
        boolean catEnabled = cc == null || cc.enabled;
        boolean keepEnabled = cc != null && cc.keepChargingCapsuleVisible;
        return shouldKeepChargingCapsule(
                cfg.masterEnabled, catEnabled, keepEnabled, isPlugged, dismissedByUser);
    }

    /**
     * Returns {@code true} when native lockscreen charging text ({@code BATTERY} /
     * {@code BATTERY_RESTING}) should be suppressed because the persistent charging capsule
     * is enabled and active.
     */
    public static boolean shouldSuppressLockscreenChargingIndication(
            boolean masterEnabled,
            boolean categoryEnabled,
            boolean keepEnabled,
            boolean dismissedByUser) {
        return masterEnabled && categoryEnabled && keepEnabled && !dismissedByUser;
    }

    public static boolean shouldSuppressLockscreenChargingIndication(
            ConfigManager.Config cfg, boolean dismissedByUser) {
        if (cfg == null) return false;
        ConfigManager.CategoryConfig cc = cfg.categories.get(ConfigManager.CAT_BATTERY);
        boolean catEnabled = cc == null || cc.enabled;
        boolean keepEnabled = cc != null && cc.keepChargingCapsuleVisible;
        return shouldSuppressLockscreenChargingIndication(
                cfg.masterEnabled, catEnabled, keepEnabled, dismissedByUser);
    }

    /**
     * Matches only Samsung's charging indication event types so biometrics, unlock guide,
     * and owner info are never suppressed.
     */
    public static boolean isChargingIndicationEventTypeName(String enumName) {
        return "BATTERY".equals(enumName) || "BATTERY_RESTING".equals(enumName);
    }

    /**
     * Uses {@code "battery_plugged_in"} only on initial plug-in insertion so Samsung's
     * 1.7s charging-speed intro animation does not replay on subsequent % updates.
     */
    public static String primaryInfoFor(boolean initialPlugIn) {
        return initialPlugIn ? PLUGGED_IN_PRIMARY_INFO : "";
    }

    /**
     * Immutable snapshot of the visible charging fields rendered by {@code NowBarBatteryCardView}.
     * Voltage, temperature, and other non-visible telemetry are excluded so ticks that do not
     * alter what the user sees are throttled out.
     */
    public static final class VisualSnapshot {
        public final boolean plugged;
        public final int level;
        public final int status;
        public final int chargingType;
        public final long remainingTimeMs;

        public VisualSnapshot(
                boolean plugged,
                int level,
                int status,
                int chargingType,
                long remainingTimeMs) {
            this.plugged = plugged;
            this.level = level;
            this.status = status;
            this.chargingType = chargingType;
            this.remainingTimeMs = remainingTimeMs;
        }

        /**
         * Returns {@code true} if {@code prev} is {@code null} or any visible field changed.
         */
        public boolean hasVisibleChange(VisualSnapshot prev) {
            if (prev == null) return true;
            return this.plugged != prev.plugged
                    || this.level != prev.level
                    || this.status != prev.status
                    || this.chargingType != prev.chargingType
                    || this.remainingTimeMs != prev.remainingTimeMs;
        }
    }

    /**
     * Scans a list of {@code nowBarKey} strings and returns the index of the first
     * {@link #PERSISTENT_BATTERY_KEY} entry, or {@code -1} if absent. If duplicate entries
     * exist, {@code duplicateIndicesOut} (when non-null) receives their indices in descending
     * order so callers can remove them safely without shifting earlier indices.
     */
    public static int findPersistentIndexAndDuplicates(
            List<String> keys, List<Integer> duplicateIndicesOut) {
        if (duplicateIndicesOut != null) {
            duplicateIndicesOut.clear();
        }
        if (keys == null || keys.isEmpty()) return -1;
        int firstIdx = -1;
        List<Integer> extra = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            if (PERSISTENT_BATTERY_KEY.equals(keys.get(i))) {
                if (firstIdx < 0) {
                    firstIdx = i;
                } else {
                    extra.add(i);
                }
            }
        }
        if (duplicateIndicesOut != null) {
            for (int j = extra.size() - 1; j >= 0; j--) {
                duplicateIndicesOut.add(extra.get(j));
            }
        }
        return firstIdx;
    }
}
