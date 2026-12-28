package org.kylebeep.legacyconnector.v1_19_2.client.model;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Legacy models get the bakery their baker belongs to, not null: a model that binds {@code bakery::getModel} (javac null-checks the receiver when the
 * reference is made) failed while baking.
 */
class Bakery1192Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A baker holding its bakery in a field, as vanilla's inner baker class does. */
    private static class OwnedBaker implements ModelBaker {
        private final ModelBakery owner;

        OwnedBaker(ModelBakery owner) {
            this.owner = owner;
        }

        @Override
        public UnbakedModel getModel(Identifier location) {
            return null;
        }

        @Override
        public BakedModel bake(Identifier location, ModelState state) {
            return null;
        }

        @Override
        public BakedModel bake(Identifier location, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
            return null;
        }

        @Override
        public BakedModel bakeUncached(UnbakedModel model, ModelState state, Function<SpriteId, TextureAtlasSprite> sprites) {
            return null;
        }

        @Override
        public Function<SpriteId, TextureAtlasSprite> getModelTextureGetter() {
            return null;
        }

        @Override
        public UnbakedModel getTopLevelModel(legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation location) {
            return null;
        }
    }

    /** A baker that belongs to no bakery. */
    private static final class PlainBaker extends OwnedBaker {
        PlainBaker() {
            super(null);
        }
    }

    @Test
    void aBakerGivesTheBakeryItBelongsTo() throws Exception {
        var unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Object unsafe = unsafeField.get(null);
        ModelBakery bakery = (ModelBakery) unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, ModelBakery.class);
        assertSame(bakery, Bakery1192.bakeryOf(new OwnedBaker(bakery)));
        assertNull(Bakery1192.bakeryOf(new PlainBaker()), "a baker whose bakery field is empty");
        assertNull(Bakery1192.bakeryOf(null));
    }
}
