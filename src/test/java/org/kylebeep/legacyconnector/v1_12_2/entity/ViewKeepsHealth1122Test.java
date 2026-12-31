package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** An old mod that looks at one of the game's mobs gets a view of it, made by the old class's constructor: that must not heal the mob. */
class ViewKeepsHealth1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void lookingAtAHurtMobDoesNotHealIt() throws ReflectiveOperationException {
        Set<String> seen = new TreeSet<>();
        List<String> healed = new ArrayList<>();
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            String name = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
            net.minecraft.world.entity.Entity made;
            try {
                made = type.create(BlocksLevel.of(Map.of()).withWorldData());
            } catch (RuntimeException | LinkageError e) {
                continue; // a mob the empty test level cannot make; those that matter are named below
            }
            if (!(made instanceof LivingEntity mob)) continue;
            mob.setHealth(1.0F);
            EntityBridge1122.wrap(mob);
            seen.add(name);
            if (mob.getHealth() != 1.0F) healed.add(name + " " + mob.getHealth());
        }
        assertEquals(List.of(), healed);
        assertTrue(seen.containsAll(Set.of("wither", "ender_dragon", "slime", "horse", "zombie")), seen.toString());
    }
}
