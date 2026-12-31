package io.github.nemesis720.hush;

/** The same four looks as PaperWren, so the apps match. */
final class Theme {
    final String name;
    final int style, ink, panel, text, soft, accent;       // background, keys, letters, quiet text, highlights

    private Theme(String name, int style, int ink, int panel, int text, int soft, int accent) {
        this.name = name; this.style = style;
        this.ink = 0xFF000000 | ink; this.panel = 0xFF000000 | panel; this.text = 0xFF000000 | text; this.soft = 0xFF000000 | soft; this.accent = 0xFF000000 | accent;
    }

    static final Theme[] ALL = {
        new Theme("Storm", R.style.Storm, 0x0E1615, 0x1C2826, 0xF1EBD8, 0xB3BEB4, 0xC7D08F),
        new Theme("Evening", R.style.Evening, 0x1D1418, 0x33232A, 0xFFEBD6, 0xD3B4A8, 0xF5B971),
        new Theme("Night", R.style.Night, 0x070D18, 0x14202F, 0xE4ECF4, 0x9DB0C4, 0x9CC7EA),
        new Theme("Plain", R.style.Plain, 0x111111, 0x222222, 0xF2F2F2, 0xB0B0B0, 0xF2F2F2),
    };

    static int mix(int a, int b, float t) {
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) out |= Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s;
        return out;
    }
}
