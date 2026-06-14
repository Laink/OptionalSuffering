package com.lwi.optionalsuffering;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;

/**
 * Decides what counts as an "invasion enemy" — for both the kill tally and the clear-on-skip sweep,
 * using one shared rule so the two can never disagree.
 *
 * <p>The rule is simply "any hostile mob", which works with every mod's hostiles automatically
 * (vanilla, Born in Chaos, Majrusz, ...). The mod only ever acts while a PureSuffering invasion is
 * active, so this stays scoped to invasions even though it isn't limited to PureSuffering's own mobs.
 */
public final class InvasionEnemies {
    /** Any hostile mob. MobCategory.MONSTER also catches modded mobs that don't implement Enemy. */
    public static boolean isEnemy(Entity entity) {
        return entity instanceof Enemy || entity.getType().getCategory() == MobCategory.MONSTER;
    }

    private InvasionEnemies() {}
}
