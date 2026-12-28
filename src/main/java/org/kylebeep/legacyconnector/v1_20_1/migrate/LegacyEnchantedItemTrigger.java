package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Stands in for 1.20.1's {@code EnchantedItemTrigger} in a jar that extends it or its instance ({@code SubclassStandIns1201}): a mod's replacement of
 * the vanilla trigger (more conditions on the same criterion type). The replacement the mod writes to {@code CriteriaTriggers.ENCHANTED_ITEM} is kept
 * ({@code MiscCompat.keepLegacyEnchantedItemTrigger}): criteria of type {@code minecraft:enchanted_item} read their conditions through it and listen to
 * it, and the vanilla trigger's calls reach it, as the replaced field did in 1.20.1.
 */
public class LegacyEnchantedItemTrigger extends LegacySimpleCriterionTrigger<LegacyEnchantedItemInstance> {
    @Override
    public Identifier getId() {
        return LegacyEnchantedItemInstance.ID;
    }

    @Override
    public LegacyEnchantedItemInstance createInstance(JsonObject json, ContextAwarePredicate player, LegacyDeserializationContext context) {
        ItemPredicate item = json.has("item") ? CritCompat.itemFromJson(json.get("item")) : null;
        return new LegacyEnchantedItemInstance(player, item, RoundCompat.intsFromJson(json.get("levels")));
    }

    public void trigger(ServerPlayer player, ItemStack stack, int levels) {
        trigger(player, instance -> instance.matches(stack, levels));
    }
}
