package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.LegacyStructureDataHandler;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The game's upgrade of an old chunk throws for any dimension but its own three. A mod dimension has no old structure lists, whether its old chunks
 * are those of a world of the original game or of a saved world a mod brought along ({@code core.original.ShippedSave}).
 */
@Mixin(LegacyStructureDataHandler.class)
public abstract class LegacyStructuresOriginalWorldMixin {
    @Inject(method = "getLegacyStructureHandler", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$modDimension(ResourceKey<Level> dimension, DimensionDataStorage storage,
            CallbackInfoReturnable<LegacyStructureDataHandler> result) {
        if (dimension != Level.OVERWORLD && dimension != Level.NETHER && dimension != Level.END) {
            result.setReturnValue(new LegacyStructureDataHandler(storage, List.of(), List.of()));
        }
    }
}
