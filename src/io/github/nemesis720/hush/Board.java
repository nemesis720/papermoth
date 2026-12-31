package io.github.nemesis720.hush;

import java.util.ArrayList;
import java.util.List;

/** The keyboard itself: what is shown, where fingers are, and what each tap does. No Android code. */
final class Board {
    static final int ALL = 0, CUT = 1, COPY = 2, PASTE = 3;

    interface Host {
        void redraw(); void resize();
        void later(Runnable r, long ms); void cancel(Runnable r);
        void frame(Runnable r);                         // just before the next frame is drawn
        void think(Runnable away, Runnable then);
        void edit(int what); void settings(); void switcher();
        long now();
    }

    private static final class Finger {
        int id; Key key; float x, y, x0, y0; long at;
        int slot = -1;                              // on the top bar
        String[] choices; int choice; float cl, cw; // the held-down menu
        boolean sliding, scrolling, face, deleted; int steps;
        Runnable timer;
    }

    final Typist typist;
    private final Host host;
    Theme theme = Theme.ALL[0];
    // Chosen in settings
    boolean numberRow, previews = true;
    float scale = 1;
    // Set for each text box
    int box; boolean secret; String enterIcon = Icons.ENTER, enterText, money = "$", digits = "1234567890";
    int page, home;

    private float width, dp = 1, row, side, big = 1;
    private List<Key> keys = new ArrayList<Key>();
    private final List<Finger> fingers = new ArrayList<Finger>();
    private long lastShift;
    private boolean symbolTyped;

    // Emoji
    private final List<String> groupNames = new ArrayList<String>();
    private final List<List<String>> groups = new ArrayList<List<String>>();
    private final List<String> recent = new ArrayList<String>();      // this session only, never saved
    private final List<Object> lines = new ArrayList<Object>();       // a heading, or a String[] of emoji
    private final List<Integer> starts = new ArrayList<Integer>();
    private int columns = 8; private float scroll, speed;

    // Movement
    private static final int FADE = 110, LINGER = 60, REST = 900;
    private static final class Fade { Key key; long from; boolean letter; }
    private final List<Fade> fades = new ArrayList<Fade>();
    private long lastKey = -REST, coasted;
    private String shape = "";
    private final Runnable paint = new Runnable() { @Override public void run() { host.redraw(); } };
    private final Runnable fading = new Runnable() { @Override public void run() {
        for (int i = fades.size() - 1; i >= 0; i--) if (host.now() - fades.get(i).from >= FADE) fades.remove(i);
        host.redraw();
        if (!fades.isEmpty()) host.frame(this);
    } };

    Board(Typist typist, final Host host) {
        this.typist = typist; this.host = host;
        typist.worker = new Typist.Worker() { @Override public void run(Runnable away, final Runnable then) {
            host.think(away, new Runnable() { @Override public void run() { then.run(); host.redraw(); } });
        } };
    }

    // ---- setting up

    /** A text box asks for the keyboard again after every message in some chats, so stay on the emoji if they were open. */
    void reopen(int home) { if (this.home == home) { layout(); fit(); } else open(home); }

    /** Asks for a new size only when it really changed. Doing it for every text box makes the whole app underneath jump. */
    private void fit() {
        String now = (home == Pages.LETTERS && numberRow) + " " + scale;
        if (now.equals(shape) && width > 0) host.redraw(); else { shape = now; host.resize(); }
    }

    void open(int home) {
        lift(); this.home = page = home; symbolTyped = false; layout(); fit();
    }

    void size(float width, float dp, boolean wide) {
        this.width = width; this.dp = dp; big = wide ? Math.min(scale, 1.13f) : scale; row = (wide ? 42 : 54) * dp * big; side = (wide ? 24 : 2) * dp; layout();
    }

    float barHeight() { return 46 * dp; }
    float height() { return barHeight() + Pages.height(home, numberRow, row) + 5 * dp; }

