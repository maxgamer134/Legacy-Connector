package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.advancements.critereon.*;
import net.minecraft.commands.CacheableFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * 1.20.1's conditions of advancements from finished predicates ({@code forward/1.20.1/mc-calls.tsv}). 1.21.1 takes optional predicates there or their builders
 * only, and gives a criterion where 1.20.1 gave the bare condition: the same condition is made, and its trigger is remembered for {@link Round6Compat#newCriterion}.
 */
public final class TriggerCalls1201 {
    private TriggerCalls1201() {}

    private static <T extends CriterionTriggerInstance> T of(CriterionTrigger<T> trigger, T condition) {
        Round6Compat.MADE_BY.put(condition, trigger);
        return condition;
    }

    /** 1.20.1's {@code EntityPredicate.ANY}: it asks nothing, not even that there is an entity. */
    private static final class Any {
        private static final EntityPredicate ONE = EntityPredicate.Builder.entity().build();
    }

    private static Optional<ContextAwarePredicate> who(EntityPredicate entity) {
        return entity == null || entity.equals(Any.ONE) ? Optional.empty() : Optional.of(EntityPredicate.wrap(entity));
    }

    private static List<ContextAwarePredicate> all(ContextAwarePredicate[] predicates) {
        return predicates == null ? List.of() : List.of(predicates);
    }

    private static ResourceKey<LootTable> table(ResourceLocation id) {
        return ResourceKey.create(Registries.LOOT_TABLE, id);
    }

    // ------------------------------------------------------------------ kills and damage

    private static KilledTrigger.TriggerInstance killed(KilledTrigger trigger, EntityPredicate entity, DamageSourcePredicate blow) {
        return of(trigger, new KilledTrigger.TriggerInstance(Optional.empty(), who(entity), Optional.ofNullable(blow)));
    }

    public static KilledTrigger.TriggerInstance playerKilledEntity(EntityPredicate entity) {
        return killed(CriteriaTriggers.PLAYER_KILLED_ENTITY, entity, null);
    }

    public static KilledTrigger.TriggerInstance playerKilledEntity(EntityPredicate entity, DamageSourcePredicate blow) {
        return killed(CriteriaTriggers.PLAYER_KILLED_ENTITY, entity, blow);
    }

    public static KilledTrigger.TriggerInstance playerKilledEntity(EntityPredicate.Builder entity, DamageSourcePredicate blow) {
        return killed(CriteriaTriggers.PLAYER_KILLED_ENTITY, entity.build(), blow);
    }

    public static KilledTrigger.TriggerInstance playerKilledEntity(EntityPredicate entity, DamageSourcePredicate.Builder blow) {
        return killed(CriteriaTriggers.PLAYER_KILLED_ENTITY, entity, blow.build());
    }

    public static KilledTrigger.TriggerInstance entityKilledPlayer(EntityPredicate entity) {
        return killed(CriteriaTriggers.ENTITY_KILLED_PLAYER, entity, null);
    }

    public static KilledTrigger.TriggerInstance entityKilledPlayer(EntityPredicate entity, DamageSourcePredicate blow) {
        return killed(CriteriaTriggers.ENTITY_KILLED_PLAYER, entity, blow);
    }

    public static KilledTrigger.TriggerInstance entityKilledPlayer(EntityPredicate.Builder entity, DamageSourcePredicate blow) {
        return killed(CriteriaTriggers.ENTITY_KILLED_PLAYER, entity.build(), blow);
    }

    public static KilledTrigger.TriggerInstance entityKilledPlayer(EntityPredicate entity, DamageSourcePredicate.Builder blow) {
        return killed(CriteriaTriggers.ENTITY_KILLED_PLAYER, entity, blow.build());
    }

    public static PlayerHurtEntityTrigger.TriggerInstance playerHurtEntity(DamagePredicate damage, EntityPredicate entity) {
        return of(CriteriaTriggers.PLAYER_HURT_ENTITY, new PlayerHurtEntityTrigger.TriggerInstance(Optional.empty(), Optional.ofNullable(damage), who(entity)));
    }

    public static PlayerHurtEntityTrigger.TriggerInstance playerHurtEntity(DamagePredicate.Builder damage, EntityPredicate entity) {
        return playerHurtEntity(damage.build(), entity);
    }

    public static PlayerHurtEntityTrigger.TriggerInstance playerHurtEntity(DamagePredicate damage) {
        return playerHurtEntity(damage, null);
    }

    public static PlayerHurtEntityTrigger.TriggerInstance playerHurtEntity(DamagePredicate.Builder damage) {
        return playerHurtEntity(damage.build(), null);
    }

    public static PlayerHurtEntityTrigger.TriggerInstance playerHurtEntity(EntityPredicate entity) {
        return playerHurtEntity((DamagePredicate) null, entity);
    }

    public static KilledByCrossbowTrigger.TriggerInstance killedByCrossbow(ContextAwarePredicate player, ContextAwarePredicate[] victims, MinMaxBounds.Ints types) {
        return of(CriteriaTriggers.KILLED_BY_CROSSBOW, new KilledByCrossbowTrigger.TriggerInstance(Optional.ofNullable(player), all(victims), types));
    }

    public static ChanneledLightningTrigger.TriggerInstance channeledLightning(ContextAwarePredicate player, ContextAwarePredicate[] victims) {
        return of(CriteriaTriggers.CHANNELED_LIGHTNING, new ChanneledLightningTrigger.TriggerInstance(Optional.ofNullable(player), all(victims)));
    }

    public static ChanneledLightningTrigger.TriggerInstance channeledLightning(EntityPredicate[] victims) {
        return of(CriteriaTriggers.CHANNELED_LIGHTNING, new ChanneledLightningTrigger.TriggerInstance(Optional.empty(),
                java.util.Arrays.stream(victims).map(e -> EntityPredicate.wrap(e)).toList()));
    }

    public static LightningStrikeTrigger.TriggerInstance lightningStrike(EntityPredicate lightning, EntityPredicate bystander) {
        return of(CriteriaTriggers.LIGHTNING_STRIKE, new LightningStrikeTrigger.TriggerInstance(Optional.empty(), who(lightning), who(bystander)));
    }

    // ------------------------------------------------------------------ the player, animals, places

    public static EffectsChangedTrigger.TriggerInstance hasEffects(MobEffectsPredicate effects) {
        return of(CriteriaTriggers.EFFECTS_CHANGED, new EffectsChangedTrigger.TriggerInstance(Optional.empty(), Optional.ofNullable(effects), Optional.empty()));
    }

    public static EffectsChangedTrigger.TriggerInstance gotEffectsFrom(EntityPredicate source) {
        return of(CriteriaTriggers.EFFECTS_CHANGED, new EffectsChangedTrigger.TriggerInstance(Optional.empty(), Optional.empty(), who(source)));
    }

    public static PlayerTrigger.TriggerInstance located(EntityPredicate player) {
        return of(CriteriaTriggers.LOCATION, new PlayerTrigger.TriggerInstance(who(player)));
    }

    public static DistanceTrigger.TriggerInstance fallFromHeight(EntityPredicate.Builder player, DistancePredicate distance, LocationPredicate start) {
        return of(CriteriaTriggers.FALL_FROM_HEIGHT, new DistanceTrigger.TriggerInstance(Optional.of(EntityPredicate.wrap(player)), Optional.ofNullable(start),
                Optional.ofNullable(distance)));
    }

    public static BredAnimalsTrigger.TriggerInstance bredAnimals(EntityPredicate parent, EntityPredicate partner, EntityPredicate child) {
        return of(CriteriaTriggers.BRED_ANIMALS, new BredAnimalsTrigger.TriggerInstance(Optional.empty(), who(parent), who(partner), who(child)));
    }

    public static TameAnimalTrigger.TriggerInstance tamedAnimal(EntityPredicate animal) {
        return of(CriteriaTriggers.TAME_ANIMAL, new TameAnimalTrigger.TriggerInstance(Optional.empty(), who(animal)));
    }

    public static TargetBlockTrigger.TriggerInstance targetHit(MinMaxBounds.Ints signal, ContextAwarePredicate projectile) {
        return of(CriteriaTriggers.TARGET_BLOCK_HIT, new TargetBlockTrigger.TriggerInstance(Optional.empty(), signal, Optional.ofNullable(projectile)));
    }

    // ------------------------------------------------------------------ items and loot

    public static ItemDurabilityTrigger.TriggerInstance changedDurability(ItemPredicate item, MinMaxBounds.Ints durability) {
        return of(CriteriaTriggers.ITEM_DURABILITY_CHANGED, new ItemDurabilityTrigger.TriggerInstance(Optional.empty(), Optional.ofNullable(item), durability,
                MinMaxBounds.Ints.ANY));
    }

    public static ShotCrossbowTrigger.TriggerInstance shotCrossbow(ItemPredicate item) {
        return of(CriteriaTriggers.SHOT_CROSSBOW, new ShotCrossbowTrigger.TriggerInstance(Optional.empty(), Optional.ofNullable(item)));
    }

    public static PickedUpItemTrigger.TriggerInstance thrownItemPickedUpByEntity(ContextAwarePredicate player, ItemPredicate item, ContextAwarePredicate entity) {
        return pickedUp(CriteriaTriggers.THROWN_ITEM_PICKED_UP_BY_ENTITY, player, item, entity);
    }

    public static PickedUpItemTrigger.TriggerInstance thrownItemPickedUpByPlayer(ContextAwarePredicate player, ItemPredicate item, ContextAwarePredicate entity) {
        return pickedUp(CriteriaTriggers.THROWN_ITEM_PICKED_UP_BY_PLAYER, player, item, entity);
    }

    private static PickedUpItemTrigger.TriggerInstance pickedUp(PickedUpItemTrigger trigger, ContextAwarePredicate player, ItemPredicate item,
            ContextAwarePredicate entity) {
        return of(trigger, new PickedUpItemTrigger.TriggerInstance(Optional.ofNullable(player), Optional.ofNullable(item), Optional.ofNullable(entity)));
    }

    public static LootTableTrigger.TriggerInstance lootTable(ContextAwarePredicate player, ResourceLocation id) {
        return of(CriteriaTriggers.GENERATE_LOOT, new LootTableTrigger.TriggerInstance(Optional.ofNullable(player), table(id)));
    }

    public static LootTableTrigger.TriggerInstance lootTableUsed(ResourceLocation id) {
        return lootTable(null, id);
    }

    public static boolean lootTableMatches(LootTableTrigger.TriggerInstance condition, ResourceLocation id) {
        return condition.lootTable().location().equals(id);
    }

    // ------------------------------------------------------------------ what the player has done; the advancement itself

    public static PlayerPredicate.Builder addStat(PlayerPredicate.Builder builder, Stat<?> stat, MinMaxBounds.Ints range) {
        return addOne(builder, stat, range);
    }

    private static <T> PlayerPredicate.Builder addOne(PlayerPredicate.Builder builder, Stat<T> stat, MinMaxBounds.Ints range) {
        var registry = stat.getType().getRegistry();
        return builder.addStat(stat.getType(), registry.getHolderOrThrow(registry.getResourceKey(stat.getValue()).orElseThrow()), range);
    }

    public static PlayerPredicate.Builder setGameType(PlayerPredicate.Builder builder, GameType type) {
        return builder.setGameType(type == null ? GameTypePredicate.ANY : GameTypePredicate.of(type));
    }

    public static PlayerPredicate.Builder setLookingAt(PlayerPredicate.Builder builder, EntityPredicate entity) {
        // nothing asked: an empty predicate of today still wants an entity to be there
        if (entity == null || entity.equals(EntityPredicate.Builder.entity().build())) return builder;
        return builder.setLookingAt(new EntityPredicate.Builder() {
            @Override
            public EntityPredicate build() {
                return entity;
            }
        });
    }

    public static Advancement.Builder requirements(Advancement.Builder builder, String[][] requirements) {
        return builder.requirements(new AdvancementRequirements(AdvancementCompat.requirementLists(requirements)));
    }

    public static AdvancementRewards rewards(int experience, ResourceLocation[] loot, ResourceLocation[] recipes, CacheableFunction function) {
        return new AdvancementRewards(experience, java.util.Arrays.stream(loot).map(TriggerCalls1201::table).toList(), List.of(recipes),
                function == MiscCompat.noCacheableFunction() ? Optional.empty() : Optional.ofNullable(function));
    }
}
