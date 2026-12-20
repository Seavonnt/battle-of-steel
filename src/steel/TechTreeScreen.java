package net.minecraft.client.gui.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.SteelHangar;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import steel.client.Lineup;
import steel.client.Profile;
import steel.client.GzlGateway;
import steel.client.GzlLoginScreen;
import steel.client.VehicleIds;
import steel.client.Weights;
import com.google.gson.JsonObject;

/** 陆军/空军/海军科技树，按载具分支竖线排列。 */
public class TechTreeScreen extends Screen {
    private static final int GOLD = 0xFFC9A227;
    private static final int PANEL = 0xDD111922;
    private static final int CARD = 0xEE1B2733;
    private static final int LINE = 0xFF43505E;

    private static ResourceLocation I(String ns, String id) {
        return new ResourceLocation("minecraft", "textures/gui/tech/" + ns + "_" + id + ".png");
    }

    private static final String[] MODES = {"陆军", "空军"};
    private static final String[][] BRANCH = {
        {"主战坦克", "防空", "支援"},
        {"战斗机", "直升机"}
    };
    private static final String[][][] NAMES = {
        {
            {"M1A2 SEPv2","M1A1 HC","艾布拉姆斯X","T-90M","ZTZ100","VT4A1","ZTZ99B","T-84BM","天马-20"},
            {"LAV-AD","铠甲-S1SM","山毛榉-M3","CS/SA-5","IRIS-T SLM 发射车"},
            {"M1 AGDS","BMPT-72","ZBL-08A","LAV-25"}
        },
        {
            {"歼-16 潜龙","歼-20A 威龙","歼-10C 猛龙","J-15T 飞鲨","F-22A 猛禽","F-16V 蝰蛇","F-14D 超级雄猫","F-14A 波斯猫","阵风C F.3R","Su-57 近卫","EA-18G 咆哮者","歼-16D"},
            {"AH-1Z 武装直升机","MI-28NE 夜间猎人","直-10 武装直升机","AH-64E 阿帕奇"}
        },
    };
    private static final String[][][] SUB = {
        {
            {"主战坦克","主战坦克","主战坦克","主战坦克","主战坦克","主战坦克","主战坦克","主战坦克","主战坦克"},
            {"防空","防空","防空","防空","防空"},
            {"支援车","支援车","步战车","步战车"}
        },
        {
            {"战斗机","战斗机","战斗机","战斗机","战斗机","战斗机","战斗机","战斗机","战斗机","战斗机","战斗机","战斗机"},
            {"直升机","直升机","直升机","直升机"}
        },
    };
    private static final ResourceLocation[][][] ICONS = {
        {
            {I("rvp","m1a2sep"),I("rvp","m1a1hc"),I("rvp","abramsx"),I("rvp","t90m"),I("rvp","ztz100"),I("rvp","vt4"),I("rvp_asia","ztz99b"),I("rvp_eu","t84bm"),I("rvp_asia","cheonma20")},
            {I("rvp","lavad"),I("rvp","ps1sm"),I("rvp","bukm3"),I("rvp","cssa5"),I("rvp_eu","irist_slm_tel")},
            {I("rvp","m1agds"),I("rvp","bmpt72"),I("rvp","zbl08a"),I("rvp","lav25")}
        },
        {
            {I("rvp","j16"),I("rvp","j20a"),I("rvp","j10c"),I("rvp","j15"),I("rvp","f22a"),I("rvp_america","f16v"),I("rvp","f14d"),I("rvp","f14a_iriaf"),I("rvp","rafale"),I("rvp_eu","su57"),I("rvp","ea18g"),I("rvp","j16")},
            {I("rvp","ah1z"),I("rvp","mi28"),I("rvp","z10"),I("rvp","ah64")}
        },
    };

