package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeStarts1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What a 1.16 or 1.17 mod did to a biome's structures counts under the cave biomes below it too ({@link BiomeStarts1165#starts}). */
@Mixin(Structure.class)
public abstract class StructureUnderCaves1165Mixin {
    @WrapOperation(method = "findValidGenerationPoint", at = @At(value = "INVOKE", target = "Ljava/util/Optional;filter(Ljava/util/function/Predicate;)Ljava/util/Optional;"))
    private Optional<Structure.GenerationStub> legacyconnector$groundAbove(Optional<Structure.GenerationStub> found, Predicate<Structure.GenerationStub> valid,
            Operation<Optional<Structure.GenerationStub>> original, @Local(argsOnly = true) Structure.GenerationContext context) {
        Predicate<Structure.GenerationStub> starts = stub -> BiomeStarts1165.starts((Structure) (Object) this, context, stub, valid.test(stub));
        return original.call(found, starts);
    }
}
