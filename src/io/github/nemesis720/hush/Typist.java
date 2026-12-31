package io.github.nemesis720.hush;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns taps into text: capitals, suggestions, autocorrect and undo. No Android code.
 * Holds only the word being typed. It never stores text, and the only way to the private word list is keep().
 */
final class Typist {
    static final int OFF = 0, ONCE = 1, LOCK = 2;

    interface Keeper { void keep(String word); }
    /** Runs the first part away from the screen, then the second part back on it. */
    interface Worker { void run(Runnable away, Runnable then); }
    Worker worker;                                // null: search at once
    boolean sentences;                            // this box capitalises sentences, not every word or letter

    // Set for each text box
    boolean suggest, correct, capitals, doubleSpace, raw, mayKeep = true;
    // Set by the person
    boolean wantCorrect = true, wantCapitals = true;

    Editor ed;
    Words words = new Words(), own = new Words();
    final Keeper keeper;

    int shift;
    /** What the bar shows. The middle word is what space will type when 'fixing' is true. */
    final List<String> bar = new ArrayList<String>();
    boolean fixing, quoted;                       // quoted: the first entry is exactly what was typed, and isn't a known word
    String offer;                                 // a new word the person may save

    private final StringBuilder word = new StringBuilder();
    private final float[] xs = new float[64], ys = new float[64];
    private String fix;
    private String undoTyped, undoShown;          // the last autocorrection, until the next key
    private boolean spaced;                       // the last space was added by us
    private long lastSpace;
    private boolean handShift;
    private boolean mine;                         // the next cursor news is about our own change
    private volatile int turn;                    // which word the search is for; older ones are dropped
    private boolean waiting;
    /** A finished word the person put the cursor in, to swap for another. */
    private String touched; private int left, right;
    boolean wandered;                             // the cursor went somewhere by itself, not because of a key here
    /** Words the person changed back. Kept in memory only, and gone when Android closes the keyboard. */
    private final Set<String> leave = new HashSet<String>();

    Typist(Keeper keeper) { this.keeper = keeper; }

    // ---- moving between text boxes

    void start(Editor e, boolean suggest, boolean correct, boolean capitals, boolean doubleSpace, boolean raw) {
        ed = e; this.suggest = suggest; this.correct = correct; this.capitals = capitals; this.doubleSpace = doubleSpace; this.raw = raw;
        word.setLength(0); forget(); offer = null; shift = OFF; handShift = mine = false;
        look(); autoShift();
    }

    void stop() {
        if (ed != null && word.length() > 0) ed.finish();
        word.setLength(0); forget(); offer = null; ed = null; look();        // also drops a search still running
    }

    /** The cursor moved. composeEnd is where the unfinished word ends, or -1. */
    void moved(int start, int end, int composeEnd) {
        wandered = false;
        if (ed == null) return;
        if (touched != null) { touched = null; look(); }
        if (word.length() > 0) {
            if (start == composeEnd && end == composeEnd) return;
            // Late news from before the latest key says -1 too, so check the text itself.
            if (composeEnd < 0 && start == end && word.toString().equals(ed.before(word.length()))) return;
            ed.finish(); word.setLength(0); forget(); look();
        }
        boolean ours = mine && start == end; mine = false;
        wandered = !ours && start == end;
        if (!handShift && !ours) autoShift();
    }

    /** Offers other words for the one the cursor is in. Space leaves it alone; only a tap on the bar changes it. */
    void peek() {
        if (ed == null || raw || !suggest || word.length() > 0 || offer != null) return;
        String b = ed.before(30), a = ed.after(30);
        if (b == null) return;
        if (a == null) a = "";
        int i = b.length(), j = 0;
        while (i > 0 && letter(b.charAt(i - 1))) i--;
        while (j < a.length() && letter(a.charAt(j))) j++;
        String w = b.substring(i) + a.substring(0, j);
        if (w.length() < 2 || w.length() > 24 || i == 0 && b.length() == 30 || j == 30 || !Character.isLetter(w.charAt(0)) || !Character.isLetter(w.charAt(w.length() - 1))) return;
        if (i > 0 && "@/_.0123456789".indexOf(b.charAt(i - 1)) >= 0 || j < a.length() && "@/_0123456789".indexOf(a.charAt(j)) >= 0) return;
        touched = w; left = b.length() - i; right = j; look();
    }
    private static boolean letter(char c) { return Character.isLetter(c) || c == '\''; }
    boolean peeking() { return touched != null && bar.size() == 3; }
    void unpeek() { touched = null; look(); }

