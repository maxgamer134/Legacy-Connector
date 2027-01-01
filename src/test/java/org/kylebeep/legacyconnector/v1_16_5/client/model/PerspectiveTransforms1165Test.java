package org.kylebeep.legacyconnector.v1_16_5.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BuiltInModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.SeparateTransformsModel;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import net.neoforged.neoforge.common.util.TransformationHelper;
import org.joml.Matrix4f;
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

    /** Immersive Engineering 5's toolbox (an OBJ model): the block of its 1.16.5 file, and the "display" the mod wrote for the same item in 1.20.1. */
    private static final String TOOLBOX_1165 = "{\"gui\": {\"translation\": [-0.625, 0.75, 0.0], \"rotation\": [0.0, 0.88192123, 0.0, -0.4713967],"
            + " \"scale\": [0.875, 0.875, 0.875], \"post-rotation\": [0.0, 0.0, 0.0, 1.0], \"origin\": \"corner\"}, \"firstperson_lefthand\":"
            + " {\"translation\": [-0.046875, 0.46875, 0.3515625], \"rotation\": [0.0, 0.38268346, 0.0, 0.9238796], \"scale\": [0.375, 0.375, 0.375],"
            + " \"origin\": \"corner\"}}";
    private static final ItemTransform TOOLBOX_1201_GUI = new ItemTransform(new Vector3f(-180.0F, -56.249996F, -180.0F),
            new Vector3f(-0.625F, 0.75F, 0.0F), new Vector3f(0.875F));

    private static BakedModel baked(ItemTransforms display) {
        return new BuiltInModel(display, ItemOverrides.EMPTY, null, false);
    }

    private static Matrix4f drawn(BakedModel model, ItemDisplayContext context, boolean left) {
        PoseStack pose = new PoseStack();
        model.applyTransform(context, pose, left);
        return new Matrix4f(pose.last().pose());
    }

    private static void assertMatrix(Matrix4f expected, Matrix4f actual, String what) {
        assertTrue(expected.equals(actual, 1.0E-5F), what + ": expected\n" + expected + "but was\n" + actual);
    }

    private static ItemTransforms display(ItemTransform gui) {
        ItemTransform none = ItemTransform.NO_TRANSFORM;
        return new ItemTransforms(none, none, none, none, none, gui, none, none);
    }

    @Test
    void aModelThatAsksNothingIsDrawnWithTheParts() {
        BlockModel file = model();
        read(TOOLBOX_1165, file);
        BakedModel plain = baked(ItemTransforms.NO_TRANSFORMS);
        assertMatrix(new Matrix4f(), drawn(plain, ItemDisplayContext.GUI, false), "NeoForge alone");
        BakedModel ours = PerspectiveTransforms1165.withParts(plain, file, file);
        PoseStack later = new PoseStack();
        TOOLBOX_1201_GUI.apply(false, later);
        assertMatrix(new Matrix4f(later.last().pose()), drawn(ours, ItemDisplayContext.GUI, false), "the slot, as the same item in 1.20.1");
        assertMatrix(new Matrix4f(), drawn(ours, ItemDisplayContext.GROUND, false), "a context without a part");
    }

    @Test
    void aFileWithoutPartsKeepsItsModel() {
        BakedModel plain = baked(ItemTransforms.NO_TRANSFORMS);
        BlockModel nothing = model();
        assertSame(plain, PerspectiveTransforms1165.withParts(plain, nothing, nothing));
        BlockModel root = model();
        read("{\"translation\": [0, 1, 0]}", root);
        assertSame(plain, PerspectiveTransforms1165.withParts(plain, root, root));
    }

    @Test
    void theNearestTransformOfTheParentsCounts() {
        BlockModel parent = model();
        read(TOOLBOX_1165, parent);
        BlockModel child = model();
        child.parent = parent;
        BakedModel plain = baked(ItemTransforms.NO_TRANSFORMS);
        assertNotSame(plain, PerspectiveTransforms1165.withParts(plain, child, child));
        read("{\"translation\": [0, 1, 0]}", child);
        assertSame(plain, PerspectiveTransforms1165.withParts(plain, child, child), "its own transform replaces the parent's");
    }

    @Test
    void aFlatItemIsBakedFromACopyThatKnowsNothingOfTheFile() {
        BlockModel file = model();
        read(TOOLBOX_1165, file);
        BakedModel plain = baked(ItemTransforms.NO_TRANSFORMS);
        assertNotSame(plain, PerspectiveTransforms1165.withParts(plain, model(), file));
    }

    @Test
    void aModelThatHandlesTheContextsItselfIsLeftAlone() {
        BlockModel file = model();
        read(TOOLBOX_1165, file);
        BakedModel own = new PerspectiveMapWrapper1165(baked(ItemTransforms.NO_TRANSFORMS), ImmutableMap.of());
        assertSame(own, PerspectiveTransforms1165.withParts(own, file, file));
        BakedModel separate = new SeparateTransformsModel.Baked(false, false, false, null, ItemOverrides.EMPTY, own, ImmutableMap.of());
        assertSame(separate, PerspectiveTransforms1165.withParts(separate, file, file));
    }

    /** Forge's composite and layer models took the display for what the block does not name, the last step of the baking did not. */
    @Test
    void theDisplayFillsTheGapsOfACompositeModelOnly() {
        ItemTransforms display = display(TOOLBOX_1201_GUI);
        BlockModel file = new BlockModel(null, List.of(), Map.of(), null, null, display, List.of());
        read("{\"head\": {\"translation\": [0, 0, 1]}}", file);
        PoseStack gui = new PoseStack();
        TOOLBOX_1201_GUI.apply(false, gui);
        BakedModel composite = new CompositeModel.Baked(true, true, true, null, display, ItemOverrides.EMPTY, ImmutableMap.of(), ImmutableList.of());
        assertMatrix(new Matrix4f(gui.last().pose()), drawn(PerspectiveTransforms1165.withParts(composite, file, file), ItemDisplayContext.GUI, false),
                "composite");
        assertMatrix(new Matrix4f(), drawn(PerspectiveTransforms1165.withParts(baked(display), file, file), ItemDisplayContext.GUI, false), "any other");
    }

    /** {@code getCombinedTransform} of a file without a "transform": the display, which a mod's own geometry reads through PerspectiveMapWrapper. */
    @Test
    void theCombinedTransformHoldsTheDisplay() {
        BlockModel file = new BlockModel(null, List.of(), Map.of(), null, null, display(TOOLBOX_1201_GUI), List.of());
        var state = PerspectiveTransforms1165.combined(new BlockGeometryBakingContext(file));
        assertEquals(java.util.Set.of(ItemDisplayContext.GUI), PerspectiveMapWrapper1165.getTransforms(state).keySet());
        read("{\"gui\": {\"translation\": [2, 0, 0], \"origin\": \"corner\"}}", file);
        state = PerspectiveTransforms1165.combined(new BlockGeometryBakingContext(file));
        assertEquals(new Vector3f(2, 0, 0), PartTransforms1165.of(state, ItemDisplayContext.GUI).getTranslation(), "the block goes before the display");
    }
}
