package com.lwi.optionalsuffering.client;

import com.lwi.luckystats.api.LuckyStatsClientApi;
import com.lwi.luckystats.client.ScreenSections;
import com.lwi.luckystats.client.hud.HudStat;
import com.lwi.optionalsuffering.LuckCompat;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Registers the combined "Luck modifier" stat with Lucky Stats: a pinnable HUD line and a stats-screen
 * row, always shown (0 by default). The value is the SUM of every source's contribution in the shared
 * {@link LuckCompat#SUB_KEY} sub-compound (the invasion malus + Lucky Tools' live gear luck + ...), so
 * it is the player's whole personal luck modifier at a glance. Only referenced from inside a
 * {@link LuckCompat#present()} guard, so it never class-loads without Lucky Stats.
 */
public final class LuckStatDisplay {
    private LuckStatDisplay() {}

    public static void register() {
        LuckyStatsClientApi.registerHudStat("optionalsuffering_luckmodifier", "Luck modifier",
                data -> "Luck modifier: " + HudStat.signed(HudStat.sumChildInts(data.getCompound(LuckCompat.SUB_KEY))));
        LuckyStatsClientApi.registerScreenSection("Luck", data -> {
            CompoundTag mods = data.getCompound(LuckCompat.SUB_KEY);
            return List.of(
                    new ScreenSections.Row("Modifier", HudStat.signed(HudStat.sumChildInts(mods))),
                    new ScreenSections.Row("Invasion luck malus", HudStat.signed(mods.getInt(LuckCompat.SRC_INVASION))));
        });
    }
}
