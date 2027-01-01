package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.EntitySubPredicate;
import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.MobEffectsPredicate;
import net.minecraft.advancements.critereon.PlayerPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stat;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.loot.functions.CopyCustomDataFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.FunctionReference;
import net.minecraft.world.level.storage.loot.functions.ListOperation;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.SetAttributesFunction;
import net.minecraft.world.level.storage.loot.functions.SetBannerPatternFunction;
import net.minecraft.world.level.storage.loot.functions.SetContainerContents;
import net.minecraft.world.level.storage.loot.functions.SetContainerLootTable;
import net.minecraft.world.level.storage.loot.functions.SetLoreFunction;
import net.minecraft.world.level.storage.loot.functions.SetStewEffectFunction;
import net.minecraft.world.level.storage.loot.predicates.BonusLevelTableCondition;
import net.minecraft.world.level.storage.loot.predicates.CompositeLootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.ConditionReference;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.minecraft.world.phys.Vec3;

/** Fields of loot functions, loot conditions and advancement predicates in the types 1.20.1 had (rows {@code $get$name} of mc-calls.tsv): for mods that show loot. */
public final class LootFields1201 {
    private LootFields1201() {}

    public static LootItemCondition[] conditions(LootItemConditionalFunction function) {
        return function.predicates.toArray(new LootItemCondition[0]);
    }

    public static LootItemCondition[] terms(CompositeLootItemCondition condition) {
        return condition.terms.toArray(new LootItemCondition[0]);
    }

    public static ResourceLocation referencedFunction(FunctionReference function) {
        return function.name.location();
    }

    public static ResourceLocation referencedCondition(ConditionReference condition) {
        return condition.name().location();
    }

    public static ResourceLocation containerTable(SetContainerLootTable function) {
        return function.name.location();
    }

    /** What the filled block was; since 1.20.5 the function names the component it fills, and of the game's blocks only the shulker box had such loot. */
    public static BlockEntityType<?> containerType(SetContainerContents function) {
        return BlockEntityType.SHULKER_BOX;
    }

    public static String copySource(CopyCustomDataFunction.CopyOperation operation) {
        return operation.sourcePath().asString();
    }

    public static String copyTarget(CopyCustomDataFunction.CopyOperation operation) {
        return operation.targetPath().asString();
    }

    /** Empty means any, then as now. */
    public static List<LegacyEnchantment> enchantments(EnchantRandomlyFunction function) {
        List<LegacyEnchantment> list = new ArrayList<>();
        function.options.ifPresent(set -> set.forEach(holder -> list.add(LegacyEnchantments.legacy(holder))));
        return list;
    }

    /** Whether the function may roll a treasure enchantment; without a set 1.21.1 rolls every enchantment there is. */
    public static boolean treasure(EnchantWithLevelsFunction function) {
        return function.options.map(set -> set.stream().anyMatch(holder -> holder.is(EnchantmentTags.TREASURE))).orElse(true);
    }

    public static UUID modifierId(SetAttributesFunction.Modifier modifier) {
        return MiddleCompat.modifierUuid(plain(modifier));
    }

    public static String modifierName(SetAttributesFunction.Modifier modifier) {
        return HolderCompat.modifierName(plain(modifier));
    }

    private static AttributeModifier plain(SetAttributesFunction.Modifier modifier) {
        return new AttributeModifier(modifier.id(), 0.0, modifier.operation());
    }

    /** The slots of its groups, each once. */
    public static EquipmentSlot[] modifierSlots(SetAttributesFunction.Modifier modifier) {
        return java.util.Arrays.stream(EquipmentSlot.values()).filter(slot -> modifier.slots().stream().anyMatch(group -> group.test(slot))).toArray(EquipmentSlot[]::new);
    }

    public static List<Pair<Holder<BannerPattern>, DyeColor>> bannerPatterns(SetBannerPatternFunction function) {
        List<Pair<Holder<BannerPattern>, DyeColor>> list = new ArrayList<>();
        for (var layer : function.patterns.layers()) list.add(Pair.of(layer.pattern(), layer.color()));
        return list;
    }

    public static boolean replacesLore(SetLoreFunction function) {
        return function.mode instanceof ListOperation.ReplaceAll;
    }

    public static Map<MobEffect, NumberProvider> stewEffects(SetStewEffectFunction function) {
        Map<MobEffect, NumberProvider> map = new LinkedHashMap<>();
        for (var entry : function.effects) map.put(entry.effect().value(), entry.duration());
        return map;
    }

    public static LegacyEnchantment bonusEnchantment(BonusLevelTableCondition condition) {
        return LegacyEnchantments.legacy(condition.enchantment());
    }

    public static float[] bonusValues(BonusLevelTableCondition condition) {
        float[] values = new float[condition.values().size()];
        for (int i = 0; i < values.length; i++) values[i] = condition.values().get(i);
        return values;
    }

    // ------------------------------------------------------------------ advancement predicates: ANY where 1.21 has an empty Optional

    public static LocationPredicate location(EntityPredicate predicate) {
        return predicate.location().located().orElseGet(CritCompat::anyLocation);
    }

    public static LocationPredicate steppingOn(EntityPredicate predicate) {
        return predicate.location().steppingOn().orElseGet(CritCompat::anyLocation);
    }

    public static Map<MobEffect, MobEffectsPredicate.MobEffectInstancePredicate> effects(MobEffectsPredicate predicate) {
        Map<MobEffect, MobEffectsPredicate.MobEffectInstancePredicate> map = new LinkedHashMap<>();
        predicate.effectMap().forEach((effect, instance) -> map.put(effect.value(), instance));
        return map;
    }

    /** Null for any; several game modes had no form in 1.20.1 and answer null, too. */
    public static GameType gameType(PlayerPredicate predicate) {
        List<GameType> types = predicate.gameType().types();
        return types.size() == 1 ? types.getFirst() : null;
    }

    public static Map<Stat<?>, MinMaxBounds.Ints> stats(PlayerPredicate predicate) {
        Map<Stat<?>, MinMaxBounds.Ints> map = new LinkedHashMap<>();
        for (var matcher : predicate.stats()) map.put(matcher.stat().get(), matcher.range());
        return map;
    }

    private static final class AnyType {
        static final EntityTypePredicate TYPE = new EntityTypePredicate(
                new net.neoforged.neoforge.registries.holdersets.AnyHolderSet<>(BuiltInRegistries.ENTITY_TYPE.asLookup()));
    }

    public static EntityTypePredicate anyType() {
        return AnyType.TYPE;
    }

    private static final class AnySub implements EntitySubPredicate {
        static final AnySub SUB = new AnySub();
        private final MapCodec<AnySub> codec = MapCodec.unit(this);

        @Override
        public MapCodec<AnySub> codec() {
            return codec;
        }

        @Override
        public boolean matches(Entity entity, ServerLevel level, Vec3 position) {
            return true;
        }
    }

    public static EntitySubPredicate anySub() {
        return AnySub.SUB;
    }
}
