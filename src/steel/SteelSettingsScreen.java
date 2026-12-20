package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 战雷风设置界面：替换原版 OptionsScreen 的入口；画面 / 音频 / 操作 / 语言 四个标签页，带滑动指示与淡入动画。 */
public class SteelSettingsScreen extends Screen {
    private static final String[] TABS = {"画面", "操作", "语言"};
    private static final String[] TAB_ICONS = {"monitor", "mouse", "globe"};
    private final Screen parent;
    private int tab;
    private long openedAt = UiKit.now();
    private long tabAt = UiKit.now();
    private int tabHover = -1;
    private String msg = "";
    private long msgAt = 0L;
    private int draggingRow = -1;
    private static Map<String, OptionInstance<?>> optionMap;
    private final List<Row> rows = new ArrayList<>();
    private int rowsX, rowsY, rowsW, rowH, contentX, contentW;
    private int scroll = 0;
    private float scrollPos = 0f;
    private long scrollAt = 0L;
    private int panelTop = 76;

    private static final class Row {
        String label;
        OptionInstance<?> opt;
        int kind; // 0 bool, 1 int, 2 double, 3 enum
        double min, max, step;
        Integer[] intValues;
        String fmt;
        String customKey;
        Row(String label, OptionInstance<?> opt, int kind) { this.label = label; this.opt = opt; this.kind = kind; }
        Row custom(String key) { this.customKey = key; return this; }
        Row range(double min, double max, double step) { this.min = min; this.max = max; this.step = step; return this; }
        Row ints(Integer... vals) { this.intValues = vals; return this; }
        Row fmt(String f) { this.fmt = f; return this; }
    }

    public SteelSettingsScreen(Screen parent, int tab) {
        super(Component.m_237113_("设置"));
        this.parent = parent;
        this.tab = Math.max(0, Math.min(TABS.length - 1, tab));
    }

    public SteelSettingsScreen(Screen parent) { this(parent, 0); }

    private static String optionLang = null;

