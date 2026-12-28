package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code set_attributes} and {@code enchant_with_levels} as the versions up to 1.20.1 ran them. */
class OldLootFunctions1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static OldAttributesLoot1201.Modifier modifier(String json) {
        return OldAttributesLoot1201.Modifier.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    private static List<ItemAttributeModifiers.Entry> entries(ItemStack stack) {
        return stack.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers();
    }

    @Test
    void aUuidIsTheIdOfAModifierMadeInCode() {
        var m = modifier("{\"name\": \"n\", \"attribute\": \"generic.armor\", \"operation\": \"addition\", \"amount\": 2, \"slot\": \"head\","
                + " \"id\": \"2AD3F246-FEE1-4E67-B886-69FD380BB150\"}");
        ItemStack stack = new ItemStack(Items.STICK);
        OldAttributesLoot1201.add(stack, m, EquipmentSlot.HEAD, 2);
        assertEquals("legacyconnector:modifier/2ad3f246-fee1-4e67-b886-69fd380bb150", entries(stack).getFirst().modifier().id().toString());
    }

    @Test
    void withoutOneEveryItemGetsItsOwnAndNothingIsReplaced() {
        var m = modifier("{\"name\": \"n\", \"attribute\": \"minecraft:generic.maxHealth\", \"operation\": \"multiply_base\", \"amount\": 1, \"slot\": [\"head\", \"feet\"]}");
        assertEquals(List.of(EquipmentSlot.HEAD, EquipmentSlot.FEET), m.slots());
        ItemStack a = new ItemStack(Items.STICK);
        ItemStack b = new ItemStack(Items.STICK);
        OldAttributesLoot1201.add(a, m, EquipmentSlot.HEAD, 1);
        OldAttributesLoot1201.add(b, m, EquipmentSlot.HEAD, 1);
        assertNotEquals(entries(a).getFirst().modifier().id(), entries(b).getFirst().modifier().id());
        OldAttributesLoot1201.add(a, m, EquipmentSlot.FEET, 1);
        assertEquals(2, entries(a).size());
    }

    @Test
    void theFirstModifierOfAStackReplacesTheItemsOwn() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        assertEquals(2, entries(sword).size());
        OldAttributesLoot1201.add(sword, modifier("{\"name\": \"n\", \"attribute\": \"generic.luck\", \"operation\": \"addition\", \"amount\": 1, \"slot\": \"mainhand\"}"),
                EquipmentSlot.MAINHAND, 1);
        assertEquals(1, entries(sword).size());
    }

    @Test
    void theTreasureSwitchChoosesTheSet() throws Exception {
        MappedRegistry<Enchantment> registry = new MappedRegistry<>(Registries.ENCHANTMENT, Lifecycle.stable());
        var plain = registry.register(key("plain"), enchantment("plain"), RegistrationInfo.BUILT_IN);
        var treasure = registry.register(key("treasure"), enchantment("treasure"), RegistrationInfo.BUILT_IN);
        registry.bindTags(Map.of(EnchantmentTags.IN_ENCHANTING_TABLE, List.of(plain), EnchantmentTags.ON_RANDOM_LOOT, List.of(plain, treasure)));
        registry.freeze();
        HolderLookup.Provider provider = HolderLookup.Provider.create(java.util.stream.Stream.of(registry.asLookup()));
        var condition = List.of(LootItemRandomChanceCondition.randomChance(0.5F).build());
        assertEquals(List.of(plain), options(new RollTimeEnchantWithLevels1201(condition, ConstantValue.exactly(30), false).resolved(provider, condition)));
        assertEquals(List.of(plain, treasure), options(new RollTimeEnchantWithLevels1201(condition, ConstantValue.exactly(30), true).resolved(provider, condition)));
        assertTrue(Round11Compat.allowTreasure(Round11Compat.enchantWithLevels(ConstantValue.exactly(30))) instanceof RollTimeEnchantWithLevels1201.Builder);
    }

    private static ResourceKey<Enchantment> key(String name) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath("test", name));
    }

    private static Enchantment enchantment(String name) {
        return Enchantment.enchantment(Enchantment.definition(HolderSet.direct(), 1, 1, Enchantment.constantCost(1), Enchantment.constantCost(1), 1)).build(key(name).location());
    }

    private static List<?> options(Object function) throws Exception {
        var options = EnchantWithLevelsFunction.class.getDeclaredField("options");
        options.setAccessible(true);
        return ((HolderSet<?>) ((java.util.Optional<?>) options.get(function)).orElseThrow()).stream().toList();
    }
}
