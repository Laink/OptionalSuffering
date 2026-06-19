package com.lwi.optionalsuffering;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Manages the live "enemies slain" counter as a real {@link ServerBossEvent} — one per player, added
 * only to them. Because it is a genuine server boss event, vanilla syncs it to the client and anything
 * that reacts to boss bars (Jade's push-down, our own stacking, other mods) handles it for free; no
 * custom packet or client overlay is needed.
 *
 * <p>In per-player mode each bar shows that player's own kills; in pooled mode every bar shows the
 * shared total (so all players see the same progress toward the group goal). The bars are transient
 * runtime state — they are rebuilt by the server poll, so a mid-invasion restart simply re-creates them.
 */
public final class InvasionBossBars {
    /** Colour/style of the bar: red, smooth (un-notched) fill. */
    private static final BossEvent.BossBarColor COLOR = BossEvent.BossBarColor.RED;
    private static final BossEvent.BossBarOverlay OVERLAY = BossEvent.BossBarOverlay.PROGRESS;

    private static final Map<UUID, ServerBossEvent> BARS = new HashMap<>();

    /** Ensure {@code player} has an up-to-date bar showing {@code value} / {@code target}. */
    public static void show(ServerPlayer player, int value, int target) {
        ServerBossEvent bar = BARS.computeIfAbsent(player.getUUID(),
                id -> new ServerBossEvent(name(value, target), COLOR, OVERLAY));
        bar.setName(name(value, target));
        bar.setProgress(target <= 0 ? 1.0F : Mth.clamp((float) value / target, 0.0F, 1.0F));
        bar.addPlayer(player); // no-op if already added
    }

    /** Remove {@code player}'s bar, hiding it on their client. Safe if they have none. */
    public static void hide(ServerPlayer player) {
        ServerBossEvent bar = BARS.remove(player.getUUID());
        if (bar != null) {
            bar.removeAllPlayers();
        }
    }

    private static Component name(int value, int target) {
        return Component.translatable("optionalsuffering.hud.counter", value, target);
    }

    private InvasionBossBars() {}
}
