package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBehaviorDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDropper;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_7_10.net.minecraft.util.Facing;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo;

/** The 1.7.10 dropper, for a mod's block built on it: it puts an item into the inventory in front, or drops it; the game's own is the modern block. */
public class BlockDropper extends BlockDispenser {
    public BlockDropper(VanillaInfo info) {
        super(info);
    }

    private final IBehaviorDispenseItem field_149947_P = new BehaviorDefaultDispenseItem();

    public BlockDropper() {
        super();
    }

    @Override
    protected IBehaviorDispenseItem func_149940_a(ItemStack stack) {
        return field_149947_P;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return mcc$games() ? super.createNewTileEntity(world, meta) : new TileEntityDropper();
    }

    @Override
    protected void func_149941_e(World world, int x, int y, int z) {
        BlockSourceImpl source = new BlockSourceImpl(world, x, y, z);
        if (!(source.getBlockTileEntity() instanceof TileEntityDispenser tile)) return;
        int slot = tile.func_146017_i();
        if (slot < 0) {
            world.playAuxSFX(1001, x, y, z, 0);
            return;
        }
        ItemStack stack = tile.getStackInSlot(slot);
        int side = world.getBlockMetadata(x, y, z) & 7;
        IInventory front = TileEntityHopper.func_145893_b(world, x + Facing.offsetsXForSide[side], y + Facing.offsetsYForSide[side],
                z + Facing.offsetsZForSide[side]);
        ItemStack left;
        if (front == null) {
            left = field_149947_P.dispense(source, stack);
            if (left != null && left.mcc$count() == 0) left = null;
        } else if (TileEntityHopper.func_145889_a(front, stack.copy().splitStack(1), Facing.oppositeSide[side]) == null) {
            left = stack.copy();
            left.mcc$setCount(left.mcc$count() - 1);
            if (left.mcc$count() == 0) left = null;
        } else {
            left = stack.copy(); // no room
        }
        tile.setInventorySlotContents(slot, left);
    }
}
