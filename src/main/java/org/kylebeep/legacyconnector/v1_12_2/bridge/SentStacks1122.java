package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Objects;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import org.kylebeep.legacyconnector.core.data.PatchTags;

/**
 * What a stack in a mod's own message ({@code PacketBuffer.writeItemStack}, {@code ByteBufUtils.writeItemStack}) says beside 1.12.2's number, count, metadata
 * and tag. Those keep their place and form, so a mod that reads them itself finds what it expects; what they do not lead back to (an item whose number a short
 * does not hold, a deepslate ore, components 1.12.2 had no tag for) goes into one more key of the sent tag, which the reader takes out again.
 */
public final class SentStacks1122 {
    static final String KEY = "mcc:stack";
    private static final String NO_TAG = "none", COMPONENTS = "components", DEEPSLATE = "mcc$deepslate";

    private SentStacks1122() {}

    private static boolean leadsBack(Item item, int id) {
        return id == (short) id && id >= 0 && Item.getItemById(id) == item;
    }

    /** The number to send: 0 for one a short does not hold, as a negative one says "no stack". */
    public static int number(ItemStack stack) {
        int id = Item.getIdFromItem(stack.getItem());
        return id == (short) id && id >= 0 || stack.getItem().getRegistryName() == null ? id : 0;
    }

    /** The tag to send: the one the item gives for it, with {@link #KEY} where that is not enough. */
    public static NBTTagCompound tag(ItemStack stack) {
        Item item = stack.getItem();
        NBTTagCompound tag = ShareTags1122.sentTag(item, stack), more = new NBTTagCompound();
        if (item.getRegistryName() != null && !leadsBack(item, Item.getIdFromItem(item))) {
            more.setString("id", item.getRegistryName().toString());
            SavedItems1122.write(more, item);
        }
        if (stack.mcc$deepslate) more.setBoolean(DEEPSLATE, true);
        // in the tag already, unless the item sends another one or a mod gave the stack a tag without them
        DataComponentPatch components = Stacks1122.hasParts(tag) ? null : unsaid(stack);
        if (components != null) {
            var encoded = PatchTags.write(components);
            if (encoded != null) more.mcc$modern().put(COMPONENTS, encoded);
        }
        if (more.isEmpty()) return tag;
        if (tag == null) more.setBoolean(NO_TAG, true);
        NBTTagCompound out = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
        out.setTag(KEY, more);
        return out;
    }

    /**
     * Whether two stacks with the same tag are also the same in what no tag of the old game says (two compasses of different lodestones). A recipe's input
     * that has nothing of the kind is good for a stack that has.
     */
    public static boolean sameUnsaid(ItemStack a, ItemStack b) {
        if (Objects.equals(parts(a), parts(b))) return true;
        DataComponentPatch mine = unsaid(a), other = unsaid(b);
        return Objects.equals(mine, other) || (mine == null || other == null) && org.kylebeep.legacyconnector.core.flatten.RecipeCallers.matching();
    }

    /** {@link #sameUnsaid} for a recipe's input and what is given to it. */
    public static boolean fits(ItemStack wanted, ItemStack given) {
        DataComponentPatch asked = unsaid(wanted);
        return asked == null || asked.equals(unsaid(given));
    }

    /**
     * The tag of a stack where a mod compares two of them itself, or makes a key of it (the loader's {@code TagComparisons} puts it there): with the modern
     * parts, also of a stack a mod gave a tag without them, and without them while a recipe is looked for. Not to be written into.
     */
    public static NBTTagCompound comparedTag(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (Stacks1122.hasParts(tag)) return org.kylebeep.legacyconnector.core.flatten.RecipeCallers.matching() ? Stacks1122.withoutParts(tag) : tag;
        DataComponentPatch more = unsaid(stack);
        if (more == null || org.kylebeep.legacyconnector.core.flatten.RecipeCallers.matching()) return tag;
        return PatchTags.write(more) instanceof net.minecraft.nbt.CompoundTag encoded ? Stacks1122.withParts(tag, encoded) : tag;
    }

    /** {@code hasTagCompound} beside {@link #comparedTag}. */
    public static boolean hasComparedTag(ItemStack stack) {
        return !stack.isEmpty() && comparedTag(stack) != null;
    }

    /** All modern parts known of a stack, also those its old keys show; null for none. */
    private static DataComponentPatch parts(ItemStack stack) {
        DataComponentPatch beside = extra(stack);
        if (beside != null || !Stacks1122.hasParts(stack.getTagCompound())) return beside;
        return Stacks1122.readExtra(stack.getTagCompound());
    }

    private static DataComponentPatch extra(ItemStack stack) {
        var backing = stack.mcc$backing();
        return backing != null && !backing.isEmpty() ? Stacks1122.modernOnly(backing) : stack.mcc$modernExtra;
    }

    /** The components no key of the old game says, whether the stack's tag carries them or not; one its whole tag says is left out, also when its item does not send that tag. */
    @SuppressWarnings("unchecked")
    private static DataComponentPatch unsaid(ItemStack stack) {
        DataComponentPatch all = parts(stack);
        if (all == null || all.isEmpty()) return null;
        ItemStack old = new ItemStack(stack.getItem(), stack.getCount(), stack.mcc$rawDamage());
        NBTTagCompound own = Stacks1122.withoutParts(stack.getTagCompound());
        if (own != null) old.setTagCompound((NBTTagCompound) own.copy());
        var said = Stacks1122.toModern(old);
        var out = DataComponentPatch.builder();
        boolean any = false;
        for (var e : all.entrySet()) {
            if (e.getValue().isEmpty() || e.getKey().isTransient() || Objects.equals(said.get(e.getKey()), e.getValue().get())) continue;
            out.set((DataComponentType<Object>) e.getKey(), (Object) e.getValue().get());
            any = true;
        }
        return any ? out.build() : null;
    }

    /** The stack of what was sent; the item reads its share tag itself. */
    public static ItemStack read(int id, int count, int meta, NBTTagCompound tag) {
        NBTTagCompound more = tag != null && tag.hasKey(KEY, 10) ? tag.getCompoundTag(KEY) : null;
        Item item = more != null && more.hasKey("id", 8) ? SavedItems1122.read(more, Item.getByNameOrId(more.getString("id"))) : null;
        ItemStack stack = new ItemStack(item != null ? item : Item.getItemById(id), count, meta);
        if (more != null) {
            tag.removeTag(KEY);
            if (more.getBoolean(NO_TAG)) tag = null;
            stack.mcc$deepslate = more.getBoolean(DEEPSLATE);
        }
        if (stack.isEmpty()) stack.setTagCompound(tag);
        else stack.getItem().readNBTShareTag(stack, tag);
        if (more != null) stack.mcc$takeParts(more.mcc$modern().get(COMPONENTS));
        return stack;
    }
}
