package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's model of 1.18.2 or older that shows a fence, a wall or a pane inside itself gets every part of it, whatever layer it is drawn in. */
class NestedParts1182Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** One part: a quad of its own colour number, in its own layer; it notes the layer it is asked for. */
    private static final class Part implements BakedModel {
        final BakedQuad quad;
        final RenderType own;
        final List<RenderType> asked = new ArrayList<>();

        Part(int tint, RenderType own) {
            this.quad = new BakedQuad(new int[32], tint, Direction.UP, null, true);
            this.own = own;
        }

        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) { return List.of(quad); }
        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer) {
            asked.add(layer);
            return List.of(quad);
        }
        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) { return ChunkRenderTypeSet.of(own); }
        @Override public boolean useAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    @Test
    void everyPartThatFitsTheStateIsThere() {
        Part post = new Part(1, RenderType.solid()), side = new Part(2, RenderType.cutout()), other = new Part(3, RenderType.cutout());
        BakedModel fence = new MultiPartBakedModel(List.of(Pair.of(s -> true, post), Pair.of(s -> true, side), Pair.of(s -> false, other)));
        BlockState state = Blocks.OAK_FENCE.defaultBlockState();
        assertEquals(List.of(side.quad), List.copyOf(fence.getQuads(state, null, RandomSource.create(1), ModelData.EMPTY, RenderType.cutout())),
                "the game itself leaves out the part of another layer");
        post.asked.clear();
        side.asked.clear();
        // a mod's model, drawn as cutout, shows the fence inside
        List<BakedQuad> shown = new ArrayList<>();
        LegacyQuads1182 knot = (s, d, random, data) -> {
            shown.addAll(Render1182.getQuads(fence, state, d, random, data));
            return List.copyOf(shown);
        };
        Render1182.getQuads(knot, state, null, RandomSource.create(1), ModelData.EMPTY, RenderType.cutout());
        assertEquals(List.of(post.quad, side.quad), shown);
        assertEquals(List.of(RenderType.cutout()), post.asked, "a part can still answer by the layer");
        // without a layer (items, entities) the game's own method answers
        assertEquals(2, Render1182.getQuads(fence, state, null, new Random(1), null).size());
        assertTrue(other.asked.isEmpty());
        assertSame(null, Render1182.currentLayer());
    }
}
