package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 战场边界外的区块客户端直接丢弃（不接收、不渲染）：外面是虚空，看不到边界外的地形。 */
@Mixin(value = ClientPacketListener.class, remap = false)
public class SteelChunkCullMixin {
    private static int logged;

    @Inject(method = "m_183388_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$cullOutsideArena(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        try {
            int cx = packet.m_195717_(), cz = packet.m_195718_();
            if (steel.client.BattleStarter.isChunkOutsideArena(cx, cz)) {
                if (logged++ < 3) System.out.println("[steel] chunk culled outside arena: " + cx + "," + cz);
                ci.cancel();
            }
        } catch (Throwable ignored) {}
    }
}
