package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.advancements.criterion.StatePropertiesPredicate;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1's state property matchers (exact and ranged classes) and LocationPredicate constructor and fields over the 1.21.1 records. */
class LocationAndStateMatchers1201Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void matchersBuildAPredicateThatMatchesAndReadsBack() {
        StatePropertiesPredicate furnace = LegacyPropertyMatcher1201.predicate(List.of(new LegacyPropertyMatcher1201.Exact("facing", "north")));
        assertTrue(furnace.matches(Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.NORTH)));
        assertFalse(furnace.matches(Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.SOUTH)));

        StatePropertiesPredicate crop = LegacyPropertyMatcher1201.predicate(List.of(new LegacyPropertyMatcher1201.Ranged("age", "3", null)));
        assertTrue(crop.matches(Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 5)));
        assertFalse(crop.matches(Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 2)));

        List<LegacyPropertyMatcher1201> back = LegacyPropertyMatcher1201.listOf(crop);
        LegacyPropertyMatcher1201.Ranged ranged = assertInstanceOf(LegacyPropertyMatcher1201.Ranged.class, back.get(0));
        assertEquals("age", ranged.getName());
        assertEquals("3", ranged.minValue);
        assertNull(ranged.maxValue);
        JsonObject json = StatePropertiesPredicate.CODEC.encodeStart(JsonOps.INSTANCE, crop).getOrThrow().getAsJsonObject();
        assertEquals(ranged.toJson(), json.get("age"));
    }

    @Test
    void aMixedListKeepsModernMatchers() {
        StatePropertiesPredicate modern = LegacyPropertyMatcher1201.predicate(List.of(new LegacyPropertyMatcher1201.Exact("lit", "true")));
        StatePropertiesPredicate mixed = LegacyPropertyMatcher1201.predicate(List.of(modern.properties().get(0), new LegacyPropertyMatcher1201.Exact("facing", "east")));
        assertEquals(2, mixed.properties().size());
        assertEquals("lit", LegacyPropertyMatcher1201.listOf(mixed).get(0).getName());
    }

    @Test
    void entitySubPredicateTypesReadThroughTheModernCodecs() {
        LegacyEntitySubPredicate1201.Type slime = LegacyEntitySubPredicate1201.Types.TYPES.get("slime");
        assertTrue(slime != null, "1.20.1 names vanilla types by their plain path");
        JsonObject size = new JsonObject();
        size.addProperty("min", 2);
        JsonObject json = new JsonObject();
        json.add("size", size);
        net.minecraft.advancements.criterion.SlimePredicate read =
                assertInstanceOf(net.minecraft.advancements.criterion.SlimePredicate.class, slime.deserialize(json));
        assertEquals(MinMaxBounds.Ints.atLeast(2), read.size());
    }

    @Test
    void hashStackAndTagFollowsItemAndData() {
        net.minecraft.world.item.ItemStack a = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE);
        net.minecraft.world.item.ItemStack b = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 5);
        assertEquals(RemovedCalls1201.hashStackAndTag(a), RemovedCalls1201.hashStackAndTag(b), "the count is not part of it");
        assertEquals(0, RemovedCalls1201.hashStackAndTag(null));
    }

    @Test
    void locationConstructorFieldsReadBack() {
        ResourceKey<Biome> plains = ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace("plains"));
        LocationPredicate p = PredicateGaps1201.newLocation(MinMaxBounds.Doubles.atLeast(10), MinMaxBounds.Doubles.ANY, MinMaxBounds.Doubles.ANY,
                plains, null, Level.NETHER, Boolean.TRUE, PredicateGaps1201.lightAny(), PredicateGaps1201.blockAny(), PredicateGaps1201.fluidAny());
        assertEquals(MinMaxBounds.Doubles.atLeast(10), PredicateGaps1201.locationX(p));
        assertTrue(PredicateGaps1201.locationY(p).isAny());
        assertEquals(plains, PredicateGaps1201.locationBiome(p));
        assertNull(PredicateGaps1201.locationStructure(p));
        assertEquals(Level.NETHER, PredicateGaps1201.locationDimension(p));
        assertEquals(Boolean.TRUE, PredicateGaps1201.locationSmokey(p));
        // the "any" parts stay absent, as 1.21.1 writes them
        assertTrue(p.light().isEmpty() && p.block().isEmpty() && p.fluid().isEmpty());
        assertTrue(PredicateGaps1201.locationLight(p).composite().isAny());

        LocationPredicate any = PredicateGaps1201.newLocation(null, null, null, null, null, null, null, null, null, null);
        assertTrue(any.position().isEmpty() && any.biomes().isEmpty() && any.dimension().isEmpty());
    }
}
