package io.github.nemesis720.hush;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.List;

/** Turning Hush on, how it looks and behaves, and the person's own words. */
public final class SettingsActivity extends Activity {
    private Store store; private Theme t;
    private LinearLayout page, words;
    private TextView one, two, ready;

    @Override protected void onCreate(Bundle b) {
        store = new Store(this); t = store.theme(); setTheme(t.style);
        super.onCreate(b);
        getWindow().setNavigationBarColor(t.ink);
        page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(px(22), px(28), px(22), px(40));
        ScrollView s = new ScrollView(this); s.setBackgroundColor(t.ink); s.addView(page); setContentView(s);
        // Don't open with the keyboard up
        page.setFocusableInTouchMode(true); page.requestFocus();
        s.setId(1);                               // keeps its place when the look changes

        TextView title = say("Hush", 34, t.text, true); title.setPadding(0, 0, 0, px(4));
        say("A keyboard that keeps your words to itself.", 16, t.soft, false);

        one = button("1.  Turn on Hush", new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)); } });
        two = button("2.  Switch to Hush", new View.OnClickListener() { @Override public void onClick(View v) { imm().showInputMethodPicker(); } });
        ready = say("Hush is your keyboard.", 16, t.accent, true);
        EditText test = field("Try it here", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        test.setSaveEnabled(false); page.addView(test, gap(14));

        head("Look");
        String[] looks = new String[Theme.ALL.length]; int now = 0;
        for (int i = 0; i < looks.length; i++) { looks[i] = Theme.ALL[i].name; if (Theme.ALL[i] == t) now = i; }
        pick(looks, now, new Pick() { @Override public void to(int i) { store.theme(i); recreate(); } });
        head("Key size");
        pick(new String[] {"Small", "Medium", "Large", "Largest"}, store.size(), new Pick() { @Override public void to(int i) { store.size(i); recreate(); } });

        head("Typing");
        toggle("correct", true, "Autocorrect", "Backspace right after a fix brings your word back");
        toggle("capitals", true, "Capital letters", "Starts sentences with one");
        toggle("numbers", false, "Number row", "Otherwise, hold a top-row letter");
        toggle("previews", true, "Show the letter above your finger", "Always off for passwords");
        toggle("shufflePins", false, "Mix up the PIN pad", "Puts 0 to 9 in a new order for every PIN, so nobody can guess it from your finger. Leave off for the normal order.");

        head("Vibrate on tap");
        pick(new String[] {"Off", "Light", "Strong"}, store.tap(), new Pick() { @Override public void to(int i) { store.tap(i); Buzz.go(page, i); recreate(); } });
        TextView why = say("Nothing? Turn on touch or keyboard vibration in your phone's sound settings. Do Not Disturb or battery saver may also stop it.", 14, t.soft, false); why.setPadding(0, px(8), 0, px(4));
        TextView open = text("Open sound settings", 15, t.accent, false); open.setGravity(Gravity.CENTER_VERTICAL); open.setMinHeight(px(48));
        open.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS)); } });
        page.addView(open);

        head("My words");
        say("Hush never learns by itself. Add names and slang here, or tap a new word in the bar above the keys, then Save.", 14, t.soft, false);
        final EditText add = field("Add a word", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); add.setSingleLine(true); add.setImeOptions(EditorInfo.IME_ACTION_DONE);
        add.setOnEditorActionListener(new TextView.OnEditorActionListener() { @Override public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) {
            String w = add.getText().toString().trim();
            boolean ok = !w.isEmpty() && w.length() < 25;
            for (int i = 0; i < w.length(); i++) ok &= Character.isLetter(w.charAt(i)) || w.charAt(i) == '\'' && i > 0;
            if (ok) { store.add(w); add.setText(""); list(); } else if (!w.isEmpty()) add.setError("Use letters only, without spaces");
            return true;
        } });
        page.addView(add, gap(12));
        words = new LinearLayout(this); words.setOrientation(LinearLayout.VERTICAL); page.addView(words, gap(6));
        list();

        head("Privacy");
        say("Hush asks Android for no permissions, so Android stops it from opening internet connections. It saves only these settings and the words you add. Uninstalling it deletes both.", 14, t.soft, false);
        status();
    }

    @Override protected void onResume() { super.onResume(); status(); }
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) { status(); list(); } }

    private void status() {
        boolean on = false;
        for (InputMethodInfo m : imm().getEnabledInputMethodList()) on |= m.getPackageName().equals(getPackageName());
        String cur = null;
        try { cur = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD); } catch (RuntimeException e) { /* then keep showing step 2 */ }
        boolean chosen = on && cur != null && cur.startsWith(getPackageName() + "/");
        one.setVisibility(on ? View.GONE : View.VISIBLE); two.setVisibility(on && !chosen ? View.VISIBLE : View.GONE); ready.setVisibility(chosen ? View.VISIBLE : View.GONE);
    }

    private void list() {
        words.removeAllViews();
        List<String> all = store.words();
        for (final String w : all) {
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
            TextView x = text(w, 17, t.text, false); r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            TextView del = text("Remove", 14, t.soft, false); del.setGravity(Gravity.CENTER); del.setMinHeight(px(48)); del.setPadding(px(14), 0, px(14), 0); del.setBackground(shape(t.ink, 12)); del.setContentDescription("Remove " + w);
            del.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { store.remove(w); list(); } });
            r.addView(del); words.addView(r);
        }
        if (all.size() < 2) return;
        TextView clear = text("Remove all words", 15, t.accent, false); clear.setGravity(Gravity.CENTER_VERTICAL); clear.setMinHeight(px(48));
        clear.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            new AlertDialog.Builder(SettingsActivity.this).setMessage("Remove all your words? This can't be undone.").setNegativeButton("Keep", null)
                .setPositiveButton("Remove all", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int i) { store.clearWords(); list(); } }).show();
        } });
        words.addView(clear);
    }

    // ---- pieces

    private interface Pick { void to(int i); }
    private InputMethodManager imm() { return (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE); }
    private int px(float dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams gap(int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT); p.topMargin = px(top); return p; }
    private TextView text(String s, int size, int color, boolean strong) {
        TextView v = new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color);
        if (strong) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }
    private TextView say(String s, int size, int color, boolean strong) { TextView v = text(s, size, color, strong); page.addView(v, gap(0)); return v; }
    private void head(String s) { page.addView(text(s, 20, t.text, true), gap(32)); View v = new View(this); page.addView(v, new LinearLayout.LayoutParams(1, px(8))); }
    private Drawable shape(int color, int round) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(px(round));
        return new RippleDrawable(ColorStateList.valueOf(color == t.accent ? 0x40000000 : 0x40FFFFFF), d, null);
    }
    private TextView button(String s, View.OnClickListener go) {
        TextView v = text(s, 17, t.ink, true); v.setGravity(Gravity.CENTER); v.setMinHeight(px(54)); v.setBackground(shape(t.accent, 27)); v.setOnClickListener(go); page.addView(v, gap(20)); return v;
    }
    private EditText field(String hint, int type) {
        EditText e = new EditText(this); e.setHint(hint); e.setHintTextColor(t.soft); e.setTextColor(t.text); e.setTextSize(17); e.setInputType(type);
        GradientDrawable d = new GradientDrawable(); d.setColor(t.panel); d.setCornerRadius(px(14)); e.setBackground(d); e.setPadding(px(16), px(14), px(16), px(14)); return e;
    }
    private void pick(String[] names, int now, final Pick go) {
        LinearLayout r = new LinearLayout(this);
        for (int i = 0; i < names.length; i++) {
            final int n = i; TextView v = text(names[i], 15, i == now ? t.ink : t.text, i == now);
            v.setGravity(Gravity.CENTER); v.setSingleLine(true); v.setMinHeight(px(48)); v.setBackground(shape(i == now ? t.accent : t.panel, 14)); v.setSelected(i == now);
            v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { go.to(n); } });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); if (i > 0) p.leftMargin = px(8); r.addView(v, p);
        }
        page.addView(r, gap(4));
    }
    private void toggle(final String key, boolean normally, String name, String more) {
        Switch s = new Switch(this); s.setText(name); s.setTextSize(17); s.setTextColor(t.text); s.setMinHeight(px(52)); s.setChecked(store.on(key, normally));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { store.set(key, on); } });
        page.addView(s, gap(4));
        if (more != null) { TextView m = say(more, 14, t.soft, false); m.setPadding(0, 0, px(60), px(6)); }
    }
}
