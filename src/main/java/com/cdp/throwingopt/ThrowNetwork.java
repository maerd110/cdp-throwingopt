package com.cdp.throwingopt;

import com.cdp.throwingopt.client.ThrowInput;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ThrowNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ThrowingOpt.ID, "quick_throw"), () -> VERSION,
            NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

    private ThrowNetwork() {}

    static void register() {
        CHANNEL.messageBuilder(Request.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeVarInt(m.token()).writeEnum(m.action()))
                .decoder(b -> new Request(b.readVarInt(), b.readEnum(Action.class)))
                .consumerMainThread((m, ctx) -> {
                    var player = ctx.get().getSender();
                    if (player != null && available(player.connection.connection)) QuickThrowServer.request(player, m);
                }).add();
        CHANNEL.messageBuilder(Reply.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> b.writeVarInt(m.token()).writeEnum(m.status()))
                .decoder(b -> new Reply(b.readVarInt(), b.readEnum(Status.class)))
                .consumerMainThread((m, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ThrowInput.receive(m)))
                .add();
    }

    public static boolean available(Connection connection) {
        return CHANNEL.isRemotePresent(connection);
    }

    public static void request(int token, Action action) {
        CHANNEL.sendToServer(new Request(token, action));
    }

    static void reply(ServerPlayer player, int token, Status status) {
        if (player.connection != null && player.connection.connection.isConnected() && available(player.connection.connection))
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Reply(token, status));
    }

    public enum Action { START, RELEASE, CANCEL }
    public enum Status { STARTED, THROWN, CANCELLED }
    record Request(int token, Action action) {}
    public record Reply(int token, Status status) {}
}
