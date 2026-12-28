package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The meat flag travels in the food's value and changes nothing else about it. */
class FoodMeat1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theGamesItemsAnswerWhatTheyDidBefore() {
        for (Item item : List.of(Items.BEEF, Items.COOKED_MUTTON, Items.COOKED_RABBIT, Items.ROTTEN_FLESH, Items.CHICKEN)) {
            assertTrue(FoodMeat1201.isMeat(MiscCompat.getFoodProperties(item)), item.toString());
        }
        for (Item item : List.of(Items.BREAD, Items.COOKED_COD, Items.COOKED_SALMON, Items.APPLE, Items.MUSHROOM_STEW)) {
            assertFalse(FoodMeat1201.isMeat(MiscCompat.getFoodProperties(item)), item.toString());
        }
        assertTrue(FoodMeat1201.isMeat(Foods.COOKED_RABBIT));
        assertNull(MiscCompat.getFoodProperties(Items.STONE));
        Map<net.minecraft.resources.Identifier, List<net.minecraft.tags.TagLoader.EntryWithSource>> tags = new java.util.HashMap<>();
        FoodMeat1201.addToTag(tags);
        assertTrue(tags.isEmpty()); // the game's own meat is in the tag already
    }

    @Test
    void aStackAnswersAsItsItem() {
        for (Item item : List.of(Items.COOKED_MUTTON, Items.COOKED_RABBIT, Items.BEEF)) {
            assertTrue(FoodMeat1201.isMeat(FoodMeat1201.ofStack(item.getDefaultInstance(), null)), item.toString());
            assertTrue(FoodMeat1201.isMeat(FoodMeat1201.ofStack(item, item.getDefaultInstance(), null)), item.toString());
        }
        for (Item item : List.of(Items.BREAD, Items.COOKED_COD, Items.COOKED_SALMON)) {
            assertFalse(FoodMeat1201.isMeat(FoodMeat1201.ofStack(item.getDefaultInstance(), null)), item.toString());
        }
        assertNull(FoodMeat1201.ofStack(Items.STONE.getDefaultInstance(), null));
        var own = Items.STONE.getDefaultInstance();
        FoodProperties meat = FoodMeat1201.build(FoodMeat1201.meat(food()));
        own.set(net.minecraft.core.component.DataComponents.FOOD, meat);
        org.junit.jupiter.api.Assertions.assertSame(meat, FoodMeat1201.ofStack(own, null));
    }

    private static FoodProperties.Builder food() {
        return new FoodProperties.Builder().nutrition(6).saturationModifier(0.8F);
    }

    @Test
    void aBuiltMeatIsMeatAndEatenAsFast() {
        FoodProperties plain = FoodMeat1201.build(food()), meat = FoodMeat1201.build(FoodMeat1201.meat(food()));
        assertFalse(FoodMeat1201.marked(plain));
        assertTrue(FoodMeat1201.marked(meat));
        assertNotEquals(plain, meat); // items with equal components share one food object
        assertEquals(plain.eatDurationTicks(), meat.eatDurationTicks());
        assertFalse(MiscCompat.isFastFood(meat));
        assertEquals(plain, FoodMeat1201.unmark(meat));
        FoodProperties fast = FoodMeat1201.build(FoodMeat1201.meat(food().fast()));
        assertTrue(FoodMeat1201.marked(fast) && MiscCompat.isFastFood(fast));
        assertEquals(16, fast.eatDurationTicks());
    }

    /** {@code getSaturationModifier()}: the number the food was built with, not the amount 1.21.1 keeps. */
    @Test
    void theSaturationModifierIsReadBack() {
        assertEquals(0.8F, LegacyFoodFields.saturationModifier(FoodMeat1201.build(food())), 1.0E-6F);
        assertEquals(0.0F, LegacyFoodFields.saturationModifier(new FoodProperties.Builder().nutrition(0).saturationModifier(0.5F).build()));
    }

    @Test
    void theOldConstructorKeepsTheFlag() {
        assertTrue(FoodMeat1201.marked(RecordFactories1201.food(3, 0.3F, true, false, false, List.of())));
        assertFalse(FoodMeat1201.marked(RecordFactories1201.food(3, 0.3F, false, false, false, List.of())));
    }

    /** 1.18.2 mods cast the loader's lists to their tag builder: the list with the added meat must still be one. */
    @Test
    void theTagKeepsTheListKindOfTheLoader() throws Exception {
        FoodProperties before = Items.APPLE.components().get(net.minecraft.core.component.DataComponents.FOOD);
        var components = Item.class.getDeclaredField("components");
        components.setAccessible(true);
        Object old = components.get(Items.APPLE);
        components.set(Items.APPLE, net.minecraft.core.component.DataComponentMap.builder().addAll(Items.APPLE.components())
                .set(net.minecraft.core.component.DataComponents.FOOD, FoodMeat1201.mark(before)).build());
        try {
            var meat = net.minecraft.tags.ItemTags.MEAT.location();
            Map<net.minecraft.resources.Identifier, List<net.minecraft.tags.TagLoader.EntryWithSource>> tags = new java.util.HashMap<>();
            FoodMeat1201.addToTag(tags);
            assertEquals(org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182.newList().getClass(), tags.get(meat).getClass());
            assertEquals(1, tags.get(meat).size());
            FoodMeat1201.addToTag(tags); // a list is there
            assertEquals(org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182.newList().getClass(), tags.get(meat).getClass());
            assertEquals(2, tags.get(meat).size());
        } finally {
            components.set(Items.APPLE, old);
        }
    }
}
