package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * Generated shell of the 1.7.10 class {@code net.minecraft.block.BlockChest}: correct type hierarchy for {@code instanceof} checks and
 * subclassing, legacy constructors, inherited default behaviour. Vanilla-specific logic is not ported yet.
 * Regenerate with tools/gen_vanilla_shims.py; replace with a hand-written class to add behaviour.
 */
public class BlockChest extends legacyconnector.v1_7_10.net.minecraft.block.BlockContainer {
    public BlockChest(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        this.chestType = "minecraft:trapped_chest".equals(info.legacyName()) ? 1 : 0;
    }

    protected BlockChest(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    /**
     * 1.7.10 {@code BlockChest.chestType}: the chest type the constructor got (0 chest, 1 trapped chest). Mods with chest
     * families pass their own numbers and read them back (a wood-chest family passes 200 + wood and indexes its type table
     * with it; without the field the item renderer read 0 and threw).
     */
    public int chestType;

    /** As 1.7.10: a wooden chest of the given type, in the decorations tab, one pixel in from the sides and 14 pixels tall. */
    protected BlockChest(int type) {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood, type);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
        setBlockBounds(0.0625F, 0.0F, 0.0625F, 0.9375F, 0.875F, 0.9375F);
    }

    private BlockChest(legacyconnector.v1_7_10.net.minecraft.block.material.Material material, int type) {
        super(material);
        this.chestType = type;
    }

    /**
     * {@code func_149954_e} (MCP {@code initMetadata}): sets the orientation metadata (2 north, 3 south, 4 west, 5 east) of a chest from its
     * neighbours: a chest next to another chest of this block turns the way that one faces, otherwise it turns away from an opaque neighbour.
     * Server side only. A vanilla chest's facing is a modern block state set when it is placed, so the vanilla block has nothing to do here.
     */
    public void initMetadata(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (world.isRemote || mcc$vanilla != null) return;
        var north = world.getBlock(x, y, z - 1);
        var south = world.getBlock(x, y, z + 1);
        var west = world.getBlock(x - 1, y, z);
        var east = world.getBlock(x + 1, y, z);
        int facing;
        if (north != this && south != this) {
            if (west != this && east != this) {
                facing = 3;
                if (north.mcc$turnsFronts() && !south.mcc$turnsFronts()) facing = 3;
                if (south.mcc$turnsFronts() && !north.mcc$turnsFronts()) facing = 2;
                if (west.mcc$turnsFronts() && !east.mcc$turnsFronts()) facing = 5;
                if (east.mcc$turnsFronts() && !west.mcc$turnsFronts()) facing = 4;
            } else {
                int dx = west == this ? -1 : 1;
                var northBeside = world.getBlock(x + dx, y, z - 1);
                var southBeside = world.getBlock(x + dx, y, z + 1);
                facing = 3;
                if (world.getBlockMetadata(x + dx, y, z) == 2) facing = 2;
                if ((north.mcc$turnsFronts() || northBeside.mcc$turnsFronts()) && !south.mcc$turnsFronts() && !southBeside.mcc$turnsFronts()) facing = 3;
                if ((south.mcc$turnsFronts() || southBeside.mcc$turnsFronts()) && !north.mcc$turnsFronts() && !northBeside.mcc$turnsFronts()) facing = 2;
            }
        } else {
            int dz = north == this ? -1 : 1;
            var westBeside = world.getBlock(x - 1, y, z + dz);
            var eastBeside = world.getBlock(x + 1, y, z + dz);
            facing = 5;
            if (world.getBlockMetadata(x, y, z + dz) == 4) facing = 4;
            if ((west.mcc$turnsFronts() || westBeside.mcc$turnsFronts()) && !east.mcc$turnsFronts() && !eastBeside.mcc$turnsFronts()) facing = 5;
            if ((east.mcc$turnsFronts() || eastBeside.mcc$turnsFronts()) && !west.mcc$turnsFronts() && !westBeside.mcc$turnsFronts()) facing = 4;
        }
        world.setBlockMetadataWithNotify(x, y, z, facing, 3);
    }

