package io.github.tavataan.nowbarcolor;

/**
 * Pure Java timestamp synchronization engine for synced lyrics.
 * Computes exact playback position without continuous polling, performs binary search
 * for the active line, detects instrumental gaps, and calculates lineProgress (0..1)
 * with Enhanced LRC word-level support or 7.5s max effective duration clamping.
 */
public final class LyricsSyncEngine {

    public static final long MAX_EFFECTIVE_LINE_DURATION_MS = 7500L;
    public static final long FINAL_LINE_FALLBACK_DURATION_MS = 4000L;
    public static final long INSTRUMENTAL_GAP_MS = 6000L;

    private LyricsSyncEngine() {}

    public static long computePositionMs(
            long statePositionMs,
            long lastUpdateElapsedMs,
            long nowElapsedMs,
            float playbackSpeed,
            boolean isPlaying,
            long userOffsetMs) {
        long base = Math.max(0L, statePositionMs);
        if (!isPlaying) {
            return Math.max(0L, base + userOffsetMs);
        }
        float speed = (Float.isNaN(playbackSpeed) || Float.isInfinite(playbackSpeed) || playbackSpeed <= 0f)
                ? 1.0f : playbackSpeed;
        long elapsed = Math.max(0L, nowElapsedMs - lastUpdateElapsedMs);
        long computed = base + (long) (elapsed * speed) + userOffsetMs;
        return Math.max(0L, computed);
    }

    public static int findActiveLineIndex(long[] timestamps, long currentPosMs) {
        if (timestamps == null || timestamps.length == 0) return -1;
        if (currentPosMs < timestamps[0]) return -1;
        int lo = 0;
        int hi = timestamps.length - 1;
        int ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (timestamps[mid] <= currentPosMs) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans;
    }

    public static long computeDelayToNextLineMs(
            long[] timestamps, int activeIndex, long currentPosMs, float playbackSpeed) {
        if (timestamps == null || timestamps.length == 0) return -1L;
        int nextIdx = activeIndex + 1;
        if (nextIdx < 0 || nextIdx >= timestamps.length) return -1L;
        long delta = timestamps[nextIdx] - currentPosMs;
        if (delta <= 0L) return 16L;
        float speed = (Float.isNaN(playbackSpeed) || Float.isInfinite(playbackSpeed) || playbackSpeed <= 0f)
                ? 1.0f : playbackSpeed;
        long realDelay = (long) Math.ceil(delta / speed);
        return Math.max(16L, realDelay);
    }

    public static boolean isInstrumentalGap(
            long[] timestamps, String[] lines, int activeIndex, long currentPosMs) {
        if (timestamps == null || lines == null || timestamps.length == 0) return true;
        if (activeIndex < 0) {
            return timestamps[0] > INSTRUMENTAL_GAP_MS;
        }
        if (activeIndex >= lines.length) return true;
        String text = lines[activeIndex];
        if (text == null || text.trim().isEmpty()) return true;

        long effEnd = timestamps[activeIndex] + (activeIndex + 1 >= timestamps.length
                ? FINAL_LINE_FALLBACK_DURATION_MS
                : Math.min(INSTRUMENTAL_GAP_MS, computeEffectiveLineDurationMs(timestamps, activeIndex)));

        if (activeIndex + 1 >= timestamps.length) {
            return currentPosMs >= effEnd;
        }
        long gap = timestamps[activeIndex + 1] - timestamps[activeIndex];
        return gap > INSTRUMENTAL_GAP_MS && currentPosMs >= effEnd;
    }

    public static long computeNextStateChangeDelayMs(
            long[] timestamps, String[] lines, int activeIndex, long currentPosMs, float playbackSpeed) {
        if (timestamps == null || timestamps.length == 0) return -1L;
        long targetMs;
        if (activeIndex < 0) {
            targetMs = timestamps[0];
        } else if (activeIndex + 1 < timestamps.length) {
            long gap = timestamps[activeIndex + 1] - timestamps[activeIndex];
            long pauseStart = timestamps[activeIndex]
                    + Math.min(INSTRUMENTAL_GAP_MS, computeEffectiveLineDurationMs(timestamps, activeIndex));
            if (gap > INSTRUMENTAL_GAP_MS && currentPosMs < pauseStart) {
                targetMs = pauseStart;
            } else {
                targetMs = timestamps[activeIndex + 1];
            }
        } else {
            long outroStart = timestamps[activeIndex] + FINAL_LINE_FALLBACK_DURATION_MS;
            if (currentPosMs < outroStart) {
                targetMs = outroStart;
            } else {
                return -1L;
            }
        }
        long delta = targetMs - currentPosMs;
        if (delta <= 0L) return 16L;
        float speed = (Float.isNaN(playbackSpeed) || Float.isInfinite(playbackSpeed) || playbackSpeed <= 0f)
                ? 1.0f : playbackSpeed;
        return Math.max(16L, (long) Math.ceil(delta / speed));
    }

