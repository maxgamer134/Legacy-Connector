package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import java.util.AbstractList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.SequencedPriorityIterator;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.apache.commons.lang3.mutable.MutableObject;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * The jigsaw assembler ({@code JigsawPlacement.Placer}) of a mod of 1.14 to 1.20.1 that runs the assembly itself: vanilla's {@code addPieces} copied into the
 * mod, with the game's assembler opened by an access transformer. It is 1.21.1's assembler with what the old ones had:
 * <ul>
 *   <li>{@code placing} was a queue the mod filled and emptied; 1.21.1's is an iterator by priority that ends for good once it is empty.</li>
 *   <li>Up to 1.18.2 it had a piece factory. A piece goes through it as it joins the mod's list, and the queue and the junctions found later use that one.</li>
 *   <li>The level's heights came with 1.17 and the noise state with 1.19: earlier calls get the generator's.</li>
 *   <li>{@code boundsTop} (up to 1.17) was only handed on from piece to piece; it reads as 0.</li>
 * </ul>
 */
public final class JigsawPlacer1182 extends JigsawPlacement.Placer {
    private final ChunkGenerator generator;
    private final Pieces made;
    private final Deque<JigsawPlacement.PieceState> queue = new ArrayDeque<>();

    private JigsawPlacer1182(Registry<StructureTemplatePool> pools, int maxDepth, ChunkGenerator generator, StructureTemplateManager templates, Pieces pieces,
            RandomSource random) {
        super(pools, maxDepth, generator, templates, pieces, random);
        this.generator = generator;
        this.made = pieces;
    }

    /** The mod's piece list as the game's assembler sees it: it only adds to it. */
    static final class Pieces extends AbstractList<PoolElementStructurePiece> {
        private final List<Object> target;
        private final JigsawPlacement1182.PieceFactory factory;
        private final StructureTemplateManager templates;
        /** The game's piece to the factory's, for the pieces the factory made otherwise. */
        private final Map<StructurePiece, PoolElementStructurePiece> replaced = new IdentityHashMap<>();

        @SuppressWarnings("unchecked")
        Pieces(List<?> target, JigsawPlacement1182.PieceFactory factory, StructureTemplateManager templates) {
            this.target = (List<Object>) target;
            this.factory = factory;
            this.templates = templates;
        }

        @Override
        public boolean add(PoolElementStructurePiece piece) {
            StructurePiece own = JigsawPlacement1182.throughFactory(piece, factory, templates);
            if (own != piece) replaced.put(piece, (PoolElementStructurePiece) own);
            return target.add(own);
        }

        PoolElementStructurePiece own(PoolElementStructurePiece piece) {
            return replaced.getOrDefault(piece, piece);
        }

        @Override
        public PoolElementStructurePiece get(int index) {
            return (PoolElementStructurePiece) target.get(index);
        }

        @Override
        public int size() {
            return target.size();
        }
    }

    // ------------------------------------------------------------------ constructors

    /** 1.19 to 1.20.1. */
    public static JigsawPlacement.Placer create(Registry<StructureTemplatePool> pools, int maxDepth, ChunkGenerator generator, StructureTemplateManager templates,
            List<?> pieces, RandomSource random) {
        return new JigsawPlacer1182(pools, maxDepth, generator, templates, new Pieces(pieces, null, templates), random);
    }

    /** 1.16 to 1.18.2: with the piece factory. */
    public static JigsawPlacement.Placer create(Registry<StructureTemplatePool> pools, int maxDepth, JigsawPlacement1182.PieceFactory factory,
            ChunkGenerator generator, StructureTemplateManager templates, List<?> pieces, Random random) {
        return new JigsawPlacer1182(pools, maxDepth, generator, templates, new Pieces(pieces, factory, templates), Random1182.source(random));
    }

    /** 1.14 and 1.15: the constructor assembled the whole structure, and nothing is left to place. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static JigsawPlacement.Placer create(Identifier pool, int maxDepth, JigsawPlacement1182.PieceFactory factory, ChunkGenerator generator,
            StructureTemplateManager templates, BlockPos pos, List<?> pieces, Random random) {
        org.kylebeep.legacyconnector.v1_15_2.migrate.Structures1152.addPieces(pool, maxDepth, factory, generator, templates, pos, (List) pieces, random);
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return create(server == null ? null : server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL), maxDepth, factory, generator, templates, pieces, random);
    }

    // ------------------------------------------------------------------ members

    /** {@code placer.placing}. */
    public static Deque<JigsawPlacement.PieceState> placing(JigsawPlacement.Placer placer) {
        return ((JigsawPlacer1182) placer).queue;
    }

    /** 1.19 to 1.20.1's {@code tryPlacingChildren}. */
    public static void tryPlacingChildren(JigsawPlacement.Placer placer, PoolElementStructurePiece piece, MutableObject<VoxelShape> free, int depth,
            boolean expansionHack, LevelHeightAccessor level, RandomState randomState) {
        ((JigsawPlacer1182) placer).expand(piece, free, depth, expansionHack, level, randomState);
    }

    /** 1.18's. */
    public static void tryPlacingChildren(JigsawPlacement.Placer placer, PoolElementStructurePiece piece, MutableObject<VoxelShape> free, int depth,
            boolean expansionHack, LevelHeightAccessor level) {
        tryPlacingChildren(placer, piece, free, depth, expansionHack, level, Generators1182.randomState(((JigsawPlacer1182) placer).generator));
    }

    /** 1.17's. */
    public static void tryPlacingChildren(JigsawPlacement.Placer placer, PoolElementStructurePiece piece, MutableObject<VoxelShape> free, int boundsTop, int depth,
            boolean expansionHack, LevelHeightAccessor level) {
        tryPlacingChildren(placer, piece, free, depth, expansionHack, level);
    }

    /** 1.16's. */
    public static void tryPlacingChildren(JigsawPlacement.Placer placer, PoolElementStructurePiece piece, MutableObject<VoxelShape> free, int boundsTop, int depth,
            boolean expansionHack) {
        ChunkGenerator generator = ((JigsawPlacer1182) placer).generator;
        tryPlacingChildren(placer, piece, free, depth, expansionHack, LevelHeightAccessor.create(generator.getMinY(), generator.getGenDepth()));
    }

    /** {@code state.boundsTop} up to 1.17. */
    public static int boundsTop(JigsawPlacement.PieceState state) {
        return 0;
    }

    private void expand(PoolElementStructurePiece piece, MutableObject<VoxelShape> free, int depth, boolean expansionHack, LevelHeightAccessor level,
            RandomState randomState) {
        placing = new SequencedPriorityIterator<>();
        tryPlacingChildren(piece, free, depth, expansionHack, level, randomState, PoolAliasLookup.EMPTY, LiquidSettings.APPLY_WATERLOGGING);
        drain();
    }

    /** The children found go to the mod's queue, as the pieces the factory made. */
    void drain() {
        while (placing.hasNext()) {
            JigsawPlacement.PieceState state = placing.next();
            PoolElementStructurePiece own = made.own(state.piece());
            queue.addLast(own == state.piece() ? state : new JigsawPlacement.PieceState(own, state.free(), state.depth()));
        }
    }
}
