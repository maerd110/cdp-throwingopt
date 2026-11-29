package com.cdp.throwingopt.mixin;

import com.cdp.throwingopt.QuickThrowServer;
import me.xjqsh.lrtactical.item.ThrowableItem;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ThrowableItem.class, remap = false)
abstract class ThrowableCookMixin {
    @Group(name = "cookTime", min = 1, max = 1)
    @Redirect(method = "onThrow", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;m_21252_()I"))
    private int throwingopt$cookTimeSrg(LivingEntity player) {
        return QuickThrowServer.ticksUsingItem(player);
    }

    @Group(name = "cookTime", min = 1, max = 1)
    @Redirect(method = "onThrow", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getTicksUsingItem()I"))
    private int throwingopt$cookTimeMapped(LivingEntity player) {
        return QuickThrowServer.ticksUsingItem(player);
    }
}
