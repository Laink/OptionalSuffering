package com.lwi.optionalsuffering;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Custom sound events. The invasion-victory fanfare reuses the vanilla ambient "cave4" sound
 * (mapped in assets/optionalsuffering/sounds.json to minecraft:ambient/cave/cave4), so no audio
 * file is bundled with the mod.
 */
public final class OSSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, OptionalSuffering.MODID);

    public static final RegistryObject<SoundEvent> INVASION_VICTORY = SOUNDS.register(
            "invasion_victory",
            () -> SoundEvent.createVariableRangeEvent(
                    new ResourceLocation(OptionalSuffering.MODID, "invasion_victory")));

    private OSSounds() {}
}
