package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.ArrayList;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;

/** Leaves 1.7.10 never had (cherry, mangrove, a modern mod's): leaves that can be sheared, without the old kinds and icons of {@link BlockLeaves}. */
public final class BlockLaterLeaves extends BlockLeavesBase implements legacyconnector.v1_7_10.net.minecraftforge.common.IShearable {
    public BlockLaterLeaves(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    @Override
    public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        ArrayList<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(this, 1, 0));
        return out;
    }
}
