package com.cdp.throwingopt.mixin;

import com.cdp.codpattern.adapter.forge.network.ModNetworkChannel;
import com.cdp.codpattern.core.throwable.ThrowableStopReason;
import com.cdp.codpattern.event.client.ThrowableClientInputHandler;
import com.cdp.codpattern.network.StopThrowableUsePacket;
import com.cdp.throwingopt.client.ThrowInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.InputEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ThrowableClientInputHandler.class, remap = false)
abstract class ThrowableInputMixin {
    @Shadow private static boolean syntheticUseHeld;

    @Shadow(prefix = "shadow$")
    private static void shadow$handleKeyTransition(LocalPlayer player, int slot, boolean down, boolean wasDown) {}

    @Shadow(prefix = "shadow$")
    private static void shadow$rollbackPrediction(LocalPlayer player) {}

    @Shadow(prefix = "shadow$")
    private static boolean shadow$canStartThrowableInput(LocalPlayer player) { throw new AssertionError(); }

    @Redirect(method = "onClientTick", at = @At(value = "INVOKE",
            target = "Lcom/cdp/codpattern/event/client/ThrowableClientInputHandler;handleKeyTransition(Lnet/minecraft/client/player/LocalPlayer;IZZ)V"))
    private static void throwingopt$route(LocalPlayer player, int slot, boolean down, boolean wasDown) {
        // Mixin 0.8.5 remaps direct shadow calls inside the lambda bodies.
        ThrowInput.route(player, slot, down, wasDown,
                (localPlayer, index, pressed, wasPressed) -> shadow$handleKeyTransition(localPlayer, index, pressed, wasPressed),
                localPlayer -> shadow$canStartThrowableInput(localPlayer), () -> {
            syntheticUseHeld = false;
            player.stopUsingItem();
            shadow$rollbackPrediction(player);
            if (Minecraft.getInstance().getConnection() != null)
                ModNetworkChannel.sendToServer(new StopThrowableUsePacket(ThrowableStopReason.SCROLL_CANCEL));
        });
    }

    @Inject(method = "onMouseScroll", at = @At("RETURN"))
    private static void throwingopt$scroll(InputEvent.MouseScrollingEvent event, CallbackInfo callback) {
        var player = Minecraft.getInstance().player;
        if (player != null && event.isCanceled() && !player.isUsingItem()) ThrowInput.scrolled();
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private static void throwingopt$reset(CallbackInfo callback) {
        ThrowInput.reset();
    }
}
