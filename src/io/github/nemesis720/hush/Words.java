package io.github.nemesis720.hush;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A word list held as a letter tree. Finds completions and likely fixes for what was typed. No Android code. */
final class Words {
    static final class Hit {
        final String word; final float score, cost; final boolean whole;     // whole: a fix of the full word, not a longer word
        Hit(String word, float score, float cost, boolean whole) { this.word = word; this.score = score; this.cost = cost; this.whole = whole; }
    }

    private static final int QUIET = 128;
    private char[] ch = new char[1 << 16];
    private int[] child = new int[1 << 16], next = new int[1 << 16];
    private byte[] freq = new byte[1 << 16], best = new byte[1 << 16];       // frequency x10 (0: not a word), best below this point
    private int size = 1;
    private final Map<String, String> cased = new HashMap<String, String>();

    // ---- building

    /** Adds a word. Fast when words arrive in order, still right when they don't. */
    void add(String word, int zipf10, boolean quiet) {
        String key = word.toLowerCase(Locale.ROOT);
        if (!key.equals(word)) cased.put(key, word);
        int at = 0;
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            int k = child[at];
            while (k != 0 && ch[k] != c) k = next[k];
            if (k == 0) {
                if (size == ch.length) grow();
                k = size++; ch[k] = c; next[k] = child[at]; child[at] = k;
            }
            at = k;
            if (!quiet && best[at] < zipf10) best[at] = (byte) zipf10;
        }
        freq[at] = (byte) (zipf10 | (quiet ? QUIET : 0));
    }

    private void grow() {
        int n = size * 2;
        ch = Arrays.copyOf(ch, n); child = Arrays.copyOf(child, n); next = Arrays.copyOf(next, n); freq = Arrays.copyOf(freq, n); best = Arrays.copyOf(best, n);
    }

    /** One line of words.txt: two digits, an optional '-', then the word. */
    void line(String s) {
        if (s.length() < 3) return;
        boolean quiet = s.charAt(2) == '-';
        add(s.substring(quiet ? 3 : 2), (s.charAt(0) - '0') * 10 + s.charAt(1) - '0', quiet);
    }

    // ---- reading

    private int find(String key) {
        int at = 0;
        for (int i = 0; i < key.length(); i++) {
            int k = child[at];
            while (k != 0 && ch[k] != key.charAt(i)) k = next[k];
            if (k == 0) return 0;
            at = k;
        }
        return at;
    }

    boolean has(String word) { return freq[find(word.toLowerCase(Locale.ROOT))] != 0; }

    /** The word with its own capitals, such as Monday or I'm. */
    String shown(String key) { String s = cased.get(key); return s == null ? key : s; }

    // ---- searching

    private String typed; private float[] xs, ys; private float limit;
    private float[][] rows = new float[0][];
    private final char[] path = new char[64];
    private List<Hit> hits;
    private int longest;

    /**
     * Words close to what was typed, best first. xs and ys say where each letter was touched, in key widths, so a tap near a
     * border counts as a small mistake and a tap far away as a big one.
     */
    List<Hit> near(String word, float[] xs, float[] ys, int count) {
        typed = word.toLowerCase(Locale.ROOT); this.xs = xs; this.ys = ys;
        hits = new ArrayList<Hit>();
        int n = typed.length();
        if (n == 0 || n > 24) return hits;
        limit = n < 2 ? 0 : n < 3 ? .4f : n < 4 ? .8f : n < 6 ? 1.15f : 1.7f;
        longest = n + 3;
        if (rows.length < longest + 1 || rows[0].length < n + 1) rows = new float[longest + 1][n + 1];
        for (int j = 0; j <= n; j++) rows[0][j] = j * .9f;
        for (int k = child[0]; k != 0; k = next[k]) walk(k, 1);
        java.util.Collections.sort(hits, new java.util.Comparator<Hit>() {
            @Override public int compare(Hit a, Hit b) { return Float.compare(b.score, a.score); }
        });
        List<Hit> out = new ArrayList<Hit>();
        for (Hit h : hits) {
            boolean seen = false;
            for (Hit o : out) seen |= o.word.equals(h.word);
            if (!seen) out.add(h);
            if (out.size() == count) break;
        }
        return out;
    }

    private void walk(int node, int depth) {
        char c = ch[node]; path[depth - 1] = c;
        int n = typed.length();
        float[] up = rows[depth - 1], row = rows[depth];
        // A letter that was left out. Apostrophes and doubled letters are the easiest to miss.
        float skip = c == '\'' ? .1f : depth > 1 && path[depth - 2] == c ? .22f : .75f;
        row[0] = up[0] + skip;
        float low = row[0];
        for (int j = 1; j <= n; j++) {
            char t = typed.charAt(j - 1);
            float v = up[j - 1] + (t == c ? 0 : swap(j - 1, c) + (depth == 1 ? .15f : 0));
            v = Math.min(v, up[j] + skip);
            v = Math.min(v, row[j - 1] + (j > 1 && typed.charAt(j - 2) == t ? .45f : .8f));       // a letter too many
            if (j > 1 && depth > 1 && t == path[depth - 2] && typed.charAt(j - 2) == c && t != c) v = Math.min(v, rows[depth - 2][j - 2] + .6f);
            row[j] = v;
            if (v < low) low = v;
        }
        if (low > limit) return;
        float cost = row[n];
        if (cost <= limit) {
            int f = freq[node];
            if (f > 0) hits.add(new Hit(shown(new String(path, 0, depth)), f / 10f - 3.2f * cost, cost, true));
            if (cost == 0 || n > 2 && cost <= .7f) longer(node, depth, cost);
        }
        if (depth < longest) for (int k = child[node]; k != 0; k = next[k]) walk(k, depth + 1);
    }

    private float swap(int j, char c) {
        float[] p = place(c);
        if (p == null) return 1.3f;
        float dx = xs[j] - p[0], dy = ys[j] - p[1];
        return Math.min(1.3f, .05f + .55f * (float) Math.sqrt(dx * dx + dy * dy));
    }

    /** The three commonest longer words from here. */
    private final String[] topWord = new String[3]; private final int[] topFreq = new int[3];
    private void longer(int node, int depth, float cost) {
        Arrays.fill(topFreq, 0);
        for (int k = child[node]; k != 0; k = next[k]) dig(k, depth + 1);
        for (int i = 0; i < 3; i++) if (topFreq[i] > 0)
            hits.add(new Hit(shown(topWord[i]), topFreq[i] / 10f - 3.2f * cost - .9f, cost, false));
    }

    private void dig(int node, int depth) {
        if (best[node] <= topFreq[2] || depth > path.length) return;
        path[depth - 1] = ch[node];
        int f = freq[node];
        if (f > topFreq[2]) {
            int i = 2;
            while (i > 0 && f > topFreq[i - 1]) { topFreq[i] = topFreq[i - 1]; topWord[i] = topWord[i - 1]; i--; }
            topFreq[i] = f; topWord[i] = new String(path, 0, depth);
        }
        for (int k = child[node]; k != 0; k = next[k]) dig(k, depth + 1);
    }

    // ---- where the letters are, in key widths

    private static final String[] LINES = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final float[][] PLACE = new float[26][];
    static {
        for (int r = 0; r < 3; r++) for (int i = 0; i < LINES[r].length(); i++)
            PLACE[LINES[r].charAt(i) - 'a'] = new float[] {i + .5f + (r == 0 ? 0 : r == 1 ? .5f : 1.5f), r * 1.3f + .65f};
    }
    static float[] place(char c) { return c >= 'a' && c <= 'z' ? PLACE[c - 'a'] : null; }
}
