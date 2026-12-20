package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * 画面预设（自研光影设置界面）：用中文重做 BSL 光影的原生选项界面，
 * 直接读写 Oculus 的 <pack>.zip.txt 选项文件并触发重载，不再暴露原版英文 ShaderPackScreen。
 */
public class SteelShaderPresetScreen extends Screen {
    private final Screen parent;
    private final long openedAt = UiKit.now();
    private int scroll = 0;
    private float scrollPos = 0f;
    private long scrollAt = 0L;
    private int hoverRow = -1, hoverPreset = -1;
    private String msg = ""; private long msgAt = 0L;
    private String selectedPreset = "均衡";
    private final Map<String, String> values = new LinkedHashMap<>();
    private int rowsX, rowsW, listY, rowH, listBottom, visibleRows, panelTop;
    private int panelX, panelW;
    private boolean compact;

    // key, 中文名, 分组, 可选值, 显示, 默认值
    private static final String[][] OPTS = {
        {"MOTION_BLUR", "动态模糊", "动态模糊", "false|true", "关|开", "true"},
        {"MOTION_BLUR_STRENGTH", "模糊强度", "动态模糊", "0.5|1.0|1.5", "低|默认|高", "1.0"},
        {"SHADOW", "阴影", "阴影", "false|true", "关|开", "true"},
        {"shadowMapResolution", "阴影分辨率", "阴影", "512|1024|1536|2048|3072", "极低|低|中|高|极高", "1024"},
        {"shadowDistance", "阴影距离", "阴影", "64.0|96.0|128.0|192.0|256.0", "很近|近|中|远|很远", "128.0"},
        {"SHADOW_FILTER", "柔和阴影过滤", "阴影", "false|true", "关|开", "false"},
        {"SHADOW_COLOR", "彩色阴影", "阴影", "false|true", "关|开", "false"},
        {"SHADOW_ENTITY", "实体投影", "阴影", "false|true", "关|开", "false"},
        {"AO", "环境光遮蔽 AO", "光影", "false|true", "关|开", "false"},
        {"LIGHT_SHAFT", "体积光/光束", "光影", "false|true", "关|开", "false"},
        {"TAA", "TAA 抗锯齿", "抗锯齿", "false|true", "关|开", "false"},
        {"FXAA", "FXAA 抗锯齿", "抗锯齿", "false|true", "关|开", "true"},
        {"REFLECTION", "水面反射", "水面与材质", "false|true", "关|开", "true"},
        {"REFLECTION_TRANSLUCENT", "透明反射", "水面与材质", "false|true", "关|开", "false"},
        {"REFRACTION", "水面折射", "水面与材质", "false|true", "关|开", "true"},
        {"CLOUDS", "云", "天空与光照", "0|1|2", "关|天空盒|体积云", "2"},
        {"WAVING_WATER", "水波动画", "水面与材质", "false|true", "关|开", "true"},
        {"LENS_FLARE", "镜头光晕", "画面", "false|true", "关|开", "true"},
        {"VIGNETTE", "暗角", "画面", "false|true", "关|开", "false"},
        {"CHROMATIC_ABERRATION", "色散", "画面", "false|true", "关|开", "false"},
        {"DIRTY_LENS", "镜头脏污", "画面", "false|true", "关|开", "false"},
        {"DOF", "景深 DOF", "画面", "false|true", "关|开", "false"},
        {"WAVING_GRASS", "草摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_CROP", "作物摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_PLANT", "花/植物摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_TALL_PLANT", "高草摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_LEAF", "树叶摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_VINE", "藤蔓摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_LAVA", "熔岩摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_FIRE", "火焰摆动", "植被摆动", "false|true", "关|开", "true"},
        {"WAVING_LANTERN", "灯笼摆动", "植被摆动", "false|true", "关|开", "true"},
        {"EXPOSURE", "整体曝光", "光照/曝光", "-1.00|-0.75|-0.50|-0.25|0.00|0.25", "很暗|暗|偏暗|稍暗|默认|偏亮", "-0.50"},
        {"SKY_EXPOSURE_D", "白天曝光", "光照/曝光", "-1.00|-0.75|-0.50|-0.25|0.00", "很暗|暗|偏暗|稍暗|默认", "-0.25"},
        {"SKY_EXPOSURE_N", "夜晚曝光", "光照/曝光", "-0.75|-0.50|-0.25|0.00|0.25", "很暗|暗|偏暗|默认|偏亮", "0.00"},
        {"BLOOM_STRENGTH", "泛光强度（光污染）", "光照/曝光", "0.25|0.50|0.75|1.00|1.25|1.50", "很低|低|中|默认|高|很高", "0.50"},
        {"BLOOM_RADIUS", "泛光半径", "光照/曝光", "1|2|3", "低|中|高", "2"},
        {"BLOOM_CONTRAST", "泛光对比度", "光照/曝光", "-2|-1|0|1|2", "很低|低|默认|高|很高", "0"},
        {"TONEMAP_UPPER_CURVE", "高光压缩", "光照/曝光", "0.60|0.70|0.80|0.90|1.00", "最强|强|中|弱|默认", "0.80"},
        {"TONEMAP_WHITE_CURVE", "白点曲线", "光照/曝光", "1.50|2.00|2.50|3.00", "低|中|高|最高", "2.50"},
        {"SATURATION", "饱和度", "光照/曝光", "0.80|0.90|1.00|1.10|1.20", "低|偏低|默认|偏高|高", "1.00"},
        {"VIBRANCE", "鲜艳度", "光照/曝光", "0.80|0.90|1.00|1.10|1.20", "低|偏低|默认|偏高|高", "1.00"},
        {"DYNAMIC_HANDLIGHT", "手持动态照明", "画面", "false|true", "关|开", "true"}
    };
    private static final String[] PRESET_NAMES = {"极速", "均衡", "画质"};
    private static final String[] PRESET_DESC = {"最轻量、无动态模糊", "推荐：动态模糊 + 轻阴影 + 水面反射", "高画质：TAA/SSAO + 高阴影"};

