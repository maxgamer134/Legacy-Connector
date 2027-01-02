package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.vb1_7_3.net.minecraft.block.SandBlock;
import legacyconnector.vb1_7_3.net.minecraft.entity.FallingBlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.TntEntity;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Entities of the base game a Beta mod spawns: a falling block, lit TNT, and a mob while the world is generated. */
class GravityEntitiesB173Test {
    @BeforeAll static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        VanillaB173.init(); // the vanilla id table the runtime fills before the first mod runs
    }

    /** One column of sand at y 20 of a real level, which takes entities or refuses them. */
    private static class Column extends World {
        final List<Entity> added = new ArrayList<>();
        final int[] ids = new int[128];
        boolean accept = true;
        LevelAccessor reads;

        Column() throws ReflectiveOperationException {
            Allocated.set(this, World.class, "mcc$level", Allocated.of(org.kylebeep.legacyconnector.BlocksLevel.class)); // its entities tick
        }

        @Override public int getBlockId(int x, int y, int z) { return y < 0 || y > 127 ? 0 : ids[y]; }
        @Override public boolean setBlock(int x, int y, int z, int id) { ids[y] = id; return true; }
        @Override public LevelAccessor mcc$access() { return reads == null ? mcc$level() : reads; }
        @Override public boolean mcc$spawnNative(Entity entity) {
            if (accept) added.add(entity);
            return accept;
        }
    }

    @Test void aSpawnedFallingBlockIsTheGamesAndTakesItsBlock() throws Exception {
        var world = new Column();
        world.ids[20] = 12;
        var sand = new FallingBlockEntity(world, 3.5, 20.5, -4.5, 12);
        assertTrue(world.spawnEntity(sand));
        assertEquals(1, world.added.size());
        var host = assertInstanceOf(net.minecraft.world.entity.item.FallingBlockEntity.class, world.added.getFirst());
        assertSame(Blocks.SAND.defaultBlockState(), host.getBlockState());
        assertEquals(20.01, host.getY(), 1.0E-6);
        assertEquals(3.5, host.getX());
        assertEquals(new net.minecraft.core.BlockPos(3, 20, -5), host.getStartPos());
        assertSame(host, sand.mcc$modern);
        assertEquals(0, world.ids[20], "the block left with the entity");
        assertFalse(world.spawnEntity(sand), "it is in the world already");
        assertEquals(1, world.added.size());
    }

    @Test void aRefusedOneLeavesTheBlock() throws Exception {
        var world = new Column();
        world.ids[20] = 12;
        world.accept = false;
        var sand = new FallingBlockEntity(world, 3.5, 20.5, -4.5, 12);
        assertFalse(world.spawnEntity(sand));
        assertEquals(12, world.ids[20]);
        assertNull(sand.mcc$modern);
    }

    @Test void anotherBlockInItsPlaceStays() throws Exception {
        var world = new Column();
        world.ids[20] = 1;
        assertTrue(world.spawnEntity(new FallingBlockEntity(world, 3.5, 20.5, -4.5, 12)));
        assertEquals(1, world.ids[20]);
    }

    @Test void litTntKeepsWhatTheModSet() throws Exception {
        var world = new Column();
        var tnt = new TntEntity(world, 1.5, 30.5, 2.5);
        tnt.fuse = 17;
        assertTrue(world.spawnEntity(tnt));
        var host = assertInstanceOf(PrimedTnt.class, world.added.getFirst());
        assertEquals(17, host.getFuse());
        assertEquals(tnt.velocityY, host.getDeltaMovement().y);
        assertEquals(tnt.velocityX, host.getDeltaMovement().x);
        assertEquals(30.01, host.getY(), 1.0E-6);
    }

    /** The real level would wait for the chunk a generator is making. */
    @Test void aMobSpawnedByAGeneratorAsksTheRegion() throws Exception {
        var world = new Column();
        var server = (ServerLevel) world.mcc$level();
        assertSame(server, VanillaMobsB173.reads(world, server));
        var region = Allocated.of(WorldGenRegion.class);
        world.reads = region;
        assertSame(region, VanillaMobsB173.reads(world, server));
    }

    @Test void aSpiderAModSpawnsComesAlone() throws Exception {
        var level = Allocated.of(ServerLevel.class);
        var carrier = new PrimedTnt(EntityType.TNT, level);
        assertTrue(carrier.getPassengers().isEmpty());
        assertInstanceOf(net.minecraft.world.entity.monster.Spider.SpiderEffectsGroupData.class,
                VanillaMobsB173.group(Allocated.of(net.minecraft.world.entity.monster.CaveSpider.class)));
        assertNull(VanillaMobsB173.group(Allocated.of(net.minecraft.world.entity.monster.Creeper.class)));
        var spider = Allocated.of(net.minecraft.world.entity.monster.Spider.class);
        var rider = new PrimedTnt(EntityType.TNT, level);
        Allocated.set(spider, Entity.class, "passengers", com.google.common.collect.ImmutableList.of(rider));
        Allocated.set(rider, Entity.class, "vehicle", spider);
        Allocated.set(spider, Entity.class, "level", Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class)); // its game events go nowhere
        VanillaMobsB173.dropRiders(spider);
        assertTrue(spider.getPassengers().isEmpty());
        assertTrue(rider.isRemoved());
    }

    /** Leaving the mount, a living rider looks for a place to stand: the real level would wait for the chunk being generated. */
    @Test void aRidersRemovalReadsNoWorld() throws Exception {
        var level = Allocated.of(ServerLevel.class);
        boolean[] left = {false};
        var rider = new PrimedTnt(EntityType.TNT, level) {
            @Override public void stopRiding() {
                assertTrue(isRemoved(), "LivingEntity.dismountVehicle asks the level for an entity that is still there");
                left[0] = true;
                super.stopRiding();
            }
        };
        var spider = Allocated.of(net.minecraft.world.entity.monster.Spider.class);
        Allocated.set(spider, Entity.class, "passengers", com.google.common.collect.ImmutableList.of(rider));
        Allocated.set(rider, Entity.class, "vehicle", spider);
        Allocated.set(spider, Entity.class, "level", Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class)); // its game events go nowhere
        VanillaMobsB173.dropRiders(spider);
        assertTrue(spider.getPassengers().isEmpty());
        assertTrue(rider.isRemoved() && left[0]);
    }

    /** Through the block itself: what the unit test of the sand block replaces with a stand-in. */
    @Test void aModsSandFalls() throws Exception {
        int[] mark = ContentB173.mark();
        var before = legacyconnector.vb1_7_3.net.minecraft.block.Block.BLOCKS[252];
        legacyconnector.vb1_7_3.net.minecraft.block.Block.BLOCKS[252] = null;
        try {
            var sand = new SandBlock(252, 18);
            var world = new Column() {
                @Override public boolean isRegionLoaded(int x, int y, int z, int range) { return true; }
            };
            world.ids[20] = 252;
            Allocated.set(world.mcc$level(), net.minecraft.world.level.Level.class, "dimensionTypeRegistration",
                    net.minecraft.core.Holder.direct(Allocated.of(net.minecraft.world.level.dimension.DimensionType.class)));
            sand.onTick(world, 0, 20, 0, new Random(0));
            assertEquals(1, world.added.size());
            assertEquals(0, world.ids[20]);
        } finally {
            legacyconnector.vb1_7_3.net.minecraft.block.Block.BLOCKS[252] = before;
            ContentB173.release(mark);
        }
    }
}
