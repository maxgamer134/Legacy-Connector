package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.advancements.criterion.DamageSourcePredicate;
import net.minecraft.advancements.criterion.EntityEquipmentPredicate;
import net.minecraft.advancements.criterion.EntityFlagsPredicate;
import net.minecraft.advancements.criterion.EntityPredicate;
import net.minecraft.advancements.criterion.FluidPredicate;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.LightPredicate;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.advancements.criterion.MobEffectsPredicate;
import net.minecraft.advancements.criterion.StatePropertiesPredicate;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.functions.ListOperation;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.SetLoreFunction;
import net.minecraft.world.level.storage.loot.functions.SetNameFunction;
import net.minecraft.world.level.storage.loot.predicates.WeatherCheck;

/**
 * 1.19.2-1.20.1 advancement predicate builders and loot builders (stage D rows, {@code forward/1.20.1/mc-calls.tsv}). 1.20.5 made the builders take
 * other builders and optional values: a built predicate is handed over through a builder that builds it, or, where that builder's constructor is
 * private, set on the builder's field (widened in the access transformer).
 */
public final class PredicateBuilders1201 {
    private PredicateBuilders1201() {
    }

    private static EntityPredicate.Builder entity(EntityPredicate predicate) {
        return new EntityPredicate.Builder() {
            @Override
            public EntityPredicate build() {
                return predicate;
            }
        };
    }

    public static DamageSourcePredicate.Builder damageDirect(DamageSourcePredicate.Builder b, EntityPredicate entity) {
        return b.direct(entity(entity));
    }

    public static DamageSourcePredicate.Builder damageSource(DamageSourcePredicate.Builder b, EntityPredicate entity) {
        return b.source(entity(entity));
    }

    public static EntityPredicate.Builder effects(EntityPredicate.Builder b, MobEffectsPredicate effects) {
        return b.effects(new MobEffectsPredicate.Builder() {
            @Override
            public Optional<MobEffectsPredicate> build() {
                return Optional.ofNullable(effects);
            }
        });
    }

    private static LocationPredicate.Builder location(LocationPredicate location) {
        return new LocationPredicate.Builder() {
            @Override
            public LocationPredicate build() {
                return location;
            }
        };
    }

    public static EntityPredicate.Builder located(EntityPredicate.Builder b, LocationPredicate location) {
        return b.located(location(location));
    }

    public static EntityPredicate.Builder steppingOn(EntityPredicate.Builder b, LocationPredicate location) {
        return b.steppingOn(location(location));
    }

    public static EntityPredicate.Builder targetedEntity(EntityPredicate.Builder b, EntityPredicate target) {
        return b.targetedEntity(entity(target));
    }

    public static EntityPredicate.Builder vehicle(EntityPredicate.Builder b, EntityPredicate vehicle) {
        return b.vehicle(entity(vehicle));
    }

    public static EntityPredicate.Builder passenger(EntityPredicate.Builder b, EntityPredicate passenger) {
        return b.passenger(entity(passenger));
    }

    public static EntityEquipmentPredicate.Builder head(EntityEquipmentPredicate.Builder b, ItemPredicate item) {
        b.head = Optional.ofNullable(item);
        return b;
    }

    public static EntityEquipmentPredicate.Builder chest(EntityEquipmentPredicate.Builder b, ItemPredicate item) {
        b.chest = Optional.ofNullable(item);
        return b;
    }

    public static EntityEquipmentPredicate.Builder legs(EntityEquipmentPredicate.Builder b, ItemPredicate item) {
        b.legs = Optional.ofNullable(item);
        return b;
    }

    public static EntityEquipmentPredicate.Builder feet(EntityEquipmentPredicate.Builder b, ItemPredicate item) {
        b.feet = Optional.ofNullable(item);
        return b;
    }

    public static EntityEquipmentPredicate.Builder offhand(EntityEquipmentPredicate.Builder b, ItemPredicate item) {
        b.offhand = Optional.ofNullable(item);
        return b;
    }

    public static LocationPredicate.Builder setFluid(LocationPredicate.Builder b, FluidPredicate fluid) {
        b.fluid = Optional.ofNullable(fluid);
        return b;
    }

    public static LocationPredicate.Builder setLight(LocationPredicate.Builder b, LightPredicate light) {
        b.light = Optional.ofNullable(light);
        return b;
    }

    /** {@code new EntityFlagsPredicate(onFire, crouching, sprinting, swimming, baby)}: 1.20.5 added on ground and flying (unchecked here). */
    public static EntityFlagsPredicate entityFlags(@Nullable Boolean onFire, @Nullable Boolean crouching, @Nullable Boolean sprinting,
            @Nullable Boolean swimming, @Nullable Boolean baby) {
        return new EntityFlagsPredicate(Optional.empty(), Optional.ofNullable(onFire), Optional.ofNullable(crouching), Optional.ofNullable(sprinting),
                Optional.ofNullable(swimming), Optional.empty(), Optional.ofNullable(baby));
    }

    /** {@code new FluidPredicate(tag, fluid, properties)}: the tag's fluids, else the one fluid, else any. */
    public static FluidPredicate fluidPredicate(@Nullable TagKey<Fluid> tag, @Nullable Fluid fluid, @Nullable StatePropertiesPredicate properties) {
        // one implementation of the 1.20.1 constructor (the mc-calls row goes to PredicateGaps1201.newFluidPredicate)
        return PredicateGaps1201.newFluidPredicate(tag, fluid, properties);
    }

    /** {@code WeatherCheck.Builder.setRaining(Boolean)}: null left it unchecked. */
    public static WeatherCheck.Builder setRaining(WeatherCheck.Builder b, @Nullable Boolean raining) {
        return raining == null ? b : b.setRaining(raining);
    }

    public static WeatherCheck.Builder setThundering(WeatherCheck.Builder b, @Nullable Boolean thundering) {
        return thundering == null ? b : b.setThundering(thundering);
    }

    /** {@code SetNameFunction.setName(name)}: it set the item's custom name. */
    public static LootItemConditionalFunction.Builder<?> setName(Component name) {
        return SetNameFunction.setName(name, SetNameFunction.Target.CUSTOM_NAME);
    }

    /** {@code SetLoreFunction.Builder.setReplace(replace)}: replace the lore or add to it. */
    public static SetLoreFunction.Builder setReplace(SetLoreFunction.Builder b, boolean replace) {
        return b.setMode(replace ? ListOperation.ReplaceAll.INSTANCE : ListOperation.Append.INSTANCE);
    }
}
