package io.github.nemesis720.hush;

/** Line icons on a 24 x 24 grid. M: move, L: line, C: curve, O: circle (x y radius), Z: close. */
final class Icons {
    static final String
        SHIFT = "M 12 4 L 20 12.5 L 15.5 12.5 L 15.5 19.5 L 8.5 19.5 L 8.5 12.5 L 4 12.5 Z",
        LOCK_SHIFT = "M 12 2.5 L 20 11 L 15.5 11 L 15.5 16.5 L 8.5 16.5 L 8.5 11 L 4 11 Z M 8.5 20.5 L 15.5 20.5",
        BACK = "M 8.5 5.5 L 21 5.5 L 21 18.5 L 8.5 18.5 L 2.5 12 Z M 11.5 9.2 L 17 14.8 M 17 9.2 L 11.5 14.8",
        ENTER = "M 20 6 L 20 13 L 4.5 13 M 9.5 8 L 4.5 13 L 9.5 18",
        SEARCH = "O 10.5 10.5 6 M 15 15 L 20.5 20.5",
        SEND = "M 3.5 4.5 L 21 12 L 3.5 19.5 L 6.5 12 Z M 6.5 12 L 13 12",
        NEXT = "M 4 12 L 19 12 M 13 6 L 19 12 L 13 18",
        PREV = "M 20 12 L 5 12 M 11 6 L 5 12 L 11 18",
        DONE = "M 4.5 12.5 L 10 18 L 19.5 6.5",
        FACE = "O 12 12 9 M 8 14 C 9.5 17.3 14.5 17.3 16 14 M 9 9 L 9 10 M 15 9 L 15 10",
        PADLOCK = "M 6 11 L 18 11 L 18 20 L 6 20 Z M 8.5 11 L 8.5 7.5 C 8.5 3 15.5 3 15.5 7.5 L 15.5 11",
        ALL = "M 4 4 L 4 8 M 4 4 L 8 4 M 20 4 L 16 4 M 20 4 L 20 8 M 4 20 L 4 16 M 4 20 L 8 20 M 20 20 L 16 20 M 20 20 L 20 16 M 8 9.5 L 16 9.5 M 8 14.5 L 16 14.5",
        CUT = "O 6.5 18 2.6 O 17.5 18 2.6 M 8 15.8 L 17 4 M 16 15.8 L 7 4",
        COPY = "M 9 9 L 20 9 L 20 20.5 L 9 20.5 Z M 5.5 15 L 4 15 L 4 3.5 L 15 3.5 L 15 5.5",
        PASTE = "M 8.5 5 L 5 5 L 5 20.5 L 19 20.5 L 19 5 L 15.5 5 M 8.5 3.2 L 15.5 3.2 L 15.5 7 L 8.5 7 Z",
        CLOSE = "M 6 6 L 18 18 M 18 6 L 6 18",
        GEAR = "M 4 7 L 12 7 M 18 7 L 20 7 O 15 7 2.6 M 4 17 L 6 17 M 12 17 L 20 17 O 9 17 2.6";

    interface To { void move(float x, float y); void line(float x, float y); void curve(float a, float b, float c, float d, float e, float f); void circle(float x, float y, float r); void close(); }

    static void read(String path, To to) {
        String[] p = path.split(" ");
        for (int i = 0; i < p.length; ) {
            char c = p[i++].charAt(0);
            if (c == 'Z') { to.close(); continue; }
            int n = c == 'C' ? 6 : c == 'O' ? 3 : 2;
            float[] v = new float[6];
            for (int k = 0; k < n; k++) v[k] = Float.parseFloat(p[i++]);
            if (c == 'M') to.move(v[0], v[1]); else if (c == 'L') to.line(v[0], v[1]); else if (c == 'O') to.circle(v[0], v[1], v[2]);
            else to.curve(v[0], v[1], v[2], v[3], v[4], v[5]);
        }
    }
}