    // ---- keys

    /** x and y are where the key was touched, in key widths; NaN if it wasn't a letter key. */
    void key(String s, float x, float y) {
        if (ed == null) return;
        offer = null;
        if (shift != OFF && s.length() == 1) s = s.toUpperCase(Locale.ROOT);
        char c = s.charAt(0);
        boolean part = s.length() == 1 && (Character.isLetter(c) || word.length() > 0 && (c == '\'' || c >= '0' && c <= '9'));
        if (part && !raw && word.length() < 48) {
            forget();
            float[] p = Float.isNaN(x) ? Words.place(Character.toLowerCase(c)) : null;
            xs[word.length()] = p != null ? p[0] : Float.isNaN(x) ? -9 : x; ys[word.length()] = p != null ? p[1] : Float.isNaN(y) ? -9 : y;
            word.append(c);
            if (suggest) ed.compose(word.toString()); else { ed.commit(s); word.setLength(0); }
            if (shift == ONCE) shift = OFF;
            handShift = false;
            look();
            return;
        }
        boolean stop = s.length() == 1 && ".,!?;:)".indexOf(c) >= 0, tidy = spaced;
        ed.begin();
        boolean fixed = close(stop, s);
        if (!fixed) {
            // "word ." becomes "word." when the space was ours
            if (tidy && stop && " ".equals(ed.before(1))) ed.delete(1);
            ed.commit(s);
        }
        ed.end();
        handShift = false; mine = true; look();
        // Only a space or an opening mark can be followed by a capital, so usually there is no need to ask the app
        if (sentences && s.length() == 1 && !Character.isWhitespace(c) && "\"'([{<¿¡“‘«".indexOf(c) < 0) { if (shift != LOCK) shift = OFF; } else autoShift();
    }

    void space(long now) {
        if (ed == null) return;
        offer = null;
        ed.begin();
        boolean had = word.length() > 0;
        if (!close(true, " ")) {
            String b = doubleSpace && !had && now - lastSpace < 700 ? ed.before(2) : null;
            if (b != null && b.length() == 2 && b.charAt(1) == ' ' && (Character.isLetterOrDigit(b.charAt(0)) || b.charAt(0) == ')' || b.charAt(0) == '"')) {
                ed.delete(1); ed.commit(". "); now = 0;
            } else ed.commit(" ");
        }
        ed.end();
        lastSpace = now; handShift = false; mine = true; look();
        if (sentences && had) { if (shift != LOCK) shift = OFF; } else autoShift();        // after a word there is no full stop
    }

    void enter() {
        if (ed == null) return;
        offer = null; close(false, ""); ed.enter(); handShift = false; look(); autoShift();
    }

    /** One step back. Returns false when it undid an autocorrection, so a held key doesn't run on. */
    boolean backspace() {
        if (ed == null) return false;
        offer = null;
        if (raw) { ed.deleteKey(); return true; }
        if (word.length() == 0 && ed.selected()) { word.setLength(0); forget(); ed.commit(""); look(); autoShift(); return true; }
        if (undoTyped != null) {
            String typed = undoTyped, shown = undoShown; forget();
            if (shown.equals(ed.before(shown.length()))) {
                leave.add(typed.toLowerCase(Locale.ROOT));
                ed.begin(); ed.delete(shown.length()); take(typed); ed.compose(typed); ed.end();
                shift = shift == LOCK ? LOCK : OFF; look();
                return false;
            }
        }
        forget();
        if (word.length() > 0) {
            word.setLength(word.length() - 1);
            if (word.length() > 0) ed.compose(word.toString()); else ed.commit("");
        } else {
            String b = ed.before(32);
            if (b == null || b.isEmpty()) ed.deleteKey();
            else ed.delete(lastCharacter(b));
            mine = true;
        }
        handShift = false; look(); autoShift();
        return true;
    }

    /** Deletes the word before the cursor, for a backspace held down. */
    void backspaceWord() {
        if (ed == null || raw) { if (ed != null) ed.deleteKey(); return; }
        if (word.length() > 0) { ed.commit(""); word.setLength(0); }
        else {
            String b = ed.before(64);
            if (b == null || b.isEmpty()) return;
            int i = b.length();
            while (i > 0 && Character.isWhitespace(b.charAt(i - 1))) i--;
            if (i > 0 && !Character.isLetterOrDigit(b.charAt(i - 1))) i = b.length() - lastCharacter(b);
            else while (i > 0 && (Character.isLetterOrDigit(b.charAt(i - 1)) || b.charAt(i - 1) == '\'')) i--;
            ed.delete(b.length() - i);
        }
        forget(); look(); autoShift();
    }

