package io.github.tavataan.nowbarcolor;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java metadata sanitizer for media titles and channel/artist names across
 * {@link LyricsPackageFilter.SourceProfile#STRUCTURED_AUDIO},
 * {@link LyricsPackageFilter.SourceProfile#HYBRID_MUSIC_VIDEO}, and
 * {@link LyricsPackageFilter.SourceProfile#VIDEO_UGC}.
 */
public final class LyricsMetadataSanitizer {

    public static final class SanitizedQuery {
        public final String rawTitle;
        public final String rawArtist;
        public final String rawAlbum;
        public final String cleanTitle;
        public final String cleanArtist;
        public final String coreTitle;
        public final String swappedTitle;
        public final String swappedArtist;
        public final boolean hasSwappedCandidate;
        public final LyricsPackageFilter.SourceProfile sourceProfile;
        public final boolean wasSplitFromTitle;
        public final boolean hasVideoNoiseHint;
        public final String canonicalCacheArtist;
        public final String canonicalCacheTitle;

        SanitizedQuery(
                String rawTitle,
                String rawArtist,
                String rawAlbum,
                String cleanTitle,
                String cleanArtist,
                String coreTitle,
                String swappedTitle,
                String swappedArtist,
                boolean hasSwappedCandidate,
                LyricsPackageFilter.SourceProfile sourceProfile,
                boolean wasSplitFromTitle,
                boolean hasVideoNoiseHint,
                String canonicalCacheArtist,
                String canonicalCacheTitle) {
            this.rawTitle = rawTitle;
            this.rawArtist = rawArtist;
            this.rawAlbum = rawAlbum;
            this.cleanTitle = cleanTitle;
            this.cleanArtist = cleanArtist;
            this.coreTitle = coreTitle;
            this.swappedTitle = swappedTitle;
            this.swappedArtist = swappedArtist;
            this.hasSwappedCandidate = hasSwappedCandidate;
            this.sourceProfile = sourceProfile;
            this.wasSplitFromTitle = wasSplitFromTitle;
            this.hasVideoNoiseHint = hasVideoNoiseHint;
            this.canonicalCacheArtist = canonicalCacheArtist;
            this.canonicalCacheTitle = canonicalCacheTitle;
        }
    }

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final Pattern HASHTAG_TOKEN = Pattern.compile("(?i)(?:^|\\s)#+[\\p{L}\\p{N}_]+(?=$|\\s)");
    private static final Pattern TOPIC_SUFFIX = Pattern.compile("(?i)\\s*[-\\u2013\\u2014]\\s*topic\\s*$");
    private static final Pattern VEVO_SUFFIX = Pattern.compile("(?i)vevo\\s*$");
    private static final Pattern CHANNEL_TRAILING_SUFFIX = Pattern.compile(
            "(?i)\\s+(?:official\\s+music\\s+video|official\\s+lyric\\s+video|official\\s+video|official\\s+audio|official\\s+channel|official\\s+music|official\\s+lyrics|official|oficial|channel|canal|recordings|records|music|m[uú]sica|videos|v[ií]deos|lyrics|letras|subtituladas|tv|topic)\\s*$");
    private static final Pattern TRACK_INDEX_PREFIX = Pattern.compile(
            "^(?:0?\\d\\s*[.)]|\\d{2}\\s*[.)\\-\\u2013\\u2014])\\s+");

    private static final Pattern BRACKET_BLOCK = Pattern.compile(
            "(\\([^()]*\\)|\\[[^\\[\\]]*\\]|\\u3010[^\\u3010\\u3011]*\\u3011|\\u300c[^\\u300c\\u300d]*\\u300d)");
    private static final Pattern TRAILING_UNBRACKETED_NOISE = Pattern.compile(
            "(?i)\\s+(?:official\\s+music\\s+video|official\\s+lyric\\s+video|official\\s+video|official\\s+audio|lyric\\s+video|video\\s+oficial|clipe\\s+oficial|clip\\s+oficial|audio\\s+oficial|visualizer|visualiser)\\s*$");
    private static final Pattern PIPE_OR_DASH_NOISE_SPLIT = Pattern.compile(
            "^(.*)\\s+(?:[-\\u2013\\u2014|])\\s+([^\\-\\u2013\\u2014|]+)$");
    private static final Pattern SEPARATOR_PATTERN = Pattern.compile(
            "\\s+(?:[-\\u2013\\u2014|:]|//)\\s+");

    private static final Set<String> RELAXED_PAREN_VERSION_TOKENS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "acoustic", "acustico", "acustica", "remix", "live", "slowed",
                    "nightcore", "unplugged", "session", "version", "versao"
            )));
    private static final Set<String> RELAXED_DASH_VERSION_TOKENS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "acoustic", "remix", "live", "slowed", "reverb", "nightcore", "unplugged"
            )));

    private static final Set<String> PURE_NOISE_TOKENS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "official", "oficial", "video", "videos", "music", "musica", "audio",
                    "lyric", "lyrics", "letra", "letras", "sub", "subs", "subtitulado",
                    "subtitulada", "subtituladas", "espanol", "english", "portugues",
                    "traducida", "traducido", "traducao", "legendado", "legendada",
                    "visualizer", "visualiser", "videoclip", "clip", "clipe", "mv", "m", "v",
                    "pv", "hd", "hq", "4k", "8k", "uhd", "fhd", "1080p", "720p", "60fps",
                    "remaster", "remastered", "explicit", "clean", "full", "song",
                    "completa", "completo", "out", "now", "new", "shorts", "cc", "topic",
                    "vevo", "en", "con", "y", "e", "by", "dir", "directed", "prod"
            )));

    private static final Set<String> PRESERVE_VERSION_TOKENS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "acoustic", "acustico", "acustica", "remix", "live", "vivo",
                    "slowed", "reverb", "sped", "nightcore", "unplugged", "session",
                    "taylor", "taylors", "instrumental", "karaoke", "duet"
            )));

    private static final Set<String> GENERIC_CHANNEL_NAMES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "", "various", "various artists", "artist", "unknown", "unknown artist",
                    "music", "musica", "lyrics", "lyric", "letras", "subtituladas",
                    "sub español", "oficial", "official", "video", "videos", "vevo",
                    "topic", "youtube", "soundcloud", "nightcore", "chill", "lofi",
                    "playlist", "hits", "top hits", "club"
            )));

    private LyricsMetadataSanitizer() {}

    public static SanitizedQuery sanitize(
            String rawArtist, String rawTitle, String rawAlbum, String sourcePackage) {
        LyricsPackageFilter.SourceProfile profile = LyricsPackageFilter.classifySourceProfile(sourcePackage);
        String inTitle = normalizeBasicText(rawTitle, false);
        String inArtist = normalizeBasicText(rawArtist, false);
        String inAlbum = rawAlbum != null ? MULTI_SPACE.matcher(rawAlbum.trim()).replaceAll(" ") : "";

        boolean hadNoise = false;
        String cleanedArtist = cleanArtistName(inArtist, profile);

        StringBuilder noiseOut = new StringBuilder();
        String cleanedTitle = cleanTitleText(inTitle, noiseOut);
        if (noiseOut.length() > 0) {
            hadNoise = true;
        }
        if (cleanedArtist.length() != inArtist.length()) {
            hadNoise = true;
        }

        String finalArtist = cleanedArtist;
        String finalTitle = cleanedTitle;
        boolean wasSplit = false;
        boolean hasSwapped = false;
        String swappedTitle = "";
        String swappedArtist = "";

        SplitPair split = findFirstSplit(cleanedTitle);
        if (split != null) {
            String left = split.left;
            String right = split.right;
            boolean isGenericArtist = isGenericOrEmptyChannel(finalArtist);
            boolean leftMatchesArtist = !finalArtist.isEmpty() && namesRoughlyMatch(left, finalArtist);
            boolean rightMatchesArtist = !finalArtist.isEmpty() && namesRoughlyMatch(right, finalArtist);

            if (profile == LyricsPackageFilter.SourceProfile.VIDEO_UGC) {
                wasSplit = true;
                if (rightMatchesArtist && !leftMatchesArtist) {
                    finalArtist = right;
                    finalTitle = left;
                } else {
                    finalArtist = left;
                    finalTitle = right;
                    if (!leftMatchesArtist) {
                        hasSwapped = true;
                        swappedArtist = right;
                        swappedTitle = left;
                    }
                }
            } else {
                // HYBRID_MUSIC_VIDEO or STRUCTURED_AUDIO: split only when artist is generic/empty or left echoes artist
                if (isGenericArtist || leftMatchesArtist) {
                    wasSplit = true;
                    finalArtist = leftMatchesArtist ? finalArtist : left;
                    finalTitle = right;
                    if (isGenericArtist && !leftMatchesArtist) {
                        hasSwapped = true;
                        swappedArtist = right;
                        swappedTitle = left;
                    }
                } else if (rightMatchesArtist) {
                    wasSplit = true;
                    finalArtist = right;
                    finalTitle = left;
                }
            }
        }

        finalTitle = stripOuterQuotes(finalTitle).trim();
        finalArtist = stripOuterQuotes(finalArtist).trim();
        if (finalTitle.isEmpty()) {
            finalTitle = inTitle;
        }
        if (finalArtist.isEmpty() && !inArtist.isEmpty() && !isGenericOrEmptyChannel(inArtist)) {
            finalArtist = inArtist;
        }

        String core = buildCoreTitle(finalTitle);
        if (core.isEmpty()) {
            core = finalTitle;
        }

        String cacheArtist = normalizeForMatch(finalArtist);
        if (cacheArtist.isEmpty()) {
            cacheArtist = normalizeForMatch(inArtist);
        }
        String cacheTitle = normalizeForMatch(stripVersionParensOnly(core));
        if (cacheTitle.isEmpty()) {
            cacheTitle = normalizeForMatch(finalTitle);
        }

        return new SanitizedQuery(
                rawTitle != null ? rawTitle : "",
                rawArtist != null ? rawArtist : "",
                inAlbum,
                finalTitle,
                finalArtist,
                core,
                swappedTitle,
                swappedArtist,
                hasSwapped,
                profile,
                wasSplit,
                hadNoise,
                cacheArtist,
                cacheTitle);
    }

    static String cleanArtistName(String artist, LyricsPackageFilter.SourceProfile profile) {
        if (artist == null) {
            return "";
        }
        String working = normalizeBasicText(artist, true);
        if (working.isEmpty()) {
            return "";
        }
        String original = working;

        // Always strip YouTube Music autogenerated " - Topic" in every profile
        String noTopic = TOPIC_SUFFIX.matcher(working).replaceFirst("").trim();
        if (noTopic.length() >= 2) {
            working = noTopic;
        }

        if (profile == LyricsPackageFilter.SourceProfile.STRUCTURED_AUDIO) {
            return working;
        }

        // Strip trailing VEVO and split attached CamelCase if no spaces existed (e.g. TheWeekndVEVO -> The Weeknd)
        Matcher vevoM = VEVO_SUFFIX.matcher(working);
        if (vevoM.find()) {
            boolean hadSpaceBeforeVevo = vevoM.start() > 0 && Character.isWhitespace(working.charAt(vevoM.start() - 1));
            String stem = working.substring(0, vevoM.start()).trim();
            if (stem.length() >= 2) {
                if (!hadSpaceBeforeVevo && !stem.contains(" ")) {
                    stem = splitCamelCaseIdentifier(stem);
                }
                working = stem;
            }
        }

        // Iteratively strip trailing channel suffixes while keeping >= 2 chars (never touching prefix like "TV Girl" / "Official Hige Dandism")
        for (int pass = 0; pass < 3; pass++) {
            String next = CHANNEL_TRAILING_SUFFIX.matcher(working).replaceFirst("").trim();
            if (next.equals(working) || next.length() < 2) {
                break;
            }
            working = next;
        }

        return working.length() >= 2 ? working : original;
    }

    private static String splitCamelCaseIdentifier(String stem) {
        if (stem == null || stem.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(stem.length() + 4);
        int len = stem.length();
        for (int i = 0; i < len; i++) {
            char c = stem.charAt(i);
            if (c == '_' || c == '.') {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') {
                    sb.append(' ');
                }
                continue;
            }
            if (i > 0 && Character.isUpperCase(c)) {
                char prev = stem.charAt(i - 1);
                boolean prevLowerOrDigit = Character.isLowerCase(prev) || Character.isDigit(prev);
                boolean nextLower = (i + 1 < len) && Character.isLowerCase(stem.charAt(i + 1));
                if (prevLowerOrDigit || (Character.isUpperCase(prev) && nextLower)) {
                    if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') {
                        sb.append(' ');
                    }
                }
            }
            sb.append(c);
        }
        return MULTI_SPACE.matcher(sb.toString()).replaceAll(" ").trim();
    }

    static String cleanTitleText(String title, StringBuilder strippedFlagOut) {
        if (title == null) {
            return "";
        }
        String working = normalizeBasicText(title, true);
        if (working.isEmpty()) {
            return "";
        }

        String noHashtags = HASHTAG_TOKEN.matcher(working).replaceAll(" ");
        if (!noHashtags.equals(working) && strippedFlagOut != null) {
            strippedFlagOut.append('1');
        }
        working = MULTI_SPACE.matcher(noHashtags).replaceAll(" ").trim();

        // Strip leading tracklist index (e.g. "01. Song", "03 - Song")
        String noIdx = TRACK_INDEX_PREFIX.matcher(working).replaceFirst("").trim();
        if (!noIdx.equals(working) && !noIdx.isEmpty()) {
            working = noIdx;
            if (strippedFlagOut != null) strippedFlagOut.append('1');
        }

        // Remove noise-only bracket/parenthetical blocks while keeping musical versions & feat.
        Matcher bm = BRACKET_BLOCK.matcher(working);
        StringBuffer sb = new StringBuffer();
        boolean bracketRemoved = false;
        while (bm.find()) {
            String block = bm.group(1);
            String inner = block.substring(1, block.length() - 1).trim();
            if (isPureNoiseSegment(inner)) {
                bm.appendReplacement(sb, " ");
                bracketRemoved = true;
            } else {
                bm.appendReplacement(sb, Matcher.quoteReplacement(block));
            }
        }
        bm.appendTail(sb);
        if (bracketRemoved && strippedFlagOut != null) {
            strippedFlagOut.append('1');
        }
        working = MULTI_SPACE.matcher(sb.toString()).replaceAll(" ").trim();

        // Remove trailing noise after separator (" - Official Video", " | Lyrics", etc.)
        for (int pass = 0; pass < 3; pass++) {
            Matcher pm = PIPE_OR_DASH_NOISE_SPLIT.matcher(working);
            if (!pm.matches()) {
                break;
            }
            String left = pm.group(1).trim();
            String right = pm.group(2).trim();
            if (!left.isEmpty() && isPureNoiseSegment(right)) {
                working = left;
                if (strippedFlagOut != null) strippedFlagOut.append('1');
            } else {
                break;
            }
        }

        // Remove explicit trailing unbracketed phrase like "Official Music Video"
        String noTrail = TRAILING_UNBRACKETED_NOISE.matcher(working).replaceFirst("").trim();
        if (!noTrail.equals(working) && !noTrail.isEmpty()) {
            working = noTrail;
            if (strippedFlagOut != null) strippedFlagOut.append('1');
        }

        working = stripOuterQuotes(working);
        return MULTI_SPACE.matcher(working).replaceAll(" ").trim();
    }

    static String buildCoreTitle(String cleanTitle) {
        if (cleanTitle == null || cleanTitle.isEmpty()) {
            return "";
        }
        String core = stripParenFeatOrWith(cleanTitle);
        core = stripTrailingFeat(core);
        core = MULTI_SPACE.matcher(core).replaceAll(" ").trim();
        core = stripVersionParensOnly(core);
        return core.trim();
    }

    private static String stripVersionParensOnly(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String out = stripRelaxedVersionParens(text);
        out = stripRelaxedVersionDash(out);
        return MULTI_SPACE.matcher(out).replaceAll(" ").trim();
    }

    private static boolean isOpenBracket(char ch) {
        return ch == '(' || ch == '[' || ch == '\u3010';
    }

    private static boolean isCloseBracket(char ch) {
        return ch == ')' || ch == ']' || ch == '\u3011';
    }

    private static boolean isWordChar(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '_';
    }

    private static boolean startsWithKeywordBoundary(String text, int start, String keyword) {
        int kwLen = keyword.length();
        if (start + kwLen > text.length()) {
            return false;
        }
        if (!text.regionMatches(true, start, keyword, 0, kwLen)) {
            return false;
        }
        int after = start + kwLen;
        return after == text.length() || !isWordChar(text.charAt(after));
    }

    private static String stripParenFeatOrWith(String text) {
        int len = text.length();
        StringBuilder sb = new StringBuilder(len);
        int i = 0;
        while (i < len) {
            char ch = text.charAt(i);
            if (isOpenBracket(ch)) {
                int closeIdx = -1;
                for (int j = i + 1; j < len; j++) {
                    if (isCloseBracket(text.charAt(j))) {
                        closeIdx = j;
                        break;
                    }
                }
                if (closeIdx != -1) {
                    String inner = text.substring(i + 1, closeIdx).trim();
                    if (startsWithKeywordBoundary(inner, 0, "featuring")
                            || startsWithKeywordBoundary(inner, 0, "feat")
                            || startsWithKeywordBoundary(inner, 0, "with")
                            || startsWithKeywordBoundary(inner, 0, "con")
                            || startsWithKeywordBoundary(inner, 0, "ft")) {
                        sb.append(' ');
                        i = closeIdx + 1;
                        continue;
                    }
                    sb.append(text, i, closeIdx + 1);
                    i = closeIdx + 1;
                    continue;
                }
            }
            sb.append(ch);
            i++;
        }
        return sb.toString();
    }

    private static String stripTrailingFeat(String text) {
        int len = text.length();
        for (int i = 1; i < len; i++) {
            if (!Character.isWhitespace(text.charAt(i)) && Character.isWhitespace(text.charAt(i - 1))) {
                if (startsWithKeywordBoundary(text, i, "featuring")
                        || startsWithKeywordBoundary(text, i, "feat")
                        || startsWithKeywordBoundary(text, i, "ft")) {
                    int wsStart = i - 1;
                    while (wsStart > 0 && Character.isWhitespace(text.charAt(wsStart - 1))) {
                        wsStart--;
                    }
                    return text.substring(0, wsStart);
                }
            }
        }
        return text;
    }

    private static boolean hasRelaxedParenVersionKeyword(String inner) {
        String norm = normalizeForMatch(inner);
        if (norm.isEmpty()) {
            return false;
        }
        String[] tokens = norm.split(" ");
        for (int i = 0; i < tokens.length; i++) {
            String tok = tokens[i];
            if (RELAXED_PAREN_VERSION_TOKENS.contains(tok)) {
                return true;
            }
            if (i + 1 < tokens.length) {
                String next = tokens[i + 1];
                if (("en".equals(tok) && "vivo".equals(next))
                        || ("ao".equals(tok) && "vivo".equals(next))
                        || ("sped".equals(tok) && "up".equals(next))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String stripRelaxedVersionParens(String text) {
        int len = text.length();
        StringBuilder sb = new StringBuilder(len);
        int i = 0;
        while (i < len) {
            char ch = text.charAt(i);
            if (isOpenBracket(ch)) {
                int closeIdx = -1;
                for (int j = i + 1; j < len; j++) {
                    if (isCloseBracket(text.charAt(j))) {
                        closeIdx = j;
                        break;
                    }
                }
                if (closeIdx != -1) {
                    String inner = text.substring(i + 1, closeIdx);
                    if (hasRelaxedParenVersionKeyword(inner)) {
                        sb.append(' ');
                    } else {
                        sb.append(text, i, closeIdx + 1);
                    }
                    i = closeIdx + 1;
                    continue;
                }
            }
            sb.append(ch);
            i++;
        }
        return sb.toString();
    }

    private static boolean hasRelaxedDashVersionKeyword(String suffix) {
        String norm = normalizeForMatch(suffix);
        if (norm.isEmpty()) {
            return false;
        }
        String[] tokens = norm.split(" ");
        for (int i = 0; i < tokens.length; i++) {
            String tok = tokens[i];
            if (RELAXED_DASH_VERSION_TOKENS.contains(tok)) {
                return true;
            }
            if (i + 1 < tokens.length && "sped".equals(tok) && "up".equals(tokens[i + 1])) {
                return true;
            }
        }
        return false;
    }

    private static String stripRelaxedVersionDash(String text) {
        int len = text.length();
        for (int i = 1; i < len - 1; i++) {
            char ch = text.charAt(i);
            if ((ch == '-' || ch == '\u2013' || ch == '\u2014')
                    && Character.isWhitespace(text.charAt(i - 1))
                    && Character.isWhitespace(text.charAt(i + 1))) {
                int wsStart = i - 1;
                while (wsStart > 0 && Character.isWhitespace(text.charAt(wsStart - 1))) {
                    wsStart--;
                }
                if (hasRelaxedDashVersionKeyword(text.substring(i + 1))) {
                    return text.substring(0, wsStart);
                }
                return text;
            }
        }
        return text;
    }

    static boolean isPureNoiseSegment(String rawInner) {
        if (rawInner == null) {
            return false;
        }
        String norm = normalizeForMatch(rawInner);
        if (norm.isEmpty()) {
            return true;
        }
        if (norm.startsWith("prod by ") || norm.startsWith("produced by ")
                || norm.startsWith("directed by ") || norm.startsWith("dir by ")
                || norm.contains("color coded")) {
            return true;
        }
        String[] tokens = norm.split("\\s+");
        if (tokens.length == 0) {
            return false;
        }
        for (String tok : tokens) {
            if (PRESERVE_VERSION_TOKENS.contains(tok)) {
                return false;
            }
        }
        boolean hasRemasterWord = norm.contains("remaster");
        for (String tok : tokens) {
            if (tok.isEmpty()) continue;
            if (PURE_NOISE_TOKENS.contains(tok)) continue;
            // Allow 4-digit year token inside remaster blocks e.g. "(2011 Remaster)"
            if (hasRemasterWord && tok.matches("^(?:19|20)\\d{2}$")) continue;
            return false;
        }
        return true;
    }

    private static boolean isGenericOrEmptyChannel(String artist) {
        String norm = normalizeForMatch(artist);
        if (norm.isEmpty() || GENERIC_CHANNEL_NAMES.contains(norm)) {
            return true;
        }
        return norm.length() <= 1;
    }

    static boolean namesRoughlyMatch(String a, String b) {
        String na = normalizeForMatch(a);
        String nb = normalizeForMatch(b);
        if (na.isEmpty() || nb.isEmpty()) {
            return false;
        }
        if (na.equals(nb)) {
            return true;
        }
        String naCompact = na.replace(" ", "");
        String nbCompact = nb.replace(" ", "");
        if (naCompact.equals(nbCompact)) {
            return true;
        }
        return (na.length() >= 4 && nb.contains(na)) || (nb.length() >= 4 && na.contains(nb));
    }

    private static final class SplitPair {
        final String left;
        final String right;

        SplitPair(String left, String right) {
            this.left = left;
            this.right = right;
        }
    }

    private static SplitPair findFirstSplit(String title) {
        if (title == null || title.isEmpty()) {
            return null;
        }
        Matcher m = SEPARATOR_PATTERN.matcher(title);
        if (!m.find()) {
            return null;
        }
        String left = title.substring(0, m.start()).trim();
        String right = title.substring(m.end()).trim();
        if (left.isEmpty() || right.isEmpty()) {
            return null;
        }
        return new SplitPair(left, right);
    }

    private static String normalizeBasicText(String input, boolean stripEdgeEmojis) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        int len = input.length();
        for (int i = 0; i < len; i++) {
            char ch = input.charAt(i);
            if (ch == '\u00A0' || ch == '\u200B' || ch == '\uFEFF') {
                sb.append(' ');
            } else if (ch == '\u201C' || ch == '\u201D') {
                sb.append('"');
            } else if (ch == '\u2018' || ch == '\u2019') {
                sb.append('\'');
            } else {
                sb.append(ch);
            }
        }
        String out = MULTI_SPACE.matcher(sb.toString()).replaceAll(" ").trim();
        if (stripEdgeEmojis && !out.isEmpty()) {
            out = stripBoundaryEmojis(out);
        }
        return stripOuterQuotes(out);
    }

    private static String stripOuterQuotes(String s) {
        if (s == null) return "";
        String trimmed = s.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    private static String stripBoundaryEmojis(String s) {
        int start = 0;
        int end = s.length();
        while (start < end) {
            int cp = Character.codePointAt(s, start);
            if (isEmojiOrJoinerCodePoint(cp) || Character.isWhitespace(cp)) {
                start += Character.charCount(cp);
            } else {
                break;
            }
        }
        while (end > start) {
            int cp = Character.codePointBefore(s, end);
            if (isEmojiOrJoinerCodePoint(cp) || Character.isWhitespace(cp)) {
                end -= Character.charCount(cp);
            } else {
                break;
            }
        }
        return s.substring(start, end).trim();
    }

    private static boolean isEmojiOrJoinerCodePoint(int cp) {
        if (cp == 0x200D || (cp >= 0xFE00 && cp <= 0xFE0F)) {
            return true;
        }
        if ((cp >= 0x1F300 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF)) {
            return true;
        }
        return Character.getType(cp) == Character.OTHER_SYMBOL && cp > 0x2000;
    }

    /**
     * NFKD-folds diacritics, lowercases, strips punctuation (keeping Unicode letters & digits),
     * and collapses whitespace for comparison and cache keys.
     */
    public static String normalizeForMatch(String input) {
        if (input == null) {
            return "";
        }
        String nfkd = Normalizer.normalize(input, Normalizer.Form.NFKD);
        String noMarks = COMBINING_MARKS.matcher(nfkd).replaceAll("").toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(noMarks.length());
        boolean prevSpace = false;
        for (int i = 0; i < noMarks.length(); i++) {
            char ch = noMarks.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                out.append(ch);
                prevSpace = false;
            } else if (!prevSpace && out.length() > 0) {
                out.append(' ');
                prevSpace = true;
            }
        }
        return out.toString().trim();
    }
}
