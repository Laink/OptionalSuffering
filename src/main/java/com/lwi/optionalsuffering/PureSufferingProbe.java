package com.lwi.optionalsuffering;

import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.fml.ModList;

/**
 * Optional Suffering's whole view of PureSuffering, and the only door to it.
 *
 * <p><b>This class deliberately never names a PureSuffering type.</b> All of that lives in
 * {@link PsBridge}, which is only ever touched once {@link #AVAILABLE} is true — so when
 * PureSuffering is absent, its classes are never resolved and the mod simply stays idle instead of
 * failing to load. Every method below is a no-op / "no invasion" in that state.
 *
 * <p>Until 1.1.6 this went through {@code Class.forName} + {@code Method.invoke}. That reads like a
 * dynamic class loader to an automated scanner, and CurseForge held every upload of this 42 KB jar
 * for hours (measured 2026-07-19). PureSuffering's four entry points are public, so they are plain
 * compiled calls now; only its two private fields and {@code hasMob} still use reflection, where the
 * graceful fallback is worth it. See {@link PsBridge}.
 */
public final class PureSufferingProbe {
    private static final boolean AVAILABLE = resolve();

    private PureSufferingProbe() {}

    private static boolean resolve() {
        try {
            if (!ModList.get().isLoaded("puresuffering")) {
                OptionalSuffering.LOGGER.info("PureSuffering not installed; Optional Suffering stays idle.");
                return false;
            }
            return PsBridge.probe();
        } catch (Throwable t) {
            // Includes NoClassDefFoundError if PureSuffering's classes moved: same outcome as absent.
            OptionalSuffering.LOGGER.info(
                    "PureSuffering detected but its API did not resolve; Optional Suffering stays idle. [{}]",
                    t.toString());
            return false;
        }
    }

    /** Whether PureSuffering was detected and its API resolved. */
    public static boolean isAvailable() {
        return AVAILABLE;
    }

    /**
     * Whether a PureSuffering invasion is currently running in this level, in EITHER the day or the
     * night slot. Using both slots means a natural dawn/dusk crossing (or {@code /time set}) mid-
     * invasion does not momentarily read the empty slot and look like the invasion ended.
     */
    public static boolean isInvasionActive(ServerLevel level) {
        return AVAILABLE && PsBridge.isInvasionActive(level);
    }

    /**
     * End the active invasion (clears every running PureSuffering session slot) and, if requested,
     * remove the mobs it spawned. Safe to call when no invasion is active or PureSuffering is absent.
     */
    public static void endInvasion(ServerLevel level, boolean clearMobs) {
        if (AVAILABLE) {
            PsBridge.endInvasion(level, clearMobs);
        }
    }
}