    /** After deleting, picks up the word the cursor now touches so it can be corrected again. */
    void settle() {
        if (ed == null || raw || !suggest || word.length() > 0 || ed.selected()) return;
        String a = ed.after(1), b = ed.before(40);
        if (b == null || a != null && !a.isEmpty() && Character.isLetterOrDigit(a.charAt(0))) return;
        int i = b.length();
        while (i > 0 && (Character.isLetter(b.charAt(i - 1)) || b.charAt(i - 1) == '\'')) i--;
        while (i < b.length() && b.charAt(i) == '\'') i++;
        if (i == b.length() || i == 0 && b.length() >= 40) return;
        if (i > 0 && "@/_.0123456789".indexOf(b.charAt(i - 1)) >= 0) return;
        String w = b.substring(i);
        if (ed.resume(w.length())) { take(w); look(); }
    }

    void shiftKey(boolean twice) {
        shift = twice ? LOCK : shift == OFF ? ONCE : OFF;
        handShift = true; look();
    }

    void slide(int by) {
        if (ed == null) return;
        if (word.length() > 0) { ed.finish(); word.setLength(0); }
        forget(); offer = null; ed.move(by); look();
    }

    /** Emoji, and anything else typed as it is. */
    void insert(String s) {
        if (ed == null) return;
        offer = null; ed.begin(); close(false, ""); forget(); ed.commit(s); ed.end(); look(); autoShift();
    }

    /** Finishes the word before something outside the keyboard changes the text, such as paste. */
    void release() { if (ed != null && word.length() > 0) ed.finish(); word.setLength(0); forget(); offer = null; look(); }

    // ---- the suggestion bar

    void pick(int i) {
        if (ed == null || i >= bar.size()) return;
        fresh();
        if (i >= bar.size() || bar.get(i).isEmpty()) return;
        String s = bar.get(i); boolean isNew = i == 0 && quoted;
        if (touched != null) {
            ed.replace(left, right, s); forget(); mine = true;
            look(); offer = isNew && mayKeep ? s : null; autoShift(); return;
        }
        ed.begin(); ed.commit(s + " "); ed.end();
        word.setLength(0); forget(); spaced = true;
        look(); offer = isNew && mayKeep ? s : null; autoShift();
    }

    /** The only place a word is ever saved, and only when the person taps to save it. */
    void keep() { if (offer != null) keeper.keep(offer); offer = null; }

    boolean typing() { return word.length() > 0; }

    // ---- inside

    /** Ends the word, fixing it if allowed. Returns true if it also typed 'then'. */
    private boolean close(boolean mayFix, String then) {
        boolean did = false;
        if (mayFix) fresh();
        String typed = word.toString(), to = fix;
        forget();
        if (typed.length() > 0) {
            if (mayFix && fixing && to != null) {
                ed.commit(to + then); did = true;
                undoTyped = typed; undoShown = to + then;
            } else ed.finish();
        }
        word.setLength(0);
        return did;
    }

    private void forget() { undoTyped = undoShown = null; spaced = false; touched = null; }

    private void take(String w) {
        word.setLength(0);
        for (int i = 0; i < w.length() && i < 48; i++) {
            float[] p = Words.place(Character.toLowerCase(w.charAt(i)));
            xs[i] = p == null ? -9 : p[0]; ys[i] = p == null ? -9 : p[1];
            word.append(w.charAt(i));
        }
    }

    private void autoShift() {
        if (shift == LOCK || word.length() > 0) return;
        shift = capitals && wantCapitals && ed != null && ed.wantsCapital() ? ONCE : OFF;
    }

    static int lastCharacter(String s) {
        BreakIterator it = BreakIterator.getCharacterInstance();
        it.setText(s);
        int end = it.last(), from = it.previous();
        return from == BreakIterator.DONE ? s.length() : end - from;
    }

    /** What the search needs, copied so typing can go on meanwhile. */
    private static final class Ask { String w; float[] xs, ys; boolean may, lock; Words words, own; }
    private static final class Answer { final List<String> bar = new ArrayList<String>(); boolean fixing, quoted; String fix; }

