package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.EnchantmentIds.Unnamed;
import org.kylebeep.legacyconnector.core.NameMappings.Kind;

/** The ids old mods' enchantments get from their language files and translation keys, with the real entries of the mods named. */
class EnchantmentIdsTest {
    @BeforeEach
    void names() {
        NameMappings.configureForTest(Kind.ENCHANTMENT, "default");
    }

    @AfterEach
    void forget() {
        NameMappings.configureForTest(Kind.ENCHANTMENT, null);
    }

    private static final Map<String, String> MOLECULES = Map.of("molecule.asparticAcid", "Aspartic Acid", "molecule.asprin", "Aspirin", "molecule.alinine", "Alanine",
            "molecule.acetate", "Acetate (Ion)", "molecule.caulerpenyne", "Caulerpenyne", "molecule.ctaxifolia", "Caulerpenyne", "minechem.enchantment.coated", "%s Coated");

    /** As the bridge describes a 1.7.10 enchantment: the former id is the key in lower case. */
    private static Unnamed old(String mod, String key, Map<String, String> english) {
        String path = key.substring("enchantment.".length()).toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        return new Unnamed(ResourceLocation.fromNamespaceAndPath(mod.toLowerCase(java.util.Locale.ROOT), path), mod, key, "EnchantmentThing", english);
    }

    private static String id(Unnamed e) {
        return EnchantmentIds.assign(List.of(e)).now().get(e.former()).toString();
    }

    /** CoFH Core's enchantments were Thermal Expansion's or Redstone Arsenal's in the starts that listed one of these first. */
    @Test
    void theIdsOfAFormerOwnerLeadToTheEnchantment() {
        Unnamed core = old("CoFHCore", "enchantment.enchant.cofh.holding", Map.of()), other = old("Expansion", "enchantment.enchant.cofh.holding", Map.of());
        Unnamed taken = old("Expansion", "enchantment.taken", Map.of()), wanted = old("CoFHCore", "enchantment.wanted", Map.of());
        var ids = EnchantmentIds.assign(List.of(core, taken, wanted));
        var all = EnchantmentIds.withFormerOwners(ids, Map.of(core.former(), List.of(other), wanted.former(), List.of(old("Expansion", "enchantment.taken", Map.of()))));
        assertEquals(ids.now(), all.now());
        assertEquals("cofhcore:holding", all.current(other.former()).toString());
        assertEquals("cofhcore:holding", all.current(ResourceLocation.parse("expansion:cofh_holding")).toString(), "the id of those starts");
        assertEquals("expansion:taken", all.current(taken.former()).toString(), "another enchantment keeps its own id");
        var twice = EnchantmentIds.withFormerOwners(ids, Map.of(core.former(), List.of(other), wanted.former(), List.of(other)));
        assertEquals(other.former(), twice.current(other.former()), "two could have had it: it leads to neither");
    }

    @Test
    void namedInEnglish() {
        assertEquals("chromaticraft:area_strike", id(old("ChromatiCraft", "enchantment.chroma.weaponaoe", Map.of("enchantment.chroma.weaponaoe", "Area Strike"))));
        assertEquals("thaumcraft:lesser_sapping", id(old("Thaumcraft", "enchantment.special.sapless", Map.of("enchantment.special.sapless", "Lesser Sapping"))));
        assertEquals("abyssalcraft:light_pierce", id(old("abyssalcraft", "enchantment.damage.shadow", Map.of("enchantment.damage.shadow", "Light Pierce"))));
        assertEquals("abyssalcraft:iron_wall", id(old("abyssalcraft", "enchantment.ironWall", Map.of("enchantment.ironWall", "Iron Wall"))));
        assertEquals("thaumictinkerer:ascent_boost", id(old("ThaumicTinkerer", "enchantment.ttinkerer:ascentBoost", Map.of("enchantment.ttinkerer:ascentBoost", "Ascent Boost"))));
        assertEquals("endercore:auto_smelt", id(old("endercore", "enchantment.autosmelt", Map.of("enchantment.autosmelt", "Auto-Smelt"))));
        assertEquals("mariculture:1_up", id(old("Mariculture", "enchantment.health", Map.of("enchantment.health", "1 Up"))));
        assertEquals("simplyjetpacks:fuel_efficiency", id(old("simplyjetpacks", "enchantment.simplyjetpacks.enchantment.fuelEfficiency",
                Map.of("simplyjetpacks.enchantment.fuelEfficiency", "Fuel Efficiency"))));
        assertEquals("test:deja_vu", id(old("test", "enchantment.dv", Map.of("enchantment.dv", "\u00a7oD\u00e9j\u00e0 Vu"))));
    }