    private void layout() {
        fades.clear();
        if (width == 0) return;
        float full = Pages.height(home, numberRow, row), rows = page == Pages.LETTERS && numberRow ? 4.82f : 4;
        if (page == Pages.FACES) { faces(); keys = new ArrayList<Key>(); faceKeys(); return; }
        keys = Pages.build(page, box, numberRow, money, digits, width, barHeight(), full / rows, side);
    }

    private void show(int p) { page = p; symbolTyped = false; layout(); host.redraw(); }

    /** News of the cursor. When it settles in a word, the bar offers others for it. */
    void moved(int start, int end, int composeEnd) {
        typist.moved(start, end, composeEnd);
        host.cancel(peek);
        if (typist.wandered && page != Pages.FACES) host.later(peek, 200);
        host.redraw();
    }
    private final Runnable peek = new Runnable() { @Override public void run() { typist.peek(); host.redraw(); } };

    // ---- fingers

    private Finger finger(int id) { for (Finger f : fingers) if (f.id == id) return f; return null; }

    /** Forgets every finger without typing anything. */
    void lift() { for (Finger f : fingers) stop(f); fingers.clear(); fades.clear(); host.cancel(coast); host.cancel(fading); host.cancel(peek); host.redraw(); }

    private void stop(Finger f) { if (f.timer != null) host.cancel(f.timer); f.timer = null; }

    /** Fingertips land a little lower than people aim, so keys are matched slightly above the touch. */
    private float aim(float y) { return Math.max(barHeight(), y - row * .06f); }

    private Key hit(float x, float y) {
        y = aim(y);
        Key best = null; float d = Float.MAX_VALUE;
        for (Key k : keys) { float e = k.distance(x, y); if (e < d) { d = e; best = k; } }
        return best;
    }

    void down(int id, float x, float y) {
        // Fast typing: the next key lands before the last finger lifts, so finish the last one first.
        for (Finger o : new ArrayList<Finger>(fingers)) if (o.key != null && !o.sliding) { if (o.key.kind == Key.TEXT || o.key.kind == Key.SPACE) release(o); else stop(o); }
        final Finger f = new Finger(); f.id = id; f.x = f.x0 = x; f.y = f.y0 = y; f.at = host.now();
        fingers.add(f);
        host.cancel(coast);
        if (y < barHeight()) { typist.fresh(); f.slot = slot(x); host.redraw(); return; }
        if (page == Pages.FACES && y < faceBottom()) { f.face = true; host.redraw(); return; }
        f.key = hit(x, y);
        if (f.key == null) return;
        press(f);
        host.redraw();
    }

    private void press(final Finger f) {
        stop(f);
        switch (f.key.kind) {
            case Key.SHIFT:
                boolean twice = host.now() - lastShift < 320 && typist.shift != Typist.LOCK;
                lastShift = twice ? 0 : host.now();
                typist.shiftKey(twice);
                break;
            case Key.BACK:
                f.deleted = true;
                if (!typist.backspace()) break;
                f.timer = new Runnable() { @Override public void run() {
                    f.steps++;
                    typed();
                    if (f.steps < 18) typist.backspace(); else typist.backspaceWord();
                    host.redraw(); host.later(this, f.steps < 18 ? 55 : 170);
                } };
                host.later(f.timer, 380);
                break;
            case Key.TEXT:
                if (f.key.more.length == 0) break;
                f.timer = new Runnable() { @Override public void run() { menu(f); } };
                host.later(f.timer, 330);
                break;
            case Key.SPACE:
                f.timer = new Runnable() { @Override public void run() { fingers.remove(f); host.redraw(); host.switcher(); } };
                host.later(f.timer, 650);
                break;
            default:
        }
    }

