package io.github.nemesis720.hush;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import java.util.HashMap;
import java.util.Map;

/** Draws the board on Android's canvas. */
final class CanvasPen implements Pen {
    Canvas c;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), type = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Typeface plain = Typeface.create("sans-serif", Typeface.NORMAL), strong = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Map<String, Path> paths = new HashMap<String, Path>();

    CanvasPen() {
        line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(1.7f); line.setStrokeCap(Paint.Cap.ROUND); line.setStrokeJoin(Paint.Join.ROUND);
        type.setTextAlign(Paint.Align.CENTER);
    }

    @Override public void box(float l, float t, float r, float b, float round, int color) {
        fill.setColor(color);
        if (round > 0) c.drawRoundRect(l, t, r, b, round, round, fill); else c.drawRect(l, t, r, b, fill);
    }
    @Override public void text(String s, float x, float y, float size, int color, boolean bold) {
        type.setTypeface(bold ? strong : plain); type.setTextSize(size); type.setColor(color);
        c.drawText(s, x, y - (type.ascent() + type.descent()) / 2, type);
    }
    @Override public float width(String s, float size, boolean bold) { type.setTypeface(bold ? strong : plain); type.setTextSize(size); return type.measureText(s); }
    @Override public void icon(String path, float x, float y, float size, int color, boolean filled) {
        Path p = paths.get(path);
        if (p == null) {
            final Path q = p = new Path(); paths.put(path, p);
            Icons.read(path, new Icons.To() {
                @Override public void move(float x, float y) { q.moveTo(x, y); }
                @Override public void line(float x, float y) { q.lineTo(x, y); }
                @Override public void curve(float a, float b, float c, float d, float e, float f) { q.cubicTo(a, b, c, d, e, f); }
                @Override public void circle(float x, float y, float r) { q.addCircle(x, y, r, Path.Direction.CW); }
                @Override public void close() { q.close(); }
            });
        }
        c.save(); c.translate(x - size / 2, y - size / 2); c.scale(size / 24, size / 24);
        line.setColor(color); c.drawPath(p, line);
        if (filled) { fill.setColor(color); c.drawPath(p, fill); }
        c.restore();
    }
    @Override public void clip(float l, float t, float r, float b) { c.save(); c.clipRect(l, t, r, b); }
    @Override public void unclip() { c.restore(); }
}
