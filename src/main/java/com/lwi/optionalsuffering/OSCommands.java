package com.lwi.optionalsuffering;

import com.mojang.brigadier.Command;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Admin/testing commands (op only, permission level 2).
 * {@code /optionalsuffering resetinvasions} resets the world's lifetime invasion count so the next
 * invasion counts as the world's FIRST again (uses {@code firstInvasionKills}).
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID)
public final class OSCommands {
    private OSCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("optionalsuffering")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("resetinvasions").executes(ctx -> {
                    ServerLevel overworld = ctx.getSource().getServer().overworld();
                    InvasionState.get(overworld).resetInvasionCount();
                    ctx.getSource().sendSuccess(
                            () -> Component.literal("Optional Suffering: world invasion count reset; the next invasion counts as the first."),
                            true);
                    return Command.SINGLE_SUCCESS;
                })));
    }
}
