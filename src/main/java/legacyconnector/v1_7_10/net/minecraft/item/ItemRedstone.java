package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Redstone dust: an item that lays wire. Mods tell it from other items by its class, since it places a block without being an ItemBlock. */
public class ItemRedstone extends Item {
    public ItemRedstone() {
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabRedstone);
    }

    /** The wrapper of vanilla redstone dust: the class identity of 1.7.10 without its legacy placement (the modern item places). */
    public ItemRedstone(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        if (mcc$vanilla != null) return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        if (world.getBlock(x, y, z) != Blocks.snow_layer) {
            switch (side) {
                case 0 -> y--;
                case 1 -> y++;
                case 2 -> z--;
                case 3 -> z++;
                case 4 -> x--;
                case 5 -> x++;
                default -> { }
            }
            if (!world.isAirBlock(x, y, z)) return false;
        }
        if (!player.canPlayerEdit(x, y, z, side, stack)) return false;
        Block wire = Blocks.redstone_wire;
        if (wire.canPlaceBlockAt(world, x, y, z)) {
            stack.mcc$setCount(stack.mcc$count() - 1);
            world.setBlock(x, y, z, wire);
        }
        return true;
    }
}
