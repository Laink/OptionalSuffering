package com.lwi.optionalsuffering.client;

import com.lwi.optionalsuffering.OSConfig;
import com.lwi.optionalsuffering.OptionalSuffering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Registers and draws the live "enemies slain: X / Y" counter near the top of the screen during an
 * invasion. Hidden when no invasion is active, when {@code showHud} is off, when the HUD is hidden
 * (F1), or while a screen is open.
 */
@Mod.EventBusSubscriber(modid = OptionalSuffering.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class InvasionHudOverlay {
    private static final IGuiOverlay COUNTER = InvasionHudOverlay::render;

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("invasion_counter", COUNTER);
    }

    private static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        if (!ClientInvasionState.isActive() || !OSConfig.SHOW_HUD.get()) {
            return;
        }
        Minecraft mc = gui.getMinecraft();
        if (mc.options.hideGui || mc.screen != null) {
            return;
        }
        Component text = Component.translatable(
                "optionalsuffering.hud.counter", ClientInvasionState.kills(), ClientInvasionState.target());
        graphics.drawCenteredString(mc.font, text, width / 2, 8, 0xFFFF55);
    }

    private InvasionHudOverlay() {}
}
