package legacyconnector.v1_7_10.net.minecraft.world.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Random;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Broken1710;
import testmod1710.Landed1710;

/** The ice of new land: 1.7.10 asked the world for each column, which asks its provider, not the biome at the chunk's corner. */
class NewLandIce1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class OnlyIce {
        @SubscribeEvent
        public void onPopulate(PopulateChunkEvent.Populate event) {
            if (event.type != PopulateChunkEvent.Populate.EventType.ICE) event.setResult(Event.Result.DENY);
        }
    }

    private static final class Lake extends Broken1710.Yard {
        private final BiomeGenBase biome = new Landed1710.Meadow();

        @Override
        public Block getBlock(int x, int y, int z) {
            return blocks.getOrDefault(java.util.List.of(x, y, z), y < 64 ? Blocks.water : Blocks.air);
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int x, int z) {
            return biome;
        }

        @Override
        public int getPrecipitationHeight(int x, int z) {
            return 64;
        }

        @Override
        public long getSeed() {
            return 5L;
        }

        /** Cold in the west only, whatever the biome says. */
        @Override
        public boolean canBlockFreeze(int x, int y, int z, boolean byWater) {
            assertEquals(63, y);
            assertEquals(false, byWater);
            return x < 16;
        }

        @Override
        public boolean canSnowAt(int x, int y, int z, boolean checkLight) {
            return false;
        }
    }

    @Test
    void eachColumnIsAskedOfTheWorld() throws Exception {
        var world = new Lake();
        var generator = Allocated.of(ChunkProviderGenerate.class);
        Allocated.set(generator, ChunkProviderGenerate.class, "rand", new Random(1));
        Allocated.set(generator, ChunkProviderGenerate.class, "worldObj", world);
        var onlyIce = new OnlyIce();
        MinecraftForge.TERRAIN_GEN_BUS.register(onlyIce);
        try {
            generator.populate(generator, 0, 0);
        } finally {
            MinecraftForge.TERRAIN_GEN_BUS.unregister(onlyIce);
        }
        for (int x = 8; x < 24; x++) {
            for (int z = 8; z < 24; z++) assertSame(x < 16 ? Blocks.ice : Blocks.water, world.getBlock(x, 63, z), x + "," + z);
        }
    }
}