    private int mode = 0;
    private int scroll;
    static {
        steel.client.DragonriseTech.append(NAMES, SUB, ICONS);
        for (int m = 0; m < NAMES.length; m++) {
            for (int b = 0; b < NAMES[m].length; b++) {
                final int mm = m, bb = b;
                int n = Math.min(NAMES[mm][bb].length, Math.min(SUB[mm][bb].length, ICONS[mm][bb].length));
                Integer[] idx = new Integer[n];
                for (int i = 0; i < idx.length; i++) idx[i] = i;
                java.util.Arrays.sort(idx, (a, c) -> {
                    int cmp = Double.compare(
                            Double.parseDouble(Weights.of(NAMES[mm][bb][a])),
                            Double.parseDouble(Weights.of(NAMES[mm][bb][c])));
                    if (cmp != 0) return cmp;
                    // 同权重按 rank 排（如 T-80BVM 排在 T-90M 前面，不能比 T-90M 还靠后）
                    return Integer.compare(Weights.rank(NAMES[mm][bb][a]), Weights.rank(NAMES[mm][bb][c]));
                });
                String[] n2 = new String[idx.length];
                String[] s2 = new String[idx.length];
                ResourceLocation[] i2 = new ResourceLocation[idx.length];
                for (int i = 0; i < idx.length; i++) { n2[i]=NAMES[m][b][idx[i]]; s2[i]=SUB[m][b][idx[i]]; i2[i]=ICONS[m][b][idx[i]]; }
                NAMES[mm][bb]=n2; SUB[mm][bb]=s2; ICONS[mm][bb]=i2;
            }
        }
    }
    private int hoverB = -1, hoverR = -1;
    private int dragB = -1, dragR = -1;
    private boolean dragging;
    private int cardX, cardY, cardW, cardH, colW;
    private static final int TIP_W = 250, TIP_H = 160;
    private boolean tipOn;
    private int tipX, tipY;
    private String toast;
    private long toastUntil;
    private int toastColor = 0xFFE6E9EC;

    private void showToast(String msg, int color) {
        toast = msg;
        toastColor = color;
        toastUntil = System.currentTimeMillis() + 3200L;
    }

    /** 严格按顺序：同一分支中，当前载具前面的所有载具都必须已解锁，才能研发它。 */
    private boolean allBeforeUnlocked(int bIdx, int r) {
        for (int i = 0; i < r; i++) {
            if (!Profile.isUnlocked(NAMES[mode][bIdx][i])) return false;
        }
        return true;
    }

    /** 当前载具前面最早一辆未解锁的载具（按顺序必须先研发它）。 */
    private String firstLockedBefore(int bIdx, int r) {
        for (int i = 0; i < r; i++) {
            if (!Profile.isUnlocked(NAMES[mode][bIdx][i])) return NAMES[mode][bIdx][i];
        }
        return null;
    }

    /** 简介浮层本来要盖住的区域里，底下的文字不再绘制（1.20.1 文字延迟到帧末，fill 盖不住，不跳过就会透出来）。 */
    private boolean underTip(int x, int y, int w, int h) {
        return tipOn && x < tipX + TIP_W && x + w > tipX && y < tipY + TIP_H && y + h > tipY;
    }

    private void text(GuiGraphics gg, String s, int x, int y, int color) {
        if (underTip(x, y, f_96547_.m_92895_(s), 9)) return;
        gg.m_280430_(f_96547_, Component.m_237113_(s), x, y, color);
    }

    private void fitText(GuiGraphics gg, String s, int x, int y, int maxW, int color) {
        if (underTip(x, y, Math.min(f_96547_.m_92895_(s), maxW), 9)) return;
        SteelHangar.fitText(gg, f_96547_, s, x, y, maxW, color);
    }

    private static String fit(net.minecraft.client.gui.Font font, String s, int maxW) {
        if (s == null || font.m_92895_(s) <= maxW) return s == null ? "" : s;
        String ell = "..";
        int n = s.length();
        while (n > 1 && font.m_92895_(s.substring(0, n)) + font.m_92895_(ell) > maxW) n--;
        return s.substring(0, n) + ell;
    }

