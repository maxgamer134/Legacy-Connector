package org.kylebeep.legacyconnector.mixin;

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
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The vanilla stronghold set has no places in a level whose generator a 1.16.5 mod keeps from placing them, as a set of zero strongholds has none. */
@Mixin(ChunkGeneratorStructureState.class)
public abstract class StructureStateStrongholdsLegacy1165Mixin implements Strongholds1165.State {
    @Unique
    private boolean legacyconnector$noStrongholds1165;

    @Override
    public void legacyconnector$withoutStrongholds1165() {
        this.legacyconnector$noStrongholds1165 = true;
    }

    @Inject(method = "generateRingPositions", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$noVanillaRings1165(Holder<StructureSet> set, ConcentricRingsStructurePlacement placement,
            CallbackInfoReturnable<CompletableFuture<List<ChunkPos>>> cir) {
        if (this.legacyconnector$noStrongholds1165 && set.is(BuiltinStructureSets.STRONGHOLDS)) cir.setReturnValue(CompletableFuture.completedFuture(List.of()));
    }
}
