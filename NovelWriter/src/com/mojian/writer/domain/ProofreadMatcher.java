package com.mojian.writer.domain;

import com.mojian.writer.model.ProofreadIssue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Deterministic local span resolver for model-returned proofreading issues.
 *
 * <p>LLMs are unreliable at counting character indices, so prompts ask for
 * verbatim source excerpts and this class maps them to exact UTF-16 offsets:
 * exact match → whitespace-insensitive match → conservative fuzzy match. A
 * resolved issue always satisfies {@code original.equals(text.substring(start, end))},
 * preventing blind or shifted replacements.</p>
 */
public final class ProofreadMatcher {
    private static final int MAX_EXACT_HITS = 64;
    private static final int MAX_WS_SPAN_SLACK = 48;
    private static final int MAX_FUZZY_LEN = 240;
    private static final double MIN_FUZZY_SIMILARITY = 0.85;

    private ProofreadMatcher() {
    }

    /** Resolves candidates inside [scopeStart, scopeEnd); returns sorted, non-overlapping issues. */
    public static List<ProofreadIssue> resolveAll(String fullText, List<ProofreadIssue> candidates,
                                                 int scopeStart, int scopeEnd) {
        List<ProofreadIssue> result = new ArrayList<>();
        if (fullText == null || candidates == null || candidates.isEmpty()) return result;
        int minScope = Math.max(0, Math.min(scopeStart, fullText.length()));
        int maxScope = Math.max(minScope, Math.min(scopeEnd, fullText.length()));
        if (minScope >= maxScope) return result;

        List<ProofreadIssue> ordered = new ArrayList<>();
        for (ProofreadIssue c : candidates) {
            if (c == null) continue;
            String original = c.original == null ? "" : c.original.trim();
            String suggestion = cleanSuggestion(c.suggestion);
            if (original.isEmpty() || original.length() > 1200 || suggestion.isEmpty()) continue;
            if (original.equals(suggestion)) continue;
            ProofreadIssue copy = c.copy();
            copy.original = original;
            copy.suggestion = suggestion;
            ordered.add(copy);
        }
        // Smaller spans (typically typos) claim their positions before longer sentence spans.
        Collections.sort(ordered, new Comparator<ProofreadIssue>() {
            @Override
            public int compare(ProofreadIssue a, ProofreadIssue b) {
                int len = Integer.compare(a.original.length(), b.original.length());
                if (len != 0) return len;
                return Integer.compare(a.type, b.type);
            }
        });

        NormIndex norm = null;
        List<ProofreadIssue> pending = new ArrayList<>(ordered);

        // Pass 1: exact verbatim matches.
        List<ProofreadIssue> still = new ArrayList<>();
        for (ProofreadIssue c : pending) {
            if (!matchExact(fullText, c, minScope, maxScope, result)) {
                still.add(c);
            }
        }

        // Pass 2: whitespace-insensitive matches (model collapsed \n or spaces).
        pending = still;
        still = new ArrayList<>();
        for (ProofreadIssue c : pending) {
            if (norm == null) norm = new NormIndex(fullText);
            if (!matchWhitespaceLoose(fullText, norm, c, minScope, maxScope, result)) {
                still.add(c);
            }
        }

        // Pass 3: conservative fuzzy fallback for tiny quoting mistakes (≤15% chars).
        pending = still;
        for (ProofreadIssue c : pending) {
            matchFuzzy(fullText, c, minScope, maxScope, result);
        }

        Collections.sort(result, new Comparator<ProofreadIssue>() {
            @Override
            public int compare(ProofreadIssue a, ProofreadIssue b) {
                return Integer.compare(a.start, b.start);
            }
        });
        return result;
    }

    /**
     * Ensures an issue still points at its exact {@code original} text in currentText,
     * re-locating nearby if the manuscript was edited. Returns false if it no longer exists.
     */
    public static boolean ensureLocation(ProofreadIssue issue, String currentText,
                                         int scopeStart, int scopeEnd) {
        if (issue == null || currentText == null) return false;
        int minScope = Math.max(0, Math.min(scopeStart, currentText.length()));
        int maxScope = Math.max(minScope, Math.min(scopeEnd, currentText.length()));
        int s = issue.start;
        int e = issue.end;
        if (s >= minScope && e > s && e <= maxScope
                && issue.original != null && issue.original.equals(currentText.substring(s, e))) {
            return true;
        }
        ProofreadIssue probe = issue.copy();
        probe.start = -1;
        probe.end = -1;
        probe.hintOffset = issue.start >= 0 ? issue.start
                : (issue.hintOffset >= 0 ? issue.hintOffset : minScope);
        List<ProofreadIssue> scratch = new ArrayList<>();
        boolean found = matchExact(currentText, probe, minScope, maxScope, scratch)
                || matchWhitespaceLoose(currentText, new NormIndex(currentText), probe,
                        minScope, maxScope, scratch)
                || matchFuzzy(currentText, probe, minScope, maxScope, scratch);
        if (found && probe.end > probe.start) {
            issue.start = probe.start;
            issue.end = probe.end;
            issue.original = currentText.substring(probe.start, probe.end);
            return true;
        }
        return false;
    }