    @Test
    void aKeyMadeOfANamedThingAndAWord() {
        assertEquals("minechem:aspartic_acid_coated", id(old("minechem", "enchantment.molecule.asparticAcid.coated", MOLECULES)));
        assertEquals("minechem:aspirin_coated", id(old("minechem", "enchantment.molecule.asprin.coated", MOLECULES)));
        assertEquals("minechem:alanine_coated", id(old("minechem", "enchantment.molecule.alinine.coated", MOLECULES)));
        assertEquals("minechem:acetate_ion_coated", id(old("minechem", "enchantment.molecule.acetate.coated", MOLECULES)));
        // two molecules with one English name, whether or not both are there
        assertEquals("minechem:ctaxifolia_coated", id(old("minechem", "enchantment.molecule.ctaxifolia.coated", MOLECULES)));
        assertEquals("minechem:caulerpenyne_coated", id(old("minechem", "enchantment.molecule.caulerpenyne.coated", MOLECULES)));
    }

    @Test
    void withoutEnglishTheKeysWords() {
        assertEquals("abyssalcraft:iron_wall", id(old("abyssalcraft", "enchantment.ironWall", Map.of())));
        assertEquals("cofhcore:holding", id(old("CoFHCore", "enchantment.enchant.cofh.holding", Map.of())));
        assertEquals("minechem:molecule_aspartic_acid_coated", id(old("minechem", "enchantment.molecule.asparticAcid.coated", Map.of())));
        assertEquals("thaumcraft:special_sapless", id(old("Thaumcraft", "enchantment.special.sapless", Map.of("enchantment.special.sapless", "Sapping %s"))));
        // a mod that never named it: 1.7.10 answers enchantment.null
        assertEquals("testmod:frost_step", id(new Unnamed(ResourceLocation.parse("testmod:enchantment_90"), "testmod", "enchantment.null", "EnchantmentFrostStep", Map.of())));
        assertEquals("testmod:enchantment_90", id(new Unnamed(ResourceLocation.parse("testmod:enchantment_90"), "testmod", "enchantment.null", "", Map.of())));
    }

    @Test
    void anIdTheModChoseStays() {
        assertEquals("enderio:witherarrow", id(new Unnamed(ResourceLocation.parse("enderio:witherarrow"), "enderio", null, "EnchantmentWitherArrow", Map.of())));
    }

    private static List<Unnamed> crowd() {
        Map<String, String> wizard = Map.of("enchantment.wiz:magic_sword", "Imbuement", "enchantment.wiz:magic_bow", "Imbuement", "enchantment.wiz:flaming_weapon", "Fire Imbuement");
        Map<String, String> swapped = Map.of("enchantment.haste", "Rush", "enchantment.rush", "Speed", "enchantment.a.one", "Same", "enchantment.b.two", "Same");
        List<Unnamed> all = new ArrayList<>();
        for (String k : wizard.keySet()) all.add(old("wiz", k, wizard));
        for (String k : swapped.keySet()) all.add(old("swap", k, swapped));
        for (String k : MOLECULES.keySet()) if (k.startsWith("molecule.")) all.add(old("minechem", "enchantment." + k + ".coated", MOLECULES));
        // one key twice: the bridge puts the number behind the second one's former id
        all.add(new Unnamed(ResourceLocation.parse("swap:twice"), "swap", "enchantment.twice", "", Map.of()));
        all.add(new Unnamed(ResourceLocation.parse("swap:twice_77"), "swap", "enchantment.twice", "", Map.of()));
        return all;
    }

