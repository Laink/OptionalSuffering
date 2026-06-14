package com.lwi.optionalsuffering;

import com.lwi.optionalsuffering.client.ClientInvasionState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server-to-client HUD update: whether an invasion is active for the receiver, their current kill
 * count, and the goal. The client stores it in {@link ClientInvasionState} for the overlay to draw.
 */
public final class InvasionHudPacket {
    private final boolean active;
    private final int kills;
    private final int target;

    public InvasionHudPacket(boolean active, int kills, int target) {
        this.active = active;
        this.kills = kills;
        this.target = target;
    }

    public static void encode(InvasionHudPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.active);
        buf.writeVarInt(msg.kills);
        buf.writeVarInt(msg.target);
    }

    public static InvasionHudPacket decode(FriendlyByteBuf buf) {
        return new InvasionHudPacket(buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(InvasionHudPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        // Apply on the client only; the nested supplier keeps the client class off the server.
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientInvasionState.set(msg.active, msg.kills, msg.target)));
        context.setPacketHandled(true);
    }
}
