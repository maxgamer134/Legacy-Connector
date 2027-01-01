package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import testmod1710.Vehicles1710;

/** The plain lit TNT a 1.7.10 mod makes is the game's of today, told and asked in 1.7.10's numbers. */
class PlainTnt1710Test {
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void world() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        world = World.mcc$wrap(level);
    }

    /** 1.7.10: y is the middle of the box, 0.49 above its bottom; it hops up at 0.2 and burns for 80 ticks. */
    @Test
    void itIsTodaysTntAtTheOldHeight() {
        var tnt = new EntityTNTPrimed(world, 10.5D, 64.5D, -3.5D, null);
        assertSame(PrimedTnt.class, tnt.mcc$entity.getClass());
        assertEquals(64.5D, Entity.mcc$get$posY(tnt), 1.0E-6D);
        assertEquals(64.5D, Entity.mcc$get$prevPosY(tnt), 1.0E-6D);
        assertEquals(64.01D, tnt.mcc$entity.getY(), 1.0E-6D);
        assertEquals(64.01D, tnt.mcc$entity.getBoundingBox().minY, 1.0E-6D);
        assertEquals(0.20000000298023224D, tnt.mcc$entity.getDeltaMovement().y);
        assertEquals(0.02D, tnt.mcc$entity.getDeltaMovement().horizontalDistance(), 1.0E-4D);
        assertEquals(80, ((PrimedTnt) tnt.mcc$entity).getFuse());
    }

    /** The igniter gets the credit for what the blast kills: the game asks its TNT for it, the mod its own object. */
    @Test
    void theIgniterAModNames() {
        var pig = (EntityLivingBase) EntityBridge.wrap(EntityType.PIG.create(level));
        var tnt = new EntityTNTPrimed(world, 0.5D, 64.5D, 0.5D, pig);
        assertSame(pig.mcc$entity, ((PrimedTnt) tnt.mcc$entity).getOwner());
        assertSame(pig, tnt.getTntPlacedBy());
    }

    /** Fuse and motion set before and after spawning; the mod keeps its object. */
    @Test
    void theModKeepsItsTnt() {
        var tnt = new EntityTNTPrimed(world, 0.5D, 64.5D, 0.5D, null);
        EntityTNTPrimed.mcc$set$fuse(tnt, 33);
        Entity.mcc$set$motionX(tnt, 0.75D);
        assertTrue(world.spawnEntityInWorld(tnt));
        assertEquals(java.util.List.of(tnt.mcc$entity), level.entities);
        assertSame(tnt, EntityBridge.wrap(tnt.mcc$entity));
        assertEquals(33, ((PrimedTnt) tnt.mcc$entity).getFuse());
        assertEquals(0.75D, tnt.mcc$entity.getDeltaMovement().x);
        EntityTNTPrimed.mcc$set$fuse(tnt, 200);
        assertEquals(200, ((PrimedTnt) tnt.mcc$entity).getFuse());
        tnt.setDead();
        assertTrue(tnt.mcc$entity.isRemoved());
    }

    /** Saved with the world and read back with what is left of its fuse; the one of a TNT block answers in the same numbers. */
    @Test
    void itIsSaved() {
        var tnt = new EntityTNTPrimed(world, 0.5D, 64.5D, 0.5D, null);
        EntityTNTPrimed.mcc$set$fuse(tnt, 33);
        var tag = new CompoundTag();
        assertTrue(tnt.mcc$entity.saveAsPassenger(tag));
        assertEquals("minecraft:tnt", tag.getString("id"));
        var back = (EntityTNTPrimed) EntityBridge.wrap(EntityType.create(tag, level).orElseThrow());
        assertEquals(33, EntityTNTPrimed.mcc$get$fuse(back));
        assertEquals(64.5D, Entity.mcc$get$posY(back), 1.0E-6D);
    }

    /** A mod's own explosive stays the mod's. */
    @Test
    void aModsOwnTntStaysItsOwn() throws ReflectiveOperationException {
        var host = HostedThing1710.in(Vehicles1710.Charge.class, level, EntityType.TNT);
        var charge = EntityBridge.wrap(host);
        assertNotSame(PrimedTnt.class, host.getClass());
        assertSame(Vehicles1710.Charge.class, charge.getClass());
        charge.setPosition(0.0D, 64.49D, 0.0D);
        assertEquals(64.0D, host.getY(), 1.0E-6D);
    }
}
