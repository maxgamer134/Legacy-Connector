package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBehaviorDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.IRegistry;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryDefaulted;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * The 1.7.10 dispenser: the shell plus the behaviour registry mods add their item behaviours to. Unregistered items
 * answer the default behaviour object (the synthesized {@code BehaviorDefaultDispenseItem}), as in vanilla, so
 * {@code getObject(...).getClass()} checks work. Registered behaviours also become modern dispenser behaviours.
 */
public class BlockDispenser extends legacyconnector.v1_7_10.net.minecraft.block.BlockContainer {
    /** Behaviours mods register are handed to the modern dispenser as well. */
    public static final IRegistry dispenseBehaviorRegistry = new RegistryDefaulted(defaultBehavior()) {
        @Override
        public void putObject(Object key, Object value) {
            super.putObject(key, value);
            org.kylebeep.legacyconnector.v1_7_10.bridge.DispenserBridge.register(key, value);
        }

        /** An item no 1.7.10 code registered for answers the modern dispenser's behaviour, as vanilla 1.7.10 answered its own (see DispenserBridge.modernOf). */
        @Override
        public Object getObject(Object key) {
            if (containsKey(key)) return super.getObject(key);
            Object modern = org.kylebeep.legacyconnector.v1_7_10.bridge.DispenserBridge.modernOf(key);
            return modern != null ? modern : super.getObject(key);
        }
    };

    private static Object defaultBehavior() {
        for (String prefix : org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1710) {
            try {
                return Class.forName(prefix + "net.minecraft.dispenser.BehaviorDefaultDispenseItem").getDeclaredConstructor().newInstance();
            } catch (ReflectiveOperationException | LinkageError e) {
                // try the next package
            }
        }
        return new Object();
    }

    public BlockDispenser(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockDispenser(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        setCreativeTab(CreativeTabs.tabRedstone);
    }

    public BlockDispenser() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
    }

    /** The direction a dispenser (metadata) faces. */
    public static legacyconnector.v1_7_10.net.minecraft.util.EnumFacing getFacing(int metadata) {
        return legacyconnector.v1_7_10.net.minecraft.util.EnumFacing.getFront(metadata & 7);
    }

    /** The point just in front of the dispenser where items leave it. */
    public static legacyconnector.v1_7_10.net.minecraft.dispenser.IPosition getIPositionFromBlockSource(legacyconnector.v1_7_10.net.minecraft.dispenser.IBlockSource source) {
        var facing = getFacing(source.getBlockMetadata());
        return new legacyconnector.v1_7_10.net.minecraft.dispenser.PositionImpl(source.getX() + 0.7D * facing.getFrontOffsetX(),
                source.getY() + 0.7D * facing.getFrontOffsetY(), source.getZ() + 0.7D * facing.getFrontOffsetZ());
    }

    public static legacyconnector.v1_7_10.net.minecraft.util.EnumFacing getFacingDirection(int meta) {
        return legacyconnector.v1_7_10.net.minecraft.util.EnumFacing.getFront(meta & 7);
    }

