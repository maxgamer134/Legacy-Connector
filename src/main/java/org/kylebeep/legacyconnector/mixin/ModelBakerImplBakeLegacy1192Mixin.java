package org.kylebeep.legacyconnector.mixin;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192;
import org.kylebeep.legacyconnector.v1_19_2.client.model.LegacyBake1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nested models: the baker (1.19.3) hands the bake to 1.19.2's {@code ModelBakery.bake} when a legacy mixin hooks that ({@link LegacyBake1192}). */
@Mixin(value = ModelBakery.ModelBakerImpl.class, priority = 100)
public abstract class ModelBakerImplBakeLegacy1192Mixin {
    @Inject(method = "bake(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/renderer/block/dispatch/ModelState;Ljava/util/function/Function;)Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void lc$throughTheBakery(Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites, CallbackInfoReturnable<BakedModel> cir) {
        if (!LegacyBake1192.bakeryHooked()) return;
        LegacyBake1192 bakery = (LegacyBake1192) ((ModelBakerImplAccessor) this).legacyconnector$getBakery();
        cir.setReturnValue(Bakery1192.with((ModelBaker) this, () -> BakeTextures.with(sprites, () -> bakery.bake(location, state, sprites))));
    }
}
