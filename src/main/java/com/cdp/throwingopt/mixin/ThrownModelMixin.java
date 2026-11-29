package com.cdp.throwingopt.mixin;

import com.cdp.throwingopt.client.ThrowVisual;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "me.xjqsh.lrtactical.client.renderer.entity.ThrowableEntityRenderer", remap = false)
abstract class ThrownModelMixin {
    @Inject(method = "render(Lme/xjqsh/lrtactical/entity/ThrowableItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void throwingopt$clearViewOnRelease(@Coerce Projectile item, float yaw, float partial, PoseStack pose,
                                               MultiBufferSource buffers, int light, CallbackInfo callback) {
        if (ThrowVisual.hidesNearThrownItem(item)) callback.cancel();
    }
}