    /** Whether a sitting cat (ocelot) lies on top of the chest, which blocks opening it. */
    public static boolean isOcelotBlockingChest(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        for (Object o : world.getEntitiesWithinAABB(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot.class,
                legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x, y + 1, z, x + 1, y + 2, z + 1))) {
            if (o instanceof legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot cat && cat.isSitting()) return true;
        }
        return false;
    }

    /**
     * {@code func_149951_m}: the inventory a player opening the chest sees: the whole double chest, or null when the chest is blocked
     * (a solid block above it). A vanilla chest answers with the modern chest's combined container.
     */
    public legacyconnector.v1_7_10.net.minecraft.inventory.IInventory getInventory(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        var level = world.mcc$liveLevel();
        if (mcc$vanilla != null && level != null) {
            var pos = new net.minecraft.core.BlockPos(x, y, z);
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock chest)) return null;
            var container = net.minecraft.world.level.block.ChestBlock.getContainer(chest, state, level, pos, false);
            return container == null ? null : new org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInventoryTile(container);
        }
        if (!(world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.inventory.IInventory own)) return null;
        var down = legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.DOWN;
        if (world.isSideSolid(x, y + 1, z, down) || isOcelotBlockingChest(world, x, y, z)) return null;
        int[][] sides = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : sides) {
            if (world.getBlock(x + d[0], y, z + d[1]) == this
                    && (world.isSideSolid(x + d[0], y + 1, z + d[1], down) || isOcelotBlockingChest(world, x + d[0], y, z + d[1]))) return null;
        }
        legacyconnector.v1_7_10.net.minecraft.inventory.IInventory inventory = own;
        for (int[] d : sides) {
            if (world.getBlock(x + d[0], y, z + d[1]) != this
                    || !(world.getTileEntity(x + d[0], y, z + d[1]) instanceof legacyconnector.v1_7_10.net.minecraft.inventory.IInventory other)) continue;
            boolean first = d[0] < 0 || d[1] < 0;
            inventory = first ? new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryLargeChest("container.chestDouble", other, inventory)
                    : new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryLargeChest("container.chestDouble", inventory, other);
        }
        return inventory;
    }

    /** Orients the new chest and the chests of this block beside it. */
    @Override
    public void onBlockAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world.isRemote || mcc$vanilla != null) return;
        initMetadata(world, x, y, z);
        if (world.getBlock(x, y, z - 1) == this) initMetadata(world, x, y, z - 1);
        if (world.getBlock(x, y, z + 1) == this) initMetadata(world, x, y, z + 1);
        if (world.getBlock(x - 1, y, z) == this) initMetadata(world, x - 1, y, z);
        if (world.getBlock(x + 1, y, z) == this) initMetadata(world, x + 1, y, z);
    }

    /** Turns the front to the placer; beside another chest of this block both turn, and only when the pair can face that way. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        int facing = new int[] {2, 5, 3, 4}[(int) Math.floor(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(placer) * 4.0F / 360.0F + 0.5D) & 3];
        boolean north = world.getBlock(x, y, z - 1) == this, south = world.getBlock(x, y, z + 1) == this;
        boolean west = world.getBlock(x - 1, y, z) == this, east = world.getBlock(x + 1, y, z) == this;
        if (!north && !south && !west && !east) {
            world.setBlockMetadataWithNotify(x, y, z, facing, 3);
        } else {
            if ((north || south) && facing >= 4) {
                world.setBlockMetadataWithNotify(x, y, z + (north ? -1 : 1), facing, 3);
                world.setBlockMetadataWithNotify(x, y, z, facing, 3);
            }
            if ((west || east) && facing <= 3) {
                world.setBlockMetadataWithNotify(x + (west ? -1 : 1), y, z, facing, 3);
                world.setBlockMetadataWithNotify(x, y, z, facing, 3);
            }
        }
        if (stack != null && stack.hasDisplayName()
                && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest tile) tile.func_145976_a(stack.getDisplayName());
    }

    // ------------------------------------------------------------------ what a mod's chest inherits; the game's chests are asked in their modern blocks

    private boolean mcc$modChest() {
        return mcc$vanilla == null;
    }

    /** One pixel in from the sides, and up to the other half of a double chest. */
    @Override
    public void setBlockBoundsBasedOnState(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (!mcc$modChest()) super.setBlockBoundsBasedOnState(world, x, y, z);
        else if (world.getBlock(x, y, z - 1) == this) setBlockBounds(0.0625F, 0.0F, 0.0F, 0.9375F, 0.875F, 0.9375F);
        else if (world.getBlock(x, y, z + 1) == this) setBlockBounds(0.0625F, 0.0F, 0.0625F, 0.9375F, 0.875F, 1.0F);
        else if (world.getBlock(x - 1, y, z) == this) setBlockBounds(0.0F, 0.0F, 0.0625F, 0.9375F, 0.875F, 0.9375F);
        else if (world.getBlock(x + 1, y, z) == this) setBlockBounds(0.0625F, 0.0F, 0.0625F, 1.0F, 0.875F, 0.9375F);
        else setBlockBounds(0.0625F, 0.0F, 0.0625F, 0.9375F, 0.875F, 0.9375F);
    }

    private static final int[][] MCC$BESIDE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    /**
     * Beside at most one chest of this block, and not beside one that is double already; the game's own chest stands anywhere. What fills the place now is
     * not asked, as in the original (World.canPlaceEntityOnSide does that): a mod asks before it puts a chest in another block's place.
     */
    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (!mcc$modChest()) return true;
        int beside = 0;
        for (int[] d : MCC$BESIDE) if (world.getBlock(x + d[0], y, z + d[1]) == this) beside++;
        if (beside > 1) return false;
        for (int[] d : MCC$BESIDE) if (mcc$double(world, x + d[0], y, z + d[1])) return false;
        return true;
    }

    private boolean mcc$double(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) != this) return false;
        for (int[] d : MCC$BESIDE) if (world.getBlock(x + d[0], y, z + d[1]) == this) return true;
        return false;
    }

    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block neighbor) {
        super.onNeighborBlockChange(world, x, y, z, neighbor);
        if (mcc$modChest() && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest tile) tile.updateContainingBlockInfo();
    }

    /** Spills the contents, in piles of 10 to 30. */
    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta) {
        if (mcc$modChest() && world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest tile) {
            BlockHopper.mcc$spill(world, x, y, z, tile, mcc$rand);
            world.func_147453_f(x, y, z, block);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    private final java.util.Random mcc$rand = new java.util.Random();

    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (!mcc$modChest()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (world.isRemote) return true;
        var inventory = getInventory(world, x, y, z);
        if (inventory != null) player.displayGUIChest(inventory);
        return true;
    }

    /** A chest of type 1 is a trapped one: power for each player who looks into it. */
    @Override
    public boolean canProvidePower() {
        return mcc$modChest() ? chestType == 1 : super.canProvidePower();
    }

    @Override
    public int isProvidingWeakPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (!mcc$modChest()) return super.isProvidingWeakPower(world, x, y, z, side);
        if (!canProvidePower() || !(world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest tile)) return 0;
        return Math.max(0, Math.min(15, tile.numPlayersUsing));
    }

    @Override
    public int isProvidingStrongPower(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (!mcc$modChest()) return super.isProvidingStrongPower(world, x, y, z, side);
        return side == 1 ? isProvidingWeakPower(world, x, y, z, side) : 0;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return mcc$modChest() || super.hasComparatorInputOverride();
    }

    @Override
    public int getComparatorInputOverride(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side) {
        if (!mcc$modChest()) return super.getComparatorInputOverride(world, x, y, z, side);
        return legacyconnector.v1_7_10.net.minecraft.inventory.Container.calcRedstoneFromInventory(getInventory(world, x, y, z));
    }

    /** What its particles show. */
    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$modChest()) blockIcon = register.registerIcon("planks_oak");
        else super.registerBlockIcons(register);
    }
}
