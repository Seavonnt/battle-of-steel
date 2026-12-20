package net.minecraft.client.gui.screens;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import steel.client.SteelKeyPolicy;
import steel.client.UiKit;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 按键设置：分类筛选 + 滚轮滑动列表 + 点击改键、冲突解绑、恢复默认；原版玩法键与载具容器键已删除并解绑。 */
public class SteelKeyBindsScreen extends Screen {
    private final Screen parent;
    private final List<KeyMapping> all = new ArrayList<>();
    private final List<String> categories = new ArrayList<>();
    private final List<KeyMapping> shown = new ArrayList<>();
    private int cat = 0;
    private int scroll = 0;
    private float scrollPos = 0f;
    private long scrollAt = 0L;
    private KeyMapping capturing;
    private final long openedAt = UiKit.now();
    private long catAt = UiKit.now();
    private String msg = "";
    private long msgAt = 0L;
    private int listX, listW, listY, rowH, listBottom, visibleRows;
    private int hoverRow = -1;
    private int panelTop = 100, footerH = 44;

    public SteelKeyBindsScreen(Screen parent) {
        super(Component.m_237113_("按键设置"));
        this.parent = parent;
        loadKeys();
    }

    @SuppressWarnings("unchecked")
    private void loadKeys() {
        try {
            Field f = KeyMapping.class.getDeclaredField("f_90809_");
            f.setAccessible(true);
            Map<String, KeyMapping> map = (Map<String, KeyMapping>) f.get(null);
            for (KeyMapping km : map.values()) {
                if (SteelKeyPolicy.isRemoved(km)) continue; // 原版玩法按键 + 打开载具容器：删除且解绑
                all.add(km);
            }
            all.sort(Comparator.comparing((KeyMapping k) -> categoryName(k)).thenComparing(k -> keyName(k)));
            Set<String> cats = new LinkedHashSet<>();
            cats.add("全部");
            for (KeyMapping k : all) cats.add(categoryName(k));
            categories.addAll(cats);
            System.out.println("[steel] keybinds loaded: " + all.size() + " mappings, " + categories.size() + " categories");
        } catch (Throwable t) {
            System.out.println("[steel] keybind scan failed: " + t);
        }
        rebuild();
    }

    private static String categoryName(KeyMapping k) {
        try {
            if (SteelKeyPolicy.isCustomChat(k)) return "GZL 通用";
            String key = k.m_90858_();
            String s = Component.m_237115_(key).getString();
            return s == null || s.isEmpty() || s.equals(key) ? key : s;
        } catch (Throwable t) { return "其他"; }
    }

    private static String keyName(KeyMapping k) {
        try {
            if (SteelKeyPolicy.isCustomChat(k)) return "打开聊天（自定义聊天键）";
            String key = k.m_90860_();
            String s = Component.m_237115_(key).getString();
            return s == null || s.isEmpty() || s.equals(key) ? key : s;
        } catch (Throwable t) { return "?"; }
    }

    private void rebuild() {
        shown.clear();
        String c = cat == 0 ? null : categories.get(cat);
        for (KeyMapping k : all) if (c == null || categoryName(k).equals(c)) shown.add(k);
        clampScroll();
    }

    private boolean compact() { return f_96543_ < 760 || f_96544_ < 430; }

    private void clampScroll() {
        int max = Math.max(0, shown.size() - Math.max(1, visibleRows));
        scroll = Math.max(0, Math.min(scroll, max));
    }

    private int filterY() { return compact() ? 50 : 70; }
    private int filterH() { return compact() ? 22 : 26; }
    private int filterW() { return compact() ? 128 : 150; }
    private int resetW() { return compact() ? 86 : 110; }

