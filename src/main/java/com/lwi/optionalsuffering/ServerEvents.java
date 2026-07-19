package com.lwi.optionalsuffering;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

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
            // Only a REAL change of dimension arms the grace. prev == null just means "first time this
            // poll has seen this player" -- a login, or the first tick of a session. That is not an
            // arrival: you reappear exactly where you left off, nothing ambushes you. It used to arm
            // here (and in onLoggedIn), which in co-op meant a friend connecting at dusk cancelled the
            // invasion FOR THE WHOLE TEAM, over and over as people trickled in (user, 2026-07-19).
            if (prev != null && !prev.equals(level.dimension())) {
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

        final int kills = state.addKill(killer.getUUID());
        if (!trySkip(level, state)) {
            announceIfDone(level, state, killer, kills);
            syncBars(level, state); // reflect the new count immediately
        }
    }

    /**
     * Tell the whole level when a player has finished their own quota but the invasion is not over yet:
     * their bar has gone green and they have nothing left to do, which without a word reads like the mod
     * has stopped counting. Only in per-player mode, and only when the invasion is still running (if the
     * last player just finished, {@link #trySkip} has already announced the invasion's end instead).
     *
     * <p>Fires exactly once per player per invasion: the tally only passes through {@code == goal} on the
     * single kill that reaches it, so no "already announced" state is needed and further kills say nothing.
     */
    private static void announceIfDone(ServerLevel level, InvasionState state, ServerPlayer player, int kills) {
        if (!OSConfig.PER_PLAYER.get() || kills != goalFor(state) || !state.isParticipant(player.getUUID())) {
            return;
        }
        final Component message = Component.translatable(
                        "optionalsuffering.message.playerDone", player.getDisplayName())
                .withStyle(ChatFormatting.GREEN);
        for (ServerPlayer p : level.players()) {
            p.sendSystemMessage(message);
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

    // No entry grace on LOGIN, on purpose. It used to arm here as well, but the grace is per-DIMENSION,
    // not per-player: in co-op every connection cancelled the next invasion for the whole team, and a
    // group trickling in at dusk could wipe out several in a row. Logging in is not an arrival either --
    // you reappear where you left off. An invasion already running when you connect is unaffected
    // either way: the grace only ever suppresses an invasion that is STARTING.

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
        clearLingeringHostiles(level);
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
     * Sweep away the ordinary hostiles left standing around the players once an invasion is PASSED.
     *
     * <p>{@link PureSufferingProbe#endInvasion} only removes the mobs the invasion itself spawned, which
     * left the night's normal spawns behind: you beat the invasion and still could not sleep. This clears
     * those too, within {@link OSConfig#CLEAR_ALL_HOSTILES_RADIUS} blocks of each player.
     *
     * <p>Candidates are the usual hostiles plus a few mods' oddly-categorised ones (see
     * {@link #isSweepCandidate}). Anything the player or another mod has a claim on is spared: named,
     * leashed, tamed, player-ridden, and anything tagged {@code forge:bosses}. Passed invasions only -- a
     * failed invasion ends at dawn and clears nothing, and the sweep is a reward, not a rule.
     */
    private static void clearLingeringHostiles(ServerLevel level) {
        final int radius = OSConfig.CLEAR_ALL_HOSTILES_RADIUS.get();
        if (radius <= 0 || level.players().isEmpty()) {
            return;
        }
        final Set<Mob> doomed = new HashSet<>();
        final Set<Mob> spared = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            final AABB box = player.getBoundingBox().inflate(radius);
            for (Mob mob : level.getEntities(EntityTypeTest.<Entity, Mob>forClass(Mob.class),
                    mob -> box.intersects(mob.getBoundingBox()) && isSweepCandidate(mob))) {
                (isSweepable(mob) ? doomed : spared).add(mob);
            }
        }
        for (Mob mob : doomed) {
            mob.discard();
        }
        // Report what was left standing as well as what was taken: "some mobs are still around" is the only
        // way this feature can fail, and without the spared count there is no way to tell a sweep that missed
        // them from mobs that simply respawned afterwards.
        if (!doomed.isEmpty() || !spared.isEmpty()) {
            OptionalSuffering.LOGGER.info(
                    "Invasion passed: swept {} lingering hostile(s) within {} blocks, spared {} ({}).",
                    doomed.size(), radius, spared.size(), spared.isEmpty() ? "none" : describe(spared));
        }
    }

    /** Short "type xN" list of the mobs the sweep chose to leave alone, for the log line above. */
    private static String describe(Set<Mob> mobs) {
        final Map<String, Integer> counts = new HashMap<>();
        for (Mob mob : mobs) {
            counts.merge(mob.getType().toShortString(), 1, Integer::sum);
        }
        final StringBuilder sb = new StringBuilder();
        counts.forEach((type, n) -> sb.append(sb.isEmpty() ? "" : ", ").append(type).append(" x").append(n));
        return sb.toString();
    }

    /**
     * Mods whose mobs the sweep treats as hostile even when vanilla's test does not. Born in Chaos is an
     * MCreator mod that registers several of its monsters under the {@code CREATURE}/{@code MISC} spawn
     * category instead of {@code MONSTER}, and they do not implement {@code Enemy} either, so
     * {@link InvasionEnemies#isEnemy} misses them. In practice these are the riderless Felsteed mounts (and
     * a few others) left standing after an invasion -- exactly the "there are still Born in Chaos mobs"
     * report. Every mob of a listed namespace is a sweep CANDIDATE; the ownership guards below still spare a
     * named / tamed / leashed / player-ridden one, so this never eats a pet or a summon you kept.
     */
    private static final Set<String> EXTRA_HOSTILE_NAMESPACES = Set.of("born_in_chaos_v1");

    /** Whether the sweep considers this mob a hostile at all (before the ownership guards in {@link #isSweepable}). */
    private static boolean isSweepCandidate(Mob mob) {
        return InvasionEnemies.isEnemy(mob)
                || EXTRA_HOSTILE_NAMESPACES.contains(EntityType.getKey(mob.getType()).getNamespace());
    }

    /**
     * Whether this hostile the post-invasion sweep may remove.
     *
     * <p>What is spared is what someone has a claim on: a mob that was given a name, put on a lead, tamed,
     * or is carrying/carried by a player, plus anything tagged {@code forge:bosses}.
     *
     * <p>Persistence is deliberately NOT a reason to spare a mob, though it looks like one. A mob turns
     * persistent merely by picking an item up (and this pack hands mobs equipment), so the flag says almost
     * nothing about whether anyone cares about it -- while meaning it will NEVER despawn on its own. Sparing
     * persistent mobs kept exactly the hostiles that stand around forever and stop you sleeping, which is the
     * whole point of this sweep. Being mounted is not a reason either: that is what a skeleton on a spider is.
     */
    private static boolean isSweepable(Mob mob) {
        return isSweepCandidate(mob)
                && !mob.getType().is(Tags.EntityTypes.BOSSES)
                && !mob.hasCustomName()
                && !mob.isLeashed()
                && !(mob instanceof TamableAnimal tame && tame.isTame())
                && !ridesOrCarriesPlayer(mob);
    }

    /** A hostile a player is riding, or that is riding a player: someone is mid-something, leave it alone. */
    private static boolean ridesOrCarriesPlayer(Mob mob) {
        if (mob.getVehicle() instanceof Player) {
            return true;
        }
        for (Entity passenger : mob.getPassengers()) {
            if (passenger instanceof Player) {
                return true;
            }
        }
        return false;
    }

    /**
     * Apply the per-player invasion chance malus at an invasion's end. Each participant who reached the
     * goal recovers +10% (toward 0); each who didn't takes -10% (down to the configured floor). In pooled
     * mode the whole group is judged by {@code invasionPassed}. Offline participants are skipped. No-op
     * unless the feature is enabled and the Lucky stack is installed.
     *
     * <p>Scans the whole SERVER's player list, not {@code level.players()}: judgement follows the
     * participant into whatever dimension they are in now, in both directions — hopping into the Nether
     * five seconds before dawn neither dodges the malus nor forfeits an earned reward.
     */
    private static void applyInvasionMalus(ServerLevel level, InvasionState state, boolean invasionPassed) {
        if (!OSConfig.INVASION_LUCK_MALUS_ENABLED.get() || !LuckCompat.present()) {
            return;
        }
        final boolean perPlayer = OSConfig.PER_PLAYER.get();
        final int goal = goalFor(state);
        final int floor = OSConfig.LUCK_MALUS_FLOOR.get();
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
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
