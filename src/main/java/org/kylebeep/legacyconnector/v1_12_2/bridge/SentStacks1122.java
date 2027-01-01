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
        DataComponentPatch components = unsaid(stack);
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

    private static DataComponentPatch components(NBTTagCompound in, String key) {
        if (!in.hasKey(key)) return null;
        var read = PatchTags.read(in.mcc$modern().get(key));
        return read.isEmpty() ? null : read;
    }

    /** Whether two stacks with the same tag are also the same in what no tag says (two compasses of different lodestones); a recipe does not ask. */
    public static boolean sameUnsaid(ItemStack a, ItemStack b) {
        DataComponentPatch mine = extra(a), other = extra(b);
        return Objects.equals(mine, other) || org.kylebeep.legacyconnector.core.flatten.RecipeCallers.matching() || Objects.equals(unsaid(a), unsaid(b));
    }

    /**
     * The tag of a stack where a mod compares two of them itself (the loader's {@code TagComparisons} puts it there): with what no tag says. It is for
     * comparing only; a stack without such parts answers its own tag.
     */
    public static NBTTagCompound comparedTag(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        DataComponentPatch more = more(stack);
        var encoded = more == null ? null : PatchTags.write(more);
        if (encoded == null) return tag;
        NBTTagCompound out = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
        out.mcc$modern().put(KEY, encoded);
        return out;
    }

    /** {@code hasTagCompound} beside {@link #comparedTag}. */
    public static boolean hasComparedTag(ItemStack stack) {
        return stack.hasTagCompound() || comparedTag(stack) != null;
    }

    /** The parts of a stack without a tag and the object that stands for them; a stack that was asked holds it, so it lasts as long as an order needs it. */
    private record Ordered(DataComponentPatch parts, NBTTagCompound tag) {}

    private static final java.util.Map<DataComponentPatch, java.lang.ref.WeakReference<Ordered>> ORDERED = new java.util.WeakHashMap<>();

    /**
     * The tag of a stack where a mod sorts stacks by which object their tag is ({@code TagComparisons}). Without a tag all stacks of an item are one to it;
     * those with parts no tag says answer one object for the same parts. Not to be written into. The answer never depends on who asks: a sorted list
     * would lose its entries.
     */
    public static NBTTagCompound orderedTag(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null) return tag;
        DataComponentPatch parts = unsaid(stack);
        if (parts == null) return null;
        synchronized (ORDERED) {
            var held = ORDERED.get(parts);
            Ordered one = held == null ? null : held.get();
            if (one == null) {
                // the map's key has to be the instance the entry itself holds
                ORDERED.remove(parts);
                one = new Ordered(parts, new NBTTagCompound());
                ORDERED.put(parts, new java.lang.ref.WeakReference<>(one));
            }
            stack.mcc$ordered = one;
            return one.tag();
        }
    }

    /** {@code hasTagCompound} beside {@link #orderedTag}. */
    public static boolean hasOrderedTag(ItemStack stack) {
        return orderedTag(stack) != null;
    }

    private static DataComponentPatch more(ItemStack stack) {
        DataComponentPatch more = unsaid(stack);
        return more == null || org.kylebeep.legacyconnector.core.flatten.RecipeCallers.matching() ? null : more;
    }

    private static DataComponentPatch extra(ItemStack stack) {
        var backing = stack.mcc$backing();
        return backing != null && !backing.isEmpty() ? Stacks1122.modernOnly(backing) : stack.mcc$modernExtra;
    }

    /** The components no tag of the stack says; one its whole tag says is left out, also when its item does not send that tag. */
    @SuppressWarnings("unchecked")
    private static DataComponentPatch unsaid(ItemStack stack) {
        DataComponentPatch all = extra(stack);
        if (all == null || all.isEmpty()) return null;
        ItemStack old = new ItemStack(stack.getItem(), stack.getCount(), stack.mcc$rawDamage());
        if (stack.getTagCompound() != null) old.setTagCompound((NBTTagCompound) stack.getTagCompound().copy());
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
            stack.mcc$modernExtra = components(more, COMPONENTS);
        }
        if (stack.isEmpty()) stack.setTagCompound(tag);
        else stack.getItem().readNBTShareTag(stack, tag);
        return stack;
    }
}
