package org.kylepitcock.legacyconnector.v1_18_2.world.structure;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Minecraft 1.18.2's {@code JigsawPlacement.addPieces(context, factory, pos, expansionHack, projectToHeightmap)}: assembles a jigsaw structure from the
 * configuration's start pool. The assembly is 1.21.1's ({@code JigsawPlacement.addPieces} of the generation context), with 1.18.2's parameters
 * (80 blocks from the start, no pool aliases, no padding) and 1.18.2's check that the start lies in one of the structure's biomes. The piece factory
 * is not used: 1.21.1 assembles vanilla pool pieces (a mod's own piece class for jigsaw pieces is not made).
 */
public final class JigsawPlacement1182 {
    private JigsawPlacement1182() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");
    private static volatile boolean warnedNoContext;
    private static final java.util.Set<String> MISSING_POOLS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static boolean hasPool(Holder<?> pool) {
        try {
            return pool != null && pool.isBound() && pool.value() != null;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /** 1.18.2's {@code JigsawPlacement.PieceFactory}. */
    @FunctionalInterface
    public interface PieceFactory {
        PoolElementStructurePiece create(StructureTemplateManager manager, StructurePoolElement element, BlockPos pos, int groundLevelDelta, Rotation rotation,
                BoundingBox box);
    }

    public static <C extends FeatureConfiguration> Optional<PieceGenerator1182<C>> addPieces(PieceGeneratorSupplier1182.Context<C> context, PieceFactory factory,
            BlockPos pos, boolean expansionHack, boolean projectToHeightmap) {
        Structure.GenerationContext generation = context.generation();
        if (generation == null) {
            if (!warnedNoContext) {
                warnedNoContext = true;
                LOG.warn("Legacy Connector: a 1.18.2 jigsaw structure was assembled outside world generation; it is left out");
            }
            return Optional.empty();
        }
        if (!(context.config() instanceof JigsawConfiguration1182 config)) {
            throw new IllegalArgumentException("Legacy Connector: JigsawPlacement.addPieces needs a JigsawConfiguration, got " + context.config());
        }
        if (!hasPool(config.startPool())) {
            // the start pool was left out of the data (reported when the data loaded): the structure places nothing, the chunk goes on
            if (MISSING_POOLS.add(String.valueOf(config.startPool()))) {
                LOG.warn("Legacy Connector: a 1.16-1.18 jigsaw structure's start pool {} is not loaded; that structure places nothing", config.startPool());
            }
            return Optional.empty();
        }
        Optional<Structure.GenerationStub> stub = JigsawPlacement.addPieces(generation, config.startPool(), Optional.empty(), config.maxDepth(), pos, expansionHack,
                projectToHeightmap ? Optional.of(Heightmap.Types.WORLD_SURFACE_WG) : Optional.empty(), 80, PoolAliasLookup.EMPTY, DimensionPadding.ZERO,
                LiquidSettings.APPLY_WATERLOGGING);
        if (stub.isEmpty()) return Optional.empty();
        BlockPos start = stub.get().position();
        Holder<Biome> biome = generation.biomeSource().getNoiseBiome(QuartPos.fromBlock(start.getX()), QuartPos.fromBlock(start.getY()),
                QuartPos.fromBlock(start.getZ()), generation.randomState().sampler());
        if (!context.validBiome().test(biome)) return Optional.empty();
        Structure.GenerationStub found = stub.get();
        return Optional.of((builder, pieces) -> found.generator()
                .ifLeft(fill -> fill.accept(builder))
                .ifRight(built -> built.build().pieces().forEach(builder::addPiece)));
    }
}