    public TechTreeScreen() { super(Component.m_237113_("科技树")); }

    @Override protected void m_7856_() {
        if (!GzlGateway.isAuthenticated()) this.f_96541_.m_91152_(new GzlLoginScreen("请先登录 GZL 账号并连接服务器"));
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        hoverB = -1; hoverR = -1;
        if (!GzlGateway.isAuthenticated()) return;
        Profile.ensureLoaded();
        int w = f_96543_, h = f_96544_;
        for (int y = 0; y < h; y++) {
            float t = y / (float) h;
            int r = (int) (10 + 16 * t), g = (int) (14 + 20 * t), b = (int) (18 + 24 * t);
            gg.m_280509_(0, y, w, y + 1, 0xFF000000 | (r << 16) | (g << 8) | b);
        }
        gg.m_280509_(0, 0, w, 42, 0xEE080B0F);
        gg.m_280509_(0, 40, w, 42, GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_("科技树"), 16, 14, 0xFFE6E9EC);
        for (int i = 0; i < MODES.length; i++) drawTab(gg, 140 + i * 70, MODES[i], mode == i);
        String eco = Profile.ecoText();
        int backW = 68, backX = w - backW - 12, backY = 7;
        gg.m_280430_(f_96547_, Component.m_237113_(eco), backX - f_96547_.m_92895_(eco) - 16, 14, 0xFFF0D48A);
        boolean backHov = mouseX >= backX && mouseX <= backX + backW && mouseY >= backY && mouseY <= backY + 26;
        gg.m_280509_(backX, backY, backX + backW, backY + 26, backHov ? 0xEE263748 : 0xCC151E27);
        gg.m_280509_(backX, backY, backX + backW, backY + 1, backHov ? 0xFFFFD37A : LINE);
        steel.client.UiKit.icon(gg, "back", backX + 8, backY + 7, 12, 0xFFFFD37A);
        gg.m_280430_(f_96547_, Component.m_237113_("返回"), backX + 24, backY + 9, 0xFFE6E9EC);

        int left = 16, top = 54, right = w - 16, treeBottom = h - 96;
        String[] branches = BRANCH[mode];
        int count = branches.length;
        colW = (right - left) / count;
        int maxRows = 1;
        for (String[] col : NAMES[mode]) maxRows = Math.max(maxRows, col.length);
        cardX = left + 12; cardY = top + 42;
        cardW = colW - 24;
        cardH = 36;
        int visibleRows = Math.max(1, (treeBottom - cardY - 8) / (cardH + 6));
        scroll = Math.max(0, Math.min(scroll, Math.max(0, maxRows - visibleRows)));
        int panelBottom = treeBottom;
        gg.m_280509_(left, top, right, panelBottom, PANEL);
        gg.m_280509_(left, top, right, top + 1, LINE);
        gg.m_280509_(left, panelBottom - 1, right, panelBottom, LINE);

        // 先算悬停的卡片，确定简介浮层矩形；浮层下面的文字这帧就不画，避免透字
        for (int bIdx = 0; bIdx < count; bIdx++) {
            int bx = left + bIdx * colW;
            String[] names = NAMES[mode][bIdx];
            int endRow = Math.min(names.length, scroll + visibleRows);
            for (int r = scroll; r < endRow; r++) {
                int x = bx + 12, y = cardY + (r - scroll) * (cardH + 6);
                if (mouseX >= x && mouseX <= x + cardW && mouseY >= y && mouseY <= y + cardH) { hoverB = bIdx; hoverR = r; }
            }
        }
        tipOn = hoverB >= 0 && hoverR >= 0 && !dragging;
        tipX = Math.min(mouseX + 12, w - TIP_W - 8);
        tipY = Math.min(mouseY + 12, h - TIP_H - 8);

        for (int bIdx = 0; bIdx < count; bIdx++) {
            int bx = left + bIdx * colW;
            gg.m_280509_(bx, top + 4, bx + colW, top + 30, 0xAA1B2733);
            text(gg, branches[bIdx], bx + 12, top + 12, GOLD);
            String[] names = NAMES[mode][bIdx];
            int endRow = Math.min(names.length, scroll + visibleRows);
            for (int r = scroll; r < endRow; r++) {
                int x = bx + 12, y = cardY + (r - scroll) * (cardH + 6);
                boolean hover = hoverB == bIdx && hoverR == r;
                // 卡片照常画（浮层外的部分仍可见）；卡片文字如果落在简介浮层范围内，会在 text() 里自动跳过，避免透字
                drawCard(gg, x, y, cardW, cardH, names[r], SUB[mode][bIdx][r], ICONS[mode][bIdx][r], hover, bIdx, r);
                if (r < endRow - 1) {
                    int ax = x + cardW / 2;
                    int ay = y + cardH;
                    gg.m_280509_(ax, ay, ax + 1, ay + 6, LINE);
                }
            }
        }

        if (maxRows > visibleRows) {
            int trackX = w - 10, trackTop = cardY, trackH = Math.max(20, treeBottom - cardY - 4);
            int thumbH = Math.max(18, trackH * visibleRows / maxRows);
            int maxScroll = Math.max(1, maxRows - visibleRows);
            int thumbY = trackTop + (trackH - thumbH) * scroll / maxScroll;
            gg.m_280509_(trackX, trackTop, trackX + 4, trackTop + trackH, 0x66000000);
            gg.m_280509_(trackX, thumbY, trackX + 4, thumbY + thumbH, 0xFFC9A227);
        }
        drawLineup(gg, w, h, mouseX, mouseY);
        if (toast != null && System.currentTimeMillis() < toastUntil) {
            int tw = f_96547_.m_92895_(toast);
            int tx = (w - tw) / 2, ty = h - 112;
            gg.m_280509_(tx - 10, ty - 4, tx + tw + 10, ty + 12, 0xEE0A1016);
            gg.m_280509_(tx - 10, ty - 4, tx + tw + 10, ty - 3, toastColor);
            gg.m_280430_(f_96547_, Component.m_237113_(toast), tx, ty, toastColor);
        }
        if (tipOn) {
            drawTooltip(gg, mouseX, mouseY);
            tipOn = false;
        }
        if (dragging && dragB >= 0) {
            SteelHangar.icon(gg, ICONS[mode][dragB][dragR], mouseX - 18, mouseY - 18, 36, 36);
            String n = NAMES[mode][dragB][dragR];
            gg.m_280430_(f_96547_, Component.m_237113_(n), mouseX + 22, mouseY - 10, 0xFFE6E9EC);
        }
    }

