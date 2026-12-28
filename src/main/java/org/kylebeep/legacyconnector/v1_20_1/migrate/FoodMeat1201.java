package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;

/**
 * The meat flag of a food (1.14 to 1.20.4: {@code Builder.meat()}, {@code isMeat()}), which wolves and the carnivores of many mods ask; 1.20.5 replaced it by
 * the item tag {@code minecraft:meat}.
 *
 * <p>The question is put to the food, not to the item, and the game shares one food object between items whose components are equal (cooked mutton holds
 * cooked salmon's, cooked rabbit bread's), so neither the object nor an equal value tells meat apart. A mod's meat therefore carries the flag in its value: the
 * time it takes to eat is the next float above the usual one, which is the same number of ticks. The items with such a food are added to the tag when the tags
 * are built, so the game's wolves eat them; a vanilla item's food is answered with the flag its tag gives it.</p>
 */
public final class FoodMeat1201 {
    private FoodMeat1201() {}

    /** Builders {@code meat()} was called on (by identity). */
    private static final Map<Object, Boolean> BUILDERS = new MapMaker().weakKeys().makeMap();
    /** The copies {@link #ofItem} answers, by the value they copy, and what each copy stands for (by identity). */
    private static final Map<FoodProperties, FoodProperties> MEAT_COPIES = new ConcurrentHashMap<>();
    private static final Map<FoodProperties, FoodProperties> PLAIN_COPIES = new ConcurrentHashMap<>();
    private static final Map<FoodProperties, FoodProperties> ORIGINALS = new MapMaker().weakKeys().makeMap();

    /** {@code builder.meat()}. */
    public static FoodProperties.Builder meat(FoodProperties.Builder builder) {
        BUILDERS.put(builder, Boolean.TRUE);
        return builder;
    }

    /** {@code builder.build()}. */
    public static FoodProperties build(FoodProperties.Builder builder) {
        FoodProperties food = builder.build();
        return BUILDERS.containsKey(builder) ? mark(food) : food;
    }

    /** The food with the flag (itself when it has it). */
    public static FoodProperties mark(FoodProperties food) {
        return marked(food) ? food : withSeconds(food, Math.nextUp(food.eatSeconds()));
    }

    static FoodProperties unmark(FoodProperties food) {
        return marked(food) ? withSeconds(food, Math.nextDown(food.eatSeconds())) : food;
    }

    /** Whether the value carries the flag. */
    static boolean marked(FoodProperties food) {
        return food.eatSeconds() == Math.nextUp(0.8F) || food.eatSeconds() == Math.nextUp(1.6F);
    }

    private static FoodProperties withSeconds(FoodProperties f, float seconds) {
        return new FoodProperties(f.nutrition(), f.saturation(), f.canAlwaysEat(), seconds, f.usingConvertsTo(), f.effects());
    }

    /** {@code food.isMeat()}. */
    public static boolean isMeat(FoodProperties food) {
        FoodProperties now = LegacyFoodFields.current(food);
        return marked(now) || vanillaMeat(now);
    }

    /** {@code food.isMeat = meat}, by a mod that opened the field. */
    public static void setMeat(FoodProperties food, boolean meat) {
        LegacyFoodFields.setMeat(food, meat);
    }

    private static boolean vanillaMeat(FoodProperties f) {
        return f == Foods.BEEF || f == Foods.CHICKEN || f == Foods.COOKED_BEEF || f == Foods.COOKED_CHICKEN || f == Foods.COOKED_MUTTON || f == Foods.COOKED_PORKCHOP
                || f == Foods.COOKED_RABBIT || f == Foods.MUTTON || f == Foods.PORKCHOP || f == Foods.RABBIT || f == Foods.ROTTEN_FLESH;
    }

    /** {@code item.getFoodProperties()}: the item's default food, which says of itself whether this item is meat. */
    public static FoodProperties ofItem(Item item) {
        FoodProperties food = item.components().get(DataComponents.FOOD);
        if (food == null || marked(food)) return food;
        boolean known = vanillaMeat(food);
        if (known == meatItem(item)) return food;
        return known ? copy(PLAIN_COPIES, food, withSeconds(food, food.eatSeconds())) : copy(MEAT_COPIES, food, mark(food));
    }

    /** {@code stack.getFoodProperties(entity)}: as {@link #ofItem} when the stack has its item's default food; a food of its own is answered as it is. */
    public static FoodProperties ofStack(ItemStack stack, LivingEntity entity) {
        return ofDefault(stack.getItem(), stack.getFoodProperties(entity));
    }

    /** {@code item.getFoodProperties(stack, entity)}. */
    public static FoodProperties ofStack(Item item, ItemStack stack, LivingEntity entity) {
        return ofDefault(item, item.getFoodProperties(stack, entity));
    }

    private static FoodProperties ofDefault(Item item, FoodProperties food) {
        return food != null && food == item.components().get(DataComponents.FOOD) ? ofItem(item) : food;
    }

    private static FoodProperties copy(Map<FoodProperties, FoodProperties> copies, FoodProperties food, FoodProperties made) {
        FoodProperties copy = copies.computeIfAbsent(food, f -> made);
        ORIGINALS.putIfAbsent(copy, food);
        return copy;
    }

    /** The food object the items hold for a food {@link #ofItem} answered. */
    static FoodProperties original(FoodProperties food) {
        return ORIGINALS.getOrDefault(food, food);
    }

    private static boolean meatItem(Item item) {
        // the tag is empty until a world's data is loaded
        return item == Items.COOKED_MUTTON || item == Items.COOKED_RABBIT || item == Items.BEEF || item == Items.CHICKEN || item == Items.COOKED_BEEF
                || item == Items.COOKED_CHICKEN || item == Items.COOKED_PORKCHOP || item == Items.MUTTON || item == Items.PORKCHOP || item == Items.RABBIT
                || item == Items.ROTTEN_FLESH || item.builtInRegistryHolder().is(ItemTags.MEAT);
    }

    /** Adds the items whose food carries the flag to {@code minecraft:meat}, before the item tags are built. */
    public static void addToTag(Map<Identifier, List<TagLoader.EntryWithSource>> tags) {
        addItems(tags, ItemTags.MEAT, item -> {
            FoodProperties food = item.components().get(DataComponents.FOOD);
            return food != null && marked(food);
        });
    }

    /** Adds the items a test picks to an item tag that is about to be built. */
    static void addItems(Map<Identifier, List<TagLoader.EntryWithSource>> tags, net.minecraft.tags.TagKey<Item> tag, java.util.function.Predicate<Item> test) {
        List<TagLoader.EntryWithSource> found = TagBuilder1182.newList();
        for (Item item : BuiltInRegistries.ITEM) {
            if (test.test(item)) found.add(new TagLoader.EntryWithSource(TagEntry.element(BuiltInRegistries.ITEM.getKey(item)), "legacyconnector"));
        }
        if (!found.isEmpty()) tags.merge(tag.location(), found, (there, more) -> {
            List<TagLoader.EntryWithSource> all = TagBuilder1182.newList(); // 1.18.2 mods cast the map's lists to their tag builder
            all.addAll(there);
            all.addAll(more);
            return all;
        });
    }
}
