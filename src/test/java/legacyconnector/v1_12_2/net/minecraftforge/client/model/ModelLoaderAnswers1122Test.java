package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BlockPart;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BlockPartFace;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BlockPartRotation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.FaceBakery;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelBakery;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.ITransformation;
import legacyconnector.v1_12_2.org.lwjgl.util.vector.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge's model loader: what its constructor keeps, the variant names of an item and the quad of a turned face. */
class ModelLoaderAnswers1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    /** The constructor hands itself to the vanilla loader and keeps the atlas it is given. */
    @Test
    void theNewLoaderKeepsItsAtlasAndIsTheVanillaLoadersOne() throws Exception {
        var field = ModelLoader.VanillaLoader.class.getDeclaredField("loader");
        field.setAccessible(true);
        Object before = field.get(ModelLoader.VanillaLoader.INSTANCE);
        try {
            var atlas = Allocated.of(TextureMap.class);
            var loader = new ModelLoader(null, atlas, null);
            assertSame(loader, ModelLoader.VanillaLoader.INSTANCE.getLoader());
            var kept = ModelBakery.class.getDeclaredField("textureMap");
            kept.setAccessible(true);
            assertSame(atlas, kept.get(loader));
        } finally {
            field.set(ModelLoader.VanillaLoader.INSTANCE, before);
        }
    }

    /** Forge registers every model given to setCustomModelResourceLocation as a variant of the item, at whatever metadata. */
    @Test
    void aModelAtAnyMetadataIsAVariantName() throws Exception {
        var item = new Item();
        ModelLoader.setCustomModelResourceLocation(item, 40, new ModelResourceLocation("testmod:gem_high", "inventory"));
        assertEquals(List.of("testmod:gem_high#inventory"), Allocated.of(ModelLoader.class).getVariantNames(item));
    }

    /** An item nothing was registered for has its registry name as its one variant. */
    @Test
    void anItemWithoutVariantsHasItsRegistryName() throws Exception {
        var apple = legacyconnector.v1_12_2.net.minecraft.init.Items.APPLE;
        assertEquals(List.of("minecraft:apple"), Allocated.of(ModelLoader.class).getVariantNames(apple));
    }

    @Test
    void aQuadTurnedByAModelRotationGoesToTheFaceBakery() throws Exception {
        var seen = new ArrayList<Object>();
        var quad = Allocated.of(BakedQuad.class);
        var bakery = new FaceBakery() {
            @Override public BakedQuad makeBakedQuad(Vector3f from, Vector3f to, BlockPartFace face, TextureAtlasSprite sprite, EnumFacing side,
                    ITransformation rotation, BlockPartRotation part, boolean uvLocked, boolean shade) {
                seen.addAll(List.of(from, to, face, sprite, side, rotation, part, uvLocked, shade));
                return quad;
            }
        };
        var loader = Allocated.of(ModelLoader.class);
        Allocated.set(loader, ModelBakery.class, "faceBakery", bakery);
        var from = new Vector3f(0, 0, 0);
        var to = new Vector3f(16, 8, 16);
        var face = new BlockPartFace(null, -1, "#side", null);
        var turn = new BlockPartRotation(new Vector3f(8, 8, 8), EnumFacing.Axis.Y, 45.0F, false);
        var part = new BlockPart(from, to, Map.of(), turn, false);
        var sprite = Allocated.of(TextureAtlasSprite.class);

        var make = ModelBakery.class.getDeclaredMethod("makeBakedQuad", BlockPart.class, BlockPartFace.class, TextureAtlasSprite.class, EnumFacing.class,
                ModelRotation.class, boolean.class);
        make.setAccessible(true);

        assertSame(quad, make.invoke(loader, part, face, sprite, EnumFacing.NORTH, ModelRotation.X0_Y90, true));
        assertEquals(9, seen.size());
        Object[] expected = {part.positionFrom, part.positionTo, face, sprite, EnumFacing.NORTH, ModelRotation.X0_Y90, turn};
        for (int i = 0; i < expected.length; i++) assertSame(expected[i], seen.get(i), "argument " + i);
        assertEquals(true, seen.get(7));
        assertEquals(false, seen.get(8));
    }
}
