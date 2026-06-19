package com.lwi.optionalsuffering;

import net.minecraftforge.fml.ModList;

/**
 * Whether the Lucky stack (Lucky Tweaks + Lucky Stats) is present, plus the shared keys for the
 * combined "luck modifier" stat.
 *
 * <p>The combined modifier is the SUM of every source's contribution stored in a shared sub-compound
 * ({@link #SUB_KEY}) of the Lucky Stats per-player compound: Optional Suffering writes the invasion
 * malus under {@link #SRC_INVASION}, Lucky Tools writes its live gear (ring) luck under "gear", etc.
 * The display sums the whole sub-compound, so it always reflects every source at once.
 *
 * <p>This class has NO reference to the Lucky mods, so it always loads. Every actual Lucky API call
 * lives in {@link LuckBridge} (server) and {@code client.LuckStatDisplay} (client), reached only via
 * {@code if (LuckCompat.present())} guards, so Optional Suffering still loads + runs without them.
 */
public final class LuckCompat {
    /** Sub-compound (in the Lucky Stats per-player compound) holding each source's luck contribution. */
    public static final String SUB_KEY = "luck_modifiers";
    /** This mod's contribution key inside {@link #SUB_KEY} (the invasion malus, &le; 0). */
    public static final String SRC_INVASION = "invasion";

    private static Boolean present;

    private LuckCompat() {}

    public static boolean present() {
        if (present == null) {
            present = ModList.get().isLoaded("luckytweaks") && ModList.get().isLoaded("luckystats");
        }
        return present;
    }
}
