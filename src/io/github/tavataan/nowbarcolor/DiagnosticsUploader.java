package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Opt-in companion-app HTTPS uploader for voluntary diagnostics submission.
 * Never invoked automatically or from SystemUI / AODService processes.
 */
public final class DiagnosticsUploader {

    public static final String DIAGNOSTICS_ENDPOINT_URL =
            "https://nowbar-diag.tavataan.workers.dev/report";

    public static final long COOLDOWN_MS = 6L * 60L * 60L * 1000L; // 6 hours
    public static final long TIMEOUT_COOLDOWN_MS = 30_000L;
    private static final String PREFS_NAME = "nowbar_diag_prefs";
    private static final String KEY_COOLDOWN_UNTIL_WALL_MS = "diag_cooldown_until_wall_ms";
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 12000;
    private static final String FALLBACK_VERSION = "3.2.0";

    public enum Status {
        SUCCESS,
        COOLDOWN,
        INVALID_REPORT,
        RATE_LIMITED,
        NETWORK_ERROR,
        NOT_CONFIGURED
    }

    public static final class UploadResult {
        public final Status status;
        public final int httpCode;
        public final long remainingCooldownSeconds;
        public final String detail;

        public UploadResult(Status status, int httpCode, long remainingCooldownSeconds, String detail) {
            this.status = status;
            this.httpCode = httpCode;
            this.remainingCooldownSeconds = Math.max(0L, remainingCooldownSeconds);
            this.detail = detail != null ? detail : "";
        }
    }

    public interface Callback {
        void onComplete(UploadResult result);
    }

    interface Clock {
        long elapsedRealtime();
        long currentTimeMillis();
    }

    interface HttpTransport {
        HttpResponse postJson(String endpointUrl, String jsonBody, String userAgent) throws Exception;
    }

    static final class HttpResponse {
        final int code;
        final String retryAfter;
        final String body;

        HttpResponse(int code, String retryAfter, String body) {
            this.code = code;
            this.retryAfter = retryAfter;
            this.body = body;
        }
    }

    private static final Clock DEFAULT_CLOCK = new Clock() {
        @Override
        public long elapsedRealtime() {
            try {
                return SystemClock.elapsedRealtime();
            } catch (Throwable ignored) {
                return System.nanoTime() / 1_000_000L;
            }
        }

        @Override
        public long currentTimeMillis() {
            return System.currentTimeMillis();
        }
    };

    private static final HttpTransport DEFAULT_TRANSPORT = new HttpTransport() {
        @Override
        public HttpResponse postJson(String endpointUrl, String jsonBody, String userAgent) throws Exception {
            return httpPostJson(endpointUrl, jsonBody, userAgent);
        }
    };

    private static final ExecutorService UPLOAD_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean sInFlight = new AtomicBoolean(false);
    private static volatile long sCooldownUntilElapsedMs = -1L;
    private static volatile Clock sClock = DEFAULT_CLOCK;
    private static volatile HttpTransport sTransport = DEFAULT_TRANSPORT;

    private DiagnosticsUploader() {}

    static void resetForTests(Clock clock, HttpTransport transport) {
        sInFlight.set(false);
        sCooldownUntilElapsedMs = -1L;
        sClock = (clock != null) ? clock : DEFAULT_CLOCK;
        sTransport = (transport != null) ? transport : DEFAULT_TRANSPORT;
    }

    public static boolean isInFlight() {
        return sInFlight.get();
    }

    public static long getCooldownRemainingMs() {
        return getCooldownRemainingMs(null);
    }

