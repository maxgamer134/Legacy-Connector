package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchGenerator1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A 1.7.10 or 1.12.2 mod that registers its own world provider for dimension 0 while the server starts (void and skyblock packs) gets its chunk generator for
 * the overworld, as {@code WorldServer} asked the provider in 1.12. A no-op while dimension 0 keeps the vanilla type. The Nether (dimension -1) the same way.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelOverworldProvider1122Mixin {
    @ModifyExpressionValue(method = "<init>", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/LevelStem;generator()Lnet/minecraft/world/level/chunk/ChunkGenerator;"))
    private ChunkGenerator legacyconnector$legacyOverworld(ChunkGenerator original) {
        Level level = (Level) (Object) this;
        if (level.dimension() == Level.NETHER) {
            return org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedNether.generator(
                    SwitchGenerator1122.forNether(original, level.registryAccess()), level.registryAccess());
        }
        if (level.dimension() != Level.OVERWORLD) return original;
        return org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedOverworld.generator(
                SwitchGenerator1122.forOverworld(original, level.registryAccess()), level.registryAccess());
    }
}