    public SteelShaderPresetScreen(Screen parent) {
        super(Component.m_237113_("画面预设"));
        this.parent = parent;
        loadValues();
    }

    private static String shaderPackName() {
        try {
            File f = new File(Minecraft.m_91087_().f_91069_, "config/oculus.properties");
            if (f.isFile()) {
                Properties p = new Properties();
                try (InputStream in = Files.newInputStream(f.toPath())) { p.load(in); }
                String s = p.getProperty("shaderPack");
                if (s != null && !s.isBlank()) return s.trim();
            }
        } catch (Throwable ignored) {}
        return "BSL_v10.1.9.zip";
    }

    private static File optionFile() {
        return new File(Minecraft.m_91087_().f_91069_, "shaderpacks/" + shaderPackName() + ".txt");
    }

    private void loadValues() {
        for (String[] o : OPTS) values.put(o[0], o[5]);
        try {
            File f = optionFile();
            if (f.isFile()) {
                Properties p = new Properties();
                try (InputStream in = Files.newInputStream(f.toPath())) { p.load(in); }
                for (String[] o : OPTS) {
                    String v = p.getProperty(o[0]);
                    if (v != null) values.put(o[0], v.trim());
                }
                System.out.println("[steel] shader preset loaded from " + f.getName());
            }
        } catch (Throwable t) {
            System.out.println("[steel] shader preset load failed: " + t);
        }
        selectedPreset = detectPreset();
    }

    private String detectPreset() {
        if (matches("极速")) return "极速";
        if (matches("画质")) return "画质";
        return "均衡";
    }

    private void applyPreset(String name) {
        Map<String, String> p = presetValues(name);
        for (var e : p.entrySet()) if (values.containsKey(e.getKey())) values.put(e.getKey(), e.getValue());
        selectedPreset = name;
    }

