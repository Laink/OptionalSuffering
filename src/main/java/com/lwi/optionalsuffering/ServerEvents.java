package com.lwi.optionalsuffering;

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
 *       starts or ends, keeps every player's HUD in sync, and re-checks the skip goal.</li>
 *   <li>{@link #onLivingDeath} tallies qualifying kills and, when the goal is met, skips the
 *       invasion (clears it and optionally removes its enemies).</li>
 *   <li>{@link #onChangedDimension} hides the HUD for a player who leaves the invasion dimension.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID)
public final class ServerEvents {
    /** How often (in ticks) to poll PureSuffering and re-sync HUDs. 10 ticks = twice per second. */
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
            // Invasion just started: arm the counter and show the HUD (no chat message).
            state.begin(level);
            for (ServerPlayer p : level.players()) {
                Network.sendHud(p, true, 0, target);
            }
        } else if (!psActive && state.isActive()) {
            // Invasion ended on its own (dawn / external clear): hide the counter.
            // Note: isInvasionActive() reports active while EITHER day/night slot is running, so a
            // mere slot flip at dawn/dusk does not reach this branch and never wipes kills.
            state.end();
            for (ServerPlayer p : level.players()) {
                Network.sendHud(p, false, 0, target);
            }
        } else if (state.isActive()) {
            // Ongoing: re-check the goal here too (a kill is no longer the only trigger -- a player
            // leaving or disconnecting can be what tips an at-goal group over), then keep each
            // player's counter fresh.
            if (trySkip(level, state, target)) {
                return;
            }
            for (ServerPlayer p : level.players()) {
                Network.sendHud(p, true, state.killsOf(p.getUUID()), target);
            }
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
        trySkip(level, state, OSConfig.KILLS_TO_SKIP.get());
    }

    /**
     * Hide the HUD for a player who changes dimension: the per-level poll only reaches players in the
     * invasion's level, so without this the overlay would freeze on its last state until they return.
     */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // The next poll in the destination level (if an invasion is active there) re-shows it.
            Network.sendHud(player, false, 0, OSConfig.KILLS_TO_SKIP.get());
        }
    }

    /**
     * If the goal is reached, skip the invasion (clear it, optionally remove its mobs), hide the HUD
     * and announce it. Returns whether the invasion was skipped.
     */
    private static boolean trySkip(ServerLevel level, InvasionState state, int target) {
        if (!state.goalReached(level, target, OSConfig.PER_PLAYER.get())) {
            return false;
        }
        PureSufferingProbe.endInvasion(level, OSConfig.CLEAR_INVASION_MOBS.get());
        state.end();
        final Component endMessage = Component.translatable("optionalsuffering.message.invasionEnded");
        for (ServerPlayer p : level.players()) {
            Network.sendHud(p, false, 0, target);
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
