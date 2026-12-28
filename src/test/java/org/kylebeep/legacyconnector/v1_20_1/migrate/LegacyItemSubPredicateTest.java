package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A legacy item predicate of a mod-registered type is tested with the predicate the mod's factory makes of its JSON (built once). */
class LegacyItemSubPredicateTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theRegisteredFactoryDecides() {
        AtomicInteger built = new AtomicInteger();
        CritCompat.registerItemPredicate(Identifier.fromNamespaceAndPath("testmod", "gem"), json -> {
            built.incrementAndGet();
            return ItemPredicate.Builder.item().of(json.get("diamond").getAsBoolean() ? Items.DIAMOND : Items.EMERALD).build();
        });
        LegacyItemSubPredicate diamond = new LegacyItemSubPredicate(JsonParser.parseString("{\"type\":\"testmod:gem\",\"diamond\":true}"));
        assertTrue(diamond.matches(new ItemStack(Items.DIAMOND)));
        assertFalse(diamond.matches(new ItemStack(Items.STICK)), "no longer any item");
        assertTrue(new LegacyItemSubPredicate(JsonParser.parseString("{\"type\":\"testmod:gem\",\"diamond\":false}")).matches(new ItemStack(Items.EMERALD)));
        diamond.matches(new ItemStack(Items.DIAMOND));
        assertEquals(2, built.get(), "built once per JSON");
    }

    @Test
    void anUnregisteredTypeMatchesNothing() {
        assertFalse(new LegacyItemSubPredicate(JsonParser.parseString("{\"type\":\"nobody:thing\"}")).matches(new ItemStack(Items.DIAMOND)));
    }

    @Test
    void theJsonRoundTrips() {
        JsonObject json = JsonParser.parseString("{\"type\":\"testmod:gem\",\"materials\":[\"a\",\"b\"]}").getAsJsonObject();
        LegacyItemSubPredicate p = LegacyItemSubPredicate.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        JsonElement back = LegacyItemSubPredicate.CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow();
        assertEquals(json, back);
    }
}
