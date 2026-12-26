package tv.flow.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Puts Scene's layers together on the graphics chip: clouds drift, the lake ripples, and it mirrors the show. */
class Lake extends GLSurfaceView implements GLSurfaceView.Renderer {
    static final String POINTS = "attribute vec2 spot; varying vec2 at; void main() { at = vec2(spot.x * .5 + .5, .5 - spot.y * .5); gl_Position = vec4(spot, 0., 1.); }";
    static final String COLORS = "#extension GL_OES_EGL_image_external : require\n"
        + "precision highp float; varying vec2 at;"
        + "uniform sampler2D back, land, front, noise, old; uniform samplerExternalOES show; uniform mat4 turn;"
        + "uniform float time, shore, night, low, aurora, shift, cover, behind, dissolve, calm, strength; uniform vec2 sun;"
        + "uniform vec3 bright, under, glow, deep, dark, haze;"
        + "const float WIDE = 1.7778;"
        + "vec4 event(vec2 p) { if (p.y < 0. || p.y > 1. || p.x < 0. || p.x > 1.) return vec4(0.); return texture2D(show, (turn * vec4(p.x, 1. - p.y, 0., 1.)).xy) * strength; }"
        + "vec3 air(vec2 p, float full) {"
        + "  p = clamp(p, vec2(.001), vec2(.999, shore - .001)); vec2 v = vec2(p.x, p.y / shore);"
        + "  vec3 c = texture2D(back, v).rgb;"
        + "  if (night > .1) c += c * (texture2D(noise, p * vec2(9., 5.) + time * vec2(.021, .013)).g - .5) * 1.4 * night * smoothstep(.45, .8, c.b) * smoothstep(.03, .06, distance(p * vec2(WIDE, 1.), sun * vec2(WIDE, 1.)));"  // Stars twinkle.
        + "  if (aurora > .01) for (int i = 0; i < 2; i++) {"
        + "    float k = float(i), a = p.x * 1.7 + k * 3.1;"
        + "    float bend = texture2D(noise, vec2(a * .16 + time * .0016, .3 + k * .37 + time * .0011)).r;"
        + "    float base = .06 + .52 * bend + .05 * k, up = (base - p.y) / (.15 + .10 * texture2D(noise, vec2(a * .5, .7 + k * .2)).r);"
        + "    float folds = .45 + .85 * texture2D(noise, vec2(a * 2.6 + bend * 2. + time * .003, .11 + k * .3 + time * .0024)).g;"
        + "    float strong = smoothstep(.36, .62, texture2D(noise, vec2(a * .22 - time * .0013, .9 + k * .13)).r) * folds;"
        + "    float veil = up < 0. ? exp(up * 14.) : exp(-up * 2.3) * (1. - smoothstep(1.2, 2.2, up));"
        + "    c += mix(vec3(.16, .95, .62), vec3(.46, .30, 1.), clamp(up * .75, 0., 1.)) * veil * strong * aurora * .62;"
        + "  }"
        + "  float far = 1. / (.16 + abs(.60 - p.y)); vec2 q = vec2((p.x * WIDE - .9) * far * .62 + shift + time * .0045, far * 1.5);"
        + "  float bent = texture2D(noise, q * vec2(.10, .11) + time * .0002).r; vec2 n = (q * vec2(1., 1.5) + vec2(bent * 1.6, bent * .9)) * .125;"
        + "  float d = texture2D(noise, n).r, thick = smoothstep(cover, cover + .30, d) * smoothstep(0., .12, p.y + .06);"
        + "  vec2 to = sun - p; float near = 1. / (1. + 9. * dot(to * vec2(WIDE, 1.), to * vec2(WIDE, 1.)));"
        + "  float toward = texture2D(noise, n + clamp(to * vec2(3., 2.), -1., 1.) * vec2(.012, .014)).r;"
        + "  float edge = clamp(.50 + (d - toward) * 3.2 - thick * .30 + near * .45, 0., 1.);"
        + "  c = mix(c, mix(under, bright, edge), thick * (.86 - .36 * night) * (1. - .8 * exp(-dot(to * vec2(WIDE, 1.), to * vec2(WIDE, 1.)) * 260.)));"
        + "  vec4 e = event(p); if (behind > .5) c = c * (1. - e.a) + e.rgb;"
        + "  vec4 l = texture2D(land, v); c = c * (1. - l.a) + l.rgb;"
        + "  if (full > .5 && low > .02) {"  // Sunbeams over the ridges.
        + "    float open = 0., start = texture2D(noise, at * vec2(7.5, 4.2)).b;"
        + "    for (int i = 0; i < 8; i++) { vec2 s = mix(p, sun, (float(i) + start) / 8. * .8); open += 1. - texture2D(land, vec2(s.x, min(s.y / shore, .999))).a; }"
        + "    c += glow * (open / 8.) * near * near * low * .34 * (1. - .6 * night);"
        + "  }"
        + "  float mist = texture2D(noise, vec2(p.x * .9 - time * .0035, p.y * 2.4 + time * .0006)).r * exp(-abs(p.y - shore + .035) * 26.);"
        + "  c = mix(c, haze, clamp(mist * 1.15 - .18, 0., .62));"
        + "  if (behind < .5) c = c * (1. - e.a) + e.rgb;"
        + "  return c;"
        + "}"
        + "void main() {"
        + "  vec3 c;"
        + "  if (at.y < shore) c = air(at, 1.);"
        + "  else {"
        + "    float near = (at.y - shore) / (1. - shore), down = at.y - shore; vec2 s = vec2(at.x * 1920., down * 1080.);"
        + "    float ripple = texture2D(noise, vec2(s.x * .0016 / (.25 + near) + time * .004, s.y * .052 / (.35 + near) - time * .020)).r - .5;"
        + "    float fine = texture2D(noise, vec2(s.x * .0062 / (.30 + near) - time * .011, s.y * .13 / (.40 + near) - time * .045)).g - .5;"
        + "    float swell = (ripple * 34. + fine * 13.) * near / 1080. * calm;"
        + "    vec2 m = vec2(at.x + (ripple * 18. + fine * 10.) * (.10 + near) / 1920. * calm, shore - down * 1.12 - swell);"
        + "    c = mix(air(m, 0.), air(m - vec2(0., near * .010), 0.), .5) * vec3(.90, .925, .957);"
        + "    c = mix(c, deep, clamp(.08 + .40 * near + ripple * .22, 0., 1.));"
        + "    float off = abs(at.x - sun.x) * WIDE / (.035 + .11 * near);"
        + "    float spark = smoothstep(.55, .78, texture2D(noise, vec2(s.x * .0045 / (.20 + near) + time * .006, s.y * .10 / (.30 + near) - time * .05)).g);"
        + "    c += glow * spark * exp(-off * off) * mix(.34 + .50 * low, .62, night) * (1. - .4 * near);"
        + "    c = mix(haze, c, smoothstep(-.012, .030, down));"
        + "    vec4 e = event(at); if (behind < .5) c = c * (1. - e.a) + e.rgb;"
        + "  }"
        + "  vec4 f = texture2D(front, at); c = c * (1. - f.a) + f.rgb;"
        + "  c = mix(c, dark, .34 * (1. - smoothstep(0., .30, at.y)) + .46 * smoothstep(.74, 1., at.y));"
        + "  c += (texture2D(noise, at * vec2(3.75, 2.109)).b - .5) * .016;"
        + "  if (dissolve < 1.) c = mix(texture2D(old, vec2(at.x, 1. - at.y)).rgb, c, dissolve);"
        + "  gl_FragColor = vec4(c, 1.);"
        + "}";

