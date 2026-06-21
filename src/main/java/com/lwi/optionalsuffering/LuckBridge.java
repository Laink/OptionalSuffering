package com.lwi.optionalsuffering;

import com.lwi.luckystats.api.LuckyStatsApi;
import com.lwi.luckytweaks.api.LuckyTweaksApi;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * All Lucky Tweaks / Lucky Stats API calls for the invasion luck-malus, isolated here so they are
 * class-loaded only when the Lucky stack is present (always reached through {@link LuckCompat#present()}).
 *
 * <p>The invasion malus is one contribution in the shared {@link LuckCompat#SUB_KEY} sub-compound
 * (key {@link LuckCompat#SRC_INVASION}): a failed invasion pushes it negative (down to a floor), a
 * passed one back toward 0. It is applied as negative luck to the player's lucky-block breaks via
 * Lucky Tweaks' break listener (the same hook Lucky XP uses; fires only for real lucky blocks). The
 * combined "Luck modifier" the player sees is the SUM of this and every other source's contribution
 * (e.g. Lucky Tools' gear luck) -- computed by the display, not here.
 */
public final class LuckBridge {
    private static boolean hooked;

    private LuckBridge() {}

    /** Register the lucky-block-break listener that applies the invasion malus to the drop roll. */
    public static void registerBreakHook() {
        if (hooked) {
            return;
        }
        hooked = true;
        LuckyTweaksApi.registerBreakListener((player, blockId, pos, capturedLuck) -> applyInvasionMalus(player));
    }

    private static void applyInvasionMalus(ServerPlayer player) {
        if (!OSConfig.INVASION_LUCK_MALUS_ENABLED.get()) {
            return;
        }
        int malus = LuckyStatsApi.getStats(player).getCompound(LuckCompat.SUB_KEY).getInt(LuckCompat.SRC_INVASION);
        if (malus < 0) {
            LuckyTweaksApi.addChance(malus); // negative percentile points -> worse odds, this break only
        }
    }

    /** Adjust the invasion contribution: a positive delta is capped at 0, a negative one floored at {@code floor}. */
    public static void adjustModifier(ServerPlayer player, int delta, int floor) {
        CompoundTag stats = LuckyStatsApi.getStats(player);
        CompoundTag mods = stats.getCompound(LuckCompat.SUB_KEY);
        int next = mods.getInt(LuckCompat.SRC_INVASION) + delta;
        next = delta > 0 ? Math.min(0, next) : Math.max(floor, next);
        mods.putInt(LuckCompat.SRC_INVASION, next);
        stats.put(LuckCompat.SUB_KEY, mods); // re-store (getCompound returns a fresh tag when absent)
    }
}
