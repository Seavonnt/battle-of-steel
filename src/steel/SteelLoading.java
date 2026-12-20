package steel.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ReloadInstance;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 启动加载动画：用 config/steel_loading/frame_XXXX.png（由 加载动画.mp4 24fps 拆帧）替换加载画面。
 * 规则：
 *  - 加载完成时视频没放完 → 继续放完视频，再渐显进机库；
 *  - 视频放完时加载没完成 → 保持黑屏，直到加载完成再渐显进机库。
 * 帧解码放在后台线程预取（避免渲染线程在加载时被 PNG 解码卡住导致跳帧）；只接管第一次启动的 LoadingOverlay。
 */
public final class SteelLoading {
    public static final int FPS = 15;
    public static final int FRAMES = 201;
    public static final long DURATION_MS = 13367L;
    public static final long FADE_MS = 700L;

    private static boolean firstOverlay = true;
    private static boolean failed = false;
    private static boolean finished = false;
    private static long startMs = -1L;
    private static long fadeStart = -1L;
    private static DynamicTexture tex;
    private static ResourceLocation texId;
    private static int texW = 960, texH = 540;
    private static int appliedFrame = -1;
    private static int nextPlay = 0;
    private static int shownFrames = 0, skippedFrames = 0, renderCalls = 0;

    // 后台预取
    private static final Object LOCK = new Object();
    private static final ArrayDeque<NativeImage> Q_IMG = new ArrayDeque<>();
    private static final ArrayDeque<Integer> Q_IDX = new ArrayDeque<>();
    private static volatile int wanted = 0;
    private static volatile boolean loaderStop = false;
    private static Thread loader;

    private SteelLoading() {}

    public static void fail() { failed = true; }

    private static File dir(Minecraft mc) {
        return new File(mc.f_91069_.getAbsoluteFile(), "config/steel_loading");
    }

    private static void startLoader(Minecraft mc, int from) {
        stopLoader();
        loaderStop = false;
        loader = new Thread(() -> {
            int next = from;
            try {
                while (!loaderStop && next < FRAMES) {
                    // 顺序解码，绝不跳帧（顺序播放时渲染线程需要每一帧；跳帧会让 nextPlay 永远等不到）
                    NativeImage img = null;
                    while (next < FRAMES && img == null) {
                        img = readFrame(mc, next);
                        if (img == null) next++;
                    }
                    if (img == null) break;
                    synchronized (LOCK) {
                        while (!loaderStop && Q_IMG.size() >= 8) LOCK.wait(40);
                        if (loaderStop) { img.close(); break; }
                        Q_IDX.addLast(next);
                        Q_IMG.addLast(img);
                        LOCK.notifyAll();
                    }
                    next++;
                }
            } catch (Throwable t) {
                // 预取失败就停止预取，渲染线程用已解码的帧
            }
        }, "steel-loading-frames");
        loader.setDaemon(true);
        loader.start();
    }

    private static void stopLoader() {
        loaderStop = true;
        synchronized (LOCK) {
            while (!Q_IMG.isEmpty()) Q_IMG.pollFirst().close();
            Q_IDX.clear();
            LOCK.notifyAll();
        }
        if (loader != null) {
            try { loader.join(400); } catch (Throwable ignored) {}
            loader = null;
        }
    }