    public static long computeNextChunkOrStateDelayMs(
            long[] timestamps,
            String[] lines,
            LrcParser.WordSegment[][] allWords,
            int activeIndex,
            long currentPosMs,
            float playbackSpeed,
            boolean wordByWord) {
        long stateDelay = computeNextStateChangeDelayMs(timestamps, lines, activeIndex, currentPosMs, playbackSpeed);
        if (activeIndex < 0 || lines == null || activeIndex >= lines.length
                || isInstrumentalGap(timestamps, lines, activeIndex, currentPosMs)) {
            return stateDelay;
        }
        String lineText = lines[activeIndex] != null ? lines[activeIndex].trim() : "";
        if (lineText.isEmpty()) return stateDelay;
        LrcParser.WordSegment[] lineWords = (allWords != null && activeIndex < allWords.length)
                ? allWords[activeIndex] : null;
        long lineStart = timestamps[activeIndex];
        long lineEnd = lineStart + computeEffectiveLineDurationMs(timestamps, activeIndex);
        java.util.List<TimedChunk> wordChunks = buildWordChunks(lineText, lineWords, lineStart, lineEnd);
        java.util.List<TimedChunk> chunks = wordByWord ? wordChunks : groupIntoShortBlocks(wordChunks);
        long nextChunkMs = -1L;
        for (int i = 0; i < chunks.size(); i++) {
            if (chunks.get(i).startMs > currentPosMs) {
                nextChunkMs = chunks.get(i).startMs;
                break;
            }
        }
        if (nextChunkMs <= currentPosMs) return stateDelay;
        float speed = (Float.isNaN(playbackSpeed) || Float.isInfinite(playbackSpeed) || playbackSpeed <= 0f)
                ? 1.0f : playbackSpeed;
        long chunkDelay = Math.max(16L, (long) Math.ceil((nextChunkMs - currentPosMs) / speed));
        return (stateDelay > 0L) ? Math.min(stateDelay, chunkDelay) : chunkDelay;
    }

    public static long computeEffectiveLineDurationMs(long[] timestamps, int activeIndex) {
        if (timestamps == null || activeIndex < 0 || activeIndex >= timestamps.length) {
            return FINAL_LINE_FALLBACK_DURATION_MS;
        }
        if (activeIndex + 1 >= timestamps.length) {
            return FINAL_LINE_FALLBACK_DURATION_MS;
        }
        long raw = Math.max(800L, timestamps[activeIndex + 1] - timestamps[activeIndex]);
        return Math.min(MAX_EFFECTIVE_LINE_DURATION_MS, raw);
    }

    public static float computeLineProgress(
            long[] timestamps,
            LrcParser.WordSegment[] words,
            int activeIndex,
            long currentPosMs) {
        if (timestamps == null || activeIndex < 0 || activeIndex >= timestamps.length) {
            return 0.0f;
        }
        long lineStart = timestamps[activeIndex];
        if (currentPosMs <= lineStart) return 0.0f;

        if (words != null && words.length > 0) {
            int totalChars = 0;
            for (LrcParser.WordSegment w : words) {
                if (w != null && w.text != null) totalChars += w.text.length();
            }
            if (totalChars > 0) {
                int charsBefore = 0;
                for (int i = 0; i < words.length; i++) {
                    LrcParser.WordSegment w = words[i];
                    if (w == null) continue;
                    int wLen = w.text != null ? w.text.length() : 0;
                    long wStart = w.timestampMs;
                    long wEnd = (i + 1 < words.length && words[i + 1] != null)
                            ? words[i + 1].timestampMs
                            : (lineStart + computeEffectiveLineDurationMs(timestamps, activeIndex));
                    if (currentPosMs < wStart) {
                        return clamp01(charsBefore / (float) totalChars);
                    }
                    if (currentPosMs <= wEnd && wEnd > wStart) {
                        float frac = (currentPosMs - wStart) / (float) (wEnd - wStart);
                        return clamp01((charsBefore + frac * wLen) / (float) totalChars);
                    }
                    charsBefore += wLen;
                }
                return 1.0f;
            }
        }

        long effDur = computeEffectiveLineDurationMs(timestamps, activeIndex);
        return clamp01((currentPosMs - lineStart) / (float) effDur);
    }

