package io.github.nemesis720.hush;

import java.io.*;
import java.util.*;

/** Types on the real keyboard logic with made-up fingers, into a text box that is just a string. */
public class Tests {
    static class Box implements Editor {
        StringBuilder t = new StringBuilder(); int cur, from = -1, enters;
        boolean caps = true;
        void put(String s) { int a = from >= 0 ? from : cur; t.replace(a, cur, s); cur = a + s.length(); }
        public void begin() {} public void end() {}
        public void commit(String s) { put(s); from = -1; }
        public void compose(String s) { int a = from >= 0 ? from : cur; put(s); from = a; }
        public void finish() { from = -1; }
        public boolean resume(int n) { from = cur - n; return true; }
        public void delete(int n) { check(from < 0, "delete while composing"); n = Math.min(n, cur); t.delete(cur - n, cur); cur -= n; }
        public void replace(int b, int a, String s) { from = -1; t.replace(cur - b, cur + a, s); cur += s.length() - b; }
        public void deleteKey() { if (cur > 0) t.deleteCharAt(--cur); }
        public String before(int n) { return t.substring(Math.max(0, cur - n), cur); }
        public String after(int n) { return t.substring(cur, Math.min(t.length(), cur + n)); }
        public boolean selected() { return false; }
        public boolean wantsCapital() { String b = t.substring(0, cur); return caps && (b.isEmpty() || b.matches("(?s).*([.!?] +|\\n)")); }
        public void move(int by) { cur = Math.max(0, Math.min(t.length(), cur + by)); }
        public void enter() { commit("\n"); enters++; }
    }
    static class Phone implements Board.Host {
        long now = 10000; TreeMap<Long, List<Runnable>> due = new TreeMap<Long, List<Runnable>>(); int switched;
        public void redraw() {} public void resize() {} public void edit(int w) {} public void settings() {} public void switcher() { switched++; }
        public long now() { return now; }
        public void frame(Runnable r) { later(r, 16); }
        /** The search takes a while here too, so keys often arrive before its answer. */
        public void think(Runnable away, Runnable then) { later(() -> { away.run(); later(then, slow / 2); }, slow / 2); }
        int slow = 30;
        public void later(Runnable r, long ms) { due.computeIfAbsent(now + ms, k -> new ArrayList<>()).add(r); }
        public void cancel(Runnable r) { for (List<Runnable> l : due.values()) l.remove(r); }
        void wait(int ms) { long end = now + ms; while (!due.isEmpty() && due.firstKey() <= end) { now = due.firstKey(); for (Runnable r : due.pollFirstEntry().getValue()) r.run(); } now = end; }
    }

    static Words words = new Words(); static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static void same(Object want, Object got) { check(want.equals(got), "wanted [" + want + "] but got [" + got + "]"); }

    Box box = new Box(); Phone phone = new Phone(); List<String> kept = new ArrayList<>();
    Typist ty = new Typist(w -> { kept.add(w); add(w); }); Board b = new Board(ty, phone);
    void add(String w) { ty.own.add(w, 50, false); }
    Tests() { ty.words = words; b.size(1080, 2.75f, false); ty.start(box, true, true, true, true, false); b.open(Pages.LETTERS); }

    @SuppressWarnings("unchecked") List<Key> keys() { try { java.lang.reflect.Field f = Board.class.getDeclaredField("keys"); f.setAccessible(true); return (List<Key>) f.get(b); } catch (Exception e) { throw new RuntimeException(e); } }
    Key find(int kind, String label) { for (Key k : keys()) if (k.kind == kind && (label == null || k.label.equals(label))) return k; return null; }
    void tap(Key k, float dx) { b.down(1, k.midX() + dx, k.midY()); phone.wait(60); b.up(1, k.midX() + dx, k.midY()); told(); phone.wait(90); }
    void told() { b.moved(box.cur, box.cur, box.from >= 0 ? box.cur : -1); }
    void place(int at) { box.finish(); box.cur = at; told(); phone.wait(600); }
    void hold(Key k, int ms) { b.down(1, k.midX(), k.midY()); phone.wait(ms); b.up(1, k.midX(), k.midY()); told(); phone.wait(90); }
    Tests type(String s) {
        for (char c : s.toCharArray()) {
            if (c == ' ') { phone.wait(800); tap(find(Key.SPACE, null), 0); continue; }
            if (c == '<') { tap(find(Key.BACK, null), 0); continue; }
            Key k = find(Key.TEXT, "" + c);
            if (k == null) { tap(find(Key.PAGE, b.page == Pages.LETTERS ? "?123" : "ABC"), 0); k = find(Key.TEXT, "" + c); }
            tap(k, 0);
        }
        return this;
    }
    String text() { return box.t.toString(); }
    static void is(String want, String typed) { same(want, new Tests().type(typed).text()); }

