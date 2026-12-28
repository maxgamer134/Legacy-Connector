package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart;
import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** 1.12.2 mods tell a hit box of the dragon by its class and go on to the dragon through {@code parent}. */
class DragonParts1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void aHitBoxOfTheGamesDragonIsAPartOfIt() throws ReflectiveOperationException {
        var dragon = EntityType.ENDER_DRAGON.create(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.entity.EntitySpawnReason.LOAD);
        var old = (EntityDragon) EntityBridge1122.wrap(dragon);
        var body = (MultiPartEntityPart) EntityBridge1122.wrap(dragon.getSubEntities()[2]);
        assertSame(old, body.parent);
        assertSame(old.dragonPartBody, body);
        assertEquals("body", body.partName);
        assertEquals(8, old.getParts().length);
    }
}