    /** 由 LoadingOverlay 的渲染注入调用；返回 true 表示这一帧由我们接管（取消原版绘制）。 */
    public static boolean render(GuiGraphics gg, int mouseX, int mouseY, float partial,
                                 Minecraft mc, ReloadInstance reload, Consumer<Optional<Throwable>> onFinish) {
        if (!firstOverlay || failed) return false;
        if (finished) return true;
        if (startMs < 0) {
            int first = 0;
            String sn = System.getProperty("steel.loading.startNanos");
            try {
                if (sn != null) {
                    long el = (System.nanoTime() - Long.parseLong(sn)) / 1_000_000L;
                    startMs = System.currentTimeMillis() - el;
                    first = Integer.parseInt(System.getProperty("steel.loading.nextFrame", "0"));
                    if (first < 0) first = 0;
                    if (first >= FRAMES) first = FRAMES - 1;
                } else {
                    startMs = System.currentTimeMillis();
                }
            } catch (Throwable t) {
                startMs = System.currentTimeMillis();
                first = 0;
            }
            System.out.println("[steel] loading start/resume at frame " + first + " early=" + (sn != null));
            // 首帧同步解码，后面全部后台预取
            try {
                NativeImage img0 = readFrame(mc, first);
                if (img0 != null) {
                    texW = img0.m_84982_();
                    texH = img0.m_85084_();
                    tex = new DynamicTexture(img0);
                    texId = mc.m_91097_().m_118490_("steel_loading", tex);
                    appliedFrame = first;
                    nextPlay = first + 1;
                    shownFrames = 1;
                }
            } catch (Throwable t) {
                System.out.println("[steel] loading first frame failed: " + t);
            }
            if (tex == null) {
                System.out.println("[steel] loading first frame NULL: dir=" + dir(mc));
                failed = true;
                firstOverlay = false;
                return false;
            }
            startLoader(mc, nextPlay);
        }
        renderCalls++;
        int w = gg.m_280182_(), h = gg.m_280206_();
        long elapsed = System.currentTimeMillis() - startMs;
        boolean loadDone;
        try { loadDone = reload.m_7746_(); } catch (Throwable t) { loadDone = true; }
        boolean videoDone = nextPlay >= FRAMES;

        if (videoDone && loadDone) {
            finished = true;
            firstOverlay = false;
            fadeStart = System.currentTimeMillis();
            boolean error = false;
            try {
                reload.m_7748_();
            } catch (Throwable t) {
                error = true;
                try { onFinish.accept(Optional.of(t)); } catch (Throwable ignored) {}
            }
            mc.m_91150_(null);
            if (!error) {
                try { onFinish.accept(Optional.empty()); } catch (Throwable ignored) {}
            }
            System.out.println("[steel] loading video done: frames=" + shownFrames + " skipped=" + skippedFrames + " calls=" + renderCalls + " elapsed=" + elapsed + "ms");
            stopLoader();
            releaseTexture(mc);
            return true;
        }

        // 黑底（视频 16:9 居中适配，其余留黑边）
        gg.m_280509_(0, 0, w, h, 0xFF000000);
        if (!videoDone) {
            int target = (int) (elapsed * FPS / 1000L);
            if (target < 0) target = 0;
            if (target >= FRAMES) target = FRAMES - 1;
            // 顺序播放、绝不跳帧：只有"到时间了"并且后台已经解码出下一帧时，才前进一帧；
            // 渲染掉帧时宁可在当前帧多停一会儿（画面不跳），因为视频本身没有声音，慢一点不影响。
            wanted = Math.min(FRAMES - 1, Math.max(target, nextPlay) + 2);
            boolean advanced = false;
            synchronized (LOCK) {
                LOCK.notifyAll();
                while (!Q_IDX.isEmpty() && Q_IDX.peekFirst() < nextPlay) {
                    Q_IMG.pollFirst().close();
                    Q_IDX.pollFirst();
                }
                if (nextPlay < FRAMES && target >= nextPlay && !Q_IDX.isEmpty() && Q_IDX.peekFirst() == nextPlay) {
                    NativeImage img = Q_IMG.pollFirst();
                    Q_IDX.pollFirst();
                    try {
                        tex.m_117988_(img);
                        tex.m_117985_();
                        appliedFrame = nextPlay;
                        nextPlay++;
                        shownFrames++;
                        advanced = true;
                    } catch (Throwable t) {
                        System.out.println("[steel] loading upload failed: " + t);
                        img.close();
                    }
                }
            }
            if (appliedFrame >= 0) drawTexture(gg, w, h);
        }
        // 视频已放完但加载未完成：保持黑屏（只画了黑底）
        return true;
    }

    private static void drawTexture(GuiGraphics gg, int w, int h) {
        int dw, dh;
        if ((long) w * texH >= (long) h * texW) {
            dw = h * texW / texH;
            dh = h;
        } else {
            dw = w;
            dh = w * texH / texW;
        }
        int dx = (w - dw) / 2, dy = (h - dh) / 2;
        gg.m_280411_(texId, dx, dy, dw, dh, 0f, 0f, texW, texH, texW, texH);
    }

    private static NativeImage readFrame(Minecraft mc, int idx) {
        try {
            File f = new File(dir(mc), String.format("frame_%04d.png", idx));
            if (!f.isFile()) return null;
            try (InputStream in = new FileInputStream(f)) {
                return NativeImage.m_85058_(in);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private static void releaseTexture(Minecraft mc) {
        try {
            if (tex != null && texId != null) mc.m_91097_().m_174784_(texId);
            if (tex != null) tex.close();
        } catch (Throwable ignored) {}
        tex = null;
        texId = null;
        appliedFrame = -1;
    }

    /** 进机库时的渐显系数：1=完全显示，0=全黑。 */
    public static float fadeAlpha() {
        if (fadeStart < 0) return 1f;
        long e = System.currentTimeMillis() - fadeStart;
        if (e >= FADE_MS) { fadeStart = -1; return 1f; }
        float t = e / (float) FADE_MS;
        return 1f - (1f - t) * (1f - t);
    }
}
