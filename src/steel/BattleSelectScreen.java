package net.minecraft.client.gui.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.SteelHangar;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;
import net.minecraft.resources.ResourceLocation;
import steel.client.BattleConfig;
import steel.client.Lineup;
import steel.client.BattleStarter;
import steel.client.Profile;
import steel.client.GzlGateway;
import steel.client.GzlLoginScreen;

/** 平面地图出生选择：选队列载具、选出生点、加入战役。 */
public class BattleSelectScreen extends Screen {
    private static final ResourceLocation MAP = new ResourceLocation("minecraft", "textures/gui/battle_map.png");
    private static final int GOLD = 0xFFC9A227;
    private static final int PANEL = 0xDD101820;
    private static final int LINE = 0xFF43505E;

    private final long openedAt = UiKit.now();
    private int sel = BattleConfig.lineupIndex;
    private String previewRequest;
    private int mapX, mapY, mapW, mapH;
    private int pendingAction; // 1=改装 2=辅助载具，等预览车切换完成后再打开
    private double spawnX = BattleConfig.spawnX, spawnZ = BattleConfig.spawnZ;

    public BattleSelectScreen() { super(Component.m_237113_("加入战役")); }

    private boolean joining;

    @Override protected void m_7856_() {
        if (!GzlGateway.isAuthenticated()) { GzlGateway.showLogin("请先登录 GZL 账号并连接服务器"); return; }
        java.util.Objects.requireNonNull(this.f_96541_);
        if (Lineup.IDS[sel] != null) BattleStarter.setPreviewVehicle(Lineup.IDS[sel]);
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        if (!GzlGateway.isAuthenticated()) { GzlGateway.requireLogin(); return; }
        Profile.ensureLoaded();
        int w = f_96543_, h = f_96544_;
        boolean compact = h < 340; // 小窗口（864x480 等）：信息收进右侧面板，避免压到“加入战役”按钮
        SteelHangar.draw(gg, MAP, w, h);
        gg.m_280509_(0, 0, w, h, 0x66000000);
        // 顶栏
        gg.m_280509_(0, 0, w, 36, 0xEE080B0F);
        gg.m_280509_(0, 34, w, 36, GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_("战役 · 限时混战"), 16, 12, 0xFFE6E9EC);
        gg.m_280430_(f_96547_, Component.m_237113_("选择载具"), w - 210, 12, 0xFF9AA4AD);

        // 顶部队列
        int sw = (w - 32) / 5;
        for (int i = 0; i < 5; i++) {
            int x = 16 + i * sw, y = 42 + (int) ((1f - UiKit.easeOut(openedAt + i * 45L, 260L)) * 16f), ww = sw - 8, hh = 46;
            boolean hovCard = mouseX >= x && mouseX <= x + ww && mouseY >= y && mouseY <= y + hh;
            if (i == sel || hovCard) UiKit.glow(gg, x, y, ww, hh, i == sel ? UiKit.GOLD : UiKit.CYAN, 0.7f);
            gg.m_280509_(x, y, x + ww, y + hh, i == sel ? 0xEE2B3A4A : (hovCard ? 0xEE1C2A38 : 0xDD141C24));
            gg.m_280509_(x, y, x + ww, y + 1, i == sel ? GOLD : LINE);
            gg.m_280430_(f_96547_, Component.m_237113_("" + (i + 1)), x + 4, y + 3, GOLD);
            if (i == sel) {
                boolean aux = hasAuxiliary();
                int modLeft = x + ww - (aux ? 124 : 58);
                gg.m_280509_(modLeft, y + 4, modLeft + 54, y + 20, 0xEEB73328);
                gg.m_280430_(f_96547_, Component.m_237113_("改装"), modLeft + 7, y + 8, 0xFFFFFFFF);
                if (aux) {
                    int auxLeft = x + ww - 62;
                    gg.m_280509_(auxLeft, y + 4, auxLeft + 58, y + 20, 0xEE2B5A3A);
                    gg.m_280430_(f_96547_, Component.m_237113_("辅助载具"), auxLeft + 5, y + 8, 0xFFFFFFFF);
                }
            }
            if (Lineup.NAMES[i] != null) {
                SteelHangar.icon(gg, Lineup.ICONS[i], x + 12, y + 8, 28, 28);
                // 名字放到按钮下面一行，长名字自动缩小字号显示完整，不再截断
                SteelHangar.fitText(gg, f_96547_, Lineup.NAMES[i], x + 44, y + 24, ww - 44 - 6, 0xFFE6E9EC);
            }
        }

        // 地图区域
        int mapOff = -(int) ((1f - UiKit.easeOut(openedAt, 320L)) * 26f);
        mapX = 16 + mapOff; mapY = 100; mapW = (int) (w * 0.72); mapH = compact ? h - 140 : h - 180;
        gg.m_280509_(mapX - 2, mapY - 2, mapX + mapW + 2, mapY + mapH + 2, 0xEE2A2A22);
        gg.m_280509_(mapX, mapY, mapX + mapW, mapY + mapH, 0x55000000);
        // 网格
        for (int i = 1; i < 8; i++) gg.m_280509_(mapX + mapW * i / 8, mapY, mapX + mapW * i / 8 + 1, mapY + mapH, 0x443F4A35);
        for (int i = 1; i < 6; i++) gg.m_280509_(mapX, mapY + mapH * i / 6, mapX + mapW, mapY + mapH * i / 6 + 1, 0x443F4A35);
        UiKit.radarSweep(gg, mapX + mapW / 2, mapY + mapH / 2, mapW / 2 - 8, mapH / 2 - 8, 0x66C9A227);
        UiKit.scanlines(gg, mapW, mapH, 120);
        {
            long mt = UiKit.now();
            int[][] blips = {{-44, -28, 0}, {38, 12, 1}, {-12, 34, 1}, {62, -20, 0}, {10, -40, 1}};
            for (int bi = 0; bi < blips.length; bi++) {
                int bx = mapX + mapW / 2 + (int) (blips[bi][0] * mapW / 200.0);
                int by = mapY + mapH / 2 + (int) (blips[bi][1] * mapH / 140.0);
                float ph = (float) ((mt / 1600.0 + bi * 0.23) % 1.0);
                int col = blips[bi][2] == 0 ? 0xFFFF6A5A : 0xFF5CC8FF;
                UiKit.roundFill(gg, bx - 2, by - 2, 5, 5, col, 2);
                int rr = 6 + (int) (ph * 16);
                for (int a = 0; a < 24; a++) {
                    double an = a * Math.PI * 2 / 24;
                    int qx = (int) (bx + Math.cos(an) * rr), qy = (int) (by + Math.sin(an) * rr * 0.8);
                    gg.m_280509_(qx, qy, qx + 2, qy + 1, UiKit.alpha(col & 0xFFFFFF, (1f - ph) * 0.5f));
                }
            }
        }
        // 左侧信息
        int px = (int) (w * 0.75) + (int) ((1f - UiKit.easeOut(openedAt + 60L, 320L)) * 34f), pw = w - (int) (w * 0.75) - 16;
        gg.m_280509_(px, 100, px + pw, compact ? h - 8 : h - 80, PANEL);
        gg.m_280430_(f_96547_, Component.m_237113_("出战载具"), px + 10, compact ? 106 : 112, GOLD);
        if (compact) {
            if (Lineup.NAMES[sel] != null) {
                SteelHangar.icon(gg, Lineup.ICONS[sel], px + 8, 120, 28, 28);
                SteelHangar.fitText(gg, f_96547_, Lineup.NAMES[sel], px + 42, 124, pw - 42 - 8, 0xFFE6E9EC);
                gg.m_280430_(f_96547_, Component.m_237113_(Lineup.TYPES[sel]), px + 42, 138, 0xFF9AA4AD);
            }
            String[] info = {"任务目标", "· 10 分钟内击毁更多敌方载具", "· 击毁 / 胜利可获研发点与银币", "研发点 " + Profile.fmt(Profile.rp) + " · 银币 " + Profile.fmt(Profile.sl), "模式：限时混战"};
            for (int i = 0; i < info.length; i++) SteelHangar.fitText(gg, f_96547_, info[i], px + 10, 158 + i * 11, pw - 20, 0xFFB8C1CB);
        } else {
            if (Lineup.NAMES[sel] != null) {
                SteelHangar.icon(gg, Lineup.ICONS[sel], px + 10, 130, 36, 36);
                SteelHangar.fitText(gg, f_96547_, Lineup.NAMES[sel], px + 54, 134, pw - 54 - 8, 0xFFE6E9EC);
                gg.m_280430_(f_96547_, Component.m_237113_(Lineup.TYPES[sel]), px + 54, 150, 0xFF9AA4AD);
            }
            String[] info = {"任务目标", "· 10 分钟内击毁更多敌方载具", "· 击毁 / 胜利可获研发点与银币", "", "研发点：" + Profile.fmt(Profile.rp), "银币：" + Profile.fmt(Profile.sl), "模式：限时混战"};
            for (int i = 0; i < info.length; i++) SteelHangar.fitText(gg, f_96547_, info[i], px + 10, 190 + i * 14, pw - 20, 0xFFB8C1CB);
        }

        // 加入战役按钮
        int bw = 220, bh = compact ? 30 : 34, bx = w - bw - 20, by = h - (compact ? 38 : 58) + (int) ((1f - UiKit.easeOut(openedAt + 160L, 300L)) * 22f);
        boolean hover = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
        // 加入按钮：金属框 + 斜纹 + 移动箭头 + 呼吸光 + 悬停流光 + 按下涟漪
        UiKit.actionButton(gg, bx, by, bw, bh, "加入战役", hover, true, "join", 0xFFE24A3B);
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        int w = f_96543_, h = f_96544_;
        boolean compact = h < 340;
        if (my >= 42 && my <= 88) {
            int sw = (w - 32) / 5;
            for (int i = 0; i < 5; i++) {
                int x = 16 + i * sw, ww = sw - 8;
                if (mx >= x && mx <= x + ww) {
                    if (i == sel && my <= 62) {
                        boolean aux = hasAuxiliary();
                        int modLeft = x + ww - (aux ? 124 : 58);
                        if (mx >= modLeft && mx <= modLeft + 54) { openModding(); return true; }
                        if (aux) {
                            int auxLeft = x + ww - 62;
                            if (mx >= auxLeft && mx <= auxLeft + 58) { openAuxiliary(); return true; }
                        }
                    }
                    if (sel != i) {
                        sel = i; pendingAction = 0;
                        if (Lineup.IDS[i] != null) BattleStarter.setPreviewVehicle(Lineup.IDS[i]);
                    }
                    return true;
                }
            }
        }
        int bw = 220, bh = compact ? 30 : 34, bx = w - bw - 20, by = h - (compact ? 38 : 58);
        if (mx >= bx && mx <= bx + bw && my >= by && my <= by + bh) {
            UiKit.press("join");
            if (Lineup.IDS[sel] == null) {
                int next = -1;
                for (int j = 0; j < 5; j++) if (Lineup.IDS[j] != null) { next = j; break; }
                if (next < 0) {
                    this.f_96541_.m_91152_(new SteelPopupScreen(this, "无法加入战役", "当前出战队列无可用载具", "请先在科技树里装配出战载具"));
                    return true;
                }
                sel = next;
            }
            if (joining) return true;
            String vid = Lineup.IDS[sel];
            if (vid == null || !Profile.isUnlockedById(vid)) {
                this.f_96541_.m_91152_(new SteelPopupScreen(this, "无法加入战役", "该载具未解锁", "请先在科技树中研发并装配已解锁载具"));
                return true;
            }
            joining = true;
            // 先在服务端登记对局（校验载具已解锁）；服务端允许才真正部署
            GzlGateway.startBattle(vid, (result, err) -> {
                joining = false;
                boolean ok = err == null && result != null && result.has("ok") && result.get("ok").getAsBoolean();
                if (!ok) {
                    String e = err != null ? err : (result != null && result.has("error") ? result.get("error").getAsString() : "无法连接 GZL 服务器");
                    this.f_96541_.m_91152_(new SteelPopupScreen(this, "无法加入战役", e, "请检查网络/重新登录后再试"));
                    return;
                }
                BattleStarter.deploy(sel, 0, 0);
                this.f_96541_.m_91152_(null);
            });
            return true;
        }
        return super.m_6375_(mx, my, button);
    }

