package com.maz.keyauth;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Vector-style icons drawn in code, so the library needs no extra drawable files. */
final class MazIcons {
    private MazIcons() {}

    private abstract static class Icon extends Drawable {
        protected final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void setAlpha(int a) { p.setAlpha(a); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Clipboard "paste" symbol. */
    static Drawable paste(final int color) {
        return new Icon() {
            @Override public void draw(Canvas c) {
                float w = getBounds().width(), h = getBounds().height();
                float s = Math.min(w, h);
                float l = getBounds().left + (w - s) / 2f, t = getBounds().top + (h - s) / 2f;
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.085f);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                // board
                RectF body = new RectF(l + s * 0.20f, t + s * 0.17f, l + s * 0.80f, t + s * 0.90f);
                c.drawRoundRect(body, s * 0.09f, s * 0.09f, p);
                // clip
                p.setStyle(Paint.Style.FILL);
                RectF clip = new RectF(l + s * 0.34f, t + s * 0.06f, l + s * 0.66f, t + s * 0.27f);
                c.drawRoundRect(clip, s * 0.07f, s * 0.07f, p);
                // lines
                p.setStyle(Paint.Style.STROKE);
                c.drawLine(l + s * 0.35f, t + s * 0.50f, l + s * 0.65f, t + s * 0.50f, p);
                c.drawLine(l + s * 0.35f, t + s * 0.70f, l + s * 0.58f, t + s * 0.70f, p);
            }
        };
    }

    /** Telegram paper-plane badge. */
    static Drawable telegram() {
        return new Icon() {
            private final Path plane = new Path();
            @Override public void draw(Canvas c) {
                float w = getBounds().width(), h = getBounds().height();
                float s = Math.min(w, h);
                float l = getBounds().left + (w - s) / 2f, t = getBounds().top + (h - s) / 2f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF229ED9);
                c.drawCircle(l + s / 2f, t + s / 2f, s / 2f, p);

                float k = s / 100f;
                plane.reset();
                plane.moveTo(l + 24 * k, t + 49 * k);
                plane.lineTo(l + 77 * k, t + 28 * k);
                plane.lineTo(l + 68 * k, t + 72 * k);
                plane.lineTo(l + 52 * k, t + 60 * k);
                plane.lineTo(l + 44 * k, t + 68 * k);
                plane.lineTo(l + 43 * k, t + 56 * k);
                plane.lineTo(l + 70 * k, t + 36 * k);
                plane.lineTo(l + 37 * k, t + 53 * k);
                plane.close();
                p.setColor(0xFFFFFFFF);
                c.drawPath(plane, p);
            }
        };
    }
}
