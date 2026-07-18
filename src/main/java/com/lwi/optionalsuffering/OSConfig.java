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

    /** True: every online player must reach the goal individually. False: kills are pooled server-wide. */
    public static final ForgeConfigSpec.BooleanValue PER_PLAYER;
    /** True: also remove the invasion's hostile mobs when the invasion is skipped. */
    public static final ForgeConfigSpec.BooleanValue CLEAR_INVASION_MOBS;
    /** Radius around each player swept of ordinary hostiles once an invasion is passed (0 = off). */
    public static final ForgeConfigSpec.IntValue CLEAR_ALL_HOSTILES_RADIUS;
    /** Show the live "enemies slain / goal" progress as a boss bar during invasions. */
    public static final ForgeConfigSpec.BooleanValue SHOW_BOSS_BAR;
    /** Block invasions in the End until the Ender Dragon has been beaten in this world. */
    public static final ForgeConfigSpec.BooleanValue NO_END_INVASION_BEFORE_DRAGON;
    /** Seconds of grace after entering/logging into a dimension during which an invasion can't hit you. */
    public static final ForgeConfigSpec.IntValue DIMENSION_ENTRY_GRACE_SECONDS;
    /** Kills required to skip the WORLD'S FIRST invasion. */
    public static final ForgeConfigSpec.IntValue FIRST_INVASION_KILLS;
    /** Kills required to skip every invasion after the first. */
    public static final ForgeConfigSpec.IntValue LATER_INVASION_KILLS;
    /** Enable the per-player luck malus from failed invasions (needs Lucky Tweaks + Lucky Stats). */
    public static final ForgeConfigSpec.BooleanValue INVASION_LUCK_MALUS_ENABLED;
    /** Lowest the luck modifier can reach from failed invasions (a negative floor). */
    public static final ForgeConfigSpec.IntValue LUCK_MALUS_FLOOR;

    /** Keep the world day-time monotonic so forced time changes can't rewind it (protects the day
     *  counter and PureSuffering's invasion rhythm). See {@link TimeGuard}. */
    public static final ForgeConfigSpec.BooleanValue KEEP_TIME_MONOTONIC;

    static {
        final ForgeConfigSpec.Builder common = new ForgeConfigSpec.Builder();
        common.push("gameplay");
        PER_PLAYER = common
                .comment(
                        "How the kill goal is counted:",
                        "  true  = per-player; every online player must reach the goal for the invasion to end.",
                        "  false = pooled; the invasion ends once all players together reach the goal.")
                .define("perPlayer", true);
        CLEAR_INVASION_MOBS = common
                .comment("When the invasion is skipped, also remove the hostile mobs that are still around.")
                .define("clearInvasionMobs", true);
        CLEAR_ALL_HOSTILES_RADIUS = common
                .comment(
                        "Once an invasion is PASSED, also sweep away ordinary hostiles (the ones the invasion did",
                        "not spawn: the night's normal mobs) within this many blocks of each player, so the night",
                        "you just earned is actually quiet enough to sleep through. Named, leashed, boss and",
                        "otherwise persistent mobs are never touched, so this cannot eat a pet, a boss fight or a",
                        "spawn-egg mob. Set to 0 to only clear the invasion's own mobs.",
                        "The default of 128 is the useful maximum: hostiles spawn within 128 blocks of a player and",
                        "an ordinary one despawns on its own past that, so this already removes everything that",
                        "exists around you and could walk back to you. Raising it further finds almost nothing.")
                .defineInRange("clearAllHostilesRadius", 128, 0, 256);
        SHOW_BOSS_BAR = common
                .comment("Show the live \"enemies slain / goal\" progress as a boss bar during an invasion.")
                .define("showBossBar", true);
        NO_END_INVASION_BEFORE_DRAGON = common
                .comment("If true, invasions are blocked in the End until the Ender Dragon has been beaten in this world.")
                .define("noEndInvasionBeforeDragon", true);
        DIMENSION_ENTRY_GRACE_SECONDS = common
                .comment(
                        "Grace period (in seconds) after a player enters or logs into a dimension during which an",
                        "invasion cannot start on them: any invasion PureSuffering raises in that dimension while",
                        "the timer runs is suppressed (its mobs cleared) instead of tracked, so you are not",
                        "ambushed the instant you portal in. The first invasion PureSuffering raises AFTER the",
                        "timer expires proceeds normally. Set to 0 to disable.")
                .defineInRange("dimensionEntryGraceSeconds", 25, 0, 300);
        FIRST_INVASION_KILLS = common
                .comment("Kills required to skip the WORLD'S FIRST invasion.")
                .defineInRange("firstInvasionKills", 20, 1, 100000);
        LATER_INVASION_KILLS = common
                .comment("Kills required to skip every invasion after the first.")
                .defineInRange("laterInvasionKills", 30, 1, 100000);
        INVASION_LUCK_MALUS_ENABLED = common
                .comment(
                        "If true, failing an invasion (it ends at dawn before you reach the goal) lowers your",
                        "chance by 10%; passing one raises it back by 10% toward 0. Applied as a negative chance",
                        "contribution to your lucky-block drops. Requires Lucky Tweaks + Lucky Stats installed.")
                .define("invasionLuckMalusEnabled", true);
        LUCK_MALUS_FLOOR = common
                .comment("Lowest the chance malus can reach from failed invasions (a negative floor, in %).")
                .defineInRange("luckMalusFloor", -30, -100, 0);
        KEEP_TIME_MONOTONIC = common
                .comment(
                        "Keep PureSuffering invasions on a steady rhythm when something forces the time of day",
                        "(a lucky block that 'sets night', the Poseidon boss, etc.). When ON, the world time can",
                        "never jump BACKWARDS: a forced change becomes a jump FORWARD to the next occurrence of",
                        "that time of day, so the day counter is never reset and invasions keep their natural",
                        "cadence and difficulty. A forced night that happens to land on an invasion night still",
                        "triggers it (by design -- bad luck). Does nothing without PureSuffering. Default ON.")
                .define("keepTimeMonotonic", true);
        common.pop();
        COMMON_SPEC = common.build();
    }

    private OSConfig() {}
}
