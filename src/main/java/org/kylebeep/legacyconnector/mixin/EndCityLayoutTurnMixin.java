package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.core.worldgen.PieceLayouts;
import org.spongepowered.asm.mixin.Mixin;

/** One end city at a time, the game's or an old mod's: whether it has its ship already is a static field of the pieces ({@link PieceLayouts}). */
@Mixin(EndCityPieces.class)
public abstract class EndCityLayoutTurnMixin {
    @WrapMethod(method = "startHouseTower")
    private static void legacyconnector$oneLayoutAtATime(StructureTemplateManager templates, BlockPos start, Rotation rotation, List<StructurePiece> pieces,
            RandomSource random, Operation<Void> original) {
        PieceLayouts.alone(() -> original.call(templates, start, rotation, pieces, random));
    }
}
