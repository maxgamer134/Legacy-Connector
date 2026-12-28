package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.v1_7_10.adapter.AirWithMetadata;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A chunk refuses air for a section that holds nothing else, and the marks of 1.7.10 mods are air. The server sends the changes of a section in no fixed order:
 * a mark that came before the block beside it was lost on the client, and that plant stood upright (Starminer, #106). The client takes the marks the server has.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkAirMarkMixin {
    @Shadow
    @Final
    Level level;

    @ModifyExpressionValue(method = "setBlockState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;hasOnlyAir()Z", ordinal = 0))
    private boolean legacyconnector$takeMark(boolean onlyAir, @Local(argsOnly = true) BlockState state) {
        return onlyAir && !AirWithMetadata.sentToEmptySection(level.isClientSide(), state);
    }
}
