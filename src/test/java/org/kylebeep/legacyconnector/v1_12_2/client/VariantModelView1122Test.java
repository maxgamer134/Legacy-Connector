package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block variant's model has its quads whether a mod asks it with a state or, for the item, without one. */
class VariantModelView1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static MultiPartBakedModel parts() {
        BakedQuad quad = new BakedQuad(new int[32], -1, Direction.UP, null, true);
        Map<Direction, List<BakedQuad>> sides = new java.util.EnumMap<>(Direction.class);
        for (Direction d : Direction.values()) sides.put(d, List.of());
        var part = new SimpleBakedModel(List.of(quad), sides, true, true, true, null, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
        return new MultiPartBakedModel(List.of(org.apache.commons.lang3.tuple.Pair.of(state -> true, part), org.apache.commons.lang3.tuple.Pair.of(state -> true, part)));
    }

    @Test
    void aVariantAnswersWithoutAState() {
        var model = parts();
        var location = BlockModelShaper.stateToModelLocation(Blocks.OAK_FENCE.defaultBlockState());
        var name = new ModelResourceLocation("testmod:thing", "state=off");
        var view = Models1122.legacyVariant(name, location, model);
        assertEquals(0, Models1122.legacy(model).getQuads(null, null, 0).size(), "the game's own answer, the reason for the view");
        assertEquals(2, view.getQuads(null, null, 0).size());
        assertSame(model, Models1122.modern(view));
        assertSame(view, Models1122.legacyVariant(name, location, model), "the same model for the same name");
        assertTrue(Models1122.isVariantView(view));
    }
}
