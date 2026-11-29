package com.cdp.throwingopt.mixin;

import com.cdp.throwingopt.client.ThrowVisual;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tacz.guns.client.model.functional.LeftHandRender;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LeftHandRender.class, remap = false)
abstract class GunLeftHandMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void throwingopt$hideLeftHand(PoseStack pose, VertexConsumer vertices, ItemDisplayContext context,
                                          int light, int overlay, CallbackInfo callback) {
        if (ThrowVisual.hidesGunLeftHand() && context.firstPerson()) callback.cancel();
    }
}