    @Override
    protected void m_7856_() {
        try { SteelKeyPolicy.apply(); } catch (Throwable ignored) {}
        boolean cp = compact();
        int h = f_96544_;
        listX = cp ? 10 : Math.max(24, (f_96543_ - Math.min(700, f_96543_ - 40)) / 2);
        listW = cp ? f_96543_ - 20 : Math.min(700, f_96543_ - 40);
        footerH = cp ? 30 : 44;
        panelTop = cp ? 78 : 100;
        listY = cp ? 88 : 112;
        rowH = cp ? 24 : 34;
        listBottom = h - footerH - 6;
        visibleRows = Math.max(1, (listBottom - listY) / rowH);
        rebuild();
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        boolean cp = compact();
        gg.m_280509_(0, 0, w, h, 0xFF06090D);
        long t = UiKit.now();
        for (int i = 0; i < 5; i++) {
            int y = (int) ((h * (i + 1) / 6.0 + Math.sin(t / 3000.0 + i) * 10) % h);
            gg.m_280509_(0, y, w, y + 1, 0x0E55D7FF);
        }
        int hh = cp ? 42 : 56;
        gg.m_280509_(0, 0, w, hh, 0xEE080C11);
        gg.m_280509_(0, hh - 2, w, hh, UiKit.GOLD);
        UiKit.icon(gg, "keyboard", cp ? 12 : 22, cp ? 12 : 18, cp ? 16 : 20, UiKit.GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_("按键设置"), cp ? 36 : 50, cp ? 11 : 17, UiKit.TEXT);
        drawBack(gg, mx, my);

        // 分类筛选条
        int fx = listX, fy = filterY(), fw = filterW(), fh2 = filterH();
        boolean fh = mx >= fx && mx <= fx + fw && my >= fy && my <= fy + fh2;
        gg.m_280509_(fx, fy, fx + fw, fy + fh2, fh ? 0xEE263748 : 0xCC151E27);
        gg.m_280509_(fx, fy, fx + fw, fy + 1, UiKit.LINE);
        gg.m_280430_(f_96547_, Component.m_237113_("分类：" + categories.get(cat)), fx + 8, fy + (cp ? 6 : 8), UiKit.TEXT);
        UiKit.icon(gg, "chevron-down", fx + fw - 20, fy + 5, 12, UiKit.MUTED);
        if (!cp) gg.m_280430_(f_96547_, Component.m_237113_("点击按键名改键 · 滚轮滑动列表 · 冲突键自动解绑"), fx + fw + 14, fy + 9, UiKit.MUTED);
        int rw = resetW();
        int rx = listX + listW - rw;
        boolean rh = mx >= rx && mx <= rx + rw && my >= fy && my <= fy + fh2;
        UiKit.button(gg, rx, fy, rw, fh2, "恢复默认", rh, false);

        UiKit.panel(gg, cp ? listX - 4 : listX - 10, panelTop, listW + (cp ? 8 : 20), h - panelTop - footerH, true);
        float a = UiKit.easeOut(catAt, 200L);
        int slide = (int) (12 * (1f - a));

        clampScroll();
        {
            long nowS = UiKit.now();
            scrollPos = UiKit.approach(scrollPos, scroll, scrollAt, nowS);
            scrollAt = nowS;
        }
        int baseRow = (int) Math.floor(scrollPos);
        hoverRow = -1;
        gg.m_280588_(listX, listY, listX + listW, listBottom);
        for (int i = -1; i <= visibleRows; i++) {
            int idx = baseRow + i;
            if (idx < 0 || idx >= shown.size()) continue;
            KeyMapping km = shown.get(idx);
            int ry = listY + Math.round((idx - scrollPos) * rowH);
            if (ry + rowH <= listY || ry >= listBottom) continue;
            boolean hov = mx >= listX && mx <= listX + listW && my >= ry && my <= ry + rowH - 4;
            if (hov) hoverRow = idx;
            boolean cap = km == capturing;
            if (cap) gg.m_280509_(listX + slide, ry, listX + listW + slide, ry + rowH - 4, 0x552B3A4A);
            else if (hov) gg.m_280509_(listX + slide, ry, listX + listW + slide, ry + rowH - 4, 0x6614202C);
            gg.m_280509_(listX + slide, ry + rowH - 5, listX + listW + slide, ry + rowH - 4, 0x22AAB7C4);
            gg.m_280430_(f_96547_, Component.m_237113_(keyName(km)), listX + slide + 14, ry + (rowH - 12) / 2, UiKit.TEXT);
            String key = cap ? "按下新按键…" : km.m_90863_().getString();
            boolean unbound = km.m_90862_();
            int kw = Math.max(92, f_96547_.m_92895_(key) + 28);
            int kx = listX + slide + listW - kw - 24;
            gg.m_280509_(kx, ry + 5, kx + kw, ry + rowH - 9, cap ? 0xFF2B3A4A : (unbound ? 0xFF3A2325 : 0xFF141E28));
            gg.m_280509_(kx, ry + 5, kx + kw, ry + 6, cap ? UiKit.GOLD_HI : (unbound ? 0x99E24A3B : UiKit.LINE));
            gg.m_280430_(f_96547_, Component.m_237113_(key), kx + (kw - f_96547_.m_92895_(key)) / 2, ry + (rowH - 12) / 2, cap ? UiKit.GOLD_HI : (unbound ? 0xFFFF8A7A : UiKit.TEXT));
        }
        gg.m_280618_();

        // 滚动条
        int sbX = listX + listW - 2;
        int sbTop = listY, sbH = visibleRows * rowH;
        if (shown.size() > visibleRows) {
            gg.m_280509_(sbX, sbTop, sbX + 3, sbTop + sbH, 0x331A2632);
            int thumbH = Math.max(24, (int) (sbH * visibleRows / (float) Math.max(1, shown.size())));
            int maxScroll = Math.max(1, shown.size() - visibleRows);
            int thumbY = sbTop + (int) ((sbH - thumbH) * (scrollPos / (float) maxScroll));
            gg.m_280509_(sbX, thumbY, sbX + 3, thumbY + thumbH, UiKit.GOLD);
        }

        int by = h - (cp ? 27 : 36);
        int hintBase = Math.max(0, Math.min(Math.max(0, shown.size() - visibleRows), (int) Math.round(scrollPos)));
        String hint = "滚轮滑动 · 第 " + (shown.isEmpty() ? 0 : hintBase + 1) + "–" + Math.min(shown.size(), hintBase + visibleRows) + " 项 / 共 " + shown.size() + " 项";
        if (cp) hint = "滚轮滑动 · " + shown.size() + " 项";
        gg.m_280430_(f_96547_, Component.m_237113_(hint), (w - f_96547_.m_92895_(hint)) / 2, by, UiKit.MUTED);
        if (!msg.isEmpty() && UiKit.now() - msgAt < 2200) {
            gg.m_280430_(f_96547_, Component.m_237113_(msg), listX, by - (cp ? 14 : 18), UiKit.GREEN);
        }
    }

