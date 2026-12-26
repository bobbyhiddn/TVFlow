package tv.flow.home;

import android.graphics.*;
import java.util.Calendar;
import java.util.Random;

/**
 * Paints a mountain lake from a number. The same seed, season and hour always give the same picture.
 * The mountains are a real landscape of heights, lit by the sun or moon and seen through haze. The lake mirrors them.
 */
class Scene {
    static final String[] SEASONS = {"winter", "spring", "summer", "autumn"};
    static final float SHORE = .655f;
    // For each season: dawn, day, dusk, night. For each of those: the sky from top to horizon, then the darkest trees.
    static final int[][][] SKY = {
        {{0x2b3a67, 0x5a5f98, 0xb08bb5, 0xf2b5a7, 0xffe3c4, 0x1c2747}, {0x2f62a0, 0x5e93c6, 0x98c0df, 0xcfe0ec, 0xf6f1ea, 0x1d3a50}, {0x1d1f4b, 0x4a3a78, 0x9b5a94, 0xea8a86, 0xffc99a, 0x17173a}, {0x050a1f, 0x0a1535, 0x122b56, 0x1d4a74, 0x3a7696, 0x050c1c}},
        {{0x45508f, 0x8d7fb8, 0xdba3c2, 0xffc7c0, 0xfff0d4, 0x2b2f52}, {0x3f7fc2, 0x79aede, 0xb3d5ec, 0xe6dfea, 0xfff0e2, 0x234a45}, {0x35306e, 0x7b4f97, 0xcf6fa0, 0xff9f9d, 0xffd9a8, 0x211c40}, {0x0a0c2c, 0x171844, 0x2b2660, 0x4b3d80, 0x7d62a0, 0x090a20}},
        {{0x1f4e79, 0x4f86a0, 0xa7b79f, 0xffd08a, 0xfff0bd, 0x123238}, {0x1562b2, 0x3a92d3, 0x7fc2e6, 0xc4e4ea, 0xfff4d6, 0x0f3d36}, {0x2b1b52, 0x7a2f6b, 0xd84f5f, 0xff8a4c, 0xffd36e, 0x1b1232}, {0x03102a, 0x062243, 0x0c3f5e, 0x1c6273, 0x4f9490, 0x03101a}},
        {{0x3a3a62, 0x80607f, 0xcc8878, 0xf5b36f, 0xffe2a2, 0x33202a}, {0x4377a6, 0x85a9be, 0xc6c6b4, 0xf0d29a, 0xffe8b8, 0x4a2c1c}, {0x2c1733, 0x6e2a45, 0xbf4a3c, 0xf08536, 0xffc861, 0x210f18}, {0x0a0b20, 0x181836, 0x33264a, 0x5c3c58, 0x946258, 0x0b0812}}};
    static final int[] LAMP = {0xffc9a0, 0xfff6e6, 0xffa878, 0x9fb8ee};  // The light at dawn, by day, at dusk and at night.
    static final int[] SHADE = {0x5b5a92, 0x5474a6, 0x51407e, 0x16264e};  // What the shadows look like then.
    static final int[][] LEAF = {{0x2f4a4a, 0x36544f, 0x2a4346}, {0xf6b3cb, 0xfcd6e2, 0xe88fb2}, {0x4d8a3f, 0x74a94a, 0x336e3e}, {0xe07b22, 0xf2b035, 0xc2421f}};
    static final int[] MEADOW = {0xe9eff8, 0x7fa45c, 0x4f8145, 0xb08842}, ROCK = {0x75809a, 0x857f86, 0x7d7f83, 0x86766e};

    final int w, h, season, month, day;
    final float hour, rise, set, u;
    final long seed;
    final Random r;
    final int[] mixed = new int[512];
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final int[] sky = new int[6];
    int light, dim, sun;
    float night, low, sunX, sunY, side, smokeX, smokeY;
    Bitmap bitmap;
    Canvas c;
    int[] dots;

