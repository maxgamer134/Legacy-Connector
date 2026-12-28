package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Placebo 1.16's random enchantment entries built before a world exists: the {@code on_random_loot} tag is resolved when the loot rolls. */
class RollTimeEnchantRandomly1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theBuilderKeepsTheModsConditionsAndSwitch() {
        var built = new RollTimeEnchantRandomly1201.Builder().when(LootItemRandomChanceCondition.randomChance(0.5F)).build();
        RollTimeEnchantRandomly1201 f = assertInstanceOf(RollTimeEnchantRandomly1201.class, built);
        assertEquals(1, f.conditions().size());
        assertTrue(f.onlyCompatible());
        assertSame(LootItemFunctions.ENCHANT_RANDOMLY, f.getType());
        var any = (RollTimeEnchantRandomly1201) new RollTimeEnchantRandomly1201.Builder().allowingIncompatibleEnchantments().build();
        assertFalse(any.onlyCompatible());
    }

    @Test
    void withoutAWorldTheLayerHandsOutTheRollTimeBuilder() {
        if (MigrateContext.provider() == null) assertInstanceOf(RollTimeEnchantRandomly1201.Builder.class, Round11Compat.randomApplicableEnchantment());
    }

    private static Enchantment enchantment(String name) {
        return Enchantment.enchantment(Enchantment.definition(HolderSet.direct(), 1, 1, Enchantment.constantCost(1), Enchantment.constantCost(1), 1))
                .build(Identifier.fromNamespaceAndPath("test", name));
    }

    @Test
    void theRollDrawsFromTheOnRandomLootTagOnly() throws Exception {
        MappedRegistry<Enchantment> registry = new MappedRegistry<>(Registries.ENCHANTMENT, Lifecycle.stable());
        var discoverable = registry.register(ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath("test", "mending_like")),
                enchantment("mending_like"), RegistrationInfo.BUILT_IN);
        var hidden = registry.register(ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath("test", "soul_speed_like")),
                enchantment("soul_speed_like"), RegistrationInfo.BUILT_IN);
        registry.bindTags(Map.of(EnchantmentTags.ON_RANDOM_LOOT, List.of(discoverable)));
        registry.freeze();
        HolderLookup.Provider provider = HolderLookup.Provider.create(java.util.stream.Stream.of(registry.asLookup()));
        var f = (RollTimeEnchantRandomly1201) new RollTimeEnchantRandomly1201.Builder().build();
        EnchantRandomlyFunction resolved = assertInstanceOf(EnchantRandomlyFunction.class, f.resolved(provider));
        var options = EnchantRandomlyFunction.class.getDeclaredField("options");
        options.setAccessible(true);
        @SuppressWarnings("unchecked")
        var set = ((java.util.Optional<HolderSet<Enchantment>>) options.get(resolved)).orElseThrow();
        assertTrue(set.contains(discoverable));
        assertFalse(set.contains(hidden));
        assertEquals(1, set.size());
    }
}
