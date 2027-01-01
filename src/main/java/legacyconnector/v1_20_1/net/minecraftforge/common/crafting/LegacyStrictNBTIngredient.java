package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import java.util.stream.Stream;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * The parent a mod class written against Forge 1.20.1's {@code StrictNBTIngredient} gets (the loader's {@code StrictIngredientSubclass1201} moves it here).
 * 1.21.1 has no such class: {@code StrictNBTIngredient.of(stack)} calls go to {@code StrictNbtIngredient1201}, but a subclass needs a parent with the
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
        return org.kylebeep.legacyconnector.v1_20_1.migrate.StrictNbtIngredient1201.matches(stack, input);
    }

    @Override
    public ItemStack[] getItems() {
        return new ItemStack[] {stack};
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    /**
     * Forge's own serializer of this ingredient, registered as Forge registered it ({@code forge:nbt}): the whole stack, item and data, in JSON and on
     * the network. Subclasses that do not name their own (Placebo's NBTIngredient, Apotheosis' potion ingredients) used the plain vanilla serializer
     * here, which is no registered ingredient type: the recipe sync failed on them, and the stack's data was lost.
     */
    public static final IIngredientSerializer<LegacyStrictNBTIngredient> SERIALIZER = new IIngredientSerializer<>() {
        @Override
        public LegacyStrictNBTIngredient parse(net.minecraft.network.FriendlyByteBuf buffer) {
            return new Plain(ItemStack.STREAM_CODEC.decode(new net.minecraft.network.RegistryFriendlyByteBuf(buffer,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries())));
        }

        @Override
        public LegacyStrictNBTIngredient parse(com.google.gson.JsonObject json) {
            return new Plain(CraftingHelper.getItemStack(json, true));
        }

        @Override
        public void write(net.minecraft.network.FriendlyByteBuf buffer, LegacyStrictNBTIngredient ingredient) {
            ItemStack.STREAM_CODEC.encode(new net.minecraft.network.RegistryFriendlyByteBuf(buffer,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries()), ingredient.stack);
        }
    };

    static {
        CraftingHelper.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("forge", "nbt"), SERIALIZER);
    }

    @Override
    public IIngredientSerializer<? extends Ingredient> getSerializer() {
        return SERIALIZER;
    }

    /** Forge's JSON form: type, item, count and the stack's NBT. */
    @Override
    public com.google.gson.JsonElement toJson() {
        com.google.gson.JsonObject json = new com.google.gson.JsonObject();
        json.addProperty("type", "forge:nbt");
        json.addProperty("item", String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem())));
        json.addProperty("count", stack.getCount());
        var tag = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.getTag(stack);
        if (tag != null) json.addProperty("nbt", tag.toString());
        return json;
    }

    /** The ingredient the serializer reads back. */
    static final class Plain extends LegacyStrictNBTIngredient {
        Plain(ItemStack stack) {
            super(stack);
        }
    }
}
