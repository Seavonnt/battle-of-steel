package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import steel.client.UiKit;

import java.util.ArrayList;
import java.util.List;

/** 战雷风聊天输入栏（替换原版 ChatScreen）：保留历史、Enter 发送、/ 命令、上下键翻历史。 */
public class ChatScreen extends Screen {
    private static final List<String> HISTORY = new ArrayList<>();
    private static int historyIndex = -1;
    private final String initial;
    private EditBox input;

    public ChatScreen(String initial) {
        super(Component.m_237113_("聊天"));
        this.initial = initial == null ? "" : initial;
    }

    @Override
    protected void m_7856_() {
        int w = f_96543_, h = f_96544_;
        int iw = Math.min(520, w - 48);
        input = new EditBox(f_96547_, (w - iw) / 2, h - 40, iw, 20, Component.m_237113_("输入消息"));
        input.m_94199_(256);
        input.m_94144_(initial);
        m_142416_(input);
        try { m_264313_(input); } catch (Throwable ignored) { input.m_93692_(true); }
        historyIndex = -1;
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        int w = f_96543_, h = f_96544_;
        // 底部渐变 + 金线
        gg.m_280509_(0, h - 62, w, h, 0xCC05080C);
        gg.m_280509_(0, h - 62, w, h - 60, 0x66C9A227);
        // 输入框背景
        int iw = Math.min(520, w - 48), ix = (w - iw) / 2, iy = h - 40;
        gg.m_280509_(ix - 6, iy - 4, ix + iw + 6, iy + 24, 0xEE0C131B);
        gg.m_280509_(ix - 6, iy - 4, ix + iw + 6, iy - 3, UiKit.GOLD);
        gg.m_280509_(ix - 6, iy + 23, ix + iw + 6, iy + 24, 0x66C9A227);
        super.m_88315_(gg, mx, my, partial);
        String hint = "Enter 发送 · ↑↓ 历史 · Esc 取消 · 以 / 开头为命令";
        int tw = f_96547_.m_92895_(hint);
        gg.m_280430_(f_96547_, Component.m_237113_(hint), (w - tw) / 2, h - 58, UiKit.DIM);
        String tag = "聊天";
        gg.m_280430_(f_96547_, Component.m_237113_(tag), ix - 6 - f_96547_.m_92895_(tag) - 10, h - 34, UiKit.GOLD);
    }

    private void send() {
        if (input == null) return;
        String text = input.m_94155_().trim();
        if (text.isEmpty()) { close(); return; }
        if (text.startsWith("/")) {
            // 在线战斗中禁止使用原版命令（/publish、/gamemode、/tp 等会破坏对局或绕过限制）
            try { if (f_96541_.f_91074_ != null) f_96541_.f_91074_.m_213846_(Component.m_237113_("战斗中不可使用命令")); } catch (Throwable ignored) {}
            close();
            return;
        }
        if (HISTORY.isEmpty() || !HISTORY.get(HISTORY.size() - 1).equals(text)) {
            HISTORY.add(text);
            if (HISTORY.size() > 60) HISTORY.remove(0);
        }
        historyIndex = -1;
        try {
            var p = f_96541_.f_91074_;
            if (p != null && p.f_108617_ != null) {
                if (text.startsWith("/")) p.f_108617_.m_246623_(text.substring(1)); // sendCommand(不含 /)
                else p.f_108617_.m_246175_(text); // sendChat
            }
        } catch (Throwable ignored) {}
        close();
    }

    private void close() {
        f_96541_.m_91152_(null);
    }

    @Override
    public boolean m_7933_(int key, int scan, int mods) {
        if (key == 256) { close(); return true; }
        if (key == 257 || key == 335) { send(); return true; }
        if (key == 265 || key == 264) {
            if (!HISTORY.isEmpty()) {
                if (key == 265) historyIndex = historyIndex < 0 ? HISTORY.size() - 1 : Math.max(0, historyIndex - 1);
                else historyIndex = Math.min(HISTORY.size() - 1, historyIndex + 1);
                if (input != null) { input.m_94144_(HISTORY.get(historyIndex)); }
            }
            return true;
        }
        return super.m_7933_(key, scan, mods);
    }

    @Override
    public boolean m_6375_(double mx, double my, int button) {
        return super.m_6375_(mx, my, button);
    }

    @Override public boolean m_7043_() { return false; }
}
