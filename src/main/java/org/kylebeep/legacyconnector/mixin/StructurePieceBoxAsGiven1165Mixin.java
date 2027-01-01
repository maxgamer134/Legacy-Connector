package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.kylebeep.legacyconnector.v1_16_5.world.Structures1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A piece of a 1.13.2 to 1.16.5 mod read back from a saved chunk has the box it was made with, also one whose top is below its bottom: such a mod counts from
 * its lower edge. Reading it turned the box over, and what was still to be built stood a block lower than what was there. Only a tag that
 * {@link Structures1165#withBox} marked is touched.
 */
@Mixin(StructurePiece.class)
public abstract class StructurePieceBoxAsGiven1165Mixin {
    @Shadow
    protected BoundingBox boundingBox;

    @Inject(method = "<init>(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceType;Lnet/minecraft/nbt/CompoundTag;)V", at = @At("RETURN"))
    private void legacyconnector$boxAsGiven(StructurePieceType type, CompoundTag tag, CallbackInfo ci) {
        BoundingBox own = Structures1165.ownBox(tag);
        if (own != null) this.boundingBox = own;
    }
}
