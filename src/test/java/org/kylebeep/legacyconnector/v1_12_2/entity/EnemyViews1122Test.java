package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityFlying;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** 1.12.2 mods find what to fight by {@code IMob}: every enemy of the game is one, whatever it extends. */
class EnemyViews1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    private static Object view(EntityType<?> type) throws ReflectiveOperationException {
        return EntityBridge1122.wrap(type.create(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.entity.EntitySpawnReason.LOAD));
    }

    @Test
    void enemiesThatAreNoMonstersAreStillEnemies() throws ReflectiveOperationException {
        var phantom = view(EntityType.PHANTOM);
        assertInstanceOf(EntityFlying.class, phantom);
        assertInstanceOf(IMob.class, phantom);
        var hoglin = view(EntityType.HOGLIN);
        assertInstanceOf(EntityAnimal.class, hoglin);
        assertInstanceOf(IMob.class, hoglin);
        var goat = view(EntityType.GOAT);
        assertInstanceOf(EntityAnimal.class, goat);
        assertFalse(goat instanceof IMob);
    }
}
