package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** One structure class of a mod whose buildings in a region are recorded, for tests of what populates a mod dimension's chunks. */
public final class BuildingsForTests implements AutoCloseable {
    private static final Identifier TOWER = Identifier.fromNamespaceAndPath("mymod", "tower");
    private final StructureType<LegacyGeneratorStructure> structure = LegacyGeneratorStructure.TYPE;
    private final StructurePieceType piece = LegacyMarkerPiece.TYPE;
    private final LegacyStructureIndex index = new LegacyStructureIndex();
    private final GenRegionForTests region;

    public BuildingsForTests(GenRegionForTests region) {
        this.region = region;
        if (structure == null) LegacyGeneratorStructure.TYPE = () -> LegacyGeneratorStructure.CODEC;
        if (piece == null) LegacyMarkerPiece.TYPE = (context, tag) -> null;
        LegacyStructureClasses.known(Map.of(BuildingsForTests.class.getName(), TOWER));
        LegacyStructureIndex.open(region.getLevel(), index);
    }

    /** The mod's class builds a cube of four blocks from this corner on; it says so as the loader has it say. */
    public void build(int x, int y, int z) {
        LegacyDimensionStructures.enter(this);
        for (int i = 0; i < 64; i++) InPlaceStructureGuard.allowWrite(region, new BlockPos(x + (i & 3), y + (i >> 2 & 3), z + (i >> 4)), Blocks.BRICKS.defaultBlockState());
        LegacyDimensionStructures.exit(this);
    }

    /** {@code x z} of the building nearest to the origin, or null. */
    public String found() {
        long at = index.nearest(TOWER, 0, 0);
        return at == Long.MIN_VALUE ? null : BlockPos.getX(at) + " " + BlockPos.getZ(at);
    }

    @Override
    public void close() {
        LegacyGeneratorStructure.TYPE = structure;
        LegacyMarkerPiece.TYPE = piece;
        LegacyStructureClasses.known(Map.of());
    }
}
