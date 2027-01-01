package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.WitherSkull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** The plain wither skull a 1.7.10 mod makes is the game's of today. */
class PlainSkull1710Test {
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void world() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        world = World.mcc$wrap(level);
    }

    private EntityLivingBase pig() {
        return (EntityLivingBase) EntityBridge.wrap(EntityType.PIG.create(level));
    }

    /** Saved under the game's own name and read back. */
    private Entity again(Entity shot, String name) {
        var tag = new CompoundTag();
        assertTrue(shot.mcc$entity.saveAsPassenger(tag));
        assertEquals(name, tag.getString("id"));
        return EntityBridge.wrap(EntityType.create(tag, level).orElseThrow());
    }

    @Test
    void itFliesForItsShooter() {
        var pig = pig();
        var skull = new EntityWitherSkull(world, pig, 0.0D, 0.0D, 1.0D);
        assertSame(WitherSkull.class, skull.mcc$entity.getClass());
        assertSame(pig.mcc$entity, ((WitherSkull) skull.mcc$entity).getOwner());
        assertSame(pig, EntityFireball.mcc$get$shootingEntity(skull));
        assertEquals(0.1D, ((WitherSkull) skull.mcc$entity).accelerationPower, 1.0E-6D);
    }

    /** The blue one a mod asks for is the blue one of the game, in the world and after it was saved. */
    @Test
    void theBlueOne() {
        var skull = new EntityWitherSkull(world, 0.5D, 70.0D, 0.5D, 0.0D, 0.0D, 1.0D);
        assertFalse(((WitherSkull) skull.mcc$entity).isDangerous());
        skull.setInvulnerable(true);
        assertTrue(world.spawnEntityInWorld(skull));
        assertEquals(java.util.List.of(skull.mcc$entity), level.entities);
        assertTrue(((WitherSkull) skull.mcc$entity).isDangerous());
        assertTrue(skull.isInvulnerable());
        assertTrue(((EntityWitherSkull) again(skull, "minecraft:wither_skull")).isInvulnerable());
    }

    /** One a 1.7.10 mod saved by its old name. */
    @Test
    void itComesBackByItsOldName() {
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tag.setString("id", "WitherSkull");
        var skull = legacyconnector.v1_7_10.net.minecraft.entity.EntityList.createEntityFromNBT(tag, world);
        assertSame(WitherSkull.class, ((EntityWitherSkull) skull).mcc$entity.getClass());
    }
}
