package com.lwi.optionalsuffering;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-side glue (Forge event bus):
 * <ul>
 *   <li>{@link #onLevelTick} polls PureSuffering a few times per second to detect when an invasion
 *       starts or ends, keeps every player's boss bar in sync, and re-checks the skip goal.</li>
 *   <li>{@link #onLivingDeath} tallies qualifying kills and, when the goal is met, skips the
 *       invasion (clears it and optionally removes its enemies).</li>
 *   <li>{@link #onChangedDimension}/{@link #onLoggedOut} drop a player's bar when they leave the
 *       invasion level or disconnect.</li>
 * </ul>
 * The live counter is a real boss bar (see {@link InvasionBossBars}); vanilla syncs it, so Jade and any
 * other boss-bar-aware mod react to it automatically.
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID)
public final class ServerEvents {
    /** How often (in ticks) to poll PureSuffering and re-sync bars. 10 ticks = twice per second. */
    private static final int POLL_INTERVAL = 10;

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide()
                || !(event.level instanceof ServerLevel level)) {
            return;
        }
        if (level.getGameTime() % POLL_INTERVAL != 0L) {
            return;
        }

        final boolean psActive = PureSufferingProbe.isInvasionActive(level);
        final InvasionState state = InvasionState.get(level);
        final int target = OSConfig.KILLS_TO_SKIP.get();

        if (psActive && !state.isActive()) {
            // Invasion just started: arm the counter and show the bar (no chat message).
            state.begin(level);
            syncBars(level, state, target);
        } else if (!psActive && state.isActive()) {
            // Invasion ended on its own (dawn / external clear): drop the bars.
            // Note: isInvasionActive() reports active while EITHER day/night slot is running, so a
            // mere slot flip at dawn/dusk does not reach this branch and never wipes kills.
            state.end();
            for (ServerPlayer p : level.players()) {
                InvasionBossBars.hide(p);
            }
        } else if (state.isActive()) {
            // Ongoing: re-check the goal here too (a kill is no longer the only trigger -- a player
            // leaving or disconnecting can be what tips an at-goal group over), then keep each
            // player's bar fresh.
            if (trySkip(level, state, target)) {
                return;
            }
            syncBars(level, state, target);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        final InvasionState state = InvasionState.get(level);
        if (!state.isActive()) {
            return;
        }
        // One shared rule decides what counts (see InvasionEnemies): any hostile mob.
        if (!InvasionEnemies.isEnemy(event.getEntity())) {
            return;
        }

        final ServerPlayer killer = resolveKiller(event);
        if (killer == null) {
            return;
        }

        state.addKill(killer.getUUID());
        final int target = OSConfig.KILLS_TO_SKIP.get();
        if (!trySkip(level, state, target)) {
            syncBars(level, state, target); // reflect the new count immediately
        }
    }

    /**
     * Drop the bar for a player who changes dimension: the per-level poll only reaches players in the
     * invasion's level, so without this the bar would linger until they return.
     */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // The next poll in the destination level (if an invasion is active there) re-shows it.
            InvasionBossBars.hide(player);
        }
    }

    /** Drop and forget a disconnecting player's bar so nothing stale is broadcast to them on relog. */
    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            InvasionBossBars.hide(player);
        }
    }

    /** Show/refresh each in-level player's bar (or hide them all when the boss bar is disabled). */
    private static void syncBars(ServerLevel level, InvasionState state, int target) {
        final boolean show = OSConfig.SHOW_BOSS_BAR.get();
        final boolean perPlayer = OSConfig.PER_PLAYER.get();
        final int pooled = state.totalKills();
        for (ServerPlayer p : level.players()) {
            if (show) {
                InvasionBossBars.show(p, perPlayer ? state.killsOf(p.getUUID()) : pooled, target);
            } else {
                InvasionBossBars.hide(p);
            }
        }
    }

    /**
     * If the goal is reached, skip the invasion (clear it, optionally remove its mobs), drop the bars
     * and announce it. Returns whether the invasion was skipped.
     */
    private static boolean trySkip(ServerLevel level, InvasionState state, int target) {
        if (!state.goalReached(level, target, OSConfig.PER_PLAYER.get())) {
            return false;
        }
        PureSufferingProbe.endInvasion(level, OSConfig.CLEAR_INVASION_MOBS.get());
        state.end();
        final Component endMessage = Component.translatable("optionalsuffering.message.invasionEnded")
                .withStyle(ChatFormatting.GREEN);
        for (ServerPlayer p : level.players()) {
            InvasionBossBars.hide(p);
            p.sendSystemMessage(endMessage);
        }
        return true;
    }

    /** The player credited with this kill (direct melee attacker, or projectile owner), or {@code null}. */
    private static ServerPlayer resolveKiller(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer direct) {
            return direct;
        }
        if (event.getEntity().getKillCredit() instanceof ServerPlayer credited) {
            return credited;
        }
        return null;
    }

    private ServerEvents() {}
}
