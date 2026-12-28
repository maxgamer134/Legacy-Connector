package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.EnchantedItemTrigger;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Stands in for 1.20.1's {@code EnchantedItemTrigger.TriggerInstance} in a jar that extends it (1.21.1 made it a final record): the item and levels
 * conditions, {@code matches(stack, levels)} and the JSON form. Only such a jar names it ({@code SubclassStandIns1201}); its trigger is
 * {@link LegacyEnchantedItemTrigger}.
 */
public class LegacyEnchantedItemInstance extends LegacyCriterionInstance {
    static final Identifier ID = Identifier.withDefaultNamespace("enchanted_item");

    public final ItemPredicate item;
    public final MinMaxBounds.Ints levels;

    public LegacyEnchantedItemInstance(ContextAwarePredicate player, ItemPredicate item, MinMaxBounds.Ints levels) {
        super(ID, player);
        this.item = item;
        this.levels = levels == null ? MinMaxBounds.Ints.ANY : levels;
    }

    /** 1.20.1's {@code TriggerInstance.any()}. */
    public static LegacyEnchantedItemInstance any() {
        return new LegacyEnchantedItemInstance(null, null, MinMaxBounds.Ints.ANY);
    }

    /** A 1.21.1 condition as the stand-in (a vanilla criterion tested by a legacy trigger's predicate). */
    public static LegacyEnchantedItemInstance of(EnchantedItemTrigger.TriggerInstance instance) {
        return new LegacyEnchantedItemInstance(instance.player().orElse(null), instance.item().orElse(null), instance.levels());
    }

    public boolean matches(ItemStack stack, int levels) {
        return (item == null || item.test(stack)) && this.levels.matches(levels);
    }

    @Override
    public JsonObject serializeToJson(LegacySerializationContext context) {
        JsonObject json = super.serializeToJson(context);
        if (item != null) {
            var element = CritCompat.itemToJson(item);
            if (element != null) json.add("item", element);
        }
        if (!levels.isAny()) {
            var element = CritCompat.encode(MinMaxBounds.Ints.CODEC, levels);
            if (element != null) json.add("levels", element);
        }
        return json;
    }
}
