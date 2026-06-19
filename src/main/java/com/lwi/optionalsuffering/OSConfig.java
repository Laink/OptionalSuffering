package com.lwi.optionalsuffering;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Configuration for Optional Suffering. Everything lives in {@code config/optionalsuffering-common.toml}
 * (a {@link net.minecraftforge.fml.config.ModConfig.Type#COMMON COMMON} config: one global file, loaded
 * at game start, applied to every world). The gameplay logic only reads it on the logical server, so on
 * a dedicated server the server's own file is what counts. There is no client config — the live counter
 * is a server-driven boss bar, so nothing needs to be configured per-client.
 */
public final class OSConfig {
    /** Gameplay + display values (COMMON: one global file, loaded at game start, applies to every world). */
    public static final ForgeConfigSpec COMMON_SPEC;

    /** Number of enemy kills required to end an invasion early. */
    public static final ForgeConfigSpec.IntValue KILLS_TO_SKIP;
    /** True: every online player must reach the goal individually. False: kills are pooled server-wide. */
    public static final ForgeConfigSpec.BooleanValue PER_PLAYER;
    /** True: also remove the invasion's hostile mobs when the invasion is skipped. */
    public static final ForgeConfigSpec.BooleanValue CLEAR_INVASION_MOBS;
    /** Show the live "enemies slain / goal" progress as a boss bar during invasions. */
    public static final ForgeConfigSpec.BooleanValue SHOW_BOSS_BAR;

    static {
        final ForgeConfigSpec.Builder common = new ForgeConfigSpec.Builder();
        common.push("gameplay");
        KILLS_TO_SKIP = common
                .comment("Number of enemies a player must kill during an invasion to end it early.")
                .defineInRange("killsToSkip", 30, 1, 100000);
        PER_PLAYER = common
                .comment(
                        "How the kill goal is counted:",
                        "  true  = per-player; every online player must reach the goal for the invasion to end.",
                        "  false = pooled; the invasion ends once all players together reach the goal.")
                .define("perPlayer", true);
        CLEAR_INVASION_MOBS = common
                .comment("When the invasion is skipped, also remove the hostile mobs that are still around.")
                .define("clearInvasionMobs", true);
        SHOW_BOSS_BAR = common
                .comment("Show the live \"enemies slain / goal\" progress as a boss bar during an invasion.")
                .define("showBossBar", true);
        common.pop();
        COMMON_SPEC = common.build();
    }

    private OSConfig() {}
}
