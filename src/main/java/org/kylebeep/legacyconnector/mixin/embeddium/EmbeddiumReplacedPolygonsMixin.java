package org.kylebeep.legacyconnector.mixin.embeddium;

import net.minecraft.client.model.geom.ModelPart;
import org.kylebeep.legacyconnector.mixinplugin.OnlyWithMod;
import org.kylebeep.legacyconnector.v1_16_5.client.ReplacedPolygons;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): Embeddium draws a cube from the arguments of its constructor in
 * {@code ModelPart.compile} and asks {@code embeddium$getSimpleCuboid}, which its own mixin adds to the cube, for them; without one the cube draws
 * itself as the game does. A cube whose polygons a mod replaced after building it answers none. The priority is above that mixin's, whose method
 * this one goes into.
 */
@OnlyWithMod("embeddium")
@Pseudo // the method is one Embeddium adds to the cube
@Mixin(value = ModelPart.Cube.class, priority = 1100)
public abstract class EmbeddiumReplacedPolygonsMixin {
    @Shadow @Final private ModelPart.Polygon[] polygons;
    @Unique private ModelPart.Polygon[] legacyconnector$built;

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void legacyconnector$built(CallbackInfo ci) {
        legacyconnector$built = polygons.clone();
    }

    @Inject(method = "embeddium$getSimpleCuboid", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void legacyconnector$drawsItself(CallbackInfoReturnable<Object> cir) {
        if (ReplacedPolygons.replaced(legacyconnector$built, polygons)) cir.setReturnValue(null);
    }
}