    private void drawTooltip(GuiGraphics gg, int mx, int my) {
        if (hoverB < 0 || hoverB >= NAMES[mode].length || hoverR < 0 || hoverR >= NAMES[mode][hoverB].length) return;
        String name = NAMES[mode][hoverB][hoverR];
        String type = SUB[mode][hoverB][hoverR];
        int b = hoverB, r = hoverR;
        boolean unlocked = Profile.isUnlocked(name);
        boolean hasPre = allBeforeUnlocked(b, r); // 必须按顺序：前面全部解锁
        String blocker = hasPre ? null : firstLockedBefore(b, r);
        int[] cost = Profile.cost(name);
        boolean afford = Profile.rp >= cost[0] && Profile.sl >= cost[1];
        int tw = TIP_W, th = TIP_H;
        int x = Math.min(mx + 12, f_96543_ - tw - 8);
        int y = Math.min(my + 12, f_96544_ - th - 8);
        gg.m_280509_(x + 5, y + 5, x + tw + 5, y + th + 5, 0x77000000);
        gg.m_280509_(x, y, x + tw, y + th, 0xFF0A1016);
        gg.m_280509_(x, y, x + tw, y + 2, 0xFFC9A227);
        gg.m_280509_(x, y + th - 1, x + tw, y + th, 0xFFC9A227);
        gg.m_280509_(x, y, x + 1, y + th, 0xFFC9A227);
        gg.m_280509_(x + tw - 1, y, x + tw, y + th, 0xFFC9A227);
        gg.m_280509_(x + 2, y + 2, x + tw - 2, y + 22, 0xFF121C26);
        SteelHangar.icon(gg, ICONS[mode][b][r], x + 8, y + 10, 40, 40);
        SteelHangar.fitText(gg, f_96547_, name, x + 54, y + 10, tw - 54 - 8, 0xFFE6E9EC);
        gg.m_280430_(f_96547_, Component.m_237113_(type), x + 54, y + 26, 0xFF9AA4AD);
        gg.m_280430_(f_96547_, Component.m_237113_("权重 " + Weights.of(name)), x + 54, y + 42, 0xFFC9A227);

        int ly = y + 62;
        if (unlocked) {
            gg.m_280430_(f_96547_, Component.m_237113_("状态：已解锁"), x + 10, ly, 0xFF7FE0A8);
            gg.m_280430_(f_96547_, Component.m_237113_("左键加入出战队列"), x + 10, ly + 17, 0xFFE6E9EC);
            return;
        }
        String state;
        int sc;
        if (!hasPre) { state = "状态：未解锁（需按顺序）"; sc = 0xFFE24A3B; }
        else if (afford) { state = "状态：可研发"; sc = 0xFFF0D48A; }
        else { state = "状态：未解锁（资源不足）"; sc = 0xFFE2A03B; }
        gg.m_280430_(f_96547_, Component.m_237113_(state), x + 10, ly, sc);
        ly += 16;
        if (!hasPre && blocker != null) {
            gg.m_280430_(f_96547_, Component.m_237113_("前置：" + fit(f_96547_, blocker, 130) + "（需先按顺序研发）"), x + 10, ly, 0xFFE24A3B);
            ly += 16;
        }
        gg.m_280430_(f_96547_, Component.m_237113_("研发点：" + Profile.fmt(cost[0]) + "（当前 " + Profile.fmt(Profile.rp) + "）"), x + 10, ly, Profile.rp >= cost[0] ? 0xFFE6E9EC : 0xFFE24A3B);
        ly += 16;
        gg.m_280430_(f_96547_, Component.m_237113_("银币：" + Profile.fmt(cost[1]) + "（当前 " + Profile.fmt(Profile.sl) + "）"), x + 10, ly, Profile.sl >= cost[1] ? 0xFFE6E9EC : 0xFFE24A3B);
        ly += 18;
        String tip;
        int tc;
        if (!hasPre) { tip = "需按顺序研发：先解锁 " + fit(f_96547_, blocker == null ? "前置载具" : blocker, 110); tc = 0xFFE24A3B; }
        else if (afford) { tip = "左键研发并解锁"; tc = 0xFFF0D48A; }
        else { tip = "研发点/银币不足 · 继续战斗获取收益"; tc = 0xFF9AA4AD; }
        gg.m_280430_(f_96547_, Component.m_237113_(tip), x + 10, ly, tc);
    }

