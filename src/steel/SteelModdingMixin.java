package org.ywzj.vehicle.mixin.client;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.ywzj.vehicle.network.message.ClientVehicleSelectPartWeapon;

/** 改装选择界面由钢铁战役的选车界面直接打开，玩家手里不一定有改装工具；这里放行 YWZJ 的改装包。 */
@Mixin(value = ClientVehicleSelectPartWeapon.class, remap = false)
public class SteelModdingMixin {
    private static int steel$logged;

    @Inject(method = "hasModdingTool", at = @At("HEAD"), cancellable = true, remap = false)
    private static void steel$allowModding(ItemStack mainHand, ItemStack offHand, CallbackInfoReturnable<Boolean> cir) {
        if (steel$logged++ < 5) System.out.println("[steel] modding tool check bypassed (ywzj)");
        cir.setReturnValue(true);
    }
}
