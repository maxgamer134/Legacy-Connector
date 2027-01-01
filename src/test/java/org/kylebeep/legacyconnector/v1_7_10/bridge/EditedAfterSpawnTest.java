package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.perf.LegacySlot;

/** A chunk in the making saves an entity the moment it is spawned; the old generators seat, name and arm theirs after that. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class EditedAfterSpawnTest {
    /** With the field a mixin gives every entity in the game. */
    private static class Item extends net.minecraft.world.entity.item.ItemEntity implements LegacySlot {
        private Object view;

        Item(net.minecraft.world.level.Level level, double x) {
            super(level, x, 70, 5.5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
        }

        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private BlocksLevel level;
    private GenRegionForTests region;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void aStep() throws Exception {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END);
        Allocated.set(level.getServer(), MinecraftServer.class, "serverThread", null); // the test's thread is one that generates
        region = GenRegionForTests.readable();
        Allocated.set(region, GenRegionForTests.class, "level", level);
        Allocated.set(region, WorldGenRegion.class, "level", level);
        region.saves = true;
    }

    private static void generator(Runnable work) {
        DeferredGenWrites.beginRun();
        try {
            work.run();
        } finally {
            DeferredGenWrites.endRun();
        }
    }

    private net.minecraft.world.entity.Entity spawned1122(double x) {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        var item = new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem(world, x, 70, 5.5,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND, 1));
        assertTrue(world.spawnEntity(item));
        return item.mcc$modern();
    }

    private net.minecraft.world.entity.Entity spawned1710(double x) {
        var item = new Item(level, x);
        assertTrue(new legacyconnector.v1_7_10.net.minecraft.world.World(region) {}.spawnEntityInWorld(new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem(item)));
        return item;
    }

    private List<CompoundTag> saved(int chunk) {
        return ((ProtoChunk) region.getChunk(chunk, 0)).getEntities();
    }

    /** One entity with one rider and no other. */
    private static void carries(CompoundTag vehicle, net.minecraft.world.entity.Entity carrier, net.minecraft.world.entity.Entity rider) {
        assertEquals(carrier.getUUID(), vehicle.getUUID("UUID"));
        var riders = vehicle.getList("Passengers", Tag.TAG_COMPOUND);
        assertEquals(1, riders.size());
        assertEquals(rider.getUUID(), riders.getCompound(0).getUUID("UUID"));
    }

    @Test
    void aRiderOf1122IsSavedOnWhatItRides() {
        var made = new net.minecraft.world.entity.Entity[2];
        generator(() -> {
            made[0] = spawned1122(5.5);
            made[1] = spawned1122(5.5);
            assertTrue(made[1].startRiding(made[0], true));
        });
        assertEquals(1, saved(0).size());
        carries(saved(0).getFirst(), made[0], made[1]);
    }

    @Test
    void aRiderOf1710IsSavedOnceWhicheverCameFirst() {
        var made = new net.minecraft.world.entity.Entity[2];
        generator(() -> {
            made[1] = spawned1710(5.5);
            made[0] = spawned1710(5.5);
            assertTrue(made[1].startRiding(made[0], true));
        });
        assertEquals(1, saved(0).size());
        carries(saved(0).getFirst(), made[0], made[1]);
    }

    /** The seat takes it over the border: it was saved in the chunk it was spawned in. */
    @Test
    void aRiderFromTheChunkBeside() {
        var made = new net.minecraft.world.entity.Entity[2];
        generator(() -> {
            made[0] = spawned1122(15.8);
            made[1] = spawned1122(16.3);
            assertTrue(made[1].startRiding(made[0], true));
            made[1].setPos(15.8, 71, 5.5);
        });
        assertEquals(1, saved(0).size());
        carries(saved(0).getFirst(), made[0], made[1]);
        assertTrue(saved(1).isEmpty(), "it would stand there too");
    }

    @Test
    void aRiderOfOneThatWaitsForItsChunkWaitsWithIt() {
        generator(() -> {
            var vehicle = spawned1122(40.5);
            assertTrue(spawned1122(5.5).startRiding(vehicle, true));
        });
        assertTrue(saved(0).isEmpty());
        assertTrue(DeferredGenWrites.entityWaits(level, new BlockPos(40, 70, 5)));
        var waiting = DeferredGenWrites.entityList(level);
        assertEquals(1, waiting.size());
        assertTrue(waiting.toString().contains("Passengers"), waiting.toString());
    }

    @Test
    void whatIsSetAfterTheSpawnIsSaved() {
        generator(() -> spawned1122(5.5).setCustomName(net.minecraft.network.chat.Component.literal("Captain")));
        assertEquals(1, saved(0).size());
        assertTrue(saved(0).getFirst().getString("CustomName").contains("Captain"), saved(0).toString());
    }

    /** What it rides was never given to the world: it stays as it was spawned. */
    @Test
    void aRiderOfSomethingThatIsNotSavedStays() {
        var made = new net.minecraft.world.entity.Entity[1];
        generator(() -> {
            made[0] = spawned1122(5.5);
            assertTrue(made[0].startRiding(new Item(level, 5.5), true));
        });
        assertEquals(1, saved(0).size());
        assertEquals(made[0].getUUID(), saved(0).getFirst().getUUID("UUID"));
        assertFalse(saved(0).getFirst().contains("Passengers"));
    }
}