    private static Map<String, String> presetValues(String name) {
        Map<String, String> m = new LinkedHashMap<>();
        boolean fast = "极速".equals(name);
        boolean high = "画质".equals(name);
        m.put("MOTION_BLUR", fast ? "false" : "true");
        m.put("MOTION_BLUR_STRENGTH", high ? "1.5" : "1.0");
        m.put("SHADOW", fast ? "false" : "true");
        m.put("shadowMapResolution", high ? "2048" : (fast ? "512" : "1024"));
        m.put("shadowDistance", high ? "192.0" : (fast ? "64.0" : "128.0"));
        m.put("SHADOW_FILTER", high ? "true" : "false");
        m.put("SHADOW_COLOR", high ? "true" : "false");
        m.put("SHADOW_ENTITY", high ? "true" : "false");
        m.put("AO", high ? "true" : "false");
        m.put("LIGHT_SHAFT", high ? "true" : "false");
        m.put("TAA", high ? "true" : "false");
        m.put("FXAA", fast ? "false" : "true");
        m.put("REFLECTION", "true");
        m.put("REFLECTION_TRANSLUCENT", high ? "true" : "false");
        m.put("REFRACTION", fast ? "false" : "true");
        m.put("CLOUDS", fast ? "1" : "2");
        m.put("WAVING_WATER", "true");
        m.put("LENS_FLARE", fast ? "false" : "true");
        m.put("VIGNETTE", "false");
        m.put("CHROMATIC_ABERRATION", high ? "true" : "false");
        m.put("DIRTY_LENS", "false");
        m.put("DOF", "false");
        for (String k : new String[]{"WAVING_GRASS","WAVING_CROP","WAVING_PLANT","WAVING_TALL_PLANT","WAVING_LEAF","WAVING_VINE","WAVING_LAVA","WAVING_FIRE","WAVING_LANTERN"})
            m.put(k, fast ? "false" : "true");
        m.put("DYNAMIC_HANDLIGHT", "true");
        m.put("EXPOSURE", high ? "-0.25" : "-0.50");
        m.put("SKY_EXPOSURE_D", high ? "0.00" : "-0.25");
        m.put("SKY_EXPOSURE_N", "0.00");
        m.put("BLOOM_STRENGTH", fast ? "0.25" : (high ? "0.75" : "0.50"));
        m.put("BLOOM_RADIUS", high ? "3" : (fast ? "1" : "2"));
        m.put("BLOOM_CONTRAST", "0");
        m.put("TONEMAP_UPPER_CURVE", high ? "0.90" : "0.80");
        m.put("TONEMAP_WHITE_CURVE", high ? "2.00" : "2.50");
        m.put("SATURATION", high ? "1.05" : "1.00");
        m.put("VIBRANCE", high ? "1.05" : "1.00");
        return m;
    }

    private boolean matches(String name) {
        Map<String, String> p = presetValues(name);
        for (var e : p.entrySet()) if (!e.getValue().equals(values.getOrDefault(e.getKey(), ""))) return false;
        return true;
    }

    private boolean shaderAvailable() {
        try { Class.forName("net.irisshaders.iris.Iris"); return true; } catch (Throwable t) { return false; }
    }

