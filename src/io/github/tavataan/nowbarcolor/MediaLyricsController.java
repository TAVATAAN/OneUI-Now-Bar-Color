package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.Choreographer;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hook-side Synced Lyrics controller running inside {@code com.android.systemui}.
 * Renders animated lyrics strictly onto the collapsed Media capsule's background
 * surface via {@link View#getOverlay()} and {@link LyricsBackgroundDrawable},
 * leaving Samsung's native {@code stack_card_main_text} intact while coordinating
 * temporary title restoration during instrumental gaps or songs without lyrics.
 */
public final class MediaLyricsController {

    public interface Gate {
        boolean canAnimateLyrics(View card);
        String resolvePackageHint(View card);
        void onTemporaryTitleVisibilityChanged(View card, boolean showTitle);
        default void onForegroundStateChanged(View card, boolean lyricsSessionActive, boolean instrumentalPauseActive) {}
        default void onPlaybackStateChanged(boolean playing) {}
    }

    private static final class CachedSong {
        final boolean found;
        final boolean instrumental;
        final boolean estimated;
        final long[] timestamps;
        final String[] lines;
        final LrcParser.WordSegment[][] words;

        CachedSong(boolean found, boolean instrumental, long[] timestamps,
                   String[] lines, LrcParser.WordSegment[][] words) {
            this(found, instrumental, timestamps, lines, words, false);
        }

        CachedSong(boolean found, boolean instrumental, long[] timestamps,
                   String[] lines, LrcParser.WordSegment[][] words, boolean estimated) {
            this.found = found;
            this.instrumental = instrumental;
            this.estimated = estimated;
            this.timestamps = timestamps != null ? timestamps : new long[0];
            this.lines = lines != null ? lines : new String[0];
            this.words = words != null ? words : new LrcParser.WordSegment[0][];
        }
    }

    private static volatile MediaLyricsController sInstance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ipcExecutor = Executors.newSingleThreadExecutor();
    private final LruCache<String, CachedSong> memoryCache = new LruCache<>(16);
    private final LyricsBackgroundDrawable drawable = new LyricsBackgroundDrawable();

    private Context appContext;
    private MediaSessionManager sessionManager;
    private MediaController activeController;
    private MediaController.Callback controllerCallback;
    private boolean sessionListenerRegistered = false;

    private Gate gate;
    private ConfigManager.Config currentConfig;
    private WeakReference<View> activeCardRef = new WeakReference<>(null);
    private WeakReference<View> activeSurfaceRef = new WeakReference<>(null);
    private boolean overlayAttached = false;
    private boolean layoutListenerAttached = false;

    private float cornerRadiusPx = 100f;
    private float contentLeftPx = 0f;
    private float neonInsetPx = 0f;
    private int baseColor = 0xFFFFFFFF;
    private int accentColor = 0xFF00E5FF;
    private float visibility = 1.0f;
    private volatile String lastDiagStatus = "idle";

    public static String getDiagnosticsSummary() {
        MediaLyricsController inst = sInstance;
        if (inst == null) {
            return "uninitialized";
        }
        return "overlay=" + inst.overlayAttached
                + " | session=" + (inst.activeController != null)
                + " | status=" + inst.lastDiagStatus
                + " | memCache=" + inst.memoryCache.size();
    }

    private static final long FETCH_DEBOUNCE_MS = 700L;

    private String currentSongKey = "";
    private String inFlightKey = "";
    private CachedSong currentSongData = null;
    private Runnable pendingFetchRunnable = null;
    private int lastIgnoredSignature = Integer.MIN_VALUE;

    private long statePositionMs = 0L;
    private long lastUpdateElapsedMs = 0L;
    private float playbackSpeed = 1.0f;
    private boolean isPlaying = false;

    private volatile boolean lyricsSessionActive = false;
    private volatile boolean instrumentalPauseActive = false;
    private boolean lastRenderedFrameSettled = false;
    private boolean callbackScheduled = false;
    private long lastDrawUptimeMs = 0L;
    private long minFrameIntervalMs = 28L; // ~35 FPS default

    private final View.OnLayoutChangeListener layoutListener = new View.OnLayoutChangeListener() {
        @Override
        public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                   int oldLeft, int oldTop, int oldRight, int oldBottom) {
            syncOverlayBounds(v);
        }
    };

    private final Runnable staticTickRunnable = new Runnable() {
        @Override
        public void run() {
            evaluatePlaybackAndLoop();
        }
    };

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            callbackScheduled = false;
            if (!shouldRunAnimatedLoop()) {
                evaluatePlaybackAndLoop();
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (lastDrawUptimeMs == 0L || (now - lastDrawUptimeMs) >= minFrameIntervalMs) {
                lastDrawUptimeMs = now;
                if (!renderCurrentFrame(false) || lastRenderedFrameSettled) {
                    // Entered an instrumental gap, finished line, or settled intro -> switch to 0-FPS wakeup
                    evaluatePlaybackAndLoop();
                    return;
                }
            }
            if (shouldRunAnimatedLoop()) {
                scheduleNextFrame();
            }
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    bindBestController(controllers);
                }
            };

    private MediaLyricsController() {}

    public static MediaLyricsController getInstance() {
        MediaLyricsController inst = sInstance;
        if (inst == null) {
            synchronized (MediaLyricsController.class) {
                inst = sInstance;
                if (inst == null) {
                    inst = new MediaLyricsController();
                    sInstance = inst;
                }
            }
        }
        return inst;
    }

    public static boolean isInitialized() {
        return sInstance != null;
    }

    public boolean isLyricsSessionActive(View card) {
        return card != null && card == activeCardRef.get() && lyricsSessionActive;
    }

    public boolean isInstrumentalPauseActive(View card) {
        return card != null && card == activeCardRef.get() && instrumentalPauseActive;
    }

    public boolean isTemporarilyShowingTitle(View card) {
        return isInstrumentalPauseActive(card);
    }

    private MediaController.Callback getOrCreateControllerCallback() {
        if (controllerCallback == null) {
            controllerCallback = new MediaController.Callback() {
                @Override
                public void onMetadataChanged(MediaMetadata metadata) {
                    readMetadataAndFetch(metadata);
                    evaluatePlaybackAndLoop();
                }

                @Override
                public void onPlaybackStateChanged(PlaybackState state) {
                    readPlaybackState(state);
                    evaluatePlaybackAndLoop();
                }

                @Override
                public void onSessionDestroyed() {
                    unbindController();
                    updateForegroundState(false, false);
                    stopLoopAndClear();
                }
            };
        }
        return controllerCallback;
    }

    public void sync(
            View mediaCard,
            View surface,
            float cornerRadiusPx,
            float contentLeftPx,
            float neonInsetPx,
            int baseColor,
            int accentColor,
            float visibility,
            ConfigManager.Config cfg,
            Gate gate) {
        this.currentConfig = cfg;
        this.gate = gate;
        this.cornerRadiusPx = cornerRadiusPx;
        this.contentLeftPx = contentLeftPx;
        this.neonInsetPx = neonInsetPx;
        this.baseColor = baseColor;
        this.accentColor = accentColor;
        this.visibility = visibility;

        if (cfg == null || !cfg.masterEnabled || !cfg.lyricsEnabled
                || mediaCard == null || surface == null || visibility <= 0.005f) {
            updateForegroundState(false, false);
            detachOverlay(activeSurfaceRef.get());
            stopLoopAndClear();
            return;
        }

        int targetFps = cfg.neonEnabled ? NeonBorderSpec.normalizeFps(cfg.neonFps) : 35;
        this.minFrameIntervalMs = (targetFps >= 60) ? 14L : (targetFps >= 45 ? 21L : 28L);

        View prevSurface = activeSurfaceRef.get();
        if (prevSurface != null && prevSurface != surface) {
            detachOverlay(prevSurface);
        }
        activeCardRef = new WeakReference<>(mediaCard);
        activeSurfaceRef = new WeakReference<>(surface);

        attachOverlay(surface);
        syncOverlayBounds(surface);
        attachOverlay(surface);
        drawable.setGeometry(cornerRadiusPx, contentLeftPx, neonInsetPx);

        int ignoredSig = computeIgnoredSignature(cfg.ignoredLyricsPackages);
        boolean ignoredListChanged = (lastIgnoredSignature != Integer.MIN_VALUE && lastIgnoredSignature != ignoredSig);
        lastIgnoredSignature = ignoredSig;

        ensureSessionManager(mediaCard.getContext());
        if (activeController == null && sessionManager != null) {
            try {
                bindBestController(sessionManager.getActiveSessions(null));
            } catch (Throwable ignored) {}
        } else if (activeController != null && ignoredListChanged) {
            readMetadataAndFetch(activeController.getMetadata());
            readPlaybackState(activeController.getPlaybackState());
        }
        evaluatePlaybackAndLoop();
    }

    public void onConfigUpdated(ConfigManager.Config cfg) {
        this.currentConfig = cfg;
        if (cfg == null || !cfg.masterEnabled || !cfg.lyricsEnabled) {
            cancelPendingFetch();
            updateForegroundState(false, false);
            detachOverlay(activeSurfaceRef.get());
            stopLoopAndClear();
            return;
        }
        int targetFps = cfg.neonEnabled ? NeonBorderSpec.normalizeFps(cfg.neonFps) : 35;
        this.minFrameIntervalMs = (targetFps >= 60) ? 14L : (targetFps >= 45 ? 21L : 28L);
        lastIgnoredSignature = computeIgnoredSignature(cfg.ignoredLyricsPackages);
        if (activeController != null) {
            readMetadataAndFetch(activeController.getMetadata());
            readPlaybackState(activeController.getPlaybackState());
        } else {
            String pkgHint = resolveCardPackageHint();
            if (!pkgHint.isEmpty() && LyricsPackageFilter.isPackageIgnored(pkgHint, cfg.ignoredLyricsPackages)) {
                cancelPendingFetch();
                currentSongKey = "";
                currentSongData = null;
                updateForegroundState(false, false);
                stopLoopAndClear();
                return;
            }
        }
        evaluatePlaybackAndLoop();
    }

    public void pauseAll() {
        updateForegroundState(false, false);
        stopLoopAndClear();
    }

    public void onCardDetached(View card) {
        if (card == null) return;
        if (activeCardRef.get() == card) {
            cancelPendingFetch();
            updateForegroundState(false, false);
            detachOverlay(activeSurfaceRef.get());
            stopLoopAndClear();
            activeCardRef = new WeakReference<>(null);
            activeSurfaceRef = new WeakReference<>(null);
        }
    }

    private void updateForegroundState(boolean sessionActive, boolean instPause) {
        if (this.lyricsSessionActive == sessionActive && this.instrumentalPauseActive == instPause) {
            return;
        }
        this.lyricsSessionActive = sessionActive;
        this.instrumentalPauseActive = instPause;
        View card = activeCardRef.get();
        if (gate != null && card != null) {
            gate.onForegroundStateChanged(card, sessionActive, instPause);
            gate.onTemporaryTitleVisibilityChanged(card, !sessionActive || instPause);
        }
    }

    private void attachOverlay(View surface) {
        if (surface == null) return;
        if (!layoutListenerAttached) {
            surface.addOnLayoutChangeListener(layoutListener);
            layoutListenerAttached = true;
        }
        boolean delegateToFg = CapsuleStyle.isForegroundGradientActive(surface);
        if (delegateToFg) {
            if (overlayAttached) {
                try {
                    surface.getOverlay().remove(drawable);
                } catch (Throwable ignored) {}
                overlayAttached = false;
            }
            CapsuleStyle.setLyricsOverlay(surface, drawable);
        } else {
            CapsuleStyle.setLyricsOverlay(surface, null);
            if (!overlayAttached) {
                try {
                    surface.getOverlay().add(drawable);
                    overlayAttached = true;
                } catch (Throwable ignored) {}
            }
        }
    }

    private void detachOverlay(View surface) {
        if (surface != null) {
            CapsuleStyle.setLyricsOverlay(surface, null);
            if (layoutListenerAttached) {
                try {
                    surface.removeOnLayoutChangeListener(layoutListener);
                } catch (Throwable ignored) {}
                layoutListenerAttached = false;
            }
            if (overlayAttached) {
                try {
                    surface.getOverlay().remove(drawable);
                } catch (Throwable ignored) {}
                overlayAttached = false;
            }
        } else {
            layoutListenerAttached = false;
            overlayAttached = false;
        }
    }

    private void syncOverlayBounds(View surface) {
        if (surface == null) return;
        int w = surface.getWidth();
        int h = surface.getHeight();
        if (w > 0 && h > 0) {
            drawable.setBounds(0, 0, w, h);
        }
    }

    private void ensureSessionManager(Context ctx) {
        if (ctx == null) return;
        if (appContext == null) {
            Context app = ctx.getApplicationContext();
            appContext = app != null ? app : ctx;
        }
        if (sessionManager == null) {
            try {
                Object svc = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE);
                if (svc instanceof MediaSessionManager) {
                    sessionManager = (MediaSessionManager) svc;
                }
            } catch (Throwable ignored) {}
        }
        if (sessionManager != null && !sessionListenerRegistered) {
            try {
                sessionManager.addOnActiveSessionsChangedListener(sessionsListener, null, mainHandler);
                sessionListenerRegistered = true;
            } catch (Throwable ignored) {}
        }
    }

    private void bindBestController(List<MediaController> controllers) {
        if (controllers == null || controllers.isEmpty()) {
            unbindController();
            setPlayingState(false);
            updateForegroundState(false, false);
            stopLoopAndClear();
            return;
        }
        String pkgHint = resolveCardPackageHint();
        ConfigManager.Config cfg = currentConfig;
        Set<String> ignoredPackages = (cfg != null) ? cfg.ignoredLyricsPackages : null;

        MediaController chosen = null;
        boolean matchedHint = false;
        for (MediaController mc : controllers) {
            if (mc == null) continue;
            if (!pkgHint.isEmpty() && pkgHint.equals(mc.getPackageName())) {
                chosen = mc;
                matchedHint = true;
                break;
            }
            PlaybackState ps = mc.getPlaybackState();
            if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                chosen = mc;
            }
        }
        if (!matchedHint && !pkgHint.isEmpty() && LyricsPackageFilter.isPackageIgnored(pkgHint, ignoredPackages)) {
            unbindController();
            currentSongKey = "";
            currentSongData = null;
            setPlayingState(false);
            updateForegroundState(false, false);
            stopLoopAndClear();
            return;
        }
        if (chosen == null) {
            chosen = controllers.get(0);
        }
        if (chosen == activeController) {
            readMetadataAndFetch(chosen.getMetadata());
            readPlaybackState(chosen.getPlaybackState());
            evaluatePlaybackAndLoop();
            return;
        }
        unbindController();
        activeController = chosen;
        try {
            activeController.registerCallback(getOrCreateControllerCallback(), mainHandler);
        } catch (Throwable ignored) {}
        readMetadataAndFetch(activeController.getMetadata());
        readPlaybackState(activeController.getPlaybackState());
        evaluatePlaybackAndLoop();
    }

    private void unbindController() {
        cancelPendingFetch();
        if (activeController != null) {
            try {
                if (controllerCallback != null) {
                    activeController.unregisterCallback(controllerCallback);
                }
            } catch (Throwable ignored) {}
            activeController = null;
        }
    }

    private void cancelPendingFetch() {
        if (pendingFetchRunnable != null) {
            mainHandler.removeCallbacks(pendingFetchRunnable);
            pendingFetchRunnable = null;
        }
    }

    private String resolveCardPackageHint() {
        View card = activeCardRef.get();
        return (gate != null && card != null) ? safeString(gate.resolvePackageHint(card)) : "";
    }

    private String resolveActiveSourcePackage() {
        String ctrlPkg = (activeController != null) ? safeString(activeController.getPackageName()) : "";
        if (!ctrlPkg.isEmpty()) {
            return ctrlPkg;
        }
        return resolveCardPackageHint();
    }

    private void readMetadataAndFetch(MediaMetadata meta) {
        if (meta == null) {
            cancelPendingFetch();
            currentSongKey = "";
            currentSongData = null;
            updateForegroundState(false, false);
            stopLoopAndClear();
            return;
        }
        String title = safeString(meta.getString(MediaMetadata.METADATA_KEY_TITLE));
        String artist = safeString(meta.getString(MediaMetadata.METADATA_KEY_ARTIST));
        if (artist.isEmpty()) {
            artist = safeString(meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST));
        }
        String album = safeString(meta.getString(MediaMetadata.METADATA_KEY_ALBUM));
        long durMs = Math.max(0L, meta.getLong(MediaMetadata.METADATA_KEY_DURATION));
        final String sourcePackage = resolveActiveSourcePackage();
        final String cardHintPkg = resolveCardPackageHint();
        ConfigManager.Config cfg = currentConfig;
        Set<String> ignored = (cfg != null) ? cfg.ignoredLyricsPackages : null;

        if (title.isEmpty()
                || LyricsPackageFilter.shouldSkipLyricsSession(sourcePackage, durMs, ignored)
                || (!cardHintPkg.isEmpty() && LyricsPackageFilter.isPackageIgnored(cardHintPkg, ignored))) {
            boolean skippedPkg = LyricsPackageFilter.isPackageIgnored(sourcePackage, ignored)
                    || (!cardHintPkg.isEmpty() && LyricsPackageFilter.isPackageIgnored(cardHintPkg, ignored));
            lastDiagStatus = skippedPkg ? "ignored_pkg" : (durMs <= 0L ? "live_stream" : "idle");
            cancelPendingFetch();
            currentSongKey = "";
            currentSongData = null;
            updateForegroundState(false, false);
            stopLoopAndClear();
            return;
        }

        int durSec = (int) Math.round(durMs / 1000.0);
        final String songKey = LyricsCache.buildCacheKeyHex(
                LyricsPackageFilter.normalizePackage(sourcePackage) + "\0" + artist,
                title,
                durSec);

        if (songKey.equals(currentSongKey) && currentSongData != null) {
            return;
        }

        currentSongKey = songKey;
        cancelPendingFetch();

        CachedSong mem = memoryCache.get(songKey);
        if (mem != null) {
            currentSongData = mem;
            lastDiagStatus = mem.found
                    ? (mem.instrumental ? "instrumental" : (mem.estimated ? "active_estimated" : "active"))
                    : "no_lyrics";
            return;
        }

        currentSongData = null;
        stopLoopAndClear();
        if (songKey.equals(inFlightKey) || appContext == null) return;

        final String fArtist = artist;
        final String fTitle = title;
        final String fAlbum = album;
        final long fDur = durMs;
        final String fSourcePackage = sourcePackage;

        pendingFetchRunnable = new Runnable() {
            @Override
            public void run() {
                pendingFetchRunnable = null;
                ConfigManager.Config cfg = currentConfig;
                if (cfg == null || !cfg.masterEnabled || !cfg.lyricsEnabled) return;
                if (LyricsPackageFilter.shouldSkipLyricsSession(fSourcePackage, fDur, cfg.ignoredLyricsPackages)) {
                    currentSongKey = "";
                    currentSongData = null;
                    updateForegroundState(false, false);
                    stopLoopAndClear();
                    return;
                }
                if (!songKey.equals(currentSongKey) || songKey.equals(inFlightKey)) return;
                final Context ctx = appContext;
                if (ctx == null) return;
                inFlightKey = songKey;

                ipcExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        CachedSong result = null;
                        boolean transientError = true;
                        try {
                            Bundle extras = new Bundle();
                            extras.putString("artist", fArtist);
                            extras.putString("title", fTitle);
                            extras.putString("album", fAlbum);
                            extras.putLong("durationMs", fDur);
                            extras.putString("sourcePackage", fSourcePackage);
                            Bundle resp = ctx.getContentResolver().call(
                                    NowBarConfigProvider.CONTENT_URI, "fetch_lyrics", null, extras);
                            if (resp != null) {
                                transientError = resp.getBoolean("transientError", false);
                                boolean found = resp.getBoolean("found", false);
                                boolean inst = resp.getBoolean("instrumental", false);
                                boolean est = resp.getBoolean("estimated", false);
                                long[] ts = resp.getLongArray("timestamps");
                                String[] lines = resp.getStringArray("lines");
                                String[] encodedWords = resp.getStringArray("words");
                                LrcParser.WordSegment[][] words = LrcParser.decodeWordsArray(encodedWords);
                                result = new CachedSong(found, inst, ts, lines, words, est);
                            }
                        } catch (Throwable ignored) {}

                        final boolean hadTransientError = transientError;
                        final CachedSong finalRes = result != null ? result : new CachedSong(false, false, null, null, null);
                        if (!transientError) {
                            memoryCache.put(songKey, finalRes);
                        }
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (songKey.equals(inFlightKey)) inFlightKey = "";
                                ConfigManager.Config liveCfg = currentConfig;
                                if (liveCfg != null && LyricsPackageFilter.shouldSkipLyricsSession(
                                        fSourcePackage, fDur, liveCfg.ignoredLyricsPackages)) {
                                    lastDiagStatus = "ignored_pkg";
                                    currentSongKey = "";
                                    currentSongData = null;
                                    updateForegroundState(false, false);
                                    stopLoopAndClear();
                                    return;
                                }
                                if (songKey.equals(currentSongKey)) {
                                    currentSongData = finalRes;
                                    if (hadTransientError) {
                                        lastDiagStatus = "ipc_error";
                                    } else if (finalRes.found) {
                                        lastDiagStatus = finalRes.instrumental
                                                ? "instrumental"
                                                : (finalRes.estimated ? "active_estimated" : "active");
                                    } else {
                                        lastDiagStatus = "no_lyrics";
                                    }
                                    evaluatePlaybackAndLoop();
                                }
                            }
                        });
                    }
                });
            }
        };
        mainHandler.postDelayed(pendingFetchRunnable, FETCH_DEBOUNCE_MS);
    }

    public boolean isMediaPlaying() {
        return isPlaying;
    }

    private void setPlayingState(boolean playing) {
        if (this.isPlaying == playing) return;
        this.isPlaying = playing;
        if (gate != null) {
            gate.onPlaybackStateChanged(playing);
        }
    }

    private void readPlaybackState(PlaybackState state) {
        if (state == null) {
            setPlayingState(false);
            return;
        }
        setPlayingState(state.getState() == PlaybackState.STATE_PLAYING);
        statePositionMs = Math.max(0L, state.getPosition());
        lastUpdateElapsedMs = state.getLastPositionUpdateTime();
        if (lastUpdateElapsedMs <= 0L) {
            lastUpdateElapsedMs = SystemClock.elapsedRealtime();
        }
        float spd = state.getPlaybackSpeed();
        playbackSpeed = (spd > 0f && !Float.isNaN(spd) && !Float.isInfinite(spd)) ? spd : 1.0f;
    }

    private boolean shouldRunAnimatedLoop() {
        ConfigManager.Config cfg = currentConfig;
        if (cfg == null || !cfg.lyricsAnimateTransitions) return false;
        return isEligibleForLyrics() && isPlaying && hasPlayableLyrics();
    }

    private boolean isEligibleForLyrics() {
        ConfigManager.Config cfg = currentConfig;
        View card = activeCardRef.get();
        View surface = activeSurfaceRef.get();
        if (cfg == null || !cfg.masterEnabled || !cfg.lyricsEnabled || visibility <= 0.005f) {
            return false;
        }
        if (card == null || surface == null || !surface.isAttachedToWindow()) {
            return false;
        }
        return gate == null || gate.canAnimateLyrics(card);
    }

    private boolean hasPlayableLyrics() {
        CachedSong song = currentSongData;
        if (song == null || !song.found || song.instrumental || song.timestamps.length == 0) {
            return false;
        }
        if (song.estimated && (currentConfig == null || !currentConfig.allowPlainLyricsFallback)) {
            return false;
        }
        return true;
    }

    private void evaluatePlaybackAndLoop() {
        mainHandler.removeCallbacks(staticTickRunnable);
        ConfigManager.Config cfg = currentConfig;
        View surface = activeSurfaceRef.get();

        if (!isEligibleForLyrics()) {
            updateForegroundState(false, false);
            stopLoopAndClear();
            return;
        }

        if (!isPlaying) {
            cancelFrameCallback();
            if (cfg.lyricsPauseBehavior == 1 && hasPlayableLyrics()) {
                updateForegroundState(true, false);
                renderCurrentFrame(true);
            } else {
                updateForegroundState(false, false);
                drawable.clearFrame();
                if (surface != null) surface.invalidate();
            }
            return;
        }

        if (!hasPlayableLyrics()) {
            cancelFrameCallback();
            drawable.clearFrame();
            if (surface != null) surface.invalidate();
            updateForegroundState(false, false);
            return;
        }

        CachedSong song = currentSongData;
        long posMs = LyricsSyncEngine.computePositionMs(
                statePositionMs,
                lastUpdateElapsedMs,
                SystemClock.elapsedRealtime(),
                playbackSpeed,
                true,
                cfg.lyricsOffsetMs);
        int activeIdx = LyricsSyncEngine.findActiveLineIndex(song.timestamps, posMs);
        boolean gap = !song.estimated && LyricsSyncEngine.isInstrumentalGap(song.timestamps, song.lines, activeIdx, posMs);

        if (gap && cfg.lyricsShowTitleOnInstrumental) {
            cancelFrameCallback();
            drawable.clearFrame();
            if (surface != null) surface.invalidate();
            updateForegroundState(true, true);
            long wakeup = LyricsSyncEngine.computeNextStateChangeDelayMs(
                    song.timestamps, song.lines, activeIdx, posMs, playbackSpeed);
            if (wakeup > 0L) {
                mainHandler.postDelayed(staticTickRunnable, wakeup);
            }
            return;
        }

        updateForegroundState(true, gap);
        if (!renderCurrentFrame(false)) {
            long wakeup = LyricsSyncEngine.computeNextStateChangeDelayMs(
                    song.timestamps, song.lines, activeIdx, posMs, playbackSpeed);
            if (wakeup > 0L) {
                mainHandler.postDelayed(staticTickRunnable, wakeup);
            }
            return;
        }

        if (cfg.lyricsAnimateTransitions && !lastRenderedFrameSettled) {
            scheduleNextFrame();
        } else {
            cancelFrameCallback();
            long wakeup = LyricsSyncEngine.computeNextChunkOrStateDelayMs(
                    song.timestamps, song.lines, song.words, activeIdx, posMs, playbackSpeed,
                    LyricsBackgroundRenderer.isWordByWordPreset(cfg.lyricsStylePreset));
            if (wakeup > 0L) {
                mainHandler.postDelayed(staticTickRunnable, wakeup);
            }
        }
    }

    private boolean renderCurrentFrame(boolean frozen) {
        ConfigManager.Config cfg = currentConfig;
        View surface = activeSurfaceRef.get();
        CachedSong song = currentSongData;
        if (cfg == null || surface == null || song == null || song.timestamps.length == 0) {
            drawable.clearFrame();
            return false;
        }
        long posMs = LyricsSyncEngine.computePositionMs(
                statePositionMs,
                lastUpdateElapsedMs,
                SystemClock.elapsedRealtime(),
                playbackSpeed,
                isPlaying && !frozen,
                cfg.lyricsOffsetMs);
        int activeIdx2 = LyricsSyncEngine.findActiveLineIndex(song.timestamps, posMs);
        boolean gap = !song.estimated && LyricsSyncEngine.isInstrumentalGap(song.timestamps, song.lines, activeIdx2, posMs);
        if (gap && cfg.lyricsShowTitleOnInstrumental) {
            drawable.clearFrame();
            surface.invalidate();
            return false;
        }
        boolean wordByWord = LyricsBackgroundRenderer.isWordByWordPreset(cfg.lyricsStylePreset);
        LyricsSyncEngine.ChunkSnapshot snap = LyricsSyncEngine.computeChunkSnapshot(
                song.timestamps, song.lines, song.words, activeIdx2, posMs, wordByWord);
        if (snap.currentChunk.isEmpty()) {
            drawable.clearFrame();
            surface.invalidate();
            return false;
        }
        lastRenderedFrameSettled = !frozen
                && LyricsBackgroundRenderer.isTransitionSettled(cfg.lyricsStylePreset, snap.chunkProgress);
        attachOverlay(surface);
        drawable.setGeometry(cornerRadiusPx, contentLeftPx, neonInsetPx);
        drawable.updateFrame(
                snap,
                cfg.lyricsStylePreset,
                baseColor,
                accentColor,
                cfg.lyricsBgOpacity,
                cfg.lyricsAnimateTransitions,
                visibility);
        surface.invalidate();
        return true;
    }

    private void scheduleNextFrame() {
        if (callbackScheduled) return;
        try {
            Choreographer.getInstance().postFrameCallback(frameCallback);
            callbackScheduled = true;
        } catch (Throwable ignored) {}
    }

    private void cancelFrameCallback() {
        mainHandler.removeCallbacks(staticTickRunnable);
        if (callbackScheduled) {
            try {
                Choreographer.getInstance().removeFrameCallback(frameCallback);
            } catch (Throwable ignored) {}
            callbackScheduled = false;
        }
        lastDrawUptimeMs = 0L;
    }

    private void stopLoopAndClear() {
        cancelFrameCallback();
        drawable.clearFrame();
        View s = activeSurfaceRef.get();
        if (s != null) s.invalidate();
    }

    private static String safeString(String s) {
        return s != null ? s.trim() : "";
    }

    private static int computeIgnoredSignature(Set<String> ignored) {
        return ignored != null ? ignored.hashCode() : 0;
    }
}
