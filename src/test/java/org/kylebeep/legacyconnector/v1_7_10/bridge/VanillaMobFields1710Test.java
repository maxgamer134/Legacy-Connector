package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Fields of the game's own mobs that stayed at their first value for a 1.7.10 mod. */
class VanillaMobFields1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    private static <T extends net.minecraft.world.entity.Entity> T made(EntityType<T> type) throws ReflectiveOperationException {
        return type.create(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.entity.EntitySpawnReason.LOAD);
    }

    @Test
    void aSlimesSquashAndTheDragonsDeathAreTheGames() throws ReflectiveOperationException {
        var slime = made(EntityType.SLIME);
        slime.squish = 0.75F;
        assertEquals(0.75F, EntitySlime.mcc$get$squishFactor((EntitySlime) VanillaMobViews.create(slime)));
        var dragon = made(EntityType.ENDER_DRAGON);
        dragon.dragonDeathTime = 150;
        var old = (EntityDragon) VanillaMobViews.create(dragon);
        assertEquals(150, EntityDragon.mcc$get$deathTicks(old));
        EntityDragon.mcc$set$deathTicks(old, 199);
        assertEquals(199, dragon.dragonDeathTime);
    }

    @Test
    void theDragonsHitBoxesAreTheGames() throws ReflectiveOperationException {
        var dragon = made(EntityType.ENDER_DRAGON);
        var old = (EntityDragon) VanillaMobViews.create(dragon);
        var parts = dragon.getSubEntities();
        assertEquals(7, old.getParts().length);
        assertSame(old.dragonPartHead, old.mcc$part(parts[0]));
        assertEquals("neck", old.mcc$part(parts[1]).field_146032_b);
        assertSame(old.dragonPartWing2, old.mcc$part(parts[7]));
        parts[2].setPos(3.0, 70.0, 5.0);
        assertEquals(70.0, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(old.dragonPartBody));
        assertSame(old, old.dragonPartBody.entityDragonObj);
    }

    @Test
    void mobs1710HadNoClassOfGetTheirKind() throws ReflectiveOperationException {
        var enemy = legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob.class;
        var phantom = VanillaMobViews.create(made(EntityType.PHANTOM));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.entity.EntityFlying.class, phantom);
        assertInstanceOf(enemy, phantom);
        var hoglin = VanillaMobViews.create(made(EntityType.HOGLIN));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal.class, hoglin);
        assertInstanceOf(enemy, hoglin);
        assertInstanceOf(enemy, VanillaMobViews.create(made(EntityType.SHULKER)));
        var cod = VanillaMobViews.create(made(EntityType.COD));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWaterMob.class, cod);
        assertFalse(enemy.isInstance(cod));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable.class, VanillaMobViews.create(made(EntityType.WANDERING_TRADER)));
        var parrot = made(EntityType.PARROT);
        parrot.setTame(true, false);
        var tamed = assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityTameable.class, VanillaMobViews.create(parrot));
        assertTrue(tamed.isTamed());
        var goat = VanillaMobViews.create(made(EntityType.GOAT));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal.class, goat);
        assertFalse(enemy.isInstance(goat));
    }
}