    private static float clamp01(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return 0.0f;
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    public static final class ChunkSnapshot {
        public final String prevChunk;
        public final String currentChunk;
        public final String nextChunk;
        public final float chunkProgress;
        public final float lineProgress;
        public final int chunkIndex;

        public ChunkSnapshot(
                String prevChunk,
                String currentChunk,
                String nextChunk,
                float chunkProgress,
                float lineProgress,
                int chunkIndex) {
            this.prevChunk = prevChunk != null ? prevChunk : "";
            this.currentChunk = currentChunk != null ? currentChunk : "";
            this.nextChunk = nextChunk != null ? nextChunk : "";
            this.chunkProgress = clamp01(chunkProgress);
            this.lineProgress = clamp01(lineProgress);
            this.chunkIndex = chunkIndex;
        }
    }

    private static final class TimedChunk {
        final String text;
        final long startMs;
        final long endMs;

        TimedChunk(String text, long startMs, long endMs) {
            this.text = text;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    public static ChunkSnapshot computeChunkSnapshot(
            long[] timestamps,
            String[] lines,
            LrcParser.WordSegment[][] allWords,
            int activeIndex,
            long currentPosMs,
            boolean wordByWord) {
        if (timestamps == null || lines == null || activeIndex < 0
                || activeIndex >= timestamps.length || activeIndex >= lines.length) {
            return new ChunkSnapshot("", "", "", 0f, 0f, -1);
        }
        String lineText = lines[activeIndex] != null ? lines[activeIndex].trim() : "";
        if (lineText.isEmpty()) {
            return new ChunkSnapshot("", "", "", 0f, 0f, -1);
        }

        LrcParser.WordSegment[] lineWords = (allWords != null && activeIndex < allWords.length)
                ? allWords[activeIndex] : null;
        float lineProgress = computeLineProgress(timestamps, lineWords, activeIndex, currentPosMs);
        long lineStart = timestamps[activeIndex];
        long effDur = computeEffectiveLineDurationMs(timestamps, activeIndex);
        long lineEnd = lineStart + effDur;

        java.util.List<TimedChunk> wordChunks = buildWordChunks(lineText, lineWords, lineStart, lineEnd);
        if (wordChunks.isEmpty()) {
            return new ChunkSnapshot("", lineText, "", lineProgress, lineProgress, 0);
        }

        java.util.List<TimedChunk> chunks = wordByWord ? wordChunks : groupIntoShortBlocks(wordChunks);
        int idx = 0;
        for (int i = 0; i < chunks.size(); i++) {
            if (currentPosMs >= chunks.get(i).startMs) {
                idx = i;
            } else {
                break;
            }
        }

        TimedChunk cur = chunks.get(idx);
        long dur = Math.max(1L, cur.endMs - cur.startMs);
        float chunkProgress = clamp01((currentPosMs - cur.startMs) / (float) dur);

        String prev = (idx > 0)
                ? chunks.get(idx - 1).text
                : adjacentLineEdgeChunk(lines, activeIndex - 1, wordByWord, true);
        String next = (idx + 1 < chunks.size())
                ? chunks.get(idx + 1).text
                : adjacentLineEdgeChunk(lines, activeIndex + 1, wordByWord, false);

        return new ChunkSnapshot(prev, cur.text, next, chunkProgress, lineProgress, idx);
    }

    private static java.util.List<TimedChunk> buildWordChunks(
            String lineText, LrcParser.WordSegment[] lineWords, long lineStart, long lineEnd) {
        java.util.List<TimedChunk> out = new java.util.ArrayList<>();
        if (lineWords != null && lineWords.length > 0) {
            StringBuilder curWord = new StringBuilder();
            long curStart = -1L;
            for (int i = 0; i < lineWords.length; i++) {
                LrcParser.WordSegment ws = lineWords[i];
                if (ws == null || ws.text == null) continue;
                String seg = ws.text;
                if (curWord.length() == 0) curStart = ws.timestampMs;
                for (int c = 0; c < seg.length(); c++) {
                    char ch = seg.charAt(c);
                    if (Character.isWhitespace(ch)) {
                        if (curWord.length() > 0) {
                            out.add(new TimedChunk(curWord.toString(), curStart, ws.timestampMs));
                            curWord.setLength(0);
                            curStart = -1L;
                        }
                    } else {
                        if (curWord.length() == 0) curStart = ws.timestampMs;
                        curWord.append(ch);
                    }
                }
            }
            if (curWord.length() > 0) {
                out.add(new TimedChunk(curWord.toString(), curStart >= 0 ? curStart : lineStart, lineEnd));
            }
            if (!out.isEmpty()) {
                for (int i = 0; i < out.size(); i++) {
                    TimedChunk tc = out.get(i);
                    long nextStart = (i + 1 < out.size()) ? out.get(i + 1).startMs : lineEnd;
                    if (tc.endMs <= tc.startMs) {
                        out.set(i, new TimedChunk(tc.text, tc.startMs, Math.max(tc.startMs + 80L, nextStart)));
                    }
                }
                return out;
            }
        }

        String[] tokens = lineText.split("\\s+");
        int totalWeight = 0;
        for (String tok : tokens) {
            if (!tok.isEmpty()) totalWeight += Math.max(1, tok.length());
        }
        if (totalWeight <= 0) return out;

        long totalDur = Math.max(200L, lineEnd - lineStart);
        long cursor = lineStart;
        int accWeight = 0;
        for (int i = 0; i < tokens.length; i++) {
            String tok = tokens[i];
            if (tok.isEmpty()) continue;
            accWeight += Math.max(1, tok.length());
            long end = (i == tokens.length - 1)
                    ? lineEnd
                    : lineStart + Math.round((accWeight / (float) totalWeight) * totalDur);
            if (end <= cursor) end = cursor + 60L;
            out.add(new TimedChunk(tok, cursor, end));
            cursor = end;
        }
        return out;
    }

    private static java.util.List<TimedChunk> groupIntoShortBlocks(java.util.List<TimedChunk> words) {
        java.util.List<TimedChunk> blocks = new java.util.ArrayList<>();
        if (words.isEmpty()) return blocks;
        StringBuilder sb = new StringBuilder();
        int count = 0;
        long start = words.get(0).startMs;
        long end = words.get(0).endMs;
        for (int i = 0; i < words.size(); i++) {
            TimedChunk w = words.get(i);
            if (count > 0 && (count >= 3 || (sb.length() + 1 + w.text.length()) > 18)) {
                blocks.add(new TimedChunk(sb.toString(), start, end));
                sb.setLength(0);
                count = 0;
                start = w.startMs;
            }
            if (count > 0) sb.append(' ');
            sb.append(w.text);
            end = w.endMs;
            count++;
        }
        if (count > 0) {
            blocks.add(new TimedChunk(sb.toString(), start, end));
        }
        return blocks;
    }

    private static String adjacentLineEdgeChunk(
            String[] lines, int lineIdx, boolean wordByWord, boolean takeLast) {
        if (lines == null || lineIdx < 0 || lineIdx >= lines.length) return "";
        String t = lines[lineIdx] != null ? lines[lineIdx].trim() : "";
        if (t.isEmpty()) return "";
        String[] tokens = t.split("\\s+");
        if (tokens.length == 0) return "";
        if (wordByWord) {
            return takeLast ? tokens[tokens.length - 1] : tokens[0];
        }
        java.util.List<TimedChunk> dummy = new java.util.ArrayList<>(tokens.length);
        for (String tok : tokens) {
            if (!tok.isEmpty()) dummy.add(new TimedChunk(tok, 0L, 100L));
        }
        java.util.List<TimedChunk> blocks = groupIntoShortBlocks(dummy);
        if (blocks.isEmpty()) return "";
        return takeLast ? blocks.get(blocks.size() - 1).text : blocks.get(0).text;
    }
}
