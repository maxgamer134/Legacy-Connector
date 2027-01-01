package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Test;

/** A 1.20.1 mod's own data reads ({@link PackPaths1201#getResource} and friends): the 1.21.1 folder first, the path as written after it. */
class PackPathsReads1201Test {
    private static final Resource TEMPLATE = new Resource(null, () -> new ByteArrayInputStream(new byte[0]));
    private static final Resource OLD = new Resource(null, () -> new ByteArrayInputStream(new byte[0]));

    private static ResourceProvider provider(Map<String, Resource> files) {
        return loc -> Optional.ofNullable(files.get(loc.toString()));
    }

    @Test
    void aLegacyFolderIsReadFromTheModernOne() throws Exception {
        ResourceProvider p = provider(Map.of("mod:structure/tower/realm.nbt", TEMPLATE, "mod:tags/item/gems.json", TEMPLATE));
        assertSame(TEMPLATE, PackPaths1201.getResource(p, ResourceLocation.parse("mod:structures/tower/realm.nbt")).orElseThrow());
        assertSame(TEMPLATE, PackPaths1201.getResourceOrThrow(p, ResourceLocation.parse("mod:tags/items/gems.json")));
        assertTrue(PackPaths1201.open(p, ResourceLocation.parse("mod:structures/tower/realm.nbt")) != null);
    }

    @Test
    void thePathAsWrittenStillAnswersWhenTheModernOneIsMissing() {
        ResourceProvider p = provider(Map.of("mod:structures/old.nbt", OLD, "mod:textures/block/a.png", OLD));
        assertSame(OLD, PackPaths1201.getResource(p, ResourceLocation.parse("mod:structures/old.nbt")).orElseThrow());
        assertSame(OLD, PackPaths1201.getResource(p, ResourceLocation.parse("mod:textures/block/a.png")).orElseThrow());
    }