    private void drawLineup(GuiGraphics gg, int w, int h, int mouseX, int mouseY) {
        int ly = h - 88;
        gg.m_280509_(0, ly - 8, w, h, 0xE60A0D11);
        gg.m_280509_(0, ly - 8, w, ly - 7, GOLD);
        text(gg, "出战队列", 16, ly + 2, 0xFFE6E9EC);
        int sw = (w - 32) / 5;
        for (int i = 0; i < 5; i++) {
            int x = 16 + i * sw, y = ly + 16, ww = sw - 8, hh = 50;
            gg.m_280509_(x, y, x + ww, y + hh, 0xEE1B2733);
            gg.m_280509_(x, y, x + ww, y + 1, LINE);
            text(gg, "" + (i + 1), x + 4, y + 3, GOLD);
            if (Lineup.NAMES[i] != null) {
                SteelHangar.icon(gg, Lineup.ICONS[i], x + 14, y + 6, 28, 28);
                String n = Lineup.NAMES[i];
                // 长名字自动缩小字号显示完整（不再截断）；给右上角红叉留一点位置
                fitText(gg, n, x + 46, y + 11, ww - 46 - (ww >= 96 ? 18 : 4), 0xFFE6E9EC);
                text(gg, "权重 " + Weights.of(Lineup.NAMES[i]), x + 46, y + 28, 0xFFC9A227);
                if (ww >= 96) {
                    int rx = x + ww - 15, ry = y + 3;
                    Lineup.drawRemoveX(gg, rx, ry, Lineup.inRemoveX(mouseX, mouseY, rx, ry));
                }
            } else {
                text(gg, "空", x + 18, y + 28, 0xFF6F7A85);
            }
        }
    }

