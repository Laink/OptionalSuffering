package com.lwi.optionalsuffering.client;

/**
 * Client-side mirror of the receiving player's invasion HUD data, updated by the network packet and
 * read by {@link InvasionHudOverlay}. Server-authoritative: the client never computes these values.
 */
public final class ClientInvasionState {
    private static boolean active;
    private static int kills;
    private static int target;

    public static void set(boolean active, int kills, int target) {
        ClientInvasionState.active = active;
        ClientInvasionState.kills = kills;
        ClientInvasionState.target = target;
    }

    public static boolean isActive() {
        return active;
    }

    public static int kills() {
        return kills;
    }

    public static int target() {
        return target;
    }

    private ClientInvasionState() {}
}
