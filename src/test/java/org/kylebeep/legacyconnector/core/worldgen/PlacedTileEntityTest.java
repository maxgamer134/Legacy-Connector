package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/** What an old tile entity does when a generator puts it down or loads it runs one call at a time, unless its class is known to share nothing. */
class PlacedTileEntityTest {
    private static java.lang.reflect.Field type1710, type1122;
    private static Object before1710, before1122;

    /** How many calls were in the mods' code at once, and which methods were asked. */
    private static final AtomicInteger INSIDE = new AtomicInteger(), MOST = new AtomicInteger();
    private static final ConcurrentLinkedQueue<String> ASKED = new ConcurrentLinkedQueue<>();

    private static void here(String method) {
        ASKED.add(method);
        MOST.accumulateAndGet(INSIDE.incrementAndGet(), Math::max);
        try {
            Thread.sleep(60);
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
        INSIDE.decrementAndGet();
    }

    public static class Old1710 extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {
        @Override
        public void validate() {
            super.validate();
            here("validate");
        }

        @Override
        public void invalidate() {
            super.invalidate();
            here("invalidate");
        }

        @Override
        public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            here("readFromNBT");
        }
    }

    public static class Quiet1710 extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {
        @Override
        public void validate() {
            super.validate();
            here("validate");
        }

        @Override
        public void invalidate() {
            super.invalidate();
            here("invalidate");
        }

        @Override
        public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            here("readFromNBT");
        }
    }

    public static class Old1122 extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity {
        @Override
        public void validate() {
            super.validate();
            here("validate");
        }

        @Override
        public void invalidate() {
            super.invalidate();
            here("invalidate");
        }

        @Override
        public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            here("readFromNBT");
        }
    }

    public static class Quiet1122 extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity {
        @Override
        public void validate() {
            super.validate();
            here("validate");
        }

        @Override
        public void invalidate() {
            super.invalidate();
            here("invalidate");
        }

        @Override
        public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            here("readFromNBT");
        }
    }

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        type1710 = TileEntityBridge.class.getDeclaredField("type");
        type1710.setAccessible(true);
        before1710 = type1710.get(null);
        type1710.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE).build(null));
        type1122 = TileEntityBridge1122.class.getDeclaredField("type");
        type1122.setAccessible(true);
        before1122 = type1122.get(null);
        type1122.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, Blocks.STONE).build(null));
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.addMapping(Old1710.class, "placed_test_1710");
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.addMapping(Quiet1710.class, "placed_test_1710_quiet");
        var names = TileEntityBridge1122.class.getDeclaredField("BY_NAME");
        names.setAccessible(true);
        @SuppressWarnings("unchecked")
        var byName = (java.util.Map<String, Class<?>>) names.get(null);
        byName.put("placed_test_1122", Old1122.class);
        byName.put("placed_test_1122_quiet", Quiet1122.class);
        for (Class<?> c : List.of(Quiet1710.class, Quiet1122.class)) PlacedCode.judged(c.getName(), true);
        assertTrue(PlacedCode.ready());
    }

    @AfterAll
    static void putBack() throws ReflectiveOperationException {
        type1710.set(null, before1710);
        type1122.set(null, before1122);
    }

    private static int together(Runnable generator) throws InterruptedException {
        INSIDE.set(0);
        MOST.set(0);
        ASKED.clear();
        var failed = new ConcurrentLinkedQueue<Throwable>();
        CountDownLatch begin = new CountDownLatch(3), done = new CountDownLatch(3);
        for (int i = 0; i < 3; i++) {
            Thread t = new Thread(() -> {
                try {
                    begin.countDown();
                    begin.await();
                    GenerationCall.run(GenerationCall.Kind.DECORATION, generator);
                } catch (Throwable e) {
                    failed.add(e);
                }
                done.countDown();
            });
            t.start();
        }
        assertTrue(done.await(60, TimeUnit.SECONDS));
        assertEquals(List.of(), List.copyOf(failed));
        assertEquals(java.util.Set.of("validate", "invalidate", "readFromNBT"), java.util.Set.copyOf(ASKED));
        assertEquals(9, ASKED.size(), ASKED.toString());
        return MOST.get();
    }

    private static void place1710(Class<? extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity> tile, String id) {
        try {
            var host = new LegacyBlockEntity(new BlockPos(3, 64, 5), Blocks.STONE.defaultBlockState());
            host.replaceLegacy(tile.getDeclaredConstructor().newInstance());
            host.replaceLegacy(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tag.setString("id", id);
        assertEquals(tile, TileEntityBridge.createAndLoad(tag).getClass());
    }

    private static void place1122(Class<? extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity> tile, String id) {
        try {
            var host = new Legacy1122BlockEntity(new BlockPos(3, 64, 5), Blocks.STONE.defaultBlockState());
            host.mcc$setLegacy(tile.getDeclaredConstructor().newInstance());
            host.mcc$setLegacy(new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity() {});
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setString("id", id);
        assertEquals(tile, TileEntityBridge1122.createAndLoad(null, null, null, tag).getClass());
    }

    @Test
    void tileEntitiesOfUnknownCodeGoOneByOne() throws InterruptedException {
        assertEquals(1, together(() -> place1710(Old1710.class, "placed_test_1710")));
        assertEquals(1, together(() -> place1122(Old1122.class, "placed_test_1122")));
    }

    @Test
    void harmlessOnesGoBesideEachOther() throws InterruptedException {
        assertTrue(together(() -> place1710(Quiet1710.class, "placed_test_1710_quiet")) > 1);
        assertTrue(together(() -> place1122(Quiet1122.class, "placed_test_1122_quiet")) > 1);
    }
}
