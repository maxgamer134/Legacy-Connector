package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12's RenderItem let the overrides pick the model before it asked for faces: a block model that needs a state is not asked without one. */
class BlendedItemOverrides1122Test {
    private static ModelResourceLocation key;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        key = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(Items.STONE));
    }

    private static TextureAtlasSprite sprite(int alpha) {
        var image = new NativeImage(1, 1, false);
        image.setPixelRGBA(0, 0, alpha << 24 | 0xFFFFFF);
        var contents = new SpriteContents(ResourceLocation.withDefaultNamespace("a" + alpha), new FrameSize(1, 1), image, ResourceMetadata.EMPTY);
        return new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 16, 16, 0, 0) {};
    }

    /** The model of the item itself. */
    private record Shown(TextureAtlasSprite sprite) implements BakedModel {
        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            return side == null ? List.of(new BakedQuad(new int[32], -1, Direction.UP, sprite, true)) : List.of();
        }
        @Override public boolean useAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return sprite; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    /** A block model that cannot do without a state; its overrides pick the item's model. */
    private static class NeedsAState implements BakedModel {
        private final BakedModel item;
        int askedWithoutOne;

        private NeedsAState(BakedModel item) {
            this.item = item;
        }

        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            if (state == null) askedWithoutOne++;
            return List.of();
        }
        @Override public boolean useAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemOverrides getOverrides() {
            return new ItemOverrides() {
                @Override public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) { return item; }
            };
        }
    }

    private static BakedModel wrapped(BakedModel model) {
        Map<ModelResourceLocation, BakedModel> models = new HashMap<>(Map.of(key, model));
        BlendedBlockItems1122.wrap(models, List.of(Items.STONE));
        return models.get(key);
    }

    @Test
    void theModelTheOverridesPickSaysWhetherItBlends() {
        var stack = new ItemStack(Items.STONE);
        var model = new NeedsAState(new Shown(sprite(100)));
        var out = wrapped(model);
        assertEquals(0, model.askedWithoutOne);
        assertNotSame(model, out);
        var drawn = out.getOverrides().resolve(out, stack, null, null, 0);
        assertInstanceOf(BlendedBlockItems1122.Blended.class, drawn);
        assertEquals(1, drawn.getQuads(null, null, RandomSource.create(0)).size(), "the item's own faces");
        assertNotSame(Sheets.cutoutBlockSheet(), drawn.getRenderTypes(stack, false).get(0));
    }

    /** A framed block: opaque as a plain stack, with a see-through model for a stack that names a material. */
    @Test
    void aStackWithAModelOfItsOwnBlendsThoughThePlainOneDoesNot() {
        var plain = new Shown(sprite(255));
        var framed = new Shown(sprite(100));
        var model = new NeedsAState(plain) {
            @Override public ItemOverrides getOverrides() {
                return new ItemOverrides() {
                    @Override public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                        return stack.getCount() == 2 ? framed : plain;
                    }
                };
            }
        };
        var out = wrapped(model);
        assertEquals(0, model.askedWithoutOne);
        assertSame(plain, out.getOverrides().resolve(out, new ItemStack(Items.STONE), null, null, 0), "opaque: as it was");
        var drawn = out.getOverrides().resolve(out, new ItemStack(Items.STONE, 2), null, null, 0);
        assertInstanceOf(BlendedBlockItems1122.Blended.class, drawn);
        assertSame(Models1122.legacy(model), Models1122.legacy(out), "a mod that looks its model up finds it");
    }

    @Test
    void anOpaqueModelWithoutOverridesStaysAsItIs() {
        var model = new Shown(sprite(255));
        assertSame(model, wrapped(model));
    }

    @Test
    void aModelWithoutOverridesAsBefore() {
        var out = wrapped(new Shown(sprite(100)));
        assertInstanceOf(BlendedBlockItems1122.Blended.class, out);
        assertSame(out, out.getOverrides().resolve(out, new ItemStack(Items.STONE), null, null, 0));
    }
}