    private void drawBack(GuiGraphics gg, int mx, int my) {
        boolean cp = compact();
        int bw = cp ? 64 : 74, bh = cp ? 24 : 28, bx = f_96543_ - bw - (cp ? 10 : 20), by = cp ? 9 : 14;
        boolean hv = mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
        gg.m_280509_(bx, by, bx + bw, by + bh, hv ? 0xEE263748 : 0xCC151E27);
        gg.m_280509_(bx, by, bx + bw, by + 1, hv ? UiKit.GOLD_HI : UiKit.LINE);
        UiKit.icon(gg, "back", bx + 9, by + (cp ? 5 : 7), cp ? 12 : 14, UiKit.GOLD_HI);
        gg.m_280430_(f_96547_, Component.m_237113_("返回"), bx + (cp ? 24 : 28), by + (cp ? 8 : 10), UiKit.TEXT);
    }

    private boolean isBack(double mx, double my) {
        boolean cp = compact();
        int bw = cp ? 64 : 74, bh = cp ? 24 : 28, bx = f_96543_ - bw - (cp ? 10 : 20), by = cp ? 9 : 14;
        return mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
    }

    @Override
    public boolean m_6050_(double mx, double my, double delta) {
        if (capturing != null) return true;
        scroll += delta > 0 ? -2 : 2;
        clampScroll();
        return true;
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (capturing != null) {
            if (button == 1) assign(InputConstants.f_84822_); // 右键清除绑定
            else if (button >= 0 && button <= 7) assign(InputConstants.Type.MOUSE.m_84895_(button));
            return true;
        }
        if (button != 0) return super.m_6375_(mx, my, button);
        int w = f_96543_, h = f_96544_;
        if (isBack(mx, my)) { f_96541_.m_91152_(parent); return true; }
        int fx = listX, fy = filterY(), fw = filterW(), fh2 = filterH();
        if (mx >= fx && mx <= fx + fw && my >= fy && my <= fy + fh2) {
            cat = (cat + 1) % categories.size();
            scroll = 0; scrollPos = 0f; scrollAt = 0L; catAt = UiKit.now(); rebuild();
            return true;
        }
        int rw = resetW(), rx = listX + listW - rw;
        if (mx >= rx && mx <= rx + rw && my >= fy && my <= fy + fh2) {
            for (KeyMapping km : all) { try { km.m_90848_(km.m_90861_()); } catch (Throwable ignored) {} }
            try { KeyMapping.m_90854_(); } catch (Throwable ignored) {}
            try { f_96541_.f_91066_.m_92169_(); } catch (Throwable ignored) {}
            msg = "已恢复默认按键（已删除的原版玩法键保持解绑）"; msgAt = UiKit.now();
            return true;
        }
        if (hoverRow >= 0 && hoverRow < shown.size()) {
            capturing = shown.get(hoverRow);
            return true;
        }
        return super.m_6375_(mx, my, button);
    }

    private void assign(InputConstants.Key key) {
        KeyMapping target = capturing;
        capturing = null;
        if (target == null || key == null) return;
        try {
            // 冲突：把同键位的别的映射解绑
            for (KeyMapping other : all) {
                if (other == target) continue;
                try {
                    if (other.m_90863_().getString().equals(key.m_84875_().getString()) && !other.m_90862_()) {
                        f_96541_.f_91066_.m_92159_(other, InputConstants.f_84822_);
                    }
                } catch (Throwable ignored) {}
            }
            f_96541_.f_91066_.m_92159_(target, key);
            try { KeyMapping.m_90854_(); } catch (Throwable ignored) {}
            f_96541_.f_91066_.m_92169_();
            msg = "已设置：" + keyName(target) + " → " + key.m_84875_().getString();
            msgAt = UiKit.now();
        } catch (Throwable t) {
            msg = "改键失败：" + t.getMessage();
            msgAt = UiKit.now();
        }
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (capturing != null) {
            if (key == 256) { assign(InputConstants.f_84822_); return true; } // 与原版一致：ESC 取消并解绑
            assign(InputConstants.Type.KEYSYM.m_84895_(key));
            return true;
        }
        if (key == 256) { f_96541_.m_91152_(parent); return true; }
        if (key == 266) { scroll -= visibleRows; clampScroll(); return true; } // PageUp
        if (key == 267) { scroll += visibleRows; clampScroll(); return true; } // PageDown
        if (key == 268) { scroll = 0; scrollPos = 0f; scrollAt = 0L; clampScroll(); return true; }             // Home
        if (key == 269) { scroll = Integer.MAX_VALUE; clampScroll(); return true; } // End
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
