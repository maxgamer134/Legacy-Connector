package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.vecmath.Matrix4f;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.SimpleBakedModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ForgeBlockStateV1;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A blockstate variant with a Forge transform that a mod retextures and bakes itself (Tinkers' Tool Forge, one model per block it was made from, from
 * an item override list) has the display views of the variant, for every display type.
 */
class RetexturedVariantDisplay1122Test {
    private static final Identifier PARENT = Identifier.parse("testmod:block/forge");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static JsonObject variant(String file, String name) {
        return LegacyVariants1122.resolve(JsonParser.parseString(file).getAsJsonObject(), name);
    }

    /** The model as {@code JsonBake1122.bake} puts it together, its views as the baked model answers them. */
    private static IBakedModel baked(JsonObject display) {
        JsonObject json = new JsonObject();
        json.add("display", display);
        var transforms = ItemCameraTransforms.mcc$of(BlockModel.fromStream(new StringReader(json.toString())).getTransforms());
        return new SimpleBakedModel(List.of(), Map.of(), true, true, null, transforms, ItemOverrideList.NONE);
    }

    private static void likeForgesPreset(JsonObject variant) {
        likeForgesPreset("forge:default-block", variant);
    }

    private static void likeForgesPreset(String name, JsonObject variant) {
        JsonObject display = OrphanVariants1122.display(PARENT, variant);
        assertNotNull(display);
        IBakedModel model = baked(display);
        for (TransformType type : TransformType.values()) {
            Optional<TRSRTransformation> want = ForgeBlockStateV1.Transforms.get(name).orElseThrow().apply(Optional.of(type));
            var pair = model.handlePerspective(type);
            assertSame(model, pair.getLeft());
            if (want.isEmpty()) {
                assertNull(pair.getRight(), type + " has no view");
                continue;
            }
            Matrix4f m = TRSRTransformation.blockCornerToCenter(want.get()).getMatrix();
            assertNotNull(pair.getRight(), "a view for " + type);
            for (int row = 0; row < 4; row++) {
                for (int col = 0; col < 4; col++) assertEquals(m.getElement(row, col), pair.getRight().getElement(row, col), 1.0E-4F, type + " " + row + "," + col);
            }
        }
    }

    @Test
    void theDefaultsTransformReachesEveryView() {
        likeForgesPreset(variant("{\"forge_marker\": 1, \"defaults\": {\"transform\": \"forge:default-block\"},"
                + " \"variants\": {\"normal\": {\"model\": \"testmod:forge\"}}}", "normal"));
    }

    @Test
    void theItemAndToolPresetsToo() {
        for (String name : List.of("forge:default-item", "forge:default-tool")) {
            likeForgesPreset(name, variant("{\"forge_marker\": 1, \"defaults\": {\"transform\": \"" + name + "\"},"
                    + " \"variants\": {\"normal\": {\"model\": \"testmod:forge\"}}}", "normal"));
        }
    }

    @Test
    void aVariantGivenAsAListOfOneToo() {
        likeForgesPreset(variant("{\"forge_marker\": 1, \"defaults\": {\"transform\": \"forge:default-block\", \"model\": \"testmod:forge\"},"
                + " \"variants\": {\"normal\": [{}], \"inventory\": [{}]}}", "normal"));
    }

    @Test
    void aVariantWithoutATransformKeepsTheJsonsOwnViews() {
        assertNull(OrphanVariants1122.display(PARENT, variant("{\"variants\": {\"normal\": {\"model\": \"testmod:forge\"}}}", "normal")));
    }

    @Test
    void viewsWrittenOutAreTaken() {
        JsonObject display = OrphanVariants1122.display(PARENT, variant("{\"forge_marker\": 1, \"defaults\": {\"model\": \"testmod:forge\", \"transform\":"
                + " {\"gui\": {\"scale\": 0.5}}}, \"variants\": {\"normal\": [{}]}}", "normal"));
        assertEquals(0.5F, baked(display).handlePerspective(TransformType.GUI).getRight().m11, 1.0E-4F);
    }
}
