package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.ReadChunk;
import org.kylebeep.legacyconnector.core.LegacyTickTurns;

/** A pressed button a 1.7.10 or older mod put down comes out with a random tick, as 1.4.7 to 1.7.10 let it (the constructors and updateTick read in their bytecode). */
class ChanceTicks1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlockState in(Block block) {
        return block.defaultBlockState().setValue(BlockStateProperties.POWERED, true);
    }

    private static final class Land implements ChanceTicks1710.World {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        final List<BlockPos> scheduled = new ArrayList<>(), updated = new ArrayList<>();

        @Override
        public BlockState at(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public boolean scheduled(BlockPos pos, Block block) {
            return scheduled.contains(pos);
        }

        @Override
        public void update(BlockPos pos, BlockState state) {
            updated.add(pos);
        }
    }

    private static LongLinkedOpenHashSet places(BlockPos... at) {
        var out = new LongLinkedOpenHashSet();
        for (BlockPos p : at) out.add(p.asLong());
        return out;
    }

    @Test
    void theBlocksThatAskedForRandomTicksWaitWhileTheyAreIn() {
        for (Block b : List.of(Blocks.STONE_BUTTON, Blocks.OAK_BUTTON, Blocks.STONE_PRESSURE_PLATE, Blocks.OAK_PRESSURE_PLATE, Blocks.TRIPWIRE, Blocks.TRIPWIRE_HOOK, Blocks.DETECTOR_RAIL)) {
            assertTrue(ChanceTicks1710.waits(in(b)), b.toString());
            assertFalse(ChanceTicks1710.waits(b.defaultBlockState()), b.toString());
        }
        assertTrue(ChanceTicks1710.waits(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState().setValue(BlockStateProperties.POWER, 4)));
        assertFalse(ChanceTicks1710.waits(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState()));
        assertTrue(ChanceTicks1710.waits(Blocks.REDSTONE_TORCH.defaultBlockState()));
        assertTrue(ChanceTicks1710.waits(Blocks.REDSTONE_WALL_TORCH.defaultBlockState()));
        // a lever stays where it was put, and a repeater never asked for random ticks
        assertFalse(ChanceTicks1710.waits(in(Blocks.LEVER)));
        assertFalse(ChanceTicks1710.waits(in(Blocks.REPEATER)));
        assertFalse(ChanceTicks1710.waits(Blocks.STONE.defaultBlockState()));
    }

    @Test
    void theChanceIsThatOfARandomTick() {
        assertEquals(0, ChanceTicks1710.chance(0));
        assertEquals(1 / 4096D, ChanceTicks1710.chance(1), 1e-12);
        assertEquals(1 - Math.pow(4095 / 4096D, 3), ChanceTicks1710.chance(3), 1e-12);
    }

    @Test
    void aButtonIsLetOutOnceWhenItsChanceComes() {
        Land land = new Land();
        land.blocks.put(AT, in(Blocks.STONE_BUTTON));
        var at = places(AT);
        double chance = ChanceTicks1710.chance(3);
        assertFalse(ChanceTicks1710.pass(at, () -> chance, chance, land));
        assertEquals(List.of(), land.updated);
        assertTrue(ChanceTicks1710.pass(at, () -> 0, chance, land));
        assertEquals(List.of(AT), land.updated);
        assertTrue(at.isEmpty());
    }

    @Test
    void whatSettledItselfIsForgotten() {
        Land land = new Land();
        BlockPos out = AT, own = AT.above(), gone = AT.below();
        land.blocks.put(out, Blocks.STONE_BUTTON.defaultBlockState());
        land.blocks.put(own, in(Blocks.STONE_BUTTON));
        land.scheduled.add(own);
        var at = places(out, own, gone);
        assertTrue(ChanceTicks1710.pass(at, () -> 0, 1, land));
        assertEquals(List.of(), land.updated);
        assertTrue(at.isEmpty());
    }

    @Test
    void thePlacesAreSavedWithTheLevel() {
        var places = new ChanceTicks1710.Places();
        long far = new BlockPos(-40, -60, 1_000_000).asLong();
        assertTrue(places.add(AT.asLong()));
        assertFalse(places.add(AT.asLong()));
        places.add(far);
        var back = ChanceTicks1710.Places.read(places.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);
        assertEquals(places.chunks, back.chunks);
        assertEquals(places(AT), back.chunks.get(ChunkPos.asLong(AT)));
        assertEquals(2, back.chunks.size());
    }

    /** The blocks of today's game this reaches, and none of them gets random ticks from the game, so none is ticked twice. */
    @Test
    void noBlockIsTickedTwice() {
        List<String> reached = new ArrayList<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            if (!BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("minecraft")) continue;
            var states = b.getStateDefinition().getPossibleStates().stream().filter(ChanceTicks1710::waits).toList();
            if (states.isEmpty()) continue;
            reached.add(BuiltInRegistries.BLOCK.getKey(b).getPath());
            for (BlockState s : states) assertFalse(s.isRandomlyTicking(), s.toString());
        }
        // 13 buttons, 15 plates, tripwire and its hook, the detector rail, the torch and the one on a wall
        assertEquals(33, reached.size(), reached.toString());
        assertEquals(13, reached.stream().filter(n -> n.endsWith("_button")).count());
        assertEquals(15, reached.stream().filter(n -> n.endsWith("_pressure_plate")).count());
    }

    private BlocksLevel level(Path dir) throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer().writable();
        Allocated.set(level.getChunkSource(), net.minecraft.server.level.ServerChunkCache.class, "dataStorage",
                new net.minecraft.world.level.storage.DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY));
        return level;
    }

    /** What a frame does when it puts its load down: number and metadata, flags 3. */
    @Test
    void aModsWriteIsRememberedAndThePlayersIsNot(@TempDir Path dir) throws Exception {
        var level = level(dir);
        level.setBlock(AT, in(Blocks.STONE_BUTTON), 3);
        level.setBlock(AT.above(), in(Blocks.CHERRY_BUTTON), 3);
        assertTrue(ChanceTicks1710.of(level).chunks.isEmpty(), "the game's own");
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        world.setBlock(3, 75, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone_button, 4, 3);
        assertTrue(ChanceTicks1710.of(level).chunks.isEmpty(), "a button that is out");
        world.setBlock(3, 76, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone_button, 4 | 8, 3);
        assertEquals(in(Blocks.STONE_BUTTON).getBlock(), level.getBlockState(new BlockPos(3, 76, 5)).getBlock());
        assertEquals(places(new BlockPos(3, 76, 5)), ChanceTicks1710.of(level).chunks.get(0L));
        world.setBlockMetadataWithNotify(3, 75, 5, 4 | 8, 3);
        assertEquals(places(new BlockPos(3, 76, 5), new BlockPos(3, 75, 5)), ChanceTicks1710.of(level).chunks.get(0L));
    }

    /** A mod that writes the chunk's storage itself: 1.7.10's section counted the block for the random ticks there too. */
    @Test
    void aWriteIntoTheStorageIsRememberedToo(@TempDir Path dir) throws Exception {
        var level = level(dir);
        var all = new ArrayList<net.minecraft.core.Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(all::add);
        var biomes = new net.minecraft.core.MappedRegistry<net.minecraft.world.level.biome.Biome>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        biomes.register(net.minecraft.world.level.biome.Biomes.PLAINS, Allocated.of(net.minecraft.world.level.biome.Biome.class), net.minecraft.core.RegistrationInfo.BUILT_IN);
        all.add(biomes.freeze());
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(all));
        var chunk = new net.minecraft.world.level.chunk.LevelChunk(level, new ChunkPos(0, 0));
        chunk.setLoaded(true);
        var air = Blocks.AIR.defaultBlockState();
        chunk.getSection(chunk.getSectionIndex(64)).setBlockState(0, 0, 0, Blocks.STONE.defaultBlockState(), false); // no change of an empty section, which the light would hear of
        var button = Blocks.STONE_BUTTON.defaultBlockState();
        assertTrue(RawStorageWrites.write(level, chunk, AT, air, button));
        assertTrue(ChanceTicks1710.of(level).chunks.isEmpty(), "a button that is out");
        assertTrue(RawStorageWrites.write(level, chunk, AT, button, in(Blocks.STONE_BUTTON)));
        assertEquals(in(Blocks.STONE_BUTTON), chunk.getBlockState(AT));
        assertEquals(places(AT), ChanceTicks1710.of(level).chunks.get(0L));
    }

    /** A mod's tick writes into a chunk that is read from the disk and not in the world yet: by number, by metadata, and into the storage. */
    @Test
    void aWriteIntoAChunkThatIsOnlyReadIsRememberedToo(@TempDir Path dir) throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        var chunks = ReadChunk.of(level);
        Allocated.set(chunks, net.minecraft.server.level.ServerChunkCache.class, "dataStorage",
                new net.minecraft.world.level.storage.DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY));
        var chunk = chunks.isRead();
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var button = legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone_button;
        int x = ReadChunk.X * 16 + 3, z = ReadChunk.Z * 16 + 5;
        BlockPos byNumber = new BlockPos(x, 41, z), byMetadata = new BlockPos(x + 1, 41, z), intoStorage = new BlockPos(x + 2, 41, z), out = new BlockPos(x + 3, 41, z);
        LegacyTickTurns.run(ChanceTicks1710Test.class, () -> {
            assertTrue(world.setBlock(x + 3, 41, z, button, 4, 2));
            assertTrue(world.setBlock(x + 1, 41, z, button, 4, 2));
            assertTrue(ChanceTicks1710.of(level).chunks.isEmpty(), "buttons that are out");
            assertTrue(world.setBlock(x, 41, z, button, 4 | 8, 2));
            assertEquals(places(byNumber), ChanceTicks1710.of(level).chunks.get(chunk.getPos().toLong()));
            assertTrue(world.setBlockMetadataWithNotify(x + 1, 41, z, 4 | 8, 2));
            assertEquals(places(byNumber, byMetadata), ChanceTicks1710.of(level).chunks.get(chunk.getPos().toLong()));
            assertTrue(RawStorageWrites.write(level, chunk, intoStorage, Blocks.AIR.defaultBlockState(), in(Blocks.STONE_BUTTON)));
        });
        assertFalse(chunk.loaded, "the chunk never came into the world");
        for (BlockPos pos : List.of(byNumber, byMetadata, intoStorage)) assertTrue(chunk.getBlockState(pos).getValue(BlockStateProperties.POWERED), pos.toString());
        assertFalse(chunk.getBlockState(out).getValue(BlockStateProperties.POWERED));
        assertEquals(places(byNumber, byMetadata, intoStorage), ChanceTicks1710.of(level).chunks.get(chunk.getPos().toLong()));
    }
}
