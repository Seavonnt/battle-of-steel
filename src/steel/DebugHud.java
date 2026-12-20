package steel.client;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** F3 精简：只显示版本、渲染器、坐标、TPS、FPS。 */
public final class DebugHud {
    public static void render(GuiGraphics gg) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91074_ == null || mc.f_91073_ == null) return;
        var p = mc.f_91074_;
        String[] lines = {
            "Battle of Steel (Beta version)",
            "渲染器  " + mc.f_91060_.m_109820_(),
            String.format(java.util.Locale.ROOT, "坐标    %.1f / %.1f / %.1f", p.m_20185_(), p.m_20186_(), p.m_20189_()),
            "TPS     " + (mc.f_91073_.m_104813_()),
            "FPS     " + mc.f_90977_
        };
        int y = 2;
        for (String s : lines) {
            gg.m_280430_(mc.f_91062_, Component.m_237113_(s), 2, y, 0xFFFFFFFF);
            y += 10;
        }
    }
    private DebugHud() {}
}
