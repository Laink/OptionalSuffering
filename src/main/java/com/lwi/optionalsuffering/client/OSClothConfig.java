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
 * Everything is a COMMON config, so it is editable from the title screen or in a world.
 */
public final class OSClothConfig {
    public static Screen build(Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("optionalsuffering.config.title"))
                .setSavingRunnable(OSConfig.COMMON_SPEC::save);
        ConfigEntryBuilder e = builder.entryBuilder();
        ConfigCategory category = builder.getOrCreateCategory(label("category.gameplay"));

        category.addEntry(e.startIntField(label("firstInvasionKills"), OSConfig.FIRST_INVASION_KILLS.get())
                .setDefaultValue(20).setMin(1).setMax(100000)
                .setSaveConsumer(OSConfig.FIRST_INVASION_KILLS::set).build());
        category.addEntry(e.startIntField(label("laterInvasionKills"), OSConfig.LATER_INVASION_KILLS.get())
                .setDefaultValue(30).setMin(1).setMax(100000)
                .setSaveConsumer(OSConfig.LATER_INVASION_KILLS::set).build());
        category.addEntry(e.startBooleanToggle(label("perPlayer"), OSConfig.PER_PLAYER.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.PER_PLAYER::set).build());
        category.addEntry(e.startBooleanToggle(label("clearInvasionMobs"), OSConfig.CLEAR_INVASION_MOBS.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.CLEAR_INVASION_MOBS::set).build());
        category.addEntry(e.startBooleanToggle(label("showBossBar"), OSConfig.SHOW_BOSS_BAR.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.SHOW_BOSS_BAR::set).build());
        category.addEntry(e.startBooleanToggle(label("noEndInvasionBeforeDragon"), OSConfig.NO_END_INVASION_BEFORE_DRAGON.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.NO_END_INVASION_BEFORE_DRAGON::set).build());
        category.addEntry(e.startIntField(label("dimensionEntryGraceSeconds"), OSConfig.DIMENSION_ENTRY_GRACE_SECONDS.get())
                .setDefaultValue(25).setMin(0).setMax(300)
                .setSaveConsumer(OSConfig.DIMENSION_ENTRY_GRACE_SECONDS::set).build());
        category.addEntry(e.startBooleanToggle(label("invasionLuckMalusEnabled"), OSConfig.INVASION_LUCK_MALUS_ENABLED.get())
                .setDefaultValue(true).setSaveConsumer(OSConfig.INVASION_LUCK_MALUS_ENABLED::set).build());
        category.addEntry(e.startIntField(label("luckMalusFloor"), OSConfig.LUCK_MALUS_FLOOR.get())
                .setDefaultValue(-30).setMin(-100).setMax(0)
                .setSaveConsumer(OSConfig.LUCK_MALUS_FLOOR::set).build());

        return builder.build();
    }

    private static Component label(String key) {
        return Component.translatable("optionalsuffering.config." + key);
    }

    private OSClothConfig() {}
}
