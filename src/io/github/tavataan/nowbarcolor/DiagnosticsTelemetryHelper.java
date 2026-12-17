package io.github.tavataan.nowbarcolor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure-Java diagnostics formatting and bounded telemetry helpers (100% host-testable).
 * Strictly strips filesystem paths, URIs, and personal identifiers from all outputs.
 */
public final class DiagnosticsTelemetryHelper {

    public static final int DEFAULT_WARN_CAPACITY = 10;
    public static final int MAX_WARN_MSG_CHARS = 140;

    private static final Pattern URI_PATTERN = Pattern.compile("(?:content|file)://\\S+");
    private static final Pattern PATH_PATTERN = Pattern.compile(
            "/(?:data|storage|sdcard|system|system_ext|product|vendor|mnt)/\\S+");
    private static final Pattern WHITESPACE_RUN = Pattern.compile("[\\r\\n\\t]+");

    private DiagnosticsTelemetryHelper() {}

    public static final class WarningRingBuffer {
        private static final class Entry {
            final String message;
            int count;
            long lastWallMs;

            Entry(String message, int count, long lastWallMs) {
                this.message = message;
                this.count = count;
                this.lastWallMs = lastWallMs;
            }
        }

        private final int capacity;
        private final LinkedHashMap<String, Entry> entries;

        public WarningRingBuffer() {
            this(DEFAULT_WARN_CAPACITY);
        }

        public WarningRingBuffer(int capacity) {
            this.capacity = Math.max(1, capacity);
            this.entries = new LinkedHashMap<>(16, 0.75f, true);
        }

        public synchronized void record(String rawMessage, long nowWallMs) {
            String clean = sanitizeMessage(rawMessage);
            if (clean.isEmpty()) {
                return;
            }
            Entry existing = entries.get(clean);
            if (existing != null) {
                existing.count++;
                if (nowWallMs > 0L) {
                    existing.lastWallMs = nowWallMs;
                }
                return;
            }
            if (entries.size() >= capacity) {
                String oldestKey = entries.keySet().iterator().next();
                entries.remove(oldestKey);
            }
            entries.put(clean, new Entry(clean, 1, nowWallMs));
        }

        public synchronized String formatLines(long nowWallMs) {
            if (entries.isEmpty()) {
                return "<none>";
            }
            List<Entry> list = new ArrayList<>(entries.values());
            StringBuilder sb = new StringBuilder();
            for (int i = list.size() - 1; i >= 0; i--) {
                Entry e = list.get(i);
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append("  - [x").append(e.count)
                  .append(", ").append(formatAge(e.lastWallMs, nowWallMs))
                  .append("] ").append(e.message);
            }
            return sb.toString();
        }

        public synchronized void clear() {
            entries.clear();
        }

        public synchronized int size() {
            return entries.size();
        }
    }

    public static String sanitizeMessage(String raw) {
        if (raw == null) {
            return "";
        }
        String s = WHITESPACE_RUN.matcher(raw).replaceAll(" ");
        s = URI_PATTERN.matcher(s).replaceAll("<uri>");
        s = PATH_PATTERN.matcher(s).replaceAll("<path>");
        s = s.trim();
        if (s.length() > MAX_WARN_MSG_CHARS) {
            s = s.substring(0, MAX_WARN_MSG_CHARS - 3) + "...";
        }
        return s;
    }