    /**
     * Adjusts offsets of remaining issues after [editStart, editEnd) was replaced in newText.
     * Stale issues that can no longer be found verbatim are dropped rather than left pointing
     * at wrong characters.
     */
    public static List<ProofreadIssue> adjustAfterEdit(List<ProofreadIssue> remaining,
                                                       int editStart, int editEnd, int delta,
                                                       String newText, int scopeStart, int newScopeEnd) {
        List<ProofreadIssue> out = new ArrayList<>();
        if (remaining == null || newText == null) return out;
        int minScope = Math.max(0, Math.min(scopeStart, newText.length()));
        int maxScope = Math.max(minScope, Math.min(newScopeEnd, newText.length()));
        List<ProofreadIssue> sorted = new ArrayList<>();
        for (ProofreadIssue i : remaining) {
            if (i != null && i.start >= 0) sorted.add(i);
        }
        Collections.sort(sorted, new Comparator<ProofreadIssue>() {
            @Override
            public int compare(ProofreadIssue a, ProofreadIssue b) {
                return Integer.compare(a.start, b.start);
            }
        });
        NormIndex norm = null;
        for (ProofreadIssue issue : sorted) {
            int ns = -1;
            int ne = -1;
            if (issue.end <= editStart) {
                ns = issue.start;
                ne = issue.end;
            } else if (issue.start >= editEnd) {
                ns = issue.start + delta;
                ne = issue.end + delta;
            }
            if (ns >= minScope && ne > ns && ne <= maxScope
                    && newText.substring(ns, ne).equals(issue.original)
                    && !overlapsAny(ns, ne, out)) {
                issue.start = ns;
                issue.end = ne;
                out.add(issue);
                continue;
            }
            int hint = ns >= 0 ? ns : Math.min(Math.max(minScope, editStart), maxScope);
            issue.hintOffset = hint;
            issue.start = -1;
            issue.end = -1;
            if (norm == null) norm = new NormIndex(newText);
            if (matchExact(newText, issue, minScope, maxScope, out)
                    || matchWhitespaceLoose(newText, norm, issue, minScope, maxScope, out)) {
                continue;
            }
            // No verbatim occurrence remains: drop stale suggestion safely.
        }
        Collections.sort(out, new Comparator<ProofreadIssue>() {
            @Override
            public int compare(ProofreadIssue a, ProofreadIssue b) {
                return Integer.compare(a.start, b.start);
            }
        });
        return out;
    }

