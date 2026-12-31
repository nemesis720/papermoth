package io.github.nemesis720.hush;

/** What the keyboard is drawn with: Android's canvas on the phone, Java's own graphics for the previews. */
interface Pen {
    void box(float l, float t, float r, float b, float round, int color);
    /** Text centred on x and y. */
    void text(String s, float x, float y, float size, int color, boolean strong);
    float width(String s, float size, boolean strong);
    /** A line drawing on a 24 x 24 grid, centred on x and y. */
    void icon(String path, float x, float y, float size, int color, boolean filled);
    void clip(float l, float t, float r, float b);
    void unclip();
}
