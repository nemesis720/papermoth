package io.github.nemesis720.hush;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.graphics.Paint;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The keyboard as Android sees it: connects the board to the text box in the app being used. */
public final class HushService extends InputMethodService implements Board.Host, Editor, Typist.Keeper, SharedPreferences.OnSharedPreferenceChangeListener {
    private final Handler hand = new Handler(Looper.getMainLooper());
    private final Typist typist = new Typist(this);
    private final Board board = new Board(typist, this);
    private final ExecutorService side = Executors.newSingleThreadExecutor();      // word searches
    private Store store;
    private View view;
    private static Words shared;                                // read once, kept while the keyboard is running
    private static List<String> names; private static List<List<String>> faces;

    @Override public void onCreate() {
        super.onCreate();
        store = new Store(this); store.p.registerOnSharedPreferenceChangeListener(this);
        choices(); load();
    }

    @Override public void onDestroy() { store.p.unregisterOnSharedPreferenceChangeListener(this); typist.stop(); side.shutdown(); hand.removeCallbacksAndMessages(null); super.onDestroy(); }

    private void load() {
        if (shared != null && faces != null) { typist.words = shared; board.emoji(names, faces); return; }
        final AssetManager files = getAssets();
        new Thread(new Runnable() { @Override public void run() {
            final Words w; final List<String> n = new ArrayList<String>(); final List<List<String>> f = new ArrayList<List<String>>();
            try {
                InputStream in = new BufferedInputStream(files.open("words.bin"), 1 << 16);
                w = Words.read(in); in.close();
                hand.post(new Runnable() { @Override public void run() { shared = w; typist.words = w; } });
                BufferedReader r = new BufferedReader(new InputStreamReader(files.open("emoji.txt"), "UTF-8"));
                Paint p = new Paint();
                for (String s; (s = r.readLine()) != null; ) {
                    if (s.startsWith("#") && s.length() > 2 && Character.isLetter(s.charAt(1))) { n.add(s.substring(1)); continue; }
                    List<String> ok = new ArrayList<String>();
                    for (String e : s.split(" ")) if (p.hasGlyph(e)) ok.add(e);          // leave out what this phone would show as a box
                    f.add(ok);
                }
                r.close();
            } catch (IOException e) { return; }                                          // typing still works without them
            hand.post(new Runnable() { @Override public void run() { names = n; faces = f; board.emoji(n, f); } });
        } }, "words").start();
    }

    // ---- settings

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { choices(); board.open(board.home); }

    private void choices() {
        board.theme = store.theme(); board.numberRow = store.on("numbers", false); board.previews = store.on("previews", true);
        board.scale = new float[] {1, 1.13f, 1.3f, 1.48f}[store.size()];
        typist.wantCorrect = store.on("correct", true); typist.wantCapitals = store.on("capitals", true);
        Words own = new Words();
        for (String w : store.words()) own.add(w, 50, false);
        typist.own = own;
        if (getWindow() != null && getWindow().getWindow() != null) getWindow().getWindow().setNavigationBarColor(board.theme.ink);
    }

    @Override public void keep(String word) { store.add(word); }

    // ---- each text box

