package com.cdp.throwingopt;

import com.cdp.codpattern.app.match.model.RoomId;
import com.cdp.codpattern.app.match.port.ModeRoomReadPort;
import com.cdp.codpattern.compat.fpsmatch.FpsMatchGatewayProvider;
import com.cdp.codpattern.core.throwable.ThrowableInventoryService;
import com.cdp.codpattern.core.throwable.ThrowableInventoryState;
import com.cdp.throwingopt.ThrowNetwork.Status;
import com.cdp.throwingopt.mixin.ThrowableServiceAccess;
import me.xjqsh.lrtactical.api.item.IThrowable;
import me.xjqsh.lrtactical.capability.CustomItemCoolDownsProvider;
import me.xjqsh.lrtactical.item.ThrowableItem;
import me.xjqsh.lrtactical.item.index.ThrowableIndex;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.cdp.codpattern.core.throwable.ThrowableInventoryService.SLOT_ONE;
import static com.cdp.codpattern.core.throwable.ThrowableInventoryService.SLOT_TWO;
import static com.cdp.codpattern.core.throwable.ThrowableInventoryState.ACTIVE_SLOT_NONE;

@Mod.EventBusSubscriber(modid = ThrowingOpt.ID)
public final class QuickThrowServer {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final ThreadLocal<CookTime> COOK_TIME = new ThreadLocal<>();

    private QuickThrowServer() {}

    private record CookTime(LivingEntity player, int ticks) {}

    private static final class Session {
        final int token;
        final ServerPlayer player;
        final ServerLevel level;
        final RoomId room;
        final ThrowableInventoryState inventory;
        final ItemStack stack;
        final ThrowableItem item;
        final ThrowableIndex<?, ?> index;
        final int hotbar;
        final int startTick;
        final int prepareTicks;
        boolean released;

        Session(int token, ServerPlayer player, RoomId room, ThrowableInventoryState inventory,
                ItemStack stack, ThrowableItem item, ThrowableIndex<?, ?> index) {
            this.token = token;
            this.player = player;
            this.level = player.serverLevel();
            this.room = room;
            this.inventory = inventory;
            this.stack = stack;
            this.item = item;
            this.index = index;
            this.hotbar = player.getInventory().selected;
            this.startTick = player.server.getTickCount();
            this.prepareTicks = Math.max(0, index.getData().getPrepareTime());
        }
    }

    static void request(ServerPlayer player, ThrowNetwork.Request request) {
        var session = SESSIONS.get(player.getUUID());
        switch (request.action()) {
            case START -> {
                if (session != null && session.player == player && session.token == request.token()) return;
                Status status = session == null && start(player, request.token()) ? Status.STARTED : Status.CANCELLED;
                ThrowNetwork.reply(player, request.token(), status);
            }
            case RELEASE -> {
                if (session != null && session.player == player && session.token == request.token()) session.released = true;
            }
            case CANCEL -> {
                if (session != null && session.player == player && session.token == request.token())
                    finish(session, Status.CANCELLED);
            }
        }
    }

    private static boolean start(ServerPlayer player, int token) {
        if (token == 0 || !canUse(player) || !ThrowableServiceAccess.throwingopt$isRuntimeEnabled(player)) return false;
        var room = roomOf(player);
        var inventory = ThrowableInventoryService.getState(player).orElse(null);
        if (room == null || inventory == null || inventory.getActiveSlot() != ACTIVE_SLOT_NONE) return false;
        var first = inventory.getContainer().getItem(SLOT_ONE);
        var stack = inventory.getContainer().getItem(SLOT_TWO);
        var firstItem = IThrowable.of(first);
        if (firstItem == null || stack.isEmpty() || !(stack.getItem() instanceof ThrowableItem item)
                || firstItem.getId(first).equals(item.getId(stack))) return false;
        var index = item.getThrowableIndex(stack).orElse(null);
        if (index == null || onCooldown(player, index)) return false;

        SESSIONS.put(player.getUUID(), new Session(token, player, room, inventory, stack, item, index));
        inventory.setActiveSlot(SLOT_TWO);
        inventory.markDirty();
        ThrowableInventoryService.sync(player);
        return true;
    }

    private static boolean canUse(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isUsingItem() && player.containerMenu == player.inventoryMenu;
    }

    private static RoomId roomOf(ServerPlayer player) {
        return FpsMatchGatewayProvider.gateway().findPlayerRoomReadPort(player).map(ModeRoomReadPort::roomId).orElse(null);
    }

    private static boolean onCooldown(ServerPlayer player, ThrowableIndex<?, ?> index) {
        var category = index.getData().getCooldownCategory();
        return category != null && player.getCapability(CustomItemCoolDownsProvider.CAPABILITY)
                .map(cooldowns -> cooldowns.isOnCooldown(category)).orElse(false);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var session = SESSIONS.get(player.getUUID());
        if (session == null || session.player != player) return;
        if (!canUse(player) || player.serverLevel() != session.level || player.getInventory().selected != session.hotbar
                || session.inventory.getActiveSlot() != SLOT_TWO || session.stack.isEmpty()
                || session.inventory.getContainer().getItem(SLOT_TWO) != session.stack) {
            finish(session, Status.CANCELLED);
            return;
        }
        int elapsed = player.server.getTickCount() - session.startTick;
        var data = session.index.getData();
        boolean fuseExpired = data.isCookable() && elapsed - session.prepareTicks >= data.getEntityData().getLifeTime();
        if (!fuseExpired && (!session.released || elapsed < session.prepareTicks)) return;
        if (!session.room.equals(roomOf(player)) || !ThrowableServiceAccess.throwingopt$isRuntimeEnabled(player)
                || onCooldown(player, session.index)) {
            finish(session, Status.CANCELLED);
            return;
        }
        COOK_TIME.set(new CookTime(player, elapsed));
        try {
            session.item.onThrow(session.level, player, session.stack, session.index);
        } finally {
            COOK_TIME.remove();
            finish(session, Status.THROWN);
        }
    }

    public static int ticksUsingItem(LivingEntity player) {
        var cooking = COOK_TIME.get();
        return cooking != null && cooking.player() == player ? cooking.ticks() : player.getTicksUsingItem();
    }

    public static boolean active(ServerPlayer player) {
        var session = SESSIONS.get(player.getUUID());
        return session != null && session.player == player;
    }

    public static void onInventoryReset(ServerPlayer player) {
        if (player == null || !active(player)) return;
        var session = SESSIONS.remove(player.getUUID());
        ThrowNetwork.reply(player, session.token, Status.CANCELLED);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && active(player))
            finish(SESSIONS.get(player.getUUID()), Status.CANCELLED);
    }

    private static void finish(Session session, Status status) {
        SESSIONS.remove(session.player.getUUID(), session);
        if (session.inventory.getActiveSlot() == SLOT_TWO) {
            if (session.stack.isEmpty() && session.inventory.getContainer().getItem(SLOT_TWO) == session.stack)
                session.inventory.getContainer().replaceItem(SLOT_TWO, ItemStack.EMPTY);
            session.inventory.setActiveSlot(ACTIVE_SLOT_NONE);
            session.inventory.markDirty();
            if (session.player.connection != null && session.player.connection.connection.isConnected())
                ThrowableInventoryService.sync(session.player);
        }
        ThrowNetwork.reply(session.player, session.token, status);
    }
}
