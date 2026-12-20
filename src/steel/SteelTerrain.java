package steel.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** 一次性静态地形网格：3096x3096 战场，方块只留碰撞。 */
public final class SteelTerrain {
    private static final int GRID = 768;
    private static final int HMAP = 2000;
    private static final int WORLD = 2000;
    private static VertexBuffer vbo;
    private static boolean init;
    private static short[] heights;
    private static NativeImage sat;
    private static boolean logged;

    private SteelTerrain() {}

    public static void render(PoseStack pose, double camX, double camY, double camZ, Matrix4f proj) {
        if (!init) init();
        if (vbo == null) return;
        RenderSystem.setShader(GameRenderer::m_172811_);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) return;
        if (!logged) { logged = true; System.out.println("[steel] static terrain draw"); }
        Matrix4f model = new Matrix4f(pose.m_85850_().m_252922_());
        model.translate((float) -camX, (float) -camY, (float) -camZ);
        vbo.m_253207_(model, proj, shader);
    }

    private static void init() {
        init = true;
        try {
            try (InputStream in = SteelTerrain.class.getResourceAsStream("/steel/height.bin")) {
                if (in == null) { System.out.println("[steel] height missing"); return; }
                byte[] b = in.readAllBytes();
                heights = new short[b.length / 2];
                ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(heights);
            }
            try (InputStream in = SteelTerrain.class.getResourceAsStream("/assets/minecraft/textures/gui/steel_satellite.png")) {
                if (in != null) sat = NativeImage.m_85058_(in);
            }
            build();
        } catch (Throwable t) {
            System.out.println("[steel] terrain init failed: " + t);
            vbo = null;
        }
    }

    private static void build() {
        Tesselator tess = Tesselator.m_85913_();
        BufferBuilder b = tess.m_85915_();
        b.m_166779_(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.f_85815_);
        for (int gz = 0; gz < GRID; gz++) {
            for (int gx = 0; gx < GRID; gx++) {
                float x0 = gx * (float) WORLD / GRID, x1 = (gx + 1) * (float) WORLD / GRID;
                float z0 = gz * (float) WORLD / GRID, z1 = (gz + 1) * (float) WORLD / GRID;
                int ix0 = Math.min(HMAP - 1, (int) (x0 / WORLD * HMAP)), ix1 = Math.min(HMAP - 1, (int) (x1 / WORLD * HMAP));
                int iz0 = Math.min(HMAP - 1, (int) (z0 / WORLD * HMAP)), iz1 = Math.min(HMAP - 1, (int) (z1 / WORLD * HMAP));
                float y00 = h(ix0, iz0), y10 = h(ix1, iz0), y01 = h(ix0, iz1), y11 = h(ix1, iz1);
                vert(b, x0, y00, z0, ix0, iz0);
                vert(b, x0, y01, z1, ix0, iz1);
                vert(b, x1, y11, z1, ix1, iz1);
                vert(b, x0, y00, z0, ix0, iz0);
                vert(b, x1, y11, z1, ix1, iz1);
                vert(b, x1, y10, z1, ix1, iz0);
            }
        }
        vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vbo.m_231221_(b.m_231168_());
        System.out.println("[steel] static terrain mesh " + GRID);
    }

    private static float h(int x, int z) {
        int i = z * HMAP + x;
        if (i < 0 || i >= heights.length) return 64f;
        return heights[i] & 0xFFFF;
    }

    private static void vert(BufferBuilder b, float x, float y, float z, int ix, int iz) {
        int rgb = 0x7a8f5a;
        if (sat != null) {
            int px = Math.min(sat.m_84982_() - 1, ix * sat.m_84982_() / HMAP);
            int pz = Math.min(sat.m_85084_() - 1, iz * sat.m_85084_() / HMAP);
            rgb = sat.m_84985_(px, pz) & 0xFFFFFF;
        }
        b.m_5483_(x, y, z).m_85950_(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 1f).m_5752_();
    }
}