    Scene(int w, int h, long seed, String season, float hour, Calendar now) {
        this.w = w;
        this.h = h;
        this.seed = seed;
        u = h / 1080f;
        r = new Random(seed * 7919 + 17);
        for (int i = 0; i < 40; i++) r.nextInt();
        for (int i = 0; i < 256; i++) mixed[i] = i;
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1), kept = mixed[i];
            mixed[i] = mixed[j];
            mixed[j] = kept;
        }
        System.arraycopy(mixed, 0, mixed, 256, 256);
        this.season = index(season);
        month = now.get(Calendar.MONTH) + 1;
        day = now.get(Calendar.DAY_OF_MONTH);
        this.hour = hour;
        float longer = new float[]{-1.3f, .5f, 1.6f, -.2f}[this.season], noon = this.season == 0 ? 12.2f : 13.1f;
        rise = noon - 6 - longer;
        set = noon + 6 + longer;
    }

    static int index(String season) {
        for (int i = 0; i < 4; i++) if (SEASONS[i].equals(season)) return i;
        return 0;
    }

    static String now(Calendar c, boolean south) {
        return SEASONS[((c.get(Calendar.MONTH) + 1) % 12 / 3 + (south ? 2 : 0)) % 4];
    }

    // --- Colors and numbers

    static float held(float x) {
        return x < 0 ? 0 : x > 1 ? 1 : x;
    }

    static float ease(float from, float to, float x) {
        x = held((x - from) / (to - from));
        return x * x * (3 - 2 * x);
    }

    static int mix(int a, int b, float t) {
        t = held(t);
        int f = (int) (t * 256);
        int red = (a >> 16 & 255) + (((b >> 16 & 255) - (a >> 16 & 255)) * f >> 8), green = (a >> 8 & 255) + (((b >> 8 & 255) - (a >> 8 & 255)) * f >> 8), blue = (a & 255) + (((b & 255) - (a & 255)) * f >> 8);
        return 0xff000000 | red << 16 | green << 8 | blue;
    }

    static int fade(int color, float alpha) {
        return (int) (255 * held(alpha)) << 24 | color & 0xffffff;
    }

    static int times(int a, int b) {
        return 0xff000000 | (a >> 16 & 255) * (b >> 16 & 255) / 255 << 16 | (a >> 8 & 255) * (b >> 8 & 255) / 255 << 8 | (a & 255) * (b & 255) / 255;
    }

    static int add(int a, int b, float much) {
        int f = (int) (much * 256);
        return 0xff000000 | Math.min(255, (a >> 16 & 255) + ((b >> 16 & 255) * f >> 8)) << 16 | Math.min(255, (a >> 8 & 255) + ((b >> 8 & 255) * f >> 8)) << 8 | Math.min(255, (a & 255) + ((b & 255) * f >> 8));
    }

    int lit(int color) {
        return times(color, mix(light, 0xffffff, .25f));
    }

    float between(float a, float b) {
        return a + r.nextFloat() * (b - a);
    }

    float at(int x, int y) {
        return mixed[mixed[x & 255] + (y & 255)] / 255f;
    }

    float noise(float x, float y) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        float f = x - i, g = y - j;
        f = f * f * (3 - 2 * f);
        g = g * g * (3 - 2 * g);
        float a = at(i, j), b = at(i + 1, j), d = at(i, j + 1), e = at(i + 1, j + 1);
        return a + (b - a) * f + (d - a) * g + (a - b - d + e) * f * g;
    }

    float cloudy(float x, float y, int octaves) {
        float sum = 0, size = .5f;
        for (int i = 0; i < octaves; i++, size *= .5f) {
            sum += size * noise(x, y);
            float nx = 1.6f * x + 1.2f * y + 7.3f;
            y = -1.2f * x + 1.6f * y + 3.1f;
            x = nx;
        }
        return sum;
    }

    /** Height of the land. Steep places gather less detail, the way real slopes wear smooth. */
    float land(float x, float y, int octaves) {
        float sum = 0, size = 1, dx = 0, dy = 0;
        for (int o = 0; o < octaves; o++, size *= .5f) {
            int i = (int) Math.floor(x), j = (int) Math.floor(y);
            float f = x - i, g = y - j, sf = f * f * (3 - 2 * f), sg = g * g * (3 - 2 * g), a = at(i, j), b = at(i + 1, j), d = at(i, j + 1), e = at(i + 1, j + 1), k = a - b - d + e;
            dx += 6 * f * (1 - f) * (b - a + k * sg);
            dy += 6 * g * (1 - g) * (d - a + k * sf);
            sum += size * (a + (b - a) * sf + (d - a) * sg + k * sf * sg) / (1 + .74f * (dx * dx + dy * dy));
            float nx = 1.6f * x - 1.2f * y;
            y = 1.2f * x + 1.6f * y;
            x = nx;
        }
        return sum;
    }

    interface Part {
        void run(int from, int to);
    }

    /** Shares columns or rows between the chip's cores. */
    static void share(int many, Part part) {
        int cores = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1));
        Thread[] all = new Thread[cores];
        for (int i = 0; i < cores; i++) {
            int from = many * i / cores, to = many * (i + 1) / cores;
            all[i] = new Thread(() -> part.run(from, to));
            all[i].start();
        }
        for (Thread t : all) try { t.join(); } catch (InterruptedException e) { return; }
    }

    // --- The picture

    /** Blends the colors of night, dawn, day and dusk for this minute. */
    void mood() {
        float[] when = {rise - 1.3f, rise + .15f, rise + 2.2f, set - 2.3f, set - .15f, set + 1.3f};
        int[] kinds = {3, 0, 1, 1, 2, 3};
        int a = 3, b = 3;
        float t = 0;
        for (int i = 0; i < 5; i++) if (hour >= when[i] && hour < when[i + 1]) {
            a = kinds[i];
            b = kinds[i + 1];
            t = (hour - when[i]) / (when[i + 1] - when[i]);
        }
        for (int i = 0; i < 6; i++) sky[i] = mix(SKY[season][a][i], SKY[season][b][i], t);
        light = mix(LAMP[a], LAMP[b], t);
        dim = mix(SHADE[a], SHADE[b], t);
        night = (a == 3 ? 1 - t : 0) + (b == 3 ? t : 0);
        float along = (hour - rise) / (set - rise);
        if (night < .75f) {
            float up = (float) Math.sin(Math.PI * held(along));
            sunX = w * (.30f + .46f * held(along));
            sunY = h * (.50f - .36f * up);
            low = 1 - ease(.12f, .60f, up);
            sun = mix(0xfffaf0, 0xffe2ae, low);
        } else {
            sunX = w * (.56f + .16f * at(3, 9));
            sunY = h * (.20f + .05f * at(5, 2));
            sun = 0xdfe8ff;
        }
        side = sunX > w * .5f ? 1 : -1;
    }

    Scene paint() {
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        c = new Canvas(bitmap);
        mood();
        dots = new int[w * h];
        air();
        bitmap.setPixels(dots, 0, w, 0, 0, w, h);
        if (night > .02f) stars();
        disc();
        bitmap.getPixels(dots, 0, w, 0, 0, w, h);
        clouds();
        mountains();
        bitmap.setPixels(dots, 0, w, 0, 0, w, h);
        shoreline();
        bitmap.getPixels(dots, 0, w, 0, 0, w, h);
        water();
        bitmap.setPixels(dots, 0, w, 0, 0, w, h);
        foreground();
        finish();
        dots = null;
        c = null;
        return this;
    }

    void air() {
        float shore = h * (SHORE - .06f);
        share(h, (from, to) -> {
            for (int y = from; y < to; y++) {
                float t = held(y / shore), at = (float) Math.pow(t, 1.05) * 4;
                int i = Math.min(3, (int) at), color = mix(sky[i], sky[i + 1], at - i);
                for (int x = 0; x < w; x++) {
                    float dx = (x - sunX) / h, dy = (y - sunY) / h * 1.25f, far = dx * dx + dy * dy;
                    float glow = night > .75f ? .16f / (1 + far * 60) : (.13f + .25f * low) / (1 + far * 14) + .26f / (1 + far * 160);
                    dots[y * w + x] = add(color, sun, glow);
                }
            }
        });
    }

    void stars() {
        for (int i = 0; i < 1500; i++) {
            float x = r.nextFloat() * w, y = r.nextFloat() * h * .6f, bright = (float) Math.pow(r.nextFloat(), 5);
            // More of them along a slanting band, like the Milky Way.
            if (i % 3 > 0) y = held((x / w * .55f + between(-.10f, .10f) + between(-.08f, .08f) + .02f)) * h * .8f;
            p.setColor(fade(mix(0xffffff, r.nextBoolean() ? 0xbfd2ff : 0xffe6c4, r.nextFloat()), night * (.16f + .84f * bright) * (1 - ease(.32f, .56f, y / h))));
            c.drawCircle(x, y, (.55f + 1.5f * bright) * u, p);
        }
        if (season == 0) aurora();
    }

    void aurora() {
        int wide = w / 4, tall = h / 4;
        int[] veil = new int[wide * tall];
        int high = 0x7a5cff, lowest = 0x46f0a8;
        for (int band = 0; band < 2; band++) for (int x = 0; x < wide; x++) {
            float a = x / (float) wide, bend = cloudy(a * 2.2f + band * 9, 4.4f + band, 3), base = tall * (.18f + .42f * bend + .06f * band);
            float strong = ease(.25f, .75f, noise(a * 3.1f + band * 17, 8.1f)) * (.55f + .45f * noise(a * 46, 3 + band)) * (.6f + .4f * noise(a * 13, 6 + band)), up = tall * (.30f + .26f * noise(a * 9, 2 + band));
            for (int y = Math.max(0, (int) (base - up)); y < Math.min(tall, base + 7); y++) {
                float t = (base - y) / up, much = (t < 0 ? 1 + t * up / 7 : (float) Math.pow(1 - t, 1.7)) * strong * .95f * night;
                if (much <= 0) continue;
                int now = veil[y * wide + x], color = mix(lowest, high, t * 1.5f);
                veil[y * wide + x] = add(now == 0 ? 0xff000000 : now, color, much);
            }
        }
        for (int i = 0; i < veil.length; i++) if (veil[i] == 0) veil[i] = 0xff000000;
        Bitmap small = Bitmap.createBitmap(veil, wide, tall, Bitmap.Config.ARGB_8888);
        p.setColor(Color.BLACK);
        p.setFilterBitmap(true);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        c.drawBitmap(small, null, new RectF(0, 0, w, h), p);
        p.setXfermode(null);
    }

    void shader(Shader next) {
        p.setColor(Color.BLACK);  // Otherwise the last color's transparency carries over.
        p.setShader(next);
    }

    void glow(float x, float y, float size, int color, float strong) {
        shader(new RadialGradient(x, y, size, new int[]{fade(color, strong), fade(color, strong * .3f), fade(color, 0)}, new float[]{0, .3f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, size, p);
        p.setShader(null);
    }

    void disc() {
        if (night < .75f) {
            float size = (30 + 26 * low) * u;
            shader(new RadialGradient(sunX, sunY, size * 1.25f, new int[]{0xffffffff, fade(mix(sun, 0xffffff, .5f), 1), fade(sun, 0)}, new float[]{0, .74f, 1}, Shader.TileMode.CLAMP));
            c.drawCircle(sunX, sunY, size * 1.25f, p);
            p.setShader(null);
            return;
        }
        float size = 46 * u;
        double age = (System.currentTimeMillis() / 86400000.0 - 10962.76) / 29.530588 % 1;  // Since a new moon in January 2000.
        int wide = (int) (size * 2) + 4;
        int[] moon = new int[wide * wide];
        float sx = (float) Math.sin(age * 2 * Math.PI), sz = -(float) Math.cos(age * 2 * Math.PI);  // Where sunlight comes from.
        for (int y = 0; y < wide; y++) for (int x = 0; x < wide; x++) {
            float a = (x - wide / 2f) / size, b = (y - wide / 2f) / size, d = a * a + b * b;
            if (d >= 1.04f) continue;
            float z = (float) Math.sqrt(Math.max(0, 1 - d)), shine = ease(-.06f, .22f, a * sx + z * sz);
            float seas = ease(.42f, .66f, cloudy(a * 1.6f + 4, b * 1.6f + 9, 5)) * .30f + cloudy(a * 7, b * 7, 3) * .10f;
            moon[y * wide + x] = fade(mix(0x18244a, mix(0xfffdf2, 0x8d97ae, seas), shine * .97f + .03f), held((1 - (float) Math.sqrt(d)) * size) * (.35f + .65f * shine));
        }
        c.drawBitmap(Bitmap.createBitmap(moon, wide, wide, Bitmap.Config.ARGB_8888), sunX - wide / 2f, sunY - wide / 2f, null);
    }

    /** Long soft clouds: thin at the edges, bright toward the sun. */
    void clouds() {
        int step = 3, wide = w / step + 2, tall = (int) (h * SHORE) / step + 2;
        float[] thick = new float[wide * tall];
        float shift = at(1, 7) * 40, cover = .50f - .07f * at(8, 3);
        share(tall, (from, to) -> {
            for (int y = from; y < to; y++) for (int x = 0; x < wide; x++) {
                float a = x * step / (float) h, b = y * step / (float) h, far = 1 / (.16f + Math.abs(.60f - b));  // Flatter and closer together near the horizon.
                float px = (a - .9f) * far * .62f + shift, py = far * 1.5f;
                float bent = cloudy(px * .8f + 3, py * .9f, 3);
                thick[y * wide + x] = ease(cover, cover + .30f, cloudy(px + bent * 1.1f, py * 1.5f + bent, 6)) * ease(0, .12f, b + .06f);
            }
        });
        int bright = mix(mix(sky[4], 0xffffff, .30f * (1 - night)), sun, .35f), under = mix(sky[1], sky[3], .45f);
        share((int) (h * SHORE), (from, to) -> {
            for (int y = from; y < to; y++) for (int x = 0; x < w; x++) {
                float a = x / (float) step, b = y / (float) step;
                int i = (int) a, j = (int) b, k = j * wide + i;
                float f = a - i, g = b - j, much = (thick[k] * (1 - f) + thick[k + 1] * f) * (1 - g) + (thick[k + wide] * (1 - f) + thick[k + wide + 1] * f) * g;
                if (much < .004f) continue;
                int toward = Math.max(0, Math.min(thick.length - 1, k + Math.round(5 * held((sunX - x) / (h * .5f) + .5f) * 2 - 5) + Math.round(6 * held((sunY - y) / (h * .4f) + .5f) - 3) * wide));
                float dx = (x - sunX) / h, dy = (y - sunY) / h, near = 1 / (1 + 9 * (dx * dx + dy * dy)), edge = held(.52f + (much - thick[toward]) * 1.5f - much * .32f + near * .42f);
                dots[y * w + x] = mix(dots[y * w + x], mix(under, bright, edge), much * (.80f - .34f * night) * (1 - .85f * (float) Math.exp(-(dx * dx + dy * dy) * 260)));
            }
        });
    }

    void mountains() {
        int deep = 460;
        float open = .60f, px = at(2, 2) * 90, py = at(6, 1) * 90, peak = side > 0 ? between(.24f, .42f) : between(.60f, .78f), second = peak + (peak < .5f ? .42f : -.42f);
        float snowline = new float[]{-.05f, .40f, .60f, .47f}[season], shore = h * SHORE;
        float ly = low > .5f ? .42f : .62f, lx = side * .74f, lz = -.46f;
        int leaf = new int[]{0x53677a, 0x4c7a48, 0x2f6238, 0x9a6a2c}[season], other = new int[]{0x687c8e, 0x6f9455, 0x4c7f44, 0xc48a34}[season];
        int haze = mix(sky[4], sky[3], .45f), near = mix(times(MEADOW[season], mix(dim, light, .6f)), haze, .45f);
        share(w, (from, to) -> {
            float[][] tall = new float[3][deep + 1];
            for (int i = 0; i < 3; i++) heights(tall[i], (from - 2 + i * 2) / (float) w, deep, open, px, py, peak, second);
            float[] a = tall[0], b = tall[1], d = tall[2];
            for (int x = from; x < to; x++) {
                if (x > from) {  // Three columns are kept, two apart, so slopes come from real neighbors.
                    if ((x - from) % 2 == 0) {
                        float[] kept = a;
                        a = b;
                        b = d;
                        d = kept;
                        heights(d, (x + 2) / (float) w, deep, open, px, py, peak, second);
                    }
                }
                float[] own = (x - from) % 2 == 0 ? b : null;
                float before = shore;
                int last = 0;
                for (int k = 1; k < deep; k++) {
                    float z = depth(k, deep), tallness = own != null ? b[k] : (b[k] + d[k]) / 2, y = shore - tallness * h * 1.02f / z;
                    if (y >= before) { last = 0; continue; }
                    float gap = 4f / w * z * open * 1.78f, back = (own != null ? b[k + 1] - b[k - 1] : (b[k + 1] + d[k + 1] - b[k - 1] - d[k - 1]) / 2) / (depth(k + 1, deep) - depth(k - 1, deep));
                    float nx = -(d[k] - a[k]) / gap, nz = -back, long1 = (float) Math.sqrt(nx * nx + nz * nz + 1), up = 1 / long1;
                    float shine = held((nx * lx + ly + nz * lz) / long1 * 1.25f - .05f);
                    float speck = last == 0 ? .5f : at(x * 7 + k * 3, k * 5 + x), rough = noise(x * .035f / z * 3, k * .11f);
                    int ground = mix(mix(leaf, other, rough * 1.3f - .2f), 0x1a2a24, speck * .42f);
                    int stone = mix(times(ROCK[season], 0xffffff), 0x3a3b48, rough * .55f);
                    ground = mix(ground, stone, Math.max(ease(.20f, .40f, tallness + rough * .14f), ease(.74f, .58f, up)));
                    float cold = ease(snowline - .07f, snowline + .07f, tallness + (rough - .5f) * .22f) * ease(season == 0 ? .16f : .38f, season == 0 ? .40f : .60f, up + (rough - .5f) * .16f);
                    ground = mix(ground, 0xf7faff, cold);
                    int color = mix(times(ground, dim), times(ground, light), shine);
                    color = add(color, times(ground, sky[1]), .24f);
                    float fog = 1 - (float) Math.exp(-(z - 1.15f) * .40f), mist = (float) Math.exp(-tallness * 10) * .55f;
                    color = mix(color, haze, held(fog + mist * (1 - fog)));
                    boolean first = last == 0 && before == shore;  // The near bank: fade it into the mist, or it shows as stripes.
                    int top = Math.max(0, (int) Math.ceil(y)), end = Math.min((int) shore, (int) Math.ceil(before));
                    for (int row = top; row < end; row++) dots[row * w + x] = first ? mix(near, haze, .8f * (row - top) / (end - top + 1)) : last == 0 ? color : mix(color, last, (row - top) / (float) (end - top + 1));
                    if (top > 0 && top <= end) dots[(top - 1) * w + x] = mix(dots[(top - 1) * w + x], first ? near : color, top - y);  // Soft edge.
                    before = y;
                    last = color;
                }
            }
        });
    }

    static float depth(int k, int deep) {
        float t = k / (float) deep;
        return 1.12f + 2.9f * t * (.55f + .45f * t);
    }

    void heights(float[] into, float column, int deep, float open, float px, float py, float peak, float second) {
        for (int k = 0; k <= deep; k++) {
            float z = depth(k, deep), x = (column - .5f) * z * open * 1.78f, over = column;
            float one = (over - peak) / .17f, two = (over - second) / .15f;
            float shape = .30f + .72f * (float) Math.exp(-one * one) + .40f * (float) Math.exp(-two * two);
            float rises = ease(1.12f, 2.75f, z);
            float hills = land(x * 1.55f + px, z * 1.55f + py, 9);
            float tall = (hills * 1.04f - .10f) * (.10f + .95f * shape * rises) - .012f + .05f * ease(1.12f, 1.3f, z);
            if (tall > .70f) tall = .70f + (tall - .70f) * .55f;
            into[k] = Math.max(tall, .030f + .012f * noise(x * 6, 77));
        }
    }

    // --- Trees and water

    void spruce(float x, float y, float s, int color, float snowy, float detail) {
        Path tree = new Path();
        int rows = Math.max(5, (int) (s / u / 9 * detail));
        float lean = between(-.02f, .02f) * s;
        float[] left = new float[rows], right = new float[rows];
        tree.moveTo(x + lean, y - s);
        for (int i = 0; i < rows; i++) {
            float t = (i + 1f) / rows, wide = s * .20f * (float) Math.pow(t, .82) * between(.62f, 1.1f), yy = y - s * (1 - t * .95f);
            right[i] = wide;
            tree.lineTo(x + lean * (1 - t) + wide, yy + s * .022f);
            tree.lineTo(x + lean * (1 - t) + wide * between(.25f, .45f), yy - s * .004f);
        }
        tree.lineTo(x + s * .014f, y - s * .04f);
        tree.lineTo(x + s * .016f, y);
        tree.lineTo(x - s * .016f, y);
        tree.lineTo(x - s * .014f, y - s * .04f);
        for (int i = rows - 1; i >= 0; i--) {
            float t = (i + 1f) / rows, wide = s * .20f * (float) Math.pow(t, .82) * between(.62f, 1.1f), yy = y - s * (1 - t * .95f);
            left[i] = wide;
            tree.lineTo(x + lean * (1 - t) - wide * between(.25f, .45f), yy - s * .004f);
            tree.lineTo(x + lean * (1 - t) - wide, yy + s * .022f);
        }
        tree.close();
        p.setColor(fade(color, 1));
        c.drawPath(tree, p);
        if (snowy <= 0) return;
        p.setStrokeCap(Paint.Cap.ROUND);
        int white = mix(color, mix(times(0xf4f8ff, light), dim, .18f), snowy);
        for (int i = 0; i < rows; i++) {
            float t = (i + 1f) / rows, yy = y - s * (1 - t * .95f);
            p.setStrokeWidth(Math.max(1, s * .007f * between(.6f, 1.4f)));
            p.setColor(fade(white, between(.55f, .95f)));
            c.drawLine(x + lean * (1 - t) + right[i] * .30f, yy - s * .004f, x + lean * (1 - t) + right[i] * .92f, yy + s * .016f, p);
            p.setColor(fade(white, between(.40f, .85f)));
            c.drawLine(x + lean * (1 - t) - left[i] * .30f, yy - s * .004f, x + lean * (1 - t) - left[i] * .92f, yy + s * .016f, p);
        }
    }

    /** A leafy or blossoming tree, built from many small dabs of paint. */
    void leafy(float x, float y, float s, float haze) {
        int trunk = mix(times(0x4a382f, mix(light, dim, .5f)), sky[4], haze);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(fade(trunk, 1));
        p.setStrokeWidth(s * .045f);
        c.drawLine(x, y, x + s * .01f, y - s * .5f, p);
        p.setStrokeWidth(s * .022f);
        for (int i = 0; i < 5; i++) c.drawLine(x, y - s * between(.28f, .45f), x + between(-.24f, .24f) * s, y - s * between(.55f, .8f), p);
        int pick = r.nextInt(3), puffs = 7, dabs = (int) Math.min(420, 46 + s / u * 2.4f);
        float[][] puff = new float[puffs][3];
        for (float[] a : puff) {
            a[0] = between(-.24f, .24f) * s;
            a[1] = -s * between(.48f, .88f);
            a[2] = s * between(.12f, .20f);
        }
        for (int i = 0; i < dabs; i++) {
            float[] a = puff[i * puffs / dabs];
            float angle = r.nextFloat() * 6.283f, far = (float) Math.sqrt(r.nextFloat()), px = (float) Math.cos(angle) * far, py = (float) Math.sin(angle) * far;
            float shine = held(.42f + px * side * .42f - py * .48f + between(-.12f, .12f));
            int leaf = LEAF[season][r.nextInt(3) == 0 ? r.nextInt(3) : pick];
            p.setColor(fade(mix(mix(times(leaf, mix(dim, 0x000000, .12f)), times(leaf, mix(light, 0xffffff, .2f)), shine), sky[4], haze), .92f));
            c.drawCircle(x + a[0] + px * a[2], y + a[1] + py * a[2], Math.max(1.1f * u, s * between(.012f, .030f)), p);
        }
    }

    void shoreline() {
        float shore = h * SHORE;
        // Mist lies on the water in front of the mountains.
        shader(new LinearGradient(0, shore - 120 * u, 0, shore, fade(sky[4], 0), fade(sky[4], .55f), Shader.TileMode.CLAMP));
        c.drawRect(0, shore - 120 * u, w, shore, p);
        p.setShader(null);
        for (int row = 0; row < 3; row++) {
            float haze = .50f - .20f * row, base = shore - (13 - row * 6) * u;
            int dark = mix(mix(times(new int[]{0x4d6a78, 0x4b7550, 0x3a6a45, 0x5e6340}[season], mix(dim, light, .30f)), sky[5], .30f + .22f * row), sky[4], haze);
            int ground = mix(times(MEADOW[season], mix(dim, light, .52f)), sky[4], haze * .8f);
            Path bank = new Path();
            bank.moveTo(0, shore + 1);
            for (int x = 0; x <= w; x += 12) bank.lineTo(x, base - 10 * u * noise(x / (float) w * 9, 30 + row * 4) * (3 - row) * .6f);
            bank.lineTo(w, shore + 1);
            bank.close();
            p.setColor(fade(ground, 1));
            c.drawPath(bank, p);
            int many = 125 - row * 22;
            for (int i = 0; i < many; i++) {
                float a = (i + r.nextFloat()) / many, thick = ease(.30f, .62f, noise(a * 5.5f, 50 + row * 3));
                if (r.nextFloat() > .22f + thick) continue;
                if (row == 2 && Math.abs(a - house()) < .036f) continue;
                float x = a * w, y = base - between(-2, 5) * u, s = (between(20, 50) + 44 * thick * r.nextFloat()) * (.75f + .28f * row) * u;
                boolean leafs = season != 0 && r.nextFloat() < new float[]{0, .46f, .34f, .56f}[season];
                if (leafs) leafy(x, y, s * .86f, haze);
                else spruce(x, y, s, mix(dark, sky[5], r.nextFloat() * .28f), season == 0 ? .62f - .10f * row : 0, 1.4f);
            }
        }
        cabin();
    }

    float house() {
        return (side > 0 ? .30f : .62f) + .10f * at(9, 4);
    }

    void cabin() {
        float x = w * house(), y = h * SHORE - 4 * u, s = 44 * u;
        boolean lamps = night > 0 || low > .55f;
        p.setColor(fade(times(0x7a5444, mix(dim, light, .55f)), 1));
        c.drawRect(x - s * .6f, y - s * .52f, x + s * .6f, y, p);
        p.setColor(fade(times(0x5d4a48, mix(dim, light, .5f)), 1));
        c.drawRect(x + s * .24f, y - s * 1.16f, x + s * .38f, y - s * .7f, p);
        smokeX = x + s * .31f;
        smokeY = y - s * 1.2f;
        Path roof = new Path();
        roof.moveTo(x - s * .78f, y - s * .46f);
        roof.lineTo(x - s * .40f, y - s * 1.02f);
        roof.lineTo(x + s * .40f, y - s * 1.02f);
        roof.lineTo(x + s * .78f, y - s * .46f);
        roof.close();
        p.setColor(fade(times(season == 0 ? 0xf6f9ff : 0x5a3a38, mix(dim, light, .66f)), 1));
        c.drawPath(roof, p);
        for (float a : new float[]{-.34f, 0, .34f}) {
            p.setColor(fade(lamps ? 0xffd488 : times(0x8fa9bd, light), 1));
            c.drawRect(x + (a - .09f) * s, y - s * .36f, x + (a + .09f) * s, y - s * (a == 0 ? 0 : .14f), p);
        }
        if (lamps) glow(x, y - s * .25f, s * 3.4f, 0xffb050, .42f);
        if (month == 12 || month == 1 && day < 7) christmas(x - side * s * 1.75f, y + u, s * 1.9f);
    }

    void christmas(float x, float y, float tall) {
        int[] colors = {0xff5a4d, 0xffd062, 0x7be08c, 0x6fb4ff, 0xffa3da};
        spruce(x, y, tall, mix(times(0x2f5a48, mix(dim, light, .4f)), sky[5], .3f), season == 0 ? .5f : 0, 1.5f);
        for (int i = 0; i < 26; i++) {
            float down = between(.12f, .92f), bx = x + between(-1, 1) * tall * .16f * down, by = y - tall * (1 - down);
            glow(bx, by, 7 * u, colors[i % 5], .6f);
            p.setColor(fade(mix(colors[i % 5], 0xffffff, .4f), 1));
            c.drawCircle(bx, by, 1.5f * u, p);
        }
        glow(x, y - tall, 22 * u, 0xffe6a0, .95f);
        p.setColor(0xfffff6d8);
        c.drawCircle(x, y - tall, 2.6f * u, p);
    }

    /** The lake is the picture above it, upside down, stirred by small waves. */
    void water() {
        int shore = (int) (h * SHORE), deepest = mix(sky[5], sky[1], .30f);
        int[] above = new int[w * shore];
        System.arraycopy(dots, 0, above, 0, above.length);
        share(h - shore, (from, to) -> {
            for (int y = from; y < to; y++) {
                float near = y / (float) (h - shore), wave = 26 / (near * 2.2f + .10f);
                for (int x = 0; x < w; x++) {
                    float ripple = noise(x * .012f / (.25f + near) + 5, y * .42f / (.35f + near)) - .5f, fine = noise(x * .05f / (.3f + near), y * 1.1f / (.4f + near) + 40) - .5f;
                    int sx = Math.max(0, Math.min(w - 1, (int) (x + (ripple * 16 + fine * 9) * (.12f + near) * u)));
                    float up = y * 1.12f + (ripple * 34 + fine * 12) * near * u + 1;
                    int a = Math.max(0, Math.min(shore - 1, shore - 1 - (int) up)), b = Math.max(0, Math.min(shore - 1, a - 1 - (int) (near * 9 * u)));
                    int seen = mix(above[a * w + sx], above[b * w + sx], .5f);
                    int color = mix(times(seen, 0xe6ecf4), deepest, .10f + .42f * near + ripple * .16f);
                    float off = Math.abs(x - sunX) / (h * (.035f + .10f * near)), sparkle = ease(.60f, .82f, noise(x * .035f / (.2f + near), y * .8f / (.3f + near) + 9)) * (float) Math.exp(-off * off);
                    color = add(color, sun, sparkle * (night > .75f ? .55f : .30f + .45f * low) * (1 - near * .4f));
                    if (y < 5) color = mix(mix(sky[4], color, .45f), color, y / 5f);
                    dots[(shore + y) * w + x] = color;
                }
            }
        });
    }

    void foreground() {
        int dark = mix(sky[5], 0x000000, .12f), ground = season == 0 ? mix(times(0xe8f0fb, mix(dim, light, .58f)), sky[5], .12f) : mix(times(MEADOW[season], mix(dim, light, .22f)), sky[5], .62f);
        float big = side > 0 ? 0 : 1;
        // Tall trees frame both sides. The nearest stand on the banks, below the picture.
        for (int pass = 0; pass < 2; pass++) for (int edge = 0; edge < 2; edge++) {
            boolean main = edge == big;
            int many = main ? 5 : 3;
            for (int i = 0; i < many; i++) {
                float from = pass == 0 ? .15f : .085f, x = between(-.02f, main ? from : from * .72f), s = (main ? between(300, 520) : between(210, 380)) * (pass == 0 ? .74f : 1.05f) * u;
                float y = h * (pass == 0 ? .86f : 1.0f) + between(-10, 24) * u;
                x = edge == 0 ? x * w : w - x * w;
                spruce(x, y, s, mix(dark, sky[3], pass == 0 ? .17f : .04f), season == 0 ? pass == 0 ? .30f : .16f : 0, 1.15f);
            }
            Path bank = new Path();
            float y = h * (pass == 0 ? .845f : .945f), reach = pass == 0 ? .30f : .60f;
            bank.moveTo(edge == 0 ? 0 : w, h);
            for (int i = 0; i <= 60; i++) {
                float t = i / 60f, x = t * reach * w, down = (h - y) * (float) Math.pow(t, 1.7) + (noise(t * 13, 70 + pass * 3 + edge) - .5f) * 16 * u * (1 - t);
                bank.lineTo(edge == 0 ? x : w - x, y + down);
            }
            bank.close();
            p.setColor(fade(pass == 0 ? mix(ground, sky[3], .12f) : ground, 1));
            c.drawPath(bank, p);
        }
        if (season == 1 || season == 2) for (int i = 0; i < 260; i++) {
            float x = (i % 2 == 0 ? r.nextFloat() * .34f : 1 - r.nextFloat() * .34f) * w, y = h * between(.95f, 1.0f) + 18 * u * Math.abs(x / w - .5f) * -1;
            p.setStrokeWidth(1.6f * u);
            p.setColor(fade(mix(ground, sky[5], .3f), .9f));
            float top = y - between(6, 24) * u;
            c.drawLine(x, y + 8 * u, x + between(-3, 3) * u, top, p);
            p.setColor(fade(times(new int[]{0xffd9e6, 0xffffff, 0xc9b2f2, 0xffe08a}[r.nextInt(4)], mix(dim, light, .7f)), .95f));
            c.drawCircle(x, top, between(1.6f, 3.6f) * u, p);
        }
        if (month == 10) for (int i = 0; i < 5; i++) pumpkin((big == 0 ? between(.02f, .24f) : between(.76f, .98f)) * w, h * between(.955f, .985f), between(13, 22) * u);
    }

    void pumpkin(float x, float y, float s) {
        glow(x, y, s * 4, 0xff9a3c, .35f);
        for (int j = -2; j <= 2; j++) {
            p.setColor(fade(mix(0xf08a28, 0xa84a10, Math.abs(j) * .3f), 1));
            c.drawOval(new RectF(x + j * s * .42f - s * .5f, y - s * .8f, x + j * s * .42f + s * .5f, y + s * .7f), p);
        }
    }

    /** Darkens the edges a little, so white words can be read, and adds fine grain so the sky has no bands. */
    void finish() {
        shader(new LinearGradient(0, 0, 0, h * .30f, fade(sky[5], .38f), fade(sky[5], 0), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h * .30f, p);
        shader(new LinearGradient(0, h * .74f, 0, h, fade(sky[5], 0), fade(sky[5], .50f), Shader.TileMode.CLAMP));
        c.drawRect(0, h * .74f, w, h, p);
        p.setShader(null);
        bitmap.getPixels(dots, 0, w, 0, 0, w, h);
        share(h, (from, to) -> {
            int grain = from * 7919 + 13;
            for (int i = from * w; i < to * w; i++) {
                grain = grain * 1103515245 + 12345;
                int d = (grain >> 16 & 7) - 3, now = dots[i];
                int red = (now >> 16 & 255) + d, green = (now >> 8 & 255) + d, blue = (now & 255) + d;
                dots[i] = 0xff000000 | Math.max(0, Math.min(255, red)) << 16 | Math.max(0, Math.min(255, green)) << 8 | Math.max(0, Math.min(255, blue));
            }
        });
        bitmap.setPixels(dots, 0, w, 0, 0, w, h);
    }
}
