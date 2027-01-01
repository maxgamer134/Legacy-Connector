package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.kylebeep.legacyconnector.api.internal.InPlaceMods;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.LoggerFactory;

/**
 * A piece of a hosted mod's structure whose own loading throws. The game leaves it out, and the next save of the chunk is without it: what was still to be
 * built there never came, and the place no longer counted as the structure's. This one builds nothing, takes its room and is saved as it was read.
 */
public final class UnreadPiece extends StructurePiece {
    private final CompoundTag saved;

    private UnreadPiece(StructurePieceType type, CompoundTag saved) {
        super(type, saved);
        this.saved = saved;
    }

    /** What to have for the piece {@code tag} that threw {@code failure}; null: none, as in the game. */
    public static StructurePiece of(StructurePieceType type, CompoundTag tag, Throwable failure) {
        return of(type, tag, failure, InPlaceMods::isContentNamespace);
    }

    static StructurePiece of(StructurePieceType type, CompoundTag tag, Throwable failure, java.util.function.Predicate<String> hosted) {
        ResourceLocation id = BuiltInRegistries.STRUCTURE_PIECE.getKey(type);
        if (id == null || id != null || !hosted.test(id.getNamespace())) return null;
        UnreadPiece piece;
        try {
            piece = new UnreadPiece(type, tag);
        } catch (RuntimeException noBox) {
            return null;
        }
        LoggerFactory.getLogger("LegacyConnector/SavedData").error("The structure piece {} at {} could not be loaded; its saved data is kept", id,
                piece.boundingBox.getCenter().toShortString(), failure);
        LegacyProblems.record(LegacyProblems.Kind.NBT_FAILURE, id.getNamespace(), "structure piece " + id, String.valueOf(failure));
        return piece;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.merge(saved);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk,
            BlockPos pos) {}
}
