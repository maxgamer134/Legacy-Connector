package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Transformation;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ForgeBlockStateV1;
import net.neoforged.neoforge.common.util.TransformationHelper;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyVariants1122;

/**
 * What a state's variant in a Forge blockstate file says when several entries match: the first of the full key, the properties by name and the defaults
 * that names a thing (ForgeBlockStateV1's Deserializer and Variant.sync), and never a sum of turns. And what belongs to a simple submodel.
 */
class VariantOrder1122Test {
    /** The shape of a stairs file: the turns of the tables, and full keys where one table's turn is not enough. */
    private static final JsonObject STAIRS = json("""
            {"forge_marker": 1, "defaults": {"model": "minecraft:stairs", "uvlock": true}, "variants": {
              "facing": {"east": {}, "west": {"y": 180}, "south": {"y": 90}, "north": {"y": 270}},
              "half": {"bottom": {}, "top": {"x": 180}},
              "shape": {"straight": {}, "outer_left": {"model": "minecraft:outer_stairs"}},
              "facing=south,half=bottom,shape=outer_left": {"y": 0},
              "facing=west,half=top,shape=straight": {"x": 180, "y": 180}}}""");

    /** The shape of a node with an arm on each connected side. */
    private static final JsonObject NODE = json("""
            {"forge_marker": 1, "defaults": {"textures": {"#node": "test:node"}, "model": "test:core.obj", "transform": "forge:default-block",
              "custom": {"flip-v": true}, "uvlock": true}, "variants": {
              "north": {"true": {"submodel": "test:arm.obj", "transform": {"rotation": {"x": 90}}}, "false": {}},
              "east": {"true": {"submodel": "test:arm.obj", "transform": {"rotation": {"z": 90}}, "textures": {"own": "test:arm"}}, "false": {}},
              "down": {"true": {"submodel": "test:arm.obj"}, "false": {}},
              "up": {"true": {"submodel": "test:arm.obj", "transform": {"rotation": {"z": -180}}}, "false": {}}}}""");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonObject stairs(String facing, String half, String shape) {
        return Assets1122.mergedVariant(STAIRS, new TreeMap<>(Map.of("facing", facing, "half", half, "shape", shape)),
                List.of("facing=" + facing + ",half=" + half + ",shape=" + shape));
    }

    private static int angle(JsonObject variant, String axis) {
        return variant.has(axis) ? variant.get(axis).getAsInt() : 0;
    }

    private static List<JsonObject> arms(String side) {
        Map<String, String> props = new TreeMap<>(Map.of("north", "false", "east", "false", "down", "false", "up", "false"));
        props.put(side, "true");
        return Assets1122.mergedSubmodels(NODE, props, List.of());
    }

    @Test
    void theFullKeysTurnIsTheOnlyOne() {
        JsonObject west = stairs("west", "top", "straight");
        assertEquals(180, angle(west, "x"));
        assertEquals(180, angle(west, "y"));
        JsonObject corner = stairs("south", "bottom", "outer_left");
        assertEquals(0, angle(corner, "y"), "a turn of 0 is a turn too");
        assertEquals("minecraft:outer_stairs", corner.get("model").getAsString());
        assertEquals(180, angle(stairs("east", "top", "straight"), "x"));
        assertEquals(90, angle(stairs("south", "bottom", "straight"), "y"));
    }

    @Test
    void theFirstPropertyByNameWinsWhateverTheFilesOrder() {
        JsonObject turned = stairs("north", "top", "straight");
        assertEquals(270, angle(turned, "y"));
        assertEquals(0, angle(turned, "x"), "facing comes before half, and turns do not add up");
        JsonObject file = json("""
                {"forge_marker": 1, "defaults": {"model": "test:d"}, "variants": {"b": {"1": {"model": "test:b", "textures": {"t": "test:b", "u": "test:b"}}},
                 "a": {"1": {"model": "test:a", "textures": {"t": "test:a"}}}, "a=1,b=1": {"textures": {"t": "test:full"}}}}""");
        JsonObject merged = Assets1122.mergedVariant(file, new TreeMap<>(Map.of("a", "1", "b", "1")), List.of("a=1,b=1"));
        assertEquals("test:a", merged.get("model").getAsString());
        assertEquals(json("{\"t\": \"test:full\", \"u\": \"test:b\"}"), merged.getAsJsonObject("textures"));
        JsonObject loader = LegacyVariants1122.resolve(file, "a=1,b=1");
        assertEquals("test:a", loader.get("model").getAsString());
        assertEquals(merged.getAsJsonObject("textures"), loader.getAsJsonObject("textures"));
        assertEquals(180, angle(LegacyVariants1122.resolve(STAIRS, "facing=west,half=top,shape=straight"), "x"));
        assertFalse(LegacyVariants1122.resolve(STAIRS, "facing=north,half=top,shape=straight").has("x"));
    }

