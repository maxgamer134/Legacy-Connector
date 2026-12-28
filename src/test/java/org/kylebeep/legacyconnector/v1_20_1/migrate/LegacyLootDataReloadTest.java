package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's {@code LootDataManager} was a reload listener: a recipe viewer on a remote client made one, registered it with a resource manager of its own and
 * reloaded that to read loot tables no server held for it (the layer's stand-in was not a listener: {@code IncompatibleClassChangeError} at the reload).
 */
class LegacyLootDataReloadTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A resource manager over a few files (path to JSON text). */
    private static ResourceManager resources(Map<String, String> files) {
        Map<Identifier, Resource> all = new HashMap<>();
        files.forEach((path, json) -> all.put(Identifier.parse(path),
                new Resource((PackResources) null, () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))));
        return new ResourceManager() {
            @Override public Set<String> getNamespaces() { return Set.of("test"); }
            @Override public List<Resource> getResourceStack(Identifier id) { return all.containsKey(id) ? List.of(all.get(id)) : List.of(); }
            @Override public Map<Identifier, Resource> listResources(String path, Predicate<Identifier> filter) {
                Map<Identifier, Resource> out = new HashMap<>();
                all.forEach((id, r) -> { if (id.getPath().startsWith(path + "/") && filter.test(id)) out.put(id, r); });
                return out;
            }
            @Override public Map<Identifier, List<Resource>> listResourceStacks(String path, Predicate<Identifier> filter) {
                Map<Identifier, List<Resource>> out = new HashMap<>();
                listResources(path, filter).forEach((id, r) -> out.put(id, List.of(r)));
                return out;
            }
            @Override public Stream<PackResources> listPacks() { return Stream.empty(); }
            @Override public Optional<Resource> getResource(Identifier id) { return Optional.ofNullable(all.get(id)); }
        };
    }

    @Test
    void aManagerIsAReloadListener() {
        assertInstanceOf(PreparableReloadListener.class, new LegacyLootData());
    }

    @Test
    void loadReadsTablesFromTheResourcesAndSkipsBrokenOnes() {
        ResourceManager rm = resources(Map.of(
                "test:loot_table/chests/crate.json", "{\"type\":\"minecraft:chest\",\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\"}]}]}",
                "test:loot_table/broken.json", "{\"pools\":7}"));
        var data = LegacyLootData.load(rm, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        Map<Identifier, Object> tables = data.get(LootDataType.TABLE);
        assertTrue(tables.get(Identifier.parse("test:chests/crate")) instanceof LootTable, "the table is read under its id");
        assertFalse(tables.containsKey(Identifier.parse("test:broken")), "a table that does not parse is left out");
    }

    @Test
    void lookupsOfAnEmptyManagerFindNothing() {
        LegacyLootData empty = new LegacyLootData();
        assertEquals(LootTable.EMPTY, empty.getLootTable(Identifier.parse("test:none")));
        assertNull(empty.getElement(LootDataType.TABLE, Identifier.parse("test:none")));
    }

    private static net.minecraft.core.MappedRegistry<LootTable> tables() {
        return new net.minecraft.core.MappedRegistry<>(LootDataType.TABLE.registryKey(), com.mojang.serialization.Lifecycle.experimental());
    }

    /**
     * At each loot load the 1.20.1 {@code apply} step sees everything the data packs hold, keyed by {@code LootDataId}; nothing is added when no mod hooks
     * it, and the registries are left as they were.
     */
    @Test
    void theLegacyApplyStepSeesTheLoadedLootAndAddsNothingByItself() {
        var registry = tables();
        LootTable chest = LootTable.lootTable().build();
        registry.register(net.minecraft.resources.ResourceKey.create(LootDataType.TABLE.registryKey(), Identifier.parse("test:chest")), chest,
                net.minecraft.core.RegistrationInfo.BUILT_IN);

        assertEquals(0, LegacyLootData.reloaded(List.of(registry)));
        assertEquals(1, registry.size());
        assertEquals(new LegacyLootDataId<>(LootDataType.TABLE, Identifier.parse("test:chest")),
                new LegacyLootDataId<>(LootDataType.TABLE, Identifier.parse("test:chest")));
    }

    /** 1.20.1's {@code LootDataType.parser()} wrote a loot table as JSON (a script mod's data export) and read it back; the stand-in uses the codec. */
    @Test
    void theParserOfALootTypeWritesAndReadsItsJson() {
        LootTable table = LootTable.lootTable().withPool(net.minecraft.world.level.storage.loot.LootPool.lootPool()
                .add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(net.minecraft.world.item.Items.STONE))).build();
        com.google.gson.Gson gson = LegacyLootData.parser(LootDataType.TABLE);

        com.google.gson.JsonElement json = gson.toJsonTree(table);

        assertTrue(json.toString().contains("minecraft:stone"), json.toString());
        LootTable back = gson.fromJson(json, LootTable.class);
        assertTrue(gson.toJsonTree(back).toString().contains("minecraft:stone"), "read back");
    }

    /**
     * A loot table a mod added to the 1.20.1 elements map in a hook on {@code apply} (a library registering tables it built in code) is registered in the
     * 1.21.1 loot registry before it freezes; an id the data packs already hold keeps the data pack's table.
     */
    @Test
    void tablesAHookAddedAreRegisteredAndDataPackTablesWin() {
        var registry = tables();
        LootTable fromPack = LootTable.lootTable().build();
        registry.register(net.minecraft.resources.ResourceKey.create(LootDataType.TABLE.registryKey(), Identifier.parse("test:present")), fromPack,
                net.minecraft.core.RegistrationInfo.BUILT_IN);
        LootTable built = LootTable.lootTable().build();
        LootTable other = LootTable.lootTable().build();
        Map<LegacyLootDataId<?>, Object> elements = new HashMap<>();
        elements.put(new LegacyLootDataId<>(LootDataType.TABLE, Identifier.parse("test:present")), other);
        elements.put(new LegacyLootDataId<>(LootDataType.TABLE, Identifier.parse("test:built")), built);

        assertEquals(1, LegacyLootData.register(elements, Map.of(LootDataType.TABLE, registry)));
        assertTrue(registry.getValue(Identifier.parse("test:built")) == built);
        assertTrue(registry.getValue(Identifier.parse("test:present")) == fromPack);
    }

    @Test
    void theStandInKeepsTheMembersMixinsOfTheLootDataManagerUse() throws ReflectiveOperationException {
        // Mixin1201 keeps mixins of LegacyLootData (MIXIN_TARGET_STAND_INS): their @Shadow fields and their injection point must exist under these names
        assertEquals(Map.class, LegacyLootData.class.getDeclaredField("elements").getType());
        assertEquals(com.google.common.collect.Multimap.class, LegacyLootData.class.getDeclaredField("typeKeys").getType());
        assertEquals(void.class, LegacyLootData.class.getDeclaredMethod("apply", Map.class).getReturnType());
    }

    /**
     * A 1.19.2 hook at the end of {@code LootTables.apply(json, ...)} copies {@code tables} and adds a table its mod builds in code (a library's loot
     * system): the step starts with a map to copy, and the added table reaches 1.21.1's parser as JSON; the JSON's own tables are parsed once.
     */
    @Test
    void aTableAHookAddsInCodeReachesTheParser() {
        Identifier built = Identifier.parse("test:built/in_code");
        Identifier fromJson = Identifier.parse("test:chests/crate");
        LegacyLootData step = new LegacyLootData() {
            @Override
            protected void apply(Map<Identifier, com.google.gson.JsonElement> json, ResourceManager resources,
                    net.minecraft.util.profiling.ProfilerFiller profiler) {
                super.apply(json, resources, profiler);
                // the hook: tables = new HashMap<>(tables); tables.put(id, table)
                tables = new HashMap<>(tables);
                tables.put(built, LootTable.lootTable().withPool(net.minecraft.world.level.storage.loot.LootPool.lootPool()
                        .add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(net.minecraft.world.item.Items.STONE))).build());
            }
        };
        Map<Identifier, com.google.gson.JsonElement> json = new HashMap<>();
        json.put(fromJson, com.google.gson.JsonParser.parseString("{\"pools\":[]}"));
        Map<Identifier, com.google.gson.JsonElement> parsed = new HashMap<>();
        Map<Identifier, Integer> times = new HashMap<>();
        LegacyLootData.run(step, json, (id, j) -> {
            parsed.put(id, j);
            times.merge(id, 1, Integer::sum);
        }, resources(Map.of()), com.mojang.serialization.JsonOps.INSTANCE);
        assertEquals(Set.of(fromJson, built), parsed.keySet());
        assertEquals(1, times.get(fromJson));
        assertTrue(parsed.get(built).toString().contains("minecraft:stone"), parsed.get(built).toString());
        LootTable back = LootTable.DIRECT_CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, parsed.get(built)).getOrThrow();
        assertEquals(1, back.pools.size());
    }

    /**
     * A hook that throws part way (one the loader could not guard: a @Redirect of the parse loop) no longer takes the tables after it with it: the tables not
     * passed on yet are parsed as the hooks before it left them, and none twice.
     */
    @Test
    void aHookThatThrowsPartWayLeavesTheOtherTablesLoaded() {
        Identifier a = Identifier.parse("test:chests/a");
        Identifier b = Identifier.parse("test:chests/b");
        Identifier c = Identifier.parse("test:chests/c");
        LegacyLootData step = new LegacyLootData() {
            @Override
            protected void apply(Map<Identifier, com.google.gson.JsonElement> json, ResourceManager resources,
                    net.minecraft.util.profiling.ProfilerFiller profiler) {
                // the hook passes one table on, then fails
                for (var e : json.entrySet()) {
                    if (e.getKey().equals(b)) throw new IllegalStateException("a legacy hook failed");
                    tableParser().accept(e.getKey(), e.getValue());
                }
            }
        };
        Map<Identifier, com.google.gson.JsonElement> json = new java.util.LinkedHashMap<>();
        for (Identifier id : java.util.List.of(a, b, c)) json.put(id, com.google.gson.JsonParser.parseString("{\"pools\":[]}"));
        Map<Identifier, Integer> times = new HashMap<>();
        LegacyLootData.run(step, json, (id, j) -> times.merge(id, 1, Integer::sum), resources(Map.of()), com.mojang.serialization.JsonOps.INSTANCE);
        assertEquals(Map.of(a, 1, b, 1, c, 1), times);
    }

    /** The loader's guard of a hook's @Inject handler: the JSON is put back as it was before the handler when it throws, deep (a pool added in place too). */
    @Test
    void aGuardedHookThatThrowsLeavesTheJsonAsItWas() {
        Identifier id = Identifier.parse("minecraft:chests/abandoned_mineshaft");
        Map<Identifier, com.google.gson.JsonElement> json = new HashMap<>();
        json.put(id, com.google.gson.JsonParser.parseString("{\"pools\":[{\"rolls\":1}]}"));
        Object snapshot = LootHookGuard1201.snapshot(json);
        json.get(id).getAsJsonObject().getAsJsonArray("pools").add(com.google.gson.JsonParser.parseString("{\"rolls\":0}"));
        json.put(Identifier.parse("test:half"), com.google.gson.JsonParser.parseString("{}"));
        LootHookGuard1201.failed(new IllegalStateException("hook"), "test.Hook.appendTables", json, snapshot);
        assertEquals(Set.of(id), json.keySet());
        assertEquals(1, json.get(id).getAsJsonObject().getAsJsonArray("pools").size());
    }

    /** 1.20.1's two steps of the JSON load have the names and shapes mods inject into (read from Forge 47.4.0 and mods' own mixins), and pass everything on. */
    @Test
    void theParseStepsHaveTheirOldShapeAndPassEverythingOn() throws Exception {
        LegacyLootData.class.getDeclaredMethod("lambda$scheduleElementParse$5", ResourceManager.class, LootDataType.class, Map.class);
        LegacyLootData.class.getDeclaredMethod("lambda$scheduleElementParse$4", LootDataType.class, ResourceManager.class, Map.class, Identifier.class,
                com.google.gson.JsonElement.class);
        Map<Identifier, com.google.gson.JsonElement> json = new HashMap<>();
        json.put(Identifier.parse("test:a"), new com.google.gson.JsonObject());
        json.put(Identifier.parse("test:b"), new com.google.gson.JsonObject());
        var before = Map.copyOf(json);
        for (var type : LootDataType.values().toList()) {
            LegacyLootData.parseHooks(type, json, resources(Map.of()));
            assertEquals(before, json);
        }
    }
}
