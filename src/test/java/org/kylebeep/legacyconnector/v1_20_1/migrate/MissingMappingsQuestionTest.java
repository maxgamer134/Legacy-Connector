package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.WorldQuestion;

/**
 * Forge asked about missing entries up to 1.15.2 and only logged them from 1.16.5 on: the world says which mods are of the first kind. Asked about is what
 * their Forge saved: the registries of {@code GameData.init} without {@code disableSaving} (1.13.2-25.0.223, 1.14.4-28.2.26, 1.15.2-31.2.57) and mods' own.
 */
class MissingMappingsQuestionTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static CompoundTag fml(String asking) throws Exception {
        return TagParser.parseTag("{Registries:{\"minecraft:item\":{ids:[{K:\"oldmod:gone\",V:1},{K:\"newmod:gone\",V:2},{K:\"minecraft:stick\",V:3}]},"
                + "\"minecraft:sound_event\":{ids:[{K:\"oldmod:noise\",V:1}]}}" + asking + "}");
    }

    private static WorldQuestion ask(String asking, boolean newer) throws Exception {
        WorldQuestion.begin();
        MissingMappings1201.question(fml(asking), ns -> newer);
        return WorldQuestion.take();
    }

    /** 1.16.5 to 1.20.1: only an installed mod that did not load is asked about, never one that was taken out. */
    @Test
    void aModThatFailedToLoadIsAskedAbout() throws Exception {
        WorldQuestion.begin();
        MissingMappings1201.questionFailed(fml(""), java.util.Set.of());
        assertNull(WorldQuestion.take());
        MissingMappings1201.questionFailed(fml(""), java.util.Set.of("absentmod", "minecraft"));
        assertNull(WorldQuestion.take(), "nothing of theirs is missing: the game's own names are there");
        MissingMappings1201.questionFailed(fml(""), java.util.Set.of("newmod"));
        WorldQuestion q = WorldQuestion.take();
        assertNotNull(q);
        assertFalse(q.isRefusal());
        String text = q.message(true).getString();
        assertTrue(text.contains("did not load"), text);
        assertTrue(text.contains("newmod: gone"), text);
        assertFalse(text.contains("oldmod"), text);
    }

    @Test
    void onlyModsOfTheVersionsThatAskedAreAskedAbout() throws Exception {
        assertNull(ask("", false), "a world of an earlier build does not say");
        WorldQuestion q = ask(",LegacyConnectorAsking:{oldmod:\"1.14.4\"}", false);
        assertNotNull(q);
        assertFalse(q.isRefusal());
        String text = q.message(true).getString();
        assertTrue(text.contains("oldmod: gone"), text);
        assertFalse(text.contains("newmod"), text);
        assertTrue(text.contains("oldmod (sound_event): noise"), text);
        assertNull(ask(",LegacyConnectorAsking:{oldmod:\"1.14.4\"}", true), "its mod is one for a later version now");
    }

    /** Forge 1.13.2 to 1.15.2 noted such a name in a list nothing read: neither a question nor a closed world. */
    @Test
    void aModThatAnswersWithFailKeepsNoWorldClosed() throws Exception {
        CompoundTag world = TagParser.parseTag("{Registries:{\"minecraft:item\":{ids:[{K:\"oldmod:needed\",V:1},{K:\"oldmod:other\",V:2}]}},LegacyConnectorAsking:{oldmod:\"1.15.2\"}}");
        WorldQuestion.begin();
        MissingMappings1201.apply(world.getCompound("Registries"), event -> event.getAllMappings(net.minecraft.core.registries.Registries.ITEM).stream()
                .filter(m -> m.getKey().getPath().equals("needed")).forEach(legacyconnector.v1_20_1.net.minecraftforge.registries.MissingMappingsEvent.Mapping::fail));
        MissingMappings1201.question(world, ns -> false);
        WorldQuestion q = WorldQuestion.take();
        assertNotNull(q, "the other one has no answer");
        assertFalse(q.isRefusal());
        String text = q.message(true).getString();
        assertTrue(text.contains("oldmod: other"), text);
        assertFalse(text.contains("needed"), text);
    }

    private static final String[] SAVED_1132 = {"minecraft:block", "minecraft:item", "minecraft:entity_type", "minecraft:mob_effect", "minecraft:worldgen/biome",
            "minecraft:sound_event", "minecraft:potion", "legacyconnector:legacy_enchantment", "minecraft:villager_profession"};
    private static final String[] SAVED_SINCE_1144 = {"minecraft:fluid", "minecraft:painting_variant", "minecraft:stat_type", "minecraft:point_of_interest_type",
            "minecraft:memory_module_type"};
    private static final String[] NOT_SAVED = {"minecraft:block_entity_type", "minecraft:particle_type", "minecraft:menu", "minecraft:recipe_serializer",
            "minecraft:sensor_type", "minecraft:schedule", "minecraft:activity", "minecraft:worldgen/feature", "minecraft:worldgen/carver"};

    private static String everyRegistry() {
        StringBuilder out = new StringBuilder();
        for (String[] some : new String[][] {SAVED_1132, SAVED_SINCE_1144, NOT_SAVED}) {
            for (String name : some) out.append(out.isEmpty() ? "" : ",").append('"').append(name).append("\":{ids:[{K:\"oldmod:").append(entry(name)).append("\",V:1}]}");
        }
        return out.toString();
    }

    private static String entry(String registry) {
        return "gone_" + registry.replaceAll("[:/]", "_");
    }

    private static String text(CompoundTag world) {
        WorldQuestion.begin();
        MissingMappings1201.question(world, ns -> false);
        WorldQuestion q = WorldQuestion.take();
        return q == null ? "" : q.message(true).getString();
    }

    private static void asked(String text, boolean yes, String... registries) {
        for (String name : registries) org.junit.jupiter.api.Assertions.assertEquals(yes, text.contains(entry(name) + "\n") || text.endsWith(entry(name)) || text.contains(entry(name) + ","), name + " in " + text);
    }

    @Test
    void whatTheForgeOfTheModSavedIsCompared() throws Exception {
        String now = text(TagParser.parseTag("{Registries:{" + everyRegistry() + "},LegacyConnectorAsking:{oldmod:\"1.15.2\"}}"));
        asked(now, true, SAVED_1132);
        asked(now, true, SAVED_SINCE_1144);
        asked(now, false, NOT_SAVED);
        String older = text(TagParser.parseTag("{Registries:{" + everyRegistry() + "},LegacyConnectorAsking:{oldmod:\"1.13.2\"}}"));
        asked(older, true, SAVED_1132);
        asked(older, false, SAVED_SINCE_1144);
        asked(older, false, NOT_SAVED);
    }

    /** A biome is data in 1.21.1 and comes with the world: the one a mod registers in code is there before. */
    @Test
    void aBiomeAModStillRegistersIsNoLossAndARenamedOneIsFoundInTheWorld() throws Exception {
        var biomes = net.minecraft.core.registries.Registries.BIOME;
        var id = net.minecraft.resources.ResourceLocation.parse("oldmod:hills");
        var old = net.minecraft.resources.ResourceLocation.parse("oldmod:mounds");
        var biome = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(biomes).getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).value();
        @SuppressWarnings({"unchecked", "rawtypes"})
        net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> code = (net.minecraft.core.Registry) org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registry("BIOME");
        org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.register(code, id, biome);

        MissingMappings1201.resetNames();
        CompoundTag saved = MissingMappings1201.snapshot(java.util.Set.of("oldmod"));
        MissingMappings1201.resetNames();
        assertTrue(saved.getCompound("minecraft:worldgen/biome").toString().contains("oldmod:hills"), saved.toString());

        CompoundTag world = TagParser.parseTag("{Registries:{\"minecraft:worldgen/biome\":{ids:[{K:\"oldmod:hills\",V:0},{K:\"oldmod:mounds\",V:1},{K:\"minecraft:plains\",V:2}]}},"
                + "LegacyConnectorAsking:{oldmod:\"1.14.4\"}}");
        assertTrue(text(world).contains("oldmod (biome): mounds"), text(world));
        assertFalse(text(world).contains("hills"), text(world));
        assertFalse(text(world).contains("plains"), text(world));
        try {
            MissingMappings1201.apply(world.getCompound("Registries"), event -> event.getAllMappings(biomes).forEach(m -> m.remap(biome)));
            org.junit.jupiter.api.Assertions.assertEquals("", text(world), "the mod named the new one");
            var loaded = new net.minecraft.core.MappedRegistry<>(biomes, com.mojang.serialization.Lifecycle.stable());
            net.minecraft.core.Registry.register(loaded, id, biome);
            MissingMappings1201.onServerStarting(new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(java.util.List.of(loaded)));
            org.junit.jupiter.api.Assertions.assertSame(biome, loaded.get(old), "a chunk saved with the old name");
            assertTrue(MissingMappings1201.snapshot(java.util.Set.of("oldmod")).getCompound("minecraft:worldgen/biome").getList("aliases", 10).toString().contains("oldmod:mounds"));
        } finally {
            MissingMappings1201.clear();
            MissingMappings1201.resetNames();
        }
    }

    @Test
    void aRegistryNobodyMakesAnyMoreIsAskedAboutFirstAndAlone() throws Exception {
        CompoundTag world = TagParser.parseTag("{LegacyConnectorAsking:{oldmod:\"1.14.4\"},LegacyConnectorRegistries:{\"oldmod:runes\":\"oldmod\",\"oldmod:shown\":\"oldmod\"}}");
        world.put("Registries", TagParser.parseTag("{\"oldmod:runes\":{ids:[{K:\"oldmod:rune\",V:0}]},\"minecraft:item\":{ids:[{K:\"oldmod:gone\",V:1}]}}"));
        WorldQuestion.begin();
        MissingMappings1201.question(world, ns -> false);
        WorldQuestion first = WorldQuestion.take();
        String text = first.message(true).getString();
        assertTrue(text.contains("runes") && text.contains("shown"), "an empty one too: " + text);
        assertFalse(text.contains("gone"), text);
        String then = first.next().message(true).getString();
        assertTrue(then.contains("oldmod: gone"), then);
        assertFalse(then.contains("rune"), "its entries went with it: " + then);

        WorldQuestion.begin();
        MissingMappings1201.question(world, ns -> true);
        assertNull(WorldQuestion.take(), "its mod is one for a later version now");
    }

    /** Names of the game's registries stand in for mods' here. */
    @Test
    void notedAreTheRegistriesForgeSavedAndTheGameHas() {
        make("minecraft:menu", true);
        make("minecraft:particle_type", false);
        make("oldmod:on_no_bus", true);
        CompoundTag world = new CompoundTag();
        MissingMappings1201.writeAsking(world, java.util.Map.of("oldmod", "1.15.2"));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of("minecraft:menu"), world.getCompound("LegacyConnectorRegistries").getAllKeys());
        org.junit.jupiter.api.Assertions.assertEquals("", text(world), "one that never reached the game is not missed");
    }

    private static void make(String name, boolean save) {
        var id = net.minecraft.resources.ResourceLocation.parse(name);
        var builder = new legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder<Object>().setName(id);
        if (!save) builder.disableSaving();
        builder.mcc$runCreate(net.minecraft.resources.ResourceKey.createRegistryKey(id));
    }

    /** A painting is data too; a deferred register's are recorded in a place of their own. */
    @Test
    void aPaintingOfADeferredRegisterIsNoLoss() throws Exception {
        var paintings = net.minecraft.core.registries.Registries.PAINTING_VARIANT;
        var made = new net.minecraft.world.entity.decoration.PaintingVariant(2, 1, net.minecraft.resources.ResourceLocation.parse("oldmod:sea"));
        var register = net.neoforged.neoforge.registries.DeferredRegister.create(paintings, "oldmod");
        legacyconnector.v1_20_1.ForgeApi1201.drRegister(register, "sea", () -> made);
        CompoundTag world = TagParser.parseTag("{Registries:{\"minecraft:painting_variant\":{ids:[{K:\"oldmod:sea\",V:0},{K:\"oldmod:lake\",V:1}]}},LegacyConnectorAsking:{oldmod:\"1.15.2\"}}");
        String text = text(world);
        assertTrue(text.contains("oldmod (motive): lake"), text);
        assertFalse(text.contains("sea"), text);
        MissingMappings1201.resetNames();
        try {
            assertTrue(MissingMappings1201.snapshot(java.util.Set.of("oldmod")).getCompound("minecraft:painting_variant").toString().contains("oldmod:sea"));
            java.util.List<String> posted = new java.util.ArrayList<>();
            MissingMappings1201.apply(world.getCompound("Registries"), event -> event.getAllMappings(paintings).forEach(m -> {
                posted.add(m.getKey().toString());
                m.remap(made);
            }));
            org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("oldmod:lake"), posted, "the event names what is gone alone");
            org.junit.jupiter.api.Assertions.assertEquals("", text(world), "and the mod named the new one");
        } finally {
            MissingMappings1201.clear();
            MissingMappings1201.resetNames();
        }
    }

    /** The registry is still made: its entries are compared like the game's ({@code minecraft:menu} stands in for a mod's here). */
    @Test
    void theEntriesOfAModsRegistryAreCompared() throws Exception {
        String asking = "Registries:{\"minecraft:menu\":{ids:[{K:\"oldmod:gone\",V:0}]}},LegacyConnectorAsking:{oldmod:\"1.14.4\"}";
        org.junit.jupiter.api.Assertions.assertEquals("", text(TagParser.parseTag("{" + asking + "}")));
        String text = text(TagParser.parseTag("{" + asking + ",LegacyConnectorRegistries:{\"minecraft:menu\":\"oldmod\"}}"));
        assertTrue(text.contains("oldmod (menu): gone"), text);
    }

    @Test
    void aliasesOfRegistriesNobodyMakesNowStayInTheWorld() throws Exception {
        CompoundTag registries = TagParser.parseTag("{\"oldmod:spells\":{ids:[{K:\"oldmod:b\",V:1}],aliases:[{K:\"oldmod:a\",V:\"oldmod:b\"}]},"
                + "\"minecraft:item\":{ids:[],aliases:[{K:\"oldmod:c\",V:\"oldmod:d\"}]}}");
        try {
            MissingMappings1201.keepUnused(registries, true);
            CompoundTag out = new CompoundTag();
            MissingMappings1201.writeUnused(out);
            assertEquals(java.util.Set.of("oldmod:spells"), out.getAllKeys(), "the snapshot has the others");
            assertEquals(registries.getCompound("oldmod:spells").get("aliases"), out.getCompound("oldmod:spells").get("aliases"));
            // a start without any mod of these versions
            CompoundTag root = new CompoundTag();
            root.put("fml", new CompoundTag());
            root.getCompound("fml").put("Registries", registries);
            MissingMappings1201.onLevelRead(root);
            MissingMappings1201.clearAliases();
            CompoundTag next = new CompoundTag();
            MissingMappings1201.onLevelWrite(next);
            CompoundTag kept = next.getCompound("fml").getCompound("Registries");
            for (String name : registries.getAllKeys()) assertEquals(registries.getCompound(name).get("aliases"), kept.getCompound(name).get("aliases"), name);
        } finally {
            MissingMappings1201.clear();
        }
    }

    @Test
    void aRingInTheSnapshotDoesNotStopTheReading() throws Exception {
        try {
            MissingMappings1201.apply(TagParser.parseTag("{\"minecraft:item\":{ids:[],aliases:[{K:\"oldmod:a\",V:\"oldmod:b\"},{K:\"oldmod:b\",V:\"oldmod:a\"},"
                    + "{K:\"oldmod:c\",V:\"minecraft:stick\"}]}}"), e -> {});
            var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
            assertEquals("minecraft:stick", items.resolve(net.minecraft.resources.ResourceLocation.parse("oldmod:c")).toString());
        } finally {
            MissingMappings1201.clear();
        }
    }

    @Test
    void theLayersDeepslateFormOfAnOreThatIsThere() {
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var name = net.minecraft.resources.ResourceLocation.parse("minecraft:stick_deepslate");
        try {
            org.junit.jupiter.api.Assertions.assertFalse(MissingMappings1201.twin(items.key().location(), items, name, ns -> false), "another version's mod has its own");
            org.junit.jupiter.api.Assertions.assertTrue(MissingMappings1201.twin(items.key().location(), items, name, ns -> true));
            assertEquals("minecraft:stick", items.resolve(name).toString());
        } finally {
            MissingMappings1201.clear();
        }
    }
}