    private void menu(Finger f) {
        f.choices = f.key.more; f.cw = Math.min(42 * dp, (width - 8 * dp) / f.choices.length);
        for (String s : f.choices) if (s.length() > 2) f.cw = Math.max(f.cw, 56 * dp);
        float total = f.cw * f.choices.length;
        f.cl = Math.max(4 * dp, Math.min(width - 4 * dp - total, f.key.midX() - f.cw / 2));
        f.choice = choice(f, f.x);
        host.redraw();
    }

    private int choice(Finger f, float x) { return Math.max(0, Math.min(f.choices.length - 1, (int) Math.floor((x - f.cl) / f.cw))); }

    void move(int id, float x, float y) {
        Finger f = finger(id);
        if (f == null) return;
        float dy = y - f.y; f.x = x; f.y = y;
        if (f.face) {
            if (!f.scrolling && Math.abs(y - f.y0) > 8 * dp) { f.scrolling = true; dy = 0; }
            if (f.scrolling) {
                long now = host.now(); float dt = Math.max(1, now - f.at); f.at = now;
                speed = speed * .6f + .4f * (-dy / dt); scrollBy(-dy); host.redraw();
            }
            return;
        }
        if (f.key == null) return;
        if (f.choices != null) { int c = choice(f, x); if (c != f.choice) { f.choice = c; host.redraw(); } return; }
        if (f.key.kind == Key.SPACE) {
            if (!f.sliding && Math.abs(x - f.x0) > 18 * dp) { f.sliding = true; stop(f); f.x0 = x; }
            if (f.sliding) {
                int n = (int) ((x - f.x0) / (10 * dp));
                if (n != 0) { f.x0 += n * 10 * dp; typist.slide(n); host.redraw(); }
            }
        } else if (f.key.kind == Key.TEXT && f.key.distance(x, y) > 196 * dp * dp) {
            Key k = hit(x, y);
            if (k != f.key && k.kind == Key.TEXT) { f.key = k; f.x0 = x; f.y0 = y; press(f); host.redraw(); }
        }
    }

    void up(int id, float x, float y) {
        Finger f = finger(id);
        if (f == null) return;
        f.x = x; f.y = y; release(f);
    }

    private void release(Finger f) {
        stop(f); fingers.remove(f);
        if (f.key != null) {
            Fade g = new Fade(); g.key = f.key; g.from = host.now(); g.letter = f.choices == null && f.key.kind == Key.TEXT;
            fades.add(g); host.cancel(fading); host.frame(fading);
        }
        if (f.slot >= 0) { if (f.y < barHeight() * 1.6f && slot(f.x) == f.slot) tapBar(f.slot); }
        else if (f.face) {
            if (f.scrolling) { if (host.now() - f.at > 60) speed = 0; if (Math.abs(speed) > .1f) { coasted = host.now(); host.frame(coast); } }
            else { String e = faceAt(f.x, f.y); if (e != null) { typist.insert(e); recent.remove(e); recent.add(0, e); if (recent.size() > 24) recent.remove(24); } }
        } else if (f.key != null) tap(f);
        host.redraw();
    }

    /** The editing buttons wait until typing pauses, so the bar doesn't flicker between words. */
    private void typed() { lastKey = host.now(); host.cancel(paint); host.later(paint, REST + 1); }
    private boolean resting() { return host.now() - lastKey > REST; }

