package com.cdp.throwingopt.mixin;

import com.cdp.throwingopt.client.ThrowInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = LocalPlayer.class, remap = false)
abstract class TapMovementMixin {
    @Group(name = "tapMovement", min = 3, max = 3)
    @Redirect(method = {"aiStep", "canStartSprinting"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"), require = 0)
    private boolean throwingopt$movementDuringTap(LocalPlayer player) {
        return player.isUsingItem() && !ThrowInput.preservesMovement(player);
    }

    @Group(name = "tapMovement", min = 3, max = 3)
    @Redirect(method = {"m_8107_", "m_264082_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;m_6117_()Z"), require = 0)
    private boolean throwingopt$movementDuringTapSrg(LocalPlayer player) {
        return throwingopt$movementDuringTap(player);
    }
}
