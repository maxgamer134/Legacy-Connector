package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Structures of old mods are named as a modern mod names them, and the names older builds wrote into chunks lead to them. */
class LegacyStructureNamesTest {
    private static Identifier id(String s) {
        return Identifier.parse(s);
    }

    @Test
    void namesAreInSnakeCase() {
        assertEquals("aby_stronghold", LegacyStructureNames.snake("AbyStronghold"));
        assertEquals("tf_hill", LegacyStructureNames.snake("TFHill"));
        assertEquals("old_mine", LegacyStructureNames.snake("Old Mine!"));
        assertEquals("villagers", LegacyStructureNames.snake("villagers"));
    }

    @Test
    void theOldNameLeadsToTheNewOne() {
        Set<Identifier> used = new HashSet<>();
        for (String expected : List.of("m1:old_mine", "m1:old_mine_2")) {
            Identifier now = LegacyStructureNames.id("m1", "old_mine", "oldmine", used::contains);
            assertEquals(id(expected), now);
            used.add(now);
        }
        assertEquals(id("m1:old_mine"), LegacyStructureNames.current(id("m1:legacy/oldmine")));
        assertEquals(id("m1:old_mine_2"), LegacyStructureNames.current(id("m1:legacy/oldmine_2")));
        assertEquals(id("m1:other"), LegacyStructureNames.current(id("m1:other")));
        assertEquals(id("m1:unnamed"), LegacyStructureNames.id("m1", "", "unnamed", used::contains));
    }

    @Test
    void aNameOtherModsHaveTooGetsTheModsInitials() {
        Set<Identifier> used = new HashSet<>();
        for (String expected : List.of("sw:sw_tower", "sw:sw_tower_2")) {
            Identifier now = LegacyStructureNames.id("sw", "tower", "tower", used::contains, true, "sw_");
            assertEquals(id(expected), now);
            used.add(now);
        }
        assertEquals("tower_2", LegacyStructureNames.plain(id("sw:sw_tower_2")));
        assertEquals(id("sw:sw_tower"), LegacyStructureNames.current(id("sw:tower")), "saved while the name was the mod's alone");
        assertEquals(id("sw:sw_tower_2"), LegacyStructureNames.current(id("sw:tower_2")));
        assertEquals(id("sw:sw_tower"), LegacyStructureNames.current(id("sw:legacy/tower")));
        assertEquals(id("sw:hut"), LegacyStructureNames.id("sw", "hut", "hut", used::contains, false, "sw_"));
        assertEquals(id("sw:hut"), LegacyStructureNames.current(id("sw:sw_hut")), "saved beside a mod with the same name");
        assertEquals("hut", LegacyStructureNames.plain(id("sw:hut")));
    }

    @Test
    void initialsAreThoseOfTheModsName() {
        assertEquals("sw", SharedNames.initials("shadowworld", "Shadow World"));
        assertEquals("cc", SharedNames.initials("chromaticraft", "ChromatiCraft"));
        assertEquals("lotr", SharedNames.initials("lotr", "Lord of The Rings"));
        assertEquals("x", SharedNames.initials("xyz", "??"));
    }

    @Test
    void filesAndFoldersOfOtherJarsCount(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        var a = dir.resolve("a.jar");
        var b = dir.resolve("b.jar");
        zip(a, "assets/a/textures/Runes/one.png", "x/tower/Main.class", "data/a/structure/keep.nbt");
        zip(b, "assets/b/lang/keep.json");
        var names = SharedNames.read(List.of(a, b));
        assertEquals(a.toString(), names.get("runes"));
        assertEquals(a.toString(), names.get("one"));
        assertEquals("*", names.get("keep"));
        assertNull(names.get("tower"), "a package of classes is no resource");
    }

