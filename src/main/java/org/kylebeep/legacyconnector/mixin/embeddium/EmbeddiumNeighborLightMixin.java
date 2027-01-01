package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.NeighborLight1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumNeighborLightMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.model.light.data.LightDataAccess", remap = false)
public abstract class EmbeddiumNeighborLightMixin {
    @Shadow(remap = false)
    protected BlockAndTintGetter world;

    @Shadow(remap = false)
    public static int packBL(int light) {
        throw new AssertionError();
    }

    @Shadow(remap = false)
    public static int packSL(int light) {
        throw new AssertionError();
    }

    @ModifyReturnValue(method = "compute(III)I", at = @At("RETURN"), remap = false, require = 0)
    private int legacyconnector$neighborLight(int word, int x, int y, int z, @Local BlockState state) {
        if (!NeighborLight1122.asks(state)) return word;
        int light = NeighborLight1122.whereSolid(world, state, new BlockPos(x, y, z));
        // both fields are 0 here: nothing was asked
        return light < 0 ? word : word | packBL(LightTexture.block(light)) | packSL(LightTexture.sky(light));
    }
}
