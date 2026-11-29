package com.cdp.throwingopt.client;

import com.cdp.codpattern.client.ClientTdmState;
import com.cdp.codpattern.client.input.ThrowableKeyMappings;
import com.cdp.codpattern.core.throwable.ThrowableInventoryService;
import com.cdp.codpattern.core.throwable.ThrowableItemHelper;
import com.cdp.throwingopt.ThrowNetwork;
import com.cdp.throwingopt.ThrowNetwork.Action;
import com.cdp.throwingopt.ThrowNetwork.Status;
import com.cdp.throwingopt.ThrowingOpt;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.function.Predicate;

@Mod.EventBusSubscriber(modid = ThrowingOpt.ID, value = Dist.CLIENT)
public final class ThrowInput {
    private static final int TAP_WINDOW_TICKS = 4;
    private static int pressed;
    private static Use active;
    private static int serverReadyTick = -1;
    private static int nextToken;

    private ThrowInput() {}

    private enum Intent { HOLDING, TAP, RELEASED }

    private record Use(LocalPlayer player, int slot, int hotbar, int prepareTicks, int started, Intent intent,
                       int token, int released) {
        boolean withinTapWindow() { return player.tickCount - started <= TAP_WINDOW_TICKS; }
        boolean concurrent() { return token != 0; }

        Use releaseKey() {
            return new Use(player, slot, hotbar, prepareTicks, started, withinTapWindow() ? Intent.TAP : Intent.RELEASED,
                    token, player.tickCount);
        }
    }

