package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.ItemStackNbt;

/**
 * The parent a mod class written against Forge 1.20.1's {@code PartialNBTIngredient} gets (the loader's {@code StrictIngredientSubclass1201} moves it
 * here). 1.21.1 has no such class; a subclass needs a parent with the 1.20.1 constructor and behaviour: any of the items, whose 1.20.1 NBT contains
 * the given tag (the partial match of {@code NbtPredicate}), never simple. A custom ingredient through {@link AbstractIngredient}, so the subclass's own
 * {@code test}, {@code getItems} and serializer keep working.
 */
public abstract class LegacyPartialNBTIngredient extends AbstractIngredient {
    private final Set<Item> items;
    private final CompoundTag nbt;

    protected LegacyPartialNBTIngredient(Set<Item> items, CompoundTag nbt) {
        super(items.stream().map(item -> new Ingredient.ItemValue(stackWith(item, nbt))));
        if (items.isEmpty()) throw new IllegalArgumentException("Cannot create a PartialNBTIngredient with no items");
        this.items = Set.copyOf(items);
        this.nbt = nbt;
    }

    /** The display stack of 1.20.1: the item with a copy of the tag as its NBT. */
    private static ItemStack stackWith(Item item, CompoundTag nbt) {
        ItemStack stack = new ItemStack(item);
        if (nbt != null) ItemStackNbt.setTag(stack, nbt.copy());
        return stack;
    }

    @Override
    public boolean test(ItemStack input) {
        if (input == null || !items.contains(input.getItem())) return false;
        return nbt == null || NbtUtils.compareNbt(nbt, ItemStackNbt.getTag(input), true);
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    /** 1.20.1's own serializer wrote items and tag; its rows map to the vanilla one here, subclasses give their own. */
    @Override
    public IIngredientSerializer<? extends Ingredient> getSerializer() {
        return VanillaIngredientSerializer.INSTANCE;
    }
}
