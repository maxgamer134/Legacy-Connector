package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's own numbers of vanilla enchantments, which mods read (#717: Sharpness answered a highest level of 1, so its upgrade recipe was missing). */
class VanillaEnchantment1122Test {
    @Test
    void levelsAndCosts() {
        var sharpness = new VanillaEnchantment1122("SHARPNESS");
        assertEquals(5, sharpness.getMaxLevel());
        assertEquals(12, sharpness.getMinEnchantability(2));
        assertEquals(32, sharpness.getMaxEnchantability(2));
        var fire = new VanillaEnchantment1122("FIRE_ASPECT");
        assertEquals(2, fire.getMaxLevel());
        assertEquals(30, fire.getMinEnchantability(2));
        assertEquals(71, fire.getMaxEnchantability(2));
        assertEquals(30, VanillaEnchantment1122.SPECS.size());
    }

    /** They answered the modern key ("enchantment.minecraft.sharpness"): a mod that looks an enchantment up by 1.12.2's name found none. */
    @Test
    void namesOfTheGame() {
        assertEquals("enchantment.damage.all", new VanillaEnchantment1122("SHARPNESS").getName());
        assertEquals("enchantment.protect.explosion", new VanillaEnchantment1122("BLAST_PROTECTION").getName());
        assertEquals("enchantment.lootBonusDigger", new VanillaEnchantment1122("FORTUNE").getName());
        assertEquals("enchantment.sweeping", new VanillaEnchantment1122("SWEEPING").getName());
        assertEquals(VanillaEnchantment1122.SPECS.keySet(), VanillaEnchantment1122.NAMES.keySet());
    }

    /** Reading only the registry field, as mods do, and every name has its text in the modern language file. */
    @Test
    void theRegistriesHoldThem() {
        GameForTests.boot();
        Vanilla1122.loadEffectsAndEnchantments();
        var names = new java.util.HashSet<String>();
        for (var e : legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.REGISTRY) {
            // the game's own 30 by name, of whatever class: other tests in this JVM leave mods' enchantments here, some in "minecraft" without a name
            var id = e.getRegistryName();
            if (!"minecraft".equals(id.getNamespace()) || !VanillaEnchantment1122.SPECS.containsKey(id.getPath())) continue;
            names.add(e.getName());
            assertTrue(org.kylebeep.legacyconnector.core.VanillaLangKeys.modern(e.getName()) != null, e.getName());
        }
        assertEquals(30, names.size());
        assertTrue(names.contains("enchantment.damage.all"));
        var silk = legacyconnector.v1_12_2.net.minecraft.init.Enchantments.SILK_TOUCH;
        assertTrue(silk instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentUntouching);
        assertTrue(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.VANISHING_CURSE instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentVanishingCurse);
        assertFalse(silk.isCompatibleWith(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.FORTUNE));
        assertFalse(silk.isCompatibleWith(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.LOOTING));
        assertTrue(silk.isCompatibleWith(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.EFFICIENCY));
        assertTrue(legacyconnector.v1_12_2.net.minecraft.potion.Potion.REGISTRY.getKeys().size() >= 27);
    }

    @Test
    void exclusions() {
        assertTrue(VanillaEnchantment1122.excludes("sharpness", "smite"));
        assertTrue(VanillaEnchantment1122.excludes("fortune", "silk_touch"));
        assertFalse(VanillaEnchantment1122.excludes("protection", "feather_falling"));
        assertFalse(VanillaEnchantment1122.excludes("fire_aspect", "sharpness"));
    }