    private static void zip(java.nio.file.Path to, String... names) throws java.io.IOException {
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(to))) {
            for (String n : names) {
                out.putNextEntry(new java.util.zip.ZipEntry(n));
                out.closeEntry();
            }
        }
    }

    @Test
    void twoOldModsWithOneName() {
        assertFalse(SharedNames.shared("first", "only_these_two"));
        assertFalse(SharedNames.shared("first", "only_these_two"));
        assertTrue(SharedNames.shared("second", "only_these_two"));
    }

    @Test
    void numberedKindsOfOneBuildingShareItsTags() {
        var ids = List.of(id("m:a_house1"), id("m:a_house2"), id("m:tower"), id("m:tower_2"), id("m:shrine7"), id("m:pit1"), id("m:pit2"));
        var buildings = LegacyStructureNames.buildings(ids, o -> o.equals(id("m:pit")));
        assertEquals(id("m:a_house"), buildings.get(id("m:a_house1")));
        assertEquals(id("m:a_house"), buildings.get(id("m:a_house2")));
        assertEquals(id("m:tower"), buildings.get(id("m:tower")));
        assertEquals(id("m:tower"), buildings.get(id("m:tower_2")));
        assertEquals(id("m:shrine7"), buildings.get(id("m:shrine7")), "one kind only");
        assertEquals(id("m:pit1"), buildings.get(id("m:pit1")), "the name is another structure's");
        assertEquals(id("m:has_structure/a_house"), LegacyStructureNames.biomes(buildings.get(id("m:a_house2"))));
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        LegacyStructureNames.tags(buildings, o -> o.equals(id("m:pit")), out);
        assertEquals("{\"values\":[\"m:a_house1\",\"m:a_house2\"]}", new String(out.get("data/m/tags/worldgen/structure/a_house.json").get()));
        assertEquals(5, out.size());
    }

    @Test
    void piecesBelongToTheirBuilding() {
        assertEquals("x.StructureAbyStrongholdPieces", LegacyStructureClasses.building("x.StructureAbyStrongholdPieces$ChestCorridor"));
        assertNull(LegacyStructureClasses.building("x.ComponentWitchHut"));
        assertNull(LegacyStructureClasses.building("x.Houses$Small"), "a class of several buildings");
        assertEquals("aby_stronghold_pieces_chest_corridor", LegacyStructureClasses.name("abyssalcraft", "x.StructureAbyStrongholdPieces$ChestCorridor"));
        assertEquals("witch_hut", LegacyStructureClasses.name("witchery", "x.ComponentWitchHut"));
        assertEquals("mound", LegacyStructureClasses.name("thaumcraft", "x.WorldGenMound"));
    }

    @Test
    void theModsNameInFrontOfTheKindGoesToo() {
        assertEquals("angmar_tower", LegacyStructureClasses.name("lotr", "x.LOTRWorldGenAngmarTower"));
        assertEquals("world_gen_angmar_tower", LegacyStructureClasses.formerName("lotr", "x.LOTRWorldGenAngmarTower"), "what worlds hold");
        LegacyStructureNames.formerly("lotr", "world_gen_angmar_tower", id("lotr:angmar_tower"));
        assertEquals(id("lotr:angmar_tower"), LegacyStructureNames.current(id("lotr:world_gen_angmar_tower")));
        assertEquals(List.of(id("lotr:world_gen_angmar_tower")), LegacyStructureNames.former(id("lotr:angmar_tower")));
    }

    @Test
    void structuresThatShareAWordAreAGroup() {
        var ids = List.of(id("m:angmar_tower"), id("m:angmar_camp"), id("m:angmar_shrine"), id("m:mordor_tower"), id("m:gondor_tower"),
                id("m:blue_mountains_house"), id("m:blue_mountains_smithy"), id("m:blue_mountains_stronghold"), id("n:angmar_gate"));
        var groups = LegacyStructureNames.groups(ids);
        assertEquals(java.util.Set.of(id("m:angmar"), id("m:tower"), id("m:blue_mountains")), groups.keySet());
        assertEquals(3, groups.get(id("m:angmar")).size(), "another mod's is not in it");
        Map<Identifier, Identifier> own = new HashMap<>();
        ids.forEach(i -> own.put(i, i));
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        LegacyStructureNames.tags(own, o -> o.equals(id("m:tower")), out);
        assertEquals("{\"values\":[\"m:angmar_camp\",\"m:angmar_shrine\",\"m:angmar_tower\"]}", new String(out.get("data/m/tags/worldgen/structure/angmar.json").get()));
        assertEquals("{\"values\":[\"#m:has_structure/angmar_camp\",\"#m:has_structure/angmar_shrine\",\"#m:has_structure/angmar_tower\"]}",
                new String(out.get("data/m/tags/worldgen/biome/has_structure/angmar.json").get()));
        assertNull(out.get("data/m/tags/worldgen/structure/tower.json"), "another structure's name");
    }
}
