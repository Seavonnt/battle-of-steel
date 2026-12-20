package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import java.util.function.Consumer;

/** 开启 Forge 早期窗口时，资源重载阶段用的是 ForgeLoadingOverlay；同样用加载动画接管它。 */
@Mixin(value = net.minecraftforge.client.loading.ForgeLoadingOverlay.class, remap = false)
public class SteelForgeLoadingMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private ReloadInstance reload;
    @Shadow @Final private Consumer<Optional<Throwable>> onFinish;

    @Inject(method = "m_88315_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$loadingVideo(GuiGraphics gg, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        try {
            if (steel.client.SteelLoading.render(gg, mouseX, mouseY, partial, minecraft, reload, onFinish)) ci.cancel();
        } catch (Throwable t) {
            System.out.println("[steel] forge loading video error: " + t);
            steel.client.SteelLoading.fail();
        }
    }
}
