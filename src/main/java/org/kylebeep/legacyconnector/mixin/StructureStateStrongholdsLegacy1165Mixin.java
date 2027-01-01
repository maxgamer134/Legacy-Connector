package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Strongholds1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The vanilla stronghold set has no places in a level whose generator a 1.16.5 mod keeps from placing them, as a set of zero strongholds has none. */
@Mixin(ChunkGeneratorStructureState.class)
public abstract class StructureStateStrongholdsLegacy1165Mixin implements Strongholds1165.State {
    @Unique
    private boolean legacyconnector$noStrongholds1165;

    @Override
    public void legacyconnector$withoutStrongholds1165() {
        this.legacyconnector$noStrongholds1165 = true;
    }

    /**
     * At the caller: ModernFix wraps generateRingPositions as a whole with a file of the places, so an answer inside it lost to a saved list, and was
     * saved itself (the world stayed without strongholds when the mod was gone).
     */
    @WrapOperation(method = "lambda$generatePositions$4", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;generateRingPositions(Lnet/minecraft/core/Holder;Lnet/minecraft/world/level/levelgen/structure/placement/ConcentricRingsStructurePlacement;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<List<ChunkPos>> legacyconnector$noVanillaRings1165(ChunkGeneratorStructureState state, Holder<StructureSet> set,
            ConcentricRingsStructurePlacement placement, Operation<CompletableFuture<List<ChunkPos>>> original) {
        if (this.legacyconnector$noStrongholds1165 && set.is(BuiltinStructureSets.STRONGHOLDS)) return CompletableFuture.completedFuture(List.of());
        return original.call(state, set, placement);
    }
}
