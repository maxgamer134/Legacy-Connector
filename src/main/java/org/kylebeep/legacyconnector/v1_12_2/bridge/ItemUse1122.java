package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBucket;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Direction;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.ClickHand;
import org.kylebeep.legacyconnector.core.PlacedByCode;

/** {@code ItemStack.onItemUse}, which mods call to use an item on a block: with Forge's placement events on the server; a client only ran the item. */
public final class ItemUse1122 {
    private ItemUse1122() {}

    public static EnumActionResult onBlock(ItemStack stack, Item item, EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side,
            float hitX, float hitY, float hitZ) {
        var level = world == null ? null : world.mcc$liveLevel();
        Player modern = player == null ? null : player.mcc$player();
        var used = Stacks1122.toModernRead(stack).getItem();
        EnumActionResult[] answer = {EnumActionResult.PASS};
        if (level == null || level.isClientSide) { // null: a world being generated, where nothing is recorded
            answer[0] = item.onItemUse(player, world, pos, hand, side, hitX, hitY, hitZ);
        } else {
            // one object with the stack in the player's slot: what the game's own item takes from that is seen here, and given back when it is canceled
            if (modern != null) org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.live(modern, stack);
            boolean kept = ClickHand.during(modern, level.getGameTime(), hand == EnumHand.OFF_HAND, () -> PlacedByCode.use(level, modern,
                    side == null ? Direction.UP : side.mcc$modern(), !(item instanceof ItemBucket), false, new Used(stack), () -> {
                        answer[0] = item.onItemUse(player, world, pos, hand, side, hitX, hitY, hitZ);
                        return answer[0] == EnumActionResult.SUCCESS;
                    }));
            if (!kept && answer[0] == EnumActionResult.SUCCESS) answer[0] = EnumActionResult.FAIL; // a handler canceled the placement
        }
        if (answer[0] == EnumActionResult.SUCCESS && modern != null && level != null) modern.awardStat(Stats.ITEM_USED.get(used));
        return answer[0];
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
            size = stack.getCount();
            tag = copy(stack);
        }

        private static NBTTagCompound copy(ItemStack stack) {
            var tag = stack.getTagCompound();
            return tag == null ? null : tag.copy();
        }

        @Override
        public void before() {
            newDamage = stack.getItemDamage();
            newSize = stack.getCount();
            newTag = copy(stack);
            stack.setCount(size); // first: a stack used up has no damage and no tag to set
            if (newDamage != damage) stack.setItemDamage(damage);
            tagChanged = tag != null && (newTag == null || !tag.mcc$modern().equals(newTag.mcc$modern()));
            if (tagChanged) stack.setTagCompound(tag.copy());
        }

        @Override
        public void after() {
            if (newDamage != damage) stack.setItemDamage(newDamage);
            if (tagChanged) stack.setTagCompound(newTag);
            stack.setCount(newSize);
        }
    }
}
