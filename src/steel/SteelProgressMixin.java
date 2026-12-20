package org.ywzj.vehicle.mixin.client;

import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 原版 ProgressScreen（“正在加入世界…”、资源/存档处理进度等）换成钢铁战役加载动画。 */
@Mixin(value = ProgressScreen.class, remap = false)
public class SteelProgressMixin {
    @Shadow private boolean f_96509_;
    @Shadow @Nullable private Component f_96506_;

    @Inject(method = "m_88315_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$render(GuiGraphics gg, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        try {
            if (this.f_96509_) return; // 已结束：交给原版收尾
            String label = "正在加载";
            if (this.f_96506_ != null) {
                String s = this.f_96506_.getString();
                String low = s.toLowerCase();
                if (s.contains("加入") || low.contains("joining") || s.contains("连接")) label = "正在加入战场";
                else if (s.contains("保存") || low.contains("saving")) label = "正在保存战场";
                else if (s.contains("退出") || low.contains("leaving")) label = "正在离开战场";
                else if (s.contains("世界") || low.contains("world")) label = "正在加载世界";
            }
            steel.client.SteelWorldLoading.renderJoining(gg, label, false, mouseX, mouseY);
            ci.cancel();
        } catch (Throwable t) {
            System.out.println("[steel] progress themed render failed: " + t);
        }
    }
}
