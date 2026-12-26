package tv.flow.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

/** Shows the painted scene, and moves what should move: snow, petals, fireflies, leaves, smoke and fireworks. */
class Weather extends View {
    static final int MANY = 90;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), plain = new Paint(Paint.FILTER_BITMAP_FLAG);
    final RectF box = new RectF();
    final float[][] bits = new float[MANY][5];
    Scene scene;
    Bitmap before;
    long changed;
    boolean moving = true, awake;

    Weather(Context context) {
        super(context);
        Random r = new Random(4);
        for (float[] b : bits) for (int i = 0; i < 5; i++) b[i] = r.nextFloat();
    }

    void show(Scene next) {
        before = scene == null ? null : scene.bitmap;
        scene = next;
        changed = SystemClock.uptimeMillis();
        invalidate();
    }

    void wake(boolean on) {
        awake = on;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        if (scene == null) return;
        long now = SystemClock.uptimeMillis();
        float in = (now - changed) / 1200f;
        plain.setAlpha(255);
        if (before != null && in < 1) {
            c.drawBitmap(before, 0, 0, plain);
            plain.setAlpha((int) (255 * in));
        } else before = null;
        c.drawBitmap(scene.bitmap, 0, 0, plain);
        if (moving) {
            float t = now % 86400000 / 1000f;
            smoke(c, t);
            if (scene.month == 12 && scene.day == 31 || scene.month == 1 && scene.day == 1 || scene.month == 7 && scene.day == 4) if (scene.night > .3f) fireworks(c, t);
            if (scene.season == 0) snow(c, t);
            else if (scene.season == 2) { if (scene.night > .2f) fireflies(c, t); else birds(c, t); }
            else fall(c, t);
        }
        if (awake && (moving || before != null)) postInvalidateDelayed(before != null ? 16 : 33);
    }

    static float wrap(float x) {
        return x - (float) Math.floor(x);
    }

    void smoke(Canvas c, float t) {
        
        for (int i = 0; i < 9; i++) {
            float a = wrap(t * .07f + i / 9f), u = scene.u;
            p.setColor(Scene.fade(Scene.mix(Color.WHITE, scene.light, .4f), .20f * (1 - a) * Math.min(1, a * 8)));
            c.drawCircle(scene.smokeX + (a * 24 + (float) Math.sin(a * 6 + t * .3f) * 5 * a) * u, scene.smokeY - a * 66 * u, (2 + 9 * a) * u, p);
        }
    }

    void snow(Canvas c, float t) {
        for (float[] b : bits) {
            float near = .35f + b[2], y = wrap(b[1] + t * .028f * near) * 1.04f - .02f, x = wrap(b[0] + .012f * (float) Math.sin(t * .5f * near + b[3] * 6.3f) + t * .004f * near);
            p.setColor(Scene.fade(Color.WHITE, .35f + .5f * b[4]));
            c.drawCircle(x * getWidth(), y * getHeight(), 3.4f * near * scene.u, p);
        }
    }

    void fall(Canvas c, float t) {
        for (int i = 0; i < 38; i++) {
            float[] b = bits[i];
            float near = .5f + b[2], y = wrap(b[1] + t * .03f * near) * 1.08f - .04f, x = wrap(b[0] + .03f * (float) Math.sin(t * .6f * near + b[3] * 6.3f) + t * .012f * near), s = (scene.season == 1 ? 7 : 10) * near * scene.u;
            p.setColor(Scene.fade(Scene.mix(scene.lit(0xff000000 | Scene.LEAF[scene.season][i % 3]), Color.WHITE, .12f), .9f));
            c.save();
            c.translate(x * getWidth(), y * getHeight());
            c.rotate(t * 50 * (b[4] - .5f) * 2 + b[3] * 360);
            c.scale(1, .35f + .65f * Math.abs((float) Math.sin(t * 1.3f * near + b[0] * 9)));
            box.set(-s, -s * .55f, s, s * .55f);
            c.drawOval(box, p);
            c.restore();
        }
    }

    void fireflies(Canvas c, float t) {
        for (int i = 0; i < 34; i++) {
            float[] b = bits[i];
            float x = b[0] + .04f * (float) Math.sin(t * .25f + b[2] * 9), y = .55f + b[1] * .38f + .03f * (float) Math.sin(t * .4f + b[3] * 9), glow = Math.max(0, (float) Math.sin(t * (.7f + b[4]) + b[2] * 20));
            p.setColor(Scene.fade(0xffe9ff9a, glow * .20f * scene.night));
            c.drawCircle(x * getWidth(), y * getHeight(), 13 * scene.u, p);
            p.setColor(Scene.fade(0xfffaffd0, glow * .95f * scene.night));
            c.drawCircle(x * getWidth(), y * getHeight(), 3 * scene.u, p);
        }
    }

    void birds(Canvas c, float t) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.4f * scene.u);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Scene.fade(0xff26324f, .6f));
        for (int i = 0; i < 6; i++) {
            float x = wrap(t * .006f + .02f * i + bits[i][0] * .03f) * 1.2f - .1f, y = .20f + bits[i][1] * .07f + .01f * (float) Math.sin(t * .4f + i), s = 11 * scene.u, up = (float) Math.sin(t * 5 + i * 2) * s * .5f;
            float px = x * getWidth(), py = y * getHeight();
            c.drawLine(px - s, py - up, px, py, p);
            c.drawLine(px, py, px + s, py - up, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    void fireworks(Canvas c, float t) {
        int[] colors = {0xffffd27a, 0xffff8aa8, 0xff8ad0ff, 0xffc9a0ff, 0xff9af0b8};
        for (int i = 0; i < 4; i++) {
            float turn = t / 3.2f + i * .27f, a = wrap(turn);
            float[] b = bits[Math.abs((int) turn * 13 + i * 7) % MANY];
            float x = (.12f + .76f * b[0]) * getWidth(), y = (.10f + .20f * b[1]) * getHeight(), far = (1 - (1 - a) * (1 - a)) * (110 + 90 * b[2]) * scene.u;
            for (int j = 0; j < 40; j++) {
                double angle = j * 2.39996;
                float out = far * (j % 3 == 0 ? .55f : 1);
                p.setColor(Scene.fade(colors[(i + j % 3) % 5], (1 - a) * scene.night));
                c.drawCircle(x + (float) Math.cos(angle) * out, y + (float) Math.sin(angle) * out + a * a * 60 * scene.u, 3.2f * (1 - a * .5f) * scene.u, p);
            }
        }
    }
}