    final Show events;
    final FloatBuffer square = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().put(new float[]{-1, -1, 1, -1, -1, 1, 1, 1});
    final int[] pictures = new int[6];  // back, land, front, noise, old, show
    final float[] turn = new float[16];
    final Handler hand = new Handler(Looper.getMainLooper());
    final Runnable tick = new Runnable() {
        @Override public void run() {
            requestRender();
            long now = SystemClock.uptimeMillis();
            beat = Math.max(beat + 33, now + 8);  // Counted from the last beat, so the pace stays even.
            hand.postAtTime(this, moving ? beat : now + 1000);
        }
    };
    volatile Scene next;
    volatile boolean moving = true, came;
    Scene scene;
    int program, wide, tall;
    long changed, beat;
    SurfaceTexture stream;
    Surface stage;

    Lake(Context context) {
        super(context);
        events = new Show();
        square.position(0);
        setEGLContextClientVersion(2);
        setPreserveEGLContextOnPause(true);
        setRenderer(this);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
    }

    void show(Scene s) {
        next = s;
        requestRender();
    }

    void wake(boolean on) {
        hand.removeCallbacks(tick);
        if (on) tick.run();
    }

    static int part(int kind, String code) {
        int id = GLES20.glCreateShader(kind);
        GLES20.glShaderSource(id, code);
        GLES20.glCompileShader(id);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e("TVFlow", "Shader: " + GLES20.glGetShaderInfoLog(id));
        return id;
    }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, part(GLES20.GL_VERTEX_SHADER, POINTS));
        GLES20.glAttachShader(program, part(GLES20.GL_FRAGMENT_SHADER, COLORS));
        GLES20.glBindAttribLocation(program, 0, "spot");
        GLES20.glLinkProgram(program);
        GLES20.glUseProgram(program);
        GLES20.glGenTextures(6, pictures, 0);
        String[] names = {"back", "land", "front", "noise", "old", "show"};
        for (int i = 0; i < 6; i++) {
            int kind = i == 5 ? GLES11Ext.GL_TEXTURE_EXTERNAL_OES : GLES20.GL_TEXTURE_2D;
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + i);
            GLES20.glBindTexture(kind, pictures[i]);
            GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_MIN_FILTER, i == 3 ? GLES20.GL_LINEAR_MIPMAP_LINEAR : GLES20.GL_LINEAR);
            GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_WRAP_S, i == 3 ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_WRAP_T, i == 3 ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, names[i]), i);
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, grain(), 0);
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        stream = new SurfaceTexture(pictures[5]);
        stream.setDefaultBufferSize(1920, 1080);
        stream.setOnFrameAvailableListener(s -> came = true, hand);
        stage = new Surface(stream);
        if (next == null) next = scene;
        scene = null;
    }

    /** Noise that repeats without a seam: soft clouds in red, finer ripples in green, plain grain in blue. */
    static Bitmap grain() {
        int size = 512;
        int[] dots = new int[size * size];
        float[][] lattice = new float[2][256 * 256];
        java.util.Random r = new java.util.Random(11);
        for (float[] l : lattice) for (int i = 0; i < l.length; i++) l[i] = r.nextFloat();
        Scene.share(size, (from, to) -> {
            java.util.Random own = new java.util.Random(from);
            for (int y = from; y < to; y++) for (int x = 0; x < size; x++) {
                float[] sum = new float[2];
                for (int k = 0; k < 2; k++) {
                    int cells = k == 0 ? 8 : 16;
                    float much = .5f;
                    for (int o = 0; o < 5; o++, cells *= 2, much *= .5f) {
                        float px = x * cells / (float) size, py = y * cells / (float) size;
                        int i = (int) px, j = (int) py, i2 = (i + 1) % cells, j2 = (j + 1) % cells, skip = o * 37;
                        float f = px - i, g = py - j;
                        f = f * f * (3 - 2 * f);
                        g = g * g * (3 - 2 * g);
                        float[] l = lattice[k];
                        float a = l[((j + skip) & 255) << 8 | i], b = l[((j + skip) & 255) << 8 | i2], c = l[((j2 + skip) & 255) << 8 | i], d = l[((j2 + skip) & 255) << 8 | i2];
                        sum[k] += much * (a + (b - a) * f + (c - a) * g + (a - b - c + d) * f * g);
                    }
                }
                dots[y * size + x] = Color.rgb((int) (Math.min(1, sum[0]) * 255), (int) (Math.min(1, sum[1]) * 255), own.nextInt(256));
            }
        });
        return Bitmap.createBitmap(dots, size, size, Bitmap.Config.ARGB_8888);
    }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) {
        wide = w;
        tall = h;
        GLES20.glViewport(0, 0, w, h);
    }

    void number(String name, float value) {
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, name), value);
    }

    void color(String name, int c) {
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, name), Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f);
    }

    void take(Scene s) {
        if (scene != null) {  // Keep the last picture, and dissolve from it.
            GLES20.glActiveTexture(GLES20.GL_TEXTURE4);
            GLES20.glCopyTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGB, 0, 0, wide, tall, 0);
        }
        changed = scene == null ? 0 : SystemClock.uptimeMillis();
        scene = s;
        Bitmap[] layers = {s.back, s.land, s.front};
        for (int i = 0; i < 3; i++) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + i);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, layers[i], 0);
        }
        number("shore", s.shore / (float) s.h);
        number("night", s.night);
        number("low", s.night > .75f ? 0 : s.low);
        number("aurora", s.season == 0 ? s.night : 0);
        number("shift", s.at(1, 7) * 40);
        number("cover", .50f - .07f * s.at(8, 3));
        number("calm", 1);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "sun"), s.sunX / s.w, s.sunY / s.h);
        color("bright", Scene.mix(Scene.mix(s.sky[4], 0xffffff, .30f * (1 - s.night)), s.sun, .35f));
        color("under", Scene.mix(s.sky[1], s.sky[3], .45f));
        color("glow", s.sun);
        color("deep", Scene.mix(s.sky[5], s.sky[1], .30f));
        color("dark", s.sky[5]);
        color("haze", Scene.mix(s.sky[4], s.sky[3], .30f));
    }

    @Override public void onDrawFrame(GL10 gl) {
        Scene fresh = next;
        if (fresh != null) {
            next = null;
            // The last frame has to be on the screen's buffer before it can be copied, so draw it once more.
            if (scene != null) draw();
            take(fresh);
        }
        if (scene == null) {
            GLES20.glClearColor(.11f, .09f, .19f, 1);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            return;
        }
        if (moving) {
            Canvas c = stage.lockHardwareCanvas();
            try {
                c.drawColor(0, PorterDuff.Mode.CLEAR);
                events.draw(c, scene);
            } finally {
                stage.unlockCanvasAndPost(c);
            }
        }
        draw();
    }

    void draw() {
        if (came) {
            came = false;
            GLES20.glActiveTexture(GLES20.GL_TEXTURE5);
            stream.updateTexImage();
            stream.getTransformMatrix(turn);
        }
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "turn"), 1, false, turn, 0);
        number("time", SystemClock.uptimeMillis() % 7200000 / 1000f);
        number("strength", events.strength);
        number("behind", events.behind ? 1 : 0);
        number("dissolve", changed == 0 ? 1 : Math.min(1, (SystemClock.uptimeMillis() - changed) / 2500f));
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, square);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }
}
