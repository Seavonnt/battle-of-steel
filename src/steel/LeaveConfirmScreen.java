package steel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BattleSelectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;

/** 离开载具确认：确认后放弃并判定击毁，回出生选择。 */
public class LeaveConfirmScreen extends Screen {
    private final AbstractVehicle vehicle;
    public LeaveConfirmScreen(AbstractVehicle v) { super(Component.m_237113_("放弃载具")); this.vehicle = v; }

    public static void open(AbstractVehicle v) {
        Minecraft.m_91087_().m_91152_(new LeaveConfirmScreen(v));
    }

    @Override
    protected void m_7856_() {
        int cx = f_96543_ / 2, cy = f_96544_ / 2;
        m_142416_(new WtButton(cx - 110, cy + 20, 220, 26, Component.m_237113_("确认放弃"),
                b -> {
                    BattleStarter.abandonCurrent();
                    Minecraft.m_91087_().m_91152_(new BattleSelectScreen());
                }));
        m_142416_(new WtButton(cx - 110, cy + 56, 220, 26, Component.m_237113_("取消"),
                b -> Minecraft.m_91087_().m_91152_(null)));
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        gg.m_280509_(0, 0, w, h, 0x99000000);
        int pw = 360, ph = 180, px = (w - pw) / 2, py = (h - ph) / 2;
        gg.m_280509_(px, py, px + pw, py + ph, 0xEE101820);
        gg.m_280509_(px, py, px + pw, py + 2, 0xFFC9A227);
        String title = "放弃当前载具？";
        gg.m_280430_(f_96547_, Component.m_237113_(title), px + (pw - f_96547_.m_92895_(title)) / 2, py + 24, 0xFFE6E9EC);
        String sub = "确认后载具将被判定击毁，并返回出生选择";
        gg.m_280430_(f_96547_, Component.m_237113_(sub), px + (pw - f_96547_.m_92895_(sub)) / 2, py + 52, 0xFF9AA4AD);
        super.m_88315_(gg, mx, my, partial);
    }

    @Override public boolean m_7043_() { return false; }
}
