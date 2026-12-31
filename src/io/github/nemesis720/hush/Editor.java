package io.github.nemesis720.hush;

/** The text box being typed into. On the phone this is Android's InputConnection; in the tests it is a string. */
interface Editor {
    void begin(); void end();
    void commit(String s);
    /** Shows the unfinished word, replacing the previous unfinished word. */
    void compose(String s);
    void finish();
    /** Takes up the last n characters as an unfinished word again. */
    boolean resume(int n);
    void delete(int before);
    /** Swaps the text around the cursor. */
    void replace(int before, int after, String s);
    void deleteKey();
    String before(int n);
    String after(int n);
    boolean selected();
    boolean wantsCapital();
    void move(int by);
    void enter();
}
