package com.lwi.optionalsuffering;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Configuration for Optional Suffering, split across two files:
 * <ul>
 *   <li>{@code config/optionalsuffering-common.toml} — the gameplay rules
 *       ({@link #KILLS_TO_SKIP}, {@link #PER_PLAYER}, {@link #CLEAR_INVASION_MOBS}). These are
 *       {@link net.minecraftforge.fml.config.ModConfig.Type#COMMON COMMON} so they load at game start,
 *       can be edited from any screen (title or in-world), and apply to every world at once. The
 *       gameplay logic only reads them on the logical server, so on a dedicated server the server's
 *       own file is what counts; a connecting client's local edits never reach it.</li>
 *   <li>{@code config/optionalsuffering-client.toml} — purely client-side display
 *       ({@link #SHOW_HUD}). Read on the client only.</li>
 * </ul>
 */
public final class OSConfig {
    /** Gameplay values (COMMON: one global file, loaded at game start, applies to every world). */
    public static final ForgeConfigSpec COMMON_SPEC;
    /** Purely client-side display values. */
    public static final ForgeConfigSpec CLIENT_SPEC;

    /** Number of enemy kills required to end an invasion early. */
    public static final ForgeConfigSpec.IntValue KILLS_TO_SKIP;
    /** True: every online player must reach the goal individually. False: kills are pooled server-wide. */
    public static final ForgeConfigSpec.BooleanValue PER_PLAYER;
    /** True: also remove the invasion's hostile mobs when the invasion is skipped. */
    public static final ForgeConfigSpec.BooleanValue CLEAR_INVASION_MOBS;
    /** Client-side: show the live kill-counter overlay during invasions. */
    public static final ForgeConfigSpec.BooleanValue SHOW_HUD;

    static {
        // ---- Common (gameplay) ----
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
        common.pop();
        COMMON_SPEC = common.build();

        // ---- Client (display) ----
        final ForgeConfigSpec.Builder client = new ForgeConfigSpec.Builder();
        client.push("client");
        SHOW_HUD = client
                .comment("Show the live \"kills / goal\" counter on screen during an invasion (client-side).")
                .define("showHud", true);
        client.pop();
        CLIENT_SPEC = client.build();
    }

    private OSConfig() {}
}
