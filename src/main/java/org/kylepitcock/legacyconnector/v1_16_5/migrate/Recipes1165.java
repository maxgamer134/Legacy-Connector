package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import org.kylepitcock.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylepitcock.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * 1.16/1.17 recipe, predicate and data generator members that later versions reshaped (forward stages A1 and A2): ingredient tag values and tag
 * appenders took a {@code Tag}, item predicates one item, and recipe builders had no recipe category (1.19.3 added it; MISC stands in).
 */
public final class Recipes1165 {
    private Recipes1165() {}

    /** The category 1.19.3's recipe builders ask for; a 1.16 builder had none. */
    public static RecipeCategory misc() {
        return RecipeCategory.MISC;
    }

    /** {@code new Ingredient.TagValue(tag)}: the record of the tag's key since 1.18 (a tag needs a name to have one). */
    public static Ingredient.TagValue tagValue(Tag1171<Item> tag) {
        return new Ingredient.TagValue(itemKey(tag));
    }

    /** {@code tagValue.tag}: the 1.17 tag over the record's key. */
    public static Tag1171<Item> tagValueTag(Ingredient.TagValue value) {
        return new NamedTag1171<>(value.tag());
    }

    /** {@code builder.of(item)}: 1.17's predicate builder took one item; 1.21.1's takes several. */
    public static ItemPredicate.Builder predicateOf(ItemPredicate.Builder builder, ItemLike item) {
        return builder.of(item);
    }

    /**
     * {@code ItemDurabilityTrigger.TriggerInstance.changedDurability(player, item, durability)}: 1.20.2's factory takes optionals (absent for null, which
     * the old factory read as "any") and answers the criterion; the mod gets its condition.
     */
    public static net.minecraft.advancements.critereon.ItemDurabilityTrigger.TriggerInstance changedDurability(
            net.minecraft.advancements.critereon.ContextAwarePredicate player, ItemPredicate item, net.minecraft.advancements.critereon.MinMaxBounds.Ints durability) {
        return net.minecraft.advancements.critereon.ItemDurabilityTrigger.TriggerInstance.changedDurability(
                java.util.Optional.ofNullable(player), java.util.Optional.ofNullable(item), durability).triggerInstance();
    }

    /** {@code builder.define(key, tag)}: the ingredient of the tag. */
    public static ShapedRecipeBuilder define(ShapedRecipeBuilder builder, Character key, Tag1171<Item> tag) {
        if (tag instanceof NamedTag1171<Item> n) return builder.define(key, n.key());
        if (tag instanceof Tag1171.Named<Item> n) return builder.define(key, TagKey.create(Registries.ITEM, n.getName()));
        return builder.define(key, Ingredient.of(tag.getValues().stream().map(net.minecraft.world.item.ItemStack::new)));
    }

    /**
     * {@code appender.add(values...)}: 1.19.3's appender adds registry keys; the value's name is looked up in the built-in registry that holds it (a
     * data generator runs after registration).
     */
    @SuppressWarnings("unchecked")
    public static TagsProvider.TagAppender<Object> add(TagsProvider.TagAppender<Object> appender, Object[] values) {
        for (Object value : values) appender.add(TagEntry.element(nameOf(value)));
        return appender;
    }

    /** {@code appender.addTag(tag)}: an entry naming the tag. */
    public static TagsProvider.TagAppender<Object> addTag(TagsProvider.TagAppender<Object> appender, Tag1171.Named<?> tag) {
        return appender.add(TagEntry.tag(tag.getName()));
    }

    /** {@code appender.addTags(tags...)}. */
    public static TagsProvider.TagAppender<Object> addTags(TagsProvider.TagAppender<Object> appender, Tag1171.Named<?>[] tags) {
        for (Tag1171.Named<?> tag : tags) appender.add(TagEntry.tag(tag.getName()));
        return appender;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ResourceLocation nameOf(Object value) {
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            ResourceLocation name = ((Registry) registry).getKey(value);
            // a defaulted registry answers its default name for a value it does not hold: only a value it really holds counts
            if (name != null && ((Registry) registry).containsKey(name) && ((Registry) registry).get(name) == value) return name;
        }
        throw new IllegalArgumentException("not a registered value: " + value);
    }

    private static TagKey<Item> itemKey(Tag1171<Item> tag) {
        if (tag instanceof NamedTag1171<Item> n) return n.key();
        if (tag instanceof Tag1171.Named<Item> n) return TagKey.create(Registries.ITEM, n.getName());
        throw new IllegalArgumentException("A 1.17 item tag without a name has no 1.18 tag key: " + tag);
    }

    // ---- round 4 (wide rows): the furnace member 1.17+ made private (also read by mods' mixin accessors)

    /**
     * {@code furnace.canBurn(recipe)} (1.16; 1.21.1's is a private static method of other parameters): whether the input slot is filled and the recipe's
     * result fits in the output slot, by 1.16's own rule.
     */
    public static boolean canBurn(net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace, net.minecraft.world.item.crafting.Recipe<?> recipe) {
        if (recipe == null || furnace.getItem(0).isEmpty()) return false;
        net.minecraft.world.level.Level level = furnace.getLevel();
        net.minecraft.world.item.ItemStack result = recipe.getResultItem(level != null ? level.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY);
        if (result.isEmpty()) return false;
        net.minecraft.world.item.ItemStack out = furnace.getItem(2);
        if (out.isEmpty()) return true;
        if (!net.minecraft.world.item.ItemStack.isSameItemSameComponents(out, result)) return false;
        int total = out.getCount() + result.getCount();
        if (total <= furnace.getMaxStackSize() && total <= out.getMaxStackSize()) return true;
        return total <= result.getMaxStackSize();
    }
}
