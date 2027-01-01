package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A variant of a blockstate file an item registered ("mod:upgrade#upgrade=solar", no model file of that name) is loaded as the model written for that
 * variant. Its variant was dropped: the game was asked for models/item/upgrade.json, which no such mod has, and the mod's own lookups got that.
 */
class ItemVariantModels1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static com.google.gson.JsonObject file() {
        return com.google.gson.JsonParser.parseString("""
                {"forge_marker": 1, "defaults": {"model": "builtin/generated"}, "variants": {
                  "upgrade": {"solar": {"textures": {"layer0": "variantmod:items/solar"}}, "speed": {"textures": {"layer0": "variantmod:items/speed"}}},
                  "inventory": [{}]}}""").getAsJsonObject();
    }

    /** The blockstate file is asked before the model file, so it has to say which variants it has. */
    @Test
    void theFilesOwnVariants() {
        assertTrue(Assets1122.namesVariant(file(), "upgrade=solar"));
        assertTrue(Assets1122.namesVariant(file(), "inventory"));
        assertFalse(Assets1122.namesVariant(file(), "upgrade=other"));
        assertFalse(Assets1122.namesVariant(file(), "upgrade=solar,color=red"));
        assertFalse(Assets1122.namesVariant(file(), "normal"));
        var plain = com.google.gson.JsonParser.parseString("{\"variants\": {\"a=1,b=2\": {\"model\": \"variantmod:x\"}}}").getAsJsonObject();
        assertTrue(Assets1122.namesVariant(plain, "a=1,b=2"));
        assertFalse(Assets1122.namesVariant(plain, "a=1"));
    }

    /** An item's model per metadata: the variant when the file has it, or null, and then the model file is taken. */
    @Test
    void aModelPerMetadataComesFromTheNamedVariant() {
        var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
        var solar = Assets1122.namedVariantModel(new ModelResourceLocation("variantmod:upgrade", "upgrade=solar"), out, file());
        assertEquals("variantmod:items/solar", solar.getAsJsonObject("textures").get("layer0").getAsString());
        assertNull(Assets1122.namedVariantModel(new ModelResourceLocation("variantmod:upgrade", "upgrade=other"), out, file()));
        assertNull(Assets1122.namedVariantModel(new ModelResourceLocation("variantmod:upgrade", "inventory"), out, null));
    }

    /** An item variant whose model a mod's own loader makes has no model file: until the loader's model is in place it is a flat sprite, not a missing file. */
    @Test
    void aLoaderMadeModelIsNotAskedForAsAFile() {
        var loader = new legacyconnector.v1_12_2.net.minecraftforge.client.model.ICustomModelLoader() {
            @Override
            public boolean accepts(ResourceLocation location) {
                return location.getNamespace().equals("variantmod") && location.getPath().contains("made_model");
            }

            @Override
            public legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel loadModel(ResourceLocation location) {
                return null;
            }

            @Override
            public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager manager) {}
        };
        legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry.registerLoader(loader);
        var file = com.google.gson.JsonParser.parseString("""
                {"forge_marker": 1, "variants": {"inventory": {"model": "variantmod:%s_model", "textures": {"base": "variantmod:items/glove", "gem": "variantmod:items/gem"}}}}
                """.formatted("made")).getAsJsonObject();
        var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
        var made = Assets1122.namedVariantModel(new ModelResourceLocation("variantmod:glove", "inventory"), out, file);
        assertEquals("minecraft:item/generated", made.get("parent").getAsString());
        assertEquals("variantmod:items/glove", made.getAsJsonObject("textures").get("layer0").getAsString());
        file.getAsJsonObject("variants").getAsJsonObject("inventory").addProperty("model", "variantmod:absent_model");
        var absent = Assets1122.namedVariantModel(new ModelResourceLocation("variantmod:glove", "inventory"), out, file);
        assertEquals("variantmod:block/absent_model", absent.get("parent").getAsString());
    }

    /** The item names variant "solar" of a file that is there twice, as blockstate file and as model file: it draws the variant, another one keeps the file. */
    @Test
    void theNamedVariantIsWrittenBesideTheModelFile(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var assets = java.nio.file.Files.createDirectories(dir.resolve("assets/variantfiles"));
        java.nio.file.Files.createDirectories(assets.resolve("blockstates"));
        java.nio.file.Files.createDirectories(assets.resolve("models/item"));
        java.nio.file.Files.writeString(assets.resolve("blockstates/both.json"), file().toString());
        java.nio.file.Files.writeString(assets.resolve("models/item/both.json"), "{\"parent\": \"item/generated\"}");
        var thread = Thread.currentThread();
        var before = thread.getContextClassLoader();
        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {dir.toUri().toURL()}, before)) {
            thread.setContextClassLoader(loader);
            var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
            var named = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("variantfiles", "named");
            assertTrue(Assets1122.writeNamedVariant(new ModelResourceLocation("variantfiles:both", "upgrade=solar"), named, java.util.Set.of(), out));
            var model = com.google.gson.JsonParser.parseString(new String(out.get("assets/legacyconnector/models/item/legacy_variant/variantfiles/named.json").get(),
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("variantmod:items/solar", model.getAsJsonObject("textures").get("layer0").getAsString());
            assertEquals("legacyconnector:item/legacy_variant/variantfiles/named", Assets1122.collidingItemModels().get(named).toString());

            var other = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("variantfiles", "other");
            assertFalse(Assets1122.writeNamedVariant(new ModelResourceLocation("variantfiles:both", "upgrade=other"), other, java.util.Set.of(), out));
            assertNull(Assets1122.collidingItemModels().get(other));
        } finally {
            thread.setContextClassLoader(before);
        }
    }

    /** A thousand items that name one variant draw one generated model: the game bakes a model per file, 1.12 baked one per location. */
    @Test
    void itemsOfOneVariantShareItsFile(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var states = java.nio.file.Files.createDirectories(dir.resolve("assets/variantshared/blockstates"));
        java.nio.file.Files.writeString(states.resolve("many.json"), file().toString().replace("items/", "items/shared_"));
        java.nio.file.Files.writeString(java.nio.file.Files.createDirectories(dir.resolve("assets/variantshared/models/item")).resolve("many.json"), "{\"parent\": \"item/generated\"}");
        var thread = Thread.currentThread();
        var before = thread.getContextClassLoader();
        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {dir.toUri().toURL()}, before)) {
            thread.setContextClassLoader(loader);
            var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
            var models = new java.util.HashSet<Object>();
            for (int i = 0; i < 1000; i++) {
                var item = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("variantshared", "item_" + i);
                assertTrue(Assets1122.writeNamedVariant(new ModelResourceLocation("variantshared:many", "upgrade=solar"), item, java.util.Set.of(), out));
                models.add(Assets1122.collidingItemModels().get(item));
            }
            assertEquals(1, models.size());
            assertEquals(1, out.keySet().stream().filter(k -> k.contains("legacy_variant/variantshared")).count());
            var speed = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("variantshared", "speed");
            assertTrue(Assets1122.writeNamedVariant(new ModelResourceLocation("variantshared:many", "upgrade=speed"), speed, java.util.Set.of(), out));
            assertFalse(models.contains(Assets1122.collidingItemModels().get(speed)), "another variant is another model");
        } finally {
            thread.setContextClassLoader(before);
        }
    }

    /**
     * An item of several parts takes the variant's textures when its own file is a Forge one, whatever file was translated last: after a resource reload
     * that is the last block of the load before, and items lost their textures when it was a vanilla file.
     */
    @Test
    @SuppressWarnings("unchecked")
    void thePartsTexturesDependOnTheItemsOwnFile() throws Exception {
        var field = Assets1122.class.getDeclaredField("FORGE_MARKER");
        field.setAccessible(true);
        var marker = (ThreadLocal<Boolean>) field.get(null);
        try {
            for (boolean last : new boolean[] {true, false}) {
                marker.set(last);
                var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
                String texture = "variantmod:blocks/part_" + last;
                var file = com.google.gson.JsonParser.parseString("""
                        {"forge_marker": 1, "defaults": {"model": "minecraft:cube_all", "textures": {"all": "%s"}}, "variants": {
                          "inventory": [{"submodel": {"side": {"model": "minecraft:cube_all", "y": 90}}}]}}""".formatted(texture)).getAsJsonObject();
                var model = Assets1122.namedVariantModel(new ModelResourceLocation("variantmod:parts_" + last, "inventory"), out, file);
                assertEquals(2, model.getAsJsonObject("children").size());
                for (var part : model.getAsJsonObject("children").entrySet()) {
                    String name = part.getValue().getAsJsonObject().get("model").getAsString();
                    var written = out.get("assets/variantmod/models/" + name.substring(name.indexOf(':') + 1) + ".json");
                    assertTrue(written != null, name + " is the plain model, without the variant's textures");
                    assertTrue(new String(written.get(), java.nio.charset.StandardCharsets.UTF_8).contains(texture));
                }
                assertEquals(last, marker.get(), "the file being translated around it keeps its own");
            }
        } finally {
            marker.remove();
        }
    }

    @Test
    void aBlockstateVariantIsItsOwnModel() {
        var solar = new ModelResourceLocation("variantmod:upgrade", "upgrade=solar");
        var plain = new ResourceLocation("variantmod", "clip");
        ModelLoader.registerItemVariants(new Item(), solar, plain);
        assertEquals("variantmod:item/upgrade", ModelLoader.mcc$allItemVariantModels().get(solar.toString()).toString(), "nothing written: the file");

        var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
        assertEquals("variantmod:item/lc1122/mesh/upgrade_upgrade_solar", Assets1122.variantItemModel(solar, out, file()));
        assertTrue(out.containsKey("assets/variantmod/models/item/lc1122/mesh/upgrade_upgrade_solar.json"));
        var written = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("variantmod", "item/lc1122/mesh/upgrade_upgrade_solar");
        var models = ModelLoader.mcc$allItemVariantModels();
        assertEquals(written, models.get(solar.toString()));
        assertEquals("variantmod:item/clip", models.get(plain.toString()).toString());
    }

    /** Two models given to one item and metadata: the later one shows, the earlier one is loaded too, as Forge baked every model it was told. */
    @Test
    void aReplacedModelIsStillLoaded() {
        var item = new Item();
        var flat = new ModelResourceLocation("variantmod:katana_flat", "inventory");
        var solid = new ModelResourceLocation("variantmod:katana", "inventory");
        ModelLoader.setCustomModelResourceLocation(item, 0, flat);
        assertTrue(ModelLoader.mcc$itemVariants(item).isEmpty());
        ModelLoader.setCustomModelResourceLocation(item, 0, solid);
        ModelLoader.setCustomModelResourceLocation(item, 0, solid);
        assertEquals(java.util.Set.of(flat), ModelLoader.mcc$itemVariants(item));
        assertEquals(solid, ModelLoader.mcc$registeredLocations(item.delegate).get(0));
        assertTrue(ModelLoader.mcc$allItemVariantModels().containsKey(flat.toString()));

        // without a model file its model is the blockstate file's, whose "inventory" variant only names itself: all is in the defaults
        var file = com.google.gson.JsonParser.parseString("""
                {"forge_marker": 1, "defaults": {"model": "builtin/generated", "textures": {"layer0": "variantmod:item/katana"}},
                 "variants": {"normal": [{}], "inventory": [{}]}}""").getAsJsonObject();
        var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
        assertEquals("variantmod:item/lc1122/mesh/katana_flat_inventory", Assets1122.variantItemModel(flat, out, file));
        var model = com.google.gson.JsonParser.parseString(new String(out.get("assets/variantmod/models/item/lc1122/mesh/katana_flat_inventory.json").get(),
                java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("minecraft:item/generated", model.get("parent").getAsString());
        assertEquals("variantmod:item/katana", model.getAsJsonObject("textures").get("layer0").getAsString());
        assertEquals("variantmod:item/lc1122/mesh/katana_flat_inventory", ModelLoader.mcc$allItemVariantModels().get(flat.toString()).toString());
    }
}
