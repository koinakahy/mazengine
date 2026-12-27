package com.easyvictory.mods;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;

/** Simple colour wheel: angle = hue, distance from the centre = saturation (full brightness). */
public class ColorWheelView extends View {
    public interface Listener { void onColor(int rgb); }

    private final Paint huePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint satPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float hue = 0f, sat = 1f;
    private float cx, cy, radius;
    private Listener listener;

    public ColorWheelView(Context ctx) {
        super(ctx);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(4f);
        ringPaint.setColor(Color.WHITE);
        dotFill.setStyle(Paint.Style.FILL);
    }

    public void setListener(Listener l) { listener = l; }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        cx = w / 2f;
        cy = h / 2f;
        radius = Math.max(1f, Math.min(w, h) / 2f - 8f);
        huePaint.setShader(new SweepGradient(cx, cy, new int[]{
                0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000}, null));
        satPaint.setShader(new RadialGradient(cx, cy, radius, 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        c.drawCircle(cx, cy, radius, huePaint);
        c.drawCircle(cx, cy, radius, satPaint);
        double a = Math.toRadians(hue);
        float px = cx + (float) Math.cos(a) * sat * radius;
        float py = cy + (float) Math.sin(a) * sat * radius;
        dotFill.setColor(0xFF000000 | currentRgb());
        c.drawCircle(px, py, 14f, dotFill);
        c.drawCircle(px, py, 14f, ringPaint);
    }

    private int currentRgb() {
        return Color.HSVToColor(new float[]{hue, Math.max(0f, Math.min(1f, sat)), 1f}) & 0xFFFFFF;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            float dx = e.getX() - cx, dy = e.getY() - cy;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            sat = Math.min(1f, dist / radius);
            hue = (float) ((Math.toDegrees(Math.atan2(dy, dx)) + 360.0) % 360.0);
            invalidate();
            if (listener != null) listener.onColor(currentRgb());
            return true;
        }
        return act == MotionEvent.ACTION_UP;
    }
}
