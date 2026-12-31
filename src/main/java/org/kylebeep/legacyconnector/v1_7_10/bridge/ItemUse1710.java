package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBucket;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.Direction;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.CapturedUse;
import org.kylebeep.legacyconnector.core.PlacedByCode;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/** {@code ItemStack.tryPlaceItemIntoWorld} and Forge's {@code ForgeHooks.onPlaceItemIntoWorld} under it, which mods call to use an item on a block. */
public final class ItemUse1710 {
    private ItemUse1710() {}

    /** With the placement events on the server; a client only ran the item. */
    public static boolean onBlock(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        Item item = stack.getItem();
        return item != null && onBlock(stack, item, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    static boolean onBlock(ItemStack stack, Item item, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        var level = world == null ? null : world.mcc$liveLevel();
        Player modern = player != null && player.mcc$entity instanceof Player p ? p : null;
        var used = stack.mcc$modern().getItem();
        boolean done;
        if (level == null || level.isClientSide) { // null: a world being generated, where nothing is recorded
            done = item.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        } else {
            done = PlacedByCode.use(level, modern, Direction.from3DDataValue(side), !(item instanceof ItemBucket),
                    CapturedUse.beforeCapture(LegacyCallers.writtenFor(item.getClass())), new Used(stack),
                    () -> item.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ));
        }
        // the game's own items are used through the game, which counts them itself
        if (done && modern != null && level != null && countsHere(item)) modern.awardStat(Stats.ITEM_USED.get(used));
        return done;
    }

    private static boolean countsHere(Item item) {
        return item.mcc$vanilla == null || item instanceof ItemBlock || !item.getClass().getName().startsWith("legacyconnector.");
    }

    private static final class Used implements PlacedByCode.UsedStack {
        private final ItemStack stack;
        private final int damage, size;
        private final NBTTagCompound tag;
        private int newDamage, newSize;
        private NBTTagCompound newTag;
        private boolean tagChanged;

        Used(ItemStack stack) {
            this.stack = stack;
            damage = stack.getItemDamage();
            size = stack.mcc$count();
            tag = copy(stack);
        }

        private static NBTTagCompound copy(ItemStack stack) {
            var tag = stack.getTagCompound();
            return tag == null ? null : (NBTTagCompound) tag.copy();
        }

        @Override
        public void before() {
            newDamage = stack.getItemDamage();
            newSize = stack.mcc$count();
            newTag = copy(stack);
            stack.mcc$setCount(size); // first: a stack used up has no damage and no tag to set
            if (newDamage != damage) stack.setItemDamage(damage);
            tagChanged = tag != null && (newTag == null || !tag.mcc$modern().equals(newTag.mcc$modern()));
            if (tagChanged) stack.setTagCompound((NBTTagCompound) tag.copy());
        }

        @Override
        public void after() {
            if (newDamage != damage) stack.setItemDamage(newDamage);
            if (tagChanged) stack.setTagCompound(newTag);
            stack.mcc$setCount(newSize);
        }
    }
}
