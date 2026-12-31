package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.advancements.critereon.MobEffectsPredicate;
import net.minecraft.advancements.critereon.PlayerPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.loot.functions.CopyCustomDataFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.FunctionReference;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.SetAttributesFunction;
import net.minecraft.world.level.storage.loot.functions.SetContainerLootTable;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.functions.SetLoreFunction;
import net.minecraft.world.level.storage.loot.functions.SetStewEffectFunction;
import net.minecraft.world.level.storage.loot.predicates.AllOfCondition;
import net.minecraft.world.level.storage.loot.predicates.ConditionReference;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.predicates.WeatherCheck;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.20.1 mod that shows loot reads from loot functions, conditions and predicates: the old types with the values of 1.21.1's objects. */
class LootFields1201Test {
    private static final ResourceLocation NAME = ResourceLocation.fromNamespaceAndPath("mod", "thing");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T> T read(Codec<T> codec, String json) {
        return codec.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    void conditionsAreArrays() {
        var function = (LootItemConditionalFunction) SetItemCountFunction.setCount(ConstantValue.exactly(2)).when(ExplosionCondition.survivesExplosion()).build();
        assertEquals(1, LootFields1201.conditions(function).length);
        var all = AllOfCondition.allOf(ExplosionCondition.survivesExplosion(), WeatherCheck.weather()).build();
        assertEquals(2, LootFields1201.terms((net.minecraft.world.level.storage.loot.predicates.CompositeLootItemCondition) all).length);
    }

    @Test
    void referencesAreNames() {
        assertEquals(NAME, LootFields1201.referencedFunction((FunctionReference) FunctionReference.functionReference(ResourceKey.create(Registries.ITEM_MODIFIER, NAME)).build()));
        assertEquals(NAME, LootFields1201.referencedCondition((ConditionReference) ConditionReference.conditionReference(ResourceKey.create(Registries.PREDICATE, NAME)).build()));
        assertEquals(NAME, LootFields1201.containerTable((SetContainerLootTable) SetContainerLootTable.withLootTable(BlockEntityType.CHEST,
                ResourceKey.create(Registries.LOOT_TABLE, NAME)).build()));
    }

    @Test
    void anAttributeModifierHasItsIdNameAndSlots() {
        UUID id = UUID.fromString("7e0292f2-9434-48d5-a29f-9583af7df27f");
        var modifier = read(SetAttributesFunction.Modifier.CODEC, "{\"id\":\"minecraft:modifier/" + id
                + "\",\"attribute\":\"minecraft:generic.max_health\",\"operation\":\"add_value\",\"amount\":2,\"slot\":[\"hand\",\"head\"]}");
        assertEquals(id, LootFields1201.modifierId(modifier));
        assertEquals("modifier/" + id, LootFields1201.modifierName(modifier));
        assertArrayEquals(new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD}, LootFields1201.modifierSlots(modifier));
    }

    @Test
    void smallValues() {
        var copy = read(CopyCustomDataFunction.CopyOperation.CODEC, "{\"source\":\"Items[0].id\",\"target\":\"BlockEntityTag.Id\",\"op\":\"replace\"}");
        assertEquals("Items[0].id", LootFields1201.copySource(copy));
        assertEquals("BlockEntityTag.Id", LootFields1201.copyTarget(copy));
        assertTrue(LootFields1201.replacesLore(read(SetLoreFunction.CODEC.codec(), "{\"lore\":[],\"mode\":\"replace_all\"}")));
        assertFalse(LootFields1201.replacesLore(read(SetLoreFunction.CODEC.codec(), "{\"lore\":[],\"mode\":\"append\"}")));
        assertEquals(List.of(), LootFields1201.enchantments((EnchantRandomlyFunction) EnchantRandomlyFunction.randomEnchantment().build()));
        var stew = (SetStewEffectFunction) SetStewEffectFunction.stewEffect().withEffect(MobEffects.BLINDNESS, ConstantValue.exactly(5)).build();
        assertEquals(Map.of(MobEffects.BLINDNESS.value(), ConstantValue.exactly(5)), LootFields1201.stewEffects(stew));
    }

    /** Asked by a mod that lists loot, with no roll running. */
    @Test
    void treasureIsWhatTheFunctionsOwnSetHolds() {
        var table = EnchantCandidates1201Test.enchantment("sharpness", net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE);
        var treasure = EnchantCandidates1201Test.enchantment("mending", net.minecraft.tags.EnchantmentTags.TREASURE);
        assertTrue(LootFields1201.treasure(withLevels(net.minecraft.core.HolderSet.direct(table, treasure))));
        assertFalse(LootFields1201.treasure(withLevels(net.minecraft.core.HolderSet.direct(table))));
        assertTrue(LootFields1201.treasure(withLevels(null)), "every enchantment there is");
    }

    private static net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction withLevels(
            net.minecraft.core.HolderSet<net.minecraft.world.item.enchantment.Enchantment> set) {
        var builder = new net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction.Builder(ConstantValue.exactly(5));
        if (set != null) builder.fromOptions(set);
        return (net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction) builder.build();
    }

    @Test
    void whatAPredicateDoesNotAskForIsAny() {
        var any = EntityPredicate.Builder.entity().build();
        assertSame(CritCompat.anyLocation(), LootFields1201.location(any));
        assertSame(CritCompat.anyLocation(), LootFields1201.steppingOn(any));
        var there = EntityPredicate.Builder.entity().located(LocationPredicate.Builder.atYLocation(net.minecraft.advancements.critereon.MinMaxBounds.Doubles.atLeast(4))).build();
        assertEquals(there.location().located().orElseThrow(), LootFields1201.location(there));
        assertTrue(LootFields1201.anyType().matches(EntityType.PIG));
        assertTrue(LootFields1201.anySub().matches(null, null, null));
        assertSame(LootFields1201.anySub(), LootFields1201.anySub());
    }

    @Test
    void effectsGameModeAndStatistics() {
        var effects = MobEffectsPredicate.Builder.effects().and(MobEffects.POISON).build().orElseThrow();
        assertEquals(java.util.Set.of(MobEffects.POISON.value()), LootFields1201.effects(effects).keySet());
        assertNull(LootFields1201.gameType(PlayerPredicate.Builder.player().build()));
        var creative = read(PlayerPredicate.CODEC.codec(), "{\"gamemode\":[\"creative\"],\"stats\":[{\"type\":\"minecraft:custom\",\"stat\":\"minecraft:jump\",\"value\":{\"min\":3}}]}");
        assertEquals(GameType.CREATIVE, LootFields1201.gameType(creative));
        assertEquals(java.util.Set.of(Stats.CUSTOM.get(Stats.JUMP)), LootFields1201.stats(creative).keySet());
    }
}