    private org.ywzj.vehicle.entity.vehicle.AbstractVehicle findPreview() {
        if (this.f_96541_.f_91073_ == null) return null;
        int pid = BattleStarter.previewEntityId();
        String want = Lineup.IDS[sel];
        org.ywzj.vehicle.entity.vehicle.AbstractVehicle idMatch = null, any = null;
        double idBest = 1e9, anyBest = 1e9;
        for (var e : this.f_96541_.f_91073_.m_104735_()) {
            if (!(e instanceof org.ywzj.vehicle.entity.vehicle.AbstractVehicle v)) continue;
            if (pid >= 0 && v.m_19879_() == pid) return v;   // 当前预览车的实体 ID（最可靠）
            double d = v.m_20275_(this.f_96541_.f_91074_.m_20185_(), this.f_96541_.f_91074_.m_20186_(), this.f_96541_.f_91074_.m_20189_());
            boolean match = want != null && v.getVehicleId() != null && want.equals(v.getVehicleId().toString());
            if (match && d < idBest) { idBest = d; idMatch = v; }
            if (d < anyBest) { anyBest = d; any = v; }
        }
        if (idMatch != null && idBest < 40000.0) return idMatch;
        return (any != null && anyBest < 40000.0) ? any : null;
    }

    private boolean previewMatchesSelection() {
        var pv = findPreview();
        String want = Lineup.IDS[sel];
        return pv != null && want != null && pv.getVehicleId() != null && want.equals(pv.getVehicleId().toString());
    }

