package com.lwi.optionalsuffering;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Server-side glue (Forge event bus):
 * <ul>
 *   <li>{@link #onLevelTick} polls PureSuffering a few times per second to detect when an invasion
 *       starts (blocking End invasions before the dragon, picking the escalating kill goal) or ends,
 *       keeps boss bars in sync, re-checks the skip goal, and applies the invasion luck modifier.</li>
 *   <li>{@link #onLivingDeath} tallies qualifying kills and skips the invasion when the goal is met.</li>
 *   <li>{@link #onChangedDimension}/{@link #onLoggedOut} drop a player's bar when they leave/disconnect.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID)
public final class ServerEvents {
    /** How often (in ticks) to poll PureSuffering and re-sync bars. 10 ticks = twice per second. */
    private static final int POLL_INTERVAL = 10;

    /** Per-dimension game-time until which a fresh invasion is suppressed (entry grace). Cleared on
     *  server stop so it can never bleed a future-timestamp into another world. */
    private static final Map<ResourceKey<Level>, Long> ENTRY_GRACE_UNTIL = new HashMap<>();

    /** Last dimension each player was seen in at a poll. Detects dimension changes by POLLING, so the
     *  entry grace also arms for teleports that fire no Forge event (the Fuze portal gun). */
    private static final Map<java.util.UUID, ResourceKey<Level>> LAST_DIM = new HashMap<>();

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide()
                || !(event.level instanceof ServerLevel level)) {
            return;
        }
        if (level.getGameTime() % POLL_INTERVAL != 0L) {
            return;
        }

        // Poll-based dimension-change detection: arm the entry grace for ANY arrival path (portals,
        // portal guns, modded teleports, login). Runs BEFORE the invasion-begin branch below, so an
        // invasion raised on the arriving player in this very poll is already inside the grace.
        for (ServerPlayer p : level.players()) {
            final ResourceKey<Level> prev = LAST_DIM.put(p.getUUID(), level.dimension());
            if (prev == null || !prev.equals(level.dimension())) {
                armEntryGrace(level);
            }
        }

        final boolean psActive = PureSufferingProbe.isInvasionActive(level);
        final InvasionState state = InvasionState.get(level);

        if (psActive && !state.isActive()) {
            // No invasion in the End until the Ender Dragon has been beaten in this world.
            if (OSConfig.NO_END_INVASION_BEFORE_DRAGON.get()
                    && level.dimension() == Level.END && !dragonBeaten(level)) {
                PureSufferingProbe.endInvasion(level, false);
                return;
            }
            // No players in this dimension -> a phantom invasion (PureSuffering schedules invasions in
            // empty dimensions too, e.g. the Nether at world start). Don't track it and don't let it
            // consume the world's "first invasion" slot -- otherwise the real invasion the player faces
            // is counted as the second (the bug behind "the first invasion shows the later goal").
            if (level.players().isEmpty()) {
                return;
            }
            // Entry grace: a player just arrived/logged into this dimension. Suppress this invasion
            // (clear its mobs) WITHOUT tracking it -- so no luck malus and the world's "first invasion"
            // slot is preserved -- so nobody is ambushed the instant they portal in. The next invasion
            // PureSuffering raises after the grace window is tracked normally.
            if (withinEntryGrace(level)) {
                PureSufferingProbe.endInvasion(level, true);
                OptionalSuffering.LOGGER.info("Invasion suppressed by dimension-entry grace in {}.",
                        level.dimension().location());
                return;
            }
            // Escalating, world-global goal: the world's FIRST invasion (with players) is easier. Only
            // WHETHER this was the first is fixed at begin; the kill count is re-read live from config.
            final InvasionState worldCount = InvasionState.get(level.getServer().overworld());
            final boolean wasFirst = worldCount.invasionsBegun() == 0;
            worldCount.bumpInvasions();
            state.begin(level, wasFirst);
            OptionalSuffering.LOGGER.info("Invasion tracking began in {} ({} online player(s), first={}).",
                    level.dimension().location(), level.players().size(), wasFirst);
            syncBars(level, state);
        } else if (!psActive && state.isActive()) {
            // Invasion ended on its own (dawn / external clear): a FAIL -- apply the luck malus to
            // participants who didn't reach the goal BEFORE the kill data is wiped, then drop the bars.
            applyInvasionMalus(level, state, false);
            state.end();
            for (ServerPlayer p : level.players()) {
                InvasionBossBars.hide(p);
            }
        } else if (state.isActive()) {
            // Ongoing: re-check the goal (a player leaving can tip an at-goal group over), then refresh bars.
            if (trySkip(level, state)) {
                return;
            }
            syncBars(level, state);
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
        if (!trySkip(level, state)) {
            syncBars(level, state); // reflect the new count immediately
        }
    }

    /**
     * Drop the bar for a player who changes dimension: the per-level poll only reaches players in the
     * invasion's level, so without this the bar would linger until they return.
     */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            InvasionBossBars.hide(player);
            if (player.level() instanceof ServerLevel level) {
                armEntryGrace(level);   // just entered a new dimension -> breathing room
            }
        }
    }

    /** Arm the entry grace for a player's dimension on login too (e.g. logging back into the Nether). */
    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level() instanceof ServerLevel level) {
            armEntryGrace(level);
        }
    }

    /** Drop and forget a disconnecting player's bar so nothing stale is broadcast to them on relog. */
    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            InvasionBossBars.hide(player);
            LAST_DIM.remove(player.getUUID());
        }
    }

    /** Forget all grace timers and dimension snapshots when the server stops, so nothing bleeds into
     *  the next world loaded in the same JVM (single-player world switch). */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ENTRY_GRACE_UNTIL.clear();
        LAST_DIM.clear();
    }

    /** Start (or extend) the entry-grace window for this dimension, from now. No-op when disabled. */
    private static void armEntryGrace(ServerLevel level) {
        final int seconds = OSConfig.DIMENSION_ENTRY_GRACE_SECONDS.get();
        if (seconds <= 0) {
            return;
        }
        ENTRY_GRACE_UNTIL.put(level.dimension(), level.getGameTime() + seconds * 20L);
    }

    /** Whether this dimension is still inside its entry-grace window. */
    private static boolean withinEntryGrace(ServerLevel level) {
        final Long until = ENTRY_GRACE_UNTIL.get(level.dimension());
        return until != null && level.getGameTime() < until;
    }

    /** This invasion's kill goal, re-read LIVE from config (editing first/later updates the running
     *  invasion's bar); only WHETHER it was the world's first invasion is fixed when it began. */
    private static int goalFor(InvasionState state) {
        return state.firstInvasion()
                ? OSConfig.FIRST_INVASION_KILLS.get() : OSConfig.LATER_INVASION_KILLS.get();
    }

    /** Show/refresh each in-level player's bar (or hide them all when the boss bar is disabled). */
    private static void syncBars(ServerLevel level, InvasionState state) {
        final boolean show = OSConfig.SHOW_BOSS_BAR.get();
        final boolean perPlayer = OSConfig.PER_PLAYER.get();
        final int target = goalFor(state);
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
     * If the goal is reached, the invasion is PASSED: reward participants, skip it (clear it, optionally
     * remove its mobs), drop the bars and announce it. Returns whether the invasion was skipped.
     */
    private static boolean trySkip(ServerLevel level, InvasionState state) {
        if (!state.goalReached(level, goalFor(state), OSConfig.PER_PLAYER.get())) {
            return false;
        }
        // Passed -> reward participants (luck modifier toward 0) BEFORE the kill data is wiped.
        applyInvasionMalus(level, state, true);
        PureSufferingProbe.endInvasion(level, OSConfig.CLEAR_INVASION_MOBS.get());
        state.end();
        final Component endMessage = Component.translatable("optionalsuffering.message.invasionEnded")
                .withStyle(ChatFormatting.GREEN);
        for (ServerPlayer p : level.players()) {
            InvasionBossBars.hide(p);
            p.sendSystemMessage(endMessage);
            level.playSound(null, p.getX(), p.getY(), p.getZ(),
                    OSSounds.INVASION_VICTORY.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        return true;
    }

    /**
     * Apply the per-player invasion chance malus at an invasion's end. Each participant who reached the
     * goal recovers +10% (toward 0); each who didn't takes -10% (down to the configured floor). In pooled
     * mode the whole group is judged by {@code invasionPassed}. Offline participants are skipped. No-op
     * unless the feature is enabled and the Lucky stack is installed.
     */
    private static void applyInvasionMalus(ServerLevel level, InvasionState state, boolean invasionPassed) {
        if (!OSConfig.INVASION_LUCK_MALUS_ENABLED.get() || !LuckCompat.present()) {
            return;
        }
        final boolean perPlayer = OSConfig.PER_PLAYER.get();
        final int goal = goalFor(state);
        final int floor = OSConfig.LUCK_MALUS_FLOOR.get();
        for (ServerPlayer p : level.players()) {
            if (!state.isParticipant(p.getUUID())) {
                continue;
            }
            boolean passed = perPlayer ? (state.killsOf(p.getUUID()) >= goal) : invasionPassed;
            LuckBridge.adjustModifier(p, passed ? 10 : -10, floor);
        }
    }

    /** Whether the Ender Dragon has ever been beaten in this world (checked on the End level). */
    private static boolean dragonBeaten(ServerLevel end) {
        EndDragonFight fight = end.getDragonFight();
        return fight != null && fight.hasPreviouslyKilledDragon();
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
