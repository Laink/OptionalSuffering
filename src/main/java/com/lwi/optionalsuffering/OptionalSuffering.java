package com.lwi.optionalsuffering;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Optional Suffering — a small companion mod for PureSuffering.
 *
 * <p>While a PureSuffering invasion is active, players can end it early by killing a configurable
 * number of enemies (default 40) instead of hiding until dawn. A live on-screen counter encourages
 * them to fight; when the goal is reached the invasion is cleared and (optionally) its mobs removed.
 *
 * <p>Everything PureSuffering-related goes through {@link PureSufferingProbe} by reflection, so the
 * mod compiles against vanilla/Forge only and simply stays idle when PureSuffering is not installed.
 */
@Mod(OptionalSuffering.MODID)
public final class OptionalSuffering {
    /** Mod id. Must match {@code mod_id} in gradle.properties. */
    public static final String MODID = "optionalsuffering";
    public static final Logger LOGGER = LogUtils.getLogger();

    public OptionalSuffering() {
        // Gameplay rules are a COMMON config (one global file, editable any time and applied to every
        // world); the logic only reads them server-side, so a dedicated server stays in control. The HUD
        // toggle is purely CLIENT. See OSConfig.
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, OSConfig.COMMON_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, OSConfig.CLIENT_SPEC);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::commonSetup);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(Network::register);
        LOGGER.info("Optional Suffering loaded.");
    }
}
