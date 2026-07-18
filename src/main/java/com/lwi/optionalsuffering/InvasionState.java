package com.lwi.optionalsuffering;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Per-{@link ServerLevel} state for an in-progress invasion: whether one is active, how many
 * qualifying kills each player has scored since it started, and the set of players who were present
 * when it began (the "participants"). Stored as level SavedData so progress survives a mid-invasion
 * server restart and a day/night slot flip.
 */
public final class InvasionState extends SavedData {
    private static final String NAME = "optionalsuffering_invasion";

    private boolean active;
    private final Map<UUID, Integer> kills = new HashMap<>();
    /**
     * Players present in this level at {@link #begin()}. In per-player mode only these must reach the
     * goal, so an AFK player still counts but someone who connects mid-invasion does not block it.
     */
    private final Set<UUID> participants = new HashSet<>();
    /** Whether this was the world's FIRST invasion (fixed at begin; the kill count is read live from config). */
    private boolean firstInvasion;
    /** Lifetime count of invasions begun in this world (authoritative on the OVERWORLD instance). */
    private int invasionsBegun;

    public static InvasionState get(ServerLevel level) {
        // 1.20.1 signature: computeIfAbsent(loader, factory, name).
        return level.getDataStorage().computeIfAbsent(InvasionState::load, InvasionState::new, NAME);
    }

    public boolean isActive() {
        return active;
    }

    /**
     * Mark the invasion as started and reset all per-player counters, capturing the players present
     * now as the participant set. No-op (does not wipe kills) if an invasion is already active, so a
     * day/night slot flip that re-reports "active" never clears accumulated progress.
     */
    public void begin(ServerLevel level, boolean wasFirst) {
        if (active) {
            return;
        }
        active = true;
        firstInvasion = wasFirst;
        kills.clear();
        participants.clear();
        for (ServerPlayer p : level.players()) {
            // A spectator (dead-in-hardcore, or an admin watching) cannot fight: enrolling them as a
            // participant would make a per-player invasion unskippable.
            if (!p.isSpectator()) {
                participants.add(p.getUUID());
            }
        }
        setDirty();
    }

    /** Mark the invasion as over and reset all per-player counters and participants. */
    public void end() {
        active = false;
        kills.clear();
        participants.clear();
        setDirty();
    }

    /** Whether this was the world's first invasion (set when it began). */
    public boolean firstInvasion() {
        return firstInvasion;
    }

    /** Lifetime invasions begun in this world (read/incremented on the overworld instance). */
    public int invasionsBegun() {
        return invasionsBegun;
    }

    /** Increment the lifetime invasion count (call on the overworld instance, once per new invasion). */
    public void bumpInvasions() {
        invasionsBegun++;
        setDirty();
    }

    /** Reset the lifetime invasion count so the next invasion counts as the world's first (admin/testing). */
    public void resetInvasionCount() {
        invasionsBegun = 0;
        setDirty();
    }

    /** Whether the given player was present when this invasion began. */
    public boolean isParticipant(UUID player) {
        return participants.contains(player);
    }

    /** Record one qualifying kill for a player; returns their new total. */
    public int addKill(UUID player) {
        int n = kills.getOrDefault(player, 0) + 1;
        kills.put(player, n);
        setDirty();
        return n;
    }

    public int killsOf(UUID player) {
        return kills.getOrDefault(player, 0);
    }

    /** Sum of every player's qualifying kills (the pooled-mode progress shown on the boss bar). */
    public int totalKills() {
        int total = 0;
        for (int v : kills.values()) {
            total += v;
        }
        return total;
    }

    /**
     * Whether the configured goal is satisfied.
     *
     * @param level     the level, used to enumerate online players in per-player mode
     * @param goal      the kill target
     * @param perPlayer per-player (every participant must reach the goal) vs pooled (sum reaches it)
     */
    public boolean goalReached(ServerLevel level, int goal, boolean perPlayer) {
        if (perPlayer) {
            // Only players present when the invasion began ("participants") must individually reach
            // the goal. Late joiners (online now but not in the set) are excluded so they can't block
            // the skip; a participant who has since logged out is also skipped (can't be required to
            // fight while offline), and so is one who has become a SPECTATOR mid-invasion (dead in
            // hardcore: still online, but can never kill again — requiring them would make the
            // invasion unskippable while a rage-quit would unblock it). With no fighting participants
            // online, the goal is not (yet) reached.
            boolean anyOnline = false;
            for (ServerPlayer p : level.players()) {
                if (!participants.contains(p.getUUID()) || p.isSpectator()) {
                    continue;
                }
                anyOnline = true;
                if (killsOf(p.getUUID()) < goal) {
                    return false;
                }
            }
            return anyOnline;
        }
        // Pooled: the sum of all players' kills must reach the goal.
        return totalKills() >= goal;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("active", active);
        tag.putBoolean("firstInvasion", firstInvasion);
        tag.putInt("invasionsBegun", invasionsBegun);
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Integer> e : kills.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("id", e.getKey());
            entry.putInt("n", e.getValue());
            list.add(entry);
        }
        tag.put("kills", list);
        ListTag participantList = new ListTag();
        for (UUID id : participants) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("id", id);
            participantList.add(entry);
        }
        tag.put("participants", participantList);
        return tag;
    }

    public static InvasionState load(CompoundTag tag) {
        InvasionState data = new InvasionState();
        data.active = tag.getBoolean("active");
        data.firstInvasion = tag.getBoolean("firstInvasion");
        data.invasionsBegun = tag.getInt("invasionsBegun");
        ListTag list = tag.getList("kills", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            data.kills.put(entry.getUUID("id"), entry.getInt("n"));
        }
        ListTag participantList = tag.getList("participants", Tag.TAG_COMPOUND);
        for (int i = 0; i < participantList.size(); i++) {
            data.participants.add(participantList.getCompound(i).getUUID("id"));
        }
        return data;
    }
}
