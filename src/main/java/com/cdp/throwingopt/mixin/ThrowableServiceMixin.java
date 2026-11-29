package com.cdp.throwingopt.mixin;

import com.cdp.codpattern.core.throwable.ThrowableInventoryService;
import com.cdp.throwingopt.QuickThrowServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ThrowableInventoryService.class, remap = false)
abstract class ThrowableServiceMixin {
    @Inject(method = "startThrowableUse", at = @At("HEAD"), cancellable = true)
    private static void throwingopt$preventConcurrentUse(ServerPlayer player, int slot, CallbackInfoReturnable<Boolean> callback) {
        if (player != null && QuickThrowServer.active(player)) callback.setReturnValue(false);
    }

    @Inject(method = {"clearRuntime(Lnet/minecraft/server/level/ServerPlayer;Z)V", "abortSession"},
            at = @At("HEAD"))
    private static void throwingopt$resetConcurrentUse(ServerPlayer player, boolean sync, CallbackInfo callback) {
        QuickThrowServer.onInventoryReset(player);
    }
}