    private void tap(Finger f) {
        Key k = f.key;
        if (k.kind == Key.TEXT || k.kind == Key.SPACE || k.kind == Key.BACK) typed();
        switch (k.kind) {
            case Key.TEXT:
                String s = f.choices != null ? f.choices[f.choice] : k.label;
                boolean letter = page == Pages.LETTERS && f.choices == null && k.label.length() == 1 && Words.place(k.label.charAt(0)) != null;
                float top = barHeight() + (numberRow ? row * .82f : 0);
                typist.key(s, letter ? (f.x0 - side) / ((width - 2 * side) / 10) : Float.NaN, letter ? (aim(f.y0) - top) / row * 1.3f : Float.NaN);
                if (page == Pages.SYMBOLS || page == Pages.MORE) { symbolTyped = true; if (s.equals("'") && home == Pages.LETTERS) show(Pages.LETTERS); }
                break;
            case Key.SPACE:
                if (f.sliding) break;
                typist.space(host.now());
                if (symbolTyped && home == Pages.LETTERS && page != Pages.FACES) show(Pages.LETTERS);
                break;
            case Key.BACK: typist.settle(); break;
            case Key.ENTER: typist.enter(); break;
            case Key.PAGE: show(k.page == Pages.LETTERS && page == Pages.FACES ? home : k.page); break;
            case Key.EMOJI: scroll = 0; show(Pages.FACES); break;
            default:
        }
    }

    // ---- the top bar

    /** Which part of the bar x is on. */
    private int slot(float x) {
        if (page == Pages.FACES) return starts.isEmpty() ? 99 : Math.min(starts.size() - 1, (int) (x / (width / starts.size())));
        if (secret) return x > width - 52 * dp ? 9 : 99;
        if (typist.offer != null) return x > width - 52 * dp ? 8 : 0;
        if (typist.peeking() && x > width - 52 * dp) return 8;
        if (typist.bar.size() == 3) return Math.min(2, (int) (x / (words() / 3)));
        return x > width - 52 * dp ? 9 : x < 4 * 52 * dp && resting() ? 4 + (int) (x / (52 * dp)) : 99;
    }

    private float words() { return typist.peeking() ? width - 52 * dp : width; }

    private void tapBar(int s) {
        if (s == 99) return;
        if (page == Pages.FACES) { scroll = 0; scrollBy(starts.get(s) * cell()); return; }
        if (s == 9) { host.settings(); return; }
        if (!secret && typist.offer != null) { if (s == 0) typist.keep(); else typist.offer = null; return; }
        if (!secret && typist.bar.size() == 3) { if (s == 8) typist.unpeek(); else if (s < 3 && !typist.bar.get(s).isEmpty()) typist.pick(s); return; }
        if (s >= 4) { typist.release(); host.edit(s - 4); }
    }

    // ---- emoji

    /** The text of emoji.txt, already without any this phone can't draw. */
    void emoji(List<String> names, List<List<String>> all) { groupNames.clear(); groups.clear(); groupNames.addAll(names); groups.addAll(all); layout(); }

    private float cell() { return (width - 8 * dp) / columns; }
    private float faceBottom() { return height() - 5 * dp - row; }

    private void faces() {
        columns = Math.max(7, (int) (width / (46 * dp)));
        lines.clear(); starts.clear();
        if (!recent.isEmpty()) group("Just now", recent);
        for (int i = 0; i < groups.size(); i++) group(groupNames.get(i), groups.get(i));
        scrollBy(0);
    }

    private void group(String name, List<String> all) {
        starts.add(lines.size()); lines.add(name);
        for (int i = 0; i < all.size(); i += columns) lines.add(all.subList(i, Math.min(all.size(), i + columns)).toArray(new String[0]));
    }

    private void faceKeys() {
        float y = faceBottom();
        Key abc = new Key(Key.PAGE, "ABC"), space = new Key(Key.SPACE, ""), back = new Key(Key.BACK, ""), enter = new Key(Key.ENTER, "");
        abc.page = Pages.LETTERS;
        float[] sizes = {1.5f, 5.5f, 1.5f, 1.5f}; Key[] all = {abc, space, back, enter};
        float x = side, unit = (width - 2 * side) / 10;
        for (int i = 0; i < 4; i++) { Key k = all[i]; k.l = x; x += sizes[i] * unit; k.r = x; k.t = y; k.b = y + row; keys.add(k); }
    }

    private void scrollBy(float d) {
        float max = Math.max(0, lines.size() * cell() - (faceBottom() - barHeight()));
        scroll = Math.max(0, Math.min(max, scroll + d));
    }

