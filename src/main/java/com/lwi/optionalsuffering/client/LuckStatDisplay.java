package com.lwi.optionalsuffering.client;

import com.lwi.luckystats.api.LuckyStatsClientApi;
import com.lwi.luckystats.client.ScreenSections;
import com.lwi.luckystats.client.hud.HudStat;
import com.lwi.optionalsuffering.LuckCompat;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Registers Optional Suffering's luck DETAIL on the Lucky Stats screen (the "Luck" section: the total
 * chance + this mod's own invasion-malus contribution). The combined "Chance" HUD line itself now lives
 * in Lucky Tweaks (it owns the luck system); Optional Suffering only contributes its malus into the
 * shared {@link LuckCompat#SUB_KEY} sub-compound. Only referenced from inside a
 * {@link LuckCompat#present()} guard, so it never class-loads without Lucky Stats.
 */
public final class LuckStatDisplay {
    private LuckStatDisplay() {}

    public static void register() {
        LuckyStatsClientApi.registerScreenSection("Luck", data -> {
            CompoundTag mods = data.getCompound(LuckCompat.SUB_KEY);
            int total = Math.max(-100, Math.min(100, HudStat.sumChildInts(mods)));
            return List.of(
                    new ScreenSections.Row("Total chance", HudStat.signed(total) + "%"),
                    new ScreenSections.Row("Invasion malus", HudStat.signed(mods.getInt(LuckCompat.SRC_INVASION)) + "%"));
        });
    }
}
