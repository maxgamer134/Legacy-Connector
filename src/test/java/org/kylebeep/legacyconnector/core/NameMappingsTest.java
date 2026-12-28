package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.NameMappings.Entry;
import org.kylebeep.legacyconnector.core.NameMappings.Kind;

@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class NameMappingsTest {
    @AfterEach
    void forget() {
        for (Kind k : Kind.values()) NameMappings.configureForTest(k, null);
        LearnedNames.resetForTests();
    }

    // ------------------------------------------------------------------ subtypes renamed between builds

    private static Identifier rl(String path) {
        return Identifier.fromNamespaceAndPath("testmod", path);
    }

    @Test
    void aSubtypeTheModNamesDifferentlyNowTakesTheNewIdAndItsOldIdResolvesToIt() {
        LearnedNames.useForTests(java.util.Map.of("testmod\tflower_3", "green"));
        var now = NameMappings.subtype(Kind.BLOCK_ITEM, rl("flower"), 3, null, () -> "Blue Petal", id -> false);
        assertEquals(rl("blue_petal"), now);
        assertEquals(java.util.Map.of(rl("green"), rl("blue_petal")), NameMappings.renamedSubtypes(Kind.BLOCK_ITEM));
        assertEquals(List.of("green"), LearnedNames.formers("testmod", "flower_3"));

        // the next start: the learned file now names it blue_petal, with green as a former name, which still resolves
        NameMappings.configureForTest(Kind.BLOCK_ITEM, null);
        assertEquals(rl("blue_petal"), NameMappings.subtype(Kind.BLOCK_ITEM, rl("flower"), 3, null, () -> "Blue Petal", id -> false));
        assertEquals(java.util.Map.of(rl("green"), rl("blue_petal")), NameMappings.renamedSubtypes(Kind.BLOCK_ITEM));
    }

    /** Thermal Expansion's tanks and caches were name, name_2 ... name_15: their keys end in ".name" already. */
    @Test
    void aKeyThatEndsInNameIsReadWithoutIt() {
        assertEquals("cache_basic", NameMappings.keyWithoutName("tile.testmod.cache.basic.name"));
        assertEquals("crate", NameMappings.keyWithoutName("tile.crate.name"));
        assertEquals("tile.testmod.crate", NameMappings.keyWithoutName("tile.testmod.crate"));

        LearnedNames.useForTests(java.util.Map.of("testmod\tcache_1", "name_15", "testmod\ttank_1", "name_9"));
        // its English name is the base's own ("Cache"): the key tells it apart
        assertEquals(rl("cache_basic"), NameMappings.subtype(Kind.BLOCK_ITEM, rl("cache"), 1, null, () -> "Cache", () -> "cache_basic", id -> false));
        assertEquals(rl("portable_tank"), NameMappings.subtype(Kind.BLOCK_ITEM, rl("tank"), 1, null, () -> "Portable Tank", () -> "tank_basic", id -> false));
        assertEquals(java.util.Map.of(rl("name_15"), rl("cache_basic"), rl("name_9"), rl("portable_tank")), NameMappings.renamedSubtypes(Kind.BLOCK_ITEM));
    }

    @Test
    void anUnchangedOrUnnamedSubtypeKeepsItsCachedId() {
        LearnedNames.useForTests(java.util.Map.of("testmod\tflower_3", "blue_petal", "testmod\tflower_4", "late_name"));
        assertEquals(rl("blue_petal"), NameMappings.subtype(Kind.BLOCK_ITEM, rl("flower"), 3, null, () -> "Blue Petal", id -> false));
        // a mod that cannot name the subtype yet (its name was learned later) keeps the learned id
        assertEquals(rl("late_name"), NameMappings.subtype(Kind.BLOCK_ITEM, rl("flower"), 4, null, () -> null, id -> false));
        assertTrue(NameMappings.renamedSubtypes(Kind.BLOCK_ITEM).isEmpty());
    }

    @Test
    void aFormerIdTwoRenamedSubtypesHadIsAmbiguousAndNotAliased() {
        LearnedNames.useForTests(java.util.Map.of("testmod\ta_1", "green", "testmod\tb_1", "green"));
        assertEquals(rl("red_petal"), NameMappings.subtype(Kind.BLOCK_ITEM, rl("a"), 1, null, () -> "Red Petal", id -> false));
        assertEquals(rl("pink_petal"), NameMappings.subtype(Kind.BLOCK_ITEM, rl("b"), 1, null, () -> "Pink Petal", id -> false));
        assertFalse(NameMappings.renamedSubtypes(Kind.BLOCK_ITEM).containsKey(rl("green")));
        assertEquals(java.util.Set.of(rl("green")), NameMappings.ambiguousRenames(Kind.BLOCK_ITEM));
    }

    // ------------------------------------------------------------------ parsing (all kinds share it)

    @Test
    void defaultExpandsToTheShippedDimensionList() {
        List<Entry> entries = NameMappings.parse(Kind.DIMENSION, "default");
        assertEquals(NameMappings.shipped(Kind.DIMENSION).size(), entries.size());
        assertTrue(entries.contains(new Entry("lotr", "100", "middle_earth")));
        assertTrue(entries.contains(new Entry("alfheim", "-105", "alfheim")));
    }

    @Test
    void aLaterEntryReplacesTheSameModAndKey() {
        List<Entry> entries = NameMappings.parse(Kind.DIMENSION, "default, LOTR:100:Arda, mymod:-7:deep");
        assertTrue(entries.contains(new Entry("lotr", "100", "arda")));
        assertFalse(entries.contains(new Entry("lotr", "100", "middle_earth")));
        assertTrue(entries.contains(new Entry("mymod", "-7", "deep")));
        assertEquals(NameMappings.shipped(Kind.DIMENSION).size() + 1, entries.size());
    }

    @Test
    void noneAndBadEntries() {
        assertTrue(NameMappings.parse(Kind.DIMENSION, "default, none").isEmpty());
        assertTrue(NameMappings.parse(Kind.BIOME, "").isEmpty());
        // dimensions: no id, a non-numeric id, an invalid name, the reserved dim_ prefix, no mod
        assertTrue(NameMappings.parse(Kind.DIMENSION, "lotr:middle_earth, lotr:x:y, lotr:100:Bad Name, lotr:100:dim_100, :100:x").isEmpty());
        // biomes and blocks take a legacy name as the key too
        assertEquals(List.of(new Entry("candycraftmod", "candy plains", "candy_plains")),
                NameMappings.parse(Kind.BIOME, "candycraftmod:Candy Plains:candy_plains"));
        assertEquals(List.of(new Entry("candycraftmod", "b3", "marshmallow_planks")),
                NameMappings.parse(Kind.BLOCK_ITEM, "CandyCraftMod:B3:marshmallow_planks"));
    }

    @Test
    void everyShippedNameIsValidAndUnique() {
        for (Kind kind : Kind.values()) {
            var seen = new HashSet<String>();
            for (Entry e : NameMappings.shipped(kind)) {
                assertTrue(Identifier.isValidPath(e.name()), e.name());
                assertTrue(seen.add(e.mod() + ":" + e.name()), "duplicate name " + e);
                assertTrue(seen.add(e.mod() + "#" + e.legacy()), "duplicate key " + e);
            }
        }
    }

    // ------------------------------------------------------------------ lookup, ids and aliases

    @Test
    void lookupIsPerModAndTakesEitherModIdOrKeyForm() {
        NameMappings.configureForTest(Kind.BIOME, "moda:40:alpha_hills, modb:40:beta_hills, modb:Frost Lake:frost_lake");
        assertEquals("alpha_hills", NameMappings.name(Kind.BIOME, "ModA", null, 40));
        assertEquals("beta_hills", NameMappings.name(Kind.BIOME, null, "modb", 40)); // the same number, another mod
        assertEquals("frost_lake", NameMappings.name(Kind.BIOME, null, "modb", 12, "Frost Lake")); // any of the keys
        assertNull(NameMappings.name(Kind.BIOME, "modc", "modc", 40));
    }

    @Test
    void aRenamedIdKeepsItsDerivedIdAsAnAlias() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "candycraftmod:b3:marshmallow_planks");
        var derived = Identifier.fromNamespaceAndPath("candycraftmod", "b3");
        var mapped = NameMappings.mapped(Kind.BLOCK_ITEM, derived, "CandyCraftMod", "b3");
        assertEquals(Identifier.fromNamespaceAndPath("candycraftmod", "marshmallow_planks"), mapped);
        assertEquals(mapped, NameMappings.aliases(Kind.BLOCK_ITEM).get(derived));
        assertEquals(derived, NameMappings.derived(Kind.BLOCK_ITEM, mapped));
        // unlisted content keeps its derived id and gets no alias
        var other = Identifier.fromNamespaceAndPath("candycraftmod", "b4");
        assertSame(other, NameMappings.mapped(Kind.BLOCK_ITEM, other, "CandyCraftMod", "b4"));
        assertFalse(NameMappings.aliases(Kind.BLOCK_ITEM).containsKey(other));
    }

    @Test
    void subtypesTakeTheirOwnNameOrFollowTheBase() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "candycraftmod:b3:marshmallow_planks, candycraftmod:b3_1:dark_marshmallow_planks");
        var base = NameMappings.mapped(Kind.BLOCK_ITEM, Identifier.fromNamespaceAndPath("candycraftmod", "b3"), null, "b3");
        assertSame(base, NameMappings.subtype(Kind.BLOCK_ITEM, base, 0, null));
        // listed: its own name; the derived subtype id is the alias
        var dark = NameMappings.subtype(Kind.BLOCK_ITEM, base, 1, null);
        assertEquals(Identifier.fromNamespaceAndPath("candycraftmod", "dark_marshmallow_planks"), dark);
        assertEquals(dark, NameMappings.aliases(Kind.BLOCK_ITEM).get(Identifier.fromNamespaceAndPath("candycraftmod", "b3_1")));
        // not listed: the base's name with the suffix, the old b3_2 aliased
        var two = NameMappings.subtype(Kind.BLOCK_ITEM, base, 2, null);
        assertEquals(Identifier.fromNamespaceAndPath("candycraftmod", "marshmallow_planks_2"), two);
        assertEquals(two, NameMappings.aliases(Kind.BLOCK_ITEM).get(Identifier.fromNamespaceAndPath("candycraftmod", "b3_2")));
    }

    @Test
    void namesOffKeepsTheDerivedIds() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "none");
        var derived = Identifier.fromNamespaceAndPath("candycraftmod", "b3");
        assertSame(derived, NameMappings.mapped(Kind.BLOCK_ITEM, derived, null, "b3"));
        assertEquals(Identifier.fromNamespaceAndPath("candycraftmod", "b3_1"), NameMappings.subtype(Kind.BLOCK_ITEM, derived, 1, null));
        assertTrue(NameMappings.aliases(Kind.BLOCK_ITEM).isEmpty());
    }

    // ------------------------------------------------------------------ own names

    @Test
    void numberedIdsAreRecognized() {
        for (String p : new String[] {"b12", "i40", "x2", "xx102_0", "block7", "item42", "tile.12", "42", "b9_1"}) assertTrue(NameMappings.numbered(p), p);
        assertTrue(NameMappings.numbered("rivalrebelsblock7", "rivalrebels"));
        assertTrue(NameMappings.numbered("rivalrebels.block7", "RivalRebels"));
        for (String p : new String[] {"marshmallow_planks", "icecream0halfslab", "tsar_bomba", "copper_ingot_2x", "machine_casing"})
            assertFalse(NameMappings.numbered(p), p);
        assertFalse(NameMappings.numbered("rivalrebelsblock7"), "without the mod id the prefix is too long");
    }

    @Test
    void ownPathsAreReadableOrNull() {
        assertEquals("tsar_bomba", NameMappings.ownPath("Tsar Bomba"));
        assertEquals("tsar_bomba", NameMappings.ownPath("tile.rivalrebels.tsarBomba"));
        assertEquals("enders_pearl_block", NameMappings.ownPath("§5Ender's Pearl-Block"));
        assertNull(NameMappings.ownPath("tile.null"));
        assertNull(NameMappings.ownPath("tile.b12"));
        assertNull(NameMappings.ownPath("   "));
        assertNull(NameMappings.ownPath(null));
    }

    @Test
    void numberedContentTakesItsOwnNameUnlessListed() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "candycraftmod:b3:marshmallow_planks");
        var listed = NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, Identifier.fromNamespaceAndPath("candycraftmod", "b3"), "candycraftmod",
                () -> "Other Name", id -> false, "b3");
        assertEquals(Identifier.fromNamespaceAndPath("candycraftmod", "marshmallow_planks"), listed, "the list wins");
        var derived = Identifier.fromNamespaceAndPath("rivalrebels", "rivalrebelsblock7");
        var own = NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, derived, "rivalrebels", () -> "Tsar Bomba", id -> false, "rivalrebelsblock7");
        assertEquals(Identifier.fromNamespaceAndPath("rivalrebels", "tsar_bomba"), own);
        assertEquals(own, NameMappings.aliases(Kind.BLOCK_ITEM).get(derived));
        // a second piece with the same English name gets a suffix; a readable id keeps its id whatever its name
        var second = NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, Identifier.fromNamespaceAndPath("rivalrebels", "rivalrebelsblock8"),
                "rivalrebels", () -> "Tsar Bomba", id -> false, "rivalrebelsblock8");
        assertEquals(Identifier.fromNamespaceAndPath("rivalrebels", "tsar_bomba_2"), second);
        var readable = Identifier.fromNamespaceAndPath("rivalrebels", "nuke_crate");
        assertSame(readable, NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, readable, "rivalrebels", () -> "Nuclear Crate", id -> false, "nuke_crate"));
        // no readable own name: the derived id
        var nameless = Identifier.fromNamespaceAndPath("rivalrebels", "rivalrebelsblock9");
        assertSame(nameless, NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, nameless, "rivalrebels", () -> "tile.null", id -> false, "rivalrebelsblock9"));
        // a name key that is itself a number (another number, or the same id) is no own name: items keep their own numbers
        var keyOnly = Identifier.fromNamespaceAndPath("rivalrebels", "rivalrebelsitem22");
        assertSame(keyOnly, NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, keyOnly, "rivalrebels", () -> "item.rivalrebelsitem25", id -> false, "rivalrebelsitem22"));
        var self = Identifier.fromNamespaceAndPath("rivalrebels", "rivalrebelsarmor0");
        assertSame(self, NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, self, "rivalrebels", () -> "rivalrebelsarmor0", id -> false, "rivalrebelsarmor0"));
        var lotr = Identifier.fromNamespaceAndPath("lotr", "wood5");
        assertSame(lotr, NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, lotr, "lotr", () -> "tile.lotr:wood5", id -> false, "wood5"));
        // an id an own name took moves aside
        var natural = Identifier.fromNamespaceAndPath("rivalrebels", "tsar_bomba");
        assertEquals(Identifier.fromNamespaceAndPath("rivalrebels", "tsar_bomba_3"),
                NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, natural, "rivalrebels", () -> null, id -> false, "tsar_bomba"));
    }

    @Test
    void subtypesOfNumberedContentTakeTheirOwnNamesOnce() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "default");
        var base = NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, Identifier.fromNamespaceAndPath("somemod", "b9"), "somemod",
                () -> "Pink Sweet Grass", id -> false, "b9");
        assertEquals(Identifier.fromNamespaceAndPath("somemod", "pink_sweet_grass"), base);
        var light = NameMappings.subtype(Kind.BLOCK_ITEM, base, 1, null, () -> "Light Pink Sweet Grass", id -> false);
        assertEquals(Identifier.fromNamespaceAndPath("somemod", "light_pink_sweet_grass"), light);
        assertEquals(light, NameMappings.aliases(Kind.BLOCK_ITEM).get(Identifier.fromNamespaceAndPath("somemod", "b9_1")));
        // asked again (the flattened block subtype, without a name): the same id
        assertEquals(light, NameMappings.subtype(Kind.BLOCK_ITEM, base, 1, null));
        // the same name as the base: the base's name with the suffix
        assertEquals(Identifier.fromNamespaceAndPath("somemod", "pink_sweet_grass_2"),
                NameMappings.subtype(Kind.BLOCK_ITEM, base, 2, null, () -> "Pink Sweet Grass", id -> false));
        // a readable base's subtypes are named after themselves too (no <base>_<n> while a name tells them apart)
        var ore = Identifier.fromNamespaceAndPath("somemod", "ore_block");
        assertEquals(Identifier.fromNamespaceAndPath("somemod", "tin_ore"), NameMappings.subtype(Kind.BLOCK_ITEM, ore, 1, null, () -> "Tin Ore", id -> false));
    }

    @Test
    void aNumberedSubtypeIdThatOtherContentHasMovesAsideWithoutAnAlias() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "default");
        var base = Identifier.fromNamespaceAndPath("somemod", "magic_leaves");
        var other = Identifier.fromNamespaceAndPath("somemod", "magic_leaves_3");
        var moved = NameMappings.subtype(Kind.BLOCK_ITEM, base, 3, null, () -> null, () -> null, other::equals);
        assertEquals(Identifier.fromNamespaceAndPath("somemod", "magic_leaves_3_2"), moved);
        assertFalse(NameMappings.aliases(Kind.BLOCK_ITEM).containsKey(other), "the other content's id must not become an alias of the subtype");
        // asked again (the flattened block subtype): the same id
        assertEquals(moved, NameMappings.subtype(Kind.BLOCK_ITEM, base, 3, null));
        // a free numbered id stays as it was
        assertEquals(Identifier.fromNamespaceAndPath("somemod", "magic_leaves_1"),
                NameMappings.subtype(Kind.BLOCK_ITEM, base, 1, null, () -> null, () -> null, other::equals));
    }

    @Test
    void namesOffTurnsOwnNamesOffToo() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "none");
        var derived = Identifier.fromNamespaceAndPath("rivalrebels", "rivalrebelsblock7");
        assertSame(derived, NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, derived, "rivalrebels", () -> "Tsar Bomba", id -> false, "rivalrebelsblock7"));
    }

    // ------------------------------------------------------------------ the resolved table

    @Test
    void theResolvedTableListsSourcesAndIsWritten(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        NameMappings.configureForTest(Kind.BIOME, "default, moda:40:alpha_hills");
        assertEquals("config", NameMappings.source(Kind.BIOME, "moda", null, 40));
        assertEquals("derived", NameMappings.source(Kind.BIOME, "moda", null, 41));
        assertEquals("list", NameMappings.source(Kind.DIMENSION, "lotr", null, 100));
        NameMappings.mapped(Kind.BIOME, Identifier.fromNamespaceAndPath("moda", "hills"), null, 40, "Hills");
        NameMappings.mapped(Kind.BIOME, Identifier.fromNamespaceAndPath("moda", "flats"), null, 41, "Flats");
        NameMappings.mapped(Kind.BIOME, Identifier.fromNamespaceAndPath("moda", "deep"), null, 9, "Deep");
        var rows = NameMappings.resolved(Kind.BIOME);
        assertArrayEquals(new String[] {"moda", "9", "moda:deep", "derived"}, rows.get(0)); // numbers sorted numerically
        assertArrayEquals(new String[] {"moda", "40", "moda:alpha_hills", "config"}, rows.get(1));
        assertArrayEquals(new String[] {"moda", "41", "moda:flats", "derived"}, rows.get(2));
        var file = dir.resolve("legacyconnector").resolve("names.txt");
        NameMappings.writeResolved(file);
        String text = java.nio.file.Files.readString(file);
        assertTrue(text.contains("[biome] 3"), text);
        assertTrue(text.matches("(?s).*moda\\s+40\\s+moda:alpha_hills\\s+config.*"), text);
    }

    @Test
    void legacyNamesBecomeReadablePaths() {
        assertEquals("warp_ward", NameMappings.readablePath("potion.warpWard", "potion."));
        assertEquals("radiation_sickness", NameMappings.readablePath("Radiation Sickness", "potion."));
        assertEquals("self-sacrifice", NameMappings.readablePath("potion.Self-Sacrifice", "potion."));
        assertEquals("tank", NameMappings.readablePath("potion.tank", "potion."));
        assertEquals("beer", NameMappings.readablePath("botania.potion.beer", "potion."));
        assertEquals("drink_poison", NameMappings.readablePath("lotr.drink_poison", "potion."));
        assertEquals("drink_poison", NameMappings.readablePath("potion.lotr.drinkPoison", "potion."));
        assertEquals("quicksilver", NameMappings.readablePath("§o§quicksilver§r", "potion."));
        assertNull(NameMappings.readablePath("  ", "potion."));
        assertNull(NameMappings.readablePath("potion.", "potion."));
    }

    // ------------------------------------------------------------------ "item." / "tile." prefixes (names registered by translation key)

    @Test
    void theTranslationKeyPrefixLeavesTheModernIdAndStaysAnAlias() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, null);
        var item = rl("item.copper_wire");
        var id = NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, item, "testmod", () -> "Copper Wire", x -> false, "item.copper_wire");
        assertEquals(rl("copper_wire"), id);
        assertEquals(id, NameMappings.aliases(Kind.BLOCK_ITEM).get(item), "the prefixed id stays an alias (saved worlds)");
        var block = rl("tile.marble.polished");
        assertEquals(rl("marble.polished"), NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, block, "testmod", () -> null, x -> false, "tile.marble.polished"));
        // subtypes follow their base, and their prefixed ids stay aliases too
        var sub = NameMappings.subtype(Kind.BLOCK_ITEM, id, 3, "testmod");
        assertEquals(rl("copper_wire_3"), sub);
        assertEquals(sub, NameMappings.aliases(Kind.BLOCK_ITEM).get(rl("item.copper_wire_3")));
    }

    @Test
    void aPrefixOnlyComesOffAWholeWordBeforeAName() {
        assertNull(NameMappings.unprefixed(rl("item.")));
        assertNull(NameMappings.unprefixed(rl("items.ruby")));
        assertNull(NameMappings.unprefixed(rl("tile..odd")));
        assertNull(NameMappings.unprefixed(rl("ruby_item.x")));
        assertEquals(rl("ruby"), NameMappings.unprefixed(rl("item.ruby")));
        assertEquals(rl("ore"), NameMappings.unprefixed(rl("tile.ore")));
    }

    @Test
    void aTakenUnprefixedIdLeavesThePrefixOn() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, null);
        // the mod registers "gear" itself, then "item.gear": the second keeps its prefix
        var taken = rl("gear");
        assertEquals(rl("item.gear"), NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, rl("item.gear"), "testmod", () -> null, taken::equals, "item.gear"));
        assertNull(NameMappings.aliases(Kind.BLOCK_ITEM).get(rl("item.gear")));
        // the other order: "item.cog" takes "cog" first, and a later plain "cog" moves aside (logged), as for any renamed id
        assertEquals(rl("cog"), NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, rl("item.cog"), "testmod", () -> null, x -> false, "item.cog"));
        assertEquals(rl("cog_2"), NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, rl("cog"), "testmod", () -> null, x -> false, "cog"));
    }

    @Test
    void aListedNameWinsOverThePrefixRule() {
        NameMappings.configureForTest(Kind.BLOCK_ITEM, "testmod:item.ingot_x:named_ingot");
        assertEquals(rl("named_ingot"), NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, rl("item.ingot_x"), "testmod", () -> null, x -> false, "item.ingot_x"));
    }

    /** Numbered content was called name, name_2... by earlier builds when its key ended in ".name": those ids stay aliases. */
    @Test
    void contentThatWasCalledNameKeepsThatIdAsAnAlias() {
        assertEquals("name", NameMappings.formerNameOfKey("tile.testmod.crate.name"));
        assertNull(NameMappings.formerNameOfKey("tile.testmod.crate"));
        var first = NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, rl("testmodblock1"), "testmod", () -> "crate", () -> "name", id -> false, "testmodblock1");
        var second = NameMappings.mappedOrOwnName(Kind.BLOCK_ITEM, rl("testmodblock2"), "testmod", () -> "barrel", () -> "name", id -> false, "testmodblock2");
        assertEquals(java.util.Map.of(rl("name"), first, rl("name_2"), second), NameMappings.renamedSubtypes(Kind.BLOCK_ITEM));
    }
}