    @Test
    void aVariantsTurnReplacesTheDefaultsTransform() {
        JsonObject file = json("""
                {"forge_marker": 1, "defaults": {"model": "test:m", "transform": {"rotation": {"z": 90}}},
                 "variants": {"side": {"a": {"y": 90}, "b": {}}}}""");
        JsonObject a = Assets1122.mergedVariant(file, Map.of("side", "a"));
        assertEquals(90, angle(a, "y"));
        assertNull(Assets1122.wholeTransform(a));
        assertEquals(json("{\"rotation\": {\"z\": 90}}"), Assets1122.wholeTransform(Assets1122.mergedVariant(file, Map.of("side", "b"))));
    }

    @Test
    void aSimpleSubmodelKeepsItsWholeTurn() {
        for (String side : new String[] {"east", "up"}) {
            JsonObject arm = arms(side).get(0);
            JsonObject turn = NODE.getAsJsonObject("variants").getAsJsonObject(side).getAsJsonObject("true").getAsJsonObject("transform");
            assertEquals(turn, Assets1122.wholeTransform(arm), side);
            assertFalse(arm.has("x") || arm.has("y"), side);
        }
        assertNull(Assets1122.wholeTransform(arms("north").get(0)), "vanilla's x says it");
        assertEquals(-90, angle(arms("north").get(0), "x"));
        assertNull(Assets1122.wholeTransform(arms("down").get(0)), "forge:default-block is no turn of the block");
    }

    @Test
    void aSimpleSubmodelHasTheVariantsTexturesAndCustomDataAndTheVariantNotIts() {
        JsonObject arm = arms("east").get(0);
        assertEquals("test:arm.obj", arm.get("model").getAsString());
        assertEquals(json("{\"#node\": \"test:node\", \"own\": \"test:arm\"}"), arm.getAsJsonObject("textures"));
        assertEquals(json("{\"flip-v\": true}"), arm.getAsJsonObject("custom"));
        assertTrue(arm.get("uvlock").getAsBoolean());
        JsonObject core = Assets1122.mergedVariant(NODE, Map.of("east", "true"));
        assertEquals("test:core.obj", core.get("model").getAsString());
        assertEquals(json("{\"#node\": \"test:node\"}"), core.getAsJsonObject("textures"));
    }

    @Test
    void partsGoByTheirName() {
        JsonObject file = json("""
                {"forge_marker": 1, "defaults": {"model": "test:m", "submodel": {"p": {"model": "test:p"}, "q": {"model": "test:q"}}},
                 "variants": {"side": {"a": {"y": 90, "submodel": {"p": {"model": "test:own"}, "q": null}}, "b": {}}}}""");
        assertEquals(List.of("test:p", "test:q"), models(file, "b"));
        assertEquals(List.of("test:own"), models(file, "a"));
        assertEquals(90, angle(Assets1122.mergedVariant(file, Map.of("side", "a")), "y"), "beside named parts the turn is the variant's own");
    }

