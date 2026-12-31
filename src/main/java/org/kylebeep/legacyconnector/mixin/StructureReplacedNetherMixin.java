package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.levelgen.structure.Structure;
import org.kylebeep.legacyconnector.core.worldgen.NetherAdditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A structure asks whether it may stand in the biome at its place. In a Nether that an old mod's generator makes the biomes are the mod's, which no structure names:
 * all of it counts as the game's plain Nether there, for laying structures out and for finding them ({@link NetherAdditions}).
 */
@Mixin(Structure.class)
public abstract class StructureReplacedNetherMixin {
    @Inject(method = "isValidBiome", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$modsNether(Structure.GenerationStub stub, Structure.GenerationContext context, CallbackInfoReturnable<Boolean> cir) {
        if (!(context.chunkGenerator() instanceof NetherAdditions.Host host)) return;
        NetherAdditions additions = host.mcc$netherAdditions();
        if (additions != null) cir.setReturnValue(context.validBiome().test(additions.biome()));
    }
}
