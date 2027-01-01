package legacyconnector.v1_7_10.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The light in a world a mod makes itself (Gadomancy's FakeWorld), with no level behind it: 1.7.10's rules over what the world overrides. */
class OwnWorldLight1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Own extends World {
        Own() {
            super(null, "own", null, WorldProvider.mcc$forLevel(net.minecraft.world.level.Level.OVERWORLD, true, false), null);
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return Blocks.air;
        }
    }

    @Test
    void theWorldsOwnBrightnessIsDrawn() {
        var world = new Own() {
            @Override
            public int getSkyBlockTypeBrightness(EnumSkyBlock type, int x, int y, int z) {
                return type == EnumSkyBlock.Sky ? 12 : 3;
            }
        };
        assertEquals(12 << 20 | 3 << 4, world.getLightBrightnessForSkyBlocks(1, 64, 1, 0));
        assertEquals(12 << 20 | 7 << 4, world.getLightBrightnessForSkyBlocks(1, 64, 1, 7));
    }

    @Test
    void withoutAChunkEachKindHasItsDefault() {
        var world = new Own();
        assertEquals(15 << 20, world.getLightBrightnessForSkyBlocks(1, 64, 1, 0));
        assertEquals(15, world.getSavedLightValue(EnumSkyBlock.Sky, 1, 300, 1));
        assertEquals(0, world.getSavedLightValue(EnumSkyBlock.Block, 1, -4, 1));
        assertEquals(0, world.getBlockLightValue(1, 64, 1)); // 1.7.10's EmptyChunk
        assertFalse(world.canBlockSeeTheSky(1, 64, 1));
    }

    @Test
    void aChunkOfTheWorldIsAskedOnce() {
        var world = new Own() {
            private Chunk chunk;

            @Override
            public boolean chunkExists(int x, int z) {
                return true;
            }

            @Override
            public Chunk getChunkFromChunkCoords(int x, int z) {
                if (chunk == null) chunk = new Chunk(this, x, z);
                return chunk;
            }
        };
        assertEquals(15 << 20, world.getLightBrightnessForSkyBlocks(1, 64, 1, 0));
        assertEquals(15, world.getBlockLightValue(1, 64, 1));
        assertEquals(World.mcc$get$provider(world).lightBrightnessTable[15], world.getLightBrightness(1, 64, 1));
    }
}