    private void drawTab(GuiGraphics gg, int x, String text, boolean active) {
        int tw = f_96547_.m_92895_(text);
        gg.m_280430_(f_96547_, Component.m_237113_(text), x, 14, active ? 0xFFE6E9EC : 0xFF9AA4AD);
        if (active) gg.m_280509_(x, 32, x + tw, 34, GOLD);
    }

    private void drawCard(GuiGraphics gg, int x, int y, int w, int h, String name, String sub, ResourceLocation icon, boolean hover, int bIdx, int r) {
        boolean unlocked = Profile.isUnlocked(name);
        boolean canResearch = !unlocked && allBeforeUnlocked(bIdx, r);
        gg.m_280509_(x, y, x + w, y + h, unlocked ? CARD : 0xCC111922);
        gg.m_280509_(x, y, x + w, y + 1, hover ? GOLD : (unlocked ? LINE : 0xFF2A3542));
        SteelHangar.icon(gg, icon, x + 4, y + (h - 26) / 2, 26, 26);
        if (!unlocked) gg.m_280509_(x + 4, y + (h - 26) / 2, x + 30, y + (h - 26) / 2 + 26, 0x9910161E);
        int nameColor = unlocked ? 0xFFE6E9EC : (canResearch ? 0xFFF0D48A : 0xFF8E98A3);
        String state = unlocked ? "已解锁" : (canResearch ? "可研发" : "未解锁");
        int stateColor = unlocked ? 0xFF7FE0A8 : (canResearch ? 0xFFE9C46A : 0xFF7C8793);
        String br = "权重 " + Weights.of(name);
        if (w < 150) {
            fitText(gg, name, x + 34, y + 5, w - 38, nameColor);
            text(gg, br, x + 34, y + h - 14, 0xFFC9A227);
        } else {
            int bw = f_96547_.m_92895_(br);
            int stw = f_96547_.m_92895_(state);
            fitText(gg, name, x + 34, y + 6, w - 34 - bw - 10, nameColor);
            int subMax = Math.max(30, w - 40 - stw - 8);
            text(gg, fit(f_96547_, sub, subMax), x + 34, y + h - 13, 0xFF9AA4AD);
            text(gg, br, x + w - bw - 6, y + 6, 0xFFC9A227);
            text(gg, state, x + w - stw - 6, y + h - 13, stateColor);
        }
    }

