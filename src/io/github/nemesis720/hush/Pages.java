package io.github.nemesis720.hush;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Where every key goes. No Android code. */
final class Pages {
    static final int LETTERS = 0, SYMBOLS = 1, MORE = 2, NUMBER = 3, PHONE = 4, PIN = 5, FACES = 6;
    static final int PLAIN = 0, EMAIL = 1, WEB = 2;

    private static final Map<String, String> HELD = new HashMap<String, String>();
    static {
        String[] all = {"a à á â ä æ ã å ā", "e è é ê ë ē", "i ì í î ï ī", "o ò ó ô ö œ õ ø ō", "u ù ú û ü ū", "c ç ć č", "n ñ ń", "s ß ś š", "y ý ÿ", "l ł", "z ž ź ż", "g ğ", "d ð",
            ", ! ? ' \" : ; -", ". ? ! ' \" : ; - …", "/ .com .org .net .in", "@ .com _ -", "- – — ( ) /", "( [ { <", ") ] } >", "* † ★ •", "\" “ ” „ « »", "' ‘ ’ ‚ ‹ ›",
            "! ¡", "? ¿", "+ ±", "= ≠ ≈ ∞", "% ‰", "0 ° ⁰", "1 ¹ ½ ⅓ ¼", "2 ² ⅔", "3 ³ ¾", "4 ⁴", "& §", "# №"};
        for (String s : all) HELD.put(s.substring(0, 1), s.substring(2));
    }

    static List<Key> build(int page, int box, boolean numberRow, String money, String digits, float width, float top, float rowHeight, float side) {
        List<List<Key>> rows = new ArrayList<List<Key>>();
        float w = width - 2 * side;
        if (page == NUMBER || page == PHONE || page == PIN) return pad(page, digits, w, top, rowHeight, side);
        List<Float> heights = new ArrayList<Float>();
        if (page == LETTERS) {
            if (numberRow) { rows.add(texts("1234567890", false)); heights.add(rowHeight * .82f); }
            rows.add(texts("qwertyuiop", !numberRow)); rows.add(texts("asdfghjkl", false));
        } else if (page == SYMBOLS) {
            rows.add(texts("1234567890", false)); rows.add(texts("@#" + money + "_&-+()/", false));
        } else {
            rows.add(texts("~`|•√π÷×¶∆", false)); rows.add(texts("£€₹¥^°={}\\", false));
        }
        List<Key> third = texts(page == LETTERS ? "zxcvbnm" : page == SYMBOLS ? "*\"':;!?" : "%©®™✓[]", false);
        third.add(0, page == LETTERS ? new Key(Key.SHIFT, "") : go(page == SYMBOLS ? "=\\<" : "?123", page == SYMBOLS ? MORE : SYMBOLS));
        third.add(new Key(Key.BACK, ""));
        rows.add(third);
        List<Key> last = new ArrayList<Key>();
        last.add(page == LETTERS ? go("?123", SYMBOLS) : go("ABC", LETTERS));
        last.add(new Key(Key.EMOJI, ""));
        last.add(text(box == EMAIL ? "@" : box == WEB ? "/" : ",")); last.add(new Key(Key.SPACE, "")); last.add(text(".")); last.add(new Key(Key.ENTER, ""));
        rows.add(last);
        while (heights.size() < rows.size()) heights.add(rowHeight);

        List<Key> out = new ArrayList<Key>();
        float unit = w / 10, y = top;
        for (int i = 0; i < rows.size(); i++) {
            float total = 0;
            for (Key k : rows.get(i)) total += size(k);
            float x = side + (w - total * unit) / 2;
            for (Key k : rows.get(i)) { k.l = x; k.t = y; x += size(k) * unit; k.r = x; k.b = y + heights.get(i); out.add(k); }
            y += heights.get(i);
        }
        return out;
    }

    static float height(int page, boolean numberRow, float rowHeight) { return rowHeight * (page == LETTERS && numberRow ? 4.82f : 4); }

    private static float size(Key k) { return k.kind == Key.SPACE ? 4 : k.kind == Key.TEXT || k.kind == Key.EMOJI ? 1 : 1.5f; }

    private static List<Key> pad(int page, String digits, float w, float top, float h, float side) {
        String[] right = page == NUMBER ? new String[] {"-", ","} : new String[] {"-", "+"};
        List<Key> out = new ArrayList<Key>();
        for (int i = 0; i < 9; i++) out.add(at(text(digits.substring(i, i + 1)), i % 3, i / 3, 1, w, top, h, side));
        out.add(at(page == PHONE ? text("*") : go("ABC", LETTERS), 0, 3, 1, w, top, h, side));
        out.add(at(text(digits.substring(9)), 1, 3, 1, w, top, h, side));
        if (page != PIN) out.add(at(text(page == PHONE ? "#" : "."), 2, 3, 1, w, top, h, side));
        out.add(at(new Key(Key.BACK, ""), 3, 0, page == PIN ? 2 : 1, w, top, h, side));
        if (page != PIN) for (int i = 0; i < 2; i++) out.add(at(text(right[i]), 3, i + 1, 1, w, top, h, side));
        out.add(at(new Key(Key.ENTER, ""), 3, page == PIN ? 2 : 3, page == PIN ? 2 : 1, w, top, h, side));
        for (Key k : out) if (k.kind == Key.TEXT) {
            k.more = k.label.equals("-") ? new String[] {"/", ":", "(", ")", "–"} : k.label.equals(".") ? new String[] {":", "/"} : new String[0];
            k.hint = null;
        }
        return out;
    }

    private static Key at(Key k, int col, int row, int tall, float w, float top, float h, float side) {
        k.l = side + w * col / 4; k.r = side + w * (col + 1) / 4; k.t = top + h * row; k.b = k.t + h * tall; return k;
    }

    private static Key go(String label, int page) { Key k = new Key(Key.PAGE, label); k.page = page; return k; }

    private static Key text(String s) {
        Key k = new Key(Key.TEXT, s);
        String held = HELD.get(s);
        if (held != null) k.more = held.split(" ");
        return k;
    }

    private static List<Key> texts(String s, boolean digits) {
        List<Key> out = new ArrayList<Key>();
        for (int i = 0; i < s.length(); i++) {
            Key k = text(s.substring(i, i + 1));
            if (digits) {
                k.hint = String.valueOf((i + 1) % 10);
                String[] m = new String[k.more.length + 1];
                m[0] = k.hint; System.arraycopy(k.more, 0, m, 1, k.more.length); k.more = m;
            }
            out.add(k);
        }
        return out;
    }
}
