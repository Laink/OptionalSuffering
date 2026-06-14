package com.lwi.optionalsuffering.client;

import com.lwi.optionalsuffering.OSConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Built-in fallback config screen (used when Cloth Config is not installed; see {@link ClientSetup}).
 * Edits the same values as the COMMON (gameplay) and CLIENT (HUD) config files.
 */
public final class OSConfigScreen extends Screen {
    private final Screen parent;

    private boolean perPlayer;
    private boolean clearInvasionMobs;
    private boolean showHud;
    private EditBox killsBox;

    public OSConfigScreen(Screen parent) {
        super(Component.translatable("optionalsuffering.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        perPlayer = OSConfig.PER_PLAYER.get();
        clearInvasionMobs = OSConfig.CLEAR_INVASION_MOBS.get();
        showHud = OSConfig.SHOW_HUD.get();

        final int w = 220;
        final int x = this.width / 2 - w / 2;
        final int h = 20;

        killsBox = new EditBox(this.font, x + w - 60, 40, 60, h, Component.translatable("optionalsuffering.config.killsToSkip"));
        killsBox.setValue(Integer.toString(OSConfig.KILLS_TO_SKIP.get()));
        killsBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        addRenderableWidget(killsBox);

        addRenderableWidget(CycleButton.onOffBuilder(perPlayer).create(x, 64, w, h,
                Component.translatable("optionalsuffering.config.perPlayer"), (b, v) -> perPlayer = v));
        addRenderableWidget(CycleButton.onOffBuilder(clearInvasionMobs).create(x, 88, w, h,
                Component.translatable("optionalsuffering.config.clearInvasionMobs"), (b, v) -> clearInvasionMobs = v));
        addRenderableWidget(CycleButton.onOffBuilder(showHud).create(x, 112, w, h,
                Component.translatable("optionalsuffering.config.showHud"), (b, v) -> showHud = v));

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onDone())
                .bounds(this.width / 2 - 100, 144, 200, h).build());
    }

    private void onDone() {
        int kills = OSConfig.KILLS_TO_SKIP.get();
        try {
            kills = Integer.parseInt(killsBox.getValue());
        } catch (NumberFormatException ignored) {
            // keep previous value
        }
        OSConfig.KILLS_TO_SKIP.set(Math.max(1, Math.min(100000, kills)));
        OSConfig.PER_PLAYER.set(perPlayer);
        OSConfig.CLEAR_INVASION_MOBS.set(clearInvasionMobs);
        OSConfig.SHOW_HUD.set(showHud);
        // Gameplay values live in the COMMON spec, the HUD toggle in the CLIENT spec; save both.
        OSConfig.COMMON_SPEC.save();
        OSConfig.CLIENT_SPEC.save();
        onClose();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, 18, 0xFFFFFF);
        g.drawString(this.font, Component.translatable("optionalsuffering.config.killsToSkip"),
                this.width / 2 - 110, 46, 0xA0A0A0);
    }
}
