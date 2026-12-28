package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.criterion.DamageSourcePredicate;
import net.minecraft.advancements.criterion.EntityEquipmentPredicate;
import net.minecraft.advancements.criterion.EntityFlagsPredicate;
import net.minecraft.advancements.criterion.EntityPredicate;
import net.minecraft.advancements.criterion.FluidPredicate;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.advancements.criterion.TagPredicate;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.predicates.WeatherCheck;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PredicateBuilders1192;

/** The 1.19.2-1.20.1 predicate builder calls build the 1.21.1 predicates they stood for (the probe's LootJS bindings use them). */
class PredicateBuilders1201Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void builtPredicatesReachTheBuilders() {
        EntityPredicate target = EntityPredicate.Builder.entity().team("blue").build();
        LocationPredicate where = LocationPredicate.Builder.location().setY(MinMaxBounds.Doubles.atLeast(10)).build();
        EntityPredicate built = PredicateBuilders1201.vehicle(PredicateBuilders1201.located(EntityPredicate.Builder.entity(), where), target).build();
        assertEquals(Optional.of(where), built.location().located());
        assertEquals(Optional.of(target), built.vehicle());

        DamageSourcePredicate damage = PredicateBuilders1201.damageSource(PredicateBuilders1192.isFire(DamageSourcePredicate.Builder.damageType(), true),
                target).build();
        assertEquals(List.of(TagPredicate.is(DamageTypeTags.IS_FIRE)), damage.tags());
        assertEquals(Optional.of(target), damage.sourceEntity());
        assertEquals(List.of(), PredicateBuilders1192.isMagic(DamageSourcePredicate.Builder.damageType(), null).build().tags());

        ItemPredicate sword = ItemPredicate.Builder.item().of(Items.DIAMOND_SWORD).build();
        EntityEquipmentPredicate gear = PredicateBuilders1201.head(EntityEquipmentPredicate.Builder.equipment(), sword).build();
        assertEquals(Optional.of(sword), gear.head());
    }

    @Test
    void constructorsAndBooleansKeepTheirMeaning() {
        EntityFlagsPredicate flags = PredicateBuilders1201.entityFlags(true, null, false, null, true);
        assertEquals(Optional.empty(), flags.isOnGround());
        assertEquals(Optional.of(true), flags.isOnFire());
        assertEquals(Optional.empty(), flags.isCrouching());
        assertEquals(Optional.of(false), flags.isSprinting());
        assertEquals(Optional.of(true), flags.isBaby());

        FluidPredicate water = PredicateBuilders1201.fluidPredicate(null, Fluids.WATER, null);
        assertTrue(water.fluids().orElseThrow().contains(Fluids.WATER.builtInRegistryHolder()));
        assertEquals(Optional.empty(), PredicateBuilders1201.fluidPredicate(null, null, null).fluids());
        LocationPredicate wet = PredicateBuilders1201.setFluid(LocationPredicate.Builder.location(), water).build();
        assertEquals(Optional.of(water), wet.fluid());

        WeatherCheck rain = PredicateBuilders1201.setThundering(PredicateBuilders1201.setRaining(WeatherCheck.weather(), true), null).build();
        assertEquals(Optional.of(true), rain.isRaining());
        assertEquals(Optional.empty(), rain.isThundering());
    }
}
