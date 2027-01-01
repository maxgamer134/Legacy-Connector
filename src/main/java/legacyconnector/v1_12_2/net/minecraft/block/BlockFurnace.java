package legacyconnector.v1_12_2.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyDirection;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryHelper;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.Mirror;
import legacyconnector.v1_12_2.net.minecraft.util.Rotation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 furnace (and the lit furnace, a block of its own in 1.12): faces the placer (the facing is the metadata). {@link #setState}
 * lights or puts out the furnace at a position, the modern furnace's LIT for a vanilla one.
 */
public class BlockFurnace extends BlockContainer {
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    private final boolean isBurning;
    private static boolean keepInventory;

    public BlockFurnace(boolean isBurning) {
        super(Material.ROCK);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        this.isBurning = isBurning;
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return Item.getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE);
    }

    @Override
    public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing facing, float hitX,
            float hitY, float hitZ) {
        if (worldIn.isRemote) return true;
        TileEntity te = worldIn.getTileEntity(pos);
        if (te instanceof TileEntityFurnace furnace) playerIn.displayGUIChest(furnace);
        return true;
    }

    /** A front that points into a wall turns round when the other side is open. */
    @Override
    public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
        if (worldIn.isRemote) return;
        EnumFacing facing = state.getValue(FACING);
        if (worldIn.getBlockState(pos.offset(facing)).isFullBlock() && !worldIn.getBlockState(pos.offset(facing.getOpposite())).isFullBlock()) facing = facing.getOpposite();
        worldIn.setBlockState(pos, state.withProperty(FACING, facing), 2);
    }

    /** Lights or puts out the furnace at a position, keeping its contents. */
    public static void setState(boolean active, World worldIn, BlockPos pos) {
        if (worldIn == null || pos == null) return;
        var level = worldIn.mcc$access();
        if (level != null) {
            var mp = org.kylebeep.legacyconnector.v1_12_2.bridge.Inventories1122.pos(pos);
            var modern = level.getBlockState(mp);
            var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
            if (modern.hasProperty(lit)) {
                TileEntity guest = org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122.in(modern, level, mp);
                level.setBlock(mp, modern.setValue(lit, active), 3);
                if (guest != null) { // a mod's furnace in the game's block: the same tile again, as below
                    guest.validate();
                    worldIn.setTileEntity(pos, guest);
                }
                return;
            }
        }
        IBlockState state = worldIn.getBlockState(pos);
        TileEntity te = worldIn.getTileEntity(pos);
        keepInventory = true;
        Block target = active ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.LIT_FURNACE : legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE;
        worldIn.setBlockState(pos, target.getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
        keepInventory = false;
        if (te != null) {
            te.validate();
            worldIn.setTileEntity(pos, te);
        }
    }

    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TileEntityFurnace();
    }

    @Override
    public IBlockState getStateForPlacement(World worldIn, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta,
            EntityLivingBase placer) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122.superToVanilla(this, "onBlockPlacedBy")) return; // a mod's block running in a vanilla one: the game placed it its way
        worldIn.setBlockState(pos, state.withProperty(FACING, placer.getHorizontalFacing().getOpposite()), 2);
        if (stack.hasDisplayName()) {
            TileEntity te = worldIn.getTileEntity(pos);
            if (te instanceof TileEntityFurnace furnace) furnace.setCustomInventoryName(stack.getDisplayName());
        }
    }

    @Override
    public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
        if (!keepInventory) {
            TileEntity te = worldIn.getTileEntity(pos);
            if (te instanceof TileEntityFurnace furnace) {
                InventoryHelper.dropInventoryItems(worldIn, pos, furnace);
                worldIn.updateComparatorOutputLevel(pos, this);
            }
        }
        super.breakBlock(worldIn, pos, state);
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) {
        return true;
    }

    @Override
    public int getComparatorInputOverride(IBlockState blockState, World worldIn, BlockPos pos) {
        return Container.calcRedstone(worldIn.getTileEntity(pos));
    }

    @Override
    public ItemStack getItem(World worldIn, BlockPos pos, IBlockState state) {
        return new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.FURNACE);
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.MODEL;
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        EnumFacing f = EnumFacing.byIndex(meta);
        if (f.getAxis() == EnumFacing.Axis.Y) f = EnumFacing.NORTH;
        return getDefaultState().withProperty(FACING, f);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getIndex();
    }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rot) {
        return state.withProperty(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public IBlockState withMirror(IBlockState state, Mirror mirrorIn) {
        return state.withRotation(mirrorIn.toRotation(state.getValue(FACING)));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING);
    }

    /** Smoke, flames and a crackle in front of a burning furnace. */
    @Override
    public void randomDisplayTick(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState stateIn, legacyconnector.v1_12_2.net.minecraft.world.World worldIn,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, java.util.Random rand) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaSwap1122.superToVanilla(this)) return; // a swapped vanilla block's super call
        if (!isBurning) return;
        var facing = stateIn.getValue(FACING);
        double px = pos.getX() + 0.5D;
        double py = pos.getY() + rand.nextDouble() * 6.0D / 16.0D;
        double pz = pos.getZ() + 0.5D;
        double along = rand.nextDouble() * 0.6D - 0.3D;
        if (rand.nextDouble() < 0.1D) {
            worldIn.playSound(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE,
                    legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS, 1.0F, 1.0F, false);
        }
        if (!facing.getAxis().isHorizontal()) return;
        boolean sideways = facing.getXOffset() != 0;
        px += sideways ? 0.52D * facing.getXOffset() : along;
        pz += sideways ? along : 0.52D * facing.getZOffset();
        worldIn.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SMOKE_NORMAL, px, py, pz, 0.0D, 0.0D, 0.0D);
        worldIn.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.FLAME, px, py, pz, 0.0D, 0.0D, 0.0D);
    }
}
