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
 * number of enemies (default 30) instead of hiding until dawn. A live boss bar encourages them to
 * fight; when the goal is reached the invasion is cleared and (optionally) its mobs removed.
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
        // world); the logic only reads them server-side, so a dedicated server stays in control. There
        // is no client config -- the live counter is a server-driven boss bar. See OSConfig.
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, OSConfig.COMMON_SPEC);
        OSSounds.SOUNDS.register(FMLJavaModLoadingContext.get().getModEventBus());
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::commonSetup);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("Optional Suffering loaded.");
        // Wire the invasion luck-malus into the Lucky stack only when it is present. LuckBridge is
        // referenced -- and thus class-loaded -- solely inside this guard, so the mod still loads
        // without Lucky Tweaks / Lucky Stats installed.
        event.enqueueWork(() -> {
            if (LuckCompat.present()) {
                LuckBridge.registerBreakHook();
            }
        });
    }
}
