package com.lwi.optionalsuffering.client;

import com.lwi.optionalsuffering.OSConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.Predicate;

/**
 * Built-in fallback config screen (used when Cloth Config is not installed; see {@link ClientSetup}).
 * Edits the same COMMON config values as {@link OSClothConfig}.
 */
public final class OSConfigScreen extends Screen {
    private static final int H = 20;
    private static final int BOX_W = 60;

    private final Screen parent;

    private boolean perPlayer;
    private boolean clearInvasionMobs;
    private boolean showBossBar;
    private boolean noEndInvasion;
    private boolean luckMalusEnabled;
    private EditBox firstKillsBox;
    private EditBox laterKillsBox;
    private EditBox luckFloorBox;

    public OSConfigScreen(Screen parent) {
        super(Component.translatable("optionalsuffering.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        perPlayer = OSConfig.PER_PLAYER.get();
        clearInvasionMobs = OSConfig.CLEAR_INVASION_MOBS.get();
        showBossBar = OSConfig.SHOW_BOSS_BAR.get();
        noEndInvasion = OSConfig.NO_END_INVASION_BEFORE_DRAGON.get();
        luckMalusEnabled = OSConfig.INVASION_LUCK_MALUS_ENABLED.get();

        final int w = 220;
        final int x = this.width / 2 - w / 2;
        final int boxX = x + w - BOX_W;

        firstKillsBox = digitBox(boxX, 30, "firstInvasionKills", OSConfig.FIRST_INVASION_KILLS.get(), false);
        laterKillsBox = digitBox(boxX, 54, "laterInvasionKills", OSConfig.LATER_INVASION_KILLS.get(), false);
        luckFloorBox = digitBox(boxX, 78, "luckMalusFloor", OSConfig.LUCK_MALUS_FLOOR.get(), true);

        addRenderableWidget(CycleButton.onOffBuilder(perPlayer).create(x, 102, w, H,
                Component.translatable("optionalsuffering.config.perPlayer"), (b, v) -> perPlayer = v));
        addRenderableWidget(CycleButton.onOffBuilder(clearInvasionMobs).create(x, 126, w, H,
                Component.translatable("optionalsuffering.config.clearInvasionMobs"), (b, v) -> clearInvasionMobs = v));
        addRenderableWidget(CycleButton.onOffBuilder(showBossBar).create(x, 150, w, H,
                Component.translatable("optionalsuffering.config.showBossBar"), (b, v) -> showBossBar = v));
        addRenderableWidget(CycleButton.onOffBuilder(noEndInvasion).create(x, 174, w, H,
                Component.translatable("optionalsuffering.config.noEndInvasionBeforeDragon"), (b, v) -> noEndInvasion = v));
        addRenderableWidget(CycleButton.onOffBuilder(luckMalusEnabled).create(x, 198, w, H,
                Component.translatable("optionalsuffering.config.invasionLuckMalusEnabled"), (b, v) -> luckMalusEnabled = v));

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onDone())
                .bounds(this.width / 2 - 100, 224, 200, H).build());
    }

    private EditBox digitBox(int x, int y, String key, int value, boolean allowNegative) {
        EditBox box = new EditBox(this.font, x, y, BOX_W, H, Component.translatable("optionalsuffering.config." + key));
        box.setValue(Integer.toString(value));
        Predicate<String> filter = allowNegative ? s -> s.matches("-?\\d*") : s -> s.matches("\\d*");
        box.setFilter(filter);
        addRenderableWidget(box);
        return box;
    }

    private int parse(EditBox box, int fallback, int min, int max) {
        int v = fallback;
        try {
            v = Integer.parseInt(box.getValue());
        } catch (NumberFormatException ignored) {
            // keep the previous value
        }
        return Math.max(min, Math.min(max, v));
    }

    private void onDone() {
        OSConfig.FIRST_INVASION_KILLS.set(parse(firstKillsBox, OSConfig.FIRST_INVASION_KILLS.get(), 1, 100000));
        OSConfig.LATER_INVASION_KILLS.set(parse(laterKillsBox, OSConfig.LATER_INVASION_KILLS.get(), 1, 100000));
        OSConfig.LUCK_MALUS_FLOOR.set(parse(luckFloorBox, OSConfig.LUCK_MALUS_FLOOR.get(), -100, 0));
        OSConfig.PER_PLAYER.set(perPlayer);
        OSConfig.CLEAR_INVASION_MOBS.set(clearInvasionMobs);
        OSConfig.SHOW_BOSS_BAR.set(showBossBar);
        OSConfig.NO_END_INVASION_BEFORE_DRAGON.set(noEndInvasion);
        OSConfig.INVASION_LUCK_MALUS_ENABLED.set(luckMalusEnabled);
        OSConfig.COMMON_SPEC.save();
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
        g.drawCenteredString(this.font, this.title, this.width / 2, 14, 0xFFFFFF);
        int labelX = this.width / 2 - 110;
        g.drawString(this.font, Component.translatable("optionalsuffering.config.firstInvasionKills"), labelX, 36, 0xA0A0A0);
        g.drawString(this.font, Component.translatable("optionalsuffering.config.laterInvasionKills"), labelX, 60, 0xA0A0A0);
        g.drawString(this.font, Component.translatable("optionalsuffering.config.luckMalusFloor"), labelX, 84, 0xA0A0A0);
    }
}