    @FunctionalInterface
    public interface Transition {
        void apply(LocalPlayer player, int slot, boolean down, boolean wasDown);
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) rememberPress(InputConstants.getKey(event.getKey(), event.getScanCode()));
    }

    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_PRESS) rememberPress(InputConstants.Type.MOUSE.getOrCreate(event.getButton()));
    }

    private static void rememberPress(InputConstants.Key key) {
        var client = Minecraft.getInstance();
        if (client.screen != null || client.player == null || !ClientTdmState.hasRoomContext()) return;
        for (int slot = 0; slot < ThrowableInventoryService.SLOT_COUNT; slot++) {
            if (ThrowableKeyMappings.get(slot).isActiveAndMatches(key)) pressed |= 1 << slot;
        }
    }

    public static void route(LocalPlayer player, int slot, boolean down, boolean wasDown,
                             Transition original, Predicate<LocalPlayer> canStart, Runnable cancel) {
        var client = Minecraft.getInstance();
        int bit = 1 << slot;
        boolean tapped = (pressed & bit) != 0;
        pressed &= ~bit;
        if (active != null && active.player() != player) reset();
        if (active != null) {
            if (active.slot() != slot) return;
            boolean concurrent = active.concurrent();
            if (client.screen != null || !client.isWindowActive() || player.getInventory().selected != active.hotbar()
                    || !ClientTdmState.hasRoomContext() || !player.isAlive() || player.isSpectator()
                    || serverReadyTick < 0 && player.tickCount - active.started() >= 60
                    || !concurrent && (!player.isUsingItem() || !ThrowableItemHelper.isThrowableStack(player.getUseItem()))) {
                if (concurrent) cancelConcurrent();
                else cancel.run();
                active = null;
                ThrowVisual.retract();
                return;
            }
            if (!down && active.intent() == Intent.HOLDING) {
                active = active.releaseKey();
                if (concurrent) ThrowNetwork.request(active.token(), Action.RELEASE);
            }
            if (concurrent) {
                if (active.released() >= 0 && serverReadyTick >= 0) {
                    if (player.tickCount >= serverReadyTick) ThrowVisual.release();
                    if (player.tickCount - Math.max(active.released(), serverReadyTick) > 60) scrolled();
                }
                return;
            }
            if (active.intent() != Intent.HOLDING && serverReadyTick >= 0 && player.tickCount >= serverReadyTick
                    && player.getTicksUsingItem() >= active.prepareTicks()) {
                active = null;
                original.apply(player, slot, false, true);
                ThrowVisual.release();
            }
            return;
        }
        if ((!tapped && (!down || wasDown)) || client.screen != null || !client.isWindowActive()
                || !player.isAlive() || player.isSpectator()) return;

        ItemStack thrown = ThrowableInventoryService.getDisplayStack(player, slot);
        if (!ThrowableItemHelper.isThrowableStack(thrown)) return;
        ItemStack first = ThrowableInventoryService.getDisplayStack(player, ThrowableInventoryService.SLOT_ONE);
        boolean quick = slot == ThrowableInventoryService.SLOT_TWO && ThrowOptions.quickThrow()
                && ThrowableItemHelper.isThrowableStack(first) && !throwableId(first).equals(throwableId(thrown));
        int hotbar = player.getInventory().selected;
        boolean concurrent = quick && ThrowNetwork.available(player.connection.getConnection());
        if (concurrent) {
            if (!canStart.test(player)) return;
            if (++nextToken == 0) ++nextToken;
            int prepare = ThrowableItemHelper.getPrepareTicks(thrown);
            serverReadyTick = -1;
            active = new Use(player, slot, hotbar, prepare, player.tickCount, down ? Intent.HOLDING : Intent.TAP,
                    nextToken, down ? -1 : player.tickCount);
            ThrowVisual.begin(player, hotbar, ItemStack.EMPTY, thrown.copyWithCount(1), prepare, true);
            ThrowNetwork.request(nextToken, Action.START);
            if (!down) ThrowNetwork.request(nextToken, Action.RELEASE);
            return;
        }
        ItemStack weapon = quick ? player.getMainHandItem().copy() : ItemStack.EMPTY;
        ItemStack handItem = quick ? thrown.copyWithCount(1) : ItemStack.EMPTY;
        original.apply(player, slot, true, false);
        if (!player.isUsingItem() || !ThrowableItemHelper.isThrowableStack(player.getUseItem())
                || ThrowableInventoryService.getActiveSlot(player) != slot) return;

        int prepare = ThrowableItemHelper.getPrepareTicks(player.getUseItem());
        serverReadyTick = -1;
        active = new Use(player, slot, hotbar, prepare, player.tickCount, down ? Intent.HOLDING : Intent.TAP, 0, -1);
        if (quick) ThrowVisual.begin(player, hotbar, weapon, handItem, prepare, false);
        else ThrowVisual.clear();
    }

    private static String throwableId(ItemStack stack) {
        var tag = stack.getTag();
        return tag == null ? "" : tag.getString("ThrowableId");
    }

    public static boolean preservesMovement(LocalPlayer player) {
        return active != null && !active.concurrent() && active.player() == player && player.getInventory().selected == active.hotbar()
                && active.intent() != Intent.RELEASED && (active.intent() == Intent.TAP || active.withinTapWindow())
                && ThrowableItemHelper.isThrowableStack(player.getUseItem());
    }

    public static void confirmSlot(Player player, int slot) {
        if (active != null && !active.concurrent() && active.player() == player && active.slot() == slot && serverReadyTick < 0)
            serverReadyTick = player.tickCount + active.prepareTicks() + 2;
    }

    public static void receive(ThrowNetwork.Reply reply) {
        if (active == null || !active.concurrent() || active.token() != reply.token()
                || active.player() != Minecraft.getInstance().player) return;
        if (reply.status() == Status.STARTED) {
            serverReadyTick = active.player().tickCount + active.prepareTicks();
            return;
        }
        active = null;
        if (reply.status() == Status.THROWN) ThrowVisual.release();
        else ThrowVisual.retract();
    }

    private static void cancelConcurrent() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == active.player().connection && connection.getConnection().isConnected()
                && ThrowNetwork.available(connection.getConnection()))
            ThrowNetwork.request(active.token(), Action.CANCEL);
    }

    public static void scrolled() {
        if (active != null) {
            if (active.concurrent()) cancelConcurrent();
            active = null;
            ThrowVisual.retract();
        }
    }

    public static void reset() {
        if (active != null && active.concurrent()) cancelConcurrent();
        pressed = 0;
        active = null;
        serverReadyTick = -1;
        ThrowVisual.clear();
    }
}
