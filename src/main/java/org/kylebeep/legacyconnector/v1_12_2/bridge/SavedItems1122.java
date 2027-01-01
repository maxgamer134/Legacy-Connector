package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.registries.BuiltInRegistries;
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
                && Registries1122.ITEMS.mcc$has(item.getRegistryName()) != item) tag.setString(WAS, BuiltInRegistries.ITEM.getKey(modern).toString());
        else tag.removeTag(WAS); // a mod writes into a tag it read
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
