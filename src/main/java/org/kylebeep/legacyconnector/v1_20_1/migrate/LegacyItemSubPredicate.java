package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;

/**
 * An item predicate of a type a mod registered with Forge's {@code ItemPredicate.register(id, factory)} (1.16 to 1.20.1): its JSON named the type in
 * {@code "type"} and the mod's factory read the rest. 1.21.1's item predicate codec has no such dispatch and ignored the keys, so the predicate matched
 * every item (an advancement granted for any item). The loader keeps the legacy JSON as this sub-predicate ({@code predicates."legacyconnector:
 * legacy_item_predicate"}, DataConverter1201), and it is tested with the predicate the registered factory makes of that JSON ({@link CritCompat}); a type
 * nobody registered matches nothing, as 1.16 rejected it.
 */
public record LegacyItemSubPredicate(JsonElement json) implements ItemSubPredicate {
    /** The registry name of the type, under the layer's namespace. */
    public static final String NAME = "legacy_item_predicate";
    public static final Codec<LegacyItemSubPredicate> CODEC = ExtraCodecs.JSON.xmap(LegacyItemSubPredicate::new, LegacyItemSubPredicate::json);
    public static final ItemSubPredicate.Type<LegacyItemSubPredicate> TYPE = new ItemSubPredicate.Type<>(CODEC);

    @Override
    public boolean matches(ItemStack stack) {
        net.minecraft.advancements.criterion.ItemPredicate predicate = CritCompat.registeredItemPredicate(json);
        return predicate != null && predicate.test(stack);
    }
}