    /** Read from the 1.12.2 game's own objects: rarity, type and levels, costs, treasure and curse, slots, exclusions. */
    private static final String GAME = """
            protection | COMMON ARMOR min1 max4 | 1-12 12-23 23-34 34-45 | t=false c=false | [head, chest, legs, feet] | [fire_protection, blast_protection, projectile_protection]
            fire_protection | UNCOMMON ARMOR min1 max4 | 10-18 18-26 26-34 34-42 | t=false c=false | [head, chest, legs, feet] | [protection, blast_protection, projectile_protection]
            feather_falling | UNCOMMON ARMOR_FEET min1 max4 | 5-11 11-17 17-23 23-29 | t=false c=false | [head, chest, legs, feet] | []
            blast_protection | RARE ARMOR min1 max4 | 5-13 13-21 21-29 29-37 | t=false c=false | [head, chest, legs, feet] | [protection, fire_protection, projectile_protection]
            projectile_protection | UNCOMMON ARMOR min1 max4 | 3-9 9-15 15-21 21-27 | t=false c=false | [head, chest, legs, feet] | [protection, fire_protection, blast_protection]
            respiration | RARE ARMOR_HEAD min1 max3 | 10-40 20-50 30-60 | t=false c=false | [head, chest, legs, feet] | []
            aqua_affinity | RARE ARMOR_HEAD min1 max1 | 1-41 | t=false c=false | [head, chest, legs, feet] | []
            thorns | VERY_RARE ARMOR_CHEST min1 max3 | 10-61 30-71 50-81 | t=false c=false | [head, chest, legs, feet] | []
            depth_strider | RARE ARMOR_FEET min1 max3 | 10-25 20-35 30-45 | t=false c=false | [head, chest, legs, feet] | [frost_walker]
            frost_walker | RARE ARMOR_FEET min1 max2 | 10-25 20-35 | t=true c=false | [feet] | [depth_strider]
            binding_curse | VERY_RARE WEARABLE min1 max1 | 25-50 | t=true c=true | [head, chest, legs, feet] | []
            sharpness | COMMON WEAPON min1 max5 | 1-21 12-32 23-43 34-54 45-65 | t=false c=false | [mainhand] | [smite, bane_of_arthropods]
            smite | UNCOMMON WEAPON min1 max5 | 5-25 13-33 21-41 29-49 37-57 | t=false c=false | [mainhand] | [sharpness, bane_of_arthropods]
            bane_of_arthropods | UNCOMMON WEAPON min1 max5 | 5-25 13-33 21-41 29-49 37-57 | t=false c=false | [mainhand] | [sharpness, smite]
            knockback | UNCOMMON WEAPON min1 max2 | 5-61 25-71 | t=false c=false | [mainhand] | []
            fire_aspect | RARE WEAPON min1 max2 | 10-61 30-71 | t=false c=false | [mainhand] | []
            looting | RARE WEAPON min1 max3 | 15-61 24-71 33-81 | t=false c=false | [mainhand] | [silk_touch]
            sweeping | RARE WEAPON min1 max3 | 5-20 14-29 23-38 | t=false c=false | [mainhand] | []
            efficiency | COMMON DIGGER min1 max5 | 1-61 11-71 21-81 31-91 41-101 | t=false c=false | [mainhand] | []
            silk_touch | VERY_RARE DIGGER min1 max1 | 15-61 | t=false c=false | [mainhand] | [looting, fortune, luck_of_the_sea]
            unbreaking | UNCOMMON BREAKABLE min1 max3 | 5-61 13-71 21-81 | t=false c=false | [mainhand] | []
            fortune | RARE DIGGER min1 max3 | 15-61 24-71 33-81 | t=false c=false | [mainhand] | [silk_touch]
            power | COMMON BOW min1 max5 | 1-16 11-26 21-36 31-46 41-56 | t=false c=false | [mainhand] | []
            punch | RARE BOW min1 max2 | 12-37 32-57 | t=false c=false | [mainhand] | []
            flame | RARE BOW min1 max1 | 20-50 | t=false c=false | [mainhand] | []
            infinity | VERY_RARE BOW min1 max1 | 20-50 | t=false c=false | [mainhand] | [mending]
            luck_of_the_sea | RARE FISHING_ROD min1 max3 | 15-61 24-71 33-81 | t=false c=false | [mainhand] | [silk_touch]
            lure | RARE FISHING_ROD min1 max3 | 15-61 24-71 33-81 | t=false c=false | [mainhand] | []
            mending | RARE BREAKABLE min1 max1 | 25-75 | t=true c=false | [mainhand, offhand, feet, legs, chest, head] | [infinity]
            vanishing_curse | VERY_RARE ALL min1 max1 | 25-50 | t=true c=true | [mainhand, offhand, feet, legs, chest, head] | []
            """;

    @Test
    void allThirtyAnswerWhatTheGameDid() {
        var names = GAME.lines().map(l -> l.substring(0, l.indexOf(' '))).toList();
        assertEquals(30, names.size());
        for (String line : GAME.lines().toList()) {
            String name = line.substring(0, line.indexOf(' '));
            var e = new VanillaEnchantment1122(name);
            var costs = new java.util.StringJoiner(" ");
            for (int l = 1; l <= e.getMaxLevel(); l++) costs.add(e.getMinEnchantability(l) + "-" + e.getMaxEnchantability(l));
            var slots = java.util.Arrays.stream(e.mcc$slots()).map(s -> s.name().toLowerCase(java.util.Locale.ROOT)).toList();
            var excluded = names.stream().filter(o -> !o.equals(name) && VanillaEnchantment1122.excludes(name, o)).toList();
            var spec = VanillaEnchantment1122.SPECS.get(name);
            assertEquals(line, name + " | " + spec.rarity() + " " + spec.type() + " min" + e.getMinLevel() + " max" + e.getMaxLevel() + " | " + costs + " | t="
                    + e.isTreasureEnchantment() + " c=" + e.isCurse() + " | " + slots + " | " + excluded);
        }
    }

    @Test
    void protectionPoints() {
        assertEquals(4, new VanillaEnchantment1122("PROTECTION").calcModifierDamage(4, DamageSource.GENERIC));
        assertEquals(0, new VanillaEnchantment1122("PROTECTION").calcModifierDamage(4, DamageSource.OUT_OF_WORLD));
        assertEquals(6, new VanillaEnchantment1122("FEATHER_FALLING").calcModifierDamage(2, DamageSource.FALL));
        assertEquals(0, new VanillaEnchantment1122("FEATHER_FALLING").calcModifierDamage(2, DamageSource.GENERIC));
        assertEquals(6, new VanillaEnchantment1122("FIRE_PROTECTION").calcModifierDamage(3, DamageSource.LAVA));
        assertEquals(0, new VanillaEnchantment1122("SHARPNESS").calcModifierDamage(5, DamageSource.GENERIC));
    }
}
