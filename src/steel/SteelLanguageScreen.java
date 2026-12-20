package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;

/** 语言选择：滚轮滑动列表 + 当前语言高亮；选择后立即应用并重载资源。 */
public class SteelLanguageScreen extends Screen {
    private final Screen parent;
    private final List<String> codes = new ArrayList<>();
    private final List<LanguageInfo> infos = new ArrayList<>();
    private int scroll = 0;
    private float scrollPos = 0f;
    private long scrollAt = 0L;
    private final long openedAt = UiKit.now();
    private int hoverRow = -1;
    private int listX, listW, listY, rowH, visibleRows, listBottom;
    private int panelTop = 92, footerH = 44;

    public SteelLanguageScreen(Screen parent) {
        super(Component.m_237113_("语言"));
        this.parent = parent;
        try {
            LanguageManager lm = Minecraft.m_91087_().m_91102_();
            SortedMap<String, LanguageInfo> map = lm.m_264450_();
            for (var e : map.entrySet()) { codes.add(e.getKey()); infos.add(e.getValue()); }
        } catch (Throwable ignored) {}
    }

    private boolean compact() { return f_96543_ < 760 || f_96544_ < 430; }

    private void clampScroll() {
        int max = Math.max(0, codes.size() - Math.max(1, visibleRows));
        scroll = Math.max(0, Math.min(scroll, max));
    }

    @Override
    protected void m_7856_() {
        boolean cp = compact();
        int h = f_96544_;
        listX = cp ? 10 : Math.max(28, (f_96543_ - Math.min(660, f_96543_ - 48)) / 2);
        listW = cp ? f_96543_ - 20 : Math.min(660, f_96543_ - 48);
        footerH = cp ? 30 : 44;
        panelTop = cp ? 70 : 92;
        listY = cp ? 82 : 104;
        rowH = cp ? 24 : 34;
        listBottom = h - footerH - 6;
        visibleRows = Math.max(1, (listBottom - listY) / rowH);
        clampScroll();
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
        UiKit.icon(gg, "globe", cp ? 12 : 22, cp ? 12 : 18, cp ? 16 : 20, UiKit.GOLD);
        gg.m_280430_(f_96547_, Component.m_237113_(cp ? "语言" : "语言 / LANGUAGE"), cp ? 36 : 50, cp ? 11 : 18, UiKit.TEXT);
        drawBack(gg, mx, my);

        String curCode = "zh_cn";
        try { curCode = f_96541_.m_91102_().m_264236_(); } catch (Throwable ignored) {}
        gg.m_280430_(f_96547_, Component.m_237113_("当前：" + curCode + (cp ? "" : " · 选择后自动重载资源并返回设置")), listX, cp ? 52 : 72, UiKit.MUTED);
        UiKit.panel(gg, cp ? listX - 4 : listX - 10, panelTop, listW + (cp ? 8 : 20), h - panelTop - footerH, true);

        clampScroll();
        float a = UiKit.easeOut(openedAt, 220L);
        int slide = (int) (12 * (1f - a));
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
            if (idx < 0 || idx >= codes.size()) continue;
            int ry = listY + Math.round((idx - scrollPos) * rowH);
            if (ry + rowH <= listY || ry >= listBottom) continue;
            boolean hov = mx >= listX && mx <= listX + listW && my >= ry && my <= ry + rowH - 4;
            if (hov) hoverRow = idx;
            boolean sel = codes.get(idx).equalsIgnoreCase(curCode);
            if (sel) {
                gg.m_280509_(listX + slide, ry, listX + listW + slide, ry + rowH - 4, 0xFF1B2A38);
                gg.m_280509_(listX + slide, ry, listX + slide + 3, ry + rowH - 4, UiKit.GOLD);
            } else if (hov) {
                gg.m_280509_(listX + slide, ry, listX + listW + slide, ry + rowH - 4, 0x7714202C);
            }
            gg.m_280509_(listX + slide, ry + rowH - 5, listX + listW + slide, ry + rowH - 4, 0x22AAB7C4);
            String name = infos.get(idx).m_264517_().getString();
            gg.m_280430_(f_96547_, Component.m_237113_(name), listX + slide + 14, ry + (rowH - 12) / 2, sel ? UiKit.GOLD_HI : UiKit.TEXT);
            if (sel) UiKit.icon(gg, "check", listX + listW - 30, ry + (rowH - 14) / 2, 14, UiKit.GOLD_HI);
            else if (hov) UiKit.icon(gg, "chevron-right", listX + listW - 24, ry + (rowH - 12) / 2, 12, UiKit.MUTED);
        }
        gg.m_280618_();

        // 滚动条
        int sbX = listX + listW - 2;
        int sbTop = listY, sbH = visibleRows * rowH;
        if (codes.size() > visibleRows) {
            gg.m_280509_(sbX, sbTop, sbX + 3, sbTop + sbH, 0x331A2632);
            int thumbH = Math.max(24, (int) (sbH * visibleRows / (float) Math.max(1, codes.size())));
            int maxScroll = Math.max(1, codes.size() - visibleRows);
            int thumbY = sbTop + (int) ((sbH - thumbH) * (scrollPos / (float) maxScroll));
            gg.m_280509_(sbX, thumbY, sbX + 3, thumbY + thumbH, UiKit.GOLD);
        }

        int by = h - (cp ? 27 : 36);
        String hint = cp ? ("滚轮滑动 · 共 " + codes.size() + " 种语言")
                : ("滚轮滑动 · 第 " + (codes.isEmpty() ? 0 : Math.max(0, Math.min(Math.max(0, codes.size() - visibleRows), (int) Math.round(scrollPos))) + 1) + "–" + Math.min(codes.size(), Math.max(0, Math.min(Math.max(0, codes.size() - visibleRows), (int) Math.round(scrollPos))) + visibleRows) + " 项 / 共 " + codes.size() + " 种语言");
        gg.m_280430_(f_96547_, Component.m_237113_(hint), (w - f_96547_.m_92895_(hint)) / 2, by, UiKit.MUTED);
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
        scroll += delta > 0 ? -2 : 2;
        clampScroll();
        return true;
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        if (button != 0) return super.m_6375_(mx, my, button);
        if (isBack(mx, my)) { f_96541_.m_91152_(parent); return true; }
        if (hoverRow >= 0 && hoverRow < codes.size()) {
            String code = codes.get(hoverRow);
            try {
                LanguageManager lm = f_96541_.m_91102_();
                lm.m_264110_(code);
                f_96541_.f_91066_.f_92075_ = code;
                f_96541_.f_91066_.m_92169_();
                f_96541_.m_91391_();
                f_96541_.m_91152_(parent);
            } catch (Throwable ignored) {}
            return true;
        }
        return super.m_6375_(mx, my, button);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { f_96541_.m_91152_(parent); return true; }
        if (key == 266) { scroll -= visibleRows; clampScroll(); return true; }
        if (key == 267) { scroll += visibleRows; clampScroll(); return true; }
        if (key == 268) { scroll = 0; clampScroll(); return true; }
        if (key == 269) { scroll = Integer.MAX_VALUE; clampScroll(); return true; }
        return super.m_7933_(key, scan, mods);
    }

    @Override public boolean m_7043_() { return false; }
}
