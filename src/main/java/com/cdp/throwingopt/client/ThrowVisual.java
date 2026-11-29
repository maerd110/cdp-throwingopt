package com.cdp.throwingopt.client;

import com.cdp.throwingopt.ThrowingOpt;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.event.FirstPersonRenderGunEvent;
import com.tacz.guns.client.event.FirstPersonRenderEvent;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ThrowingOpt.ID, value = Dist.CLIENT)
public final class ThrowVisual {
    private static final long RELEASE_MS = 305;
    private static final long EXTEND_MS = 115;
    private static final long RETRACT_MS = 145;
    private static final long SETTLE_MS = 185;
    private static final float ELBOW_TO_GRIP = .32f;
    // These positions are elbow pivots. The grip stays a fixed distance along the forearm.
    private static final Pose HIDDEN = new Pose(-.70f, -1.10f, -.41f, -35, -20, -23);
    private static final Pose LIFTED = new Pose(-.55f, -.45f, -.59f, -52, -24, -9);
    private static final Pose READY = new Pose(-.49f, -.50f, -.54f, -74, -23, -22);
    private static Motion motion;
    private static boolean hideGunLeftHand;

    private ThrowVisual() {}

    private enum Phase { DRAW, RELEASE, RETRACT }

    private record Motion(LocalPlayer player, int hotbar, ItemStack weapon, ItemStack item, long started,
                          long liftTime, Phase phase, Pose from, boolean concurrent) {}

    private record Pose(float x, float y, float z, float pitch, float yaw, float roll) {
        Pose to(Pose end, float t) {
            return new Pose(Mth.lerp(t, x, end.x), Mth.lerp(t, y, end.y), Mth.lerp(t, z, end.z),
                    Mth.lerp(t, pitch, end.pitch), Mth.lerp(t, yaw, end.yaw), Mth.lerp(t, roll, end.roll));
        }

        void transform(PoseStack pose) {
            pose.translate(x, y, z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.ZP.rotationDegrees(roll));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
        }

        Pose extendFromElbow() {
            return new Pose(x - .055f, y + .035f, z - .075f, -92, -48, -14);
        }
    }

    static void begin(LocalPlayer player, int hotbar, ItemStack weapon, ItemStack item, int prepareTicks, boolean concurrent) {
        motion = new Motion(player, hotbar, weapon, item, Util.getMillis(),
                Math.max(90, Math.min(160, prepareTicks * 25L)), Phase.DRAW, HIDDEN, concurrent);
    }

    static void release() { transition(Phase.RELEASE); }
    static void retract() { transition(Phase.RETRACT); }
    static void clear() { motion = null; }
    public static boolean hidesGunLeftHand() { return hideGunLeftHand; }

    public static boolean hidesNearThrownItem(Projectile projectile) {
        if (motion == null || motion.phase() != Phase.RELEASE || Minecraft.getInstance().getCameraEntity() != motion.player())
            return false;
        var owner = projectile.getOwner();
        return (owner == motion.player() || owner == null) && projectile.tickCount <= 3
                && projectile.position().distanceToSqr(motion.player().getEyePosition()) < 1;
    }