    public static long getCooldownRemainingMs(Context ctx) {
        long nowElapsed = sClock.elapsedRealtime();
        long untilElapsed = sCooldownUntilElapsedMs;
        if (untilElapsed > nowElapsed) {
            long rem = untilElapsed - nowElapsed;
            if (rem <= COOLDOWN_MS) {
                return rem;
            }
            sCooldownUntilElapsedMs = nowElapsed + COOLDOWN_MS;
            return COOLDOWN_MS;
        }
        if (untilElapsed >= 0L) {
            sCooldownUntilElapsedMs = -1L;
        }
        if (ctx != null) {
            try {
                SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                long untilWall = sp.getLong(KEY_COOLDOWN_UNTIL_WALL_MS, 0L);
                if (untilWall > 0L) {
                    long remWall = untilWall - sClock.currentTimeMillis();
                    if (remWall > 0L) {
                        long clamped = Math.min(COOLDOWN_MS, remWall);
                        sCooldownUntilElapsedMs = nowElapsed + clamped;
                        return clamped;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return 0L;
    }

    public static int getCooldownRemainingSeconds() {
        return getCooldownRemainingSeconds(null);
    }

    public static int getCooldownRemainingSeconds(Context ctx) {
        long remMs = getCooldownRemainingMs(ctx);
        if (remMs <= 0L) {
            return 0;
        }
        return (int) ((remMs + 999L) / 1000L);
    }

    private static void applyCooldownMs(Context ctx, long durationMs) {
        long clamped = Math.max(0L, Math.min(COOLDOWN_MS, durationMs));
        if (clamped <= 0L) return;
        sCooldownUntilElapsedMs = sClock.elapsedRealtime() + clamped;
        if (ctx != null) {
            try {
                SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                sp.edit().putLong(KEY_COOLDOWN_UNTIL_WALL_MS, sClock.currentTimeMillis() + clamped).apply();
            } catch (Throwable ignored) {}
        }
    }

    public static String formatCooldownRemaining(long remainingSeconds) {
        if (remainingSeconds <= 0L) return "1s";
        if (remainingSeconds < 60L) return remainingSeconds + "s";
        long totalMinutes = (remainingSeconds + 59L) / 60L;
        if (totalMinutes < 60L) return totalMinutes + "m";
        long hours = totalMinutes / 60L;
        long mins = totalMinutes % 60L;
        return mins == 0L ? (hours + "h") : (hours + "h " + mins + "m");
    }

    static boolean isEndpointConfigured(String endpointUrl) {
        if (endpointUrl == null) {
            return false;
        }
        String trimmed = endpointUrl.trim();
        return !trimmed.isEmpty()
                && trimmed.startsWith("https://")
                && !trimmed.contains("TU-WORKER");
    }

    static String resolveAppVersion(Context ctx) {
        if (ctx != null) {
            try {
                PackageManager pm = ctx.getPackageManager();
                if (pm != null) {
                    PackageInfo pi = pm.getPackageInfo(ctx.getPackageName(), 0);
                    if (pi != null && pi.versionName != null) {
                        String trimmed = pi.versionName.trim();
                        if (!trimmed.isEmpty()) {
                            return trimmed;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return FALLBACK_VERSION;
    }

    public static void upload(
            final Context ctx,
            final String rawReport,
            final String rawNote,
            final Callback callback) {
        final Context appCtx = (ctx != null) ? ctx.getApplicationContext() : null;
        final Context effectiveCtx = (appCtx != null) ? appCtx : ctx;

        if (!isEndpointConfigured(DIAGNOSTICS_ENDPOINT_URL)) {
            postResult(callback, new UploadResult(Status.NOT_CONFIGURED, 0, 0L, "Endpoint not configured"));
            return;
        }
        final String sanitizedReport = DiagnosticsReportSanitizer.sanitizeReport(rawReport);
        if (!DiagnosticsReportSanitizer.isValidDiagnosticsReport(sanitizedReport)) {
            postResult(callback, new UploadResult(Status.INVALID_REPORT, 0, 0L, "Invalid diagnostics report"));
            return;
        }
        int remainingCooldownSec = getCooldownRemainingSeconds(effectiveCtx);
        if (remainingCooldownSec > 0) {
            postResult(callback, new UploadResult(Status.COOLDOWN, 0, remainingCooldownSec, "Cooldown active"));
            return;
        }
        // Acquire sInFlight synchronously on caller thread BEFORE queuing to prevent double-tap spam.
        if (!sInFlight.compareAndSet(false, true)) {
            postResult(callback, new UploadResult(
                    Status.COOLDOWN, 0, Math.max(1L, remainingCooldownSec), "Upload already in flight"));
            return;
        }

        final String appVersion = resolveAppVersion(effectiveCtx);
        final String userAgent = LrclibClient.buildUserAgent(effectiveCtx);

        try {
            UPLOAD_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    final UploadResult result = uploadBlockingInternal(
                            DIAGNOSTICS_ENDPOINT_URL, sanitizedReport, rawNote,
                            appVersion, userAgent, effectiveCtx, true);
                    postResult(callback, result);
                }
            });
        } catch (Throwable t) {
            sInFlight.set(false);
            postResult(callback, new UploadResult(Status.NETWORK_ERROR, 0, 0L,
                    t.getClass().getSimpleName() + (t.getMessage() != null ? ": " + t.getMessage() : "")));
        }
    }

    private static void postResult(final Callback callback, final UploadResult result) {
        if (callback == null) return;
        MAIN_HANDLER.post(new Runnable() {
            @Override
            public void run() {
                callback.onComplete(result);
            }
        });
    }

    static UploadResult uploadBlocking(
            String endpointUrl,
            String rawReport,
            String rawNote,
            String appVersion,
            String userAgent) {
        return uploadBlockingInternal(endpointUrl, rawReport, rawNote, appVersion, userAgent, null, false);
    }

    private static UploadResult uploadBlockingInternal(
            String endpointUrl,
            String rawReport,
            String rawNote,
            String appVersion,
            String userAgent,
            Context ctx,
            boolean inFlightPreAcquired) {
        if (!inFlightPreAcquired) {
            if (!isEndpointConfigured(endpointUrl)) {
                return new UploadResult(Status.NOT_CONFIGURED, 0, 0L, "Endpoint not configured");
            }
            String sanitizedCheck = DiagnosticsReportSanitizer.sanitizeReport(rawReport);
            if (!DiagnosticsReportSanitizer.isValidDiagnosticsReport(sanitizedCheck)) {
                return new UploadResult(Status.INVALID_REPORT, 0, 0L, "Invalid diagnostics report");
            }
            int remainingCooldownSec = getCooldownRemainingSeconds(ctx);
            if (remainingCooldownSec > 0) {
                return new UploadResult(Status.COOLDOWN, 0, remainingCooldownSec, "Cooldown active");
            }
            if (!sInFlight.compareAndSet(false, true)) {
                return new UploadResult(Status.COOLDOWN, 0, Math.max(1, remainingCooldownSec), "Upload already in flight");
            }
            rawReport = sanitizedCheck;
        }

        try {
            String sanitizedNote = DiagnosticsReportSanitizer.sanitizeNote(rawNote);
            String payload = DiagnosticsReportSanitizer.buildJsonPayload(
                    rawReport, sanitizedNote, appVersion);
            String ua = (userAgent != null && !userAgent.trim().isEmpty())
                    ? userAgent
                    : LrclibClient.buildUserAgent(null);

            HttpResponse resp = sTransport.postJson(endpointUrl.trim(), payload, ua);
            if (resp == null) {
                return new UploadResult(Status.NETWORK_ERROR, 0, 0L, "Empty response");
            }
            if (resp.code >= 200 && resp.code <= 299) {
                applyCooldownMs(ctx, COOLDOWN_MS);
                return new UploadResult(Status.SUCCESS, resp.code, COOLDOWN_MS / 1000L, "");
            }
            if (resp.code == 429) {
                long retryAfterSec = parseRetryAfterSeconds(resp.retryAfter);
                if (retryAfterSec > 0L) {
                    applyCooldownMs(ctx, retryAfterSec * 1000L);
                }
                return new UploadResult(Status.RATE_LIMITED, 429, retryAfterSec, resp.body);
            }
            return new UploadResult(Status.NETWORK_ERROR, resp.code, 0L, "HTTP " + resp.code);
        } catch (java.net.SocketTimeoutException ste) {
            // Read timeout can occur after Cloudflare already accepted and forwarded the payload.
            applyCooldownMs(ctx, TIMEOUT_COOLDOWN_MS);
            return new UploadResult(Status.NETWORK_ERROR, 0, TIMEOUT_COOLDOWN_MS / 1000L,
                    ste.getClass().getSimpleName() + (ste.getMessage() != null ? ": " + ste.getMessage() : ""));
        } catch (Throwable t) {
            return new UploadResult(Status.NETWORK_ERROR, 0, 0L,
                    t.getClass().getSimpleName() + (t.getMessage() != null ? ": " + t.getMessage() : ""));
        } finally {
            sInFlight.set(false);
        }
    }

    private static long parseRetryAfterSeconds(String retryAfter) {
        if (retryAfter == null || retryAfter.trim().isEmpty()) {
            return 0L;
        }
        try {
            long sec = Long.parseLong(retryAfter.trim());
            return Math.max(0L, sec);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static HttpResponse httpPostJson(String urlStr, String jsonBody, String userAgent) throws Exception {
        HttpURLConnection conn = null;
        try {
            byte[] payloadBytes = jsonBody.getBytes(StandardCharsets.UTF_8);
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setFixedLengthStreamingMode(payloadBytes.length);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", userAgent);

            try (OutputStream out = conn.getOutputStream()) {
                out.write(payloadBytes);
                out.flush();
            }

            int code = conn.getResponseCode();
            String retryAfter = conn.getHeaderField("Retry-After");
            InputStream stream = (code >= 200 && code < 400)
                    ? conn.getInputStream()
                    : conn.getErrorStream();
            String body = "";
            if (stream != null) {
                try (InputStream in = stream) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                    body = bos.toString(StandardCharsets.UTF_8.name());
                }
            }
            return new HttpResponse(code, retryAfter, body);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
