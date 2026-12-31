package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's flower pot tile entity: the item planted and its metadata (mods' pots extend it). */
public class TileEntityFlowerPot extends TileEntity implements org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable, org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock {
    private Item flowerPotItem;
    private int flowerPotData;
    /** Where the pot of the game is that this shows (its plant is the block); null for the tile of a mod's own pot. Data that is read may name another place. */
    private net.minecraft.core.BlockPos mcc$block;

    public TileEntityFlowerPot() {
    }

    public TileEntityFlowerPot(Item potItem, int potData) {
        this.flowerPotItem = potItem;
        this.flowerPotData = potData;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        ResourceLocation name = flowerPotItem == null ? null : Item.REGISTRY.getNameForObject(flowerPotItem);
        compound.setString("Item", name == null ? "" : name.toString());
        compound.setInteger("Data", flowerPotData);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (compound.hasKey("Item", 8)) flowerPotItem = Item.getByNameOrId(compound.getString("Item"));
        else flowerPotItem = Item.getItemById(compound.getInteger("Item"));
        flowerPotData = compound.getInteger("Data");
        mcc$write();
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    /** A view of a game flower pot (the plant is the pot block itself: potted_poppy): the plant is read from there. */
    @Override
    public void mcc$refresh() {
        // through the accessor: during generation that is the generation region (a worker must never read the real level)
        var level = world == null ? null : world.mcc$access();
        if (level == null || pos == null) return;
        var at = new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
        var state = org.kylebeep.legacyconnector.core.worldgen.KeptLand.state(level, at);
        if (state == null) return; // nobody can say: it keeps what it last saw
        mcc$block = state.getBlock() instanceof net.minecraft.world.level.block.FlowerPotBlock ? at : null;
        if (mcc$block != null) mcc$from(state.getBlock().defaultBlockState());
    }

    /** A mod takes the tile to another place: it carries its plant there, and the old pot is no longer its own. */
    @Override
    public void setPos(BlockPos pos) {
        if (mcc$block != null && (pos.getX() != mcc$block.getX() || pos.getY() != mcc$block.getY() || pos.getZ() != mcc$block.getZ())) mcc$block = null;
        super.setPos(pos);
    }

    @Override
    public void setWorld(World world) {
        if (mcc$block != null && this.world != null && (world == null || world.mcc$access() != this.world.mcc$access())) mcc$block = null;
        super.setWorld(world);
    }

    @Override
    public void mcc$from(net.minecraft.world.level.block.state.BlockState state) {
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.FlowerPotBlock pot)) return; // a mod's own pot says it itself
        var plant = pot.getPotted();
        ItemStack legacy = plant == net.minecraft.world.level.block.Blocks.AIR ? null
                : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(plant));
        flowerPotItem = legacy == null || legacy.isEmpty() ? null : legacy.getItem();
        flowerPotData = legacy == null || legacy.isEmpty() ? 0 : legacy.mcc$rawDamage();
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState mcc$told(net.minecraft.world.level.block.state.BlockState now) {
        return org.kylebeep.legacyconnector.core.flatten.ToldByTile.pot(now, mcc$plant());
    }

    private net.minecraft.world.level.block.Block mcc$plant() {
        var plant = flowerPotItem == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(new ItemStack(flowerPotItem, 1, flowerPotData));
        return plant != null && plant.getItem() instanceof net.minecraft.world.item.BlockItem b ? b.getBlock() : null;
    }

    /** The plant goes into the game's pot: every filled pot is a block of its own today. */
    private void mcc$write() {
        var level = mcc$block == null || world == null ? null : world.mcc$access();
        if (level == null || level.isClientSide()) return;
        var plant = mcc$plant(); // now: another thread may write it later
        org.kylebeep.legacyconnector.core.flatten.ToldByTile.change(level, mcc$block, now -> org.kylebeep.legacyconnector.core.flatten.ToldByTile.pot(now, plant));
    }

    public void setItemStack(ItemStack stack) {
        flowerPotItem = stack == null || stack.isEmpty() ? null : stack.getItem();
        flowerPotData = stack == null || stack.isEmpty() ? 0 : stack.mcc$rawDamage();
        mcc$write();
    }

    public ItemStack getFlowerItemStack() {
        return flowerPotItem == null ? ItemStack.EMPTY : new ItemStack(flowerPotItem, 1, flowerPotData);
    }

    public Item getFlowerPotItem() {
        return flowerPotItem;
    }

    public int getFlowerPotData() {
        return flowerPotData;
    }

    /** 1.8: the plant as an item and its damage. */
    public void setFlowerPotData(Item item, int data) {
        setItemStack(item == null ? ItemStack.EMPTY : new ItemStack(item, 1, data));
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 5, getUpdateTag());
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 5;
    }
}
