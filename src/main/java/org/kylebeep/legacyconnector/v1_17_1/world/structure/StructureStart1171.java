package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * Minecraft 1.17.1's {@code StructureStart}: a mod's start adds the structure's pieces in {@link #generatePieces}. 1.18 replaced it by the piece
 * generator (1.21.1's {@code StructureStart} is the placed result and final); this stand-in is what a 1.17 mod extends, run by {@link StructureFeature1171}
 * when a chunk starts the structure. A start the world hands back (locate, structure queries) is 1.21.1's, not this class; the 1.16 queries that answer a
 * start get a view of it ({@link #of}).
 * <p>Minecraft 1.16.5's start (forward stage A1) is the same class with a chunk given as two coordinates, a bounding box a start computes itself
 * ({@link #calculateBoundingBox}) and {@link #generatePieces(RegistryAccess, ChunkGenerator, StructureTemplateManager, int, int, Biome, FeatureConfiguration)}
 * without the level: the 1.16 members are here too, and the 1.17 piece generation calls the 1.16 one a 1.16 start overrides.
 */
public abstract class StructureStart1171<C extends FeatureConfiguration> implements StructurePieceAccessor {
    protected final List<StructurePiece> pieces = new ArrayList<>();
    protected final WorldgenRandom random;
    private final StructureFeature1171<C> feature;
    private final ChunkPos chunkPos;
    private int references;
    /**
     * Up to 1.16 the start's box itself: the constructor's, then what {@link #calculateBoundingBox} or the start's own code makes it. In 1.17 the box last
     * worked out ({@code cachedBoundingBox}); null until then.
     */
    protected BoundingBox boundingBox;
    /** The start was made with a box of its own (up to 1.16): the box is the field, not what the pieces would give. */
    private boolean ownBox;
    /** 1.14's biome field. */
    protected Biome biome;
    /** The pieces are placed already: this start is asked for what it does beside them ({@link #afterPlace}). */
    private boolean placed;

    /** 1.16's {@code StructureStart.INVALID_START}: what the 1.16 queries answered when no start is there. */
    public static final StructureStart1171<?> INVALID_START = new StructureStart1171<FeatureConfiguration>(null, 0, 0, Misc1165.unknownBox(), 0, 0L) {
        @Override
        public boolean isValid() {
            return false;
        }
    };

    /** 1.16's constructor: the chunk as two coordinates and the start's first bounding box. */
    public StructureStart1171(StructureFeature1171<C> feature, int chunkX, int chunkZ, BoundingBox box, int references, long seed) {
        this(feature, new ChunkPos(chunkX, chunkZ), references, seed);
        this.boundingBox = box;
        this.ownBox = true;
    }

    /** 1.14's constructor, which also took the biome. */
    public StructureStart1171(StructureFeature1171<C> feature, int chunkX, int chunkZ, Biome biome, BoundingBox box, int references, long seed) {
        this(feature, chunkX, chunkZ, box, references, seed);
        this.biome = biome;
    }

    public StructureStart1171(StructureFeature1171<C> feature, ChunkPos chunkPos, int references, long seed) {
        this.feature = feature;
        this.chunkPos = chunkPos;
        this.references = references;
        this.random = new WorldgenRandom(new LegacyRandomSource(0L));
        this.random.setLargeFeatureSeed(seed, chunkPos.x, chunkPos.z);
    }

    /** 1.17's piece generation (a 1.17 start overrides it); a 1.16 start overrides the 1.16 form, which this calls. */
    public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, ChunkPos chunk, Biome biome,
            C config, LevelHeightAccessor level) {
        generatePieces(registries, generator, templates, chunk.x, chunk.z, biome, config);
    }

    /** 1.16's piece generation (no level; the chunk as two coordinates). */
    public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int chunkX, int chunkZ, Biome biome,
            C config) {
        generatePieces(generator, templates, chunkX, chunkZ, biome);
    }

    /** 1.14 and 1.15's piece generation (no registries and no configuration). */
    public void generatePieces(ChunkGenerator generator, StructureTemplateManager templates, int chunkX, int chunkZ, Biome biome) {
    }

    @Override
    public void addPiece(StructurePiece piece) {
        pieces.add(piece);
    }

    @Override
    public StructurePiece findCollisionPiece(BoundingBox box) {
        return StructurePiece.findCollisionPiece(pieces, box);
    }

    public BoundingBox getBoundingBox() {
        return ownBox ? boundingBox : (boundingBox = createBoundingBox());
    }

    /** 1.17's hook for the box (a start with terrain adaption answers {@code super.createBoundingBox().inflate(12)}). */
    protected BoundingBox createBoundingBox() {
        return BoundingBox.encapsulatingBoxes(pieces.stream().map(StructurePiece::getBoundingBox)::iterator)
                .orElseGet(() -> new BoundingBox(chunkPos.getMinBlockX(), 0, chunkPos.getMinBlockZ(), chunkPos.getMaxBlockX(), 0, chunkPos.getMaxBlockZ()));
    }

    /** 1.16: the start's box becomes the box around its pieces, the empty one without pieces. */
    protected void calculateBoundingBox() {
        if (!ownBox) {
            this.boundingBox = createBoundingBox();
            return;
        }
        this.boundingBox = Misc1165.unknownBox();
        for (StructurePiece piece : pieces) this.boundingBox.encapsulate(piece.getBoundingBox());
    }

    public int getChunkX() {
        return chunkPos.x;
    }

    public int getChunkZ() {
        return chunkPos.z;
    }

    public boolean canBeReferenced() {
        return getReferences() < getMaxReferences();
    }

    public void addReference() {
        ++references;
    }

    protected int getMaxReferences() {
        return 1;
    }

    /**
     * 1.16's {@code placeInChunk(level, structures, generator, random, box, chunk)}: the pieces inside {@code box} place their blocks. The game places a
     * start through 1.21.1's start made from these pieces; this is for a mod that calls it itself.
     */
    public void placeInChunk(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, Random random, BoundingBox box, ChunkPos chunk) {
        synchronized (pieces) {
            if (placed || pieces.isEmpty()) return;
            BoundingBox first = pieces.get(0).getBoundingBox();
            BlockPos center = first.getCenter();
            BlockPos reference = new BlockPos(center.getX(), first.minY(), center.getZ());
            var source = Random1182.source(random);
            for (StructurePiece piece : pieces) {
                if (piece.getBoundingBox().intersects(box)) piece.postProcess(level, structures, generator, source, box, chunk, reference);
            }
            if (ownBox) calculateBoundingBox();
        }
    }

    /** 1.15's placement. */
    public void postProcess(net.minecraft.world.level.LevelAccessor level, ChunkGenerator generator, Random random, BoundingBox box, ChunkPos chunk) {
        if (placed) return;
        placeInChunk(org.kylebeep.legacyconnector.v1_15_2.migrate.Misc1152.genLevel(level),
                org.kylebeep.legacyconnector.v1_15_2.migrate.Structures1152.structures(level), generator, random, box, chunk);
    }

    /** 1.14's placement. */
    public void postProcess(net.minecraft.world.level.LevelAccessor level, Random random, BoundingBox box, ChunkPos chunk) {
        if (placed) return;
        WorldGenLevel region = org.kylebeep.legacyconnector.v1_15_2.migrate.Misc1152.genLevel(level);
        placeInChunk(region, org.kylebeep.legacyconnector.v1_15_2.migrate.Structures1152.structures(level),
                region.getLevel().getChunkSource().getGenerator(), random, box, chunk);
    }

    /** Whether a start class places more than its pieces: it overrides one of the placement methods of 1.14 to 1.17. */
    static boolean overridesPlacement(Class<?> type) {
        for (Class<?> c = type; c != null && c != StructureStart1171.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> m.returns(void.class)
                    && (m.name().equals("placeInChunk") && m.count() == 6 && m.takes(0, WorldGenLevel.class)
                    || m.name().equals("postProcess") && m.count() >= 4 && m.takes(0, net.minecraft.world.level.LevelAccessor.class)))) return true;
        }
        return false;
    }

    /** Asks a start that overrides a placement method, after the game placed its pieces in the chunk ({@link StructureFeature1171#getPostPlacementProcessor}). */
    void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, net.minecraft.util.RandomSource source, BoundingBox box,
            ChunkPos chunk, List<StructurePiece> placedPieces) {
        pieces.clear();
        pieces.addAll(placedPieces);
        calculateBoundingBox();
        placed = true;
        Random random = Random1182.random(source);
        // one of the three is overridden; the others, and the super call of that one, do nothing
        placeInChunk(level, structures, generator, random, box, chunk);
        postProcess(level, generator, random, box, chunk);
        postProcess(level, random, box, chunk);
    }

    /** 1.16's {@code moveBelowSeaLevel(seaLevel, random, offset)} (a world starting at y 0). */
    protected void moveBelowSeaLevel(int seaLevel, Random random, int offset) {
        moveBelowSeaLevel(seaLevel, 0, random, offset);
    }

    public List<StructurePiece> getPieces() {
        return pieces;
    }

    public ChunkPos getChunkPos() {
        return chunkPos;
    }

    /** 1.16's {@code createTag(chunkX, chunkZ)}: what a chunk saved of a start. */
    public net.minecraft.nbt.CompoundTag createTag(int chunkX, int chunkZ) {
        var tag = new net.minecraft.nbt.CompoundTag();
        if (!isValid()) {
            tag.putString("id", "INVALID");
            return tag;
        }
        tag.putString("id", String.valueOf(net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_TYPE.getKey(getFeature())));
        tag.putInt("ChunkX", chunkX);
        tag.putInt("ChunkZ", chunkZ);
        tag.putInt("references", getReferences());
        tag.put("BB", org.kylebeep.legacyconnector.v1_16_5.world.Structures1165.createTag(getBoundingBox()));
        var children = new net.minecraft.nbt.ListTag();
        for (StructurePiece piece : getPieces()) children.add(org.kylebeep.legacyconnector.v1_16_5.world.Structures1165.createTag(piece));
        tag.put("Children", children);
        return tag;
    }

    public StructureFeature1171<C> getFeature() {
        return feature;
    }

    public int getReferences() {
        return references;
    }

    public boolean isValid() {
        return !pieces.isEmpty();
    }

    /** The configured structure (a 1.21.1 structure) whose {@code generate} made this start, when known. */
    private net.minecraft.world.level.levelgen.structure.Structure lc$generatedBy;

    static void generatedBy(StructureStart1171<?> start, net.minecraft.world.level.levelgen.structure.Structure structure) {
        if (start != null && start != INVALID_START) start.lc$generatedBy = structure;
    }

    /** The 1.21.1 structure this start is one of: the one it views, or the configured structure that generated it; null when unknown. */
    public net.minecraft.world.level.levelgen.structure.Structure structure() {
        return this instanceof View<?> view ? view.start.getStructure() : lc$generatedBy;
    }

    /**
     * This start as a start the world holds (1.16's chunks stored the start a mod gave them): the start it views, else a new 1.21.1 start of
     * {@code structure} with its pieces and references; 1.21.1's empty start for an invalid one.
     */
    public net.minecraft.world.level.levelgen.structure.StructureStart toModern(net.minecraft.world.level.levelgen.structure.Structure structure) {
        if (this instanceof View<?> view) return view.start;
        if (!isValid() || structure == null) return net.minecraft.world.level.levelgen.structure.StructureStart.INVALID_START;
        return new net.minecraft.world.level.levelgen.structure.StructureStart(structure, getChunkPos(), getReferences(),
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.copyOf(getPieces())));
    }

    /** A 1.21.1 start the world holds, seen as a 1.16/1.17 start of {@code feature} (its pieces, box and references); null for none. */
    public static <C extends FeatureConfiguration> StructureStart1171<C> of(net.minecraft.world.level.levelgen.structure.StructureStart start, StructureFeature1171<C> feature) {
        if (start == null || !start.isValid()) return null;
        return new View<>(start, feature);
    }

    /** A view of a start of the world. */
    static final class View<C extends FeatureConfiguration> extends StructureStart1171<C> {
        private final net.minecraft.world.level.levelgen.structure.StructureStart start;

        View(net.minecraft.world.level.levelgen.structure.StructureStart start, StructureFeature1171<C> feature) {
            super(feature, start.getChunkPos(), start.getReferences(), 0L);
            this.start = start;
            this.pieces.addAll(start.getPieces());
            this.boundingBox = start.getBoundingBox();
        }

        @Override
        public BoundingBox getBoundingBox() {
            return start.getBoundingBox();
        }

        @Override
        public int getReferences() {
            return start.getReferences();
        }

        @Override
        public boolean canBeReferenced() {
            return start.canBeReferenced();
        }

        @Override
        public void addReference() {
            start.addReference();
        }

        /** The 1.21.1 start this view stands for. */
        net.minecraft.world.level.levelgen.structure.StructureStart start() {
            return start;
        }
    }

    public BlockPos getLocatePos() {
        return new BlockPos(chunkPos.getMinBlockX(), 0, chunkPos.getMinBlockZ());
    }

    /** 1.17: moves every piece down so the structure's top lies at least {@code offset} below sea level (mineshafts, monuments). */
    protected void moveBelowSeaLevel(int seaLevel, int minY, Random random, int offset) {
        int top = seaLevel - offset;
        BoundingBox box = ownBox ? boundingBox : getBoundingBox();
        int y = box.getYSpan() + minY + 1;
        if (y < top) y += random.nextInt(top - y);
        offsetPiecesVertically(y - box.maxY());
    }

    /** 1.17: moves every piece to a random height between {@code minY} and {@code maxY}. */
    protected void moveInsideHeights(Random random, int minY, int maxY) {
        BoundingBox box = ownBox ? boundingBox : getBoundingBox();
        int room = maxY - minY + 1 - box.getYSpan();
        int y = room > 1 ? minY + random.nextInt(room) : minY;
        offsetPiecesVertically(y - box.minY());
    }

    protected void offsetPiecesVertically(int dy) {
        if (ownBox) boundingBox.move(0, dy, 0);
        for (StructurePiece piece : pieces) piece.move(0, dy, 0);
    }
}
