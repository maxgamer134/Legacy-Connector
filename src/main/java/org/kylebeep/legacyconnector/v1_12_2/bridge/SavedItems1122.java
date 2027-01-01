package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * Items 1.12.2 never had, in what its mods save. A stack is saved by its item's name, and such an item's name finds nothing when it is read (another
 * mod's item), or the item the old game had under it (today's stone stairs: 1.12.2's were the cobblestone ones).
 */
public final class SavedItems1122 {
    /** Beside the name: the item of the game the stack was. */
    static final String WAS = "mcc$item";

    private SavedItems1122() {}

    /** Marks the tag of a stack whose name alone does not lead back to its item. */
    public static void write(NBTTagCompound tag, Item item) {
        if (item != null && item.getRegistryName() != null && item.mcc$vanillaModern instanceof net.minecraft.world.item.Item modern
                && nameIsAnothers(item)) tag.setString(WAS, BuiltInRegistries.ITEM.getKey(modern).toString());
        else tag.removeTag(WAS); // a mod writes into a tag it read
    }

    /**
     * An item the old game did not have joins the registry when its number is first asked for, and its name leads to it before that too ({@link #read}): a mark
     * that was there until then made two equal boxes different, by when each was looked at. A name the old game had is another's also while nothing has it yet.
     */
    private static boolean nameIsAnothers(Item item) {
        var name = item.getRegistryName();
        Item has = Registries1122.ITEMS.mcc$has(name);
        return has != item && (has != null || name.getNamespace().equals("minecraft") && VanillaNumbers1122.ITEMS.containsKey(name.getPath()));
    }

    /**
     * Takes the marks out of the stacks in a read stack's tag that say no more than the name beside them. Earlier builds wrote those, and a box they saved
     * was another thing to a storage than the same box of today.
     */
    public static void settle(NBTTagCompound tag) {
        if (tag != null) settle(tag.mcc$modern());
    }

    private static void settle(Tag tag) {
        if (tag instanceof CompoundTag c) {
            if (c.contains(WAS, Tag.TAG_STRING) && c.contains("id", Tag.TAG_STRING) && sayTheSame(c.getString("id"), c.getString(WAS))) c.remove(WAS);
            for (String key : c.getAllKeys()) settle(c.get(key));
        } else if (tag instanceof ListTag list && (list.getElementType() == Tag.TAG_COMPOUND || list.getElementType() == Tag.TAG_LIST)) {
            for (Tag t : list) settle(t);
        }
    }

    /** Whether {@link #read} finds the marked item by the name alone. */
    private static boolean sayTheSame(String name, String was) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null) return false;
        Item has = Registries1122.ITEMS.mcc$has(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
        if (has != null) return has.mcc$vanillaModern instanceof net.minecraft.world.item.Item modern && BuiltInRegistries.ITEM.getKey(modern).toString().equals(was);
        return name.equals(was) && !(id.getNamespace().equals("minecraft") && VanillaNumbers1122.ITEMS.containsKey(id.getPath()));
    }

    /** The tag without marks, in the stacks inside it too: the same things, whichever build wrote them. */
    static Tag unmarked(Tag tag) {
        if (tag instanceof CompoundTag c) {
            CompoundTag out = new CompoundTag();
            for (String key : c.getAllKeys()) if (!key.equals(WAS)) out.put(key, unmarked(c.get(key)));
            return out;
        }
        if (!(tag instanceof ListTag list)) return tag;
        ListTag out = new ListTag();
        for (Tag t : list) out.add(unmarked(t));
        return out;
    }

    /**
     * The item a saved stack is of. The mark counts while the tag still has the name it was written with, so a mod that writes another item into it means
     * that one; without a mark (saved by an earlier build) a name nobody has is looked up among the game's items.
     *
     * @param byName what the registry has under the tag's name, or null
     */
    public static Item read(NBTTagCompound tag, Item byName) {
        String name = tag.getString("id");
        String was = tag.hasKey(WAS, 8) ? tag.getString(WAS) : byName == null ? name : null;
        ResourceLocation id = was == null || was.isEmpty() ? null : ResourceLocation.tryParse(was);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return byName;
        var modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, id);
        if (modern == net.minecraft.world.item.Items.AIR) return byName;
        Item seen = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(modern)).getItem();
        return seen != null && seen.getRegistryName() != null && seen.getRegistryName().toString().equals(name) ? seen : byName;
    }
}