    private void saveAndReload() {
        try {
            File f = optionFile();
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            StringBuilder sb = new StringBuilder();
            sb.append("# GZL 画面预设 / BSL v10.1.9\n");
            for (String[] o : OPTS) sb.append(o[0]).append('=').append(values.getOrDefault(o[0], o[5])).append('\n');
            Files.write(f.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
            System.out.println("[steel] shader preset saved -> " + f + " (pack=" + shaderPackName() + ")");
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            try { iris.getMethod("clearShaderPackOptionQueue").invoke(null); } catch (Throwable ignored) {}
            iris.getMethod("reload").invoke(null);
            msg = "已应用并重载光影：" + selectedPreset + " 预设";
            msgAt = UiKit.now();
        } catch (Throwable t) {
            msg = "应用失败：" + (t.getCause() != null ? t.getCause() : t);
            msgAt = UiKit.now();
            System.out.println("[steel] shader preset apply failed: " + t);
        }
    }

    private boolean isCompact() { return f_96543_ < 760 || f_96544_ < 430; }

    private int presetY() { return isCompact() ? 48 : 58; }
    private int presetH() { return isCompact() ? 26 : 32; }

    @Override
    protected void m_7856_() {
        compact = isCompact();
        int w = f_96543_, h = f_96544_;
        panelW = Math.min(820, w - (compact ? 16 : 48));
        panelX = (w - panelW) / 2;
        rowsX = panelX + (compact ? 8 : 14);
        rowsW = panelW - (compact ? 16 : 28);
        panelTop = compact ? 104 : 122;
        listY = panelTop + 10;
        rowH = compact ? 24 : 31;
        listBottom = h - (compact ? 46 : 58);
        visibleRows = Math.max(1, (listBottom - listY) / rowH);
        scroll = 0; scrollPos = 0f; scrollAt = 0L;
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        if (panelW == 0) m_7856_();
        gg.m_280509_(0, 0, w, h, 0xFF06090D);
        UiKit.backdrop(gg, w, h);
        long t = UiKit.now();
        for (int i = 0; i < 5; i++) {
            int gy = (int) ((h * (i + 1) / 6.0 + Math.sin(t / 3000.0 + i) * 10) % h);
            gg.m_280509_(0, gy, w, gy + 1, 0x0E55D7FF);
        }
        int hh = compact ? 42 : 56;
        gg.m_280509_(0, 0, w, hh, 0xEE080C11);
        gg.m_280509_(0, hh - 2, w, hh, UiKit.GOLD);
        UiKit.icon(gg, "monitor", compact ? 12 : 22, compact ? 12 : 18, compact ? 16 : 20, UiKit.GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_("画面预设"), compact ? 36 : 50, compact ? 11 : 17, UiKit.TEXT);
        if (!compact) gg.m_280430_(f_96547_, Component.m_237113_("SHADER PRESETS · BSL v10.1.9"), compact ? 0 : 132, 20, UiKit.DIM);
        drawBack(gg, mx, my);

        // 预设按钮
        int py = presetY(), ph = presetH();
        int gap = 8, bw = (rowsW - gap * 2) / 3;
        hoverPreset = -1;
        for (int i = 0; i < PRESET_NAMES.length; i++) {
            int bx = rowsX + i * (bw + gap);
            boolean hov = mx >= bx && mx <= bx + bw && my >= py && my <= py + ph;
            if (hov) hoverPreset = i;
            boolean on = PRESET_NAMES[i].equals(selectedPreset);
            if (on || hov) UiKit.glow(gg, bx, py, bw, ph, on ? UiKit.GOLD : UiKit.CYAN, on ? 0.8f : 0.45f);
            UiKit.roundFill(gg, bx, py, bw, ph, on ? 0xFF1B2A38 : (hov ? 0xEE263748 : 0xCC151E27), 5);
            UiKit.gradient(gg, bx + 1, py + 2, bw - 2, ph - 3, on ? 0xFF243A4E : 0x00000000, 0x00000000);
            UiKit.roundFill(gg, bx, py, bw, 2, on ? UiKit.GOLD : (hov ? UiKit.GOLD_HI : UiKit.LINE), 1);
            String name = PRESET_NAMES[i] + (on ? " ✓" : "");
            gg.m_280430_(f_96547_, Component.m_237113_(name), bx + (bw - f_96547_.m_92895_(name)) / 2, py + (ph - 8) / 2, on ? UiKit.GOLD_HI : UiKit.TEXT);
            if (!compact && hov) {
                String d = PRESET_DESC[i];
                int dw = f_96547_.m_92895_(d);
                int dx = Math.min(w - dw - 8, Math.max(8, bx + bw / 2 - dw / 2));
                gg.m_280509_(dx - 6, py + ph + 4, dx + dw + 6, py + ph + 20, 0xEE080C11);
                gg.m_280430_(f_96547_, Component.m_237113_(d), dx, py + ph + 8, UiKit.MUTED);
            }
        }

        UiKit.panel(gg, panelX, panelTop, panelW, h - panelTop - (compact ? 38 : 48), true);
        float a = UiKit.easeOut(openedAt, 220L);
        int slide = (int) (10 * (1f - a));
        // 行
        hoverRow = -1;
        String lastGroup = "";
        int drawn = 0;
        for (int i = 0; i < OPTS.length; i++) {
            String[] o = OPTS[i];
            boolean groupStart = !o[2].equals(lastGroup);
            if (groupStart) lastGroup = o[2];
            if (groupStart) { /* group header is shown inline before first row of group via row label prefix */ }
        }
        // 简化：按可见区滚动绘制行（分组名以左侧小标签显示）
        int maxScroll = Math.max(0, findRowCount() - visibleRows);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        {
            long nowS = UiKit.now();
            scrollPos = UiKit.approach(scrollPos, scroll, scrollAt, nowS);
            scrollAt = nowS;
        }
        int baseRow = (int) Math.floor(scrollPos);
        int idx = 0;
        for (int i = 0; i < OPTS.length; i++) {
            String[] o = OPTS[i];
            boolean newGroup = i == 0 || !o[2].equals(OPTS[i - 1][2]);
            if (newGroup) {
                if (idx >= baseRow - 1 && idx <= baseRow + visibleRows) {
                    int gy = listY + Math.round((idx - scrollPos) * rowH);
                    if (gy + rowH > listY && gy < listBottom) {
                    gg.m_280430_(f_96547_, Component.m_237113_(o[2]), rowsX + slide + 6, gy + 2, UiKit.GOLD);
                    gg.m_280509_(rowsX + slide + 8 + f_96547_.m_92895_(o[2]), gy + 9, rowsX + rowsW - 8, gy + 10, 0x33C9A227);
                    }
                }
                idx++;
            }
            if (idx >= baseRow - 1 && idx <= baseRow + visibleRows) {
                int ry = listY + Math.round((idx - scrollPos) * rowH);
                if (ry + rowH <= listY || ry >= listBottom) { idx++; continue; }
                boolean hov = mx >= rowsX && mx <= rowsX + rowsW && my >= ry && my <= ry + rowH - 3;
                if (hov) hoverRow = i;
                if (hov) {
                    UiKit.roundFill(gg, rowsX + slide, ry, rowsW, rowH - 3, 0xFF1A2734, 3);
                    UiKit.roundFill(gg, rowsX + slide, ry, 3, rowH - 3, UiKit.GOLD_HI, 1);
                }
                gg.m_280430_(f_96547_, Component.m_237113_(o[1]), rowsX + slide + 18, ry + (rowH - 10) / 2, UiKit.TEXT);
                // 控件右侧
                String cur = values.getOrDefault(o[0], o[5]);
                String[] vals = o[3].split("\\|"), disp = o[4].split("\\|");
                String show = cur; int ci = -1;
                for (int k = 0; k < vals.length; k++) if (vals[k].equals(cur)) { show = disp[k]; ci = k; break; }
                int cw = 156;
                int cx = rowsX + slide + rowsW - cw;
                boolean ch = mx >= cx && mx <= cx + cw && my >= ry + 2 && my <= ry + rowH - 5;
                UiKit.roundFill(gg, cx, ry + 2, cw, rowH - 7, ch ? 0xFF2B3A4A : 0xFF141E28, 4);
                UiKit.gradient(gg, cx + 1, ry + 2, cw - 2, rowH - 7, ch ? 0x33FFFFFF : 0x00000000, 0x00000000);
                UiKit.roundFill(gg, cx, ry + 2, cw, 1, ch ? UiKit.GOLD_HI : UiKit.LINE, 0);
                if (vals.length == 2 && ("true".equals(vals[0]) || "true".equals(vals[1]))) {
                    boolean on = "true".equals(cur);
                    int bw2 = 46, bx2 = cx + cw - bw2 - 4, by2 = ry + 6, bh2 = rowH - 13;
                    gg.m_280509_(bx2, by2, bx2 + bw2, by2 + bh2, on ? 0xFF1F6E4A : 0xFF3A2325);
                    gg.m_280509_(bx2 + (on ? bw2 - 20 : 3), by2 + 3, bx2 + (on ? bw2 - 3 : 20), by2 + bh2 - 3, on ? UiKit.GREEN : 0xFFB9C2CB);
                    String t2 = on ? "开" : "关";
                    gg.m_280430_(f_96547_, Component.m_237113_(t2), bx2 - 26, ry + (rowH - 12) / 2, UiKit.MUTED);
                } else {
                    String label = (ci >= 0 ? show : cur);
                    gg.m_280430_(f_96547_, Component.m_237113_(label), cx + 10, ry + (rowH - 12) / 2, UiKit.TEXT);
                    if (ci >= 0) gg.m_280430_(f_96547_, Component.m_237113_((ci + 1) + "/" + vals.length), cx + cw - 34, ry + (rowH - 12) / 2, UiKit.DIM);
                    UiKit.icon(gg, "chevron-down", cx + cw - 16, ry + (rowH - 12) / 2, 10, UiKit.MUTED);
                }
            }
            idx++;
        }
        // 滚动条
        int sbX = rowsX + rowsW - 4, sbTop = listY, sbH = visibleRows * rowH;
        int total = findRowCount();
        if (total > visibleRows) {
            gg.m_280509_(sbX, sbTop, sbX + 3, sbTop + sbH, 0x331A2632);
            int thumbH = Math.max(24, (int) (sbH * visibleRows / (float) total));
            int thumbY = sbTop + (int) ((sbH - thumbH) * (scrollPos / (float) Math.max(1, total - visibleRows)));
            gg.m_280509_(sbX, thumbY, sbX + 3, thumbY + thumbH, UiKit.GOLD);
        }

        // 底部按钮
        int by = h - (compact ? 34 : 44);
        int bw3 = compact ? 150 : 190, bh3 = compact ? 26 : 30;
        boolean ah = mx >= w / 2 - bw3 - 8 && mx <= w / 2 - 8 && my >= by && my <= by + bh3;
        boolean rh = mx >= w / 2 + 8 && mx <= w / 2 + 8 + 118 && my >= by && my <= by + bh3;
        UiKit.button(gg, w / 2 - bw3 - 8, by, bw3, bh3, "应用并重载光影", ah, true);
        UiKit.button(gg, w / 2 + 8, by, 118, bh3, "恢复推荐", rh, false);
        String hint = !msg.isEmpty() && UiKit.now() - msgAt < 5000 ? msg : "滚轮滑动 · 修改后点「应用并重载光影」才生效 · BSL 写实预设 · 中文自研界面";
        gg.m_280430_(f_96547_, Component.m_237113_(hint), (w - f_96547_.m_92895_(hint)) / 2, by - (compact ? 13 : 16), UiKit.MUTED);
        if (shaderAvailable()) {
            String pack = "光影包：" + shaderPackName();
            gg.m_280430_(f_96547_, Component.m_237113_(pack), panelX + 10, panelTop - 14, UiKit.DIM);
        } else {
            gg.m_280430_(f_96547_, Component.m_237113_("未检测到 Oculus 光影模组"), panelX + 10, panelTop - 14, UiKit.RED_HI);
        }
    
        UiKit.enterFade(gg, openedAt, f_96543_, f_96544_);
}

    private int findRowCount() {
        int n = 0;
        for (int i = 0; i < OPTS.length; i++) {
            if (i == 0 || !OPTS[i][2].equals(OPTS[i - 1][2])) n++;
            n++;
        }
        return n;
    }

    private void drawBack(GuiGraphics gg, int mx, int my) {
        boolean cp = isCompact();
        int bw = cp ? 64 : 74, bh = cp ? 24 : 28, bx = f_96543_ - bw - (cp ? 10 : 20), by = cp ? 9 : 14;
        boolean hv = mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
        gg.m_280509_(bx, by, bx + bw, by + bh, hv ? 0xEE263748 : 0xCC151E27);
        gg.m_280509_(bx, by, bx + bw, by + 1, hv ? UiKit.GOLD_HI : UiKit.LINE);
        UiKit.icon(gg, "back", bx + 9, by + (cp ? 5 : 7), cp ? 12 : 14, UiKit.GOLD_HI);
        gg.m_280430_(f_96547_, Component.m_237113_("返回"), bx + (cp ? 24 : 28), by + (cp ? 8 : 10), UiKit.TEXT);
    }

    private boolean isBack(double mx, double my) {
        boolean cp = isCompact();
        int bw = cp ? 64 : 74, bh = cp ? 24 : 28, bx = f_96543_ - bw - (cp ? 10 : 20), by = cp ? 9 : 14;
        return mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
    }

    @Override
    public boolean m_6050_(double mx, double my, double delta) {
        scroll += delta > 0 ? -2 : 2;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, findRowCount() - visibleRows)));
        return true;
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        int w = f_96543_, h = f_96544_;
        if (isBack(mx, my)) { f_96541_.m_91152_(parent); return true; }
        // 预设按钮
        int py = presetY(), ph = presetH(), gap = 8, bw = (rowsW - gap * 2) / 3;
        for (int i = 0; i < PRESET_NAMES.length; i++) {
            int bx = rowsX + i * (bw + gap);
            if (mx >= bx && mx <= bx + bw && my >= py && my <= py + ph) {
                applyPreset(PRESET_NAMES[i]);
                msg = "已选择预设「" + PRESET_NAMES[i] + "」，点「应用并重载光影」生效";
                msgAt = UiKit.now();
                return true;
            }
        }
        // 行点击
        int idx = 0;
        int maxScroll = Math.max(0, findRowCount() - visibleRows);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        {
            long nowC = UiKit.now();
            scrollPos = UiKit.approach(scrollPos, scroll, scrollAt, nowC);
            scrollAt = nowC;
        }
        int baseRowC = (int) Math.floor(scrollPos);
        for (int i = 0; i < OPTS.length; i++) {
            String[] o = OPTS[i];
            boolean newGroup = i == 0 || !o[2].equals(OPTS[i - 1][2]);
            if (newGroup) idx++;
            if (idx >= baseRowC - 1 && idx <= baseRowC + visibleRows) {
                int ry = listY + Math.round((idx - scrollPos) * rowH);
                if (ry + rowH <= listY || ry >= listBottom) { idx++; continue; }
                if (mx >= rowsX && mx <= rowsX + rowsW && my >= ry && my <= ry + rowH - 3) {
                    cycleOpt(o);
                    selectedPreset = detectPreset();
                    return true;
                }
            }
            idx++;
        }
        // 底部按钮
        int by = h - (compact ? 34 : 44);
        int bw3 = compact ? 150 : 190, bh3 = compact ? 26 : 30;
        if (mx >= w / 2 - bw3 - 8 && mx <= w / 2 - 8 && my >= by && my <= by + bh3) { saveAndReload(); return true; }
        if (mx >= w / 2 + 8 && mx <= w / 2 + 126 && my >= by && my <= by + bh3) {
            applyPreset("均衡");
            msg = "已恢复推荐预设，点「应用并重载光影」生效";
            msgAt = UiKit.now();
            return true;
        }
        return super.m_6375_(mx, my, button);
    }

    private void cycleOpt(String[] o) {
        String[] vals = o[3].split("\\|");
        String cur = values.getOrDefault(o[0], o[5]);
        int ci = 0;
        for (int k = 0; k < vals.length; k++) if (vals[k].equals(cur)) { ci = k; break; }
        values.put(o[0], vals[(ci + 1) % vals.length]);
        msg = "已修改：" + o[1] + " → " + o[4].split("\\|")[(ci + 1) % vals.length] + "（应用后生效）";
        msgAt = UiKit.now();
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { f_96541_.m_91152_(parent); return true; }
        if (key == 266) { scroll -= Math.max(1, visibleRows - 1); return true; }
        if (key == 267) { scroll += Math.max(1, visibleRows - 1); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
