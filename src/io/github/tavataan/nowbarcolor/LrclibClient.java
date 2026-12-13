package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure HTTPS client for LRCLIB (https://lrclib.net) running exclusively inside
 * the companion app process. Uses {@link HttpURLConnection} with strict timeouts,
 * dynamic User-Agent, 429/503 Retry-After cooldown, /api/get + /api/search fallback,
 * in-flight request deduplication, and SHA-256 disk cache.
 */
public final class LrclibClient {

    private static final String FALLBACK_VERSION = "3.2.0";
    private static final String REPO_URL = "https://github.com/TAVATAAN/OneUI-Now-Bar-Color";
    private static final int CONNECT_TIMEOUT_MS = 4000;
    private static final int READ_TIMEOUT_MS = 5000;

    static final long DEFAULT_RETRY_AFTER_MS = 30_000L;
    static final long MIN_RETRY_AFTER_MS = 1_000L;
    static final long MAX_RETRY_AFTER_MS = 300_000L;

    private static final String[] HTTP_DATE_PATTERNS = {
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEEE, dd-MMM-yy HH:mm:ss zzz",
            "EEE MMM d HH:mm:ss yyyy"
    };

    interface Clock {
        long elapsedRealtime();
        long currentTimeMillis();
    }

    interface HttpTransport {
        HttpResponse get(String url, String userAgent) throws Exception;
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
        public HttpResponse get(String url, String userAgent) throws Exception {
            return httpGet(url, userAgent);
        }
    };

    private static final ConcurrentHashMap<String, Object> IN_FLIGHT_LOCKS = new ConcurrentHashMap<>();
    private static volatile String sCachedUserAgent;
    private static volatile long sCooldownUntilElapsedMs = 0L;
    private static volatile Clock sClock = DEFAULT_CLOCK;
    private static volatile HttpTransport sTransport = DEFAULT_TRANSPORT;

    public static final class FetchResult {
        public final boolean found;
        public final boolean instrumental;
        public final LrcParser.ParsedLyrics parsed;
        public final boolean transientError;
        public final boolean estimated;

        public FetchResult(boolean found, boolean instrumental, LrcParser.ParsedLyrics parsed) {
            this(found, instrumental, parsed, false, false);
        }

        public FetchResult(boolean found, boolean instrumental, LrcParser.ParsedLyrics parsed, boolean transientError) {
            this(found, instrumental, parsed, transientError, false);
        }

        public FetchResult(
                boolean found, boolean instrumental, LrcParser.ParsedLyrics parsed,
                boolean transientError, boolean estimated) {
            this.found = found;
            this.instrumental = instrumental;
            this.parsed = parsed != null ? parsed : new LrcParser.ParsedLyrics(new LrcParser.LyricLine[0], instrumental);
            this.transientError = transientError;
            this.estimated = estimated;
        }

        static FetchResult transientFailure() {
            return new FetchResult(false, false, null, true, false);
        }
    }

    static final class HttpResponse {
        final int code;
        final String body;
        final String retryAfter;

        HttpResponse(int code, String body) {
            this(code, body, null);
        }

        HttpResponse(int code, String body, String retryAfter) {
            this.code = code;
            this.body = body;
            this.retryAfter = retryAfter;
        }
    }

    private LrclibClient() {}

    static void resetForTests(Clock clock, HttpTransport transport) {
        sCooldownUntilElapsedMs = 0L;
        sCachedUserAgent = null;
        IN_FLIGHT_LOCKS.clear();
        sClock = (clock != null) ? clock : DEFAULT_CLOCK;
        sTransport = (transport != null) ? transport : DEFAULT_TRANSPORT;
    }

    static String buildUserAgent(Context ctx) {
        String ver = null;
        if (ctx != null) {
            try {
                PackageManager pm = ctx.getPackageManager();
                if (pm != null) {
                    PackageInfo pi = pm.getPackageInfo(ctx.getPackageName(), 0);
                    if (pi != null && pi.versionName != null) {
                        String trimmed = pi.versionName.trim();
                        if (!trimmed.isEmpty()) {
                            ver = trimmed;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (ver == null || ver.isEmpty()) {
            ver = FALLBACK_VERSION;
        }
        return "NowBarColor/" + ver + " (" + REPO_URL + ")";
    }

    private static String resolveUserAgent(Context ctx) {
        String cached = sCachedUserAgent;
        if (cached != null) return cached;
        String ua = buildUserAgent(ctx);
        if (ctx != null) {
            sCachedUserAgent = ua;
        }
        return ua;
    }

    static long parseRetryAfterMs(String headerValue, long nowWallClockMs) {
        if (headerValue == null) return DEFAULT_RETRY_AFTER_MS;
        String trimmed = headerValue.trim();
        if (trimmed.isEmpty()) return DEFAULT_RETRY_AFTER_MS;
        try {
            long secs = Long.parseLong(trimmed);
            if (secs < 0L) return DEFAULT_RETRY_AFTER_MS;
            if (secs > MAX_RETRY_AFTER_MS / 1000L) return MAX_RETRY_AFTER_MS;
            long ms = secs * 1000L;
            return Math.max(MIN_RETRY_AFTER_MS, Math.min(MAX_RETRY_AFTER_MS, ms));
        } catch (NumberFormatException ignored) {}

        for (String pattern : HTTP_DATE_PATTERNS) {
            try {
                SimpleDateFormat fmt = new SimpleDateFormat(pattern, Locale.US);
                fmt.setTimeZone(TimeZone.getTimeZone("GMT"));
                fmt.setLenient(false);
                Date date = fmt.parse(trimmed);
                if (date != null) {
                    long delta = date.getTime() - nowWallClockMs;
                    if (delta <= 0L) return DEFAULT_RETRY_AFTER_MS;
                    return Math.max(MIN_RETRY_AFTER_MS, Math.min(MAX_RETRY_AFTER_MS, delta));
                }
            } catch (Throwable ignored) {}
        }
        return DEFAULT_RETRY_AFTER_MS;
    }

    static boolean isInCooldown() {
        return getCooldownRemainingMs() > 0L;
    }

    static long getCooldownRemainingMs() {
        long until = sCooldownUntilElapsedMs;
        if (until <= 0L) return 0L;
        long rem = until - sClock.elapsedRealtime();
        return rem > 0L ? rem : 0L;
    }

    private static void triggerCooldown(String retryAfterHeader) {
        Clock clock = sClock;
        long delayMs = parseRetryAfterMs(retryAfterHeader, clock.currentTimeMillis());
        long until = clock.elapsedRealtime() + delayMs;
        if (until > sCooldownUntilElapsedMs) {
            sCooldownUntilElapsedMs = until;
        }
    }

    public static final class CandidateMatch {
        public final boolean found;
        public final boolean instrumental;
        public final String syncedLyrics;
        public final String plainLyrics;
        public final double durationSec;
        public final String trackName;
        public final String artistName;
        public final int score;

        public CandidateMatch(
                boolean found,
                boolean instrumental,
                String syncedLyrics,
                String plainLyrics,
                double durationSec,
                String trackName,
                String artistName,
                int score) {
            this.found = found;
            this.instrumental = instrumental;
            this.syncedLyrics = syncedLyrics != null ? syncedLyrics : "";
            this.plainLyrics = plainLyrics != null ? plainLyrics : "";
            this.durationSec = durationSec;
            this.trackName = trackName != null ? trackName : "";
            this.artistName = artistName != null ? artistName : "";
            this.score = score;
        }
    }

    public static FetchResult fetchBlocking(
            Context ctx, String artist, String title, String album, long durationMs) {
        return fetchBlocking(ctx, artist, title, album, durationMs, "");
    }

    public static FetchResult fetchBlocking(
            Context ctx,
            String artist,
            String title,
            String album,
            long durationMs,
            String sourcePackage) {
        LyricsMetadataSanitizer.SanitizedQuery query =
                LyricsMetadataSanitizer.sanitize(artist, title, album, sourcePackage);
        if (query.cleanTitle.isEmpty()) {
            return new FetchResult(false, false, null);
        }
        int durationSec = durationMs > 0L ? (int) Math.round(durationMs / 1000.0) : 0;
        String cacheArtist = !query.canonicalCacheArtist.isEmpty()
                ? query.canonicalCacheArtist : query.cleanArtist;
        String cacheTitle = !query.canonicalCacheTitle.isEmpty()
                ? query.canonicalCacheTitle : query.cleanTitle;

        String lockKey = LyricsCache.buildCacheKeyHex(cacheArtist, cacheTitle, durationSec);
        Object lock = IN_FLIGHT_LOCKS.get(lockKey);
        if (lock == null) {
            Object newLock = new Object();
            Object prev = IN_FLIGHT_LOCKS.putIfAbsent(lockKey, newLock);
            lock = (prev != null) ? prev : newLock;
        }

        synchronized (lock) {
            try {
                LyricsCache.CacheEntry cached = LyricsCache.get(ctx, cacheArtist, cacheTitle, durationSec);
                if (cached != null) {
                    if (!cached.found || cached.instrumental || cached.syncedLyrics.isEmpty()) {
                        return new FetchResult(cached.found, cached.instrumental, null, false, cached.estimated);
                    }
                    LrcParser.ParsedLyrics parsed = LrcParser.parse(cached.syncedLyrics);
                    return new FetchResult(parsed.lines.length > 0, parsed.instrumental, parsed, false, cached.estimated);
                }

                return fetchFromNetworkAndCache(ctx, query, cacheArtist, cacheTitle, durationSec);
            } finally {
                IN_FLIGHT_LOCKS.remove(lockKey, lock);
            }
        }
    }

    private static FetchResult fetchFromNetworkAndCache(
            Context ctx,
            LyricsMetadataSanitizer.SanitizedQuery q,
            String cacheArtist,
            String cacheTitle,
            int durationSec) {
        if (isInCooldown()) {
            return FetchResult.transientFailure();
        }
        String userAgent = resolveUserAgent(ctx);
        String bestPlainFallback = null;
        int requestsUsed = 0;
        final int maxRequests = 3;

        // 1. Direct /api/get for STRUCTURED_AUDIO and HYBRID_MUSIC_VIDEO
        if (q.sourceProfile != LyricsPackageFilter.SourceProfile.VIDEO_UGC) {
            try {
                requestsUsed++;
                StringBuilder url = new StringBuilder("https://lrclib.net/api/get?track_name=");
                url.append(encode(q.cleanTitle));
                if (!q.cleanArtist.isEmpty()) {
                    url.append("&artist_name=").append(encode(q.cleanArtist));
                }
                if (!q.rawAlbum.isEmpty() && !q.wasSplitFromTitle && !q.hasVideoNoiseHint) {
                    url.append("&album_name=").append(encode(q.rawAlbum));
                }
                if (durationSec > 0) {
                    url.append("&duration=").append(durationSec);
                }
                HttpResponse resp = sTransport.get(url.toString(), userAgent);
                if (resp == null || resp.code <= 0) {
                    return FetchResult.transientFailure();
                }
                if (resp.code == 429 || resp.code == 503) {
                    triggerCooldown(resp.retryAfter);
                    return FetchResult.transientFailure();
                }
                if (resp.code >= 500 || (resp.code >= 400 && resp.code != 404)) {
                    return FetchResult.transientFailure();
                }
                if (resp.code == 200) {
                    if (resp.body == null) {
                        return FetchResult.transientFailure();
                    }
                    JSONObject obj = new JSONObject(resp.body);
                    boolean instrumental = obj.optBoolean("instrumental", false);
                    String synced = cleanNullableString(obj.optString("syncedLyrics", ""));
                    if (instrumental) {
                        LyricsCache.put(ctx, cacheArtist, cacheTitle, durationSec, false, true, "", false);
                        return new FetchResult(false, true, null);
                    }
                    if (!synced.isEmpty()) {
                        LrcParser.ParsedLyrics parsed = LrcParser.parse(synced);
                        if (parsed.lines.length > 0) {
                            LyricsCache.put(ctx, cacheArtist, cacheTitle, durationSec, true, parsed.instrumental, synced, false);
                            return new FetchResult(true, parsed.instrumental, parsed, false, false);
                        }
                    }
                    String plain = cleanNullableString(obj.optString("plainLyrics", ""));
                    if (!plain.isEmpty()) {
                        bestPlainFallback = plain;
                    }
                }
            } catch (Throwable t) {
                return FetchResult.transientFailure();
            }
        }

        if (isInCooldown()) {
            return FetchResult.transientFailure();
        }

        // 2. Primary /api/search using cleanTitle + cleanArtist
        if (requestsUsed < maxRequests) {
            try {
                requestsUsed++;
                String url = buildSearchUrl(q.cleanTitle, q.cleanArtist, false);
                HttpResponse resp = sTransport.get(url, userAgent);
                if (resp == null || resp.code <= 0) {
                    return FetchResult.transientFailure();
                }
                if (resp.code == 429 || resp.code == 503) {
                    triggerCooldown(resp.retryAfter);
                    return FetchResult.transientFailure();
                }
                if (resp.code >= 500 || (resp.code >= 400 && resp.code != 404)) {
                    return FetchResult.transientFailure();
                }
                if (resp.code == 200) {
                    if (resp.body == null) {
                        return FetchResult.transientFailure();
                    }
                    JSONArray arr = new JSONArray(resp.body);
                    CandidateMatch match = selectBestCandidate(
                            arr, q.cleanTitle, q.cleanArtist, durationSec, q.sourceProfile, true);
                    if (!match.found && q.hasSwappedCandidate) {
                        match = selectBestCandidate(
                                arr, q.swappedTitle, q.swappedArtist, durationSec, q.sourceProfile, true);
                    }
                    if (match.found) {
                        if (!match.syncedLyrics.isEmpty()) {
                            LrcParser.ParsedLyrics parsed = LrcParser.parse(match.syncedLyrics);
                            if (parsed.lines.length > 0) {
                                LyricsCache.put(ctx, cacheArtist, cacheTitle, durationSec,
                                        true, parsed.instrumental, match.syncedLyrics, false);
                                return new FetchResult(true, parsed.instrumental, parsed, false, false);
                            }
                        }
                        if (match.instrumental && bestPlainFallback == null) {
                            LyricsCache.put(ctx, cacheArtist, cacheTitle, durationSec, false, true, "", false);
                            return new FetchResult(false, true, null);
                        }
                        if (bestPlainFallback == null && !match.plainLyrics.isEmpty()) {
                            bestPlainFallback = match.plainLyrics;
                        }
                    }
                }
            } catch (Throwable t) {
                return FetchResult.transientFailure();
            }
        }

        // 3. Single bounded /api/search?q= fallback for UGC/Hybrid when coreTitle or swapped candidate differs
        boolean shouldTryRelaxedQuery = requestsUsed < maxRequests
                && (!q.coreTitle.equalsIgnoreCase(q.cleanTitle) || q.hasSwappedCandidate)
                && (q.sourceProfile != LyricsPackageFilter.SourceProfile.STRUCTURED_AUDIO || q.wasSplitFromTitle);
        if (shouldTryRelaxedQuery) {
            if (isInCooldown()) {
                return FetchResult.transientFailure();
            }
            try {
                requestsUsed++;
                String qStr = q.cleanArtist.isEmpty()
                        ? q.coreTitle
                        : (q.cleanArtist + " " + q.coreTitle);
                String url = buildSearchUrl(qStr, "", true);
                HttpResponse resp = sTransport.get(url, userAgent);
                if (resp == null || resp.code <= 0) {
                    return FetchResult.transientFailure();
                }
                if (resp.code == 429 || resp.code == 503) {
                    triggerCooldown(resp.retryAfter);
                    return FetchResult.transientFailure();
                }
                if (resp.code >= 500 || (resp.code >= 400 && resp.code != 404)) {
                    return FetchResult.transientFailure();
                }
                if (resp.code == 200) {
                    if (resp.body == null) {
                        return FetchResult.transientFailure();
                    }
                    JSONArray arr = new JSONArray(resp.body);
                    CandidateMatch match = selectBestCandidate(
                            arr, q.coreTitle, q.cleanArtist, durationSec, q.sourceProfile, true);
                    if (!match.found && q.hasSwappedCandidate) {
                        match = selectBestCandidate(
                                arr, q.swappedTitle, q.swappedArtist, durationSec, q.sourceProfile, true);
                    }
                    if (match.found) {
                        if (!match.syncedLyrics.isEmpty()) {
                            LrcParser.ParsedLyrics parsed = LrcParser.parse(match.syncedLyrics);
                            if (parsed.lines.length > 0) {
                                LyricsCache.put(ctx, cacheArtist, cacheTitle, durationSec,
                                        true, parsed.instrumental, match.syncedLyrics, false);
                                return new FetchResult(true, parsed.instrumental, parsed, false, false);
                            }
                        }
                        if (bestPlainFallback == null && !match.plainLyrics.isEmpty()) {
                            bestPlainFallback = match.plainLyrics;
                        }
                    }
                }
            } catch (Throwable t) {
                return FetchResult.transientFailure();
            }
        }

        // 4. Plain-lyrics timing estimation fallback (only when syncedLyrics is absent)
        if (bestPlainFallback != null && durationSec * 1000L >= 15_000L) {
            LrcParser.ParsedLyrics estParsed = LrcParser.parsePlainLyrics(bestPlainFallback, durationSec * 1000L);
            if (estParsed.lines.length >= 2) {
                String estLrc = LrcParser.formatAsLrc(estParsed);
                if (!estLrc.isEmpty()) {
                    LyricsCache.put(ctx, cacheArtist, cacheTitle, durationSec, true, false, estLrc, true);
                    return new FetchResult(true, false, estParsed, false, true);
                }
            }
        }

        // Cache negative result (24h TTL) ONLY after confirmed 404 or valid 200 without matching lyrics
        LyricsCache.put(ctx, cacheArtist, cacheTitle, durationSec, false, false, "", false);
        return new FetchResult(false, false, null);
    }

    private static String buildSearchUrl(String trackOrQ, String artist, boolean freeTextQuery) {
        if (freeTextQuery || artist == null || artist.trim().isEmpty()) {
            String fullQ = (artist != null && !artist.trim().isEmpty())
                    ? (artist.trim() + " " + trackOrQ)
                    : trackOrQ;
            return "https://lrclib.net/api/search?q=" + encode(fullQ);
        }
        return "https://lrclib.net/api/search?track_name=" + encode(trackOrQ)
                + "&artist_name=" + encode(artist);
    }

    /**
     * Pure deterministic candidate ranker with strict anti-false-positive gates and
     * source-profile-aware duration tolerances.
     */
    public static CandidateMatch selectBestCandidate(
            JSONArray candidates,
            String targetTitle,
            String targetArtist,
            int targetDurationSec,
            LyricsPackageFilter.SourceProfile profile,
            boolean allowPlainLyricsFallback) {
        if (candidates == null || candidates.length() == 0) {
            return new CandidateMatch(false, false, "", "", 0.0, "", "", 0);
        }

        String normTargetTitle = LyricsMetadataSanitizer.normalizeForMatch(targetTitle);
        String baseTargetTitle = LyricsMetadataSanitizer.normalizeForMatch(
                LyricsMetadataSanitizer.buildCoreTitle(targetTitle));
        if (baseTargetTitle.isEmpty()) {
            baseTargetTitle = normTargetTitle;
        }
        if (normTargetTitle.isEmpty()) {
            return new CandidateMatch(false, false, "", "", 0.0, "", "", 0);
        }
        String normTargetArtist = LyricsMetadataSanitizer.normalizeForMatch(targetArtist);

        boolean relaxed = (profile == LyricsPackageFilter.SourceProfile.VIDEO_UGC
                || profile == LyricsPackageFilter.SourceProfile.HYBRID_MUSIC_VIDEO);
        double maxDiffSec = relaxed ? 30.0 : 12.0;
        double idealDiffSec = relaxed ? 8.0 : 3.0;
        boolean targetRequestsInstrumental = containsInstrumentalKeyword(normTargetTitle);

        CandidateMatch best = null;
        int bestScore = Integer.MIN_VALUE;

        for (int i = 0; i < candidates.length(); i++) {
            JSONObject item = candidates.optJSONObject(i);
            if (item == null) {
                continue;
            }
            double itemDur = item.optDouble("duration", 0.0);
            double durationDiff = (targetDurationSec > 0 && itemDur > 0.0)
                    ? Math.abs(itemDur - targetDurationSec) : 0.0;
            if (targetDurationSec > 0 && itemDur > 0.0 && durationDiff > maxDiffSec) {
                continue;
            }

            String candTrack = item.optString("trackName", "").trim();
            String candArtist = item.optString("artistName", "").trim();
            String normCandTitle = LyricsMetadataSanitizer.normalizeForMatch(candTrack);
            if (normCandTitle.isEmpty()) {
                continue;
            }
            String baseCandTitle = LyricsMetadataSanitizer.normalizeForMatch(
                    LyricsMetadataSanitizer.buildCoreTitle(candTrack));
            if (baseCandTitle.isEmpty()) {
                baseCandTitle = normCandTitle;
            }
            String normCandArtist = LyricsMetadataSanitizer.normalizeForMatch(candArtist);

            double rawTitleSim = computeTokenSimilarity(normTargetTitle, normCandTitle);
            double baseTitleSim = computeTokenSimilarity(baseTargetTitle, baseCandTitle);
            double titleSim = Math.max(rawTitleSim, baseTitleSim);

            if (normTargetTitle.length() <= 3) {
                if (!normCandTitle.equals(normTargetTitle) && !baseCandTitle.equals(baseTargetTitle)) {
                    continue;
                }
            }

            if (normTargetArtist.isEmpty()) {
                if (titleSim < 0.85) {
                    continue;
                }
            } else {
                if (titleSim < 0.65) {
                    continue;
                }
                double artistSim = computeTokenSimilarity(normTargetArtist, normCandArtist);
                boolean artistContained = normCandArtist.contains(normTargetArtist)
                        || normTargetArtist.contains(normCandArtist);
                if (artistSim < 0.50 && !(artistContained && Math.min(normTargetArtist.length(), normCandArtist.length()) >= 4)) {
                    continue;
                }
            }

            boolean itemInstrumental = item.optBoolean("instrumental", false);
            String synced = cleanNullableString(item.optString("syncedLyrics", ""));
            boolean hasValidSynced = !synced.isEmpty() && LrcParser.parse(synced).lines.length > 0;
            String plain = cleanNullableString(item.optString("plainLyrics", ""));
            boolean hasValidPlain = !plain.isEmpty();

            if (!hasValidSynced && !(hasValidPlain && allowPlainLyricsFallback) && !itemInstrumental) {
                continue;
            }

            int score = 0;
            if (hasValidSynced) {
                score += 120;
            } else if (hasValidPlain && allowPlainLyricsFallback) {
                score += 35;
            } else {
                score += 10;
            }

            if (normCandTitle.equals(normTargetTitle)) {
                score += 100;
            } else if (baseCandTitle.equals(baseTargetTitle)) {
                score += 85;
            } else {
                score += (int) Math.round(titleSim * 70.0);
            }

            if (!normTargetArtist.isEmpty()) {
                double artistSim = computeTokenSimilarity(normTargetArtist, normCandArtist);
                if (normCandArtist.equals(normTargetArtist)) {
                    score += 80;
                } else {
                    score += (int) Math.round(artistSim * 50.0);
                }
            }

            if (targetDurationSec > 0 && itemDur > 0.0) {
                if (durationDiff <= idealDiffSec) {
                    score += (int) Math.round((idealDiffSec - durationDiff) * 3.0);
                } else {
                    score -= (int) Math.round((durationDiff - idealDiffSec) * 2.0);
                }
            }

            if (!targetRequestsInstrumental && containsInstrumentalKeyword(normCandTitle)) {
                score -= 45;
            }

            if (best == null || score > bestScore) {
                bestScore = score;
                best = new CandidateMatch(
                        true,
                        itemInstrumental && !hasValidSynced && !hasValidPlain,
                        hasValidSynced ? synced : "",
                        hasValidPlain ? plain : "",
                        itemDur,
                        candTrack,
                        candArtist,
                        score);
            }
        }

        if (best != null) {
            return best;
        }
        return new CandidateMatch(false, false, "", "", 0.0, "", "", 0);
    }

    private static double computeTokenSimilarity(String normA, String normB) {
        if (normA == null || normB == null || normA.isEmpty() || normB.isEmpty()) {
            return 0.0;
        }
        if (normA.equals(normB)) {
            return 1.0;
        }
        Set<String> setA = tokenizeNormalized(normA);
        Set<String> setB = tokenizeNormalized(normB);
        if (setA.isEmpty() || setB.isEmpty()) {
            return 0.0;
        }
        int intersection = 0;
        for (String tok : setA) {
            if (setB.contains(tok)) {
                intersection++;
            }
        }
        if (intersection == 0) {
            return 0.0;
        }
        int union = setA.size() + setB.size() - intersection;
        double jaccard = (union > 0) ? (intersection / (double) union) : 0.0;
        double containment = intersection / (double) Math.min(setA.size(), setB.size());
        return 0.55 * jaccard + 0.45 * containment;
    }

    private static Set<String> tokenizeNormalized(String norm) {
        if (norm == null || norm.isEmpty()) {
            return Collections.emptySet();
        }
        String[] parts = norm.split("\\s+");
        Set<String> out = new HashSet<>(parts.length);
        for (String p : parts) {
            if (!p.isEmpty()) {
                out.add(p);
            }
        }
        return out;
    }

    private static boolean containsInstrumentalKeyword(String normTitle) {
        if (normTitle == null || normTitle.isEmpty()) {
            return false;
        }
        Set<String> tokens = tokenizeNormalized(normTitle);
        return tokens.contains("instrumental") || tokens.contains("karaoke");
    }

    private static String cleanNullableString(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        return "null".equalsIgnoreCase(trimmed) ? "" : trimmed;
    }

    private static String encode(String s) {
        try {
            return URLEncoder.encode(s, StandardCharsets.UTF_8.name());
        } catch (Throwable t) {
            return "";
        }
    }

    private static HttpResponse httpGet(String urlStr, String userAgent) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setRequestProperty("User-Agent", userAgent);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            String retryAfter = conn.getHeaderField("Retry-After");
            String body = null;
            if (code == 200) {
                InputStream stream = conn.getInputStream();
                if (stream != null) {
                    try (InputStream in = stream) {
                        ByteArrayOutputStream bos = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                        }
                        body = bos.toString(StandardCharsets.UTF_8.name());
                    }
                }
            }
            return new HttpResponse(code, body, retryAfter);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
