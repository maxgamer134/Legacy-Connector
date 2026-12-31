package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps;

/** The jukebox (metadata 1 while it holds a disc). The vanilla jukebox keeps its disc in the modern jukebox block entity. */
public class BlockJukebox extends BlockContainer {
    public BlockJukebox(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockJukebox() {
        super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
    }

    /** {@code func_149926_b}: puts a disc into the jukebox at the position (a copy of the stack). */
    public void func_149926_b(World world, int x, int y, int z, ItemStack record) {
        if (mcc$vanilla != null || !(world.getTileEntity(x, y, z) instanceof TileEntityJukebox own)) {
            mcc$insert(world, x, y, z, record);
            return;
        }
        if (world.isRemote) return;
        own.func_145857_a(record.copy());
        world.setBlockMetadataWithNotify(x, y, z, 1, 2);
    }

    /** {@code func_149925_e}: ejects the jukebox's disc onto the ground. */
    public void func_149925_e(World world, int x, int y, int z) {
        var level = VanillaOps.server(world);
        if (level != null && level.getBlockEntity(VanillaOps.pos(x, y, z)) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox) {
            jukebox.popOutTheItem();
            return;
        }
        if (mcc$vanilla != null || world.isRemote || !(world.getTileEntity(x, y, z) instanceof TileEntityJukebox own)) return;
        ItemStack disc = own.func_145856_a();
        if (disc == null) return;
        world.playAuxSFX(1005, x, y, z, 0);
        world.playRecord(null, x, y, z);
        own.func_145857_a(null);
        world.setBlockMetadataWithNotify(x, y, z, 0, 2);
        float spread = 0.7F;
        double dx = world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
        double dy = world.rand.nextFloat() * spread + (1.0F - spread) * 0.2D + 0.6D;
        double dz = world.rand.nextFloat() * spread + (1.0F - spread) * 0.5D;
        legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem item = new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem(world, x + dx, y + dy, z + dz, disc.copy());
        legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.mcc$set$delayBeforeCanPickup(item, 10);
        world.spawnEntityInWorld(item);
    }

    /** Puts a copy of the disc into the modern jukebox at the position (its block state then shows a disc). */
    public static void mcc$insert(World world, int x, int y, int z, ItemStack record) {
        if (world == null || world.isRemote || record == null) return;
        var level = VanillaOps.server(world);
        if (level == null) { // a generator's: the disc and the metadata, as 1.7.10 wrote them
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityJukebox tile)) return;
            ItemStack one = record.copy();
            ItemStack.mcc$set$stackSize(one, 1);
            tile.func_145857_a(one);
            world.setBlockMetadataWithNotify(x, y, z, 1, 2);
            return;
        }
        if (level.getBlockEntity(VanillaOps.pos(x, y, z)) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox) {
            var copy = record.mcc$modern().copyWithCount(1);
            jukebox.setTheItem(copy);
        }
    }

    /** The jukebox's record. A view of a vanilla jukebox reads and writes the modern jukebox. */
    public static class TileEntityJukebox extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {
        private ItemStack record;
        private net.minecraft.world.level.block.entity.JukeboxBlockEntity mcc$jukebox;

        public TileEntityJukebox() {
            this.mcc$jukebox = null;
        }

        /** View of a vanilla jukebox. */
        public TileEntityJukebox(net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox) {
            this.mcc$jukebox = jukebox;
        }

        @Override
        public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
            super.mcc$show(be);
            if (!(be instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox)) return;
            mcc$jukebox = jukebox;
        }

        /** The record in the jukebox (null when empty). */
        public ItemStack func_145856_a() {
            if (mcc$jukebox != null) {
                var stack = mcc$jukebox.getTheItem();
                return stack.isEmpty() ? null : ItemStack.mcc$wrap(stack);
            }
            return record;
        }

        /** The disc as an item and, as the game wrote it before, as an id. */
        @Override
        public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            if (tag.hasKey("RecordItem", 10)) mcc$load(ItemStack.loadItemStackFromNBT(tag.getCompoundTag("RecordItem")));
            else if (tag.getInteger("Record") > 0) mcc$load(new ItemStack(legacyconnector.v1_7_10.net.minecraft.item.Item.getItemById(tag.getInteger("Record")), 1, 0));
        }

        /** A disc from saved data makes no sound. */
        private void mcc$load(ItemStack stack) {
            if (mcc$jukebox == null) {
                func_145857_a(stack);
                return;
            }
            mcc$jukebox.item = stack == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(stack);
            mcc$jukebox.setChanged();
        }

        @Override
        public void writeToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.writeToNBT(tag);
            ItemStack record = func_145856_a();
            if (record == null) return;
            tag.setTag("RecordItem", record.writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()));
            tag.setInteger("Record", legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(record.getItem()));
        }

        /** Puts a record in (null empties it). */
        public void func_145857_a(ItemStack stack) {
            if (mcc$jukebox != null) {
                org.kylebeep.legacyconnector.core.BlockEntitiesInGeneration.disc(mcc$jukebox, stack == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(stack),
                        worldObj == null ? null : worldObj.mcc$level());
            } else {
                record = stack;
                markDirty();
            }
        }
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        var level = VanillaOps.live(world);
        if (level != null && level.getBlockEntity(VanillaOps.pos(x, y, z)) instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox) {
            return jukebox.getComparatorOutput();
        }
        ItemStack disc = mcc$vanilla == null && world.getTileEntity(x, y, z) instanceof TileEntityJukebox own ? own.func_145856_a() : null;
        return disc == null ? 0 : legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(disc.getItem()) + 1
                - legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(legacyconnector.v1_7_10.net.minecraft.init.Items.record_13);
    }

    // ------------------------------------------------------------------ what a mod's jukebox inherits
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon field_149927_a;

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null) {
            super.registerBlockIcons(register);
            return;
        }
        blockIcon = register.registerIcon(getTextureName() + "_side");
        field_149927_a = register.registerIcon(getTextureName() + "_top");
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        return mcc$vanilla != null || blockIndexInTexture >= 0 || side != 1 || field_149927_a == null ? super.getIcon(side, meta) : field_149927_a;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(World world, int meta) {
        legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity tile = super.createNewTileEntity(world, meta);
        return mcc$vanilla != null || tile != null ? tile : new TileEntityJukebox();
    }

    /** A click takes the disc out. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (mcc$vanilla != null) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (world.getBlockMetadata(x, y, z) == 0) return false;
        func_149925_e(world, x, y, z);
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (mcc$vanilla == null) func_149925_e(world, x, y, z);
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        super.dropBlockAsItemWithChance(world, x, y, z, meta, chance, mcc$vanilla != null ? fortune : 0);
    }
}
