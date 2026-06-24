package com.lwi.optionalsuffering;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Keeps the overworld time-of-day MONOTONIC so that forcing the time can never rewind it.
 *
 * <p>PureSuffering derives the day count, the day/night session and the invasion tier straight from
 * {@code getDayTime()} (see {@code PSTickEvents}/{@code InvasionManager}). So any content that forces
 * the time backwards — a lucky block that runs {@code /time set night}, or the Poseidon boss (which the
 * Yakurum mod makes set the time to night) — resets the day counter to 0 AND regresses invasions to
 * "start of game" difficulty.
 *
 * <p>The fix is one rule: <b>the world time never goes backwards</b>. When a backwards jump is detected
 * the time is redressed FORWARD to the next occurrence of the requested time-of-day. Consequences:
 * <ul>
 *   <li>the day counter is preserved (it only ever increases);</li>
 *   <li>PureSuffering keeps its natural rhythm and the correct difficulty — each half-day is processed
 *       once, in order, with the real {@code days = dayTime/24000} (never 0);</li>
 *   <li>the visual effect is kept: "set night" while it's day jumps forward to <i>this</i> night, so
 *       night still falls. A forced night that happens to coincide with an invasion night still triggers
 *       it — by design (bad luck). Day invasions are not this guard's concern (see PureSuffering config).</li>
 * </ul>
 *
 * <p>Runs at {@link EventPriority#HIGHEST} on the END phase so the time is redressed BEFORE PureSuffering's
 * own level-tick handler reads it in the same tick — no transient regressed invasion. Only the overworld
 * is guarded: its day-time is the canonical clock shared by the other dimensions. Idle unless
 * PureSuffering is present (this mod stays a no-op without it) and {@code keepTimeMonotonic} is on.
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID)
public final class TimeGuard {
    private static final long DAY_LENGTH = 24000L;
    private static final long HALF_DAY = 12000L; // PureSuffering's day/night boundary

    /** Last accepted overworld day-time. {@code -1} = not initialized yet (first tick / after reboot). */
    private static long lastDayTime = -1L;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide()
                || !(event.level instanceof ServerLevel level)) {
            return;
        }
        // The overworld carries the canonical day-time that every dimension reads.
        if (level.dimension() != Level.OVERWORLD) {
            return;
        }
        if (!OSConfig.KEEP_TIME_MONOTONIC.get() || !PureSufferingProbe.isAvailable()) {
            return;
        }

        long cur = level.getDayTime();
        long last = lastDayTime;
        if (last < 0L) {
            // First observation after load: adopt the saved time as the reference (it was kept correct
            // before the last save, so it is already the right day).
            lastDayTime = cur;
            return;
        }

        if (cur < last) {
            // Backwards jump = a forced time change. Redress FORWARD to the next occurrence of the
            // requested time-of-day, never rewinding the clock.
            long todTarget = Math.floorMod(cur, DAY_LENGTH);
            long todNow = Math.floorMod(last, DAY_LENGTH);
            boolean targetNight = todTarget >= HALF_DAY;
            boolean nowNight = todNow >= HALF_DAY;
            long corrected;
            if (targetNight == nowNight) {
                // Same phase already (e.g. "set night" while it is already night): just undo the rewind.
                corrected = last;
            } else {
                corrected = last - todNow + todTarget;
                if (corrected <= last) {
                    corrected += DAY_LENGTH; // ensure we move strictly forward
                }
            }
            level.setDayTime(corrected);
            cur = corrected;
        }

        lastDayTime = cur;
    }

    /**
     * Reset the monotonic clock at the start of every world. {@code lastDayTime} is static (shared for
     * the whole JVM), so without this it would carry the previous single-player world's day-time into
     * the next one: a freshly created world would be seen as a "rewind" and fast-forwarded to roughly
     * that day. Resetting to {@code -1} makes the first tick of each world adopt that world's own time.
     */
    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        lastDayTime = -1L;
    }

    private TimeGuard() {}
}
