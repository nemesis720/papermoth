package io.github.nemesis720.hush;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** A word list held as a letter tree. Finds completions and likely fixes for what was typed. No Android code. */
final class Words {
    static final class Hit {
        final String word; final float score, cost; final boolean whole;     // whole: a fix of the full word, not a longer word
        Hit(String word, float score, float cost, boolean whole) { this.word = word; this.score = score; this.cost = cost; this.whole = whole; }
    }

    private static final int QUIET = 128, MORE = 1 << 31;

    // The tree. A letter's children sit side by side, commonest first, so a search can stop early.
    private int size;
    private char[] ch; private byte[] freq, best;       // frequency x10 (0: not a word), best from here down
    private int[] kids;                                 // where the children start (0: none); the top bit says a sibling follows
    private int[] capAt = {}, capBits = {};             // words with their own capitals: where they end, and which letters

    // ---- building

    private static final class Node { char c; int freq, best, caps; final List<Node> kids = new ArrayList<Node>(); }
    private Node root;                                  // only for lists built here; the big list arrives already packed
    private boolean loose = true;

    synchronized void add(String word, int zipf10, boolean quiet) {
        String key = word.toLowerCase(Locale.ROOT);
        if (root == null) root = new Node();
        Node at = root;
        for (int i = 0; i < key.length(); i++) {
            Node k = null;
            for (int j = at.kids.size() - 1; j >= 0 && k == null; j--) if (at.kids.get(j).c == key.charAt(i)) k = at.kids.get(j);
            if (k == null) { k = new Node(); k.c = key.charAt(i); at.kids.add(k); }
            at = k;
            if (!quiet && at.best < zipf10) at.best = zipf10;
        }
        at.freq = zipf10 | (quiet ? QUIET : 0); at.caps = 0;
        if (key.length() == word.length()) for (int i = 0; i < Math.min(31, key.length()); i++) if (key.charAt(i) != word.charAt(i)) at.caps |= 1 << i;
        loose = true;
    }

    /** One line of words.txt: two digits, an optional '-', then the word. */
    void line(String s) {
        if (s.length() < 3) return;
        boolean quiet = s.charAt(2) == '-';
        add(s.substring(quiet ? 3 : 2), (s.charAt(0) - '0') * 10 + s.charAt(1) - '0', quiet);
    }

    private void pack() {
        if (!loose) return;
        loose = false;
        if (root == null) root = new Node();
        List<Node> all = new ArrayList<Node>(); all.add(root);
        List<Integer> first = new ArrayList<Integer>(), last = new ArrayList<Integer>();
        for (int i = 0; i < all.size(); i++) {
            List<Node> k = new ArrayList<Node>(all.get(i).kids);
            java.util.Collections.sort(k, new java.util.Comparator<Node>() { @Override public int compare(Node a, Node b) { return b.best != a.best ? b.best - a.best : a.c - b.c; } });
            first.add(k.isEmpty() ? 0 : all.size()); all.addAll(k); if (!k.isEmpty()) last.add(all.size() - 1);
        }
        size = all.size(); ch = new char[size]; freq = new byte[size]; best = new byte[size]; kids = new int[size];
        int caps = 0;
        for (int i = 0; i < size; i++) { Node n = all.get(i); ch[i] = n.c; freq[i] = (byte) n.freq; best[i] = (byte) n.best; kids[i] = first.get(i) | (i == 0 ? 0 : MORE); if (n.caps != 0) caps++; }
        for (int i : last) kids[i] &= ~MORE;
        capAt = new int[caps]; capBits = new int[caps]; caps = 0;
        for (int i = 0; i < size; i++) if (all.get(i).caps != 0) { capAt[caps] = i; capBits[caps++] = all.get(i).caps; }
    }

    /**
     * Writes the packed tree, so the phone can load it without building it. Where children start and what is best below
     * follow from the order, so they are left out.
     */
    synchronized void write(java.io.OutputStream to) throws java.io.IOException {
        pack();
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(8 + size * 2 + capAt.length * 8);
        b.putInt(size).putInt(capAt.length);
        // A letter needs 7 bits, or 5 here: a-z and the apostrophe. The other bits say "a sibling follows" and "has children".
        for (int i = 0; i < size; i++) {
            int c = i == 0 ? 0 : ch[i] == '\'' ? 26 : ch[i] - 'a';
            if (c < 0 || c > 26) throw new java.io.IOException("Only plain letters: " + ch[i]);
            b.put((byte) (c | (kids[i] < 0 ? 64 : 0) | (first(i) != 0 ? 32 : 0)));
        }
        b.put(freq); b.asIntBuffer().put(capAt).put(capBits);
        to.write(b.array());
    }