    @Test
    void sharedNamesAndIdsOthersHad() {
        var now = EnchantmentIds.assign(crowd()).now();
        assertEquals("wiz:magic_sword", now.get(ResourceLocation.parse("wiz:wiz_magic_sword")).toString());
        assertEquals("wiz:magic_bow", now.get(ResourceLocation.parse("wiz:wiz_magic_bow")).toString());
        assertEquals("wiz:fire_imbuement", now.get(ResourceLocation.parse("wiz:wiz_flaming_weapon")).toString());
        // "Rush" would be swap:rush, which stacks of another enchantment are saved with
        assertEquals("swap:haste", now.get(ResourceLocation.parse("swap:haste")).toString());
        assertEquals("swap:speed", now.get(ResourceLocation.parse("swap:rush")).toString());
        assertEquals("swap:one", now.get(ResourceLocation.parse("swap:a.one")).toString());
        assertEquals("swap:two", now.get(ResourceLocation.parse("swap:b.two")).toString());
        assertEquals("swap:twice", now.get(ResourceLocation.parse("swap:twice")).toString());
        assertEquals("swap:twice_77", now.get(ResourceLocation.parse("swap:twice_77")).toString());
        assertEquals(now.size(), new java.util.HashSet<>(now.values()).size(), "every enchantment has an id of its own");
    }

    @Test
    void theOrderChangesNothing() {
        List<Unnamed> all = crowd();
        var first = EnchantmentIds.assign(all);
        for (int seed = 0; seed < 20; seed++) {
            Collections.shuffle(all, new Random(seed));
            assertEquals(first, EnchantmentIds.assign(all));
        }
    }

    @Test
    void everyFormerIdLeadsToTheEnchantment() {
        var ids = EnchantmentIds.assign(crowd());
        ids.now().forEach((former, id) -> {
            assertEquals(id, ids.current(former));
            assertEquals(id, ids.current(id));
        });
    }

    @Test
    void theConfigNamesOrLeavesThem() {
        Unnamed acid = old("minechem", "enchantment.molecule.asparticAcid.coated", MOLECULES);
        NameMappings.configureForTest(Kind.ENCHANTMENT, "default, minechem:molecule.asparticacid.coated:acid_blade");
        var named = EnchantmentIds.assign(List.of(acid));
        assertEquals("minechem:acid_blade", named.now().get(acid.former()).toString());
        assertEquals("minechem:acid_blade", named.current(ResourceLocation.parse("minechem:aspartic_acid_coated")).toString(), "the id it had without the entry");
        NameMappings.configureForTest(Kind.ENCHANTMENT, "none");
        var off = EnchantmentIds.assign(List.of(acid));
        assertEquals(acid.former(), off.now().get(acid.former()));
        assertEquals(acid.former(), off.current(ResourceLocation.parse("minechem:aspartic_acid_coated")), "a stack saved with the names on");
    }

    /** The texts come from the mod's own file, not from what another mod or running code says about the key. */
    @Test
    void theModsOwnJar(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var lang = java.nio.file.Files.createDirectories(dir.resolve("mod/assets/some/lang"));
        java.nio.file.Files.writeString(lang.resolve("en_US.lang"), "#comment\nenchantment.x=Frost Walk \r\n");
        java.nio.file.Files.writeString(lang.resolve("de_DE.lang"), "enchantment.x=Frostgang\n");
        assertEquals(Map.of("enchantment.x", "Frost Walk"), org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.english(dir.resolve("mod")));
        var jar = dir.resolve("mod.jar");
        try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("assets/some/lang/en_US.lang"));
            zip.write("enchantment.x=Frost Walk\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        assertEquals(Map.of("enchantment.x", "Frost Walk"), new HashMap<>(org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.english(jar)));
        assertEquals(Map.of(), org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.english(dir.resolve("absent.jar")));
    }
}