    public static String formatConfigSummary(ConfigManager.Config cfg) {
        if (cfg == null) {
            return "<null>";
        }
        String modeLabel = modeName(cfg.colorMode);
        String finishLabel = (cfg.styleMode == ConfigManager.STYLE_BLUR) ? "BLUR" : "SOLID";
        int blurPx = OneUiBlurSpec.radiusPxFromPercent(cfg.blurIntensity);

        StringBuilder sb = new StringBuilder();
        sb.append("enabled=").append(cfg.masterEnabled)
          .append(" | mode=").append(modeLabel)
          .append(" | finish=").append(finishLabel)
          .append(" | opacity=").append(cfg.opacity).append('%')
          .append(" | blurPx=").append(blurPx)
          .append(" | hideAod=").append(cfg.hideBgOnAod)
          .append(" | gradVert=").append(cfg.gradientVertical)
          .append('\n');

        int ignoredCount = cfg.ignoredLyricsPackages != null ? cfg.ignoredLyricsPackages.size() : 0;
        ConfigManager.CategoryConfig battCfg = cfg.getCategory(ConfigManager.CAT_BATTERY);
        boolean persistBattery = battCfg != null && battCfg.keepChargingCapsuleVisible;

        sb.append("neon=").append(cfg.neonEnabled)
          .append("(preset=").append(cfg.neonPreset)
          .append(",mode=").append(cfg.neonMode)
          .append(") | lyrics=").append(cfg.lyricsEnabled)
          .append("(ignored=").append(ignoredCount)
          .append(") | battery=").append(persistBattery)
          .append(" | lockTimeout=").append(cfg.extendLockscreenTimeout)
          .append("(mediaOnly=").append(cfg.extendLockscreenTimeoutOnlyWithMedia)
          .append(")\n");

        List<String> customTags = new ArrayList<>();
        for (int i = 0; i < ConfigManager.ALL_CATEGORIES.size(); i++) {
            ConfigManager.CategoryMeta meta = ConfigManager.ALL_CATEGORIES.get(i);
            ConfigManager.CategoryConfig cc = cfg.categories.get(meta.id);
            if (cc == null) {
                continue;
            }
            if (!cc.enabled) {
                customTags.add(meta.id + ":OFF");
            } else if (cc.useCustomColor || cc.useCustomOpacity) {
                String tag = cc.useCustomColor ? modeName(cc.customColorMode) : "OPACITY";
                customTags.add(meta.id + ":" + tag);
            }
        }
        sb.append("customCats=").append(customTags.size());
        if (!customTags.isEmpty()) {
            sb.append(" [");
            for (int i = 0; i < customTags.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(customTags.get(i));
            }
            sb.append(']');
        }
        return sb.toString();
    }

    private static String modeName(int mode) {
        switch (mode) {
            case ConfigManager.MODE_LOCK_WALLPAPER:
                return "WALLPAPER";
            case ConfigManager.MODE_GRADIENT:
                return "GRADIENT";
            case ConfigManager.MODE_IMAGE:
                return "IMAGE";
            case ConfigManager.MODE_SHORTS:
                return "SHORTS";
            case ConfigManager.MODE_FIXED_COLOR:
            default:
                return "SOLID";
        }
    }

    public static String formatMethodCandidate(
            String methodName, List<String> paramTypeNames, String returnTypeName) {
        String safeName = sanitizeSlotToken(methodName != null ? methodName : "?");
        StringBuilder sb = new StringBuilder();
        sb.append(safeName).append('(');
        if (paramTypeNames != null) {
            for (int i = 0; i < paramTypeNames.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(sanitizeSlotToken(simpleTypeName(paramTypeNames.get(i))));
            }
        }
        sb.append(")->").append(sanitizeSlotToken(simpleTypeName(returnTypeName)));
        return sb.toString();
    }

    private static String simpleTypeName(String fqcn) {
        if (fqcn == null || fqcn.isEmpty()) {
            return "?";
        }
        int lastDot = fqcn.lastIndexOf('.');
        return (lastDot >= 0 && lastDot + 1 < fqcn.length()) ? fqcn.substring(lastDot + 1) : fqcn;
    }

    private static String sanitizeSlotToken(String token) {
        if (token == null) return "";
        return token.replace('|', '_').replace('=', '_');
    }

    public static String formatAge(long eventWallMs, long nowWallMs) {
        if (eventWallMs <= 0L || nowWallMs <= 0L) {
            return "unknown";
        }
        long diff = nowWallMs - eventWallMs;
        if (diff < 1000L) {
            return "0s ago";
        }
        long secs = diff / 1000L;
        if (secs < 60L) {
            return secs + "s ago";
        }
        long mins = secs / 60L;
        if (mins < 60L) {
            return mins + "m ago";
        }
        long hours = mins / 60L;
        if (hours < 48L) {
            return hours + "h ago";
        }
        long days = hours / 24L;
        return days + "d ago";
    }

    public static String formatDeviceBuildInfo(
            String display, String pda, String secPatch, int semPlatformInt) {
        String primary = (pda != null && !pda.trim().isEmpty())
                ? pda.trim()
                : (display != null ? display.trim() : "");
        String patch = secPatch != null ? secPatch.trim() : "";
        if (primary.isEmpty() && patch.isEmpty() && semPlatformInt <= 0) {
            return "<unavailable>";
        }
        StringBuilder sb = new StringBuilder();
        if (!primary.isEmpty()) {
            sb.append(primary);
        }
        if (!patch.isEmpty()) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append("Patch: ").append(patch);
        }
        if (semPlatformInt > 0) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append("SEM: ").append(semPlatformInt);
        }
        return sb.toString();
    }
}
