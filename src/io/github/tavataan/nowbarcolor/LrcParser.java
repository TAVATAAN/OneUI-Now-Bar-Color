package io.github.tavataan.nowbarcolor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java LRC / Enhanced LRC parser with zero Android or Xposed dependencies.
 * Supports [mm:ss.xx], [mm:ss.xxx], [m:ss], multi-timestamp lines, [offset:ms],
 * metadata tag filtering, and inline Enhanced LRC word timestamps (<mm:ss.xx>).
 */
public final class LrcParser {

    public static final class WordSegment {
        public final long timestampMs;
        public final String text;

        public WordSegment(long timestampMs, String text) {
            this.timestampMs = timestampMs;
            this.text = text;
        }
    }

    public static final class LyricLine {
        public final long timestampMs;
        public final String text;
        public final WordSegment[] words;

        public LyricLine(long timestampMs, String text, WordSegment[] words) {
            this.timestampMs = timestampMs;
            this.text = text;
            this.words = words;
        }
    }

    public static final class ParsedLyrics {
        public final LyricLine[] lines;
        public final boolean instrumental;

        public ParsedLyrics(LyricLine[] lines, boolean instrumental) {
            this.lines = lines != null ? lines : new LyricLine[0];
            this.instrumental = instrumental;
        }
    }

    private static final Pattern LINE_TAG_PATTERN = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET_TAG_PATTERN = Pattern.compile("\\[offset\\s*:\\s*([+-]?\\d+)\\]", Pattern.CASE_INSENSITIVE);
    private static final Pattern META_TAG_PATTERN = Pattern.compile("^\\[[a-zA-Z]{1,12}:.*\\]$");
    private static final Pattern PLAIN_SECTION_TAG_PATTERN = Pattern.compile("^\\[[^\\]]+\\]$");
    private static final Pattern WORD_TAG_PATTERN = Pattern.compile("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>");

    private LrcParser() {}

    public static ParsedLyrics parse(String rawLrc) {
        if (rawLrc == null || rawLrc.trim().isEmpty()) {
            return new ParsedLyrics(new LyricLine[0], false);
        }
        String[] rawLines = rawLrc.split("\\r?\\n");
        long offsetMs = 0L;
        for (String line : rawLines) {
            if (line == null) continue;
            Matcher om = OFFSET_TAG_PATTERN.matcher(line.trim());
            if (om.find()) {
                try {
                    offsetMs = Long.parseLong(om.group(1));
                } catch (NumberFormatException ignored) {}
            }
        }

        List<LyricLine> parsed = new ArrayList<>();
        boolean hasNonEmptyText = false;

        for (String rawLine : rawLines) {
            if (rawLine == null) continue;
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty()) continue;

            Matcher lm = LINE_TAG_PATTERN.matcher(trimmed);
            List<Long> timestamps = new ArrayList<>();
            int lastEnd = 0;
            while (lm.find()) {
                long ts = parseTimeToMs(lm.group(1), lm.group(2), lm.group(3));
                if (ts >= 0L) {
                    timestamps.add(ts);
                }
                lastEnd = lm.end();
            }
            if (timestamps.isEmpty()) {
                if (!META_TAG_PATTERN.matcher(trimmed).matches()) {
                    // Unsynced or stray text; ignore for synced LRC
                }
                continue;
            }

            String contentRaw = trimmed.substring(lastEnd);
            WordSegment[] words = parseWordSegments(contentRaw, offsetMs);
            String cleanText = stripWordTags(contentRaw).trim().replaceAll("\\s+", " ");
            if (!cleanText.isEmpty()) {
                hasNonEmptyText = true;
            }

            for (long rawTs : timestamps) {
                long adjusted = Math.max(0L, rawTs + offsetMs);
                parsed.add(new LyricLine(adjusted, cleanText, words));
            }
        }

        if (parsed.isEmpty()) {
            return new ParsedLyrics(new LyricLine[0], false);
        }

        Collections.sort(parsed, new Comparator<LyricLine>() {
            @Override
            public int compare(LyricLine a, LyricLine b) {
                return Long.compare(a.timestampMs, b.timestampMs);
            }
        });

