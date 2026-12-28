package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import java.util.Map;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ForgeBlockStateV1;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.neoforged.neoforge.common.util.TransformationHelper;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/**
 * The "transform" of a Forge 1.12 blockstate variant moves the block's model: whole for a mod's own model loader, as vanilla's x/y where that says
 * it, and as a root transform where it does not. Forge turns by the angle about each axis (ForgeBlockStateV1's parseAxisRotation), vanilla's
 * ModelRotation by the negated x and y.
 */
class VariantTransforms1122Test {
    private static final JsonObject CONNECTOR = json("""
            {"forge_marker": 1, "defaults": {"transform": "forge:default-block", "model": "test:smartmodel/connector", "custom": {"flip-v": true}},
             "variants": {"facing": {"down": {}, "up": {"transform": {"rotation": {"z": 180}}}, "north": {"transform": {"rotation": {"x": 90}}},
              "south": {"transform": {"rotation": {"x": -90}}}, "west": {"transform": {"rotation": {"z": -90}}},
              "east": {"transform": {"rotation": {"z": 90}}}, "spun": {"transform": {"rotation": {"y": 90}}}}}}""");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonObject variant(String facing) {
        return Assets1122.mergedVariant(CONNECTOR, Map.of("facing", facing));
    }

    private static Matrix4f forge(JsonObject transform) {
        return ForgeBlockStateV1.mcc$variantState(transform).orElseThrow().apply(Optional.empty()).orElseThrow().mcc$joml();
    }

    @Test
    void aLoaderModelIsGivenTheVariantsOwnTransformOnce() {
        for (String facing : new String[] {"up", "north", "south", "west", "east", "spun"}) {
            JsonObject source = Assets1122.loaderSource(variant(facing));
            assertEquals(CONNECTOR.getAsJsonObject("variants").getAsJsonObject("facing").getAsJsonObject(facing).get("transform"), source.get("transform"), facing);
            assertFalse(source.has("x") || source.has("y"), facing + " is not turned a second time: " + source);
        }
        assertEquals("forge:default-block", Assets1122.loaderSource(variant("down")).get("transform").getAsString());
    }

    @Test
    void aQuarterTurnIsTheVanillaRotationThatTurnsTheSameWay() {
        for (String facing : new String[] {"north", "south", "spun"}) {
            JsonObject merged = variant(facing);
            assertNull(Assets1122.wholeTransform(merged), facing);
            int x = merged.has("x") ? Math.floorMod(merged.get("x").getAsInt(), 360) : 0, y = merged.has("y") ? Math.floorMod(merged.get("y").getAsInt(), 360) : 0;
            Matrix4f vanilla = BlockModelRotation.by(x, y).transformation().getMatrixCopy();
            Matrix4f forge = forge(Assets1122.loaderSource(merged).getAsJsonObject("transform"));
            assertTrue(new Matrix4f(vanilla).setTranslation(0, 0, 0).equals(new Matrix4f(forge).setTranslation(0, 0, 0), 1.0E-4F), facing + ": " + vanilla + forge);
        }
    }

    @Test
    void anyOtherTransformIsTheRootTransformForgeBakedTheModelWith() {
        var gson = new GsonBuilder().registerTypeAdapter(Transformation.class, new TransformationHelper.Deserializer()).create();
        for (String text : new String[] {"{\"rotation\": {\"z\": 90}}", "{\"rotation\": {\"y\": 45}}", "{\"rotation\": [{\"x\": 90}, {\"z\": 180}]}",
                "{\"rotation\": {\"z\": 270}, \"post-rotation\": {\"y\": 270}}", "{\"translation\": [0, -0.25, 0], \"scale\": 0.5, \"rotation\": {\"y\": -90}}",
                "{\"translation\": [0, 1, 0]}"}) {
            JsonObject transform = json(text), views = json(text);
            views.add("gui", json("{\"scale\": 2}"));
            JsonObject source = new JsonObject();
            source.add("transform", views);
            JsonObject whole = Assets1122.wholeTransform(source);
            assertEquals(transform, whole, "without the views");
            JsonObject file = Assets1122.transformedModel("test:block/part", whole, false);
            assertEquals("test:block/part", file.get("parent").getAsString());
            Matrix4f modern = gson.fromJson(file.get("transform"), Transformation.class).getMatrixCopy();
            assertTrue(modern.equals(forge(transform), 1.0E-4F), text + ": " + modern + forge(transform));
        }
    }

    @Test
    void aVariantWithATransformOfItsOwnKeepsItWhole() {
        assertNotNull(Assets1122.wholeTransform(variant("east")));
        assertNull(Assets1122.wholeTransform(variant("down")), "a named preset only holds views");
        assertNull(Assets1122.wholeTransform(json("{\"transform\": {\"gui\": {\"scale\": 2}}}")));
        assertNull(Assets1122.wholeTransform(json("{\"transform\": {\"rotation\": {\"y\": 0}}}")));
        assertNotNull(Assets1122.wholeTransform(json("{\"transform\": {\"rotation\": {\"y\": 90}}}")), "a submodel's transform was never made into x/y");
    }
}
