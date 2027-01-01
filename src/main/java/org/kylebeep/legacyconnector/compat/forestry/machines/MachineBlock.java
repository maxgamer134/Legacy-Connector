package org.kylebeep.legacyconnector.compat.forestry.machines;

import java.util.List;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockContainer;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;

/** One of Forestry 4's machines as a block of its own: {@code BlockBase} with one kind in it. */
public final class MachineBlock extends BlockContainer {
    private final Supplier<? extends MachineTile> tile;
    /** Drawn as a model by its tile entity, not as a cube. */
    private final boolean model;
    private final String picture;
    private final String title;
    private IIcon side, top;

    /** {@code title}: its name in the language files; {@code picture}: of a cube, null for a model. */
    MachineBlock(String name, String title, Supplier<? extends MachineTile> tile, String picture) {
        super(Material.iron);
        this.tile = tile;
        this.picture = picture;
        this.title = title;
        model = picture == null;
        setHardness(1.5F);
        setBlockName(name);
        if (model) useNeighborBrightness = true;
    }

    /** The machine faces as Forestry 4's did when a player placed it. */
    public static final class ItemMachine extends ItemBlock {
        private final String title;

        public ItemMachine(Block block) {
            super(block);
            title = ((MachineBlock) block).title;
        }

        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            return StatCollector.translateToLocal(title);
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int metadata) {
            if (!super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata)) return false;
            if (world.getTileEntity(x, y, z) instanceof MachineTile machine) machine.placed(player, side);
            return true;
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return tile.get();
    }

    @Override
    public boolean isOpaqueCube() {
        return !model;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return !model;
    }

    @Override
    public int getRenderType() {
        return model ? -1 : 0;
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        if (model) {
            side = top = register.registerIcon("minecraft:iron_block"); // its particles
            return;
        }
        side = register.registerIcon(picture + "_side");
        top = register.registerIcon(picture + "_top");
    }

    @Override
    public IIcon getIcon(int face, int meta) {
        return face == 1 ? top : side;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection face) {
        if (!(world.getTileEntity(x, y, z) instanceof ElectricalEngineTile engine)) return !model;
        return engine.getOrientation().getOpposite() == face;
    }

    @Override
    public boolean rotateBlock(World world, int x, int y, int z, ForgeDirection axis) {
        return world.getTileEntity(x, y, z) instanceof MachineTile machine && machine.turn(axis);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int face, float hitX, float hitY, float hitZ) {
        if (player.isSneaking() || !(world.getTileEntity(x, y, z) instanceof MachineTile machine) || !machine.isUseableByPlayer(player)) return false;
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && held.getItem() != Items.bucket && machine instanceof TankTile tank && machine.access.allowsAlteration(player) && tank.click(player)) return true;
        if (world.isRemote) return true;
        if (machine.access.allowsViewing(player)) MachineWindows.open(player, machine);
        else player.addChatMessage(new ChatComponentTranslation("legacyconnector.forestry.access.locked", machine.access.owner().getName()));
        return true;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world.isRemote || !(placer instanceof EntityPlayer player) || !(world.getTileEntity(x, y, z) instanceof MachineTile machine)) return;
        machine.access.owner(player.getGameProfile());
        machine.markDirty();
        machine.tell();
    }

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z) {
        if (world.getTileEntity(x, y, z) instanceof MachineTile machine && !machine.access.allowsAlteration(player)) return false;
        return super.removedByPlayer(world, player, x, y, z);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof MachineTile machine) {
            for (ItemStack stack : machine.contents()) world.spawnEntityInWorld(new EntityItem(world, x + 0.5, y + 0.5, z + 0.5, stack));
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    /** The engine: a half block away from the side it faces, and its trunk. */
    static double[][] engineBoxes(ForgeDirection to) {
        double[][] boxes = {{0, 0, 0, 1, 1, 1}, {0.25, 0.25, 0.25, 0.75, 0.75, 0.75}};
        int axis = to.offsetX != 0 ? 0 : to.offsetY != 0 ? 1 : 2;
        boolean up = to.offsetX + to.offsetY + to.offsetZ > 0;
        boxes[0][axis + (up ? 3 : 0)] = 0.5;
        boxes[1][axis + (up ? 0 : 3)] = 0.5;
        boxes[1][axis + (up ? 3 : 0)] = up ? 1 : 0;
        return boxes;
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list, Entity entity) {
        if (!(world.getTileEntity(x, y, z) instanceof ElectricalEngineTile engine)) {
            super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
            return;
        }
        for (double[] b : engineBoxes(engine.getOrientation())) {
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x + b[0], y + b[1], z + b[2], x + b[3], y + b[4], z + b[5]);
            if (mask.intersectsWith(box)) list.add(box);
        }
    }
}