    private final Runnable coast = new Runnable() { @Override public void run() {
        long now = host.now(); float dt = Math.min(50, now - coasted), was = scroll; coasted = now;
        scrollBy(speed * dt); speed *= (float) Math.exp(-dt / 325); host.redraw();
        if (Math.abs(speed) > .02f && (scroll != was || dt == 0)) host.frame(this);
    } };

    private String faceAt(float x, float y) {
        int i = (int) ((y - barHeight() + scroll) / cell()), c = (int) ((x - 4 * dp) / cell());
        if (i < 0 || i >= lines.size() || !(lines.get(i) instanceof String[])) return null;
        String[] l = (String[]) lines.get(i);
        return x >= 4 * dp && c < l.length ? l[c] : null;
    }

    // ---- for screen readers

    String nameAt(float x, float y) {
        if (y < 0 || y > height()) return null;
        if (y < barHeight()) {
            int s = slot(x);
            if (page == Pages.FACES) return s == 99 ? null : (String) lines.get(starts.get(s));
            if (s == 9) return "PaperMoth settings";
            if (secret) return "Private box";
            if (typist.offer != null) return s == 0 ? "Save " + typist.offer + " to your words" : "Don't save";
            if (typist.bar.size() == 3) return s == 8 ? "Close suggestions" : typist.bar.get(s);
            return s == 4 ? "Select all" : s == 5 ? "Cut" : s == 6 ? "Copy" : s == 7 ? "Paste" : null;
        }
        if (page == Pages.FACES && y < faceBottom()) return faceAt(x, y);
        Key k = hit(x, y);
        if (k == null) return null;
        String s = k.spoken();
        return k.kind == Key.TEXT && typist.shift != Typist.OFF && Character.isLetter(s.charAt(0)) ? "Capital " + s : s;
    }

    // ---- drawing

    private boolean pressed(Key k) { for (Finger f : fingers) if (f.key == k) return true; return false; }
    private boolean touched(int slot) { for (Finger f : fingers) if (f.slot == slot) return true; return false; }

    void draw(Pen p) {
        if (width == 0) return;
        drawStill(p); drawLive(p);
    }

    /** Everything drawStill depends on. While this stays the same, its picture can be reused. */
    String look() { return width + " " + row + " " + home + " " + page + " " + numberRow + " " + box + " " + money + " " + digits + " " + theme.style + " " + typist.shift + " " + enterText + " " + enterIcon; }

    /** The background and the keys, untouched. */
    void drawStill(Pen p) {
        p.box(0, 0, width, height(), 0, theme.ink);
        for (Key k : keys) drawKey(p, k, 0);
    }

    /** What changes while typing: the bar, touched keys, floating letters and emoji. */
    void drawLive(Pen p) {
        if (width == 0) return;
        drawBar(p);
        if (page == Pages.FACES) drawFaces(p);
        long now = host.now();
        for (Fade g : fades) if (!pressed(g.key)) drawKey(p, g.key, Math.max(0, 1 - (now - g.from) / (float) FADE));
        for (Key k : keys) if (pressed(k)) drawKey(p, k, 1);
        for (Fade g : fades) if (g.letter && now - g.from < LINGER) floating(p, g.key);
        for (Finger f : fingers) if (f.key != null && f.key.kind == Key.TEXT) {
            if (f.choices != null) drawMenu(p, f);
            else floating(p, f.key);
        }
    }

    private void floating(Pen p, Key k) {
        if (!previews || secret || home >= Pages.NUMBER) return;
        float w = Math.max(k.r - k.l, 40 * dp) + 6 * dp, x = Math.max(w / 2 + 2 * dp, Math.min(width - w / 2 - 2 * dp, k.midX())), b = k.t + 2 * dp;
        p.box(x - w / 2, b - 50 * dp, x + w / 2, b, 12 * dp, Theme.mix(theme.panel, theme.text, .16f));
        p.text(cased(k.label), x, b - 25 * dp, 27 * dp, theme.text, false);
    }

