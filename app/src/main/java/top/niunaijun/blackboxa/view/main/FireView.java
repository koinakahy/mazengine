package top.niunaijun.blackboxa.view.main;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/** Animated fire background: dark red glow at the bottom with rising sparks. */
public class FireView extends View {
    private static final int N = 70;
    private final float[] x = new float[N], y = new float[N], sp = new float[N], sz = new float[N], ph = new float[N];
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bg = new Paint();
    private final Random r = new Random();
    private long last = 0;

    public FireView(Context c) {
        super(c);
        for (int i = 0; i < N; i++) respawn(i, true);
    }

    private void respawn(int i, boolean anywhere) {
        int w = Math.max(getWidth(), 1080), h = Math.max(getHeight(), 1920);
        x[i] = r.nextFloat() * w;
        y[i] = anywhere ? r.nextFloat() * h : h + r.nextFloat() * 200;
        sp[i] = 40 + r.nextFloat() * 140;
        sz[i] = 2 + r.nextFloat() * 5;
        ph[i] = r.nextFloat() * 6.28f;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        bg.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF050101, 0xFF150403, 0xFF3A0B04}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bg);
        float t = now / 1e9f;
        // flickering glow at the bottom
        float gr = h * (0.55f + 0.04f * (float) Math.sin(t * 3));
        bg.setShader(new RadialGradient(w / 2f, h, gr, 0x66FF4D1A, 0x00FF4D1A, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bg);
        for (int i = 0; i < N; i++) {
            y[i] -= sp[i] * dt;
            x[i] += (float) Math.sin(t * 1.5f + ph[i]) * 18 * dt;
            if (y[i] < -10) respawn(i, false);
            float k = Math.max(0f, Math.min(1f, y[i] / h));       // 1 at the bottom, 0 at the top
            int a = (int) (230 * k);
            int g = (int) (60 + 170 * (1 - k) * 0.6f + 40 * k);
            p.setColor((a << 24) | (255 << 16) | (Math.min(255, g + 60) << 8) | 20);
            c.drawCircle(x[i], y[i], sz[i] * (0.4f + k), p);
        }
        postInvalidateOnAnimation();
    }
}
