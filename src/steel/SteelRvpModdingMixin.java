package org.ywzj.vehicle.mixin.client;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.ywzj.rvp.network.C2SSelectModdingSubWeapon;

/** 同 SteelModdingMixin：放行 RVP 自定义改装/弹药选择的工具检查。 */
@Mixin(value = C2SSelectModdingSubWeapon.class, remap = false)
public class SteelRvpModdingMixin {
    private static int steel$logged;

    @Inject(method = "hasModdingTool", at = @At("HEAD"), cancellable = true, remap = false)
    private static void steel$allowModding(ItemStack mainHand, ItemStack offHand, CallbackInfoReturnable<Boolean> cir) {
        if (steel$logged++ < 5) System.out.println("[steel] modding tool check bypassed (rvp)");
        cir.setReturnValue(true);
    }
}
