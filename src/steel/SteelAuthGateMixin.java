package org.ywzj.vehicle.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Function;

/**
 * 单人世界打开门禁（在线单机）：
 *  - 拦截 WorldOpenFlows.openWorld / createFreshLevel（含 quick-play / 命令行启动直达世界）；
 *  - 未通过 GZL 网关登录+连接时取消打开世界并强制回登录界面；
 *  - 防止脚本/命令行绕过登录进入单人世界。
 */
@Mixin(value = WorldOpenFlows.class, remap = false)
public class SteelAuthGateMixin {
    @Inject(method = "m_233133_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$gateOpenWorld(Screen screen, String levelName, CallbackInfo ci) {
        steel$gate(ci);
    }

    @Inject(method = "m_233157_", at = @At("HEAD"), cancellable = true, remap = false)
    private void steel$gateCreateWorld(String levelName, LevelSettings settings, WorldOptions options,
                                       Function<RegistryAccess, WorldDimensions> dimensions, CallbackInfo ci) {
        steel$gate(ci);
    }

    private static void steel$gate(CallbackInfo ci) {
        if (steel.client.GzlGateway.isAuthenticated()) return;
        ci.cancel();
        Minecraft mc = Minecraft.m_91087_();
        if (mc != null) mc.m_91152_(new steel.client.GzlLoginScreen("请先登录 GZL 账号并连接服务器"));
    }
}
