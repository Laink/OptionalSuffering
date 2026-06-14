package com.lwi.optionalsuffering.client;

import com.lwi.optionalsuffering.OptionalSuffering;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Resets the client-side invasion HUD state when the player joins or leaves a world.
 *
 * <p>{@link ClientInvasionState} is static and is only ever set by the server's HUD packet. The server
 * sends the "invasion over" packet once, to the players present at that tick, so a player who leaves
 * mid-invasion (e.g. dies and quits to the title screen, or disconnects) never receives it. Without
 * this reset the stale {@code active=true} would survive the world change and leave the counter stuck
 * on screen in every later world for the rest of the game session.
 *
 * <p>Clearing on join is also what makes a fresh world with no invasion start with the HUD hidden; if
 * an invasion really is active, the server poll re-shows it within half a second.
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID, value = Dist.CLIENT)
public final class ClientInvasionEvents {
    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        ClientInvasionState.set(false, 0, 0);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientInvasionState.set(false, 0, 0);
    }

    private ClientInvasionEvents() {}
}