    /** Refreshes the bar for the current word. The search runs away from the screen, so a key never waits for it. */
    private void look() {
        final int now = ++turn; waiting = false;
        if (!suggest || word.length() == 0 && touched == null) { show(new Answer()); return; }
        final Ask q = ask();
        if (worker == null) { show(answer(q)); return; }
        waiting = true;
        final Answer[] got = new Answer[1];
        worker.run(new Runnable() { @Override public void run() { if (turn == now) got[0] = answer(q); } },
                new Runnable() { @Override public void run() { if (turn == now && waiting && got[0] != null) { waiting = false; show(got[0]); } } });
    }

    /** Makes sure the bar belongs to the current word, before acting on it. */
    void fresh() { if (waiting) { turn++; waiting = false; show(answer(ask())); } }

    private void show(Answer a) { bar.clear(); bar.addAll(a.bar); fixing = a.fixing; quoted = a.quoted; fix = a.fix;
        if (touched == null) return;
        fixing = false;
        if (bar.size() == 3 && (quoted ? bar.get(1) + bar.get(2) : bar.get(0) + bar.get(2)).isEmpty()) bar.clear();         // nothing to offer
    }

    private Ask ask() {
        Ask q = new Ask();
        if (touched != null) {
            q.w = touched; q.xs = new float[touched.length()]; q.ys = new float[touched.length()];
            for (int i = 0; i < touched.length(); i++) { float[] p = Words.place(Character.toLowerCase(touched.charAt(i))); q.xs[i] = p == null ? -9 : p[0]; q.ys[i] = p == null ? -9 : p[1]; }
        } else { int n = word.length(); q.w = word.toString(); q.xs = java.util.Arrays.copyOf(xs, n); q.ys = java.util.Arrays.copyOf(ys, n); }
        q.words = words; q.own = own; q.lock = shift == LOCK;
        q.may = correct && wantCorrect && !leave.contains(q.w.toLowerCase(Locale.ROOT));
        return q;
    }

    private static Answer answer(Ask q) {
        Answer a = new Answer();
        String w = q.w, low = w.toLowerCase(Locale.ROOT);
        boolean mine = q.own.has(low), known = mine || q.words.has(low);
        List<Words.Hit> hits = q.own.near(w, q.xs, q.ys, 4);
        hits.addAll(q.words.near(w, q.xs, q.ys, 6));
        Collections.sort(hits, new java.util.Comparator<Words.Hit>() {
            @Override public int compare(Words.Hit x, Words.Hit y) { return Float.compare(y.score, x.score); }
        });
        List<String> others = new ArrayList<String>();
        String self = likeTyped(mine ? q.own.shown(low) : known ? q.words.shown(low) : w, w);
        Words.Hit top = null;
        for (Words.Hit h : hits) {
            String s = likeTyped(h.word, w);
            if (s.equalsIgnoreCase(w) || others.contains(s)) continue;
            if (top == null && h.whole) top = h;
            others.add(s);
        }
        boolean letters = true, shout = w.length() > 1;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            letters &= Character.isLetter(c) || c == '\'';
            shout &= Character.isUpperCase(c);
            if (i > 0 && Character.isUpperCase(c) && !Character.isUpperCase(w.charAt(0))) letters = false;      // camelCase, iOS
        }
        boolean may = q.may && letters && (!shout || q.lock);
        if (known) {
            // "i" and "monday" gain their capitals. "pm" and "usa" don't by themselves: PM and USA are only offered.
            a.fix = self; a.fixing = may && !self.equals(w) && (w.length() == 1 || !self.equals(self.toUpperCase(Locale.ROOT)));
            a.bar.add(others.size() > 0 ? others.get(0) : ""); a.bar.add(self); a.bar.add(others.size() > 1 ? others.get(1) : "");
        } else {
            a.quoted = true; a.bar.add(w);
            if (may && w.length() > 1 && top != null && top.score > sure(w.length())) {
                a.fix = likeTyped(top.word, w); a.fixing = true;
                others.remove(a.fix); others.add(0, a.fix);
            }
            for (int i = 0; i < 2; i++) a.bar.add(i < others.size() ? others.get(i) : "");
        }
        return a;
    }

    /** Short words need a much clearer match, because names, slang and other languages look like typos of them. */
    private static float sure(int length) { return length < 5 ? 2.9f : Math.max(-1.4f, 1.7f - .6f * (length - 5)); }

    private static String likeTyped(String s, String typed) {
        boolean first = Character.isUpperCase(typed.charAt(0)), all = typed.length() > 1;
        for (int i = 0; i < typed.length(); i++) all &= !Character.isLowerCase(typed.charAt(i));
        return all && first ? s.toUpperCase(Locale.ROOT) : first ? Character.toUpperCase(s.charAt(0)) + s.substring(1) : s;
    }
}
