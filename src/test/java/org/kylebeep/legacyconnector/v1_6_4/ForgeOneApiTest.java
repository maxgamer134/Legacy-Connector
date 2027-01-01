package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_6_4.net.minecraft.src.forge.Configuration;
import legacyconnector.v1_6_4.net.minecraft.src.forge.MinecraftForge;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The members of Forge 1.x (Minecraft 1.0 and 1.1) that Forge 3.x no longer had or changed. */
class ForgeOneApiTest {
    @Test
    void numberedConfigurationCategories(@TempDir Path dir) {
        File file = dir.resolve("mod.cfg").toFile();
        Configuration c = new Configuration(file);
        assertEquals("150", c.getOrCreateIntProperty("block.x", Configuration.BLOCK_PROPERTY, 150).value);
        c.getOrCreateBooleanProperty("flag", Configuration.GENERAL_PROPERTY, true);
        c.getOrCreateProperty("name", Configuration.ITEM_PROPERTY, "abc");
        c.save();
        Configuration read = new Configuration(file);
        read.load();
        assertEquals("150", read.blockProperties.get("block.x").value);
        assertEquals("true", read.generalProperties.get("flag").value);
        assertEquals("abc", read.itemProperties.get("name").value);
        assertThrows(IllegalArgumentException.class, () -> c.getOrCreateIntProperty("x", 3, 1));
    }

    @Test
    void oreQueryGivesEveryCombination() {
        List<Object[]> rows = new ArrayList<>();
        for (Object[] row : MinecraftForge.generateRecipes("XY", 'X', List.of("a", "b"), 'Y', List.of(1, 2))) rows.add(row);
        assertEquals(4, rows.size());
        assertArrayEquals(new Object[] {"XY", 'X', "a", 'Y', 1}, rows.get(0));
        assertArrayEquals(new Object[] {"XY", 'X', "a", 'Y', 2}, rows.get(1));
        assertArrayEquals(new Object[] {"XY", 'X', "b", 'Y', 2}, rows.get(3));
        assertFalse(MinecraftForge.generateRecipes("X", 'X', List.of()).iterator().hasNext());
    }

    @Test
    void armourOfForgeOneTakesItsHalfHeartsOffTheHit() {
        legacyconnector.v1_6_4.net.minecraft.src.forge.ISpecialArmor armour = new legacyconnector.v1_6_4.net.minecraft.src.forge.ISpecialArmor() {
            @Override
            public legacyconnector.v1_6_4.net.minecraft.src.forge.ArmorProperties getProperties(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int damage, int slot) {
                return new legacyconnector.v1_6_4.net.minecraft.src.forge.ArmorProperties(4, true); // the bare name is the inherited member class here
            }
        };
        // no player: the 1.x interface only knew players
        assertEquals(null, armour.getProperties(null, null, null, 10.0D, 0));
        assertEquals(4, armour.getProperties(null, 10, 0).damageRemove);
        assertEquals(0, armour.getArmorDisplay(null, null, 0));
    }

    /** Forge 4 (Minecraft 1.3) had a file's properties in public maps. */
    @Test
    void theMapsOfForgeFoursConfiguration(@TempDir Path dir) {
        var file = new legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration(dir.resolve("four.cfg").toFile());
        file.get("general", "speed", 3);
        java.util.TreeMap<?, ?> general = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.mcc$get$generalProperties(file);
        assertEquals(1, general.size());
        assertEquals(java.util.Set.of("speed"), general.keySet());
        file.get("general", "later", 4);
        assertEquals(2, general.size(), "a live view");
        general.remove("speed");
        assertFalse(file.getCategory("general").containsKey("speed"));
        assertEquals(0, legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.mcc$get$blockProperties(file).size());
        assertEquals(file.getCategory("general"), legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.mcc$get$categories(file).get("general"));
    }

    /** A handler cuts the first letters off each name: it is told what mods registered, not the game's "dye". */
    @Test
    void oreHandlersAreNotToldTheGamesOwnNames() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        List<String> names = new ArrayList<>();
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre("oreOfAMod1234", new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.apple));
        var bus = org.kylebeep.legacyconnector.util.BusAsItWas1710.now();
        MinecraftForge.registerOreHandler((name, stack) -> names.add(name));
        bus.restore();
        assertFalse(names.contains("dye"), names.toString());
        assertEquals(1, names.stream().filter("oreOfAMod1234"::equals).count());
    }

    /** Mods for the first ModLoader of 1.0 have no load(). */
    @Test
    void aModWithoutLoad() throws ReflectiveOperationException {
        assertFalse(java.lang.reflect.Modifier.isAbstract(legacyconnector.v1_6_4.net.minecraft.src.BaseMod.class.getMethod("load").getModifiers()));
    }

    /** A mod of 1.3.2 puts a category in as the plain map it was then; saving the file must find a category. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aPlainMapPutIntoTheCategoriesBecomesACategory(@TempDir Path dir) throws ReflectiveOperationException {
        var file = new legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration(dir.resolve("map.cfg").toFile());
        var type = Class.forName(legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.class.getName() + "$CategoryMap");
        var made = type.getDeclaredConstructor(legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration.class);
        made.setAccessible(true);
        java.util.Map categories = (java.util.Map) made.newInstance(file);
        java.util.TreeMap own = new java.util.TreeMap();
        own.put("x", file.get("general", "x", 7));
        categories.put("allowed ids", own);
        assertEquals(7, file.get("allowed ids", "x", 1).getInt());
        file.save();
        assertEquals(java.util.Set.of("general", "allowed ids"), categories.keySet());
    }
}
