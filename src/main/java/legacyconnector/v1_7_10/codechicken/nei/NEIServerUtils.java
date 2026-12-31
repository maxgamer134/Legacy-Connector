package legacyconnector.v1_7_10.codechicken.nei;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;

/** NEI's stack helpers (the ones mods call). */
public class NEIServerUtils {
    /** NEI 1.4.7 / 1.5.2: orders stacks by item, then damage, then count (null last). */
    /** The stack of {@code mod:item}, {@code mod:item:damage} or {@code mod:item:part:damage}, with the tag of the text; null when there is none. */
    public static ItemStack getModdedItem(String itemId, String nbtString) {
        String[] split = itemId.split(":");
        if (split.length < 2) return null;
        String name = split[0] + ":" + split[1];
        int damageAt = 2;
        if (split.length > 2 && !split[2].matches("\\d+")) {
            name += ":" + split[2];
            damageAt = 3;
        }
        int damage = split.length > damageAt && split[damageAt].matches("\\d{1,9}") ? Integer.parseInt(split[damageAt]) : 0;
        return legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry.makeItemStack(name, damage, 1, nbtString == null ? "" : nbtString);
    }

    public static int compareStacks(ItemStack a, ItemStack b) {
        if (a == b) return 0;
        if (a == null || b == null) return a == null ? -1 : 1;
        int ida = Item.getIdFromItem(a.getItem());
        int idb = Item.getIdFromItem(b.getItem());
        if (ida != idb) return ida - idb;
        int sizes = ItemStack.mcc$get$stackSize(a) - ItemStack.mcc$get$stackSize(b);
        return sizes != 0 ? sizes : a.getItemDamage() - b.getItemDamage();
    }

    public static boolean areStacksSameType(ItemStack a, ItemStack b) {
        return a != null && b != null && a.getItem() == b.getItem()
                && (!a.getHasSubtypes() || a.getItemDamage() == b.getItemDamage()) && ItemStack.areItemStackTagsEqual(b, a);
    }

    public static boolean areStacksSameTypeCrafting(ItemStack a, ItemStack b) {
        return a != null && b != null && a.getItem() == b.getItem()
                && (a.getItemDamage() == b.getItemDamage() || a.getItemDamage() == OreDictionary.WILDCARD_VALUE
                || b.getItemDamage() == OreDictionary.WILDCARD_VALUE || a.getItem().isDamageable());
    }

    public static boolean areStacksSameTypeCraftingWithNBT(ItemStack a, ItemStack b) {
        return areStacksSameTypeCrafting(a, b) && ItemStack.areItemStackTagsEqual(a, b);
    }

    public static boolean areStacksSameTypeWithNBT(ItemStack a, ItemStack b) {
        return areStacksSameType(a, b);
    }

    public static boolean areStacksIdentical(ItemStack a, ItemStack b) {
        return a == null || b == null ? a == b : areStacksSameType(a, b) && ItemStack.mcc$get$stackSize(a) == ItemStack.mcc$get$stackSize(b);
    }

    public static ItemStack copyStack(ItemStack stack, int quantity) {
        if (stack == null) return null;
        ItemStack copy = stack.copy();
        ItemStack.mcc$set$stackSize(copy, quantity);
        return copy;
    }

    public static ItemStack copyStack(ItemStack stack) {
        return stack == null ? null : stack.copy();
    }

    /** The stacks of a slot: one, several or a list of them; later builds took fluids too. NEI refuses everything else. */
    public static ItemStack[] extractRecipeItems(Object in) {
        if (in instanceof ItemStack stack) return new ItemStack[] {stack};
        if (in instanceof ItemStack[] stacks) return stacks;
        if (in instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack) return new ItemStack[] {mcc$stack(in)};
        if (in instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack[] fluids) in = java.util.Arrays.asList(fluids);
        if (!(in instanceof List<?> list)) throw new ClassCastException(in + " not an ItemStack, ItemStack[] or List<ItemStack?");
        ItemStack[] out = new ItemStack[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = mcc$stack(list.get(i));
        return out;
    }

    private static ItemStack mcc$stack(Object in) {
        if (in == null || in instanceof ItemStack) return (ItemStack) in;
        if (in instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack fluid) return legacyconnector.v1_7_10.codechicken.nei.item.ItemFluidDisplay.createStack(fluid);
        throw new ClassCastException(in + " not an ItemStack");
    }

    /** For the layer's own handlers: an ingredient as recipes hold it (stack, item, block, ore name, array or list of those) -> the stacks it stands for. */
    public static ItemStack[] mcc$stacks(Object in) {
        List<ItemStack> out = new ArrayList<>();
        add(in, out);
        return out.toArray(new ItemStack[0]);
    }

    private static void add(Object in, List<ItemStack> out) {
        if (in instanceof ItemStack s) out.add(s.copy());
        else if (in instanceof Item i) out.add(new ItemStack(i));
        else if (in instanceof Block b) out.add(new ItemStack(b));
        else if (in instanceof String ore) for (ItemStack s : OreDictionary.getOres(ore)) out.add(s.copy());
        else if (in instanceof Object[] arr) for (Object o : arr) add(o, out);
        else if (in instanceof Collection<?> c) for (Object o : c) add(o, out);
    }

    public static boolean isRaining(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        return world.isRaining();
    }

    public static void toggleRaining(legacyconnector.v1_7_10.net.minecraft.world.World world, boolean raining) {
        world.getWorldInfo().setRaining(raining);
    }

    public static void setTime(long time, legacyconnector.v1_7_10.net.minecraft.world.World world) {
        world.setWorldTime(time);
    }

    /** NEI moves the clock out of the times its admin disabled; with none disabled (the default) it does nothing, and the server settings are NEI's own class. */
    public static void advanceDisabledTimes(legacyconnector.v1_7_10.net.minecraft.world.World world) {}

    /** NEI's uncompressed-or-gzip NBT file read: an absent file is an empty tag. */
    public static legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound readNBT(java.io.File file) throws java.io.IOException {
        if (!file.exists()) return new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        try (java.io.InputStream in = new java.io.FileInputStream(file)) {
            return legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.readCompressed(in);
        }
    }

    public static void writeNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag, java.io.File file) throws java.io.IOException {
        java.io.File tmp = new java.io.File(file.getPath() + ".tmp");
        try (java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
            legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        }
        java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
}
