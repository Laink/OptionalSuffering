package com.lwi.optionalsuffering;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * The mod's single network channel. Only one server-to-client message is needed: a small HUD update
 * carrying {@code (active, kills, target)} for the receiving player.
 */
public final class Network {
    private static final String PROTOCOL = "1";
    private static SimpleChannel channel;

    public static void register() {
        channel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(OptionalSuffering.MODID, "main"),
                () -> PROTOCOL,
                PROTOCOL::equals,
                PROTOCOL::equals);
        channel.registerMessage(0, InvasionHudPacket.class,
                InvasionHudPacket::encode, InvasionHudPacket::decode, InvasionHudPacket::handle);
    }

    /** Send a HUD update to a single player. */
    public static void sendHud(ServerPlayer player, boolean active, int kills, int target) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), new InvasionHudPacket(active, kills, target));
    }

    private Network() {}
}