    private static void buildOptionMap(Options o) {
        String lang = "";
        try { lang = Minecraft.m_91087_().m_91102_().m_264236_(); } catch (Throwable ignored) {}
        if (optionMap != null && lang.equals(optionLang)) return;
        Map<String, OptionInstance<?>> m = new HashMap<>();
        try {
            Field capF = OptionInstance.class.getDeclaredField("f_231480_");
            capF.setAccessible(true);
            for (Field f : Options.class.getDeclaredFields()) {
                if (!OptionInstance.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    OptionInstance<?> oi = (OptionInstance<?>) f.get(o);
                    if (oi == null) continue;
                    Component cap = (Component) capF.get(oi);
                    if (cap != null) m.putIfAbsent(cap.getString(), oi);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            System.out.println("[steel] settings option scan failed: " + t);
        }
        optionMap = m;
        optionLang = lang;
        System.out.println("[steel] settings options indexed: " + m.size() + " (" + lang + ")");
    }

    private static OptionInstance<?> opt(Options o, String... keys) {
        buildOptionMap(o);
        for (String k : keys) {
            try {
                String cap = Component.m_237115_(k).getString();
                OptionInstance<?> oi = optionMap.get(cap);
                if (oi != null) return oi;
            } catch (Throwable ignored) {}
        }
        System.out.println("[steel] settings option missing: " + String.join(" / ", keys));
        return null;
    }

    private void rebuildRows() {
        rows.clear();
        Options o = f_96541_.f_91066_;
        if (tab == 0) {
            add("视野 (FOV)", o, 1, 30, 110, 5, "options.fov", "%.0f°");
            add("亮度", o, 2, 0, 1, 0.05, "options.gamma", "%.0f%%");
            addCycle("界面尺寸", o, "options.guiScale", new Integer[]{0, 1, 2, 3, 4});
            add("渲染距离", o, 1, 2, 32, 1, "options.renderDistance", "%.0f 区块");
            add("模拟距离", o, 1, 5, 32, 1, "options.simulationDistance", "%.0f 区块");
            add("实体距离", o, 2, 0.5, 5.0, 0.25, "options.entityDistanceScaling", "%.0f%%");
            addCycle("帧率上限", o, "options.framerateLimit", new Integer[]{30, 60, 90, 120, 144, 165, 240, 260});
            addBool("全屏", o, "options.fullscreen");
            addBool("实体阴影", o, "options.entityShadows");
            addBool("视角摇晃", o, "options.viewBobbing");
            addEnum("图像品质", o, "options.graphics");
            addEnum("粒子效果", o, "options.particles");
            rows.add(new Row("显示帧率（右上角小字）", null, 0).custom("fps"));
            rows.add(new Row("画面预设", null, 0).custom("shaders"));
        } else if (tab == 1) {
            add("鼠标灵敏度", o, 2, 0, 1, 0.05, "options.sensitivity", "%.0f%%");
            addBool("反转 Y 轴", o, "options.invertMouse");
            addEnum("攻击指示器", o, "options.attackIndicator");
            addEnum("聊天可见性", o, "options.chat.visibility");
        }
    }

    private void add(String label, Options o, int kind, double min, double max, double step, String key, String fmt) {
        OptionInstance<?> oi = opt(o, key);
        if (oi != null) rows.add(new Row(label, oi, kind).range(min, max, step).fmt(fmt));
    }

    private void add(String label, Options o, int kind, double min, double max, double step, String keyA, String keyB, String fmt) {
        OptionInstance<?> oi = opt(o, keyA, keyB);
        if (oi != null) rows.add(new Row(label, oi, kind).range(min, max, step).fmt(fmt));
    }

    private void addCycle(String label, Options o, String key, Integer[] vals) {
        OptionInstance<?> oi = opt(o, key);
        if (oi != null) rows.add(new Row(label, oi, 1).ints(vals));
    }

    private void addBool(String label, Options o, String key) {
        OptionInstance<?> oi = opt(o, key);
        if (oi != null) rows.add(new Row(label, oi, 0));
    }

    private void addEnum(String label, Options o, String key) {
        OptionInstance<?> oi = opt(o, key);
        if (oi != null) rows.add(new Row(label, oi, 3));
    }

    @Override
    protected void m_7856_() {
        rebuildRows();
        if (compact()) {
            rowsX = 14;
            contentX = 14;
            rowsW = f_96543_ - 28;
            panelTop = 84;
            rowsY = 92;
            rowH = 24;
        } else {
            rowsX = Math.max(210, f_96543_ / 4);
            contentX = rowsX;
            rowsW = Math.min(560, f_96543_ - rowsX - 36);
            panelTop = 76;
            rowsY = 96;
            rowH = 34;
        }
        contentW = rowsW;
        scroll = 0;
    }

    private boolean compact() { return f_96543_ < 760 || f_96544_ < 430; }
    private int visibleRows() {
        int avail = f_96544_ - rowsY - (compact() ? 26 : 30);
        return Math.max(1, avail / rowH);
    }
    private void clampScroll() {
        int max = Math.max(0, rows.size() - visibleRows());
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private int tabX() { return Math.max(22, f_96543_ / 12); }
    private int tabW() { return Math.min(170, rowsX - tabX() - 16); }
    private int tabY(int i) { return 96 + i * (compact() ? 38 : 46); }
    private int[] tabRect(int i) {
        if (compact()) {
            int gap = 6, tw = (f_96543_ - 28 - gap * 2) / 3;
            return new int[]{14 + i * (tw + gap), 56, tw, 22};
        }
        return new int[]{tabX(), tabY(i), tabW(), 38};
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        gg.m_280509_(0, 0, w, h, 0xFF06090D);
        // 动态背景：流动网格 + 扫描线 + 暗角 + 金尘
        UiKit.backdrop(gg, w, h);
        gg.m_280509_(0, 0, w, 56, 0xEE080C11);
        gg.m_280509_(0, 54, w, 56, UiKit.GOLD);
        gg.m_280509_(0, 56, w, 57, 0x66C9A227);
        UiKit.icon(gg, "gear", 22, 18, 20, UiKit.GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_("设置"), 50, 17, UiKit.TEXT);
        String sub = "SETTINGS";
        gg.m_280430_(f_96547_, Component.m_237113_(sub), 50 + f_96547_.m_92895_("设置") + 12, 21, UiKit.DIM);
        drawBack(gg, mx, my);

        // 标签（宽屏左侧竖排；小窗口顶部横排）
        for (int i = 0; i < TABS.length; i++) {
            int[] r = tabRect(i);
            boolean hov = mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
            if (hov) tabHover = i;
            boolean on = i == tab;
            if (on) {
                UiKit.glow(gg, r[0], r[1], r[2], r[3], UiKit.GOLD, 0.6f);
                UiKit.roundFill(gg, r[0], r[1], r[2], r[3], 0xFF172430, 4);
                UiKit.roundFill(gg, r[0], r[1], compact() ? r[2] : 3, compact() ? 2 : r[3], UiKit.GOLD, 1);
                UiKit.roundFill(gg, r[0] + 2, r[1] + 2, r[2] - 4, 1, 0x44FFD37A, 0);
            } else if (hov) {
                UiKit.roundFill(gg, r[0], r[1], r[2], r[3], 0x9914212E, 4);
                gg.m_280509_(r[0] + 6, r[1] + r[3] - 2, r[0] + r[2] - 6, r[1] + r[3] - 1, UiKit.alpha(UiKit.GOLD, 0.6f));
            }
            if (compact()) {
                gg.m_280430_(f_96547_, Component.m_237113_(TABS[i]), r[0] + (r[2] - f_96547_.m_92895_(TABS[i])) / 2, r[1] + 7, on ? UiKit.GOLD_HI : UiKit.MUTED);
            } else {
                if (i < TAB_ICONS.length) UiKit.icon(gg, TAB_ICONS[i], r[0] + 14, r[1] + 10, 16, on ? UiKit.GOLD_HI : UiKit.MUTED);
                gg.m_280430_(f_96547_, Component.m_237113_(TABS[i]), r[0] + 38, r[1] + 14, on ? UiKit.TEXT : UiKit.MUTED);
            }
        }

        // 右侧内容面板（切换动画）
        float a = UiKit.easeOut(tabAt, 220L);
        int py = panelTop, ph = h - py - 14;
        UiKit.panel(gg, rowsX - (compact() ? 0 : 12), py, rowsW + (compact() ? 0 : 24), ph, true);
        int slide = (int) (14 * (1f - a));
        gg.m_280509_(rowsX, py, rowsX + rowsW, py + 1, 0x44C9A227);

        if (tab == 2) {
            drawLanguage(gg, mx, my, rowsX + slide, py);
        } else {
            clampScroll();
            long nowS = UiKit.now();
            scrollPos = UiKit.approach(scrollPos, scroll, scrollAt, nowS);
            scrollAt = nowS;
            drawRows(gg, mx, my, rowsX + slide, rowsY);
            if (tab == 1) {
                int bx = rowsX + slide, by = rowsY + rows.size() * rowH + 16;
                boolean hv = mx >= bx && mx <= bx + 200 && my >= by && my <= by + 30;
                UiKit.button(gg, bx, by, 200, 30, "按键设置", hv, false);
            }
        }

        // 底部提示
        String foot = "更改会即时生效并自动保存 · 界面尺寸/全屏等改动在返回后应用";
        gg.m_280430_(f_96547_, Component.m_237113_(trim(foot, w - 48)), 24, h - 20, UiKit.DIM);
        if (!msg.isEmpty() && UiKit.now() - msgAt < 2500) {
            int tw = f_96547_.m_92895_(msg);
            gg.m_280430_(f_96547_, Component.m_237113_(msg), w - tw - 24, h - 20, UiKit.GREEN);
        }
    
        UiKit.enterFade(gg, openedAt, f_96543_, f_96544_);
}

    private void drawRows(GuiGraphics gg, int mx, int my, int x, int y) {
        int vis = visibleRows();
        int first = Math.max(0, (int) Math.floor(scrollPos) - 1);
        int last = Math.min(rows.size() - 1, (int) Math.ceil(scrollPos) + vis + 1);
        for (int i = first; i <= last; i++) {
            Row r = rows.get(i);
            int ry = y + Math.round((i - scrollPos) * rowH) + (int) ((1f - UiKit.easeOut(openedAt + i * 18L, 220L)) * 10f);
            if (ry + rowH <= y) continue;
            if (ry + rowH > f_96544_ - (compact() ? 22 : 28)) break;
            boolean hov = mx >= x && mx <= x + contentW && my >= ry && my <= ry + rowH - 4;
            if (hov) {
                UiKit.glow(gg, x, ry, contentW, rowH - 4, UiKit.GOLD, 0.35f);
                UiKit.roundFill(gg, x, ry, contentW, rowH - 4, 0xFF1B2836, 3);
                UiKit.roundFill(gg, x, ry, 3, rowH - 4, UiKit.GOLD_HI, 1);
            }
            gg.m_280509_(x, ry + rowH - 5, x + contentW, ry + rowH - 4, 0x22AAB7C4);
            gg.m_280430_(f_96547_, Component.m_237113_(r.label), x + 10, ry + (rowH - 12) / 2, UiKit.TEXT);
            int ctlX = x + Math.min(240, contentW / 2), ctlW = x + contentW - 14 - ctlX;
            drawControl(gg, r, ctlX, ry + 5, ctlW, rowH - 14, mx, my, hov);
        }
    }

    private void drawToggle(GuiGraphics gg, int x, int y, int w, int h, boolean on) {
        int bw = 48, bx = x + w - bw, ty = y + (h - 16) / 2;
        if (on) UiKit.glow(gg, bx, ty, bw, 16, UiKit.GREEN, 0.7f);
        UiKit.roundFill(gg, bx, ty, bw, 16, on ? 0xFF176040 : 0xFF32262A, 8);
        UiKit.gradient(gg, bx + 2, ty + 1, bw - 4, 14, on ? 0xFF2C9A68 : 0xFF43313A, on ? 0xFF14553A : 0xFF2A1D22);
        UiKit.roundFill(gg, bx + (on ? bw - 16 : 2), ty + 2, 14, 12, on ? 0xFFE8FFF2 : 0xFFD8DEE5, 6);
        UiKit.roundFill(gg, bx + (on ? bw - 11 : 7), ty + 4, 6, 4, on ? 0xFF9AF2C0 : 0xFFFFFFFF, 2);
        String t = on ? "开" : "关";
        gg.m_280430_(f_96547_, Component.m_237113_(t), bx - 28, y + (h - 8) / 2, on ? UiKit.GREEN : UiKit.MUTED);
    }

    private void drawControl(GuiGraphics gg, Row r, int x, int y, int w, int h, int mx, int my, boolean rowHover) {
        if (r.customKey != null) {
            if ("shaders".equals(r.customKey)) {
                String t = "打开画面预设 ›";
                int bw2 = Math.min(180, w), bx2 = x + w - bw2;
                boolean hb = rowHover || (mx >= bx2 && mx <= bx2 + bw2 && my >= y && my <= y + h);
                UiKit.button(gg, bx2, y, bw2, h, t, hb, false);
                return;
            }
            boolean on = "fps".equals(r.customKey) && steel.client.SteelHudOptions.fpsVisible();
            drawToggle(gg, x, y, w, h, on);
            return;
        }
        Object v = r.opt.m_231551_();
        if (r.kind == 0) {
            drawToggle(gg, x, y, w, h, Boolean.TRUE.equals(v));
            return;
        }
        if (r.kind == 1 && r.intValues != null) {
            int cur = v instanceof Number ? ((Number) v).intValue() : 0;
            String show = (cur == 0 ? "自动" : String.valueOf(cur));
            if (r.intValues.length > 0 && r.opt != null) {
                try {
                    if (Component.m_237115_("options.framerateLimit").getString().equals(captionOf(r.opt)) && cur >= 260) show = "无限制";
                } catch (Throwable ignored) {}
            }
            gg.m_280430_(f_96547_, Component.m_237113_(show), x + 4, y + (h - 8) / 2, UiKit.GOLD_HI);
            int ax = x + w - 54;
            gg.m_280509_(ax, y, ax + 24, y + h, 0xEE1A2633);
            gg.m_280430_(f_96547_, Component.m_237113_("‹"), ax + 8, y + (h - 8) / 2, UiKit.TEXT);
            int bx = x + w - 26;
            gg.m_280509_(bx, y, bx + 24, y + h, 0xEE1A2633);
            gg.m_280430_(f_96547_, Component.m_237113_("›"), bx + 8, y + (h - 8) / 2, UiKit.TEXT);
            return;
        }
        if (r.kind == 3) {
            String show = enumLabel(v);
            gg.m_280430_(f_96547_, Component.m_237113_(show), x + 4, y + (h - 8) / 2, UiKit.GOLD_HI);
            int bx = x + w - 26;
            gg.m_280509_(bx, y, bx + 24, y + h, 0xEE1A2633);
            gg.m_280430_(f_96547_, Component.m_237113_("›"), bx + 8, y + (h - 8) / 2, UiKit.TEXT);
            return;
        }
        // 数值滑条
        double val = v instanceof Number ? ((Number) v).doubleValue() : 0;
        double norm = (val - r.min) / Math.max(1e-9, r.max - r.min);
        norm = Math.max(0, Math.min(1, norm));
        int trackX = x + 4, trackW = w - 96;
        int ty = y + h / 2;
        UiKit.roundFill(gg, trackX, ty - 3, trackW, 6, 0xFF1B2A38, 3);
        int fillW = (int) (trackW * norm);
        if (fillW > 0) UiKit.gradient(gg, trackX, ty - 3, Math.max(3, fillW), 6, UiKit.GOLD_HI, 0xFF8A6E1E);
        int kx = trackX + fillW;
        UiKit.glow(gg, kx - 5, ty - 6, 10, 12, UiKit.GOLD_HI, 0.9f);
        UiKit.roundFill(gg, kx - 4, ty - 6, 8, 12, 0xFFF2D48A, 4);
        UiKit.roundFill(gg, kx - 2, ty - 4, 4, 8, 0xFFFFFFFF, 2);
        String show = formatValue(r, val, v);
        gg.m_280430_(f_96547_, Component.m_237113_(show), x + w - 78, y + (h - 8) / 2, UiKit.TEXT);
    }

    private static String captionOf(OptionInstance<?> oi) {
        try {
            Field f = OptionInstance.class.getDeclaredField("f_231480_");
            f.setAccessible(true);
            Component c = (Component) f.get(oi);
            return c == null ? "" : c.getString();
        } catch (Throwable t) { return ""; }
    }

    private static String enumLabel(Object v) {
        if (v == null) return "—";
        String s = String.valueOf(v);
        if (s.contains(".")) s = s.substring(s.lastIndexOf('.') + 1);
        return switch (v.getClass().getSimpleName()) {
            case "GraphicsStatus" -> s.equals("FAST") ? "流畅" : s.equals("FANCY") ? "精细" : "极致";
            case "ParticleStatus" -> s.equals("ALL") ? "全部" : s.equals("DECREASED") ? "减少" : "最少";
            case "AttackIndicatorStatus" -> s.equals("OFF") ? "关闭" : s.equals("CROSSHAIR") ? "准星" : "快捷栏";
            case "ChatVisiblity" -> s.equals("FULL") ? "全部" : s.equals("SYSTEM") ? "仅系统" : "隐藏";
            default -> s;
        };
    }

    private static String formatValue(Row r, double val, Object raw) {
        String f = r.fmt == null ? "%.0f" : r.fmt;
        if (f.contains("%%")) return String.format(java.util.Locale.ROOT, f, val * 100.0);
        return String.format(java.util.Locale.ROOT, f, val);
    }

    private static String trim(String s, int maxW) {
        try {
            Font f = Minecraft.m_91087_().f_91062_;
            if (f.m_92895_(s) <= maxW) return s;
            String t = s;
            while (t.length() > 1 && f.m_92895_(t + "…") > maxW) t = t.substring(0, t.length() - 1);
            return t + "…";
        } catch (Throwable t) { return s; }
    }

    private void drawLanguage(GuiGraphics gg, int mx, int my, int x, int y) {
        LanguageManager lm = f_96541_.m_91102_();
        String cur = lm.m_264236_();
        int oy = compact() ? 10 : 18; // 留出面板金边与标题间距，避免文字卡边
        gg.m_280430_(f_96547_, Component.m_237113_("当前语言"), x + 14, y + oy, UiKit.MUTED);
        gg.m_280430_(f_96547_, Component.m_237113_(cur), x + 14, y + oy + 22, UiKit.GOLD_HI);
        gg.m_280430_(f_96547_, Component.m_237113_("支持 Minecraft 内置与资源包提供的所有语言；切换后自动重载资源。"), x + 14, y + oy + 52, UiKit.MUTED);
        int bx = x + 14, by = y + oy + 82;
        boolean hv = mx >= bx && mx <= bx + 220 && my >= by && my <= by + 34;
        UiKit.button(gg, bx, by, 220, 34, "打开语言选择", hv, true);
        gg.m_280430_(f_96547_, Component.m_237113_("语言列表可滚轮滑动浏览，选择后自动应用。"), bx, by + 52, UiKit.DIM);
    }

    private void drawBack(GuiGraphics gg, int mx, int my) {
        int bw = 74, bh = 28;
        int bx = f_96543_ - bw - 20, by = 14;
        boolean hv = mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
        gg.m_280509_(bx, by, bx + bw, by + bh, hv ? 0xEE263748 : 0xCC151E27);
        gg.m_280509_(bx, by, bx + bw, by + 1, hv ? UiKit.GOLD_HI : UiKit.LINE);
        UiKit.icon(gg, "back", bx + 9, by + 7, 14, UiKit.GOLD_HI);
        gg.m_280430_(f_96547_, Component.m_237113_("返回"), bx + 28, by + 10, UiKit.TEXT);
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        int w = f_96543_;
        // 返回
        int bw = 74, bh = 28, bx0 = w - bw - 20, by0 = 14;
        if (mx >= bx0 && mx <= bx0 + bw && my >= by0 && my <= by0 + bh) {
            closeAndSave();
            return true;
        }
        // 标签
        for (int i = 0; i < TABS.length; i++) {
            int[] r = tabRect(i);
            if (mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3]) {
                if (tab != i) {
                    tab = i;
                    tabAt = UiKit.now();
                    rebuildRows();
                }
                return true;
            }
        }
        if (tab == 2) {
            int x = rowsX, y = panelTop;
            int oy = compact() ? 10 : 18;
            int bx = x + 14, by = y + oy + 82;
            if (mx >= bx && mx <= bx + 220 && my >= by && my <= by + 34) {
                f_96541_.m_91152_(new SteelLanguageScreen(this));
                return true;
            }
            return true;
        }
        int x = rowsX, y = rowsY;
        int vis = visibleRows();
        long nowC = UiKit.now();
        scrollPos = UiKit.approach(scrollPos, scroll, scrollAt, nowC); scrollAt = nowC;
        int firstR = Math.max(0, (int) Math.floor(scrollPos) - 1);
        int lastR = Math.min(rows.size() - 1, (int) Math.ceil(scrollPos) + vis + 1);
        for (int i = firstR; i <= lastR; i++) {
            int ry = y + Math.round((i - scrollPos) * rowH);
            if (my >= ry && my <= ry + rowH - 4) {
                Row r = rows.get(i);
                handleRowClick(r, mx, my, x, ry);
                return true;
            }
        }
        if (tab == 1) {
            int by = rowsY + rows.size() * rowH + 16;
            if (mx >= rowsX && mx <= rowsX + 200 && my >= by && my <= by + 30) {
                f_96541_.m_91152_(new SteelKeyBindsScreen(this));
                return true;
            }
        }
        return super.m_6375_(mx, my, button);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setOpt(Row r, Object val) { ((OptionInstance) r.opt).m_231514_(val); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void handleRowClick(Row r, double mx, double my, int rowLeft, int rowTop) {
        if (r.customKey != null) {
            if ("shaders".equals(r.customKey)) {
                f_96541_.m_91152_(new SteelShaderPresetScreen(this));
                return;
            }
            if ("fps".equals(r.customKey)) {
                steel.client.SteelHudOptions.setFpsVisible(!steel.client.SteelHudOptions.fpsVisible());
                msg = "已" + (steel.client.SteelHudOptions.fpsVisible() ? "开启" : "关闭") + "帧率显示";
                msgAt = UiKit.now();
            }
            return;
        }
        int ctlX = rowLeft + Math.min(240, contentW / 2), ctlW = rowLeft + contentW - 14 - ctlX;
        int y = rowTop + 5, h = rowH - 14;
        try {
            Object v = r.opt.m_231551_();
            if (r.kind == 0) {
                setOpt(r, !Boolean.TRUE.equals(v));
            } else if (r.kind == 1 && r.intValues != null) {
                int cur = v instanceof Number ? ((Number) v).intValue() : 0;
                int idx = 0;
                for (int i = 0; i < r.intValues.length; i++) if (r.intValues[i] == cur) idx = i;
                boolean left = mx < ctlX + ctlW - 30;
                idx = (idx + (left ? -1 : 1) + r.intValues.length) % r.intValues.length;
                setOpt(r, r.intValues[idx]);
            } else if (r.kind == 3) {
                Object[] vals = v == null ? new Object[0] : v.getClass().getEnumConstants();
                if (vals != null && vals.length > 0) {
                    int idx = 0;
                    for (int i = 0; i < vals.length; i++) if (vals[i] == v) idx = i;
                    setOpt(r, vals[(idx + 1) % vals.length]);
                }
            } else if (r.kind == 1 || r.kind == 2) {
                int trackX = ctlX + 4, trackW = ctlW - 96;
                double norm = Math.max(0, Math.min(1, (mx - trackX) / (double) Math.max(1, trackW)));
                double raw = r.min + norm * (r.max - r.min);
                raw = Math.round(raw / r.step) * r.step;
                raw = Math.max(r.min, Math.min(r.max, raw));
                if (r.kind == 1 && r.intValues == null) {
                    setOpt(r, (int) Math.round(raw));
                } else {
                    setOpt(r, (double) Math.round(raw * 10000.0) / 10000.0);
                }
            }
            msg = "已应用：" + r.label;
            msgAt = UiKit.now();
            f_96541_.f_91066_.m_92169_();
            if ("界面尺寸".equals(r.label)) {
                try { f_96541_.m_5741_(); } catch (Throwable ignored) {} // resizeDisplay
            } else if ("图像品质".equals(r.label)) {
                try { f_96541_.f_91060_.m_109818_(); } catch (Throwable ignored) {} // LevelRenderer.allChanged
            }
        } catch (Throwable t) {
            msg = "应用失败：" + t.getMessage();
            msgAt = UiKit.now();
        }
    }

    private void closeAndSave() {
        try { f_96541_.f_91066_.m_92169_(); } catch (Throwable ignored) {}
        f_96541_.m_91152_(parent);
    }

    @Override
    public boolean m_6050_(double mx, double my, double delta) {
        if (tab != 2) {
            int dir = delta > 0 ? -1 : 1;
            scroll += dir;
            clampScroll();
            return true;
        }
        return super.m_6050_(mx, my, delta);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { closeAndSave(); return true; }
        if (key == 258) { // Tab 切换页签
            tab = (tab + (mods & 1) != 0 ? TABS.length - 1 : 1) % TABS.length;
            tabAt = UiKit.now();
            rebuildRows();
            return true;
        }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
