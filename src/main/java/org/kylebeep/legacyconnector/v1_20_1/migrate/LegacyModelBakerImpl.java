package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.BiFunction;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;

/**
 * The model baker with 1.20.1's constructor {@code (ModelBakery, BiFunction<Identifier, SpriteId, TextureAtlasSprite>, Identifier)}, for
 * code that looks the constructor up reflectively ({@code getDeclaredConstructor}; a direct {@code new} goes through
 * {@code Round10ClientCompat.newModelBaker}). 1.21.1's takes a {@code TextureGetter} keyed by model location and a {@code ModelResourceLocation}.
 */
public class LegacyModelBakerImpl extends ModelBakery.ModelBakerImpl {
    public LegacyModelBakerImpl(ModelBakery bakery, BiFunction<Identifier, SpriteId, TextureAtlasSprite> sprites, Identifier location) {
        bakery.super((modelLocation, material) -> sprites.apply(modelLocation.id(), material), ModelResourceLocation.standalone(location));
    }
}
