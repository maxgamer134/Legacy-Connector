package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressStructure;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;
import org.kylebeep.legacyconnector.core.worldgen.PieceLayouts;
import org.spongepowered.asm.mixin.Mixin;

/** The game's own strongholds and fortresses take turns with the ones old mods lay out from the same pieces ({@link PieceLayouts}). */
@Mixin({StrongholdStructure.class, NetherFortressStructure.class})
public abstract class PieceLayoutTurnMixin {
    @WrapMethod(method = "generatePieces")
    private static void legacyconnector$oneLayoutAtATime(StructurePiecesBuilder builder, Structure.GenerationContext context, Operation<Void> original) {
        PieceLayouts.alone(() -> original.call(builder, context));
    }
}