    /** 由客户端 tick 调用：等预览车切换完成后再打开改装/辅助载具界面，避免打开成上一辆车的改装 */
    public void pollPendingAction() {
        if (pendingAction != 0 && previewMatchesSelection()) {
            int a = pendingAction;
            pendingAction = 0;
            if (a == 1) openModding(); else openAuxiliary();
        }
    }

    private void openModding() {
        try {
            String want = Lineup.IDS[sel];
            org.ywzj.vehicle.entity.vehicle.AbstractVehicle found = findPreview();
            if (found != null && want != null && found.getVehicleId() != null && !want.equals(found.getVehicleId().toString())) {
                BattleStarter.setPreviewVehicle(want);
                pendingAction = 1;
                return;
            }
            if (found != null) {
                String id = Lineup.IDS[sel] == null ? "" : Lineup.IDS[sel];
                boolean rvp = id.startsWith("rvp:") || id.startsWith("rvp_");
                var cls = Class.forName(rvp ? "org.ywzj.rvp.client.screen.RVP_AuiVariantScreen"
                        : "org.ywzj.vehicle.client.screen.VehicleWeaponSelectScreen");
                var ctor = cls.getConstructor(org.ywzj.vehicle.entity.vehicle.AbstractVehicle.class, net.minecraft.client.gui.screens.Screen.class);
                this.f_96541_.m_91152_((net.minecraft.client.gui.screens.Screen) ctor.newInstance(found, this));
            }
        } catch (Throwable ignored) {}
    }