    private static void transition(Phase phase) {
        if (motion == null || motion.phase() != Phase.DRAW) return;
        long now = Util.getMillis();
        motion = new Motion(motion.player(), motion.hotbar(), motion.weapon(), motion.item(), now, motion.liftTime(),
                phase, drawPose(motion, now - motion.started()), motion.concurrent());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void render(RenderHandEvent event) {
        if (motion == null) return;
        var client = Minecraft.getInstance();
        var player = motion.player();
        if (client.player != player || client.getCameraEntity() != player || !player.isAlive() || player.isSpectator()
                || player.getInventory().selected != motion.hotbar()) {
            clear();
            return;
        }
        long elapsed = Util.getMillis() - motion.started();
        if (motion.phase() == Phase.RELEASE && elapsed >= RELEASE_MS
                || motion.phase() == Phase.RETRACT && elapsed >= RETRACT_MS) {
            clear();
            return;
        }
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        float weaponShift = switch (motion.phase()) {
            case DRAW -> smooth(elapsed / 140f);
            case RELEASE -> 1 - smooth((elapsed - 80) / (RELEASE_MS - 80f));
            case RETRACT -> 1 - smooth(elapsed / (float) RETRACT_MS);
        };
        if (motion.concurrent() && IGun.getIGunOrNull(event.getItemStack()) != null) {
            var pose = event.getPoseStack();
            pose.pushPose();
            hideGunLeftHand = true;
            try {
                shiftWeapon(pose, weaponShift);
                FirstPersonRenderEvent.onRenderHand(event);
            } finally {
                hideGunLeftHand = false;
                pose.popPose();
            }
        } else {
            var weapon = motion.concurrent() ? player.getMainHandItem() : motion.weapon();
            drawWeapon(client, event, player, weapon, weaponShift);
            if (!weapon.isEmpty()) drawRightHand(client, event, player, weaponShift);
        }
        var position = switch (motion.phase()) {
            case DRAW -> drawPose(motion, elapsed);
            case RELEASE -> releasePose(motion.from(), elapsed);
            case RETRACT -> motion.from().to(HIDDEN, ease(elapsed / (float) RETRACT_MS));
        };
        boolean held = motion.phase() != Phase.RELEASE;
        drawLeftHand(client, event, player, position, held ? motion.item() : ItemStack.EMPTY);
    }

    private static Pose drawPose(Motion state, long elapsed) {
        if (elapsed < state.liftTime()) return HIDDEN.to(LIFTED, ease(elapsed / (float) state.liftTime()));
        return LIFTED.to(READY, ease((elapsed - state.liftTime()) / (float) SETTLE_MS));
    }

    private static Pose releasePose(Pose from, long elapsed) {
        var extended = from.extendFromElbow();
        if (elapsed <= EXTEND_MS) return from.to(extended, ease(elapsed / (float) EXTEND_MS));
        return extended.to(HIDDEN, ease((elapsed - EXTEND_MS) / (float) (RELEASE_MS - EXTEND_MS)));
    }

    private static float ease(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * t * (10 + t * (6 * t - 15));
    }

    private static float smooth(float v) {
        float t = Mth.clamp(v, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void shiftWeapon(PoseStack pose, float shift) {
        pose.translate(.14 * shift, -.075 * shift, .03 * shift);
        pose.mulPose(Axis.ZP.rotationDegrees(-8 * shift));
        pose.mulPose(Axis.XP.rotationDegrees(5 * shift));
    }

    private static void drawWeapon(Minecraft client, RenderHandEvent event, LocalPlayer player, ItemStack stack, float shift) {
        if (stack.isEmpty()) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            if (IGun.getIGunOrNull(stack) != null
                    && IClientItemExtensions.of(stack).getCustomRenderer() instanceof GunItemRendererWrapper gun) {
                var model = gun.getModel(stack);
                var texture = gun.getTextureLocation(stack);
                if (model == null || texture == null || model.getRootNode() == null) return;
                shiftWeapon(pose, shift);
                // The real gun temporarily leaves the hotbar during use. Render its idle pose without advancing its put-away animation.
                model.cleanAnimationTransform();
                pose.translate(0, 1.5, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
                FirstPersonRenderGunEvent.applyFirstPersonGunTransform(player, stack, pose, model,
                        Math.max(.0001f, event.getPartialTick()));
                boolean renderHand = model.getRenderHand();
                model.setRenderHand(false);
                try {
                    model.render(pose, stack, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, RenderType.entityCutout(texture),
                            event.getPackedLight(), OverlayTexture.NO_OVERLAY);
                } finally {
                    model.setRenderHand(renderHand);
                }
            } else {
                pose.translate(.53, -.41 - .11 * shift, -.71);
                client.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false,
                        pose, event.getMultiBufferSource(), player.level(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, 0);
            }
        } finally {
            pose.popPose();
        }
    }

    private static void drawRightHand(Minecraft client, RenderHandEvent event, LocalPlayer player, float shift) {
        if (!(client.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            new Pose(.46f + .07f * shift, -.54f - .045f * shift, -.73f, -67, 8, 12).transform(pose);
            pose.scale(.85f, .85f, .85f);
            pose.translate(5.75f / 16, -10.5f / 16, 0);
            renderer.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
        } finally {
            pose.popPose();
        }
    }

    private static void drawLeftHand(Minecraft client, RenderHandEvent event, LocalPlayer player, Pose elbow, ItemStack item) {
        if (!(client.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            elbow.transform(pose);
            pose.translate(0, ELBOW_TO_GRIP, 0);
            pose.pushPose();
            pose.scale(.85f, .85f, .85f);
            pose.translate(-5.75f / 16, -10.5f / 16, 0);
            drawNeutralLeftArm(renderer, event, player);
            pose.popPose();
            if (!item.isEmpty() && IClientItemExtensions.of(item).getCustomRenderer() instanceof AnimateGeoItemRenderer<?, ?> geo) {
                var model = geo.getModel(item);
                var texture = geo.getTextureLocation(item);
                if (model == null || texture == null || model.getRootNode() == null) return;
                pose.translate(.018, .10, .075);
                pose.mulPose(Axis.XP.rotationDegrees(62));
                pose.mulPose(Axis.YP.rotationDegrees(20));
                pose.scale(.76f, .76f, .76f);
                pose.translate(0, 1.5, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
                var vertices = event.getMultiBufferSource().getBuffer(RenderType.entityCutout(texture));
                model.getRootNode().render(pose, ItemDisplayContext.NONE, vertices,
                        event.getPackedLight(), OverlayTexture.NO_OVERLAY);
            }
        } finally {
            pose.popPose();
        }
    }

    private static void drawNeutralLeftArm(PlayerRenderer renderer, RenderHandEvent event, LocalPlayer player) {
        var model = renderer.getModel();
        var arm = model.leftArm;
        var sleeve = model.leftSleeve;
        var armPose = arm.storePose();
        var sleevePose = sleeve.storePose();
        boolean armVisible = arm.visible;
        boolean sleeveVisible = sleeve.visible;
        try {
            // The normal hand renderer reapplies item-use arm poses; use the baked mesh at its neutral pose.
            arm.resetPose();
            sleeve.resetPose();
            arm.visible = true;
            sleeve.visible = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
            var skin = player.getSkinTextureLocation();
            var buffers = event.getMultiBufferSource();
            var pose = event.getPoseStack();
            int light = event.getPackedLight();
            arm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            sleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        } finally {
            arm.loadPose(armPose);
            sleeve.loadPose(sleevePose);
            arm.visible = armVisible;
            sleeve.visible = sleeveVisible;
        }
    }
}
