package legacyconnector.v1_7_10.net.minecraft.item.crafting;

import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemDye;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10's firework recipe: rockets (paper, gunpowder, stars), stars (gunpowder, dyes, a shape, effects) and stars that fade (a star and dyes).
 * {@link #matches} works the result out and keeps it. An ink sac, a cocoa bean, lapis lazuli and bone meal are dyes in it, which today's recipes refuse.
 */
public class RecipeFireworks implements IRecipe {
    /** The result of the last grid that matched. */
    private ItemStack field_92102_a;

    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        field_92102_a = null;
        int paper = 0;
        int gunpowder = 0;
        int dyes = 0;
        int stars = 0;
        int effects = 0;
        int shapes = 0;
        for (int i = 0; i < inv.getSizeInventory(); ++i) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null) continue;
            Item item = stack.getItem();
            if (item == Items.gunpowder) ++gunpowder;
            else if (item == Items.firework_charge) ++stars;
            else if (item == Items.dye) ++dyes;
            else if (item == Items.paper) ++paper;
            else if (item == Items.glowstone_dust || item == Items.diamond) ++effects;
            else if (item == Items.fire_charge || item == Items.feather || item == Items.gold_nugget || item == Items.skull) ++shapes;
            else return false;
        }
        effects += dyes + shapes;
        if (gunpowder > 3 || paper > 1) return false;
        if (gunpowder >= 1 && paper == 1 && effects == 0) {
            rocket(inv, gunpowder, stars);
            return true;
        }
        if (gunpowder == 1 && paper == 0 && stars == 0 && dyes > 0 && shapes <= 1) {
            star(inv);
            return true;
        }
        return gunpowder == 0 && paper == 0 && stars == 1 && dyes > 0 && dyes == effects && fade(inv);
    }

    private void rocket(InventoryCrafting inv, int gunpowder, int stars) {
        field_92102_a = new ItemStack(Items.fireworks);
        if (stars == 0) { // without a star 1.7.10 left the flight time out, too
            field_92102_a.setTagCompound(new NBTTagCompound());
            return;
        }
        NBTTagCompound fireworks = new NBTTagCompound();
        NBTTagList explosions = new NBTTagList();
        for (int i = 0; i < inv.getSizeInventory(); ++i) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack != null && stack.getItem() == Items.firework_charge && stack.hasTagCompound() && stack.getTagCompound().hasKey("Explosion", 10)) {
                explosions.appendTag(stack.getTagCompound().getCompoundTag("Explosion"));
            }
        }
        fireworks.setTag("Explosions", explosions);
        fireworks.setByte("Flight", (byte) gunpowder);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Fireworks", fireworks);
        field_92102_a.setTagCompound(tag);
    }

    private void star(InventoryCrafting inv) {
        NBTTagCompound explosion = new NBTTagCompound();
        byte type = 0;
        for (int i = 0; i < inv.getSizeInventory(); ++i) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null) continue;
            Item item = stack.getItem();
            if (item == Items.glowstone_dust) explosion.setBoolean("Flicker", true);
            else if (item == Items.diamond) explosion.setBoolean("Trail", true);
            else if (item == Items.fire_charge) type = 1;
            else if (item == Items.feather) type = 4;
            else if (item == Items.gold_nugget) type = 2;
            else if (item == Items.skull) type = 3;
        }
        explosion.setIntArray("Colors", colors(inv));
        explosion.setByte("Type", type);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Explosion", explosion);
        field_92102_a = new ItemStack(Items.firework_charge);
        field_92102_a.setTagCompound(tag);
    }

    private boolean fade(InventoryCrafting inv) {
        for (int i = 0; i < inv.getSizeInventory(); ++i) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null || stack.getItem() != Items.firework_charge) continue;
            field_92102_a = stack.copy();
            ItemStack.mcc$set$stackSize(field_92102_a, 1);
        }
        if (field_92102_a == null || !field_92102_a.hasTagCompound()) return false;
        NBTTagCompound tag = field_92102_a.getTagCompound(), explosion = tag.getCompoundTag("Explosion");
        if (explosion == null) return false;
        explosion.setIntArray("FadeColors", colors(inv));
        // the original wrote into the stack's own tag, also when that had no explosion to write into
        if (tag.hasKey("Explosion", 10)) {
            tag.setTag("Explosion", explosion);
            field_92102_a.setTagCompound(tag);
        }
        return true;
    }

    private static int[] colors(InventoryCrafting inv) {
        var colors = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (int i = 0; i < inv.getSizeInventory(); ++i) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack != null && stack.getItem() == Items.dye) colors.add(ItemDye.dyeColors[stack.getItemDamage() & 15]);
        }
        return colors.toIntArray();
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        return field_92102_a == null ? null : field_92102_a.copy();
    }

    @Override
    public int getRecipeSize() {
        return 10;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return field_92102_a;
    }
}
