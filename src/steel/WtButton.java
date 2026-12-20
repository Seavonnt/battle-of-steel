package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** War Thunder 风格按钮：渐变底 + 圆角 + 金色描边 + 悬停发光。 */
public class WtButton extends Button {
    private final String animId;
    public WtButton(int x, int y, int w, int h, Component text, OnPress press) {
        super(x, y, w, h, text, press, p -> p.get());
        this.animId = "wt:" + text.getString() + ":" + x + ":" + y + ":" + w;
    }

    @Override
    public void m_5691_() {
        UiKit.press(animId);
        super.m_5691_();
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        boolean hover = mouseX >= m_252754_() && mouseX < m_252754_() + m_5711_()
                && mouseY >= m_252907_() && mouseY < m_252907_() + m_93694_();
        int x = m_252754_(), y = m_252907_(), w = m_5711_(), h = m_93694_();
        float ha = UiKit.hoverAnim(animId, hover);
        boolean down = UiKit.pressAge(animId) < 0.10f;
        int yy = y + (down ? 1 : 0);
        if (ha > 0.02f) {
            UiKit.glow(gg, x, yy, w, h, UiKit.GOLD, 0.35f + 0.55f * ha);
            UiKit.roundFill(gg, x + 2, y + h + 1, w - 4, 3, UiKit.alpha(0x000000, 0.4f * ha), 2);
        } else {
            UiKit.roundFill(gg, x + 2, y + h, w - 4, 2, 0x55000000, 1);
        }
        int top = ha > 0.2f ? 0xFF33506A : 0xFF1A2836, bot = ha > 0.2f ? 0xFF1B2E42 : 0xFF101A25;
        UiKit.roundFill(gg, x, yy, w, h, bot, 4);
        UiKit.gradient(gg, x + 1, yy + 1, w - 2, h - 2, top, bot);
        UiKit.gradient(gg, x + 3, yy + 2, w - 6, Math.max(2, h / 2 - 2), 0x44FFFFFF, 0x00FFFFFF);
        int edge = ha > 0.2f ? UiKit.GOLD_HI : UiKit.GOLD;
        UiKit.roundFill(gg, x, yy, w, 1, edge, 0);
        UiKit.roundFill(gg, x, yy + h - 1, w, 1, edge, 0);
        gg.m_280509_(x, yy + 2, x + 1, yy + h - 2, UiKit.alpha(UiKit.GOLD, 0.55f));
        gg.m_280509_(x + w - 1, yy + 2, x + w, yy + h - 2, UiKit.alpha(UiKit.GOLD, 0.55f));
        if (ha > 0.02f) UiKit.sweep(gg, x + 3, yy + 2, w - 6, h - 4, ((UiKit.now() % 1800L) / 1800f), UiKit.alpha(0xFFFFFF, 0.5f * ha));
        var font = Minecraft.m_91087_().f_91062_;
        Component text = m_6035_();
        int tw = font.m_92852_(text);
        int tx = x + (w - tw) / 2, ty = yy + (h - 8) / 2;
        gg.m_280430_(font, text, tx + 1, ty + 1, 0xCC000000);
        gg.m_280430_(font, text, tx, ty, ha > 0.2f ? 0xFFFFF6DC : 0xFFE6E9EC);
    }
}
