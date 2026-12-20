package net.minecraftforge.fml.earlydisplay;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 早期 Forge 加载窗口（fmlearlydisplay）里的视频加载动画。
 * 由 DisplayWindow.renderThreadFunc 在把 Forge 启动画面画到窗口之后调用，直接覆盖成 加载动画.mp4 的帧。
 * 开始时间/下一帧写入系统属性，Minecraft 主窗口的 LoadingOverlay 接手后从同一进度继续播放。
 */
public final class SteelSplash {
    private static final int FPS = 15;
    private static final int FRAMES = 201;
    private static final int TEXW = 960, TEXH = 540;
    private static boolean init, failed;
    private static long startNanos = -1L;
    private static int prog = -1, vao = -1, vbo = -1, tex = -1;
    private static int lastFrame = -1;
    private static String dir;
    private static ByteBuffer quad;

    private SteelSplash() {}

    public static void render() {
        if (failed) return;
        try {
            if (!init) {
                init();
                if (!init) return;
            }
            if (startNanos < 0) {
                startNanos = System.nanoTime();
                System.setProperty("steel.loading.startNanos", Long.toString(startNanos));
            }
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            int target = (int) (elapsedMs * FPS / 1000L);
            if (target < 0) target = 0;
            if (target >= FRAMES) target = FRAMES - 1;
            if (target != lastFrame) {
                loadFrame(target);
                lastFrame = target;
                System.setProperty("steel.loading.nextFrame", Integer.toString(Math.min(FRAMES, target + 1)));
            }
            draw();
        } catch (Throwable t) {
            failed = true;
        }
    }

    private static void init() {
        try {
            dir = System.getProperty("user.dir", ".") + "/config/steel_loading";
            String vs = "#version 150\nin vec2 p;\nout vec2 uv;\nvoid main(){ uv = vec2(p.x * 0.5 + 0.5, 0.5 - p.y * 0.5); gl_Position = vec4(p, 0.0, 1.0); }";
            String fs = "#version 150\nuniform sampler2D tex;\nin vec2 uv;\nout vec4 c;\nvoid main(){ c = texture(tex, uv); }";
            int v = compile(GL20C.GL_VERTEX_SHADER, vs);
            int f = compile(GL20C.GL_FRAGMENT_SHADER, fs);
            if (v < 0 || f < 0) { failed = true; return; }
            prog = GL20C.glCreateProgram();
            GL20C.glAttachShader(prog, v);
            GL20C.glAttachShader(prog, f);
            GL20C.glBindAttribLocation(prog, 0, "p");
            GL20C.glLinkProgram(prog);
            if (GL20C.glGetProgrami(prog, GL20C.GL_LINK_STATUS) == 0) { failed = true; return; }
            GL20C.glDeleteShader(v);
            GL20C.glDeleteShader(f);

            vao = GL30C.glGenVertexArrays();
            GL30C.glBindVertexArray(vao);
            vbo = GL15C.glGenBuffers();
            GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            float[] q = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
            ByteBuffer bb = MemoryUtil.memAlloc(4 * 8);
            FloatBuffer fb = bb.asFloatBuffer();
            fb.put(q).flip();
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, fb, GL15C.GL_STATIC_DRAW);
            GL20C.glEnableVertexAttribArray(0);
            GL20C.glVertexAttribPointer(0, 2, GL20C.GL_FLOAT, false, 0, 0L);
            GL30C.glBindVertexArray(0);

            tex = GL11C.glGenTextures();
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL13C.GL_CLAMP_TO_EDGE);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL13C.GL_CLAMP_TO_EDGE);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, 0);
            quad = MemoryUtil.memAlloc(8 * 4);
            init = true;
            loadFrame(0);
            lastFrame = 0;
            System.setProperty("steel.loading.nextFrame", "1");
        } catch (Throwable t) {
            failed = true;
        }
    }

    private static int compile(int type, String src) {
        int s = GL20C.glCreateShader(type);
        GL20C.glShaderSource(s, src);
        GL20C.glCompileShader(s);
        if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) return -1;
        return s;
    }

    private static void loadFrame(int idx) {
        Path p = Paths.get(dir, String.format("frame_%04d.png", idx));
        if (!Files.isRegularFile(p)) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), ch = stack.mallocInt(1);
            ByteBuffer data = STBImage.stbi_load(p.toString(), w, h, ch, 4);
            if (data == null) return;
            int width = w.get(0), height = h.get(0);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex);
            if (lastFrame < 0 || width != TEXW || height != TEXH || tex == -1) {
                GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, width, height, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, data);
            } else {
                GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, width, height, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, data);
            }
            STBImage.stbi_image_free(data);
        }
    }

    private static void draw() {
        int[] vp = new int[4];
        GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, vp);
        int w = vp[2], h = vp[3];
        if (w <= 0 || h <= 0) return;
        int dw, dh;
        if ((long) w * TEXH >= (long) h * TEXW) { dw = h * TEXW / TEXH; dh = h; }
        else { dw = w; dh = w * TEXH / TEXW; }
        int dx = (w - dw) / 2, dy = (h - dh) / 2;

        GL11C.glDisable(GL11C.GL_BLEND);
        GL11C.glDisable(GL11C.GL_DEPTH_TEST);
        GL11C.glDisable(GL11C.GL_CULL_FACE);
        GL11C.glViewport(0, 0, w, h);
        GL11C.glClearColor(0f, 0f, 0f, 1f);
        GL11C.glClear(GL11C.GL_COLOR_BUFFER_BIT);
        GL11C.glViewport(dx, dy, dw, dh);
        GL20C.glUseProgram(prog);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex);
        GL20C.glUniform1i(GL20C.glGetUniformLocation(prog, "tex"), 0);
        GL30C.glBindVertexArray(vao);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLE_STRIP, 0, 4);
        GL30C.glBindVertexArray(0);
        GL20C.glUseProgram(0);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, 0);
        GL11C.glViewport(0, 0, w, h);
    }
}
