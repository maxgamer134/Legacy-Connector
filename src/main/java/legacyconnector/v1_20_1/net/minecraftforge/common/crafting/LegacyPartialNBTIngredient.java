package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;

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

    /** The items (Forge's {@code items} field, read by mods' accessors through {@code Round6Compat.partialIngredientItems}). */
    public final Set<Item> legacyconnector$items() {
        return items;
    }

    /** The tag a stack must contain (Forge's {@code nbt} field; null: any). */
    public final CompoundTag legacyconnector$nbt() {
        return nbt;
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
        return nbt == null || ItemStackNbt.compareNbt(nbt, ItemStackNbt.getTag(input), true);
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    /**
     * Forge's own serializer of this ingredient, registered as Forge registered it ({@code forge:partial_nbt}): the items and the tag, in JSON and on the
     * network. Subclasses that do not name their own used the plain vanilla serializer here, which is no registered ingredient type (the recipe sync
     * failed on them) and lost the tag.
     */
    public static final IIngredientSerializer<LegacyPartialNBTIngredient> SERIALIZER = new IIngredientSerializer<>() {
        @Override
        public LegacyPartialNBTIngredient parse(net.minecraft.network.FriendlyByteBuf buffer) {
            int n = buffer.readVarInt();
            java.util.Set<Item> items = new java.util.LinkedHashSet<>();
            for (int i = 0; i < n; i++) items.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(buffer.readVarInt()));
            net.minecraft.nbt.Tag tag = buffer.readNbt(org.kylebeep.legacyconnector.core.network.PeerNbt.accounterFor(buffer));
            return new Plain(items, tag instanceof CompoundTag c ? c : null);
        }

        @Override
        public LegacyPartialNBTIngredient parse(com.google.gson.JsonObject json) {
            java.util.Set<Item> items = new java.util.LinkedHashSet<>();
            if (json.has("item")) items.add(itemOf(json.get("item").getAsString()));
            if (json.has("items")) for (var e : json.getAsJsonArray("items")) items.add(itemOf(e.getAsString()));
            return new Plain(items, json.has("nbt") ? CraftingHelper.getNBT(json.get("nbt")) : null);
        }

        @Override
        public void write(net.minecraft.network.FriendlyByteBuf buffer, LegacyPartialNBTIngredient ingredient) {
            buffer.writeVarInt(ingredient.items.size());
            for (Item item : ingredient.items) buffer.writeVarInt(net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(item));
            buffer.writeNbt(ingredient.nbt);
        }
    };

    private static Item itemOf(String id) {
        var key = net.minecraft.resources.Identifier.tryParse(id);
        Item item = key == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        if (item == null) throw new com.google.gson.JsonSyntaxException("Unknown item '" + id + "'");
        return item;
    }

    static {
        CraftingHelper.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("forge", "partial_nbt"), SERIALIZER);
    }

    @Override
    public IIngredientSerializer<? extends Ingredient> getSerializer() {
        return SERIALIZER;
    }

    /** Forge's JSON form: type, the items and the tag. */
    @Override
    public com.google.gson.JsonElement toJson() {
        com.google.gson.JsonObject json = new com.google.gson.JsonObject();
        json.addProperty("type", "forge:partial_nbt");
        com.google.gson.JsonArray array = new com.google.gson.JsonArray();
        for (Item item : items) array.add(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)));
        json.add("items", array);
        if (nbt != null) json.addProperty("nbt", nbt.toString());
        return json;
    }

    /** The ingredient the serializer reads back. */
    static final class Plain extends LegacyPartialNBTIngredient {
        Plain(Set<Item> items, CompoundTag nbt) {
            super(items, nbt);
        }
    }
}
