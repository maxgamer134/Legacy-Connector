package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.PackedChunkWrites;

/** The mark "direction comes from the walls" of a waiting block write must not be taken for anything else: once it equalled the redstone update's, which places nothing. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class WaitingWriteMarksTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        // the state ids are filled when the registries are baked, which a unit test never does: air is 0, then the block of the test
        for (var state : List.of(Blocks.AIR.defaultBlockState(), Blocks.FURNACE.defaultBlockState())) {
            if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        }
    }

    @Test
    void unpackedMarkIsNotARedstoneUpdate() {
        assertNotEquals(DeferredGenWrites.REDSTONE_UPDATE, DeferredGenWrites.META_FROM_WALLS);
        assertNotEquals(-1, DeferredGenWrites.META_FROM_WALLS, "-1 is a write without the mark");
    }

    @Test
    void packedMarkKeepsTheBlock() {
        PackedChunkWrites writes = new PackedChunkWrites();
        int id = Block.getId(Blocks.FURNACE.defaultBlockState());
        assertTrue(id > 0, "the furnace needs an id of its own, 0 is air");
        assertTrue(Block.BLOCK_STATE_REGISTRY.size() < DeferredGenWrites.FROM_WALLS);
        writes.put(1, 64, 2, id | DeferredGenWrites.FROM_WALLS, 3, false);
        int value = writes.get(1, 64, 2);
        assertTrue(value >= 0, "a negative value is a metadata change");
        assertSame(Blocks.FURNACE.defaultBlockState(), DeferredGenWrites.stateOf(value));
        assertSame(Blocks.FURNACE.defaultBlockState(), DeferredGenWrites.stateOf(id));
        assertEquals(DeferredGenWrites.FROM_WALLS, value & DeferredGenWrites.FROM_WALLS);
        assertEquals(3, writes.sourceOf(1, 64, 2));
    }

    /** A block's own onBlockAdded runs when the waiting block is placed; a state its generator set after the block has to win over what that made of it. */
    @Test
    void aMetadataWriteToAWaitingBlockIsMarkedAsLater() {
        for (var state : Blocks.FURNACE.getStateDefinition().getPossibleStates()) {
            if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        }
        int id = Block.getId(Blocks.FURNACE.defaultBlockState());
        int value = DeferredGenWrites.withMetadata(id | DeferredGenWrites.FROM_WALLS, 5);
        assertTrue(value >= 0, "a negative value is a metadata change");
        assertEquals(DeferredGenWrites.SET_AGAIN, value & DeferredGenWrites.SET_AGAIN);
        assertEquals(0, value & DeferredGenWrites.FROM_WALLS, "it has a direction of its own now");
        assertSame(Blocks.FURNACE, DeferredGenWrites.stateOf(value).getBlock());
        assertEquals(net.minecraft.core.Direction.EAST, DeferredGenWrites.stateOf(value).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING));
        assertTrue(Block.BLOCK_STATE_REGISTRY.size() < DeferredGenWrites.SET_AGAIN);
    }

    /** Only a write that is new asks the server for a look at its chunk; one put back to wait for a neighbouring chunk asked again and again, and no chunk task ran any more. */
    @Test
    void aBlockWaitingForANeighbourAsksForNoOtherLook() throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        var server = (net.minecraft.server.MinecraftServer) unsafe.allocateInstance(net.minecraft.server.dedicated.DedicatedServer.class);
        var tasks = new java.util.concurrent.ConcurrentLinkedQueue<Object>();
        set(net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", server, tasks);
        set(net.minecraft.server.MinecraftServer.class, "serverThread", server, Thread.currentThread());
        var level = (net.minecraft.server.level.ServerLevel) unsafe.allocateInstance(net.minecraft.server.level.ServerLevel.class);
        set(net.minecraft.server.level.ServerLevel.class, "server", level, server);
        int furnace = Block.getId(Blocks.FURNACE.defaultBlockState());
        long key = net.minecraft.world.level.ChunkPos.asLong(4, 5);

        DeferredGenWrites.putBack(level, key, 15, 64, 2, furnace, 1);
        assertEquals(0, tasks.size(), "its own chunk is loaded: a look now would put it back again");
        assertEquals(List.of(key), java.util.Arrays.stream(DeferredGenWrites.pendingChunks(level)).boxed().toList(), "it still waits");

        DeferredGenWrites.updateRedstoneWhenLoaded(level, new net.minecraft.core.BlockPos(6 * 16, 64, 0), Blocks.REDSTONE_LAMP.defaultBlockState());
        assertEquals(1, tasks.size(), "a new write is placed at once when its chunk is loaded");
    }

    /** A tunnel block that waited for a chunk was placed over the room a neighbour's populate had built there since. */
    @Test
    void aDirectWriteReplacesAnOlderWaitingOne() throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var level = (net.minecraft.server.level.ServerLevel) ((sun.misc.Unsafe) unsafeField.get(null)).allocateInstance(net.minecraft.server.level.ServerLevel.class);
        int furnace = Block.getId(Blocks.FURNACE.defaultBlockState());
        long key = net.minecraft.world.level.ChunkPos.asLong(4, 5);
        String before = DeferredGenWrites.stats().replaceAll("queued=\\d+ ", "");
        DeferredGenWrites.putBack(level, key, 1, 64, 2, furnace, 1);
        DeferredGenWrites.putBack(level, key, 1, 65, 2, furnace, 1);

        DeferredGenWrites.overwritten(level, new net.minecraft.core.BlockPos(4 * 16 + 1, 66, 5 * 16 + 2));
        DeferredGenWrites.overwritten(level, new net.minecraft.core.BlockPos(4 * 16 + 1, 64, 5 * 16 + 2));
        assertEquals(1, DeferredGenWrites.pendingChunks(level).length, "the block above still waits");
        DeferredGenWrites.overwritten(level, new net.minecraft.core.BlockPos(4 * 16 + 1, 65, 5 * 16 + 2));
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length);
        assertEquals(before, DeferredGenWrites.stats().replaceAll("queued=\\d+ ", ""), "blocks and bytes are given back");
    }

    /** A chest that waited while the server stopped came back empty: the block was saved, its loot was not. */
    @Test
    void theContentsOfAWaitingChestAreSavedWithIt() throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        var server = (net.minecraft.server.MinecraftServer) unsafe.allocateInstance(net.minecraft.server.dedicated.DedicatedServer.class);
        set(net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", server, new java.util.concurrent.ConcurrentLinkedQueue<Object>());
        set(net.minecraft.server.MinecraftServer.class, "serverThread", server, Thread.currentThread());
        var levels = new net.minecraft.server.level.ServerLevel[2];
        for (int i = 0; i < 2; i++) {
            levels[i] = (net.minecraft.server.level.ServerLevel) unsafe.allocateInstance(net.minecraft.server.level.ServerLevel.class);
            set(net.minecraft.server.level.ServerLevel.class, "server", levels[i], server);
            set(net.minecraft.world.level.Level.class, "dimensionTypeRegistration", levels[i], net.minecraft.core.Holder.direct(new net.minecraft.world.level.dimension.DimensionType(
                    java.util.OptionalLong.empty(), true, false, false, true, 1, true, false, 0, 256, 256, net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD,
                    net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0,
                    new net.minecraft.world.level.dimension.DimensionType.MonsterSettings(false, false, net.minecraft.util.valueproviders.ConstantInt.of(0), 0))));
        }
        var chest = Blocks.CHEST.defaultBlockState();
        if (Block.BLOCK_STATE_REGISTRY.getId(chest) < 0) Block.BLOCK_STATE_REGISTRY.add(chest);
        var pos = new net.minecraft.core.BlockPos(65, 64, 82);
        long key = net.minecraft.world.level.ChunkPos.asLong(4, 5);
        DeferredGenWrites.putBack(levels[0], key, 1, 64, 2, Block.getId(chest), 1);
        var loot = new net.minecraft.nbt.CompoundTag();
        loot.putString("LootTable", "minecraft:chests/simple_dungeon");
        assertEquals("stand-in", DeferredGenWrites.tile(levels[0], pos, s -> "stand-in", be -> {}, s -> s == chest ? loot : null));

        var saved = DeferredGenWrites.tileContents(levels[0]);
        assertEquals(1, saved.size());
        var registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        DeferredGenWrites.putBack(levels[1], key, 1, 64, 2, Block.getId(chest), 1);
        assertEquals(1, DeferredGenWrites.restoreTiles(levels[1], saved, registries));
        assertEquals(saved, DeferredGenWrites.tileContents(levels[1]), "a second restart keeps them too");
        var f = DeferredGenWrites.class.getDeclaredField("ATTACHES");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        var attach = ((Map<Object, Map<Object, java.util.function.Consumer<net.minecraft.world.level.block.entity.BlockEntity>>>) f.get(null)).get(levels[1]).get(pos);
        var placed = new net.minecraft.world.level.block.entity.ChestBlockEntity(pos, chest);
        attach.accept(placed);
        assertEquals("minecraft:chests/simple_dungeon", placed.getLootTable().location().toString());

        DeferredGenWrites.overwritten(levels[1], pos);
        assertEquals(0, DeferredGenWrites.tileContents(levels[1]).size(), "a chest built over is not saved");
        DeferredGenWrites.overwritten(levels[0], pos);
    }

    /** A generator call that is undone (it built into a modern structure) had already taken a waiting chest of an earlier run out of the queue. */
    @Test
    void anUndoneRunGivesBackWhatItReplaced() throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        var level = levelOf(unsafe);
        var chest = Blocks.CHEST.defaultBlockState();
        if (Block.BLOCK_STATE_REGISTRY.getId(chest) < 0) Block.BLOCK_STATE_REGISTRY.add(chest);
        var pos = new net.minecraft.core.BlockPos(65, 64, 82);
        long key = net.minecraft.world.level.ChunkPos.asLong(4, 5);
        DeferredGenWrites.putBack(level, key, 1, 64, 2, Block.getId(chest), 1);
        assertEquals("filled", DeferredGenWrites.tile(level, pos, s -> "filled", be -> {}));

        for (boolean nested : new boolean[] {false, true}) {
            int mark = DeferredGenWrites.beginRun();
            if (nested) DeferredGenWrites.beginRun();
            DeferredGenWrites.overwritten(level, pos);
            assertEquals(null, DeferredGenWrites.waitingInReach(level, pos), "the generator sees its own block");
            if (nested) DeferredGenWrites.endRun();
            DeferredGenWrites.discardSince(mark);
            DeferredGenWrites.endRun();
            assertSame(chest, DeferredGenWrites.waitingInReach(level, pos));
            assertEquals("filled", DeferredGenWrites.standIn(level, pos), "with what was put into it");
        }

        DeferredGenWrites.beginRun();
        DeferredGenWrites.overwritten(level, pos);
        DeferredGenWrites.endRun();
        assertEquals(0, DeferredGenWrites.pendingChunks(level).length, "a run that is kept replaces it for good");
        assertEquals(null, DeferredGenWrites.standIn(level, pos));
    }

    /** A generator turned a furnace an earlier run had left waiting for that chunk: the metadata went to the block standing there before it. */
    @Test
    void aMetadataChangeReachesTheWaitingBlockAndIsUndoneWithItsRun() throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var level = levelOf((sun.misc.Unsafe) unsafeField.get(null));
        for (var state : Blocks.FURNACE.getStateDefinition().getPossibleStates()) {
            if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        }
        var furnace = Blocks.FURNACE.defaultBlockState();
        var facing = net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
        var pos = new net.minecraft.core.BlockPos(65, 64, 82);
        assertEquals(false, DeferredGenWrites.metaInReach(level, pos, 5), "nothing waits there: the caller changes the block itself");
        DeferredGenWrites.putBack(level, net.minecraft.world.level.ChunkPos.asLong(4, 5), 1, 64, 2, Block.getId(furnace), 1);

        int mark = DeferredGenWrites.beginRun();
        assertTrue(DeferredGenWrites.metaInReach(level, pos, 5));
        assertEquals(net.minecraft.core.Direction.EAST, DeferredGenWrites.waitingInReach(level, pos).getValue(facing));
        DeferredGenWrites.discardSince(mark);
        DeferredGenWrites.endRun();
        assertSame(furnace, DeferredGenWrites.waitingInReach(level, pos));
        DeferredGenWrites.overwritten(level, pos);
    }

    /** Each level that was left stayed in memory. A save that comes after the unload must not take the file away either: the writes are gone from memory by then. */
    @Test
    void aLevelThatIsUnloadedIsForgottenAndItsFileStays(@org.junit.jupiter.api.io.TempDir java.nio.file.Path saves) throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var level = levelOf((sun.misc.Unsafe) unsafeField.get(null));
        set(net.minecraft.world.level.Level.class, "dimension", level, net.minecraft.world.level.Level.OVERWORLD);
        var pos = new net.minecraft.core.BlockPos(65, 64, 82);
        try (var access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(saves).createAccess("world")) {
            set(net.minecraft.server.MinecraftServer.class, "storageSource", level.getServer(), access);
            var file = saves.resolve("world").resolve("data").resolve("legacyconnector_deferred.nbt");
            DeferredGenWrites.putBack(level, net.minecraft.world.level.ChunkPos.asLong(4, 5), 1, 64, 2, Block.getId(Blocks.FURNACE.defaultBlockState()), 1);
            DeferredGenWrites.save(level);
            assertTrue(java.nio.file.Files.exists(file));
            assertTrue(keeps("SAVED", level));

            DeferredGenWrites.unloaded(level);
            assertEquals(false, keeps("SAVED", level) || keeps("RESTORED", level));
            DeferredGenWrites.overwritten(level, pos); // the unload empties the queue
            DeferredGenWrites.save(level);
            assertTrue(java.nio.file.Files.exists(file), "a late save knows nothing about the file");

            DeferredGenWrites.unloaded(level);
            DeferredGenWrites.putBack(level, net.minecraft.world.level.ChunkPos.asLong(4, 5), 1, 64, 2, Block.getId(Blocks.FURNACE.defaultBlockState()), 1);
            DeferredGenWrites.save(level);
            assertTrue(keeps("SAVED", level));
        } finally {
            DeferredGenWrites.overwritten(level, pos);
            DeferredGenWrites.unloaded(level);
        }
    }

    /** A tick that waits for its chunk is still there after a restart, and comes after the block it is for. */
    @Test
    void aWaitingTickIsSavedAndComesAfterItsBlock(@org.junit.jupiter.api.io.TempDir java.nio.file.Path saves) throws Exception {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        var bricks = Blocks.BRICKS.defaultBlockState();
        if (Block.BLOCK_STATE_REGISTRY.getId(bricks) < 0) Block.BLOCK_STATE_REGISTRY.add(bricks);
        var pos = new net.minecraft.core.BlockPos(65, 64, 82);
        var levels = List.of(levelOf(unsafe), levelOf(unsafe));
        try (var access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(saves).createAccess("world")) {
            for (var level : levels) {
                set(net.minecraft.world.level.Level.class, "dimension", level, net.minecraft.world.level.Level.OVERWORLD);
                set(net.minecraft.server.MinecraftServer.class, "storageSource", level.getServer(), access);
            }
            DeferredGenWrites.tick(levels.get(0), pos, Blocks.BRICKS, 7, net.minecraft.world.ticks.TickPriority.HIGH);
            DeferredGenWrites.tick(levels.get(0), pos.above(), net.minecraft.world.level.material.Fluids.WATER, 3, net.minecraft.world.ticks.TickPriority.NORMAL);
            DeferredGenWrites.putBack(levels.get(0), net.minecraft.world.level.ChunkPos.asLong(4, 5), 1, 64, 2, Block.getId(bricks), 1);
            DeferredGenWrites.save(levels.get(0));
            var file = saves.resolve("world").resolve("data").resolve("legacyconnector_deferred.nbt");
            var saved = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            var ticks = saved.getList("ticks", 10);
            assertEquals(2, ticks.size());

            // the next start reads the file; a block that is gone by then has no tick
            var gone = new net.minecraft.nbt.CompoundTag();
            gone.putLong("pos", pos.asLong());
            gone.putString("block", "a_removed_mod:block");
            ticks.add(gone);
            net.minecraft.nbt.NbtIo.writeCompressed(saved, file);
            set(net.minecraft.world.level.Level.class, "registryAccess", levels.get(1),
                    net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
            var flags = java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {net.minecraft.world.level.storage.WorldData.class},
                    (proxy, method, args) -> method.getName().equals("enabledFeatures") ? net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS : null);
            set(net.minecraft.server.MinecraftServer.class, "worldData", levels.get(1).getServer(), flags);
            var restore = DeferredGenWrites.class.getDeclaredMethod("restore", net.minecraft.server.level.ServerLevel.class);
            restore.setAccessible(true);
            restore.invoke(null, levels.get(1));

            var seen = new java.util.ArrayList<String>();
            var region = (net.minecraft.world.level.WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[] {net.minecraft.world.level.WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getLevel" -> levels.get(1);
                        case "setBlock" -> seen.add("block " + args[0]);
                        case "scheduleTick" -> {
                            seen.add("tick " + args[0] + " " + args[2] + " " + args[3]);
                            yield null;
                        }
                        case "getBlockState" -> Blocks.AIR.defaultBlockState();
                        case "getFluidState" -> net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();
                        case "getMinBuildHeight" -> 0;
                        case "getHeight" -> 256;
                        case "hashCode" -> 1;
                        case "equals" -> proxy == args[0];
                        default -> method.getReturnType() == boolean.class ? (Object) false : null;
                    });
            DeferredGenWrites.applyDuringGeneration(region, 4, 5);
            assertEquals(List.of("block " + pos, "tick " + pos + " 7 HIGH", "tick " + pos.above() + " 3 NORMAL"), seen);
            assertEquals(false, DeferredGenWrites.tickWaits(levels.get(1), pos));
        } finally {
            for (var level : levels) {
                DeferredGenWrites.overwritten(level, pos);
                DeferredGenWrites.overwritten(level, pos.above());
                DeferredGenWrites.unloaded(level);
            }
        }
    }

    private static boolean keeps(String field, Object level) throws Exception {
        var f = DeferredGenWrites.class.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(null) instanceof Map<?, ?> m ? m.containsKey(level) : ((java.util.Set<?>) f.get(null)).contains(level);
    }

    private static net.minecraft.server.level.ServerLevel levelOf(sun.misc.Unsafe unsafe) throws Exception {
        var server = (net.minecraft.server.MinecraftServer) unsafe.allocateInstance(net.minecraft.server.dedicated.DedicatedServer.class);
        set(net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", server, new java.util.concurrent.ConcurrentLinkedQueue<Object>());
        set(net.minecraft.server.MinecraftServer.class, "serverThread", server, Thread.currentThread());
        var level = (net.minecraft.server.level.ServerLevel) unsafe.allocateInstance(net.minecraft.server.level.ServerLevel.class);
        set(net.minecraft.server.level.ServerLevel.class, "server", level, server);
        set(net.minecraft.world.level.Level.class, "dimensionTypeRegistration", level, net.minecraft.core.Holder.direct(new net.minecraft.world.level.dimension.DimensionType(
                java.util.OptionalLong.empty(), true, false, false, true, 1, true, false, 0, 256, 256, net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD,
                net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0,
                new net.minecraft.world.level.dimension.DimensionType.MonsterSettings(false, false, net.minecraft.util.valueproviders.ConstantInt.of(0), 0))));
        return level;
    }

    private static void set(Class<?> owner, String field, Object target, Object value) throws Exception {
        var f = owner.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }
}
