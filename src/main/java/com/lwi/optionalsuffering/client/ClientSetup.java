package com.lwi.optionalsuffering.client;

import com.lwi.optionalsuffering.LuckCompat;
import com.lwi.optionalsuffering.OptionalSuffering;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Client-only setup. Registers the in-game configuration screen (the "Config" button in the Mods
 * list). Uses Cloth Config when it is installed, otherwise a built-in fallback screen.
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ConfigScreenHandler.ConfigScreenFactory factory;
            if (ModList.get().isLoaded("cloth_config")) {
                // OSClothConfig is only referenced (and thus loaded) on this branch, so the mod has
                // no hard dependency on Cloth Config.
                factory = new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> OSClothConfig.build(parent));
            } else {
                factory = new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new OSConfigScreen(parent));
            }
            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> factory);

            // Register the "Luck modifier" stat with Lucky Stats only when the Lucky stack is present
            // (LuckStatDisplay is referenced -- thus class-loaded -- solely inside this guard).
            if (LuckCompat.present()) {
                LuckStatDisplay.register();
            }
        });
    }

    private ClientSetup() {}
}
