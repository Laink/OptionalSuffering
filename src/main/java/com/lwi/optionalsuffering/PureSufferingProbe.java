package com.lwi.optionalsuffering;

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
 * All interaction with PureSuffering, done by reflection so the mod compiles against vanilla/Forge
 * only and degrades to "do nothing" when PureSuffering is absent or its internals change.
 *
 * <p>Signatures verified against PureSuffering 1.20.1-1.6.0.5R and 1.6.8.5R-LTS1:
 * <ul>
 *   <li>{@code InvasionLevelData.get(ServerLevel)} (static) -> InvasionLevelData</li>
 *   <li>{@code InvasionLevelData#getInvasionManager()} -> InvasionManager</li>
 *   <li>{@code InvasionManager#getActiveSession(ServerLevel)} -> InvasionSession for the current
 *       time-of-day slot (null if none)</li>
 *   <li>{@code InvasionManager.sessions} (private {@code InvasionSession[]}) -> all day/night slots,
 *       read so a slot flip at dawn/dusk does not look like the invasion ended</li>
 *   <li>{@code InvasionSession#clear(ServerLevel)} -> ends the session</li>
 *   <li>{@code InvasionSession.invasions} (private list) -> non-empty while the session is running</li>
 *   <li>{@code InvasionSession#hasMob(Mob)} -> whether this session spawned that mob; PureSuffering's
 *       own canonical invasion-mob test (used by it for conversions, XP, relocation). Drives the
 *       scoped clear sweep so we never delete unrelated/ambient hostiles.</li>
 * </ul>
 */
public final class PureSufferingProbe {
    private static final Method GET;
    private static final Method GET_MANAGER;
    private static final Method GET_ACTIVE_SESSION;
    private static final Field SESSIONS_FIELD;
    private static final Method SESSION_CLEAR;
    private static final Field INVASIONS_FIELD;
    private static final Method SESSION_HAS_MOB;
    private static final boolean AVAILABLE;

    /** Radius (blocks) for the fall-back clear sweep used only when {@code hasMob} is unavailable. */
    private static final double FALLBACK_RADIUS = 128.0D;

    static {
        Method get = null, getManager = null, getActive = null, clear = null, hasMob = null;
        Field sessionsField = null, invasionsField = null;
        boolean ok = false;
        try {
            Class<?> levelData = Class.forName("dev.theagameplayer.puresuffering.world.level.saveddata.InvasionLevelData");
            Class<?> manager = Class.forName("dev.theagameplayer.puresuffering.world.level.InvasionManager");
            Class<?> session = Class.forName("dev.theagameplayer.puresuffering.invasion.InvasionSession");
            get = levelData.getMethod("get", ServerLevel.class);
            getManager = levelData.getMethod("getInvasionManager");
            getActive = manager.getMethod("getActiveSession", ServerLevel.class);
            clear = session.getMethod("clear", ServerLevel.class);
            ok = true;
            // Optional: the manager's per-slot session array. PureSuffering keeps separate DAY and
            // NIGHT slots and getActiveSession() only returns the one matching the current time of
            // day, so a long invasion looks "ended" at every dawn/dusk crossing. Reading the whole
            // array lets us treat "active in either slot" as active.
            try {
                sessionsField = manager.getDeclaredField("sessions");
                sessionsField.setAccessible(true);
            } catch (Throwable ignored) {
                // Field renamed in another version: fall back to the single active slot.
            }
            // Optional: the session's private invasion list, used to tell a running session from one
            // that has been cleared/emptied but still lingers non-null while it "stops".
            try {
                invasionsField = session.getDeclaredField("invasions");
                invasionsField.setAccessible(true);
            } catch (Throwable ignored) {
                // Field renamed in another version: fall back to "object exists means active".
            }
            // Optional: PureSuffering's own invasion-mob test. Used to scope the clear-on-skip sweep
            // to mobs this session actually spawned (returns boolean in both shipped versions).
            try {
                hasMob = session.getMethod("hasMob", Mob.class);
            } catch (Throwable ignored) {
                // Method renamed/missing: the clear sweep falls back to a bounded radius (see below).
            }
        } catch (Throwable t) {
            OptionalSuffering.LOGGER.info(
                    "PureSuffering not detected (or its API changed); Optional Suffering stays idle. [{}]",
                    t.toString());
        }
        GET = get;
        GET_MANAGER = getManager;
        GET_ACTIVE_SESSION = getActive;
        SESSIONS_FIELD = sessionsField;
        SESSION_CLEAR = clear;
        INVASIONS_FIELD = invasionsField;
        SESSION_HAS_MOB = hasMob;
        AVAILABLE = ok;
    }

    /** Whether PureSuffering was detected at load (its core classes resolved). */
    public static boolean isAvailable() {
        return AVAILABLE;
    }

    /** The {@code InvasionManager} for this level, or {@code null} (also null if PS absent). */
    private static Object manager(ServerLevel level) {
        if (!AVAILABLE) {
            return null;
        }
        try {
            Object data = GET.invoke(null, level);
            if (data == null) {
                return null;
            }
            return GET_MANAGER.invoke(data);
        } catch (Throwable t) {
            return null;
        }
    }

    /** The active {@code InvasionSession} for the current time-of-day slot, or {@code null}. */
    private static Object activeSession(ServerLevel level) {
        Object manager = manager(level);
        if (manager == null) {
            return null;
        }
        try {
            return GET_ACTIVE_SESSION.invoke(manager, level);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Every running {@code InvasionSession} across all day/night slots (never null). Falls back to the
     * single active slot when the {@code sessions} array can't be read. A session counts as running
     * only when its invasion list is non-empty, so a slot that has been cleared/emptied is excluded.
     */
    private static List<Object> activeSessions(ServerLevel level) {
        List<Object> result = new ArrayList<>(2);
        Object manager = manager(level);
        if (manager == null) {
            return result;
        }
        if (SESSIONS_FIELD != null) {
            try {
                Object array = SESSIONS_FIELD.get(manager);
                if (array instanceof Object[] sessions) {
                    for (Object session : sessions) {
                        if (session != null && sessionRunning(session)) {
                            result.add(session);
                        }
                    }
                    return result;
                }
            } catch (Throwable ignored) {
                // Fall through to the single-slot path below.
            }
        }
        Object active = activeSession(level);
        if (active != null && sessionRunning(active)) {
            result.add(active);
        }
        return result;
    }

    /** Whether a session is actually running (its invasion list is non-empty), best-effort. */
    private static boolean sessionRunning(Object session) {
        if (INVASIONS_FIELD == null) {
            return true; // Can't introspect: a non-null session is assumed active.
        }
        try {
            return INVASIONS_FIELD.get(session) instanceof List<?> list && !list.isEmpty();
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Whether a PureSuffering invasion is currently running in this level, in EITHER the day or the
     * night slot. Using both slots means a natural dawn/dusk crossing (or {@code /time set}) mid-
     * invasion does not momentarily read the empty slot and look like the invasion ended.
     */
    public static boolean isInvasionActive(ServerLevel level) {
        return !activeSessions(level).isEmpty();
    }

    /**
     * End the active invasion (clears every running PureSuffering session slot) and, if requested,
     * remove the mobs it spawned. Safe to call when no invasion is active or PureSuffering is absent.
     */
    public static void endInvasion(ServerLevel level, boolean clearMobs) {
        List<Object> sessions = activeSessions(level);

        // Decide which mobs to remove BEFORE clearing the sessions: clear() empties each session's
        // invasion list, after which hasMob() would report nothing as belonging to the invasion.
        // Scope the removal to the invasion's own mobs -- PureSuffering tags each mob it spawns and
        // exposes InvasionSession#hasMob(Mob) (the same test it uses internally for conversions/XP),
        // so we only ever discard invasion-spawned hostiles, never a player's grinder, an ambient
        // cave spawn, a boss, or another mod's mobs. The kill tally keeps its own broader "any
        // hostile" rule (see InvasionEnemies); only this sweep is invasion-scoped.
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
        for (Object session : sessions) {
            try {
                SESSION_CLEAR.invoke(session, level);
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
    private static boolean spawnedByAny(List<Object> sessions, Mob mob) {
        for (Object session : sessions) {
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

    private PureSufferingProbe() {}
}
