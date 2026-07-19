package com.lwi.optionalsuffering;

import dev.theagameplayer.puresuffering.invasion.InvasionSession;
import dev.theagameplayer.puresuffering.world.level.InvasionManager;
import dev.theagameplayer.puresuffering.world.level.saveddata.InvasionLevelData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * The only class that touches PureSuffering types directly. Everything else goes through
 * {@link PureSufferingProbe}, which never names a PureSuffering class — so when the mod is absent,
 * THIS class is simply never loaded and Optional Suffering stays idle instead of crashing.
 *
 * <p><b>Why direct calls and not reflection.</b> The whole file used to be reflective
 * ({@code Class.forName} + {@code invoke}). In a 42 KB jar that is the textbook signature of a
 * dynamic class loader, and CurseForge's malware scanner sat on every upload for hours (2026-07-19).
 * PureSuffering's four entry points are public and stable, so they are now plain calls, compiled
 * against the mod as a {@code compileOnly} dependency — nothing is bundled.
 *
 * <p><b>What stays reflective, on purpose.</b> The two PRIVATE fields below, and {@code hasMob}: each
 * is optional, each has a documented fallback, and that is exactly the version-tolerance that lets a
 * PureSuffering update rename them without breaking us. An Access Transformer is not an option here —
 * ATs apply to Minecraft, not to another mod's jar.
 *
 * <p>Signatures verified against PureSuffering 1.20.1-1.6.0.5R and 1.6.8.5R-LTS1.
 */
final class PsBridge {
    /** {@code InvasionManager.sessions} (private): all day/night slots, so a slot flip at dawn/dusk
     *  does not look like the invasion ended. Null when renamed -> single-active-slot fallback. */
    private static final Field SESSIONS_FIELD;
    /** {@code InvasionSession.invasions} (private): non-empty while the session is really running.
     *  Null when renamed -> "a non-null session counts as running". */
    private static final Field INVASIONS_FIELD;
    /** {@code InvasionSession#hasMob(Mob)}: PureSuffering's own canonical invasion-mob test, so the
     *  clear sweep only ever removes mobs the invasion spawned. Null -> bounded-radius fallback. */
    private static final Method SESSION_HAS_MOB;

    /** Radius (blocks) for the fall-back clear sweep used only when {@code hasMob} is unavailable. */
    private static final double FALLBACK_RADIUS = 128.0D;

    static {
        Field sessions = null, invasions = null;
        Method hasMob = null;
        try {
            sessions = InvasionManager.class.getDeclaredField("sessions");
            sessions.setAccessible(true);
        } catch (Throwable ignored) {
            // Renamed in another version: fall back to the single active slot.
        }
        try {
            invasions = InvasionSession.class.getDeclaredField("invasions");
            invasions.setAccessible(true);
        } catch (Throwable ignored) {
            // Renamed in another version: fall back to "object exists means active".
        }
        try {
            hasMob = InvasionSession.class.getMethod("hasMob", Mob.class);
        } catch (Throwable ignored) {
            // Renamed/missing: the clear sweep falls back to a bounded radius.
        }
        SESSIONS_FIELD = sessions;
        INVASIONS_FIELD = invasions;
        SESSION_HAS_MOB = hasMob;
    }

    private PsBridge() {}

    /**
     * Touch the PureSuffering classes once, so {@link PureSufferingProbe} can find out whether they
     * really resolve before it commits to using this bridge. Throws (caught there) if they don't.
     */
    static boolean probe() {
        return InvasionLevelData.class != null && InvasionManager.class != null
                && InvasionSession.class != null;
    }

