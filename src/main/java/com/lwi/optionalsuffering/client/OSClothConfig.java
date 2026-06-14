package com.lwi.optionalsuffering.client;

import com.lwi.optionalsuffering.OSConfig;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Builds the in-game config screen with Cloth Config (used when Cloth Config is installed; see
 * {@link ClientSetup}). Only loaded when Cloth Config is present, so the mod has no hard dependency.
 */
public final class OSClothConfig {
    public static Screen build(Screen parent) {
        // Gameplay values are a COMMON config (loaded at game start) and the HUD toggle is CLIENT, so both
        // are always editable here, from the title screen or in a world. Save both specs on close.
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("optionalsuffering.config.title"))
                .setSavingRunnable(() -> {
                    OSConfig.COMMON_SPEC.save();
                    OSConfig.CLIENT_SPEC.save();
                });
        ConfigEntryBuilder e = builder.entryBuilder();
        ConfigCategory category = builder.getOrCreateCategory(label("category.gameplay"));

        category.addEntry(e.startIntField(label("killsToSkip"), OSConfig.KILLS_TO_SKIP.get())
                .setDefaultValue(30).setMin(1).setMax(100000)
                .setSaveConsumer(OSConfig.KILLS_TO_SKIP::set).build());
        category.addEntry(e.startBooleanToggle(label("perPlayer"), OSConfig.PER_PLAYER.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.PER_PLAYER::set).build());
        category.addEntry(e.startBooleanToggle(label("clearInvasionMobs"), OSConfig.CLEAR_INVASION_MOBS.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.CLEAR_INVASION_MOBS::set).build());
        category.addEntry(e.startBooleanToggle(label("showHud"), OSConfig.SHOW_HUD.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.SHOW_HUD::set).build());

        return builder.build();
    }

    private static Component label(String key) {
        return Component.translatable("optionalsuffering.config." + key);
    }

    private OSClothConfig() {}
}
