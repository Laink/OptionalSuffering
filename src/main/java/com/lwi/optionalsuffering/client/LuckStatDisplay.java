package com.lwi.optionalsuffering.client;

import com.lwi.luckystats.api.LuckyStatsClientApi;
import com.lwi.luckystats.client.ScreenSections;
import com.lwi.luckystats.client.hud.HudStat;
import com.lwi.optionalsuffering.LuckCompat;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Optional Suffering's ONE contribution to the Lucky Stats "Luck" section: its invasion-malus row. The
 * section itself (header + total chance) is owned by Lucky Tweaks, which owns the luck system; Lucky Stats
 * merges same-titled sections, so this row lands under the same "Luck" header. Optional Suffering only
 * feeds its malus into the shared {@link LuckCompat#SUB_KEY} sub-compound. Only referenced from inside a
 * {@link LuckCompat#present()} guard, so it never class-loads without Lucky Stats.
 */
public final class LuckStatDisplay {
    private LuckStatDisplay() {}

    public static void register() {
        // Title/label are lang KEYS, resolved by Lucky Stats at render; the shared "Luck" section key
        // lives in luckystats' lang so every contributor merges under one localized header.
        LuckyStatsClientApi.registerScreenSection("luckystats.section.luck", data -> {
            int malus = data.getCompound(LuckCompat.SUB_KEY).getInt(LuckCompat.SRC_INVASION);
            if (malus == 0) {
                return null;    // no active invasion malus -> nothing for Optional Suffering to add
            }
            return List.of(new ScreenSections.Row("optionalsuffering.stat.invasion_malus", HudStat.signed(malus) + "%"));
        });
    }
}