    private String cased(String s) { return typist.shift != Typist.OFF && s.length() == 1 ? s.toUpperCase(java.util.Locale.ROOT) : s; }

    /** touch: 1 under a finger, fading to 0 after it lifts. */
    private void drawKey(Pen p, Key k, float touch) {
        float gx = 2 * dp, gy = Math.min(3.5f * dp, row * .08f), x = k.midX(), y = k.midY();
        boolean strong = k.kind == Key.ENTER || k.kind == Key.SHIFT && typist.shift != Typist.OFF;
        int face = strong ? theme.accent : k.kind == Key.TEXT || k.kind == Key.SPACE ? theme.panel : Theme.mix(theme.ink, theme.panel, .5f);
        if (touch > 0) face = Theme.mix(face, strong ? theme.ink : theme.text, .18f * touch);
        int ink = strong ? theme.ink : k.kind == Key.TEXT ? theme.text : theme.soft;
        p.box(k.l + gx, k.t + gy, k.r - gx, k.b - gy, 9 * dp, face);
        float letter = Math.min((14 + 10 * big) * dp, row * .44f), icon = Math.min((12 + 11 * big) * dp, row * .46f);
        switch (k.kind) {
            case Key.TEXT:
                p.text(cased(k.label), x, y, letter, ink, false);
                if (k.hint != null) p.text(k.hint, k.r - 9 * dp, k.t + gy + 9 * dp, 11 * dp, theme.soft, false);
                break;
            case Key.SHIFT: p.icon(typist.shift == Typist.LOCK ? Icons.LOCK_SHIFT : Icons.SHIFT, x, y, icon, ink, typist.shift != Typist.OFF); break;
            case Key.BACK: p.icon(Icons.BACK, x, y, icon, ink, false); break;
            case Key.EMOJI: p.icon(Icons.FACE, x, y, icon, ink, false); break;
            case Key.ENTER:
                if (enterText != null) p.text(enterText, x, y, Math.min(14 * dp, 14 * dp * (k.r - k.l - 10 * dp) / Math.max(1, p.width(enterText, 14 * dp, true))), ink, true);
                else p.icon(enterIcon, x, y, icon, ink, false);
                break;
            case Key.PAGE: p.text(k.label, x, y, 15 * dp, ink, true); break;
            case Key.SPACE: p.box(x - 22 * dp, y + 5 * dp, x + 22 * dp, y + 7 * dp, dp, Theme.mix(theme.panel, theme.soft, .5f)); break;
            default:
        }
    }

    private void drawMenu(Pen p, Finger f) {
        float b = f.key.t + 2 * dp, t = Math.max(0, b - 50 * dp), r = f.cl + f.cw * f.choices.length;
        b = t + 50 * dp;
        p.box(f.cl - 3 * dp, t, r + 3 * dp, b, 12 * dp, Theme.mix(theme.panel, theme.text, .16f));
        for (int i = 0; i < f.choices.length; i++) {
            float l = f.cl + i * f.cw;
            if (i == f.choice) p.box(l + dp, t + 3 * dp, l + f.cw - dp, b - 3 * dp, 9 * dp, theme.accent);
            p.text(cased(f.choices[i]), l + f.cw / 2, (t + b) / 2, (f.choices[i].length() > 2 ? 16 : 22) * dp, i == f.choice ? theme.ink : theme.text, false);
        }
    }

