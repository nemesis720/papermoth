package io.github.nemesis720.hush;

import java.io.FileOutputStream;
import java.nio.file.*;

/** Turns data/words.txt into words.bin, the form the app loads. Run by build.sh. */
public class Pack {
    public static void main(String[] a) throws Exception {
        Words w = new Words();
        for (String s : Files.readAllLines(Paths.get(a[0]))) w.line(s);
        try (FileOutputStream o = new FileOutputStream(a[1])) { w.write(o); }
    }
}
