package io.github.tavataan.nowbarcolor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java sanitizer and strict JSON payload builder for voluntary DexKit diagnostics uploads.
 * Strips ephemeral PIDs, enforces size bounds, validates header markers, and manually escapes JSON.
 */
public final class DiagnosticsReportSanitizer {

    public static final int MAX_REPORT_CHARS = 20_000;
    public static final int MAX_NOTE_CHARS = 500;

    static final String REQUIRED_HEADER = "=== NowBarColor Diagnostics ===";

    private static final Pattern PID_WITH_TRAILING_COMMA = Pattern.compile("\\bpid\\s*=\\s*\\d+\\s*,\\s*");
    private static final Pattern PID_WITH_LEADING_COMMA = Pattern.compile("\\s*,\\s*\\bpid\\s*=\\s*\\d+");
    private static final Pattern PID_ALONE_PARENS = Pattern.compile("\\(\\s*\\bpid\\s*=\\s*\\d+\\s*\\)");
    private static final Pattern EXCESSIVE_NEWLINES = Pattern.compile("\\n{3,}");

    private DiagnosticsReportSanitizer() {}

    public static String sanitizeReport(String rawReport) {
        if (rawReport == null) {
            return "";
        }
        String normalized = rawReport.replace("\r\n", "\n").replace('\r', '\n');
        normalized = PID_WITH_TRAILING_COMMA.matcher(normalized).replaceAll("");
        normalized = PID_WITH_LEADING_COMMA.matcher(normalized).replaceAll("");
        normalized = PID_ALONE_PARENS.matcher(normalized).replaceAll("");
        normalized = normalized.trim();
        if (normalized.length() > MAX_REPORT_CHARS) {
            normalized = normalized.substring(0, MAX_REPORT_CHARS);
        }
        return normalized;
    }

    public static boolean isValidDiagnosticsReport(String report) {
        if (report == null || report.trim().isEmpty()) {
            return false;
        }
        return report.contains(REQUIRED_HEADER)
                && report.contains("Device:")
                && report.contains("Android:");
    }

    public static String sanitizeNote(String rawNote) {
        if (rawNote == null) {
            return "";
        }
        String normalized = rawNote.replace("\r\n", "\n").replace('\r', '\n');
        normalized = EXCESSIVE_NEWLINES.matcher(normalized).replaceAll("\n\n").trim();
        if (normalized.length() > MAX_NOTE_CHARS) {
            normalized = normalized.substring(0, MAX_NOTE_CHARS).trim();
        }
        return normalized;
    }

    /**
     * Formats a human-readable One UI version summary from {@code ro.build.version.oneui}
     * (preferred) or {@code Build.VERSION.SEM_PLATFORM_INT} fallback.
     */
    public static String formatOneUiVersionSummary(String rawOneUiProp, int semPlatformInt) {
        String prop = rawOneUiProp != null ? rawOneUiProp.trim() : "";
        if (!prop.isEmpty()) {
            if (prop.matches("^\\d+$")) {
                try {
                    int val = Integer.parseInt(prop);
                    if (val >= 10_000) {
                        return formatEncodedVersion(val) + " (oneui=" + val + ")";
                    }
                } catch (NumberFormatException ignored) {}
            } else if (prop.matches("^\\d+(?:\\.\\d+){1,2}$")) {
                return prop + " (oneui=" + prop + ")";
            }
        }
        if (semPlatformInt >= 100_000) {
            int encoded = semPlatformInt - 90_000;
            if (encoded >= 10_000) {
                return formatEncodedVersion(encoded) + " (sem=" + semPlatformInt + ")";
            }
        }
        return "<unavailable>";
    }

    private static String formatEncodedVersion(int encoded) {
        int major = encoded / 10_000;
        int minor = (encoded % 10_000) / 100;
        int patch = encoded % 100;
        if (patch > 0) {
            return major + "." + minor + "." + patch;
        }
        return major + "." + minor;
    }

    public static String buildJsonPayload(String sanitizedReport, String sanitizedNote, String appVersion) {
        String safeReport = sanitizedReport != null ? sanitizedReport : "";
        String safeNote = sanitizedNote != null ? sanitizedNote : "";
        String safeVersion = appVersion != null ? appVersion.trim() : "";

        StringBuilder sb = new StringBuilder(safeReport.length() + safeNote.length() + 96);
        sb.append("{\"report\":");
        appendJsonString(sb, safeReport);
        sb.append(",\"note\":");
        appendJsonString(sb, safeNote);
        sb.append(",\"appVersion\":");
        appendJsonString(sb, safeVersion);
        sb.append('}');
        return sb.toString();
    }

    private static void appendJsonString(StringBuilder sb, String value) {
        sb.append('"');
        int len = value.length();
        for (int i = 0; i < len; i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append("\\u00");
                        int v = c & 0xFF;
                        sb.append(Character.forDigit((v >>> 4) & 0xF, 16));
                        sb.append(Character.forDigit(v & 0xF, 16));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
    }
}