    @Override public View onCreateInputView() { return view = new BoardView(this, board); }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onStartInputView(EditorInfo box, boolean again) {
        super.onStartInputView(box, again);
        int kind = box.inputType & InputType.TYPE_MASK_CLASS, sort = box.inputType & InputType.TYPE_MASK_VARIATION;
        boolean text = kind == InputType.TYPE_CLASS_TEXT, raw = box.inputType == InputType.TYPE_NULL;
        boolean pin = kind == InputType.TYPE_CLASS_NUMBER && sort == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        boolean secret = pin || text && (sort == InputType.TYPE_TEXT_VARIATION_PASSWORD || sort == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || sort == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        boolean mail = text && (sort == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || sort == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS), web = text && sort == InputType.TYPE_TEXT_VARIATION_URI;
        boolean words = text && !secret && !mail && !web && sort != InputType.TYPE_TEXT_VARIATION_FILTER && (box.inputType & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0;

        board.secret = secret; board.box = mail ? Pages.EMAIL : web ? Pages.WEB : Pages.PLAIN;
        board.money = money(); board.digits = "1234567890";
        if (pin && store.on("shufflePins", false)) {
            List<String> d = Arrays.asList(board.digits.split("")); Collections.shuffle(d, new java.security.SecureRandom());
            StringBuilder s = new StringBuilder(); for (String x : d) s.append(x); board.digits = s.toString();
        }
        enterKey(box);
        // Passwords can't be read off the keyboard in a screenshot or recording
        if (getWindow() != null && getWindow().getWindow() != null)
            getWindow().getWindow().setFlags(secret ? WindowManager.LayoutParams.FLAG_SECURE : 0, WindowManager.LayoutParams.FLAG_SECURE);
        typist.mayKeep = (box.imeOptions & 0x1000000) == 0;        // IME_FLAG_NO_PERSONALIZED_LEARNING, such as private tabs
        typist.sentences = (box.inputType & (InputType.TYPE_TEXT_FLAG_CAP_WORDS | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)) == 0;
        typist.start(this, words, words && (box.inputType & InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE) == 0, text && !secret && !mail && !web, words, raw);
        int home = pin ? Pages.PIN : kind == InputType.TYPE_CLASS_PHONE ? Pages.PHONE : kind == InputType.TYPE_CLASS_NUMBER || kind == InputType.TYPE_CLASS_DATETIME ? Pages.NUMBER : Pages.LETTERS;
        if (again) board.reopen(home); else board.open(home);
    }

    @Override public void onFinishInputView(boolean done) { board.lift(); typist.stop(); super.onFinishInputView(done); }

    @Override public void onUpdateSelection(int oldStart, int oldEnd, int start, int end, int from, int to) {
        super.onUpdateSelection(oldStart, oldEnd, start, end, from, to);
        board.moved(start, end, to);
    }

    private void enterKey(EditorInfo box) {
        int what = action(box);
        board.enterText = box.actionLabel != null && box.actionLabel.length() > 0 && box.actionLabel.length() < 9 ? box.actionLabel.toString() : what == EditorInfo.IME_ACTION_GO ? "Go" : null;
        board.enterIcon = what == EditorInfo.IME_ACTION_SEARCH ? Icons.SEARCH : what == EditorInfo.IME_ACTION_SEND ? Icons.SEND : what == EditorInfo.IME_ACTION_NEXT ? Icons.NEXT
                : what == EditorInfo.IME_ACTION_PREVIOUS ? Icons.PREV : what == EditorInfo.IME_ACTION_DONE ? Icons.DONE : Icons.ENTER;
    }

    /** What Enter does here, or 0 for a new line. */
    private static int action(EditorInfo box) {
        if ((box.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return 0;
        int a = box.imeOptions & EditorInfo.IME_MASK_ACTION;
        return a == EditorInfo.IME_ACTION_NONE ? 0 : a;
    }

    private static String money() {
        try {
            String c = Currency.getInstance(Locale.getDefault()).getCurrencyCode();
            return c.equals("INR") ? "₹" : c.equals("BDT") ? "৳" : c.equals("EUR") ? "€" : c.equals("GBP") ? "£" : c.equals("JPY") ? "¥" : "$";
        } catch (RuntimeException e) { return "$"; }
    }

    // ---- what the board asks for

    @Override public void redraw() { if (view != null) view.invalidate(); }
    @Override public void resize() { if (view != null) { view.requestLayout(); view.invalidate(); } }
    @Override public void later(Runnable r, long ms) { hand.postDelayed(r, ms); }
    @Override public void cancel(Runnable r) { hand.removeCallbacks(r); if (view != null) view.removeCallbacks(r); }
    @Override public void frame(Runnable r) { if (view != null && view.isAttachedToWindow()) view.postOnAnimation(r); }
    @Override public void think(final Runnable away, final Runnable then) {
        if (!side.isShutdown()) side.execute(new Runnable() { @Override public void run() { away.run(); hand.post(then); } });
    }
    @Override public long now() { return SystemClock.uptimeMillis(); }
    @Override public void settings() { requestHideSelf(0); startActivity(new Intent(this, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
    @Override public void switcher() { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker(); }
    /** The app does the copying and pasting. PaperMoth never sees the clipboard. */
    @Override public void edit(int what) {
        InputConnection c = getCurrentInputConnection();
        if (c != null) c.performContextMenuAction(new int[] {android.R.id.selectAll, android.R.id.cut, android.R.id.copy, android.R.id.paste}[what]);
    }

    // ---- the text box

    private InputConnection ic() { return getCurrentInputConnection(); }
    @Override public void begin() { InputConnection c = ic(); if (c != null) c.beginBatchEdit(); }
    @Override public void end() { InputConnection c = ic(); if (c != null) c.endBatchEdit(); }
    @Override public void commit(String s) { InputConnection c = ic(); if (c != null) c.commitText(s, 1); }
    @Override public void compose(String s) { InputConnection c = ic(); if (c != null) c.setComposingText(s, 1); }
    @Override public void finish() { InputConnection c = ic(); if (c != null) c.finishComposingText(); }
    @Override public void delete(int n) { InputConnection c = ic(); if (c != null) c.deleteSurroundingText(n, 0); }
    @Override public void replace(int before, int after, String s) {
        InputConnection c = ic(); if (c == null) return;
        c.beginBatchEdit(); c.finishComposingText(); c.deleteSurroundingText(before, after); c.commitText(s, 1); c.endBatchEdit();
    }
    @Override public void deleteKey() { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); }
    @Override public String before(int n) { InputConnection c = ic(); CharSequence s = c == null ? null : c.getTextBeforeCursor(n, 0); return s == null ? null : s.toString(); }
    @Override public String after(int n) { InputConnection c = ic(); CharSequence s = c == null ? null : c.getTextAfterCursor(n, 0); return s == null ? null : s.toString(); }
    @Override public boolean selected() { InputConnection c = ic(); CharSequence s = c == null ? null : c.getSelectedText(0); return s != null && s.length() > 0; }
    @Override public boolean wantsCapital() {
        InputConnection c = ic(); EditorInfo box = getCurrentInputEditorInfo();
        return c != null && box != null && box.inputType != InputType.TYPE_NULL && c.getCursorCapsMode(box.inputType) != 0;
    }
    @Override public boolean resume(int n) {
        InputConnection c = ic(); if (c == null) return false;
        ExtractedText t = c.getExtractedText(new ExtractedTextRequest(), 0);
        if (t == null || t.selectionStart < 0 || t.selectionStart != t.selectionEnd) return false;
        int at = t.startOffset + t.selectionStart;
        return at >= n && c.setComposingRegion(at - n, at);
    }
    @Override public void move(int by) {
        for (int i = 0; i < Math.abs(by); i++) {
            String s = by < 0 ? before(1) : after(1);
            if (s == null || s.isEmpty()) return;               // at the edge, an arrow key would jump out of the box
            sendDownUpKeyEvents(by < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
        }
    }
    @Override public void enter() {
        InputConnection c = ic(); EditorInfo box = getCurrentInputEditorInfo();
        if (c == null || box == null) return;
        int what = action(box);
        if (box.inputType == InputType.TYPE_NULL) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        else if (box.actionLabel != null && box.actionId != 0) c.performEditorAction(box.actionId);
        else if (what != 0) c.performEditorAction(what);
        else c.commitText("\n", 1);
    }
}
