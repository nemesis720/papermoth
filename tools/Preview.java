package io.github.nemesis720.hush;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/** Draws the keyboard with the app's own layout and drawing code, no phone needed. Run by tools/preview.sh. */
public class Preview {
    static class G implements Pen {
        final Graphics2D g; Shape old; G(Graphics2D g) { this.g = g; }
        Font font(String s, float size, boolean bold) { return new Font(bold ? "Roboto Medium" : "Roboto", Font.PLAIN, 10).deriveFont(size); }
        public void box(float l, float t, float r, float b, float o, int c) { g.setColor(new Color(c, true)); g.fill(new RoundRectangle2D.Float(l, t, r - l, b - t, 2 * o, 2 * o)); }
        public void text(String s, float x, float y, float size, int c, boolean bold) {
            if (s.isEmpty()) return;
            if (s.codePointAt(0) > 0x2300 && s.codePointAt(0) != 0x2715) { emoji.add(new Object[] {s, x, y, size}); return; }
            g.setColor(new Color(c, true)); g.setFont(font(s, size, bold)); FontMetrics m = g.getFontMetrics();
            g.drawString(s, x - (float) m.getStringBounds(s, g).getWidth() / 2, y + (m.getAscent() - m.getDescent()) / 2f * .97f);
        }
        List<Object[]> emoji = new ArrayList<>();
        public float width(String s, float size, boolean bold) { return (float) g.getFontMetrics(font(s, size, bold)).getStringBounds(s, g).getWidth(); }
        public void icon(String path, float x, float y, float size, int c, boolean filled) {
            Path2D.Float p = new Path2D.Float();
            Icons.read(path, new Icons.To() {
                public void move(float x, float y) { p.moveTo(x, y); } public void line(float x, float y) { p.lineTo(x, y); }
                public void curve(float a, float b, float c, float d, float e, float f) { p.curveTo(a, b, c, d, e, f); }
                public void circle(float x, float y, float r) { p.append(new Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r), false); } public void close() { p.closePath(); }
            });
            AffineTransform was = g.getTransform(); g.translate(x - size / 2, y - size / 2); g.scale(size / 24, size / 24);
            g.setColor(new Color(c, true)); g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(p); if (filled) g.fill(p); g.setTransform(was);
        }
        public void clip(float l, float t, float r, float b) { old = g.getClip(); g.clip(new Rectangle2D.Float(l, t, r - l, b - t)); }
        public void unclip() { g.setClip(old); }
    }

    static void shot(Tests t, String name) throws Exception {
        int w = 1080, h = Math.round(t.b.height());
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); Graphics2D g = i.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        G pen = new G(g); if (name.endsWith("idle") || name.endsWith("symbols") || name.endsWith("held")) t.phone.now += 1000; t.b.draw(pen);
        javax.imageio.ImageIO.write(i, "png", new File("out/shots/" + name + ".png"));
        try (PrintWriter o = new PrintWriter("out/shots/" + name + ".txt", "UTF-8")) { for (Object[] e : pen.emoji) o.println(e[0] + "\t" + e[1] + "\t" + e[2] + "\t" + e[3]); }
    }

    public static void main(String[] a) throws Exception {
        new File("out/shots").mkdirs();
        for (String s : Files.readAllLines(Paths.get("data/words.txt"))) Tests.words.line(s);
        List<String> n = new ArrayList<>(); List<List<String>> f = new ArrayList<>();
        for (String s : Files.readAllLines(Paths.get("assets/emoji.txt"))) if (s.startsWith("#") && Character.isLetter(s.charAt(1))) n.add(s.substring(1)); else f.add(Arrays.asList(s.split(" ")));
        Tests t = new Tests().type("i love my keybord"); shot(t, "storm-fix");
        t = new Tests(); t.b.theme = Theme.ALL[1]; t.type("a "); Key k = t.find(Key.TEXT, "e"); t.b.down(1, k.midX(), k.midY()); t.phone.wait(500); shot(t, "evening-held");
        t = new Tests(); t.b.theme = Theme.ALL[2]; t.b.numberRow = true; t.b.open(Pages.LETTERS); t.type("a paperfin"); t.b.down(1, 50, 40); t.b.up(1, 50, 40); shot(t, "night-save");
        t = new Tests(); t.b.theme = Theme.ALL[3]; t.b.scale = 1.48f; t.b.size(1080, 2.66f, false); t.b.open(Pages.LETTERS); t.type("hello "); k = t.find(Key.TEXT, "g"); t.b.down(1, k.midX(), k.midY()); shot(t, "plain-idle");
        t = new Tests(); t.b.secret = true; t.ty.start(t.box, false, false, false, false, false); t.b.enterIcon = Icons.DONE; t.b.open(Pages.PIN); shot(t, "storm-pin");
        t = new Tests(); t.b.theme = Theme.ALL[2]; t.b.emoji(n, f); t.ty.insert("x"); t.tap(t.find(Key.EMOJI, null), 0); t.b.enterIcon = Icons.SEND; shot(t, "night-emoji");
        t = new Tests().type("i can feel that its smoother "); t.place(17); shot(t, "storm-word");
        t = new Tests(); t.b.theme = Theme.ALL[1]; t.type("a "); t.b.money = "₹"; t.tap(t.find(Key.PAGE, "?123"), 0); shot(t, "evening-symbols");
    }
}
