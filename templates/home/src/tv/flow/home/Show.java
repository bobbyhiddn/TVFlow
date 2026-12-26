package tv.flow.home;

import android.graphics.*;
import java.util.Random;

/**
 * Something gentle is always happening on the lake, and it changes every hour.
 * Nothing is remembered between frames: each event is a function of time, so it can start anywhere and never drifts.
 */
class Show {
    static final String[] ALL = {"geese", "lanterns", "whale", "koi", "starlings", "balloons", "butterflies", "dragon", "jellyfish", "lotus"};
    static final float TAU = 6.2831853f;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final RectF box = new RectF();
    final float[] rnd = new float[1024];
    final Bitmap soft = Bitmap.createBitmap(128, 128, Bitmap.Config.ALPHA_8);
    volatile String wanted = "auto";
    volatile boolean behind;
    volatile long since;  // When the wanted event was chosen, so it begins at its beginning.
    Scene s;
    Canvas c;
    volatile int ahead;  // How many events were skipped with Next event.
    String event = "";
    long began, zero, entered, leaving;
    float strength;  // Goes down and up again when the event changes.
    float u, shore, dim;  // dim: how strongly things shine by themselves, from day (.35) to night (1).

    Show() {
        Random r = new Random(77);
        for (int i = 0; i < rnd.length; i++) rnd[i] = r.nextFloat();
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(new RadialGradient(64, 64, 64, new int[]{0xffffffff, 0x73ffffff, 0x1cffffff, 0x00ffffff}, new float[]{0, .28f, .62f, 1}, Shader.TileMode.CLAMP));
        new Canvas(soft).drawCircle(64, 64, 64, g);
    }

    /** The event for a turn. Every event gets its turn before one comes back, in a new order each round. */
    static String turn(long number) {
        int n = ALL.length;
        String[] order = round(number / n);
        if (order[0].equals(round(number / n - 1)[n - 1])) {  // Never the same one twice in a row.
            order[0] = order[1];
            order[1] = round(number / n - 1)[n - 1];
        }
        return order[(int) (number % n)];
    }

    static String[] round(long number) {
        Random r = new Random(number * 7919 + 5);
        String[] order = ALL.clone();
        for (int i = order.length - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            String kept = order[i];
            order[i] = order[j];
            order[j] = kept;
        }
        return order;
    }

    static long hour() {  // Hours on the clock here, which is not always a whole number of hours from GMT.
        long now = System.currentTimeMillis();
        return (now + java.util.TimeZone.getDefault().getOffset(now)) / 3600000;
    }

    /** What should be on now: the chosen event, or this hour's, moved on by the times Next event was pressed. */
    String due() {
        return wanted.equals("auto") ? turn(hour() + ahead) : wanted;
    }

    void begin(String next, long from) {
        event = next;
        began = zero = from;
        entered = System.currentTimeMillis();
        leaving = 0;
    }

    void draw(Canvas canvas, Scene scene) {
        c = canvas;
        s = scene;
        c.save();
        c.scale(c.getWidth() / 1920f, c.getHeight() / 1080f);
        u = 1;
        shore = 1080 * Scene.SHORE;
        dim = .38f + .62f * Math.max(s.night, s.low * .7f);
        long now = System.currentTimeMillis(), offset = java.util.TimeZone.getDefault().getOffset(now), start = since;
        if (wanted.equals("auto")) start = Math.max(since, (now + offset) / 3600000 * 3600000 - offset);
        String next = due();
        if (event.isEmpty()) begin(next, start);
        else if (!next.equals(event) || start != began) {  // The old one fades away before the new one begins.
            if (leaving == 0) leaving = now;
            if (now - leaving > 900) {
                begin(next, start);
                if (now - start < 5000) zero = now;
            }
        }
        strength = leaving > 0 ? 1 - held((now - leaving) / 900f) : held((now - entered) / 1600f);
        float t = Math.max(0, (now - zero) / 1000f);
        behind = event.equals("whale") || event.equals("balloons");
        switch (event) {
            case "geese": geese(t); break;
            case "lanterns": lanterns(t); break;
            case "whale": whales(t); break;
            case "koi": koi(t); break;
            case "starlings": starlings(t); break;
            case "balloons": balloons(t); break;
            case "butterflies": butterflies(t); break;
            case "dragon": dragon(t); break;
            case "jellyfish": jellyfish(t); break;
            case "lotus": lotus(t); break;
        }
        if (s.night > .5f && !behind) shootingStar(t);
        c.restore();
    }

    // --- Tools

    static float held(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }
    static float ease(float a, float b, float x) { return Scene.ease(a, b, x); }
    static float sin(float x) { return (float) Math.sin(x); }
    static float cos(float x) { return (float) Math.cos(x); }
    static float wrap(float x) { return x - (float) Math.floor(x); }
    float r(int i) { return rnd[i & 1023]; }

    static int hue(float h, float strong) {
        return Color.HSVToColor(new float[]{wrap(h) * 360, strong, 1});
    }

    int in(int color) {  // How a color looks in this light.
        return Scene.mix(Scene.times(color, Scene.mix(s.light, 0xffffff, .35f)), s.sky[3], .10f);
    }

    void glow(float x, float y, float size, int color, float strong) {
        if (strong <= .004f) return;
        p.setColor(Scene.fade(color, strong));
        box.set(x - size, y - size, x + size, y + size);
        c.drawBitmap(soft, null, box, p);
    }

