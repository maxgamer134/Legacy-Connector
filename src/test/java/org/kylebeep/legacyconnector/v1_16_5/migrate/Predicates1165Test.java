package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.criterion.EntityEquipmentPredicate;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16's float bounds, predicate builders and block predicate JSON ({@link Predicates1165}). */
class Predicates1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void floatBounds() {
        MinMaxBounds.Doubles atLeast = Bounds1165.atLeast(2.5F);
        assertTrue(Bounds1165.matches(atLeast, 3F));
        assertFalse(Bounds1165.matches(atLeast, 2F));
        assertTrue(Bounds1165.matches(Bounds1165.between(1F, 2F), 1.5F));
        assertTrue(Bounds1165.matches(Bounds1165.exactly(0.5F), 0.5F));
        assertFalse(Bounds1165.matches(Bounds1165.atMost(1F), 1.5F));
    }

    @Test
    void buildersTakeBuiltPredicatesAndABiomeKey() {
        ItemPredicate helmet = ItemPredicate.Builder.item().of(Items.DIAMOND_HELMET).build();
        EntityEquipmentPredicate equipment = Predicates1165.head(EntityEquipmentPredicate.Builder.equipment(), helmet).build();
        assertEquals(helmet, equipment.head().orElseThrow());
        assertTrue(equipment.chest().isEmpty());
        LocationPredicate location = Predicates1165.setBiome(LocationPredicate.Builder.location(), Biomes.PLAINS).build();
        var biomes = location.biomes().orElseThrow();
        // matched by key (no world runs here, so the set resolves to no live holders)
        assertTrue(biomes.contains(net.minecraft.core.Holder.Reference.createStandAlone(null, Biomes.PLAINS)));
        assertFalse(biomes.contains(net.minecraft.core.Holder.Reference.createStandAlone(null, Biomes.DESERT)));
    }

    @Test
    void blockPredicateJson() {
        var any = Predicates1165.blockFromJson(JsonNull.INSTANCE);
        assertTrue(any.blocks().isEmpty() && any.properties().isEmpty() && any.nbt().isEmpty(), "1.16's any block");
        var empty = Predicates1165.blockFromJson(new JsonObject());
        assertEquals(any, empty);
        assertTrue(Predicates1165.blockToJson(any).isJsonObject());
    }
}
