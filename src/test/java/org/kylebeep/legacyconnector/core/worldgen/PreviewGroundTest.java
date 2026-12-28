package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Throwaway land a structure left alone is used again, land it placed anything in is not. */
class PreviewGroundTest {
    private static final ChunkPos POS = new ChunkPos(60_000, 60_000);

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    static PreviewGround ground() {
        var biomes = new net.minecraft.core.MappedRegistry<Biome>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        Biome plains = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value();
        Holder<Biome> biome = biomes.register(Biomes.PLAINS, plains, net.minecraft.core.RegistrationInfo.BUILT_IN);
        return new PreviewGround(LevelHeightAccessor.create(-64, 384), y -> (y >= 64 ? Blocks.AIR : y >= 48 ? Blocks.SAND : Blocks.STONE).defaultBlockState(), biome, biomes);
    }

    private static BlockPos at(int y) {
        return POS.getBlockAt(8, y, 8);
    }

    @Test
    void landThatWasOnlyLookedAtIsUsedAgain() {
        var ground = ground();
        ProtoChunk chunk = ground.take(POS);
        assertEquals(Blocks.AIR.defaultBlockState(), chunk.getBlockState(at(64)));
        assertEquals(Blocks.SAND.defaultBlockState(), chunk.getBlockState(at(63)));
        assertEquals(Blocks.STONE.defaultBlockState(), chunk.getBlockState(at(47)));
        assertEquals(63, chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, 8, 8));
        assertNotSame(chunk, ground.take(POS), "one chunk is not lent twice");
        ground.giveBack(chunk);
        assertSame(chunk, ground.take(POS));
    }

    @Test
    void landWithABlockIsNotEvenWhenTheBlockIsGoneAgain() {
        var ground = ground();
        ProtoChunk chunk = ground.take(POS);
        chunk.setBlockState(at(70), Blocks.STONE.defaultBlockState(), false ? 64 : 0);
        chunk.setBlockState(at(70), Blocks.AIR.defaultBlockState(), false ? 64 : 0);
        ground.giveBack(chunk);
        ProtoChunk next = ground.take(POS);
        assertNotSame(chunk, next);
        next.setBlockEntity(new ChestBlockEntity(at(64), Blocks.CHEST.defaultBlockState()));
        ground.giveBack(next);
        assertNotSame(next, ground.take(POS));
    }
}