    public static void main(String[] a) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream("data/words.txt"), "UTF-8"));
        for (String s; (s = r.readLine()) != null; ) words.line(s);

        // Capitals, fixes and punctuation
        is("The world is because I'm here. Yes", "teh wprld is becuase im here. yes");
        is("I don't think i", "i dont think i");
        is("Tomorrow definitely receive ", "tommorow definately recieve ");
        is("Monday in India ", "monday in india ");
        is("Meet me at 5 pm ", "meet me at 5 pm ");
        for (String w : "yaar kya nahi hai bhai acha btw idk ur lol pls sakir hua".split(" ")) is(Character.toUpperCase(w.charAt(0)) + w.substring(1) + " ", w + " ");
        for (String w : "fuck its ill were well hell shell cant".split(" ")) if (!w.equals("cant")) is("A " + w + " ", "a " + w + " ");
        is("I can't won't ", "i cant wont ");

        // Undo: the first backspace brings back what was typed, and it then stays
        Tests t = new Tests().type("teh "); same("The ", t.text()); t.type("<"); same("Teh", t.text()); t.type(" "); same("Teh ", t.text());
        t.type("teh "); same("Teh teh ", t.text());

        // Two spaces make a full stop, but only quickly
        t = new Tests().type("hello"); Key sp = t.find(Key.SPACE, null); t.tap(sp, 0); t.tap(sp, 0); same("Hello. ", t.text()); check(t.ty.shift == Typist.ONCE, "capital after stop");
        is("Hello  ", "hello  ");

        // Suggestions
        t = new Tests().type("keyb"); int i = t.ty.bar.indexOf("Keyboard"); check(i >= 0, "keyboard offered: " + t.ty.bar);
        t.b.down(1, 360 * i + 100, 40); t.b.up(1, 360 * i + 100, 40); t.told(); same("Keyboard ", t.text()); t.type("."); same("Keyboard.", t.text());
        for (String w : words("fuc shi cun")) { t = new Tests().type(w); t.phone.wait(100); for (String s : t.ty.bar) check(!s.toLowerCase().matches("(fuck|shit|cunt).*"), "rude suggestion " + s); }

        // Nothing is saved unless the person taps the word and then taps Save
        t = new Tests().type("hello blorptastic ok "); same(0, t.kept.size()); check(!t.ty.own.has("blorptastic"), "learned by itself");
        t = new Tests().type("a paperfin"); check(t.ty.quoted, "unknown word"); t.b.down(1, 50, 40); t.b.up(1, 50, 40); same("paperfin", t.ty.offer); same(0, t.kept.size());
        t.b.down(1, 200, 40); t.b.up(1, 200, 40); same(Arrays.asList("paperfin"), t.kept); same("A paperfin ", t.text());
        t.type("paperfon "); same("A paperfin paperfin ", t.text());

        // A tap just over the border counts as a small slip
        t = new Tests(); t.type("t"); Key g = t.find(Key.TEXT, "g"); t.tap(g, 45); t.type("e "); same("The ", t.text());

        // Passwords and code: exactly what was tapped, never held as a word
        t = new Tests(); t.ty.start(t.box, false, false, false, false, false); t.type("teh  im"); same("teh  im", t.text()); check(!t.ty.typing() && t.ty.bar.isEmpty(), "held a password");

        // Deleting: whole emoji, held key, and carrying on with a word
        t = new Tests(); t.ty.insert("😵‍💫"); t.ty.insert("🇮🇳"); t.ty.insert("👍🏽"); t.type("<<"); same("😵‍💫", t.text()); t.type("<"); same("", t.text());
        t = new Tests().type("one two three four five six seven eight nine ten eleven "); t.hold(t.find(Key.BACK, null), 3500); check(t.text().length() < 12, "held delete left " + t.text());
        t = new Tests().type("i love keybord. <<"); same("I love keyboard", t.text()); check(t.ty.typing(), "picked the word up again"); t.type("s "); same("I love keyboards ", t.text());

        // The cursor
        t = new Tests().type("hello wor"); sp = t.find(Key.SPACE, null); t.b.down(1, sp.midX(), sp.midY()); t.b.move(1, sp.midX() - 60, sp.midY()); t.b.move(1, sp.midX() - 60 - 3 * 27.6f, sp.midY()); t.b.up(1, 0, sp.midY()); t.told();
        same(6, t.box.cur); t.type("big "); same("Hello big wor", t.text());
        t = new Tests().type("hello wor"); t.box.cur = 0; t.ty.moved(0, 0, 9); t.box.from = -1; t.type("x"); same("XHello wor", t.text());
        t = new Tests().type("hel"); t.ty.moved(1, 1, -1); t.ty.moved(3, 3, -1); t = new Tests().type("hel"); t.ty.moved(2, 2, -1); t.type("lo "); same("Hello ", t.text());      // late news

        // Held keys, fast typing with two thumbs, caps lock, symbols
        t = new Tests().type("a"); t.hold(t.find(Key.TEXT, "q"), 500); same("A1", t.text());
        t = new Tests(); Key h = t.find(Key.TEXT, "h"), o = t.find(Key.TEXT, "i"); t.b.down(1, h.midX(), h.midY()); t.b.down(2, o.midX(), o.midY()); t.b.up(1, h.midX(), h.midY()); t.b.up(2, o.midX(), o.midY()); same("Hi", t.text());
        t = new Tests().type("a "); Key s = t.find(Key.SHIFT, null); t.tap(s, 0); t.tap(s, 0); same(Typist.LOCK, t.ty.shift); t.type("teh"); same("A TEH", t.text()); t.type(" "); same("A THE ", t.text()); t.tap(s, 0); same(Typist.OFF, t.ty.shift);
        t = new Tests().type("it costs 5"); check(t.b.page == Pages.SYMBOLS, "symbols"); t.type(" "); check(t.b.page == Pages.LETTERS, "back to letters");
        t = new Tests(); t.hold(t.find(Key.SPACE, null), 800); same(1, t.phone.switched); same("", t.text());

        // A lifted finger that was cancelled types nothing
        t = new Tests(); h = t.find(Key.TEXT, "h"); t.b.down(1, h.midX(), h.midY()); t.b.lift(); t.phone.wait(1000); same("", t.text());

        // Every page: keys inside the board, none overlapping, every spot answers
        for (float w : new float[] {720, 1080, 1440, 2400}) for (int p = 0; p < 6; p++) for (int n = 0; n < 2; n++) {
            t = new Tests(); t.b.numberRow = n == 1; t.b.size(w, w > 2000 ? 2.75f : w / 392, w > 2000); t.b.open(p);
            List<Key> ks = t.keys();
            for (Key x : ks) { check(x.l >= 0 && x.r <= w + 1 && x.t >= t.b.barHeight() - 1 && x.b <= t.b.height(), "outside"); check(x.r - x.l > 30, "tiny");
                for (Key y : ks) check(x == y || x.r <= y.l + 1 || y.r <= x.l + 1 || x.b <= y.t + 1 || y.b <= x.t + 1, "overlap " + x.label + y.label); }
        }
        // Every size fits, and landscape leaves room for the text
        for (float z : new float[] {1, 1.13f, 1.3f, 1.48f}) { t = new Tests(); t.b.scale = z; t.b.numberRow = true; t.b.size(720, 1.775f, false); t.b.open(Pages.LETTERS); check(t.b.height() < 1600 * .5f, "too tall " + t.b.height());
            t.type("the quick brown fox "); same("The quick brown fox ", t.text()); t.b.size(1600, 1.775f, true); check(t.b.height() < 720 * .72f, "too tall sideways " + t.b.height()); }
        // Taps that land low on a key, or drift a little before lifting, still type that key
        t = new Tests(); for (char c : "hello".toCharArray()) { Key x = t.find(Key.TEXT, "" + c); t.b.down(1, x.midX(), x.b + 4); t.b.move(1, x.r + 30, x.b); t.b.up(1, x.r + 30, x.b); t.told(); } same("Hello", t.text());
        // The number pads are in the usual order
        for (int p : new int[] {Pages.NUMBER, Pages.PHONE, Pages.PIN}) { t = new Tests(); t.b.open(p); Key was = null; for (int d = 1; d <= 9; d++) { Key x = t.find(Key.TEXT, "" + d); check(was == null || (d % 3 == 1 ? x.t > was.t : x.t == was.t && x.l > was.l), "pad order"); was = x; }
            float area = 0; for (Key x : t.keys()) area += (x.r - x.l) * (x.b - x.t); same(16, t.keys().size()); check(area > (1080 - 12) * (t.b.height() - t.b.barHeight() - 14) * .99f, "gap in the pad"); }
        // Floating letters can be switched off
        for (boolean on : new boolean[] {true, false}) { t = new Tests(); t.b.previews = on; Key x = t.find(Key.TEXT, "g"); t.b.down(1, x.midX(), x.midY()); final int[] n = {0};
            t.b.draw(new Pen() { public void box(float l, float tt, float r2, float b2, float o, int c) {} public void text(String z, float p1, float p2, float p3, int c, boolean s2) { if (z.equalsIgnoreCase("g")) n[0]++; } public float width(String z, float p1, boolean s2) { return 1; } public void icon(String p1, float x1, float y1, float s1, int c, boolean f1) {} public void clip(float l, float tt, float r2, float b2) {} public void unclip() {} });
            same(on ? 3 : 2, n[0]); }
        Set<String> digits = new HashSet<>(); t = new Tests(); t.b.digits = "8301725946"; t.b.open(Pages.PIN); for (Key k : t.keys()) if (k.kind == Key.TEXT && Character.isDigit(k.label.charAt(0))) digits.add(k.label); same(10, digits.size());

        // Fast typing never waits for a search, and still gets the right fix
        for (int slow : new int[] {10, 300, 5000}) { t = new Tests(); t.phone.slow = slow; t.type("teh wprld is becuase im here "); same("The world is because I'm here ", t.text()); }
        t = new Tests(); t.phone.slow = 5000; t.type("secre"); t.ty.stop(); t.phone.wait(9000); check(t.ty.bar.isEmpty(), "an answer came after the box closed");
        // Capitals agree with the app's own rule although it is rarely asked, and typing seldom stops to ask it anything
        final int[] asked = {0};
        t = new Tests(); t.box = new Box() { public boolean wantsCapital() { asked[0]++; return super.wantsCapital(); } public String before(int n) { asked[0]++; return super.before(n); } public boolean selected() { asked[0]++; return super.selected(); } };
        t.ty.sentences = true; t.ty.start(t.box, true, true, true, true, false); asked[0] = 0;
        for (char c : "so this is a test, with stops. and (brackets) too! yes? ok now ".toCharArray()) { t.type("" + c); if (!t.ty.typing()) same(t.box.t.toString().matches("(?s).*[.!?] +") ? Typist.ONCE : Typist.OFF, t.ty.shift); }
        check(asked[0] < 20, "asked the app " + asked[0] + " times");
        t.box.commit("x. "); t.told(); same(Typist.ONCE, t.ty.shift);                       // a change the app made itself
        // The packed list says the same as the text it was made from
        ByteArrayOutputStream o1 = new ByteArrayOutputStream(); words.write(o1); Words back = Words.read(new ByteArrayInputStream(o1.toByteArray()));
        for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("data/words.txt"))) { String w = l.substring(l.charAt(2) == '-' ? 3 : 2); check(back.has(w), "lost " + w); same(w, back.shown(w.toLowerCase())); }
        // Fades end by themselves, and the still picture never depends on touches
        t = new Tests().type("hello "); t.phone.wait(3000); check(t.phone.due.values().stream().allMatch(List::isEmpty), "still busy when nothing happens");
        String l0 = t.b.look(); Key kk = t.find(Key.TEXT, "k"); t.b.down(1, kk.midX(), kk.midY()); same(l0, t.b.look()); t.b.up(1, kk.midX(), kk.midY());

        // Putting the cursor in a finished word offers others for it, in our own bar
        t = new Tests().type("i feel that its good"); t.type(" "); t.place(13); check(t.ty.peeking(), "no offer"); int at = t.ty.bar.indexOf("it's"); check(at >= 0, "it's offered: " + t.ty.bar);
        t.b.down(1, 300 * at + 60, 40); t.b.up(1, 300 * at + 60, 40); t.told(); same("I feel that it's good ", t.text()); same(16, t.box.cur); check(!t.ty.peeking(), "still offering");
        t = new Tests().type("i feel that its good "); t.place(13); t.type("x"); same("I feel that ixts good ", t.text());                                    // typing goes in as usual
        t = new Tests().type("i feel that its good "); t.place(15); t.type(" "); same("I feel that its  good ", t.text());                                    // space changes nothing
        t = new Tests().type("i feel that its good "); t.place(13); t.b.down(1, 1050, 40); t.b.up(1, 1050, 40); check(!t.ty.peeking(), "closed"); same("I feel that its good ", t.text());
        t = new Tests().type("hello "); t.phone.wait(500); check(!t.ty.peeking(), "offered after our own space");
        t = new Tests(); t.ty.start(t.box, false, false, false, false, false); t.type("secret"); t.place(3); check(!t.ty.peeking(), "looked at a password");

        // Random mashing never breaks it, and the text always matches what the keyboard believes
        Random q = new Random(7);
        for (int run = 0; run < 60; run++) {
            t = new Tests();
            for (int k = 0; k < 250; k++) {
                float x = q.nextFloat() * 1080, y = q.nextFloat() * t.b.height(); int id = q.nextInt(2);
                t.b.down(id, x, y); t.phone.wait(q.nextInt(12) == 0 ? 700 : 40); if (q.nextInt(5) == 0) t.b.move(id, x + q.nextInt(300) - 150, y); t.b.up(id, x, y); t.told();
                if (q.nextInt(30) == 0) { t.box.finish(); t.box.cur = q.nextInt(t.box.t.length() + 1); t.b.moved(t.box.cur, t.box.cur, -1); }
            }
        }
        System.out.println(checks + " checks passed");
    }
    static String[] words(String s) { return s.split(" "); }
}
