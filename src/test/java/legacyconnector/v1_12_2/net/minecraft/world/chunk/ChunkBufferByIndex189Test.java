package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.modprobes.ModProbes;
import org.kylebeep.legacyconnector.testsupport.ModJars;

/** 1.8's chunk asked the buffer by index, so a 1.8 mod's buffer class may override only those accessors; from 1.9.4 on there are none. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ChunkBufferByIndex189Test {
    private static final int AT = 3 << 12 | 5 << 8 | 70;

    @TempDir
    static Path dir;

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static ChunkPrimer buffer(String version, Class<? extends ChunkPrimer> shape) throws Exception {
        ChunkPrimer primer = ModJars.hostedAs(java.nio.file.Files.createTempDirectory(dir, "jar"), "1.12.2", version).get(shape, ChunkPrimer.class)
                .getConstructor().newInstance();
        assertEquals(version.equals("1.12.2") ? "" : version, org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(primer.getClass()),
                "the jar says what it was written for, and nothing when that is what it runs as");
        return primer;
    }

    private static IBlockState[] own(ChunkPrimer primer) throws ReflectiveOperationException {
        return (IBlockState[]) primer.getClass().getField("own").get(primer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.8.9", "1.8.8", "1.8"})
    void theLandOfABufferByIndexIsSeen(String version) throws Exception {
        ChunkPrimer primer = buffer(version, ModProbes.IndexStore.class);
        IBlockState stone = Blocks.STONE.getDefaultState();
        primer.setBlockState(3, 70, 5, stone);
        assertEquals(stone, own(primer)[AT], "what is set by position reaches the mod's own");
        primer.setBlockState(AT + 1, stone);
        assertEquals(stone, primer.getBlockState(3, 71, 5));
        assertTrue(primer.mcc$isSet(3, 70, 5));
        assertTrue(primer.mcc$isSet(3, 71, 5));
        assertFalse(primer.mcc$isSet(5, 70, 3), "a place nobody touched");
        assertEquals(64, new Chunk(null, primer, 0, 0).getTopFilledSegment());
        assertNotEquals(buffer(version, ModProbes.IndexStore.class).mcc$contentHash(), primer.mcc$contentHash());
    }

    /** Every place of a chunk, against the game's own buffer. */
    @Test
    void everyPlaceIsTheSame() throws Exception {
        IBlockState[] kinds = {Blocks.STONE.getDefaultState(), Blocks.DIRT.getDefaultState(), Blocks.WATER.getDefaultState(), Blocks.AIR.getDefaultState()};
        java.util.Random random = new java.util.Random(189);
        ChunkPrimer game = new ChunkPrimer();
        ChunkPrimer mod = buffer("1.8.9", ModProbes.IndexStore.class);
        for (int i = 0; i < 65536; i++) {
            int what = random.nextInt(kinds.length + 1);
            if (what == kinds.length) continue;
            game.setBlockState(i, kinds[what]);
            if ((i & 1) == 0) mod.setBlockState(i, kinds[what]);
            else mod.setBlockState(i >> 12, i & 255, i >> 8 & 15, kinds[what]);
        }
        int solid = 0;
        for (int i = 0; i < 65536; i++) {
            int x = i >> 12, y = i & 255, z = i >> 8 & 15;
            assertEquals(game.getBlockState(x, y, z), mod.getBlockState(x, y, z));
            assertEquals(game.mcc$isSet(x, y, z), mod.mcc$isSet(x, y, z));
            if (mod.mcc$isSet(x, y, z)) solid++;
        }
        assertTrue(solid > 30000, "a test of mostly air says nothing: " + solid);
        assertEquals(game.mcc$contentHash(), mod.mcc$contentHash());
    }

    /** The game's own buffer: both pairs meet, and it is still read the quick way (a field this class does not know of itself counts as a mod's change). */
    @Test
    void theGamesOwnPairStillMeets() throws Exception {
        var rewired = ChunkPrimer.class.getDeclaredField("rewired");
        rewired.setAccessible(true);
        assertFalse(rewired.getBoolean(null));
        ChunkPrimer primer = new ChunkPrimer();
        IBlockState stone = Blocks.STONE.getDefaultState();
        primer.setBlockState(AT, stone);
        assertEquals(stone, primer.getBlockState(3, 70, 5));
        primer.setBlockState(4, 70, 5, stone);
        assertEquals(stone, primer.getBlockState(AT + (1 << 12)));
    }

    /** From 1.9.4 on the game has no accessor by index: a mod's method of that shape is never asked for what is at a position. */
    @ParameterizedTest
    @ValueSource(strings = {"1.9.4", "1.10.2", "1.11.2", "1.12.2"})
    void aLaterModsMethodOfThatShapeIsItsOwn(String version) throws Exception {
        IBlockState stone = Blocks.STONE.getDefaultState();
        ChunkPrimer store = buffer(version, ModProbes.IndexStore.class);
        store.setBlockState(3, 70, 5, stone);
        assertNull(own(store)[AT]);
        assertEquals(stone, store.getBlockState(3, 70, 5));
        ChunkPrimer helpers = buffer(version, ModProbes.IndexHelpers.class);
        helpers.setBlockState(AT, stone);
        assertEquals(stone, helpers.getBlockState(3, 70, 5), "a helper that goes through the position does not go round in a circle");
        assertEquals(stone, helpers.getBlockState(AT));
        assertTrue(helpers.mcc$isSet(3, 70, 5));
    }
}
