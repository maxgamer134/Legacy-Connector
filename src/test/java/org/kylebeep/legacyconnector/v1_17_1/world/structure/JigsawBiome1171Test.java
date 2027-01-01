package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.data.worldgen.Pools;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.world.Structures1165;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.PieceGeneratorSupplier1182;

/**
 * 1.16's and 1.17's jigsaw assembly asks no biome (the feature asked the chunk's before): a start that lies where 1.21.1 has another biome, a cave's, gets its
 * pieces. 1.18 began to ask there.
 */
class JigsawBiome1171Test {
    private static HolderLookup.Provider vanilla;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        vanilla = VanillaRegistries.createLookup();
    }

    /** One block, no connectors. */
    private static final class Cell extends StructurePoolElement {
        Cell() {
            super(StructureTemplatePool.Projection.RIGID);
        }

        @Override
        public Vec3i getSize(StructureTemplateManager templates, Rotation rotation) {
            return new Vec3i(1, 1, 1);
        }

        @Override
        public List<StructureTemplate.StructureBlockInfo> getShuffledJigsawBlocks(StructureTemplateManager templates, BlockPos pos, Rotation rotation, RandomSource random) {
            return List.of();
        }

        @Override
        public BoundingBox getBoundingBox(StructureTemplateManager templates, BlockPos pos, Rotation rotation) {
            return new BoundingBox(pos);
        }

        @Override
        public boolean place(StructureTemplateManager templates, WorldGenLevel level, StructureManager structures, ChunkGenerator generator, BlockPos pos, BlockPos pivot,
                Rotation rotation, BoundingBox box, RandomSource random, LiquidSettings liquid, boolean keepJigsaws) {
            return true;
        }

        @Override
        public StructurePoolElementType<?> getType() {
            return StructurePoolElementType.EMPTY;
        }
    }

    private static PieceGeneratorSupplier1182.Context<JigsawConfiguration1182> context(Predicate<Holder<Biome>> allowed) {
        MappedRegistry<StructureTemplatePool> pools = new MappedRegistry<>(Registries.TEMPLATE_POOL, com.mojang.serialization.Lifecycle.stable());
        Holder<StructureTemplatePool> empty = Registry.registerForHolder(pools, Pools.EMPTY, new StructureTemplatePool(Holder.direct(null), List.of()));
        StructureTemplatePool start = new StructureTemplatePool(empty, List.of(Pair.of(new Cell(), 1)));
        RegistryAccess access = new RegistryAccess.ImmutableRegistryAccess(List.of(pools));
        var source = new FixedBiomeSource(vanilla.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.DEEP_DARK));
        var settings = vanilla.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        ChunkGenerator generator = new NoiseBasedChunkGenerator(source, settings);
        LevelHeightAccessor heights = LevelHeightAccessor.create(-64, 384);
        ChunkPos chunk = new ChunkPos(2, 3);
        var generation = new Structure.GenerationContext(access, generator, source, RandomState.create(settings.value(), vanilla.lookupOrThrow(Registries.NOISE), 5L), null, 5L, chunk,
                heights, allowed);
        return new PieceGeneratorSupplier1182.Context<>(generator, source, 5L, chunk, new JigsawConfiguration1182(Holder.direct(start), 3), heights, allowed, null, access,
                generation);
    }

    private static List<StructurePiece> assembled(Predicate<Holder<Biome>> allowed) {
        var context = context(allowed);
        List<StructurePiece> pieces = new ArrayList<>();
        StructureFeature1171.CURRENT.set(context);
        try {
            Structures1165.addPieces(context.registryAccess(), context.config(), PoolElementStructurePieces::make, context.chunkGenerator(), null, new BlockPos(32, 20, 48), pieces,
                    new Random(1), false, false);
        } finally {
            StructureFeature1171.CURRENT.remove();
        }
        return pieces;
    }

    private static final class PoolElementStructurePieces {
        static PoolElementStructurePiece make(StructureTemplateManager templates, StructurePoolElement element, BlockPos pos, int groundLevelDelta, Rotation rotation,
                BoundingBox box) {
            return new PoolElementStructurePiece(templates, element, pos, groundLevelDelta, rotation, box, LiquidSettings.APPLY_WATERLOGGING);
        }
    }

    @Test
    void aStartInABiomeTheStructureDoesNotNameGetsItsPieces() {
        assertEquals(1, assembled(b -> !b.is(Biomes.DEEP_DARK)).size());
        assertEquals(1, assembled(b -> true).size());
    }

    @Test
    void from118TheBiomeAtTheStartIsAsked() {
        BlockPos at = new BlockPos(32, 20, 48);
        assertTrue(JigsawPlacement1182.addPieces(context(b -> !b.is(Biomes.DEEP_DARK)), PoolElementStructurePieces::make, at, false, false).isEmpty());
        assertTrue(JigsawPlacement1182.addPieces(context(b -> true), PoolElementStructurePieces::make, at, false, false).isPresent());
    }
}
