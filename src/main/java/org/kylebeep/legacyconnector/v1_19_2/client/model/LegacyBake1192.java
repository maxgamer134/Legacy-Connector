package org.kylebeep.legacyconnector.v1_19_2.client.model;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;

/** The put-back {@code ModelBakery.bake} of 1.18.2 and 1.19.2, and whether a legacy mixin hooks it. */
public interface LegacyBake1192 {
    String BAKERY = "net/minecraft/client/resources/model/ModelBakery";
    String DESC = "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/resources/model/ModelState;Ljava/util/function/Function;)Lnet/minecraft/client/resources/model/BakedModel;";

    BakedModel bake(Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites);

    /** A mixin hooks the put-back bake of the bakery (1.18.2, 1.19.2). */
    static boolean bakeryHooked() {
        return LegacyHookTargets.hooked(BAKERY, "bake", DESC);
    }

    /** Also 1.20.1's place of the same hook, the baker: top-level models passed it there too. */
    static boolean hooked() {
        return bakeryHooked() || LegacyHookTargets.hooked(BAKERY + "$ModelBakerImpl", "bake", DESC);
    }
}