    private void leaveTechTree() {
        try {
            if (f_96541_.f_91073_ != null || f_96541_.m_91092_() != null) steel.client.BattleStarter.goTitle();
            else f_96541_.m_91152_(new TitleScreen());
        } catch (Throwable ignored) {}
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { leaveTechTree(); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        if (mx >= f_96543_ - 80 && mx <= f_96543_ - 12 && my >= 7 && my <= 33) { leaveTechTree(); return true; }
        // 底部出战队列卡片右上角红叉：移除该栏位载具
        {
            int w = f_96543_, h = f_96544_, ly = h - 88, sw = (w - 32) / 5;
            for (int i = 0; i < 5; i++) {
                int x = 16 + i * sw, y = ly + 16, ww = sw - 8;
                if (ww >= 96 && Lineup.NAMES[i] != null && Lineup.inRemoveX(mx, my, x + ww - 15, y + 3)) {
                    Lineup.remove(i);
                    hoverB = -1; hoverR = -1;
                    return true;
                }
            }
        }
        if (my <= 42) {
            for (int i = 0; i < MODES.length; i++) if (mx >= 140 + i * 70 && mx <= 200 + i * 70) {
                mode = i; hoverB = -1; hoverR = -1; dragB = -1; dragR = -1; dragging = false; scroll = 0; return true;
            }
        }
        if (hoverB >= 0 && hoverR >= 0) {
            String name = NAMES[mode][hoverB][hoverR];
            if (!Profile.isUnlocked(name)) {
                // 未解锁：必须按顺序（前面全部解锁）→ 扣研发点/银币解锁；不直接加入队列
                if (!allBeforeUnlocked(hoverB, hoverR)) {
                    String blocker = firstLockedBefore(hoverB, hoverR);
                    showToast("需按顺序研发：先解锁 " + (blocker == null ? "前置载具" : blocker), 0xFFE24A3B);
                    return true;
                }
                // 研发由服务端校验扣费/前置并返回新资产；客户端只发动作、显示结果
                final String vname = name;
                JsonObject payload = new JsonObject();
                payload.addProperty("vehicleId", VehicleIds.of(name));
                showToast("正在研发：" + vname + "…", 0xFFF0D48A);
                GzlGateway.action("research", payload, (result, err) -> {
                    if (err != null) { showToast("研发失败：" + err, 0xFFE24A3B); return; }
                    if (result != null && result.has("ok") && result.get("ok").getAsBoolean()) {
                        showToast("已研发解锁：" + vname + "（服务端已同步）", 0xFF7FE0A8);
                    } else {
                        String e = result != null && result.has("error") ? result.get("error").getAsString() : "研发失败";
                        showToast(e, 0xFFE24A3B);
                    }
                });
                hoverB = -1; hoverR = -1;
                return true;
            }
            // 已解锁：单击直接加入出战队列，优先放空槽，队列满则替换当前选中的槽位；之后仍可继续按住拖到指定槽位。
            int slot = -1;
            for (int i = 0; i < 5; i++) if (Lineup.NAMES[i] == null) { slot = i; break; }
            if (slot < 0) slot = Math.max(0, Math.min(4, steel.client.BattleConfig.lineupIndex));
            Lineup.setSlot(slot, name, ICONS[mode][hoverB][hoverR], SUB[mode][hoverB][hoverR]);
            dragB = hoverB; dragR = hoverR; dragging = true;
            return true;
        }
        return super.m_6375_(mx, my, button);
    }

    @Override
    public boolean m_7979_(double mx, double my, int button, double dx, double dy) {
        return dragging || super.m_7979_(mx, my, button, dx, dy);
    }

    @Override
    public boolean m_6348_(double mx, double my, int button) {
        if (button == 0 && dragging && dragB >= 0) {
            int w = f_96543_, h = f_96544_;
            int ly = h - 88, sw = (w - 32) / 5;
            for (int i = 0; i < 5; i++) {
                int x = 16 + i * sw, y = ly + 16;
                if (mx >= x && mx <= x + sw - 8 && my >= y && my <= y + 50) {
                    String name = NAMES[mode][dragB][dragR];
                    if (Profile.isUnlocked(name)) Lineup.setSlot(i, name, ICONS[mode][dragB][dragR], SUB[mode][dragB][dragR]);
                    break;
                }
            }
            dragging = false; dragB = -1; dragR = -1;
            return true;
        }
        return super.m_6348_(mx, my, button);
    }

    @Override
    public boolean m_6050_(double mx, double my, double delta) {
        scroll -= (int) Math.signum(delta) * 2;
        if (scroll < 0) scroll = 0;
        return true;
    }

    @Override public boolean m_7043_() { return false; }
}
