package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import java.util.Collection;
import java.util.Collections;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Forge 1.20.1's ingredient value matching any of several stacks (an ingredient built from {@code Stream.of(new MultiItemValue(stacks))}, a mod asking
 * {@code value instanceof MultiItemValue}). NeoForge 1.21.1 has no such class, but {@link Ingredient.Value} is still an open interface and
 * {@code new Ingredient(Stream<Value>)} still takes any value: the ingredient tests and lists these stacks exactly as before. Recipe sync sends an
 * ingredient's stacks, so it travels; only the JSON codec (data generation) knows just item and tag values.
 */
public class MultiItemValue implements Ingredient.Value {
    private final Collection<ItemStack> items;

    public MultiItemValue(Collection<ItemStack> items) {
        this.items = Collections.unmodifiableCollection(items);
    }

    @Override
    public Collection<ItemStack> getItems() {
        return items;
    }
}