    void line(float x, float y, float x2, float y2, float wide, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(wide);
        p.setColor(color);
        c.drawLine(x, y, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }

    void stroke(Path path, float wide, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(wide);
        p.setColor(color);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    void ring(float x, float y, float size, float wide, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(wide);
        p.setColor(color);
        box.set(x - size, y - size * .26f, x + size, y + size * .26f);
        c.drawOval(box, p);
        p.setStyle(Paint.Style.FILL);
    }

    void oval(float x, float y, float rx, float ry, int color) {
        p.setColor(color);
        box.set(x - rx, y - ry, x + rx, y + ry);
        c.drawOval(box, p);
    }

    interface Way {
        void at(float t, float[] out);
    }

    /** A body that follows its head: points an even distance apart along the way it came, however fast it goes. */
    float[][] spine(Way way, float t, int many, float apart) {
        float[][] all = new float[many][2];
        float[] old = new float[2], now = new float[2];
        way.at(t, old);
        all[0][0] = old[0];
        all[0][1] = old[1];
        float gone = 0, back = 0;
        int i = 1;
        for (int guard = 0; i < many && guard < 1400; guard++) {
            back += .03f;
            way.at(t - back, now);
            float dx = now[0] - old[0], dy = now[1] - old[1], l = (float) Math.sqrt(dx * dx + dy * dy);
            while (i < many && gone + l >= i * apart) {
                float k = l == 0 ? 0 : (i * apart - gone) / l;
                all[i][0] = old[0] + dx * k;
                all[i++][1] = old[1] + dy * k;
            }
            gone += l;
            old[0] = now[0];
            old[1] = now[1];
        }
        for (; i < many; i++) all[i] = all[i - 1].clone();
        return all;
    }

    void shootingStar(float t) {
        int turn = (int) (t / 23);
        float a = (t - turn * 23 - 6 * r(turn * 5)) / 1.3f;
        if (a < 0 || a > 1) return;
        float x = (300 + 1300 * r(turn * 7 + 1)) + a * 420, y = 60 + 170 * r(turn * 3 + 2) + a * 150;
        for (int i = 0; i < 22; i++) glow(x - i * 9, y - i * 3.2f, 7 - i * .26f, 0xffe6efff, (1 - i / 22f) * sin(a * 3.14f) * .8f);
    }

    // --- Geese: they fly in, land, dance together, and fly on.

    static final int FLOCK = 9, ACTS = 8;
    static final float ACT = 26, ARRIVE = 24, DANCE = ACT * ACTS, LEAVE = 26, PASS = ARRIVE + DANCE + LEAVE;

    /** Where goose i stands in a figure, on a round floor from -1 to 1. */
    void figure(int k, int i, float t, float[] at) {
        float n = i / (float) FLOCK, a = n * TAU, turn = t * .22f;
        switch (k % ACTS) {
            case 0: at[0] = cos(a + turn) * .72f; at[1] = sin(a + turn) * .72f; break;  // A ring
            case 1: {  // Two rings, one inside the other, turning apart
                boolean in = i % 3 == 0;
                float b = in ? i / 3 / 3f * TAU - turn * 1.7f : (i - i / 3 - 1) / 6f * TAU + turn;
                at[0] = cos(b) * (in ? .30f : .88f);
                at[1] = sin(b) * (in ? .30f : .88f);
                break;
            }
            case 2: { float b = a + turn * 1.3f; at[0] = sin(b) * .95f; at[1] = sin(b * 2) * .62f; break; }  // A figure of eight
            case 3: { float b = a + turn, v = sin(b); at[0] = v * v * v * .92f; at[1] = -(.8125f * cos(b) - .3125f * cos(2 * b) - .125f * cos(3 * b) - .0625f * cos(4 * b)) * .9f; break; }  // A heart
            case 4: at[0] = n * 2 - .89f; at[1] = sin(n * TAU + t * .7f) * .42f; break;  // A wave
            case 5: { float b = n * TAU * 1.6f + turn * 1.6f, far = .16f + .84f * n; at[0] = cos(b) * far; at[1] = sin(b) * far; break; }  // A spiral
            case 6: { float b = a + turn, far = .42f + .46f * cos(b * 3 + t * .35f); at[0] = cos(b) * far * 1.05f; at[1] = sin(b) * far * 1.05f; break; }  // A flower
            default: { int pair = i / 2; float b = pair / 5f * TAU + turn * .6f, w = t * 1.1f + (i % 2) * 3.14159f, near = i == 8 ? 0 : .17f; at[0] = cos(b) * .66f + cos(w) * near; at[1] = sin(b) * .66f + sin(w) * near; }  // Pairs, waltzing
        }
    }

    void floor(int i, float t, float[] at) {
        int k = Math.max(0, (int) (t / ACT));
        float into = t - k * ACT, change = ease(ACT - 7, ACT, into);
        figure(k, i, t, at);
        if (change > 0) {
            float x = at[0], y = at[1];
            figure(k + 1, i, t, at);
            at[0] = x + (at[0] - x) * change;
            at[1] = y + (at[1] - y) * change;
        }
    }

    final float[] spot = new float[2], spot2 = new float[2];

    float[] place(int i, float t, float[] out) {
        floor(i, Math.max(0, Math.min(t, DANCE - .01f)), out);
        float deep = out[1];
        out[0] = 960 + out[0] * 430 * (1 + .16f * deep);
        out[1] = 786 + deep * 48;
        return out;
    }

    void geese(float time) {
        int round = (int) (time / PASS);
        float t = time - round * PASS - ARRIVE;
        int way = round % 2 == 0 ? 1 : -1;
        float[][] at = new float[FLOCK][];
        Integer[] order = new Integer[FLOCK];
        for (int i = 0; i < FLOCK; i++) {
            order[i] = i;
            float[] now = place(i, t, spot), soon = place(i, t + .12f, spot2);
            float x = now[0], y = now[1], up = 0, fly = 0, face = soon[0] - now[0], late = (i + 1) / 2 * .55f;
            if (t < 0) {  // A V comes down from the sky.
                float a = ease(0, 1, held((t + ARRIVE - late * 1.2f) / (ARRIVE - 5.5f)));
                float row = (i + 1) / 2, fromX = 960 - way * (1250 + row * 95), fromY = 165 + row * 30 * (i % 2 == 0 ? 1 : -.55f);
                float glide = a * a * (3 - 2 * a);
                float x0 = fromX + (x - fromX) * a, y0 = fromY + (y - fromY) * glide * a;
                up = y - y0;
                x = x0;
                fly = 1 - ease(.93f, 1, a);
                face = way;
            } else if (t > DANCE) {  // They run on the water, and lift.
                float a = Math.max(0, t - DANCE - late) / (LEAVE - 6);
                x += way * (a * a * 1500 + a * 260);
                up = Math.max(0, a - .12f) * Math.max(0, a - .12f) * 760;
                fly = ease(0, .10f, a);
                face = a > 0 ? way : face;
            }
            at[i] = new float[]{x, y, up, fly, face};
        }
        java.util.Arrays.sort(order, (a, b) -> Float.compare(at[a][1], at[b][1]));
        if (t > 1 && t < DANCE) {  // Light on the water where they have been.
            for (int i = 0; i < FLOCK; i++) {
                int color = hue(.55f + i * .055f + t * .006f, .42f);
                for (int j = 1; j < 26; j++) {
                    float back = t - j * .16f;
                    if (back < 0) break;
                    float[] q = place(i, back, spot);
                    glow(q[0], q[1] + 5, 15 - j * .3f, color, .30f * (1 - j / 26f) * (.5f + .5f * dim));
                }
                for (int j = 0; j < 3; j++) {
                    float age = wrap(t * .4f + j / 3f + i * .13f), back = t - age * 2.5f;
                    if (back < 0) continue;
                    float[] q = place(i, back, spot);
                    ring(q[0], q[1] + 7, 14 + age * 48, 1.6f, Scene.fade(0xffffff, .34f * (1 - age)));
                }
            }
        }
        for (int i : order) {
            float[] g = at[i];
            float into = t % ACT, beat = t > 0 && t < DANCE ? 1 : 0, wave = sin(t * 1.25f - i * .7f);
            float hop = beat * Math.max(0, sin(held((into - ACT + 6.4f - i * .28f) / 1.5f) * 3.14159f)) * 46;  // They leap one by one as the figure changes.
            float open = beat * (.12f + .55f * Math.max(0, wave) * ease(4, 9, into)) + hop / 60;
            float size = 37 * (1 + (g[1] - 786) / 48 * .15f) * (1 - .32f * held(g[2] / 620));
            float speed = Math.abs(g[4]), dir = g[4] >= 0 ? 1 : -1, slim = g[3] > .1f || t < 0 || t > DANCE ? 1 : .35f + .65f * held(speed / 1.1f);  // Turning shows them from the front.
            float y = g[1] - g[2] - hop;
            int color = hue(.55f + i * .055f + t * .006f, .34f);
            if (g[2] + hop < 220) {  // Their mirror image on the water.
                c.save();
                c.translate(g[0], g[1] + 9 + (g[2] + hop) * .8f);
                c.scale(size * dir * slim, -size * .72f);
                goose(t * 1.0f + i, open, g[3], wave * beat, color, .26f * (1 - held((g[2] + hop) / 220)));
                c.restore();
            }
            glow(g[0], y - size * .5f, size * 2.7f, color, .30f * dim + hop * .006f);
            c.save();
            c.translate(g[0], y);
            c.scale(size * dir * slim, size);
            goose(t + i, open, g[3], wave * beat, color, 1);
            c.restore();
            if (hop > 2) for (int j = 0; j < 9; j++) {
                float a = r(i * 31 + j) * TAU + t, far = 24 + hop * (.5f + r(j + i));
                glow(g[0] + cos(a) * far, y - 20 + sin(a) * far * .7f, 5, Scene.mix(color, 0xffffff, .5f), hop / 46 * .9f);
            }
        }
    }

    /** One goose of size 1, facing right, with its feet at 0. open: wings raised. fly: 0 swims, 1 flies. */
    void goose(float t, float open, float fly, float bow, int color, float solid) {
        int white = Scene.fade(Scene.mix(in(0xffffff), color, .16f), solid), shade = Scene.fade(Scene.mix(in(0xb9c0dc), color, .30f), solid), beak = Scene.fade(in(0xffa640), solid);
        float flap = sin(t * 7.5f);
        wing(t, open, fly, flap * .8f - .15f, shade, true);
        Path body = new Path();
        body.moveTo(-1.02f, -.44f + .18f * fly);
        body.cubicTo(-.75f, -.10f, -.45f, .16f, .10f, .13f);
        body.cubicTo(.55f, .11f, .86f, -.12f, .74f, -.42f);
        body.cubicTo(.60f, -.66f, .10f, -.62f, -.25f, -.50f);
        body.cubicTo(-.55f, -.42f, -.80f, -.40f, -1.02f, -.44f + .18f * fly);
        body.close();
        p.setColor(white);
        c.drawPath(body, p);
        float hx = .80f + .70f * fly + .10f * bow, hy = -1.30f + .92f * fly + .16f * Math.max(0, bow);
        Path neck = new Path();
        neck.moveTo(.55f, -.32f);
        neck.cubicTo(1.02f + .1f * fly, -.52f, .42f + .6f * fly, -.92f + .5f * fly, hx - .04f, hy);
        stroke(neck, .21f, white);
        oval(hx + .03f, hy, .17f, .135f, white);
        Path bill = new Path();
        bill.moveTo(hx + .15f, hy - .08f);
        bill.quadTo(hx + .30f, hy - .03f, hx + .44f, hy + .05f);
        bill.quadTo(hx + .28f, hy + .09f, hx + .14f, hy + .07f);
        bill.close();
        p.setColor(beak);
        c.drawPath(bill, p);
        oval(hx + .07f, hy - .035f, .028f, .028f, Scene.fade(0x1c2036, solid));
        wing(t, open, fly, flap, white, false);
        if (fly < .1f && open < .2f) {  // Folded feathers.
            Path fold = new Path();
            fold.moveTo(.32f, -.40f);
            fold.cubicTo(.10f, -.02f, -.45f, -.05f, -.92f, -.42f);
            stroke(fold, .045f, shade);
        }
    }

    void wing(float t, float open, float fly, float flap, int color, boolean far) {
        float lift = Math.max(open, fly);
        if (lift < .06f) return;
        float angle = fly > .1f ? -1.5f * flap * fly - .1f : -1.25f - .35f * open + (far ? .28f : 0), len = (.55f + .85f * lift);
        float ex = -.05f + cos(angle + .5f) * len * .55f - (fly > .1f ? .05f : .25f), ey = -.42f + sin(angle + .2f) * len * .55f, tx = ex + cos(angle * 1.15f - .5f) * -len * .55f - .15f, ty = ey + sin(angle * 1.15f) * len * .62f;
        Path w = new Path();
        w.moveTo(.38f, -.46f);
        w.quadTo(ex + .28f, ey - .05f, tx, ty);
        for (int i = 1; i <= 5; i++) {  // Feather tips
            float k = i / 5f, x = tx + (-.62f - tx) * k, y = ty + (-.40f - ty) * k;
            w.quadTo(x - .10f, y + .02f, x + .035f, y + .07f);
        }
        w.close();
        p.setColor(color);
        c.drawPath(w, p);
    }

    // --- Paper lanterns rise from the cabin.

    void lanterns(float t) {
        int many = 34;
        for (int i = 0; i < many; i++) {
            float life = 78 + 34 * r(i), a = wrap(t / life + r(i + 100)), birth = t - a * life;
            if (birth < -20 && t < 20) a = Math.min(a, .2f + t * .01f + a * .5f);
            float deep = .35f + .65f * r(i + 200), start = s.w == 0 ? 960 : s.house() * 1920;
            float x = start + (r(i + 300) - .5f) * 340 * deep + (r(i + 400) - .42f) * 1500 * a + sin(t * .35f + i) * 16 * deep, y = shore - 12 - (float) Math.pow(a, .92) * 760 * (.72f + .28f * deep);
            float size = 23 * deep * (1 - .25f * a), show = ease(0, .04f, a) * (1 - ease(.86f, 1, a)), flick = .86f + .14f * sin(t * 6 + i * 3) * sin(t * 3.7f + i);
            glow(x, y, size * 4.2f, 0xffff9a3d, .42f * show * dim * flick);
            c.save();
            c.translate(x, y);
            c.rotate(sin(t * .7f + i * 2) * 5);
            Path body = new Path();
            body.moveTo(-size * .52f, size * .62f);
            body.cubicTo(-size * .85f, -size * .2f, -size * .75f, -size, 0, -size);
            body.cubicTo(size * .75f, -size, size * .85f, -size * .2f, size * .52f, size * .62f);
            body.close();
            p.setColor(0xff000000);
            p.setShader(new RadialGradient(0, size * .5f, size * 1.7f, new int[]{Scene.fade(0xfff3c4, show), Scene.fade(0xffb04e, show * .96f), Scene.fade(0xd9552b, show * .92f)}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
            c.drawPath(body, p);
            p.setShader(null);
            for (int k = -1; k <= 1; k++) {
                Path rib = new Path();
                rib.moveTo(k * size * .30f, size * .62f);
                rib.quadTo(k * size * .62f, -size * .3f, k * size * .12f, -size);
                stroke(rib, Math.max(.6f, size * .035f), Scene.fade(0x9a3a1c, .35f * show));
            }
            glow(0, size * .55f, size * .7f, 0xfffff2c0, show * flick);
            c.restore();
        }
    }

    // --- A whale made of stars swims behind the mountains, with her calf.

    void whales(float t) {
        float loop = 190, a = wrap(t / loop + .16f);
        int way = (int) (t / loop + .16f) % 2 == 0 ? 1 : -1;
        float x = 960 + way * (a - .5f) * 3000, y = 250 + sin(t * .05f) * 40;
        whale(x, y, 330, way, t, 0);
        whale(x - way * 330 + way * sin(t * .13f) * 60, y + 92 + sin(t * .21f) * 26, 135, way, t * 1.35f + 4, 300);
    }

    void whale(float x, float y, float size, int way, float t, int seed) {
        c.save();
        c.translate(x, y);
        c.rotate(way * sin(t * .22f) * 5);
        c.scale(way, 1);
        int bright = Scene.mix(0xa9d4ff, s.sky[4], .25f), deep = Scene.mix(0x3c5fc4, s.sky[1], .30f);
        float solid = .50f + .28f * dim;
        glow(0, 0, size * 1.7f, bright, .13f + .10f * dim);
        int n = 40;
        float[] mx = new float[n + 1], my = new float[n + 1], up = new float[n + 1], low = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float k = (float) Math.pow(i / (float) n, 1.7);  // 0 is the nose, 1 the tail. Closer together where it is round.
            mx[i] = size * (.95f - 1.9f * k);
            my[i] = sin(t * .85f - k * 3.2f) * size * .15f * k * k;
            up[i] = size * .25f * (float) Math.pow(Math.sin(Math.PI * Math.pow(k, .55)), .75) * (1 - .30f * k) + size * .022f * ease(.5f, 1, k);
            low[i] = size * .30f * (float) Math.pow(Math.sin(Math.PI * Math.pow(k, .50)), .70) * (1 - .45f * k) + size * .022f * ease(.5f, 1, k);
        }
        Path body = new Path();
        body.moveTo(mx[0], my[0]);
        for (int i = 0; i <= n; i++) body.lineTo(mx[i], my[i] - up[i]);
        for (int i = n; i >= 0; i--) body.lineTo(mx[i], my[i] + low[i]);
        body.close();
        flipper(size * .30f, size * .13f, size * .58f, .95f + .32f * sin(t * .55f), deep, solid * .8f);
        p.setColor(0xff000000);
        p.setShader(new LinearGradient(0, -size * .28f, 0, size * .32f, new int[]{Scene.fade(deep, solid), Scene.fade(Scene.mix(deep, bright, .45f), solid * .9f), Scene.fade(bright, solid * .75f)}, null, Shader.TileMode.CLAMP));
        c.drawPath(body, p);
        p.setShader(null);
        float tx = mx[n], ty = my[n], bend = cos(t * .85f - 3.2f) * .55f;  // The tail
        for (int side = -1; side <= 1; side += 2) {
            c.save();
            c.translate(tx + size * .03f, ty);
            c.rotate((float) Math.toDegrees(-bend * .5f));
            Path fluke = new Path();
            fluke.moveTo(size * .05f, 0);
            fluke.cubicTo(-size * .10f, side * size * .05f, -size * .16f, side * size * (.16f + .05f * bend), -size * .36f, side * size * (.25f + .06f * bend));
            fluke.cubicTo(-size * .30f, side * size * .13f, -size * .24f, side * size * .05f, -size * .17f, 0);
            fluke.close();
            p.setColor(Scene.fade(Scene.mix(deep, bright, .3f), solid));
            c.drawPath(fluke, p);
            c.restore();
        }
        for (int j = 0; j < 7; j++) {  // Lines along the throat
            Path groove = new Path();
            for (int i = 2; i <= 24; i++) {
                float gy = my[i] + low[i] * (.42f + j * .085f);
                if (i == 2) groove.moveTo(mx[i], gy); else groove.lineTo(mx[i], gy);
            }
            stroke(groove, size * .005f, Scene.fade(0xffffff, .20f));
        }
        flipper(size * .38f, size * .14f, size * .60f, 1.15f + .36f * sin(t * .55f + .5f), Scene.mix(deep, bright, .35f), solid);
        for (int i = 0; i < 70; i++) {  // Stars inside, and a few that drift off behind
            int k = 1 + (int) (r(seed + i) * (n - 2));
            float v = r(seed + i + 200) * 2 - 1, sy = my[k] + (v < 0 ? v * up[k] : v * low[k]) * .86f, tw = .35f + .65f * Math.abs(sin(t * (.4f + r(i)) + i));
            glow(mx[k], sy, size * (.008f + .020f * r(i + 400)), 0xffffffff, tw * .9f);
        }
        for (int i = 0; i < 34; i++) {
            float a = wrap(t * .035f + r(seed + i + 500));
            glow(tx - a * size * 1.5f, ty + (r(i + 600) - .5f) * size * (.2f + a * .7f), size * .022f, bright, (1 - a) * .65f * ease(0, .1f, a));
        }
        oval(size * .66f, size * .035f, size * .014f, size * .014f, Scene.fade(0x0c1430, .8f));
        glow(size * .665f, size * .03f, size * .012f, 0xffffffff, .9f);
        c.restore();
    }

    void flipper(float x, float y, float len, float angle, int color, float solid) {
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.toDegrees(angle));
        Path f = new Path();
        f.moveTo(-len * .06f, 0);
        f.cubicTo(-len * .02f, -len * .15f, len * .5f, -len * .16f, len, len * .16f);
        f.cubicTo(len * .7f, len * .15f, len * .02f, len * .18f, -len * .06f, 0);
        f.close();
        p.setColor(Scene.fade(color, solid));
        c.drawPath(f, p);
        c.restore();
    }

    // --- Glowing koi under the water.

    void path(int i, float t, float[] out) {
        float a = t * (.105f + .03f * r(i)) + r(i + 20) * TAU, wobble = sin(t * .13f + i * 1.7f);
        float x = cos(a) * (.55f + .35f * r(i + 40)) + .22f * cos(a * 2.3f + i) + .08f * wobble, z = sin(a * (i % 2 == 0 ? 1 : -1)) * .62f + .26f * sin(a * 1.7f + i * 2);
        out[1] = 802 + z * 74;
        out[0] = 960 + x * 640 * (.80f + (out[1] - 730) / 520);
    }

    void koi(float t) {
        int[] colors = {0xff7a2f, 0xffffff, 0xffb52e, 0xff5146, 0xfff0d8, 0xffd05a, 0xff8a5c, 0xc9b6ff};
        for (int i = 0; i < 9; i++) {
            float size = 58 + 34 * r(i + 60);
            int color = in(colors[i % 8]);
            int fish = i;
            path(i, t, spot);
            float near = .66f + (spot[1] - 730) / 210;
            size *= near;
            float[][] spine = spine((when, out) -> path(fish, when, out), t, 15, size / 11);
            glow(spine[5][0], spine[5][1], size * 1.5f, color, .24f + .22f * dim);
            Path body = new Path(), left = new Path();
            float[][] edge = new float[30][2];
            for (int j = 0; j < 15; j++) {
                float[] a = spine[Math.max(0, j - 1)], b = spine[Math.min(14, j + 1)];
                float dx = a[0] - b[0], dy = (a[1] - b[1]) * 2.4f, l = (float) Math.sqrt(dx * dx + dy * dy) + .001f, k = j / 14f;
                float wide = size * .17f * (float) Math.pow(Math.sin(Math.PI * Math.pow(k * .93f + .05f, .62)), .8), sway = sin(t * 5.2f - j * .55f + i) * size * .05f * k;
                float nx = -dy / l, ny = dx / l / 2.4f;
                edge[j] = new float[]{spine[j][0] + nx * (wide + sway), spine[j][1] + ny * (wide + sway)};
                edge[29 - j] = new float[]{spine[j][0] - nx * (wide - sway), spine[j][1] - ny * (wide - sway)};
            }
            body.moveTo(edge[0][0], edge[0][1]);
            for (int j = 1; j < 30; j++) body.lineTo(edge[j][0], edge[j][1]);
            body.close();
            for (int side = -1; side <= 1; side += 2) {  // Fins, then a tail like silk
                fin(spine[3], spine[5], size * .34f, side * (1.0f + .25f * sin(t * 2.6f + i)), color, .55f);
                fin(spine[13], spine[14], size * .52f, side * (.34f + .16f * sin(t * 5.2f - 7.7f + i)), color, .62f);
            }
            p.setColor(Scene.fade(Scene.mix(color, 0xffffff, .12f), .92f));
            c.drawPath(body, p);
            for (int j = 2; j < 12; j += 3) if (r(i * 9 + j) > .3f) {  // Patches
                int patch = in(i % 2 == 0 ? 0xffffff : 0xff6a2a);
                float w = size * .10f * (.6f + r(i * 5 + j));
                oval(spine[j][0], spine[j][1], w, w * .42f, Scene.fade(patch, .85f));
            }
            float wake = wrap(t * .33f + r(i + 80));
            int j = Math.min(14, (int) (wake * 14));
            ring(spine[j][0], spine[j][1], 10 + wake * 60 * near, 1.5f, Scene.fade(0xffffff, .22f * (1 - wake)));
        }
        for (int i = 0; i < 9; i++) {  // Lily pads, with a light on some of them
            float x = 960 + (r(i + 90) - .5f) * 1250, y = 748 + r(i + 110) * 96, w = (18 + 16 * r(i + 120)) * (.6f + (y - 740) / 150), bob = sin(t * .8f + i) * 1.4f;
            oval(x, y + bob, w, w * .27f, Scene.fade(Scene.mix(in(0x4f8f5a), s.sky[5], .25f), .95f));
            if (i % 3 != 0) continue;
            int petal = in(0xffc4dd);
            glow(x, y - 5 + bob, w * 1.3f, 0xffffc4dd, .35f * dim);
            for (int k = 0; k < 7; k++) {
                float a = k / 7f * TAU;
                oval(x + cos(a) * w * .24f, y - 6 + bob + sin(a) * w * .09f, w * .17f, w * .15f, Scene.fade(Scene.mix(petal, 0xffffff, k % 2 * .35f), .96f));
            }
            glow(x, y - 7 + bob, w * .22f, 0xffffe28a, 1);
        }
    }

    void fin(float[] root, float[] back, float len, float angle, int color, float solid) {
        float dx = back[0] - root[0], dy = (back[1] - root[1]) * 2.4f, a = (float) Math.atan2(dy, dx) + angle;
        float tx = root[0] + cos(a) * len, ty = root[1] + sin(a) * len / 2.4f, b = a - angle * .75f;
        Path f = new Path();
        f.moveTo(root[0], root[1]);
        f.quadTo(root[0] + cos(a + .4f * angle) * len * .7f, root[1] + sin(a + .4f * angle) * len * .7f / 2.4f, tx, ty);
        f.quadTo(root[0] + cos(b) * len * .75f, root[1] + sin(b) * len * .75f / 2.4f, root[0] + dx * .5f, root[1] + dy * .2f);
        f.close();
        p.setColor(Scene.fade(Scene.mix(color, 0xffffff, .4f), solid));
        c.drawPath(f, p);
    }

    // --- Starlings that draw shapes in the sky.

    static final int BIRDS = 640;
    final float[] swarm = new float[BIRDS * 2];

    void shape(int k, int i, float t, float[] out) {
        float a = r(i) * TAU, b = r(i + 333), n = i / (float) BIRDS;
        switch (k % 6) {
            case 0: { float far = (float) Math.sqrt(b), w = a + t * .5f * (1.3f - far); out[0] = cos(w) * far * 1.25f; out[1] = sin(w) * far * .55f + .22f * sin(out[0] * 3 + t * .8f); break; }  // A swirling cloud
            case 1: { float v = sin(a), far = .55f + .45f * (float) Math.sqrt(b); out[0] = v * v * v * far * 1.05f; out[1] = -(.8125f * cos(a) - .3125f * cos(2 * a) - .125f * cos(3 * a) - .0625f * cos(4 * a)) * far; break; }  // A heart
            case 2: { float x = n * 2 - 1; out[0] = x * 1.55f; out[1] = .42f * sin(x * 4 + t * .7f) + (b - .5f) * .34f * (1.1f - Math.abs(x)); break; }  // A ribbon
            case 3: { float wing = n * 2 - 1, w = Math.abs(wing); out[0] = wing * 1.35f; out[1] = -.62f * w + .50f * w * w * (1 + .8f * sin(t * 1.4f)) + (b - .5f) * .26f * (1.15f - w) + (w < .1f ? (b - .5f) * .8f : 0) + .2f; break; }  // One great bird
            case 4: { float w = n * TAU * 3 + t * .35f, far = .12f + .95f * n; out[0] = cos(w) * far + (b - .5f) * .12f; out[1] = sin(w) * far * .62f + (r(i + 77) - .5f) * .12f; break; }  // A galaxy
            default: { out[0] = sin(a + t * .25f) * 1.35f + (b - .5f) * .2f; out[1] = sin(2 * (a + t * .25f)) * .52f + (r(i + 55) - .5f) * .2f; }  // Forever
        }
    }

    void starlings(float t) {
        float act = 22;
        int k = (int) (t / act);
        float cx = 980 + sin(t * .045f) * 300, cy = 262 + sin(t * .071f) * 50, size = 215;
        for (int i = 0; i < BIRDS; i++) {
            float late = r(i + 700) * 3, change = ease(act - 8 + late, act - 3 + late, t - k * act);
            shape(k, i, t, spot);
            float x = spot[0], y = spot[1];
            if (change > 0) {
                shape(k + 1, i, t, spot2);
                x += (spot2[0] - x) * change;
                y += (spot2[1] - y) * change;
                float loose = sin(change * 3.14159f) * .34f;  // They scatter a little on the way.
                x += sin(t * 1.3f + i) * loose;
                y += cos(t * 1.1f + i * 1.7f) * loose * .6f;
            }
            swarm[i * 2] = cx + (x + .035f * sin(t * 2.1f + i * 2.3f)) * size;
            swarm[i * 2 + 1] = cy + (y + .035f * cos(t * 1.8f + i * 1.9f)) * size;
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        boolean light = s.night > .4f || s.low > .8f;
        if (light) for (int j = 0; j < 4; j++) {
            p.setStrokeWidth(j == 0 ? 11 : 3.4f);
            for (int part = 0; part < 4; part++) {
                p.setColor(Scene.fade(j == 0 ? hue(.10f + part * .17f + t * .004f, .55f) : 0xfff3dc, j == 0 ? .16f : j == 1 ? .9f : 0));
                if (j < 2) c.drawPoints(swarm, part * BIRDS / 2, BIRDS / 2, p);
            }
        } else for (int i = 0; i < BIRDS; i++) {
            float x = swarm[i * 2], y = swarm[i * 2 + 1], w = 3.2f + 2.4f * r(i), f = sin(t * 9 + i * 1.3f) * w * .7f;
            line(x - w, y - f, x, y, 1.7f, Scene.fade(s.sky[5], .82f));
            line(x, y, x + w, y - f, 1.7f, Scene.fade(s.sky[5], .82f));
        }
    }

    // --- Hot-air balloons.

    void balloons(float t) {
        int[][] cloth = {{0xe8574a, 0xffe3b0, 0xf2a03d}, {0x6a5acd, 0xe9dcff, 0xb08df0}, {0x2f9c95, 0xf6f1d5, 0x86d3b8}, {0xf07ba5, 0xfff0f3, 0xffc27a}, {0x3f78c9, 0xffffff, 0xffcf5a}, {0xd9793a, 0xfff2cf, 0x9d4a6c}, {0xc9a13a, 0xfff8e1, 0x5d4a94}};
        for (int i = 0; i < 7; i++) {
            float deep = .30f + .70f * ((i * 3 % 7) / 6f), pace = 230 / (.5f + deep), a = wrap(t / pace + r(i + 9) + i * .143f);
            float x = -140 + a * 2200, y = 420 - 290 * r(i + 30) - 60 * sin(a * 3.14159f) + sin(t * .16f + i * 2) * 16, size = 84 * deep;
            balloon(x, y, size, cloth[i], t * .11f + i, t, i, (1 - deep) * .5f);
        }
    }

    void balloon(float x, float y, float size, int[] cloth, float spin, float t, int i, float haze) {
        float fire = Math.max(0, sin(t * .5f + i * 1.9f) - .55f) * 2.2f * (.85f + .15f * sin(t * 31)), sway = sin(t * .4f + i) * 2.5f;
        glow(x, y, size * 2.1f, 0xffffb060, (.10f + .5f * fire) * dim * .8f);
        c.save();
        c.translate(x, y);
        c.rotate(sway);
        int gores = 16;
        for (int g = 0; g < gores; g++) {
            float a = (g / (float) gores) * TAU + spin, b = a + TAU / gores;
            float mid = cos((a + b) / 2);
            if (mid <= -.12f) continue;  // On the far side
            Path strip = new Path();
            for (int j = 0; j <= 14; j++) { float k = j / 14f, w = girth(k) * size; if (j == 0) strip.moveTo(sin(a) * w, high(k) * size); else strip.lineTo(sin(a) * w, high(k) * size); }
            for (int j = 14; j >= 0; j--) { float k = j / 14f, w = girth(k) * size; strip.lineTo(sin(b) * w, high(k) * size); }
            strip.close();
            float shine = held(.55f + .45f * sin((a + b) / 2) * s.side + .15f);
            int color = Scene.times(cloth[g % 4 == 0 ? 2 : g % 2], Scene.mix(Scene.mix(s.dim, 0xffffff, .12f), Scene.mix(s.light, 0xffffff, .3f), shine));
            color = Scene.mix(color, 0xffd890, held(fire) * .45f * dim);
            p.setColor(Scene.fade(Scene.mix(color, s.sky[3], haze), 1));
            c.drawPath(strip, p);
        }
        int rope = Scene.fade(Scene.mix(in(0x4a3a38), s.sky[3], haze), .9f);
        for (int k = -1; k <= 1; k++) line(k * size * .20f, size * 1.02f, k * size * .13f, size * 1.42f, Math.max(.7f, size * .012f), rope);
        p.setColor(rope);
        Path basket = new Path();
        basket.moveTo(-size * .17f, size * 1.42f);
        basket.cubicTo(-size * .16f, size * 1.74f, size * .16f, size * 1.74f, size * .17f, size * 1.42f);
        basket.quadTo(0, size * 1.47f, -size * .17f, size * 1.42f);
        c.drawPath(basket, p);
        if (fire > 0) glow(0, size * 1.18f, size * .34f, 0xffffe2a0, held(fire));
        c.restore();
    }

    static float high(float k) { return -1 + 2.02f * k; }

    static float girth(float k) {
        return k < .42f ? (float) Math.sin(Math.acos(1 - k / .42f)) * .86f : .20f + .66f * (1 - ease(.42f, 1.06f, k));
    }

    // --- Butterflies: a ribbon of light that winds along the shore, bursts, and gathers again.

    void butterflies(float t) {
        for (int i = 0; i < 74; i++) {
            float n = i / 74f, act = 34, into = wrap(t / act), burst = ease(.55f, .66f, into) * (1 - ease(.84f, .98f, into)), w = t * .20f - n * 2.1f;
            float x = 960 + 700 * sin(w) + 90 * sin(w * 2.7f + 1), y = 505 + 120 * sin(w * 1.63f + .7f) + 40 * cos(w * 3.1f);
            float a = r(i) * TAU + t * .16f * (r(i + 9) > .5f ? 1 : -1), far = 130 + 360 * r(i + 60);
            x += burst * cos(a) * far * 1.5f + sin(t * 1.1f + i * 2.1f) * (26 + 20 * r(i + 5));
            y += burst * (sin(a) * far * .62f - 60) + cos(t * 1.4f + i * 1.3f) * (20 + 18 * r(i + 6));
            float size = 13 + 15 * r(i + 30), beat = .30f + .70f * Math.abs(sin(t * (4.2f + 2 * r(i + 3)) + i)), tilt = sin(t * .9f + i) * 34 + (i % 2 == 0 ? 18 : -18);
            int color = hue(.52f + .44f * wrap(n * 1.4f + t * .008f), .58f), pale = Scene.mix(color, 0xffffff, .55f);
            glow(x, y, size * 2.7f, color, .34f * (.35f + .65f * dim));
            for (int j = 1; j < 4; j++) glow(x - cos(w) * j * 9 + sin(t * 3 + i + j) * 4, y + j * 9, 3.6f - j * .7f, pale, .50f - j * .12f);
            c.save();
            c.translate(x, y);
            c.rotate(tilt);
            for (int side = -1; side <= 1; side += 2) {
                c.save();
                c.scale(side * beat * size, size);
                Path wing = new Path();
                wing.moveTo(.04f, .05f);
                wing.cubicTo(.30f, -.85f, 1.05f, -1.12f, 1.12f, -.62f);
                wing.cubicTo(1.16f, -.22f, .62f, .06f, .06f, .10f);
                wing.cubicTo(.62f, .06f, .92f, .38f, .74f, .70f);
                wing.cubicTo(.58f, .98f, .20f, .62f, .04f, .14f);
                p.setColor(Scene.fade(color, .92f));
                c.drawPath(wing, p);
                oval(.78f, -.58f, .20f, .22f, Scene.fade(0xffffff, .62f));
                oval(.50f, .44f, .15f, .17f, Scene.fade(0xffffff, .52f));
                oval(.40f, -.30f, .24f, .20f, Scene.fade(pale, .60f));
                c.restore();
            }
            line(0, -size * .34f, 0, size * .42f, size * .12f, Scene.fade(Scene.mix(s.sky[5], color, .2f), 1));
            c.restore();
        }
    }

    // --- Threads: many soft lines, sent to the graphics chip in one go. Width and color can change along each.

    final float[] lx = new float[160], ly = new float[160], lw = new float[160], mesh = new float[2 * 24000];
    final int[] lc = new int[160], tint = new int[24000];
    final short[] order = new short[6 * 18000];
    int dots, corners;

    /** Adds the line in lx, ly, lw (half its width) and lc, with n points. */
    void thread(int n) {
        if (android.os.Build.VERSION.SDK_INT < 29) {  // Older Androids cannot draw a mesh here.
            for (int from = 0; from < n - 1; from += 8) {
                int to = Math.min(n - 1, from + 8), mid = (from + to) / 2;
                if (lc[mid] >>> 24 < 6) continue;
                Path path = new Path();
                path.moveTo(lx[from], ly[from]);
                for (int i = from + 1; i <= to; i++) path.lineTo(lx[i], ly[i]);
                stroke(path, lw[mid] * 2, lc[mid]);
            }
            return;
        }
        if (dots + n * 4 > tint.length) return;
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            float dx = lx[b] - lx[a], dy = ly[b] - ly[a], l = (float) Math.sqrt(dx * dx + dy * dy) + .001f, ox = -dy / l, oy = dx / l;
            for (int k = 0; k < 4; k++) {  // Clear at both edges, so it looks smooth.
                float off = k == 0 ? -lw[i] - .8f : k == 1 ? -lw[i] * .5f : k == 2 ? lw[i] * .5f : lw[i] + .8f;
                mesh[dots * 2] = lx[i] + ox * off;
                mesh[dots * 2 + 1] = ly[i] + oy * off;
                tint[dots] = k == 0 || k == 3 ? lc[i] & 0xffffff : lc[i];
                if (i < n - 1 && k < 3 && (lc[i] >>> 24 > 2 || lc[i + 1] >>> 24 > 2)) {
                    order[corners++] = (short) dots;
                    order[corners++] = (short) (dots + 1);
                    order[corners++] = (short) (dots + 4);
                    order[corners++] = (short) (dots + 1);
                    order[corners++] = (short) (dots + 5);
                    order[corners++] = (short) (dots + 4);
                }
                dots++;
            }
        }
    }

    void sew() {
        p.setColor(0xffffffff);
        if (corners > 0) c.drawVertices(Canvas.VertexMode.TRIANGLES, dots * 2, mesh, 0, null, 0, tint, 0, order, 0, corners, p);
        dots = corners = 0;
    }

    // --- A dragon of brush strokes and silk, in the colors of the season.

    static final int[][] SILK = {  // Shadow, body, light, mane
        {0x2f4f8f, 0x86b8ea, 0xf4fbff, 0xd5d0ff}, {0x7c3d6c, 0xe58fb4, 0xfff1f5, 0xb9dcae}, {0x0e4f5c, 0x3aa796, 0xfdf3c4, 0xf0c358}, {0x5a1722, 0xc6452c, 0xffd596, 0xf0a23a}};
    static final int BODY = 100, STRANDS = 22;

    void trail(float t, float[] out) {
        float a = t * .13f, tilt = .7f * sin(t * .031f);  // A wide figure of eight: no turn is sharper than its body can bend.
        out[0] = 960 + 720 * sin(a);
        out[1] = 345 + 165 * sin(2 * a + tilt);
    }

    static float girthOf(float k) {
        return 25 * (.50f + .50f * ease(0, .16f, k)) * (float) Math.pow(Math.max(0, 1 - k), .62);
    }

    void dragon(float t) {
        int n = 150;
        int[] silk = SILK[s.season];
        int deep = in(silk[0]), mid = in(silk[1]), pale = in(silk[2]), mane = in(silk[3]);
        float[][] at = spine(this::trail, t, n, 8.2f);
        for (int i = 0; i < n; i++) at[i][1] += sin(t * 1.5f - i * .115f) * 20 * Math.min(1, i / 22f);
        float[] nx = new float[n], ny = new float[n], roll = new float[n];
        for (int i = 0; i < n; i++) {
            float[] a = at[Math.max(0, i - 2)], b = at[Math.min(n - 1, i + 2)];
            float dx = a[0] - b[0], dy = a[1] - b[1], l = (float) Math.sqrt(dx * dx + dy * dy) + .001f;
            nx[i] = dy / l;
            ny[i] = -dx / l;
            roll[i] = Math.max(-1, Math.min(1, dx / l * 2.4f));  // 1 flies right, -1 left; its back stays up.
        }
        for (int i = 0; i < 46; i++) {  // What the season leaves in its wake
            float a = wrap(t * .05f + r(i)), back = a * 7;
            trail(t - 3 - back, spot);
            float x = spot[0] + (r(i + 50) - .5f) * 130 * (.3f + a), y = spot[1] + (r(i + 90) - .5f) * 90 + a * 70;
            c.save();
            c.translate(x, y);
            c.rotate(t * 24 * (r(i + 9) - .5f) + i * 40);
            oval(0, 0, 2 + 4.5f * r(i + 20), 1.2f + 1.6f * r(i + 21), Scene.fade(i % 3 == 0 ? mane : pale, .75f * sin(a * 3.14159f)));
            c.restore();
        }
        for (int i = 0; i < BODY; i += 14) glow(at[i][0], at[i][1], 120, silk[1], .10f + .10f * dim);
        silkStrands(at, nx, ny, roll, t, 14, 5, .22f, mid, deep);  // A veil behind
        sew();
        Path body = new Path();  // A wash of color, with the strokes laid over it
        for (int i = 0; i < BODY; i++) {
            float w = girthOf(i / (float) BODY) * .86f;
            if (i == 0) body.moveTo(at[i][0] + nx[i] * w, at[i][1] + ny[i] * w); else body.lineTo(at[i][0] + nx[i] * w, at[i][1] + ny[i] * w);
        }
        for (int i = BODY - 1; i >= 0; i--) {
            float w = girthOf(i / (float) BODY) * .86f;
            body.lineTo(at[i][0] - nx[i] * w, at[i][1] - ny[i] * w);
        }
        body.close();
        p.setColor(Scene.fade(Scene.mix(deep, mid, .42f), .88f));
        c.drawPath(body, p);
        for (int j = 0; j < STRANDS; j++) {
            float around = j / (float) STRANDS * TAU, thick = .6f + 1.35f * r(j + 31), light = .35f + .65f * r(j * 7), golden = r(j + 61) > .82f ? .7f : 0;
            for (int i = 0; i < BODY; i++) {
                float k = i / (float) BODY, turn = around + i * .075f - t * .55f, high = sin(turn), front = cos(turn), w = girthOf(k) * high, up = high * roll[i];
                lx[i] = at[i][0] + nx[i] * w;
                ly[i] = at[i][1] + ny[i] * w;
                lw[i] = thick * (1 - .6f * k);
                int color = Scene.mix(Scene.mix(mid, deep, held(-up * .75f)), pale, held(up * .85f) * light);
                lc[i] = Scene.fade(Scene.mix(color, mane, Math.max(golden, k * .25f)), (.35f + .5f * held(front)) * ease(-.2f, .1f, front));
            }
            thread(BODY);
        }
        sew();
        for (int i = 6; i < BODY - 4; i += 2) {  // Fine hair along the back
            float k = i / (float) BODY, w = girthOf(k) * roll[i], len = (19 + 13 * r(i)) * (1 - .55f * k), wave = sin(t * 1.9f - i * .22f) * 5;
            int back = Math.min(n - 1, i + 4);
            float x = at[i][0] + nx[i] * w * .8f, y = at[i][1] + ny[i] * w * .8f, ex = at[back][0] + nx[back] * roll[back] * (Math.abs(w) + len * .62f + wave), ey = at[back][1] + ny[back] * roll[back] * (Math.abs(w) + len * .62f + wave);
            brush(x, y, x + nx[i] * roll[i] * len * .8f, y + ny[i] * roll[i] * len * .8f, ex, ey, 2.7f * (1 - .5f * k), Scene.fade(Scene.mix(mane, pale, r(i + 3) * .6f), .72f));
        }
        silkStrands(at, nx, ny, roll, t, 9, 77, .60f, mane, pale);
        for (int m = 0; m < 20; m++) {  // The mane streams back from its head
            int root = 1 + m % 7, len = 15 + (int) (17 * r(m + 40));
            for (int i = 0; i <= len; i++) {
                float a = i / (float) len;
                int q = root + i;
                float off = girthOf(q / (float) BODY) * (.75f - .5f * r(m + 14)) + (12 + 44 * r(m + 70)) * (float) Math.sqrt(a) * (1 - .35f * a) + sin(t * 1.7f - i * .26f + m) * 9 * a;
                off *= roll[q];
                lx[i] = at[q][0] + nx[q] * off;
                ly[i] = at[q][1] + ny[q] * off;
                lw[i] = (.6f + 1.4f * r(m + 25)) * (1 - .7f * a);
                lc[i] = Scene.fade(Scene.mix(mane, m % 3 == 0 ? pale : mid, r(m + 80) * .8f), .80f * (1 - .75f * a));
            }
            thread(len + 1);
        }
        sew();
        head(at, t, deep, mid, pale, mane);
    }

    /** Long threads that leave the body and open like a brush at the tail. */
    void silkStrands(float[][] at, float[] nx, float[] ny, float[] roll, float t, int many, int seed, float solid, int one, int two) {
        for (int m = 0; m < many; m++) {
            int from = BODY - 26 + (int) (14 * r(seed + m)), to = Math.min(at.length - 1, from + 34 + (int) (28 * r(seed + m + 100)));
            float side = many == 1 ? 0 : m / (many - 1f) * 2 - 1;
            int color = Scene.mix(one, two, r(seed + m + 60)), reach = to - from;
            for (int i = 0; i <= reach; i++) {  // Thinner and fainter toward the end
                int q = from + i;
                float k = i / (float) reach, off = side * (girthOf(Math.min(1, q / (float) BODY)) * .7f + 40 * k * k) + sin(t * 1.4f - q * .17f + m * .8f) * 13 * k;
                lx[i] = at[q][0] + nx[q] * off;
                ly[i] = at[q][1] + ny[q] * off;
                lw[i] = (1.7f - 1.3f * k) * (.6f + .6f * r(seed + m + 30));
                lc[i] = Scene.fade(color, solid * (1 - .95f * k) * ease(0, .12f, k));
            }
            thread(reach + 1);
        }
    }

    /** One brush mark: full where it starts, and drawn out to nothing. */
    void brush(float x, float y, float bx, float by, float ex, float ey, float wide, int color) {
        float dx = ex - x, dy = ey - y, l = (float) Math.sqrt(dx * dx + dy * dy) + .001f, ox = -dy / l * wide, oy = dx / l * wide;
        Path mark = new Path();
        mark.moveTo(x + ox, y + oy);
        mark.quadTo(bx + ox * .6f, by + oy * .6f, ex, ey);
        mark.quadTo(bx - ox * .6f, by - oy * .6f, x - ox, y - oy);
        mark.close();
        p.setColor(color);
        c.drawPath(mark, p);
    }

    /** A long, narrow head, seen from the side. It looks right; the canvas turns it. */
    void head(float[][] at, float t, int deep, int mid, int pale, int mane) {
        float dx = at[0][0] - at[4][0], dy = at[0][1] - at[4][1], l = (float) Math.sqrt(dx * dx + dy * dy) + .001f, turn = dx / l * 2.4f;
        turn = turn < 0 ? Math.max(-1, Math.min(-.25f, turn)) : Math.min(1, Math.max(.25f, turn));
        c.save();
        c.translate(at[0][0], at[0][1]);
        c.rotate((float) Math.toDegrees(Math.atan2(dy, dx)));
        c.scale(1.18f, 1.18f * turn);
        for (int k = 1; k >= 0; k--) {  // Antlers, the far one first
            int horn = Scene.fade(Scene.mix(mane, k == 1 ? deep : pale, .45f), k == 1 ? .75f : 1);
            float o = k * 6;
            brush(4 + o, -12, -8 + o, -40, -44 + o, -50 - o, 3.4f, horn);
            brush(-9 + o, -32, -12 + o, -46, -22 + o, -60, 2.1f, horn);
            brush(-22 + o, -42, -36 + o, -42, -50 + o, -36, 1.8f, horn);
        }
        for (int m = 0; m < 9; m++) {  // Hair behind the jaw
            float wave = sin(t * 1.8f + m * .7f) * 5;
            brush(-4 - m, -8 + m * 2.6f, -24, -8 + m * 5 + wave * .5f, -48 - 15 * r(m + 8), -10 + m * 6.5f + wave, 2.6f, Scene.fade(Scene.mix(mane, m % 2 == 0 ? pale : mid, .5f), .82f));
        }
        Path jaw = new Path();
        jaw.moveTo(-8, 8);
        jaw.cubicTo(10, 17, 30, 17, 49, 12);
        jaw.cubicTo(38, 10, 22, 8, 10, 3);
        jaw.close();
        p.setColor(Scene.fade(Scene.mix(deep, mid, .35f), 1));
        c.drawPath(jaw, p);
        Path skull = new Path();
        skull.moveTo(-16, -11);
        skull.cubicTo(-6, -18, 6, -19, 15, -13);  // Brow
        skull.cubicTo(24, -9, 36, -9, 46, -8);  // The long bridge of its nose
        skull.cubicTo(54, -10, 62, -4, 59, 2);
        skull.cubicTo(56, 7, 46, 5, 38, 5);
        skull.cubicTo(26, 6, 16, 5, 6, 9);
        skull.cubicTo(-4, 14, -13, 13, -18, 9);
        skull.close();
        p.setColor(0xff000000);
        p.setShader(new LinearGradient(0, -18, 0, 13, new int[]{Scene.fade(Scene.mix(mid, pale, .62f), 1), Scene.fade(mid, 1), Scene.fade(deep, 1)}, null, Shader.TileMode.CLAMP));
        c.drawPath(skull, p);
        p.setShader(null);
        brush(13, -13, 30, -10, 50, -7, 1.3f, Scene.fade(pale, .9f));  // Light on the bridge
        brush(22, -10, 6, -17, -14, -21, 2.6f, Scene.fade(pale, .95f));  // A swept brow
        brush(56, -3, 51, -2, 49, -5, 1.2f, Scene.fade(deep, .9f));  // Nostril
        for (int m = 0; m < 4; m++) brush(8 - m * 6, -3 + m, 2 - m * 6, 2 + m, -2 - m * 6, 8, 1.1f, Scene.fade(deep, .45f));  // Cheek
        Path eye = new Path();
        eye.moveTo(9, -7);
        eye.quadTo(14, -11, 21, -7);
        eye.quadTo(14, -6, 9, -7);
        eye.close();
        p.setColor(Scene.fade(0xfff3c8, 1));
        c.drawPath(eye, p);
        glow(15, -8, 9, 0xffffe9b0, .35f + .3f * dim);
        for (int k = 0; k < 2; k++) {  // Long whiskers
            Path whisker = new Path();
            whisker.moveTo(52, 2 + k * 2);
            whisker.cubicTo(50, 26 + k * 6 + sin(t * 1.6f + k) * 7, 4, 20 + k * 14 + sin(t * 1.3f + k * 2) * 9, -46 - k * 22, 32 + k * 14 + sin(t * 1.5f + k * 2) * 12);
            stroke(whisker, 1.7f, Scene.fade(Scene.mix(mane, pale, .5f), .9f));
        }
        c.restore();
    }

    // --- Jellyfish of light, rising out of the lake.

    void jellyfish(float t) {
        for (int i = 0; i < 11; i++) {
            float life = 95 + 50 * r(i + 3), a = wrap(t / life + i / 11f + .25f), deep = .38f + .62f * r(i + 13), size = 62 * deep;
            float x = 170 + (i * 7 % 11) / 10f * 1580 + sin(t * .14f + i * 2) * 60, y = shore + 90 * deep - a * (shore + 330);
            float show = ease(0, .08f, a) * (1 - ease(.88f, 1, a)), pulse = sin(t * 1.25f + i * 1.9f), wide = size * (1 + .13f * pulse), tall = size * (.86f - .12f * pulse);
            int color = hue(.50f + .42f * r(i + 23), .50f), pale = Scene.mix(color, 0xffffff, .55f);
            y -= pulse * 5;
            glow(x, y, size * 3, color, .26f * show * (.4f + .6f * dim));
            for (int k = 0; k < 9; k++) {  // Tentacles
                float root = (k / 8f - .5f) * 1.66f * wide, len = size * (2.1f + 1.5f * r(i * 9 + k));
                Path arm = new Path();
                arm.moveTo(x + root, y + tall * .04f);
                for (int j = 1; j <= 9; j++) {
                    float d = j / 9f;
                    arm.lineTo(x + root * (1 - .30f * d) + sin(t * 1.5f - j * .62f + k * .8f + i) * size * .20f * d, y + tall * .05f + len * d * (1 + .07f * pulse));
                }
                stroke(arm, (k % 3 == 1 ? 3.4f : 1.5f) * deep, Scene.fade(k % 3 == 1 ? pale : color, .46f * show));
            }
            Path bell = new Path();
            bell.moveTo(x - wide, y);
            bell.cubicTo(x - wide * 1.02f, y - tall * 1.38f, x + wide * 1.02f, y - tall * 1.38f, x + wide, y);
            for (int k = 0; k < 6; k++) {
                float x1 = x + wide * (1 - (k + .5f) / 3), x2 = x + wide * (1 - (k + 1) / 3f);
                bell.quadTo(x1, y + tall * (.20f + .05f * pulse), x2, y);
            }
            bell.close();
            p.setColor(0xff000000);
            p.setShader(new RadialGradient(x, y - tall * .25f, wide * 1.15f, new int[]{Scene.fade(0xffffff, .74f * show), Scene.fade(pale, .52f * show), Scene.fade(color, .62f * show)}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
            c.drawPath(bell, p);
            p.setShader(null);
            stroke(bell, 1.4f * deep, Scene.fade(0xffffff, .50f * show));
            for (int k = 0; k < 4; k++) glow(x + (k - 1.5f) * wide * .34f, y - tall * (.42f + .12f * (k % 3 == 0 ? 0 : 1)), size * .22f, 0xffffffff, .55f * show);
        }
    }

    // --- Lotus flowers drift by, each with a candle in it.

    void lotus(float t) {
        int many = 17;
        Integer[] order = new Integer[many];
        for (int i = 0; i < many; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Float.compare(r(a + 50), r(b + 50)));
        int[] petals = {0xff9ec4, 0xffd0a0, 0xc9b2ff, 0xfff0f6, 0xffb3a7, 0xa9d8ff};
        for (int i : order) {
            float deep = (i + .5f) / many * .5f + r(i + 50) * .5f, y = 736 + deep * 116, near = .46f + .80f * deep, a = wrap(r(i + 70) + i * .059f + t * (.0015f + .0013f * r(i)) * (.6f + near));
            float x = -90 + a * 2100 + sin(t * .12f + i) * 24, size = 33 * near, bob = sin(t * 1.1f + i * 2) * 2.2f * near, flick = .84f + .16f * sin(t * 9 + i * 5) * sin(t * 5.3f + i);
            float open = .72f + .28f * sin(t * .22f + i * 1.7f);
            int color = in(petals[i % 6]);
            glow(x, y + size * .7f, size * 2.8f, 0xffffb55e, .34f * dim * flick);
            for (int k = 0; k < 8; k++) {  // Its light, broken up by the water
                float w = size * (.46f - k * .035f) * (1 + .5f * sin(t * 2.3f + k * 1.7f + i));
                oval(x + sin(t * 1.7f + k + i) * 3 * near, y + size * (.42f + k * .24f), w, 1.5f * near, Scene.fade(0xffcf80, (.55f - k * .06f) * (.35f + .65f * dim)));
            }
            ring(x, y + 3, size * (1.35f + .25f * sin(t * .8f + i)), 1.2f, Scene.fade(0xffffff, .22f));
            oval(x, y + size * .10f, size * 1.18f, size * .30f, Scene.fade(Scene.mix(in(0x3f8a62), s.sky[5], .25f), .95f));
            c.save();
            c.translate(x, y + bob);
            c.rotate(sin(t * .9f + i * 1.3f) * 3);
            glow(0, -size * .45f, size * 2.1f, 0xffffb050, .52f * dim * flick);
            petalRow(size, 7, 1.18f * open, 1.02f, Scene.mix(color, s.dim, .30f), 0);
            petalRow(size, 6, .86f * open, .98f, Scene.mix(color, 0xffffff, .10f), .30f * dim * flick);
            glow(0, -size * .50f, size * .62f, 0xfffff0c0, flick);
            petalRow(size, 5, .60f * open, .62f, Scene.mix(color, 0xffffff, .36f), .45f * dim * flick);
            c.restore();
        }
    }

    void petalRow(float size, int many, float spread, float tall, int color, float warm) {
        for (int k = 0; k < many; k++) {
            float at = many == 1 ? 0 : k / (many - 1f) * 2 - 1;
            // From the outside in, so the middle petal is in front.
            at = (k % 2 == 0 ? -1 : 1) * (1 - (k / 2) / (float) Math.max(1, (many - 1) / 2f));
            c.save();
            c.rotate(at * spread * 62);
            Path petal = new Path();
            petal.moveTo(0, size * .12f);
            petal.cubicTo(-size * .36f, -size * .22f, -size * .24f, -size * .72f * tall, 0, -size * 1.02f * tall);
            petal.cubicTo(size * .24f, -size * .72f * tall, size * .36f, -size * .22f, 0, size * .12f);
            p.setColor(0xff000000);
            p.setShader(new LinearGradient(0, size * .1f, 0, -size * tall, Scene.fade(Scene.mix(color, 0xffc060, warm + .12f), .97f), Scene.fade(Scene.mix(color, 0xffffff, .22f), .97f), Shader.TileMode.CLAMP));
            c.drawPath(petal, p);
            p.setShader(null);
            c.restore();
        }
    }
}