    private void openAuxiliary() {
        try {
            String want = Lineup.IDS[sel];
            org.ywzj.vehicle.entity.vehicle.AbstractVehicle found = findPreview();
            if (found != null && want != null && found.getVehicleId() != null && !want.equals(found.getVehicleId().toString())) {
                BattleStarter.setPreviewVehicle(want);
                pendingAction = 2;
                return;
            }
            if (found != null) {
                var cls = Class.forName("org.ywzj.rvp.client.screen.RVP_AuiAuxiliaryVehicleScreen");
                var ctor = cls.getConstructor(org.ywzj.vehicle.entity.vehicle.AbstractVehicle.class, net.minecraft.client.gui.screens.Screen.class);
                this.f_96541_.m_91152_((net.minecraft.client.gui.screens.Screen) ctor.newInstance(found, this));
            }
        } catch (Throwable ignored) {}
    }

    /** 该载具是否有「自定义辅助载具」选项（RVP deployable_uav） */
    private boolean hasAuxiliary() {
        try {
            String id = Lineup.IDS[sel];
            if (id == null || !(id.startsWith("rvp:") || id.startsWith("rvp_"))) return false;
            var opts = org.ywzj.rvp.config.RVP_DeployableUavCatalog.getOptions(new net.minecraft.resources.ResourceLocation(id));
            return opts != null && !opts.isEmpty();
        } catch (Throwable t) { return false; }
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        // ESC 打开暂停菜单，不直接暴露世界
        if (key == 256) { this.f_96541_.m_91152_(new PauseScreen(false)); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