    /** BuildCraft's builder and the arms of a turned block: the part's own turn first, then the variant's. */
    @Test
    void partsTurnWithTheirVariant() {
        JsonObject file = json("""
                {"forge_marker": 1, "defaults": {"model": "test:m", "submodel": {"plain": {"model": "test:p"}, "up": {"model": "test:u", "x": 90},
                   "z": {"model": "test:z", "transform": {"rotation": {"z": 90}, "translation": [0, 0.5, 0]}}}},
                 "variants": {"facing": {"n": {}, "e": {"y": 90}, "t": {"transform": {"rotation": {"z": 90}}}}}}""");
        List<JsonObject> north = Assets1122.mergedSubmodels(file, Map.of("facing", "n"), List.of()), east = Assets1122.mergedSubmodels(file, Map.of("facing", "e"), List.of());
        assertEquals(0, angle(north.get(0), "y"));
        assertEquals(90, angle(east.get(0), "y"));
        assertEquals(90, angle(east.get(1), "x"));
        assertEquals(90, angle(east.get(1), "y"));
        Matrix4f part = new Matrix4f().translate(0, 0.5F, 0).rotateZ((float) Math.PI / 2);
        assertTrue(Assets1122.trsr(Assets1122.wholeTransform(north.get(2))).equals(part, 1.0E-4F));
        Matrix4f both = new Matrix4f().rotateY((float) -Math.PI / 2).mul(part);
        assertTrue(Assets1122.trsr(Assets1122.wholeTransform(east.get(2))).equals(both, 1.0E-4F));
        assertFalse(east.get(2).has("x") || east.get(2).has("y"), "the turn is said once");
        assertEquals(json("{\"rotation\": {\"z\": 90}}"), Assets1122.wholeTransform(Assets1122.mergedSubmodels(file, Map.of("facing", "t"), List.of()).get(0)));
    }

    /** Bewitchment's fences: "normal" is the variant of a block without properties, not a second set of defaults. */
    @Test
    void normalSaysNothingAboutAStateThatIsNamed() {
        JsonObject file = json("""
                {"forge_marker": 1, "defaults": {"model": "test:post"}, "variants": {"normal": [{"model": "test:whole"}], "inventory": [{"model": "test:whole"}],
                 "north": {"true": {"submodel": "test:side"}, "false": {}}}}""");
        assertEquals("test:post", Assets1122.mergedVariant(file, Map.of("north", "false")).get("model").getAsString());
        assertEquals("test:whole", Assets1122.mergedVariant(file, Map.of(), List.of("normal")).get("model").getAsString());
        assertEquals("test:whole", Assets1122.mergedVariant(file, Map.of("other", "1")).get("model").getAsString());
    }

    /** Rustic's bushes: a named part in a table that is a list of models to pick from. */
    @Test
    void aPartOfAStateMayBeAList() {
        JsonObject file = json("""
                {"forge_marker": 1, "defaults": {"model": "test:bush", "submodel": {"fruit": {"model": "test:none"}}},
                 "variants": {"berries": {"true": {"submodel": {"fruit": [{"model": "test:one"}, {"model": "test:two", "y": 90}]}}, "false": {}}}}""");
        assertEquals(List.of("test:one", "test:two"), Assets1122.mergedSubmodels(file, Map.of("berries", "true"), List.of()).stream()
                .map(o -> o.get("model").getAsString()).toList());
        assertEquals(List.of("test:none"), Assets1122.mergedSubmodels(file, Map.of("berries", "false"), List.of()).stream().map(o -> o.get("model").getAsString()).toList());
    }

    private static List<String> models(JsonObject file, String side) {
        return Assets1122.mergedSubmodels(file, Map.of("side", side), List.of()).stream().map(o -> o.get("model").getAsString()).toList();
    }

    @Test
    void aMatrixMovesTheModelAsForgeDidIt() {
        JsonObject source = json("{\"transform\": {\"matrix\": [[0, 0, 1, 0.25], [0, 1, 0, 0], [-1, 0, 0, -0.5]]}}");
        JsonObject whole = Assets1122.wholeTransform(source);
        JsonObject file = Assets1122.transformedModel("test:block/part", whole, false);
        Matrix4f modern = new GsonBuilder().registerTypeAdapter(Transformation.class, new TransformationHelper.Deserializer()).create()
                .fromJson(file.get("transform"), Transformation.class).getMatrixCopy();
        Matrix4f forge = ForgeBlockStateV1.mcc$variantState(source.getAsJsonObject("transform")).orElseThrow().apply(Optional.empty()).orElseThrow().mcc$joml();
        assertTrue(modern.equals(forge, 1.0E-4F), modern + "" + forge);
    }
}