    /** Collapses whitespace and truncates for single-line card previews. */
    public static String snippet(String text, int maxLen) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isWhitespace(ch) || ch == '\u3000') {
                if (sb.length() > 0) space = true;
            } else {
                if (space) {
                    sb.append(' ');
                    space = false;
                }
                sb.append(ch);
            }
        }
        int limit = Math.max(8, maxLen);
        if (sb.length() <= limit) return sb.toString();
        int cut = limit;
        if (cut > 0 && cut < sb.length() && Character.isHighSurrogate(sb.charAt(cut - 1))) cut--;
        return sb.substring(0, cut) + "…";
    }

    public static String cleanSuggestion(String suggestion) {
        if (suggestion == null) return "";
        String s = suggestion.trim();
        // Strip common model prefixes such as "建议改为：" or "修改为：".
        String[] prefixes = {"建议改为：", "建议改为:", "修改为：", "修改为:", "改为：", "改为:"};
        for (String p : prefixes) {
            if (s.startsWith(p)) {
                s = s.substring(p.length()).trim();
                break;
            }
        }
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\""))
                || (s.startsWith("“") && s.endsWith("”")))) {
            String inner = s.substring(1, s.length() - 1);
            if (inner.indexOf('"') < 0) s = inner;
        }
        return s;
    }

    // ------------------------------------------------------------- internals

    private static boolean matchExact(String text, ProofreadIssue c, int minScope, int maxScope,
                                      List<ProofreadIssue> claimed) {
        List<String> variants = variantsOf(c.original);
        for (String v : variants) {
            List<int[]> hits = findAll(text, v, minScope, maxScope, MAX_EXACT_HITS);
            int[] best = pickBest(hits, c.hintOffset, claimed);
            if (best != null) {
                c.start = best[0];
                c.end = best[1];
                c.original = text.substring(c.start, c.end);
                claimed.add(c);
                return true;
            }
        }
        return false;
    }

    private static boolean matchWhitespaceLoose(String text, NormIndex norm, ProofreadIssue c,
                                                int minScope, int maxScope,
                                                List<ProofreadIssue> claimed) {
        List<String> variants = variantsOf(c.original);
        for (String v : variants) {
            String nv = normOf(v);
            if (nv.isEmpty()) continue;
            int normMin = norm.normIndexAtOrAfter(minScope);
            int normMax = norm.normIndexBefore(maxScope);
            List<int[]> hits = findAll(norm.text, nv, normMin, normMax, MAX_EXACT_HITS);
            List<int[]> mapped = new ArrayList<>();
            for (int[] h : hits) {
                int os = norm.startOfNormChar(h[0]);
                int oe = norm.endOfNormChar(h[1] - 1);
                if (oe <= os || oe - os > v.length() + MAX_WS_SPAN_SLACK) continue;
                mapped.add(new int[]{os, oe});
            }
            int[] best = pickBest(mapped, c.hintOffset, claimed);
            if (best != null) {
                c.start = best[0];
                c.end = best[1];
                c.original = text.substring(c.start, c.end);
                claimed.add(c);
                return true;
            }
        }
        return false;
    }

    private static boolean matchFuzzy(String text, ProofreadIssue c, int minScope, int maxScope,
                                      List<ProofreadIssue> claimed) {
        String v = c.original;
        int len = v.length();
        if (len < 4 || len > MAX_FUZZY_LEN) return false;

        Set<Integer> startSet = new HashSet<>();
        int[] fractions = {0, 25, 50, 75, 96};
        for (int pct : fractions) {
            int anchorPos = Math.min(len - 2, (len * pct) / 100);
            while (anchorPos < len - 1 && !isSolidChar(v.charAt(anchorPos))) anchorPos++;
            int anchorLen = Math.min(4, len - anchorPos);
            if (anchorLen < 2) continue;
            String anchor = v.substring(anchorPos, anchorPos + anchorLen);
            int low = minScope;
            int high = maxScope;
            if (c.hintOffset >= 0) {
                low = Math.max(minScope, c.hintOffset - len - 160);
                high = Math.min(maxScope, c.hintOffset + len + 160);
            }
            int from = low;
            int found = 0;
            while (from < high && found < 6) {
                int hit = text.indexOf(anchor, from);
                if (hit < 0 || hit + anchorLen > high) break;
                int approxStart = hit - anchorPos;
                if (approxStart >= minScope && approxStart < maxScope) {
                    startSet.add(approxStart);
                }
                from = hit + 1;
                found++;
            }
        }
        if (c.hintOffset >= minScope && c.hintOffset < maxScope) {
            startSet.add(c.hintOffset);
        }
        if (startSet.isEmpty()) return false;

        List<Integer> starts = new ArrayList<>(startSet);
        final int hint = c.hintOffset >= 0 ? c.hintOffset : minScope;
        Collections.sort(starts, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Integer.compare(Math.abs(a - hint), Math.abs(b - hint));
            }
        });

        int d = Math.min(10, Math.max(2, len / 12));
        int[] lens = {len, len - d, len + d};
        double bestSim = 0;
        int bestStart = -1;
        int bestEnd = -1;
        int tried = 0;
        for (int s : starts) {
            if (tried++ >= 20) break;
            for (int winLen : lens) {
                if (winLen < 1 || s + winLen > maxScope) continue;
                String window = text.substring(s, s + winLen);
                if (window.equals(c.suggestion)) continue;
                if (overlapsAny(s, s + winLen, claimed)) continue;
                int maxLen = Math.max(len, winLen);
                int maxDist = Math.min(30, (int) (maxLen * (1.0 - MIN_FUZZY_SIMILARITY)) + 1);
                int dist = levenshtein(v, window, maxDist);
                double sim = 1.0 - dist / (double) maxLen;
                if (sim >= MIN_FUZZY_SIMILARITY) {
                    int simCmp = Double.compare(sim, bestSim);
                    if (simCmp > 0 || (simCmp == 0 && bestStart >= 0
                            && Math.abs(s - hint) < Math.abs(bestStart - hint))) {
                        bestSim = sim;
                        bestStart = s;
                        bestEnd = s + winLen;
                    }
                }
            }
        }
        if (bestStart >= 0 && bestEnd > bestStart && !overlapsAny(bestStart, bestEnd, claimed)) {
            c.start = bestStart;
            c.end = bestEnd;
            c.original = text.substring(bestStart, bestEnd);
            claimed.add(c);
            return true;
        }
        return false;
    }

    private static int[] pickBest(List<int[]> hits, int hintOffset, List<ProofreadIssue> claimed) {
        int[] best = null;
        long bestScore = Long.MAX_VALUE;
        for (int[] h : hits) {
            if (overlapsAny(h[0], h[1], claimed)) continue;
            long score = hintOffset >= 0 ? Math.abs((long) h[0] - hintOffset) : h[0];
            if (score < bestScore) {
                bestScore = score;
                best = h;
            }
        }
        return best;
    }

    private static boolean overlapsAny(int start, int end, List<ProofreadIssue> claimed) {
        for (ProofreadIssue i : claimed) {
            if (i.start < end && start < i.end) return true;
        }
        return false;
    }

    private static List<int[]> findAll(String text, String needle, int minStart, int maxEnd, int limit) {
        List<int[]> out = new ArrayList<>();
        if (needle.isEmpty()) return out;
        int from = minStart;
        while (out.size() < limit) {
            int idx = text.indexOf(needle, from);
            if (idx < 0 || idx + needle.length() > maxEnd) break;
            out.add(new int[]{idx, idx + needle.length()});
            from = idx + 1;
        }
        return out;
    }

    private static List<String> variantsOf(String original) {
        List<String> out = new ArrayList<>();
        String t = original == null ? "" : original.trim();
        if (!t.isEmpty()) out.add(t);
        if (t.length() >= 3) {
            char first = t.charAt(0);
            char last = t.charAt(t.length() - 1);
            boolean quoted = (first == '"' && last == '"') || (first == '“' && last == '”')
                    || (first == '「' && last == '」') || (first == '『' && last == '』');
            if (quoted) {
                String inner = t.substring(1, t.length() - 1).trim();
                if (!inner.isEmpty() && !inner.equals(t)) out.add(inner);
            }
        }
        return out;
    }

    private static String normOf(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (!Character.isWhitespace(ch) && ch != '\u3000') sb.append(ch);
        }
        return sb.toString();
    }

    private static boolean isSolidChar(char ch) {
        return Character.isLetterOrDigit(ch) || (ch >= 0x4E00 && ch <= 0x9FFF);
    }

    private static int charLengthAt(String text, int index) {
        if (index < 0 || index >= text.length()) return 0;
        return Character.isHighSurrogate(text.charAt(index))
                && index + 1 < text.length()
                && Character.isLowSurrogate(text.charAt(index + 1)) ? 2 : 1;
    }

    private static int levenshtein(String a, String b, int maxDist) {
        int n = a.length();
        int m = b.length();
        if (Math.abs(n - m) > maxDist) return maxDist + 1;
        int[] prev = new int[m + 1];
        int[] cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            int rowMin = cur[0];
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
                cur[j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (rowMin > maxDist) return maxDist + 1;
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[m];
    }

    /** Whitespace-stripped view with exact back-mapping to original UTF-16 offsets. */
    private static final class NormIndex {
        final String text;
        final int[] positions;
        final String source;

        NormIndex(String source) {
            this.source = source;
            StringBuilder sb = new StringBuilder(source.length());
            List<Integer> pos = new ArrayList<>();
            for (int i = 0; i < source.length(); i++) {
                char ch = source.charAt(i);
                if (!Character.isWhitespace(ch) && ch != '\u3000') {
                    sb.append(ch);
                    pos.add(i);
                }
            }
            text = sb.toString();
            positions = new int[pos.size()];
            for (int i = 0; i < pos.size(); i++) positions[i] = pos.get(i);
        }

        int startOfNormChar(int k) {
            if (positions.length == 0 || k < 0) return 0;
            if (k >= positions.length) return positions[positions.length - 1];
            return positions[k];
        }

        int endOfNormChar(int k) {
            if (positions.length == 0 || k < 0) return 0;
            int clamped = Math.min(k, positions.length - 1);
            return positions[clamped] + charLengthAt(source, positions[clamped]);
        }



        int normIndexAtOrAfter(int origOffset) {
            for (int i = 0; i < positions.length; i++) {
                if (positions[i] >= origOffset) return i;
            }
            return positions.length;
        }

        int normIndexBefore(int origExclusiveEnd) {
            for (int i = positions.length - 1; i >= 0; i--) {
                if (positions[i] < origExclusiveEnd) return i + 1;
            }
            return 0;
        }
    }
}
