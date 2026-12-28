package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.npc.Npc;

/**
 * 1.13's marker interface {@code IAnimal}. A mod's classes implement this; {@code instanceof IAnimal} in mod code is rewritten to {@link #isAnimal}
 * (loader {@code Animal1132Pass}), because the game's animals cannot implement it.
 */
public interface Animal1132 {
    /** Whether 1.13 counted the object as an {@code IAnimal}: animals, water and ambient creatures, golems and villagers. */
    static boolean isAnimal(Object entity) {
        return entity instanceof Animal1132 || entity instanceof Animal || entity instanceof WaterAnimal || entity instanceof AmbientCreature
                || entity instanceof AbstractGolem || entity instanceof Npc && entity instanceof AgeableMob;
    }
}
