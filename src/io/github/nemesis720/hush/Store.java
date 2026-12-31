package io.github.nemesis720.hush;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Everything Hush saves: its settings, and the words the person chose to add. Nothing else in the app writes to storage. */
final class Store {
    final SharedPreferences p;
    Store(Context c) { p = c.getSharedPreferences("hush", 0); }

    Theme theme() { return Theme.ALL[Math.max(0, Math.min(Theme.ALL.length - 1, p.getInt("theme", 0)))]; }
    void theme(int i) { p.edit().putInt("theme", i).apply(); }
    boolean on(String key, boolean normally) { return p.getBoolean(key, normally); }
    void set(String key, boolean on) { p.edit().putBoolean(key, on).apply(); }
    int size() { return Math.max(0, Math.min(3, p.getInt("size", 1))); }
    void size(int i) { p.edit().putInt("size", i).apply(); }

    /** Vibration: 0 off, 1 light, 2 strong. */
    int tap() { return Math.max(0, Math.min(2, p.getInt("tap", 2))); }
    void tap(int i) { p.edit().putInt("tap", i).apply(); }

    List<String> words() {
        List<String> all = new ArrayList<String>(p.getStringSet("words", Collections.<String>emptySet()));
        Collections.sort(all, String.CASE_INSENSITIVE_ORDER);
        return all;
    }
    void add(String w) { Set<String> s = new HashSet<String>(words()); if (s.add(w)) p.edit().putStringSet("words", s).apply(); }
    void remove(String w) { Set<String> s = new HashSet<String>(words()); if (s.remove(w)) p.edit().putStringSet("words", s).apply(); }
    void clearWords() { p.edit().remove("words").apply(); }
}
