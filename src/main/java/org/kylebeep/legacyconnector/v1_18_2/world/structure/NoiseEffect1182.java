package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;

/**
 * 1.18.2's {@code NoiseEffect}: how the terrain meets one structure piece (forward stage B). 1.19 made it a setting of the whole structure
 * ({@link TerrainAdjustment}); NeoForge lets a piece choose its own through {@code PieceBeardifierModifier}, which a 1.18.2 piece that chose its effect
 * implements ({@link LegacyNoiseEffectPiece1182}). 1.18.2's beard is 1.19's thin beard.
 */
public enum NoiseEffect1182 {
    NONE(TerrainAdjustment.NONE),
    BURY(TerrainAdjustment.BURY),
    BEARD(TerrainAdjustment.BEARD_THIN);

    private final TerrainAdjustment adjustment;

    NoiseEffect1182(TerrainAdjustment adjustment) {
        this.adjustment = adjustment;
    }

    public TerrainAdjustment adjustment() {
        return adjustment;
    }

    /** {@code piece.getNoiseEffect()} on a piece whose class may not declare it: the piece's own choice, else the game's ({@link #base}). */
    public static NoiseEffect1182 of(StructurePiece piece) {
        return piece instanceof LegacyNoiseEffectPiece1182 own ? own.getNoiseEffect() : base(piece);
    }

    /** {@code super.getNoiseEffect()}: 1.18.2's {@code StructurePiece} answered the beard, a stronghold's pieces are buried. */
    public static NoiseEffect1182 base(StructurePiece piece) {
        for (Class<?> c = piece == null ? null : piece.getClass(); c != null && c != StructurePiece.class; c = c.getSuperclass()) {
            if (c.getName().equals("net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces$StrongholdPiece")) return BURY;
        }
        return BEARD;
    }
}
