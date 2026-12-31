package io.github.nemesis720.hush;

final class Key {
    static final int TEXT = 0, SHIFT = 1, BACK = 2, ENTER = 3, SPACE = 4, PAGE = 5, EMOJI = 6;
    final int kind;
    final String label;            // what it shows and, for TEXT, types
    String[] more = {};            // held down: other characters
    String hint;                   // small character in the corner
    int page;                      // PAGE: where it goes
    float l, t, r, b;              // in pixels, without gaps

    Key(int kind, String label) { this.kind = kind; this.label = label; }

    float distance(float x, float y) {
        float dx = Math.max(0, Math.max(l - x, x - r)), dy = Math.max(0, Math.max(t - y, y - b));
        return dx * dx + dy * dy;
    }
    float midX() { return (l + r) / 2; }
    float midY() { return (t + b) / 2; }

    /** What a screen reader says. */
    String spoken() {
        switch (kind) {
            case SHIFT: return "Shift";
            case BACK: return "Delete";
            case ENTER: return "Enter";
            case SPACE: return "Space";
            case EMOJI: return "Emoji";
            case PAGE: return page == Pages.LETTERS ? "Letters" : page == Pages.MORE ? "More symbols" : "Symbols";
            default: return label;
        }
    }
}
