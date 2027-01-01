package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.ReadChunk;
import org.kylebeep.legacyconnector.SavedLand;
import org.kylebeep.legacyconnector.core.LegacyTickTurns;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** An old mod's tick makes a vein in a chunk the game has not read yet; then the chunk comes: stone up to 40, and what somebody did there. */
@ExtendWith(NumberTablesReset.class)
class LateVeinsTest {
    private static final int X = ReadChunk.X * 16, Z = ReadChunk.Z * 16, SIZE = 24, SEED = 1711;

    private BlocksLevel level;
    private ReadChunk chunks;
    private LateVeins veins;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.entities();
        LateVeins.reader("1.12.2", legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable::mcc$late);
        LateVeins.reader("1.7.10", legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable::mcc$late);
    }

    @BeforeEach
    void nothingIsRead() throws Exception {
        fresh();
    }

    private void fresh() throws Exception {
        level = SavedLand.level();
        chunks = ReadChunk.of(level);
        veins = new LateVeins();
        LateVeins.open(level, veins);
    }

    private void tick(Runnable what) {
        LegacyTickTurns.run(LateVeinsTest.class, what);
    }

    private void vein1710() {
        tick(() -> new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable(legacyconnector.v1_7_10.net.minecraft.init.Blocks.emerald_ore, SIZE)
                .generate(World.mcc$wrap(level), new Random(SEED), X, 20, Z));
    }

    private void vein1122(com.google.common.base.Predicate<IBlockState> into) {
        var ore = legacyconnector.v1_12_2.net.minecraft.init.Blocks.EMERALD_ORE.getDefaultState();
        var by = into == null ? new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable(ore, SIZE)
                : new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable(ore, SIZE, into);
        tick(() -> by.generate(WorldBridge1122.wrap((net.minecraft.world.level.Level) level), new Random(SEED),
                new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(X, 20, Z)));
    }

    private static Set<BlockPos> ores(LevelChunk chunk) {
        var out = new HashSet<BlockPos>();
        for (BlockPos p : BlockPos.betweenClosed(X, 0, Z, X + 15, 40, Z + 15)) if (chunk.getBlockState(p).is(Blocks.EMERALD_ORE)) out.add(p.immutable());
        return out;
    }

    private static void put(LevelChunk chunk, BlockPos p, Block block) {
        chunk.getSection(chunk.getSectionIndex(p.getY())).setBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15, block.defaultBlockState(), false);
    }

    /** The chunk enters the world, and the level's tick ends. */
    private void comes() {
        chunks.isNeeded();
        LateVeins.arrived(level, new ChunkPos(ReadChunk.X, ReadChunk.Z));
        LateVeins.place(level);
    }

    /** The same vein made while the chunk is there. */
    private Set<BlockPos> whenLoaded(Runnable vein) throws Exception {
        LevelChunk chunk = chunks.isRead();
        chunks.isNeeded();
        vein.run();
        Set<BlockPos> ores = ores(chunk);
        assertTrue(ores.size() > 8, "a vein of some size: " + ores.size());
        fresh();
        return ores;
    }

    private void arrivesOnce(Runnable vein) throws Exception {
        Set<BlockPos> expected = whenLoaded(vein);
        vein.run();
        assertEquals(expected.size(), veins.blocks(), "each place waits once");
        LevelChunk chunk = chunks.isRead();
        assertEquals(Set.of(), ores(chunk), "nothing before it is in the world");
        comes();
        assertEquals(expected, ores(chunk), "the part of the vein in a chunk that was not read");
        assertEquals(0, veins.blocks());
        BlockPos taken = expected.iterator().next();
        put(chunk, taken, Blocks.STONE);
        comes();
        assertEquals(expected.size() - 1, ores(chunk).size(), "not a second time");
    }

    @Test
    void aVeinOf1710ArrivesWithItsChunk() throws Exception {
        arrivesOnce(this::vein1710);
    }

    @Test
    void aVeinOf1122ArrivesWithItsChunk() throws Exception {
        arrivesOnce(() -> vein1122(null));
    }

    private void leavesWhatIsThere(Runnable vein) throws Exception {
        Set<BlockPos> expected = whenLoaded(vein);
        var wrong = new java.util.ArrayList<String>();
        for (Block there : new Block[] {Blocks.AIR, Blocks.OAK_PLANKS, Blocks.CHEST}) { // what somebody dug, and built
            fresh();
            vein.run();
            LevelChunk chunk = chunks.isRead();
            BlockPos place = expected.iterator().next();
            put(chunk, place, there);
            comes();
            if (!chunk.getBlockState(place).is(there)) wrong.add(there + " became " + chunk.getBlockState(place));
            if (ores(chunk).size() != expected.size() - 1) wrong.add("beside " + there + " " + ores(chunk).size() + " ores");
        }
        assertEquals(java.util.List.of(), wrong);
    }

    @Test
    void whatWasDugOrBuiltStaysFor1710() throws Exception {
        leavesWhatIsThere(this::vein1710);
    }

    @Test
    void whatWasDugOrBuiltStaysFor1122() throws Exception {
        leavesWhatIsThere(() -> vein1122(null));
    }

    /** The chunk's own late work comes before the part that waited: each place has one ore, and what is there already stays. */
    @Test
    void theChunksOwnWorkMayComeFirst() throws Exception {
        for (Runnable vein : new Runnable[] {this::vein1710, () -> vein1122(null)}) {
            Set<BlockPos> expected = whenLoaded(vein);
            vein.run();
            LevelChunk chunk = chunks.isRead();
            chunks.isNeeded();
            LateVeins.arrived(level, new ChunkPos(ReadChunk.X, ReadChunk.Z));
            BlockPos own = expected.iterator().next();
            put(chunk, own, Blocks.GOLD_ORE);
            LateVeins.place(level);
            assertTrue(chunk.getBlockState(own).is(Blocks.GOLD_ORE), "the chunk's own ore");
            assertEquals(expected.size() - 1, ores(chunk).size());
            assertEquals(0, veins.blocks());
            fresh();
        }
    }

    /** One block that cannot be set does not cost the vein its others. */
    @Test
    void oneBadBlockDoesNotStopTheVein() {
        var set = new java.util.ArrayList<BlockPos>();
        var ore = new LateVeins.Ore() {
            @Override
            public void place(net.minecraft.server.level.ServerLevel in, BlockPos pos) {
                if (pos.getY() == 11) throw new IllegalStateException("the test's");
                set.add(pos);
            }

            @Override
            public net.minecraft.nbt.CompoundTag save() {
                return null;
            }
        };
        for (int y = 10; y < 14; y++) LateVeins.add(level, new BlockPos(X, y, Z), ore);
        assertEquals(4, veins.blocks());
        LateVeins.arrived(level, new ChunkPos(ReadChunk.X, ReadChunk.Z));
        LateVeins.place(level);
        assertEquals(java.util.List.of(), set, "not before the chunk is there");
        try {
            chunks.isRead();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        comes();
        assertEquals(java.util.List.of(new BlockPos(X, 10, Z), new BlockPos(X, 12, Z), new BlockPos(X, 13, Z)), set);
    }

    private void savedAndRead() {
        var written = veins.save(new net.minecraft.nbt.CompoundTag(), null).copy();
        int before = veins.blocks();
        veins = LateVeins.load(written, null);
        LateVeins.open(level, veins);
        assertEquals(before, veins.blocks(), "what waited before the world was closed");
        assertEquals(written, veins.save(new net.minecraft.nbt.CompoundTag(), null), "written again without being asked for");
    }

    @Test
    void waitingOreOutlivesTheServer() throws Exception {
        for (Runnable vein : new Runnable[] {this::vein1710, () -> vein1122(null)}) {
            Set<BlockPos> expected = whenLoaded(vein);
            vein.run();
            savedAndRead();
            LevelChunk chunk = chunks.isRead();
            comes();
            assertEquals(expected, ores(chunk));
            fresh();
        }
    }

    /** A mod that makes a generator and a condition for every vein: the list of what it takes is written once, and no vein replaces another. */
    @Test
    void equalOresAreWrittenOnce() throws Exception {
        fresh();
        var stone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
        Set<BlockPos> shape = whenLoaded(() -> vein1122(null));
        for (int i = 0; i < 3; i++) vein1122(s -> s != null && s.getBlock() == stone); // holds the block, so each is an object of its own
        int waiting = veins.blocks();
        var written = veins.save(new net.minecraft.nbt.CompoundTag(), null);
        assertEquals(1, written.getList("ores", net.minecraft.nbt.Tag.TAG_COMPOUND).size());
        assertEquals(3, written.getList("chunks", net.minecraft.nbt.Tag.TAG_COMPOUND).size());
        savedAndRead();
        assertEquals(waiting, veins.blocks());
        LevelChunk chunk = chunks.isRead();
        comes();
        assertEquals(shape, ores(chunk));
    }

    /** A mod's own condition is asked, also after a restart: here it takes dirt alone. */
    @Test
    void theModsOwnConditionDecides() throws Exception {
        var dirt = legacyconnector.v1_12_2.net.minecraft.init.Blocks.DIRT;
        for (boolean plain : new boolean[] {true, false}) for (boolean restart : new boolean[] {false, true}) {
            fresh();
            Set<BlockPos> shape = whenLoaded(() -> vein1122(null));
            vein1122(plain ? legacyconnector.v1_12_2.net.minecraft.block.state.pattern.BlockMatcher.forBlock(dirt) : s -> s != null && s.getBlock() == dirt);
            if (restart) savedAndRead();
            LevelChunk chunk = chunks.isRead();
            BlockPos one = shape.iterator().next();
            put(chunk, one, Blocks.DIRT);
            comes();
            assertEquals(Set.of(one), ores(chunk), "stone is not what it takes" + (restart ? ", after a restart" : ""));
        }
    }
}
