package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ChunkWrites1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aChunkStillFillingItsTerrainIsNotWritten() {
        MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.core.Registry.register(biomes, net.minecraft.world.level.biome.Biomes.PLAINS,
                net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME)
                        .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).value());
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null);
        BlockPos pos = new BlockPos(3, 70, 3);
        BlockPos solid = new BlockPos(4, 40, 4);
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        assertNull(ChunkWrites1165.setBlockState(chunk, pos, Blocks.COBBLESTONE.defaultBlockState(), false));
        assertNull(ChunkWrites1165.setBlockState(chunk, solid, Blocks.COBBLESTONE.defaultBlockState(), false));
        assertEquals(Blocks.AIR, chunk.getBlockState(pos).getBlock(), "queued, not written, before the noise step");
        // the noise fill: terrain below y 64, air above
        chunk.setBlockState(solid, Blocks.STONE.defaultBlockState(), false ? 64 : 0);
        assertEquals(1, ChunkWrites1165.terrainFilled(chunk));
        assertEquals(Blocks.COBBLESTONE, chunk.getBlockState(pos).getBlock(), "where the terrain left air, the mod's block stays (1.16's fill kept it)");
        assertEquals(Blocks.STONE, chunk.getBlockState(solid).getBlock(), "where the terrain is solid, the terrain wins (1.16's fill overwrote it)");
        // after the fill, before the status is recorded: written straight away
        BlockPos late = new BlockPos(5, 80, 5);
        ChunkWrites1165.setBlockState(chunk, late, Blocks.GLASS.defaultBlockState(), false);
        assertEquals(Blocks.GLASS, chunk.getBlockState(late).getBlock(), "a write after the fill goes straight in");
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        ChunkWrites1165.setBlockState(chunk, pos, Blocks.STONE.defaultBlockState(), false);
        assertEquals(Blocks.STONE, chunk.getBlockState(pos).getBlock(), "written once the terrain is there");
    }
}