    /** The {@code InvasionManager} for this level, or null. */
    private static InvasionManager manager(ServerLevel level) {
        try {
            InvasionLevelData data = InvasionLevelData.get(level);
            return data == null ? null : data.getInvasionManager();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Every running session across all day/night slots (never null). Falls back to the single active
     * slot when the {@code sessions} array can't be read. A session counts as running only when its
     * invasion list is non-empty, so a slot that has been cleared/emptied is excluded.
     */
    private static List<InvasionSession> activeSessions(ServerLevel level) {
        List<InvasionSession> result = new ArrayList<>(2);
        InvasionManager manager = manager(level);
        if (manager == null) {
            return result;
        }
        if (SESSIONS_FIELD != null) {
            try {
                Object array = SESSIONS_FIELD.get(manager);
                if (array instanceof Object[] sessions) {
                    for (Object session : sessions) {
                        if (session instanceof InvasionSession s && sessionRunning(s)) {
                            result.add(s);
                        }
                    }
                    return result;
                }
            } catch (Throwable ignored) {
                // Fall through to the single-slot path below.
            }
        }
        try {
            InvasionSession active = manager.getActiveSession(level);
            if (active != null && sessionRunning(active)) {
                result.add(active);
            }
        } catch (Throwable ignored) {
            // Leave the list empty: "no invasion" is always the safe answer.
        }
        return result;
    }

    /** Whether a session is actually running (its invasion list is non-empty), best-effort. */
    private static boolean sessionRunning(InvasionSession session) {
        if (INVASIONS_FIELD == null) {
            return true; // Can't introspect: a non-null session is assumed active.
        }
        try {
            return INVASIONS_FIELD.get(session) instanceof List<?> list && !list.isEmpty();
        } catch (Throwable t) {
            return true;
        }
    }

    static boolean isInvasionActive(ServerLevel level) {
        return !activeSessions(level).isEmpty();
    }

    static void endInvasion(ServerLevel level, boolean clearMobs) {
        List<InvasionSession> sessions = activeSessions(level);

        // Decide which mobs to remove BEFORE clearing the sessions: clear() empties each session's
        // invasion list, after which hasMob() would report nothing as belonging to the invasion.
        // Scope the removal to the invasion's own mobs, so we never discard a player's grinder, an
        // ambient cave spawn, a boss, or another mod's mobs. The kill tally keeps its own broader
        // "any hostile" rule (see InvasionEnemies); only this sweep is invasion-scoped.
        List<? extends Mob> doomed = List.of();
        if (clearMobs) {
            if (SESSION_HAS_MOB != null) {
                // Sessions can be empty here (PureSuffering cleared itself between our 10-tick polls,
                // e.g. exact dawn) — then there is simply nothing invasion-tagged left to remove, and
                // the caller's clearLingeringHostiles does the guarded near-player sweep right after.
                // Falling through to the bounded sweep instead would discard bosses/named/tamed mobs,
                // which it spares nothing of.
                doomed = sessions.isEmpty()
                        ? List.of()
                        : level.getEntities(
                                EntityTypeTest.<Entity, Mob>forClass(Mob.class),
                                mob -> spawnedByAny(sessions, mob));
            } else {
                // Fallback only when hasMob is unavailable (PureSuffering API changed): bound the
                // sweep to hostiles near online players instead of the whole dimension, so it can't
                // nuke far-away loaded mob farms. Still narrower than a dimension-wide isEnemy sweep.
                doomed = boundedHostilesNearPlayers(level);
            }
        }

        // Now end the PureSuffering session(s).
        for (InvasionSession session : sessions) {
            try {
                session.clear(level);
            } catch (Throwable t) {
                OptionalSuffering.LOGGER.warn("Failed to clear the PureSuffering session: {}", t.toString());
            }
        }

        if (!clearMobs) {
            return;
        }
        for (Mob m : doomed) {
            m.discard();
        }
        OptionalSuffering.LOGGER.info("Invasion skipped: removed {} invasion mob(s).", doomed.size());
    }

    /** Whether any of the given sessions reports this mob as one of its spawned invasion mobs. */
    private static boolean spawnedByAny(List<InvasionSession> sessions, Mob mob) {
        for (InvasionSession session : sessions) {
            try {
                if (Boolean.TRUE.equals(SESSION_HAS_MOB.invoke(session, mob))) {
                    return true;
                }
            } catch (Throwable ignored) {
                // Treat a failing probe as "not ours" so we never over-delete.
            }
        }
        return false;
    }

    /**
     * Fallback sweep: hostile mobs within {@link #FALLBACK_RADIUS} of any online player. Used only
     * when PureSuffering's {@code hasMob} marker can't be reached, to avoid a dimension-wide wipe.
     */
    private static List<? extends Mob> boundedHostilesNearPlayers(ServerLevel level) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return List.of();
        }
        List<Mob> out = new ArrayList<>();
        for (ServerPlayer player : players) {
            AABB box = player.getBoundingBox().inflate(FALLBACK_RADIUS);
            for (Mob mob : level.getEntities(
                    EntityTypeTest.<Entity, Mob>forClass(Mob.class),
                    m -> InvasionEnemies.isEnemy(m) && box.intersects(m.getBoundingBox()))) {
                if (!out.contains(mob)) {
                    out.add(mob);
                }
            }
        }
        return out;
    }
}
