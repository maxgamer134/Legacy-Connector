package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import java.util.stream.Stream;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * The parent a mod class written against Forge 1.20.1's {@code StrictNBTIngredient} gets (the loader's {@code StrictIngredientSubclass1201} moves it here).
 * 1.21.1 has no such class: {@code StrictNBTIngredient.of(stack)} calls go to the native data-component ingredient, but a subclass needs a parent with the
 * 1.20.1 constructor and behaviour: one stack, matched with its item and all of its data (the 1.20.1 NBT), never simple. It is a custom ingredient through
 * {@link AbstractIngredient}, so the subclass's own {@code test}, {@code getItems} and serializer keep working.
 */
public abstract class LegacyStrictNBTIngredient extends AbstractIngredient {
    /** The stack of 1.20.1's {@code StrictNBTIngredient.stack} (read by mods through an accessor: {@code Round6Compat.strictIngredientStack}). */
    public final ItemStack stack;

    protected LegacyStrictNBTIngredient(ItemStack stack) {
        super(Stream.of(new Ingredient.ItemValue(stack)));
        this.stack = stack;
    }

    @Override
    public boolean test(ItemStack input) {
        return input != null && ItemStack.isSameItemSameComponents(stack, input);
    }

    @Override
    public ItemStack[] getItems() {
        return new ItemStack[] {stack};
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    /** 1.20.1's own serializer wrote the stack as a plain ingredient here (its rows map to the vanilla one); subclasses give their own. */
    @Override
    public IIngredientSerializer<? extends Ingredient> getSerializer() {
        return VanillaIngredientSerializer.INSTANCE;
    }
}
