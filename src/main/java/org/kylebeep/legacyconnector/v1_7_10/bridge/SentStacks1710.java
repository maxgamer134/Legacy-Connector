package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/**
 * What a stack in a mod's own message ({@code PacketBuffer.writeItemStackToBuffer}, {@code ByteBufUtils.writeItemStack}) says beside 1.7.10's number, count,
 * damage and tag. Those keep their place and form, so a mod that reads them itself finds what it expects; what they do not lead back to (an item without a
 * number a short holds, a modern item old mods see as another one, components of an item that keeps its tag to itself) goes into one more key of the sent tag,
 * which the reader takes out again.
 */
public final class SentStacks1710 {
    static final String KEY = "mcc:stack";
    private static final String NO_TAG = "none", COMPONENTS = "components", COUNT = "count";

    private SentStacks1710() {}

    /** The number to send: 0 for one a short does not hold, as a negative one says "no stack". */
    public static int number(ItemStack stack) {
        int id = Item.getIdFromItem(stack.getItem());
        return id == (short) id && id >= 0 || stack.getItem() == null ? id : 0;
    }

    /** The tag to send: the stack's (or none, when its item keeps it), with {@link #KEY} where that is not enough. */
    public static NBTTagCompound tag(ItemStack stack) {
        NBTTagCompound tag = ShareTags1710.sentTag(stack);
        if (stack.getItem() == null) return tag;
        NBTTagCompound more = null;
        if (!leadsBack(stack)) {
            more = new NBTTagCompound();
            ItemBridge.writeLegacyNBT(stack, more);
            more.removeTag("tag");
        }
        if (tag == null && stack.getTagCompound() != null) {
            var kept = ComponentCarrier.extra(stack.mcc$modern());
            var sent = kept == null ? null : ShareTags1710.withoutTag(kept);
            var encoded = sent == null || sent.isEmpty() ? null : ComponentCarrier.encode(sent);
            if (encoded != null) {
                if (more == null) more = new NBTTagCompound();
                more.mcc$modern().put(COMPONENTS, encoded);
            }
        }
        int count = stack.mcc$count();
        if (count != (byte) count) { // the one byte of 1.7.10's form does not hold it
            if (more == null) more = new NBTTagCompound();
            more.setInteger(COUNT, count);
        }
        if (more == null) return tag;
        if (tag == null) more.setBoolean(NO_TAG, true);
        NBTTagCompound out = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
        out.setTag(KEY, more);
        return out;
    }

    private static boolean leadsBack(ItemStack stack) {
        int id = Item.getIdFromItem(stack.getItem());
        if (id != (short) id || id < 0 || Item.getItemById(id) != stack.getItem()) return false;
        ItemStack again = new ItemStack(stack.getItem(), Math.max(1, stack.mcc$count()), stack.getItemDamage());
        return again.mcc$displayStack().getItem() == stack.mcc$displayStack().getItem();
    }

    /** For a form of its own that has one byte for the count and the tag beside it: the tag to send, with the count where the byte does not hold it. */
    public static NBTTagCompound withCount(NBTTagCompound tag, int count) {
        if (count == (byte) count) return tag;
        NBTTagCompound more = new NBTTagCompound();
        more.setInteger(COUNT, count);
        if (tag == null) more.setBoolean(NO_TAG, true);
        NBTTagCompound out = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
        out.setTag(KEY, more);
        return out;
    }

    /** The other side of {@link #withCount}: gives the stack its count and its own tag. */
    public static void readCounted(ItemStack stack, NBTTagCompound tag) {
        if (tag != null && tag.hasKey(KEY, 10)) {
            NBTTagCompound more = tag.getCompoundTag(KEY);
            tag.removeTag(KEY);
            if (more.hasKey(COUNT, 3)) stack.mcc$setCount(more.getInteger(COUNT));
            if (more.getBoolean(NO_TAG)) tag = null;
        }
        stack.setTagCompound(tag);
    }

    /** The stack of what was sent. */
    public static ItemStack read(int id, int count, int damage, NBTTagCompound tag) {
        NBTTagCompound more = tag != null && tag.hasKey(KEY, 10) ? tag.getCompoundTag(KEY) : null;
        if (more != null && more.hasKey(COUNT, 3)) count = more.getInteger(COUNT);
        ItemStack stack = more != null && more.hasKey("mcc:item", 8) ? ItemBridge.readLegacyNBT(more) : null;
        if (stack == null) stack = new ItemStack(Item.getItemById(id), count, damage);
        if (more != null) {
            if (more.hasKey(COUNT, 3)) stack.mcc$setCount(count); // one read from its own tag has a byte there too
            tag.removeTag(KEY);
            if (more.getBoolean(NO_TAG)) tag = null;
        }
        stack.setTagCompound(tag);
        if (more != null && more.hasKey(COMPONENTS)) ComponentCarrier.apply(stack.mcc$modern(), more.mcc$modern().get(COMPONENTS));
        return stack;
    }
}
