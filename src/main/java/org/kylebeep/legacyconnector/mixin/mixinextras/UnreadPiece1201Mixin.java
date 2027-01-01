package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.kylebeep.legacyconnector.core.worldgen.UnreadPiece;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A hosted mod's structure piece that throws while loading stays in the save ({@link UnreadPiece}). */
@Mixin(PiecesContainer.class)
abstract class UnreadPiece1201Mixin {
    @WrapOperation(method = "load", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceType;"
            + "load(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;Lnet/minecraft/nbt/CompoundTag;)"
            + "Lnet/minecraft/world/level/levelgen/structure/StructurePiece;"))
    private static StructurePiece legacyconnector$keepWhatFailed(StructurePieceType type, StructurePieceSerializationContext context, CompoundTag tag,
            Operation<StructurePiece> load) {
        CompoundTag saved = tag.copy();
        try {
            return load.call(type, context, tag);
        } catch (RuntimeException | LinkageError e) {
            StructurePiece kept = UnreadPiece.of(type, saved, e);
            if (kept == null) throw e;
            return kept;
        }
    }
}