    static Words read(java.io.InputStream from) throws java.io.IOException {
        java.io.DataInputStream in = new java.io.DataInputStream(from);
        Words w = new Words(); w.loose = false; int n = w.size = in.readInt(), caps = in.readInt();
        byte[] b = new byte[n]; in.readFully(b); w.freq = new byte[n]; in.readFully(w.freq);
        char[] ch = w.ch = new char[n]; byte[] best = w.best = new byte[n]; int[] kids = w.kids = new int[n];
        for (int i = 0, at = 1; i < n; i++) {
            int c = b[i] & 31; ch[i] = c == 26 ? '\'' : (char) ('a' + c);
            if ((b[i] & 32) != 0) { kids[i] = at; while ((b[at] & 64) != 0) at++; at++; }
            if ((b[i] & 64) != 0) kids[i] |= MORE;
        }
        for (int i = n - 1; i >= 0; i--) {              // children come after their parents, so going backwards sees them first
            int m = w.freq[i] > 0 ? w.freq[i] : 0, k = kids[i] & ~MORE;
            if (k != 0) m = Math.max(m, best[k]);        // the first child is the best one
            best[i] = (byte) m;
        }
        b = new byte[2 * caps * 4]; in.readFully(b);
        java.nio.IntBuffer v = java.nio.ByteBuffer.wrap(b).asIntBuffer();
        w.capAt = new int[caps]; w.capBits = new int[caps]; v.get(w.capAt).get(w.capBits);
        return w;
    }

    // ---- reading

    private int first(int k) { return kids[k] & ~MORE; }
    private int next(int k) { return kids[k] < 0 ? k + 1 : 0; }

    private int find(String key) {
        int at = 0;
        for (int i = 0; i < key.length(); i++) {
            int k = first(at);
            while (k != 0 && ch[k] != key.charAt(i)) k = next(k);
            if (k == 0) return 0;
            at = k;
        }
        return at;
    }

    synchronized boolean has(String word) { pack(); int k = find(word.toLowerCase(Locale.ROOT)); return k != 0 && freq[k] != 0; }

    /** The word with its own capitals, such as Monday or I'm. */
    synchronized String shown(String key) { pack(); int k = find(key); return k == 0 ? key : shown(key, k); }

    private String shown(String key, int node) {
        int i = Arrays.binarySearch(capAt, node);
        if (i < 0) return key;
        char[] c = key.toCharArray();
        for (int j = 0; j < c.length && j < 31; j++) if ((capBits[i] >> j & 1) != 0) c[j] = Character.toUpperCase(c[j]);
        return new String(c);
    }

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
    synchronized List<Hit> near(String word, float[] xs, float[] ys, int count) {
        pack();
        Arrays.fill(floor, -99); typed = word.toLowerCase(Locale.ROOT); this.xs = xs; this.ys = ys;
        hits = new ArrayList<Hit>();
        int n = typed.length();
        if (n == 0 || n > 24) return hits;
        limit = n < 2 ? 0 : n < 3 ? .4f : n < 4 ? .8f : n < 6 ? 1.15f : 1.7f;
        longest = n + 3;
        if (rows.length < longest + 1 || rows[0].length < n + 1) rows = new float[longest + 1][n + 1];
        for (int j = 0; j <= n; j++) rows[0][j] = j * .9f;
        for (int k = first(0); k != 0; k = next(k)) walk(k, 1);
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
            if (f > 0) offer(node, new String(path, 0, depth), f / 10f - 3.2f * cost, cost, true);
            if (cost == 0 || n > 2 && cost <= .7f) longer(node, depth, cost);
        }
        if (depth < longest) for (int k = first(node); k != 0; k = next(k)) walk(k, depth + 1);
    }

    /** Keeps a find only if it could still reach the bar. The same word can turn up several times, hence the room. */
    private final float[] floor = new float[32];
    private void offer(int node, String key, float score, float cost, boolean whole) {
        int low = 0;
        for (int i = 1; i < floor.length; i++) if (floor[i] < floor[low]) low = i;
        if (score < floor[low]) return;
        floor[low] = score; hits.add(new Hit(shown(key, node), score, cost, whole));
    }

    private float swap(int j, char c) {
        float[] p = place(c);
        if (p == null) return 1.3f;
        float dx = xs[j] - p[0], dy = ys[j] - p[1];
        return Math.min(1.3f, .05f + .55f * (float) Math.sqrt(dx * dx + dy * dy));
    }

    /** The three commonest longer words from here. */
    private final int[] topNode = new int[3], topFreq = new int[3]; private final String[] topWord = new String[3];
    private void longer(int node, int depth, float cost) {
        Arrays.fill(topFreq, 0);
        for (int k = first(node); k != 0 && best[k] > topFreq[2]; k = next(k)) dig(k, depth + 1);
        for (int i = 0; i < 3; i++) if (topFreq[i] > 0)
            offer(topNode[i], topWord[i], topFreq[i] / 10f - 3.2f * cost - .9f, cost, false);
    }

    private void dig(int node, int depth) {
        if (best[node] <= topFreq[2] || depth > path.length) return;
        path[depth - 1] = ch[node];
        int f = freq[node];
        if (f > topFreq[2]) {
            int i = 2;
            while (i > 0 && f > topFreq[i - 1]) { topFreq[i] = topFreq[i - 1]; topWord[i] = topWord[i - 1]; topNode[i] = topNode[i - 1]; i--; }
            topFreq[i] = f; topWord[i] = new String(path, 0, depth); topNode[i] = node;
        }
        for (int k = first(node); k != 0 && best[k] > topFreq[2]; k = next(k)) dig(k, depth + 1);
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
