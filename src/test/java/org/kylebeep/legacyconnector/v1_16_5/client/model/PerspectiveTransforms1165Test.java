package org.kylebeep.legacyconnector.v1_16_5.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import net.neoforged.neoforge.common.util.TransformationHelper;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Forge 36-40 read a model file's {@code "transform"} as one transformation per display context too (IE's revolver item); NeoForge refuses it. */
class PerspectiveTransforms1165Test {
    private static final TransformationHelper.Deserializer TRSR = new TransformationHelper.Deserializer();

    private static Transformation read(String json, BlockModel model) {
        return PerspectiveTransforms1165.read(JsonParser.parseString(json), model, (element, context) -> TRSR.deserialize(element, Transformation.class, context),
                null);
    }

    private static BlockModel model() {
        return new BlockModel(null, List.of(), Map.of(), null, null, ItemTransforms.NO_TRANSFORMS, List.of());
    }

    @Test
    void perDisplayContextTransformsBecomeTheModelsParts() {
        BlockModel model = model();
        Transformation root = read("{\"thirdperson\": {\"translation\": [1, 0, 0]}, \"thirdperson_righthand\": {\"translation\": [2, 0, 0]},"
                + " \"gui\": {\"scale\": [0.5, 0.5, 0.5], \"origin\": \"corner\"}, \"firstperson\": {\"translation\": [0, 3, 0]}}", model);
        assertTrue(root.isIdentity(), "only parts: the root is the identity");
        var parts = PerspectiveTransforms1165.parts(model);
        // as Forge 36 (its TRSR reader's origin - center, then blockCenterToCorner: NeoForge's reading), the hand-specific key read after the generic one wins
        Transformation right = TRSR.deserialize(JsonParser.parseString("{\"translation\": [2, 0, 0]}"), Transformation.class, null);
        assertEquals(right, parts.get(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND));
        assertEquals(new Vector3f(0, 3, 0), parts.get(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).getTranslation());
        // a scale about the corner (Forge 36: by corner - center, then back by + center) stays a plain scale with no offset
        assertEquals(new Vector3f(0, 0, 0), parts.get(ItemDisplayContext.GUI).getTranslation());
        assertEquals(new Vector3f(0.5F, 0.5F, 0.5F), parts.get(ItemDisplayContext.GUI).getScale());
        assertEquals(3, parts.size());

        var context = new BlockGeometryBakingContext(model);
        var combined = PerspectiveTransforms1165.combined(context);
        assertInstanceOf(PartTransforms1165.class, combined);
        assertEquals(right, PartTransforms1165.of(combined, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND));
        assertTrue(PerspectiveMapWrapper1165.getTransforms(combined).containsKey(ItemDisplayContext.GUI));
    }

    @Test
    void partsBesideARootTransformKeepTheRoot() {
        BlockModel model = model();
        Transformation root = read("{\"translation\": [0, 1, 0], \"head\": {\"translation\": [0, 0, 1]}}", model);
        assertEquals(new Vector3f(0, 1, 0), root.getTranslation());
        assertTrue(PerspectiveTransforms1165.parts(model).containsKey(ItemDisplayContext.HEAD));
    }

    @Test
    void aPlainTransformIsReadAsBefore() {
        BlockModel model = model();
        Transformation root = read("{\"translation\": [0, 1, 0]}", model);
        assertEquals(new Vector3f(0, 1, 0), root.getTranslation());
        assertTrue(PerspectiveTransforms1165.parts(model).isEmpty());
        assertThrows(RuntimeException.class, () -> read("{\"translation\": [0, 1, 0], \"bogus\": 1}", model()), "unknown keys still fail");
    }
}
