package com.cdp.throwingopt.mixin;

import com.cdp.codpattern.core.throwable.ThrowableInventoryService;
import com.cdp.throwingopt.client.ThrowInput;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ThrowableInventoryService.class, remap = false)
abstract class ThrowableSyncMixin {
    @Inject(method = "applyClientSync", at = @At("RETURN"))
    private static void throwingopt$confirm(Player player, ItemStack[] stacks, int slot, CallbackInfo callback) {
        ThrowInput.confirmSlot(player, slot);
    }
}
