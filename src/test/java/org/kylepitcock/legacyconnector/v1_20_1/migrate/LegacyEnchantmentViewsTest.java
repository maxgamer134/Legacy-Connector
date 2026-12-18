package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** {@link LegacyEnchantmentViews}: the stand-in class of a vanilla entry, the 1.20.1 rarity of a weight, and how a mixed class is recognised. */
class LegacyEnchantmentViewsTest {
    @Test
    void vanillaEntriesGetTheirOldClass() {
        assertInstanceOf(LegacyDamageEnchantment.class, LegacyEnchantmentViews.create(ResourceLocation.withDefaultNamespace("smite")));
        assertEquals(1, ((LegacyDamageEnchantment) LegacyEnchantmentViews.create(ResourceLocation.withDefaultNamespace("smite"))).type);
        assertInstanceOf(LegacyArrowPiercingEnchantment.class, LegacyEnchantmentViews.create(ResourceLocation.withDefaultNamespace("piercing")));
        assertInstanceOf(LegacyProtectionEnchantment.class, LegacyEnchantmentViews.create(ResourceLocation.withDefaultNamespace("feather_falling")));
        assertNull(LegacyEnchantmentViews.create(ResourceLocation.withDefaultNamespace("density")));
        assertNull(LegacyEnchantmentViews.create(ResourceLocation.fromNamespaceAndPath("somemod", "sharpness")));
    }

    @Test
    void weightsAreRarities() {
        assertEquals(LegacyEnchantment.Rarity.COMMON, LegacyEnchantmentViews.rarityOf(10));
        assertEquals(LegacyEnchantment.Rarity.UNCOMMON, LegacyEnchantmentViews.rarityOf(5));
        assertEquals(LegacyEnchantment.Rarity.RARE, LegacyEnchantmentViews.rarityOf(2));
        assertEquals(LegacyEnchantment.Rarity.VERY_RARE, LegacyEnchantmentViews.rarityOf(1));
    }

    @Test
    void mixinHandlerNames() {
        assertTrue(LegacyEnchantmentViews.handlerName("handler$zza000$mod$canApply"));
        assertTrue(LegacyEnchantmentViews.handlerName("modifyReturnValue$zzb000$mod$canApply"));
        assertFalse(LegacyEnchantmentViews.handlerName("lambda$canEnchant$0"));
        assertFalse(LegacyEnchantmentViews.handlerName("canEnchant"));
        assertFalse(LegacyEnchantmentViews.mixed(LegacyDamageEnchantment.class)); // no mixin in a unit test
    }

    @Test
    void vanillaTagFilesResolveReferences() {
        // the game's data files are on the class path of a running game, not always on the unit tests'
        org.junit.jupiter.api.Assumptions.assumeFalse(VanillaEnchantmentTags.members("curse").isEmpty(), "vanilla data not on the test class path");
        assertTrue(VanillaEnchantmentTags.contains("treasure", "minecraft:mending"), () -> VanillaEnchantmentTags.members("treasure") + " / " + VanillaEnchantmentTags.members("curse"));
        assertTrue(VanillaEnchantmentTags.contains("tradeable", "minecraft:sharpness"), () -> VanillaEnchantmentTags.members("tradeable") + " / " + VanillaEnchantmentTags.members("non_treasure")); // through #non_treasure
        assertTrue(VanillaEnchantmentTags.contains("in_enchanting_table", "minecraft:efficiency"), () -> "" + VanillaEnchantmentTags.members("in_enchanting_table"));
        assertFalse(VanillaEnchantmentTags.contains("curse", "minecraft:mending"));
    }

    @Test
    void everyListedVanillaIdHasAStandIn() {
        for (String id : LegacyEnchantmentViews.VANILLA_IDS) assertNotNull(LegacyEnchantmentViews.create(ResourceLocation.withDefaultNamespace(id)), id);
    }

    @Test
    void noMixinNoTagChange() {
        var add = new java.util.HashMap<String, java.util.List<String>>();
        var remove = new java.util.HashMap<String, java.util.List<String>>();
        LegacyEnchantmentViews.tagChanges(add, remove);
        assertTrue(add.isEmpty());
        assertTrue(remove.isEmpty());
    }
}
