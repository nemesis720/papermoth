package io.github.nemesis720.hush;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Passes touches to the board and draws it. */
final class BoardView extends View {
    private final Board board;
    private final CanvasPen pen = new CanvasPen();
    /** Pictures of the untouched keys: small letters, capitals, and the page last used. */
    private final LinkedHashMap<String, Bitmap> pictures = new LinkedHashMap<String, Bitmap>(4, 1, true);
    private int below;                        // the phone's own navigation bar, when we are drawn under it
    private String heard;

    BoardView(Context c, Board board) { super(c); this.board = board; }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        board.size(width, getResources().getDisplayMetrics().density, getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE);
        setMeasuredDimension(width, Math.round(board.height()) + below);
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets in) {
        int b = 0;
        if (Build.VERSION.SDK_INT >= 30) try {
            // in.getInsets(WindowInsets.Type.navigationBars()).bottom, by name because we build with older tools
            int bars = (Integer) Class.forName("android.view.WindowInsets$Type").getMethod("navigationBars").invoke(null);
            Object insets = WindowInsets.class.getMethod("getInsets", int.class).invoke(in, bars);
            b = insets.getClass().getField("bottom").getInt(insets);
        } catch (Exception e) { b = 0; }
        if (b != below) { below = b; requestLayout(); }
        return in;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = Math.round(board.height());
        if (w == 0) return;
        c.drawColor(board.theme.ink);
        String look = board.look();
        Bitmap b = pictures.get(look);
        if (b == null) {
            // Reuse the oldest picture's memory rather than asking for more
            if (pictures.size() >= 3) { Map.Entry<String, Bitmap> old = pictures.entrySet().iterator().next(); b = old.getValue(); pictures.remove(old.getKey()); }
            if (b == null || b.getWidth() != w || b.getHeight() != h) { b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.setHasAlpha(false); }
            pen.c = new Canvas(b); board.drawStill(pen); b.prepareToDraw();
            pictures.put(look, b);
        }
        c.drawBitmap(b, 0, 0, null);
        pen.c = c; board.drawLive(pen);
    }

    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); pictures.clear(); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int i = e.getActionIndex();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: requestUnbufferedDispatch(e); board.lift(); board.down(e.getPointerId(0), e.getX(), e.getY()); break;
            case MotionEvent.ACTION_POINTER_DOWN: board.down(e.getPointerId(i), e.getX(i), e.getY(i)); break;
            case MotionEvent.ACTION_MOVE: for (int k = 0; k < e.getPointerCount(); k++) board.move(e.getPointerId(k), e.getX(k), e.getY(k)); break;
            case MotionEvent.ACTION_POINTER_UP: case MotionEvent.ACTION_UP: board.up(e.getPointerId(i), e.getX(i), e.getY(i)); break;
            case MotionEvent.ACTION_CANCEL: board.lift(); break;
            default:
        }
        return true;
    }

    /** With a screen reader on, a finger explores and hears key names; lifting it types the key. */
    @Override public boolean onHoverEvent(MotionEvent e) {
        String name = board.nameAt(e.getX(), e.getY());
        if (e.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT) {
            if (name != null && e.getY() > 0 && e.getY() < getHeight()) { board.down(99, e.getX(), e.getY()); board.up(99, e.getX(), e.getY()); }
            heard = null;
        } else if (name != null && !name.equals(heard)) { heard = name; announceForAccessibility(name); }
        return true;
    }
}