    /** Faces away from a solid neighbour (south without one), whatever metadata the block was written with. The game's own blocks: World.setBlock. */
    @Override
    public void onBlockAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world.isRemote || mcc$games()) return;
        var facing = org.kylebeep.legacyconnector.core.LegacyFrontFacing.fromWalls(side ->
                world.getBlock(x + side.getStepX(), y, z + side.getStepZ()).mcc$turnsFronts());
        world.setBlockMetadataWithNotify(x, y, z, facing.get3DDataValue(), 2);
    }

    // ------------------------------------------------------------------ a mod's dispenser: the game's own is the modern block

    protected Random field_149942_b = new Random();
    protected IIcon field_149944_M, field_149945_N, field_149946_O;

    @Override
    public int tickRate(World world) {
        return 4;
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        if (mcc$games() || field_149944_M == null) return super.getIcon(side, meta);
        int front = meta & 7;
        if (side == front) return front == 0 || front == 1 ? field_149946_O : field_149945_N;
        return front == 0 || front == 1 || side == 0 || side == 1 ? field_149944_M : blockIcon;
    }

    @Override
    public void registerBlockIcons(IIconRegister register) {
        if (mcc$games()) {
            super.registerBlockIcons(register);
            return;
        }
        blockIcon = register.registerIcon("furnace_side");
        field_149944_M = register.registerIcon("furnace_top");
        field_149945_N = register.registerIcon(getTextureName() + "_front_horizontal");
        field_149946_O = register.registerIcon(getTextureName() + "_front_vertical");
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (mcc$games()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof TileEntityDispenser tile) player.func_146102_a(tile);
        return true;
    }

    /** Dispenses one item of a random filled slot. */
    protected void func_149941_e(World world, int x, int y, int z) {
        BlockSourceImpl source = new BlockSourceImpl(world, x, y, z);
        if (!(source.getBlockTileEntity() instanceof TileEntityDispenser tile)) return;
        int slot = tile.func_146017_i();
        if (slot < 0) {
            world.playAuxSFX(1001, x, y, z, 0);
            return;
        }
        ItemStack stack = tile.getStackInSlot(slot);
        IBehaviorDispenseItem behavior = func_149940_a(stack);
        if (behavior == IBehaviorDispenseItem.itemDispenseBehaviorProvider) return;
        ItemStack left = behavior.dispense(source, stack);
        tile.setInventorySlotContents(slot, left == null || left.mcc$count() == 0 ? null : left);
    }

    /** What the dispenser does with this stack. */
    protected IBehaviorDispenseItem func_149940_a(ItemStack stack) {
        return (IBehaviorDispenseItem) dispenseBehaviorRegistry.getObject(stack.getItem());
    }

    /** Power here or above dispenses once; metadata bit 8 remembers it until the power is gone. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$games()) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z) || world.isBlockIndirectlyGettingPowered(x, y + 1, z);
        int meta = world.getBlockMetadata(x, y, z);
        boolean was = (meta & 8) != 0;
        if (powered && !was) {
            world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
            world.setBlockMetadataWithNotify(x, y, z, meta | 8, 4);
        } else if (!powered && was) {
            world.setBlockMetadataWithNotify(x, y, z, meta & -9, 4);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (mcc$games()) super.updateTick(world, x, y, z, random);
        else if (!world.isRemote) func_149941_e(world, x, y, z);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        TileEntity own = super.createNewTileEntity(world, meta); // an older mod's factory without the metadata
        return own != null || mcc$games() ? own : new TileEntityDispenser();
    }

    /** Spills the contents, in piles of 10 to 30. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (!mcc$games() && world.getTileEntity(x, y, z) instanceof TileEntityDispenser tile) {
            for (int slot = 0; slot < tile.getSizeInventory(); ++slot) {
                ItemStack stack = tile.getStackInSlot(slot);
                if (stack == null) continue;
                float dx = field_149942_b.nextFloat() * 0.8F + 0.1F, dy = field_149942_b.nextFloat() * 0.8F + 0.1F, dz = field_149942_b.nextFloat() * 0.8F + 0.1F;
                while (stack.mcc$count() > 0) {
                    int count = Math.min(field_149942_b.nextInt(21) + 10, stack.mcc$count());
                    stack.mcc$setCount(stack.mcc$count() - count);
                    ItemStack pile = new ItemStack(stack.getItem(), count, stack.getItemDamage());
                    if (stack.hasTagCompound()) pile.setTagCompound((NBTTagCompound) stack.getTagCompound().copy());
                    EntityItem item = new EntityItem(world, x + dx, y + dy, z + dz, pile);
                    Entity.mcc$set$motionX(item, (float) field_149942_b.nextGaussian() * 0.05F);
                    Entity.mcc$set$motionY(item, (float) field_149942_b.nextGaussian() * 0.05F + 0.2F);
                    Entity.mcc$set$motionZ(item, (float) field_149942_b.nextGaussian() * 0.05F);
                    world.spawnEntityInWorld(item);
                }
            }
            world.func_147453_f(x, y, z, block);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return !mcc$games() || super.hasComparatorInputOverride();
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        if (mcc$games()) return super.getComparatorInputOverride(world, x, y, z, side);
        return Container.calcRedstoneFromInventory(world.getTileEntity(x, y, z) instanceof IInventory inventory ? inventory : null);
    }

    /** Turns the front to the placer and hands a renamed item's name to the tile entity. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        world.setBlockMetadataWithNotify(x, y, z, BlockPistonBase.determineOrientation(world, x, y, z, placer), 2);
        if (stack != null && stack.hasDisplayName()
                && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDispenser tile) tile.func_146018_a(stack.getDisplayName());
    }
}