    private void drawBar(Pen p) {
        float h = barHeight(), y = h / 2 + dp;
        if (page == Pages.FACES) {
            float w = width / Math.max(1, starts.size()); int at = 0;
            for (int i = 0; i < starts.size(); i++) if (starts.get(i) * cell() <= scroll + cell() * .5f) at = i;
            for (int i = 0; i < starts.size(); i++) {
                if (i == at) p.box(i * w + 4 * dp, h - 5 * dp, (i + 1) * w - 4 * dp, h - 2.5f * dp, 2 * dp, theme.accent);
                Object first = starts.get(i) + 1 < lines.size() ? lines.get(starts.get(i) + 1) : null;
                if (first instanceof String[]) p.text(((String[]) first)[0], (i + .5f) * w, y - 2 * dp, 19 * dp, theme.text, false);
            }
            return;
        }
        if (!secret && typist.offer != null) {
            if (touched(0)) p.box(4 * dp, 4 * dp, width - 52 * dp, h - 4 * dp, 9 * dp, theme.panel);
            p.text(fit(p, "Save “" + typist.offer + "” to your words", width - 76 * dp), (width - 52 * dp) / 2, y, 16 * dp, theme.accent, true);
            p.icon(Icons.CLOSE, width - 26 * dp, y, 20 * dp, theme.soft, false);
            return;
        }
        if (!secret && typist.bar.size() == 3) {
            float w = words() / 3;
            if (typist.peeking()) p.icon(Icons.CLOSE, width - 26 * dp, y, 20 * dp, theme.soft, false);
            for (int i = 0; i < 3; i++) {
                String s = typist.bar.get(i);
                if (touched(i) && !s.isEmpty()) p.box(i * w + 4 * dp, 4 * dp, (i + 1) * w - 4 * dp, h - 4 * dp, 9 * dp, theme.panel);
                if (i > 0) p.box(i * w - dp / 2, h * .32f, i * w + dp / 2, h * .72f, 0, Theme.mix(theme.ink, theme.soft, .3f));
                boolean main = i == 1 && typist.fixing;
                p.text(fit(p, i == 0 && typist.quoted ? "“" + s + "”" : s, w - 14 * dp), (i + .5f) * w, y, 17 * dp, main ? theme.accent : i == 1 ? theme.text : theme.soft, main);
            }
            return;
        }
        p.icon(Icons.GEAR, width - 26 * dp, y, 21 * dp, theme.soft, false);
        if (secret) {
            p.icon(Icons.PADLOCK, 26 * dp, y, 19 * dp, theme.accent, false);
            String s = "Private box: suggestions off"; p.text(s, 44 * dp + p.width(s, 14 * dp, false) / 2, y, 14 * dp, theme.soft, false);
            return;
        }
        if (!resting()) return;
        String[] tools = {Icons.ALL, Icons.CUT, Icons.COPY, Icons.PASTE};
        for (int i = 0; i < 4; i++) {
            if (touched(4 + i)) p.box((i * 52 + 5) * dp, 4 * dp, (i * 52 + 47) * dp, h - 4 * dp, 9 * dp, theme.panel);
            p.icon(tools[i], (i * 52 + 26) * dp, y, 20 * dp, theme.soft, false);
        }
    }

    private String fit(Pen p, String s, float w) {
        if (p.width(s, 17 * dp, true) <= w) return s;
        int n = s.length();
        while (n > 1 && p.width("…" + s.substring(s.length() - n), 17 * dp, true) > w) n--;
        return "…" + s.substring(s.length() - n);
    }

    private void drawFaces(Pen p) {
        float top = barHeight(), c = cell();
        p.clip(0, top, width, faceBottom());
        for (int i = Math.max(0, (int) (scroll / c)); i < lines.size(); i++) {
            float y = top + i * c - scroll;
            if (y > faceBottom()) break;
            Object l = lines.get(i);
            if (l instanceof String) { p.text((String) l, 12 * dp + p.width((String) l, 13 * dp, true) / 2, y + c * .62f, 13 * dp, theme.soft, true); continue; }
            String[] e = (String[]) l;
            for (int k = 0; k < e.length; k++) p.text(e[k], 4 * dp + (k + .5f) * c, y + c / 2, 27 * dp, theme.text, false);
        }
        p.unclip();
    }
}