        // Collapse consecutive duplicate empty lines
        List<LyricLine> deduped = new ArrayList<>(parsed.size());
        for (LyricLine l : parsed) {
            if (l.text.isEmpty() && !deduped.isEmpty() && deduped.get(deduped.size() - 1).text.isEmpty()) {
                continue;
            }
            deduped.add(l);
        }

        return new ParsedLyrics(deduped.toArray(new LyricLine[0]), !hasNonEmptyText);
    }

    private static long parseTimeToMs(String minStr, String secStr, String fracStr) {
        try {
            long min = Long.parseLong(minStr);
            long sec = Long.parseLong(secStr);
            long ms = 0L;
            if (fracStr != null && !fracStr.isEmpty()) {
                if (fracStr.length() == 1) {
                    ms = Long.parseLong(fracStr) * 100L;
                } else if (fracStr.length() == 2) {
                    ms = Long.parseLong(fracStr) * 10L;
                } else {
                    ms = Long.parseLong(fracStr.substring(0, 3));
                }
            }
            return (min * 60L + sec) * 1000L + ms;
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static WordSegment[] parseWordSegments(String contentRaw, long offsetMs) {
        if (contentRaw == null || contentRaw.indexOf('<') < 0) return null;
        Matcher wm = WORD_TAG_PATTERN.matcher(contentRaw);
        List<Long> tagTimes = new ArrayList<>();
        List<Integer> tagStarts = new ArrayList<>();
        List<Integer> tagEnds = new ArrayList<>();
        while (wm.find()) {
            long ts = parseTimeToMs(wm.group(1), wm.group(2), wm.group(3));
            if (ts >= 0L) {
                tagTimes.add(Math.max(0L, ts + offsetMs));
                tagStarts.add(wm.start());
                tagEnds.add(wm.end());
            }
        }
        if (tagTimes.isEmpty()) return null;

        List<WordSegment> segments = new ArrayList<>(tagTimes.size());
        for (int i = 0; i < tagTimes.size(); i++) {
            int segStart = tagEnds.get(i);
            int segEnd = (i + 1 < tagStarts.size()) ? tagStarts.get(i + 1) : contentRaw.length();
            String segText = contentRaw.substring(segStart, segEnd).replaceAll("\\s+", " ");
            segments.add(new WordSegment(tagTimes.get(i), segText));
        }
        return segments.toArray(new WordSegment[0]);
    }

    private static String stripWordTags(String contentRaw) {
        if (contentRaw == null || contentRaw.indexOf('<') < 0) return contentRaw != null ? contentRaw : "";
        return WORD_TAG_PATTERN.matcher(contentRaw).replaceAll("");
    }

    public static long[] toTimestampsArray(ParsedLyrics parsed) {
        if (parsed == null || parsed.lines == null) return new long[0];
        long[] out = new long[parsed.lines.length];
        for (int i = 0; i < parsed.lines.length; i++) {
            out[i] = parsed.lines[i].timestampMs;
        }
        return out;
    }

    public static String[] toLinesArray(ParsedLyrics parsed) {
        if (parsed == null || parsed.lines == null) return new String[0];
        String[] out = new String[parsed.lines.length];
        for (int i = 0; i < parsed.lines.length; i++) {
            out[i] = parsed.lines[i].text;
        }
        return out;
    }

    public static String[] toEncodedWordsArray(ParsedLyrics parsed) {
        if (parsed == null || parsed.lines == null) return new String[0];
        String[] out = new String[parsed.lines.length];
        for (int i = 0; i < parsed.lines.length; i++) {
            WordSegment[] words = parsed.lines[i].words;
            if (words == null || words.length == 0) {
                out[i] = "";
                continue;
            }
            StringBuilder sb = new StringBuilder();
            for (int w = 0; w < words.length; w++) {
                if (w > 0) sb.append('\u001E');
                sb.append(words[w].timestampMs).append('\u001F').append(words[w].text);
            }
            out[i] = sb.toString();
        }
        return out;
    }

    public static WordSegment[][] decodeWordsArray(String[] encoded) {
        if (encoded == null) return new WordSegment[0][];
        WordSegment[][] out = new WordSegment[encoded.length][];
        for (int i = 0; i < encoded.length; i++) {
            String row = encoded[i];
            if (row == null || row.isEmpty()) {
                out[i] = null;
                continue;
            }
            String[] parts = row.split("\u001E", -1);
            List<WordSegment> segs = new ArrayList<>(parts.length);
            for (String p : parts) {
                int sep = p.indexOf('\u001F');
                if (sep > 0) {
                    try {
                        long ts = Long.parseLong(p.substring(0, sep));
                        segs.add(new WordSegment(ts, p.substring(sep + 1)));
                    } catch (NumberFormatException ignored) {}
                }
            }
            out[i] = segs.isEmpty() ? null : segs.toArray(new WordSegment[0]);
        }
        return out;
    }

    public static ParsedLyrics parsePlainLyrics(String plainLyrics, long durationMs) {
        if (plainLyrics == null || plainLyrics.trim().isEmpty() || durationMs < 15_000L) {
            return new ParsedLyrics(new LyricLine[0], false);
        }
        String[] rawLines = plainLyrics.split("\\r?\\n");
        List<String> cleanLines = new ArrayList<>();
        for (String raw : rawLines) {
            if (raw == null) continue;
            String trimmed = raw.trim();
            if (trimmed.isEmpty() || PLAIN_SECTION_TAG_PATTERN.matcher(trimmed).matches()) {
                continue;
            }
            trimmed = LINE_TAG_PATTERN.matcher(trimmed).replaceAll("");
            trimmed = WORD_TAG_PATTERN.matcher(trimmed).replaceAll("").trim();
            if (!trimmed.isEmpty()) {
                cleanLines.add(trimmed);
            }
        }
        int n = cleanLines.size();
        if (n < 2) {
            return new ParsedLyrics(new LyricLine[0], false);
        }

        long startMs = Math.max(3_000L, Math.min(12_000L, Math.round(durationMs * 0.06)));
        long endMs = Math.round(durationMs * 0.94);
        long spanMs = Math.max(1_000L, endMs - startMs);

        double[] weights = new double[n];
        double totalWeight = 0.0;
        for (int i = 0; i < n; i++) {
            double w = Math.max(8, Math.min(80, cleanLines.get(i).length()));
            weights[i] = w;
            totalWeight += w;
        }
        if (totalWeight <= 0.0) {
            totalWeight = n;
        }

        LyricLine[] out = new LyricLine[n];
        double cumWeight = 0.0;
        long prevTs = -1L;
        for (int i = 0; i < n; i++) {
            long ts;
            if (i == 0) {
                ts = startMs;
            } else {
                long candidate = startMs + Math.round((cumWeight / totalWeight) * spanMs);
                ts = Math.max(prevTs + 100L, candidate);
                if (ts >= durationMs) {
                    ts = Math.max(prevTs + 1L, durationMs - 1L);
                }
            }
            out[i] = new LyricLine(ts, cleanLines.get(i), null);
            prevTs = ts;
            cumWeight += weights[i];
        }
        return new ParsedLyrics(out, false);
    }

    public static String formatAsLrc(ParsedLyrics parsed) {
        if (parsed == null || parsed.lines == null || parsed.lines.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(parsed.lines.length * 32);
        for (LyricLine line : parsed.lines) {
            if (line == null || line.text == null || line.text.isEmpty()) continue;
            long ms = Math.max(0L, line.timestampMs);
            long totalSec = ms / 1000L;
            long min = totalSec / 60L;
            long sec = totalSec % 60L;
            long cs = (ms % 1000L) / 10L;
            if (min < 10) sb.append('[').append('0').append(min);
            else sb.append('[').append(min);
            sb.append(':');
            if (sec < 10) sb.append('0');
            sb.append(sec).append('.');
            if (cs < 10) sb.append('0');
            sb.append(cs).append(']').append(line.text).append('\n');
        }
        return sb.toString();
    }
}