    private static Resource json(String text) {
        return new Resource(null, () -> new ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static com.google.gson.JsonElement read(ResourceProvider p, String loc) throws Exception {
        try (var in = PackPaths1201.open(p, ResourceLocation.parse(loc))) {
            return com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    @Test
    void aRecipeReadUnderTheLegacyFolderHasTheShapeItsModWrote() throws Exception {
        ResourceProvider p = provider(Map.of(
                "mod:recipe/sign.json", json("""
                        {"type":"minecraft:crafting_shaped","pattern":["1"],"key":{"1":{"item":"minecraft:stick"}},
                         "result":{"id":"mod:sign","count":2,"components":{"minecraft:custom_data":"{A:1}"}},
                         "neoforge:conditions":[{"type":"neoforge:not","value":{"type":"neoforge:mod_loaded","modid":"x"}},{"type":"mod:flag","flag":"sign"}]}"""),
                "mod:recipe/kept.json", json("""
                        {"type":"mod:press","result":{"id":"mod:plate"},"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"y"}],
                         "legacyconnector:original":{"type":"mod:press","result":"mod:plate","time":20}}"""),
                "mod:recipe/odd.json", json("not json {")));
        assertEquals(com.google.gson.JsonParser.parseString("""
                {"type":"minecraft:crafting_shaped","pattern":["1"],"key":{"1":{"item":"minecraft:stick"}},
                 "result":{"item":"mod:sign","count":2,"nbt":"{A:1}"},
                 "conditions":[{"type":"forge:not","value":{"type":"forge:mod_loaded","modid":"x"}},{"type":"mod:flag","flag":"sign"}]}"""),
                read(p, "mod:recipes/sign.json"));
        assertEquals(com.google.gson.JsonParser.parseString("""
                {"type":"mod:press","result":"mod:plate","time":20,"conditions":[{"type":"forge:mod_loaded","modid":"y"}]}"""),
                read(p, "mod:recipes/kept.json"));
        try (var in = PackPaths1201.open(p, ResourceLocation.parse("mod:recipes/odd.json"))) {
            assertEquals("not json {", new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        // the 1.21.1 path is the file as converted (the game's own reads)
        assertTrue(read(p, "mod:recipe/sign.json").getAsJsonObject().getAsJsonObject("result").has("id"));
    }

    @Test
    void aMissingFileNamesTheLocationTheModAskedFor() {
        var e = assertThrows(FileNotFoundException.class, () -> PackPaths1201.getResourceOrThrow(provider(Map.of()), ResourceLocation.parse("mod:loot_tables/a.json")));
        assertTrue(e.getMessage().equals("mod:loot_tables/a.json"), e.getMessage());
    }

    @Test
    void aListingWrappedTwiceTranslatesOnce() {
        // a bridged pack whose bridged subclass lists through super: the outer wrapper is handed to the inner bridge
        java.util.List<String> seen = new java.util.ArrayList<>();
        net.minecraft.server.packs.PackResources.ResourceOutput caller = (loc, in) -> seen.add(loc.toString());
        var outer = PackPaths1201.output(net.minecraft.server.packs.PackType.SERVER_DATA, caller);
        var inner = PackPaths1201.output(net.minecraft.server.packs.PackType.SERVER_DATA, outer);
        assertSame(outer, inner);
        inner.accept(ResourceLocation.parse("mod:tags/items/gems.json"), () -> new ByteArrayInputStream(new byte[0]));
        assertEquals(java.util.List.of("mod:tags/item/gems.json"), seen);
    }

    /**
     * ATM9 census: a 1.20.1 listener over "recipes" listed the pack's kubejs data, respelt to recipe/..., and stripped "recipes/" from it: the id
     * occultism:iner/ores/thorium_ore. A caller asking in the 1.20.1 spelling gets the pack's own locations; one asking in the 1.21.1 one, respelt ones.
     */
    @Test
    void aListingKeepsTheSpellingItWasAskedIn() {
        java.util.List<String> seen = new java.util.ArrayList<>();
        net.minecraft.server.packs.PackResources.ResourceOutput caller = (loc, in) -> seen.add(loc.toString());
        var data = net.minecraft.server.packs.PackType.SERVER_DATA;
        PackPaths1201.output(data, "recipes", caller).accept(ResourceLocation.parse("occultism:recipes/miner/ores/thorium_ore.json"), () -> null);
        PackPaths1201.output(data, "recipe", caller).accept(ResourceLocation.parse("occultism:recipes/miner/ores/thorium_ore.json"), () -> null);
        PackPaths1201.output(data, "tags/item", caller).accept(ResourceLocation.parse("mod:tags/items/gems.json"), () -> null);
        assertEquals(java.util.List.of("occultism:recipes/miner/ores/thorium_ore.json", "occultism:recipe/miner/ores/thorium_ore.json",
                "mod:tags/item/gems.json"), seen);
    }

    private static net.minecraft.server.packs.resources.ResourceManager manager(Map<String, java.util.List<Resource>> files) {
        return (net.minecraft.server.packs.resources.ResourceManager) java.lang.reflect.Proxy.newProxyInstance(PackPathsReads1201Test.class.getClassLoader(),
                new Class<?>[] {net.minecraft.server.packs.resources.ResourceManager.class}, (self, method, args) -> {
                    boolean stacks = method.getName().equals("listResourceStacks");
                    if (!stacks && !method.getName().equals("listResources")) throw new UnsupportedOperationException(method.getName());
                    Map<ResourceLocation, Object> out = new java.util.HashMap<>();
                    files.forEach((name, all) -> {
                        ResourceLocation loc = ResourceLocation.parse(name);
                        @SuppressWarnings("unchecked") var filter = (java.util.function.Predicate<ResourceLocation>) args[1];
                        if (loc.getPath().startsWith(args[0] + "/") && filter.test(loc)) out.put(loc, stacks ? all : all.get(all.size() - 1));
                    });
                    return out;
                });
    }

    /** A mod's own listing by the folder's old name (a hook of the game's scan is handed that name too): today's folder, in the old spelling, so its id is cut out right. */
    @Test
    void aLegacyFolderIsListedFromTheModernOne() {
        ResourceLocation chest = ResourceLocation.parse("mod:loot_tables/chests/a.json"), own = ResourceLocation.parse("mod:loot_tables/b.json");
        var m = manager(Map.of("mod:loot_table/chests/a.json", java.util.List.of(OLD, TEMPLATE), "mod:loot_tables/b.json", java.util.List.of(OLD),
                "mod:loot_tables/chests/a.json", java.util.List.of(OLD), "mod:loot_table/readme.txt", java.util.List.of(OLD), "mod:lang/a.json", java.util.List.of(OLD)));
        var converter = net.minecraft.resources.FileToIdConverter.json("loot_tables");
        Map<ResourceLocation, Resource> found = PackPaths1201.listMatchingResources(converter, m);
        assertEquals(Map.of(chest, TEMPLATE, own, OLD), found);
        assertEquals(ResourceLocation.parse("mod:chests/a"), converter.fileToId(chest));
        assertEquals(Map.of(chest, java.util.List.of(OLD, OLD, TEMPLATE), own, java.util.List.of(OLD)), PackPaths1201.listMatchingResourceStacks(converter, m));
        assertEquals(found, org.kylebeep.legacyconnector.v1_19_2.migrate.Packs1192.listResources(m, "loot_tables/", loc -> loc.getPath().endsWith(".json")));
        assertEquals(java.util.Set.of(chest, own),
                org.kylebeep.legacyconnector.v1_19_2.migrate.Packs1192.listResourceStacks(m, "loot_tables/", loc -> loc.getPath().endsWith(".json")).keySet());
        assertEquals(java.util.Set.of(ResourceLocation.parse("mod:lang/a.json")), PackPaths1201.listResources(m, "lang", loc -> true).keySet());
    }
}
