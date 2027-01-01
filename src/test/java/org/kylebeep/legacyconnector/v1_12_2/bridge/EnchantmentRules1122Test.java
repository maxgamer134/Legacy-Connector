package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentDamage;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.8 to 1.12: canApply asks canApplyAtEnchantingTable, which asks the item, which asks the enchantment's type (#717); and the damage of a mod's enchantment. */
class EnchantmentRules1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A stack carrying the data-driven enchantment of that id. */
    static net.minecraft.world.item.ItemStack enchanted(String id, int level) {
        var registry = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        var definition = net.minecraft.world.item.enchantment.Enchantment.definition(net.minecraft.core.HolderSet.empty(), 1, 5,
                net.minecraft.world.item.enchantment.Enchantment.constantCost(1), net.minecraft.world.item.enchantment.Enchantment.constantCost(2), 1);
        var holder = registry.register(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, net.minecraft.resources.ResourceLocation.parse(id)),
                new net.minecraft.world.item.enchantment.Enchantment(net.minecraft.network.chat.Component.literal(id), definition, net.minecraft.core.HolderSet.empty(),
                        net.minecraft.core.component.DataComponentMap.EMPTY), net.minecraft.core.RegistrationInfo.BUILT_IN);
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
        stack.enchant(holder, level);
        return stack;
    }

    private static class Ench extends Enchantment {
        Ench(EnumEnchantmentType type) {
            super(Rarity.COMMON, type, new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND});
        }

        @Override
        public float calcDamageByCreature(int level, EnumCreatureAttribute kind) {
            return kind == EnumCreatureAttribute.UNDEFINED ? level * 1.5F : 0.0F;
        }
    }

    private static final EnumEnchantmentType NONE = legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addEnchantmentType("rules_test_none", i -> false);

    /** A minimum that asks for the maximum, which asks for the minimum: 1.7.10 and 1.12.2 asked in the enchanting table only, the layer asks at the start. */
    @Test
    void aCostThatNeverReturnsIsTheBaseClasss() {
        Enchantment loop = new Ench(NONE) {
            @Override
            public int getMinEnchantability(int level) {
                return super.getMaxEnchantability(level);
            }
        };
        Enchantment plain = new Ench(NONE);
        for (int level = 1; level < 4; level++) {
            assertEquals(plain.getMinEnchantability(level), Enchantments1122.safeCost(loop, true, level));
            assertEquals(plain.getMaxEnchantability(level), Enchantments1122.safeCost(loop, false, level));
        }
    }

    /** Thaumic Bases registers {@code new ResourceLocation("tb.tainted")}, which is in the game's namespace. */
    @Test
    void anEnchantmentNamedWithoutTheModsIdIsNotTheGames() {
        assertFalse(Enchantments1122.ofGame("minecraft", "tb.tainted"));
        assertFalse(Enchantments1122.ofGame("thaumicbases", "sharpness"));
        for (String own : new String[] {"sharpness", "sweeping", "sweeping_edge", "mending", "wind_burst"}) assertTrue(Enchantments1122.ofGame("minecraft", own), own);
    }

    @Test
    void theTypeDecidesByDefault() {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD), bow = new ItemStack(Items.BOW);
        Enchantment weapon = new Ench(EnumEnchantmentType.WEAPON);
        assertTrue(weapon.canApply(sword));
        assertTrue(weapon.canApplyAtEnchantingTable(sword));
        assertFalse(weapon.canApply(bow));
        assertFalse(weapon.canApplyAtEnchantingTable(bow), "the item answered yes to every enchantment");
        Enchantment custom = new Ench(legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper.addEnchantmentType("rules_test_bow", i -> i == Items.BOW));
        assertTrue(custom.canApply(bow));
        assertFalse(custom.canApply(sword));
    }

    /** A type that takes nothing, the table's rule overridden: the anvil's rule follows it. */
    @Test
    void anOverriddenTableRuleCountsForTheAnvilToo() {
        Enchantment e = new Ench(NONE) {
            @Override
            public boolean canApplyAtEnchantingTable(ItemStack stack) {
                return stack.getItem() == Items.BOW;
            }
        };
        assertTrue(e.canApply(new ItemStack(Items.BOW)));
        assertFalse(e.canApply(new ItemStack(Items.DIAMOND_SWORD)));
    }

    @Test
    void anItemOverrideCountsForBoth() {
        Item item = new Item() {
            @Override
            public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
                return enchantment.type == EnumEnchantmentType.WEAPON;
            }
        };
        Enchantment weapon = new Ench(EnumEnchantmentType.WEAPON);
        assertTrue(item.canApplyAtEnchantingTable(null, weapon));
        assertFalse(item.canApplyAtEnchantingTable(null, new Ench(NONE)));
    }

    /** Vanilla's sharpness goes on an axe in the anvil and not at the table. */
    @Test
    void anOverriddenAnvilRuleLeavesTheTableAlone() {
        Enchantment sharpness = new EnchantmentDamage(Enchantment.Rarity.COMMON, 0, EntityEquipmentSlot.MAINHAND);
        ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
        assertTrue(sharpness.canApply(axe));
        assertFalse(sharpness.canApplyAtEnchantingTable(axe));
    }

    @Test
    void aModEnchantmentAddsItsDamageAndVanillasDoesNot() {
        Enchantment e = new Ench(EnumEnchantmentType.WEAPON);
        e.setRegistryName(new ResourceLocation("rulestest", "harder_hit"));
        Registries1122.ENCHANTMENTS.register(e);
        assertEquals(6.0F, Enchantments1122.meleeBonus(enchanted("rulestest:harder_hit", 4), null));
        assertEquals(0.0F, Enchantments1122.meleeBonus(enchanted("minecraft:sharpness", 5), null), "1.21.1 adds vanilla's itself");
        assertEquals(0.0F, Enchantments1122.meleeBonus(enchanted("othermod:modern", 5), null));
    }
}
