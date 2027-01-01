package org.kylebeep.legacyconnector.v1_18_2.world.structure;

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
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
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
 * (80 blocks from the start, no pool aliases, no padding) and 1.18.2's check that the start lies in one of the structure's biomes. 1.21.1 makes
 * every piece a vanilla {@link PoolElementStructurePiece}; each is then made again through the mod's piece factory ({@link #throughFactory}), so a mod's
 * own piece class places and saves its pieces as it did under 1.18.2.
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
        return addPieces(context, factory, pos, expansionHack, projectToHeightmap, true);
    }

    /**
     * As above; {@code biomeAtStart} says whether the biome where the start piece lies is asked. 1.18 to 1.18.2 asked it here. 1.16 and 1.17 asked the biome of the
     * chunk before the start was made, and their {@code addPieces} none: a start deep in the ground, where 1.21.1 may have a cave biome, got its pieces all
     * the same.
     */
    public static <C extends FeatureConfiguration> Optional<PieceGenerator1182<C>> addPieces(PieceGeneratorSupplier1182.Context<C> context, PieceFactory factory,
            BlockPos pos, boolean expansionHack, boolean projectToHeightmap, boolean biomeAtStart) {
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
        if (biomeAtStart && !context.validBiome().test(biomeAt(generation, stub.get().position()))) return Optional.empty();
        Structure.GenerationStub found = stub.get();
        StructureTemplateManager templates = generation.structureTemplateManager();
        return Optional.of((builder, pieces) -> {
            StructurePiecesBuilder made = found.generator().map(fill -> {
                StructurePiecesBuilder filled = new StructurePiecesBuilder();
                fill.accept(filled);
                return filled;
            }, built -> built);
            for (StructurePiece piece : made.build().pieces()) builder.addPiece(throughFactory(piece, factory, templates));
        });
    }

    private static Holder<Biome> biomeAt(Structure.GenerationContext generation, BlockPos at) {
        return generation.biomeSource().getNoiseBiome(QuartPos.fromBlock(at.getX()), QuartPos.fromBlock(at.getY()), QuartPos.fromBlock(at.getZ()),
                generation.randomState().sampler());
    }

    /**
     * The piece the mod's factory makes for a pool piece 1.21.1 assembled: the factory is called with the piece's element, position, ground level delta,
     * rotation and box (as 1.16-1.18's assembly called it), and the junctions found so far are carried over. A factory that makes plain
     * {@link PoolElementStructurePiece}s (vanilla's) keeps the assembled piece; any other piece is returned as is.
     */
    public static StructurePiece throughFactory(StructurePiece piece, PieceFactory factory, StructureTemplateManager templates) {
        if (factory == null || !(piece instanceof PoolElementStructurePiece pool) || piece.getClass() != PoolElementStructurePiece.class) return piece;
        PoolElementStructurePiece made = factory.create(templates, pool.getElement(), pool.getPosition(), pool.getGroundLevelDelta(), pool.getRotation(),
                pool.getBoundingBox());
        if (made == null || made.getClass() == PoolElementStructurePiece.class) return piece;
        for (JigsawJunction junction : pool.getJunctions()) made.addJunction(junction);
        return made;
    }

    /**
     * 1.18.2's {@code addPieces(registries, start, depth, factory, generator, templates, pieces, random, level)}: the jigsaw pieces around a start piece the mod
     * placed itself are added to {@code pieces}. 1.21.1 makes the pieces itself, so {@code factory} is not used.
     */
    public static void addPieces(net.minecraft.core.RegistryAccess registries, PoolElementStructurePiece start, int maxDepth, PieceFactory factory,
            net.minecraft.world.level.chunk.ChunkGenerator generator, StructureTemplateManager templates, java.util.List<PoolElementStructurePiece> pieces,
            java.util.Random random, net.minecraft.world.level.LevelHeightAccessor level) {
        JigsawPlacement.addPieces(Generators1182.randomState(generator), maxDepth, false, generator, templates, level,
                org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random),
                registries.registryOrThrow(net.minecraft.core.registries.Registries.TEMPLATE_POOL), start, pieces,
                net.minecraft.world.phys.shapes.Shapes.INFINITY, PoolAliasLookup.EMPTY, LiquidSettings.APPLY_WATERLOGGING);
    }
}
