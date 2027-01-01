package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.IconFlipped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/** A two-block-tall door (and the base of mods' doors). */
public class BlockDoor extends Block {
    public BlockDoor(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockDoor(Material material) {
        super(material);
    }

    /** 1.7.10's upper-half icons (plain, mirrored); null for the vanilla wrappers, which take vanilla's door textures. */
    private IIcon[] field_150017_a;
    /** 1.7.10's lower-half icons (plain, mirrored). */
    private IIcon[] field_150016_b;

    /** As 1.7.10: {@code <texture>_upper} and {@code <texture>_lower}, each also mirrored for the hinge side. */
    @Override
    public void registerBlockIcons(IIconRegister register) {
        field_150017_a = new IIcon[2];
        field_150016_b = new IIcon[2];
        field_150017_a[0] = register.registerIcon(getTextureName() + "_upper");
        field_150016_b[0] = register.registerIcon(getTextureName() + "_lower");
        field_150017_a[1] = new IconFlipped(field_150017_a[0], true, false);
        field_150016_b[1] = new IconFlipped(field_150016_b[0], true, false);
    }

    /**
     * 1.7.10 answered the lower half for every metadata; the upper half's metadata (bit 8) answers the upper icon here, so the
     * generated model of a placed upper half shows the right texture.
     */
    @Override
    public IIcon getIcon(int side, int meta) {
        if (field_150016_b == null) return super.getIcon(side, meta);
        return (meta & 8) != 0 && side > 1 ? field_150017_a[0] : field_150016_b[0];
    }

    /** 1.7.10's door faces: upper or lower half, mirrored by facing, open state and hinge side. */
    @Override
    public IIcon getIcon(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (field_150016_b == null) return super.getIcon(world, x, y, z, side);
        if (side == 0 || side == 1) return field_150016_b[0];
        int full = getFullMetadata(world, x, y, z);
        int facing = full & 3;
        boolean flip = false;
        if ((full & 4) != 0) {
            flip = facing == 0 && side == 2 || facing == 1 && side == 5 || facing == 2 && side == 3 || facing == 3 && side == 4;
        } else {
            flip = facing == 0 && side == 5 || facing == 1 && side == 3 || facing == 2 && side == 4 || facing == 3 && side == 2;
            if ((full & 16) != 0) flip = !flip;
        }
        return (full & 8) != 0 ? field_150017_a[flip ? 1 : 0] : field_150016_b[flip ? 1 : 0];
    }

    /** 1.7.10's name for {@link #getFullMetadata}. */
    public int func_150012_g(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return getFullMetadata(world, x, y, z);
    }

    /** Opens or closes the door (the lower half's open bit; either half may be named: a mob names the upper one). */
    public void func_150014_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, boolean open) {
        var other = mcc$newDoor(world, world.getBlock(x, y, z), x, y, z);
        if (other != null) {
            org.kylebeep.legacyconnector.core.NewDoors.setOpen(world.mcc$liveLevel(), new net.minecraft.core.BlockPos(x, y, z), other, open);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (func_150015_f(world, x, y, z) == open) return;
        int lowerY = (meta & 8) != 0 ? y - 1 : y;
        int lower = world.getBlockMetadata(x, lowerY, z);
        world.setBlockMetadataWithNotify(x, lowerY, z, open ? lower | 4 : lower & ~4, 2);
        world.markBlockRangeForRenderUpdate(x, lowerY, z, x, y, z);
        world.playAuxSFXAtEntity(null, 1003, x, y, z, 0);
    }

    /** Whether the door is open, from the metadata of its lower half (either half may be asked). */
    public boolean func_150015_f(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return (getFullMetadata(world, x, y, z) & 4) != 0;
    }

    // ------------------------------------------------------------------ 1.7.10's door behaviour, for mods' doors
    // A mod's door extends this class and overrides little more than its icons and drops (#674: Extrabiomes XL's doors were full 1x1x2
    // blocks that never opened). The vanilla doors keep the modern block's behaviour (mcc$vanilla set): the base class answers for them.

    private boolean mcc$modDoor() {
        return mcc$vanilla == null;
    }

    @Override
    public boolean isOpaqueCube() {
        return mcc$modDoor() ? false : super.isOpaqueCube();
    }

    @Override
    public boolean renderAsNormalBlock() {
        return mcc$modDoor() ? false : super.renderAsNormalBlock();
    }

    @Override
    public int getRenderType() {
        return mcc$modDoor() ? 7 : super.getRenderType();
    }

    @Override
    public boolean getBlocksMovement(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return mcc$modDoor() ? (getFullMetadata(world, x, y, z) & 4) != 0 : super.getBlocksMovement(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (mcc$gamesOutline(world)) super.setBlockBoundsBasedOnState(world, x, y, z);
        else func_150011_b(getFullMetadata(world, x, y, z));
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getSelectedBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world,
            int x, int y, int z) {
        if (mcc$modDoor()) setBlockBoundsBasedOnState(world, x, y, z);
        return super.getSelectedBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world,
            int x, int y, int z) {
        if (mcc$modDoor()) setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    /** The facing (0-3) of the door at the position. */
    public int func_150013_e(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return getFullMetadata(world, x, y, z) & 3;
    }

    /** 1.7.10's bounds for a full metadata: a 3/16 slab on the side the facing, open bit and hinge pick. */
    private void func_150011_b(int full) {
        float f = 0.1875F;
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 2.0F, 1.0F);
        int facing = full & 3;
        boolean open = (full & 4) != 0;
        boolean right = (full & 16) != 0;
        if (facing == 0) {
            if (open) {
                if (!right) setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, f);
                else setBlockBounds(0.0F, 0.0F, 1.0F - f, 1.0F, 1.0F, 1.0F);
            } else {
                setBlockBounds(0.0F, 0.0F, 0.0F, f, 1.0F, 1.0F);
            }
        } else if (facing == 1) {
            if (open) {
                if (!right) setBlockBounds(1.0F - f, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
                else setBlockBounds(0.0F, 0.0F, 0.0F, f, 1.0F, 1.0F);
            } else {
                setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, f);
            }
        } else if (facing == 2) {
            if (open) {
                if (!right) setBlockBounds(0.0F, 0.0F, 1.0F - f, 1.0F, 1.0F, 1.0F);
                else setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, f);
            } else {
                setBlockBounds(1.0F - f, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            }
        } else if (facing == 3) {
            if (open) {
                if (!right) setBlockBounds(0.0F, 0.0F, 0.0F, f, 1.0F, 1.0F);
                else setBlockBounds(1.0F - f, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            } else {
                setBlockBounds(0.0F, 0.0F, 1.0F - f, 1.0F, 1.0F, 1.0F);
            }
        }
    }

    /** Right-click opens or closes a wooden door (both halves follow the lower one); an iron door only opens by redstone. */
    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (!mcc$modDoor()) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        if (blockMaterial == Material.iron) return false; // 1.7.10: lets the held item act instead
        int full = getFullMetadata(world, x, y, z);
        int lower = (full & 7) ^ 4;
        if ((full & 8) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, lower, 2);
            world.markBlockRangeForRenderUpdate(x, y, z, x, y, z);
        } else {
            world.setBlockMetadataWithNotify(x, y - 1, z, lower, 2);
            world.markBlockRangeForRenderUpdate(x, y - 1, z, x, y, z);
        }
        world.playAuxSFXAtEntity(player, 1003, x, y, z, 0);
        return true;
    }

    /** A half without its other half, or a lower half without ground, breaks; redstone power opens and closes the door. */
    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block neighbor) {
        if (!mcc$modDoor()) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) == 0) {
            boolean broken = false;
            if (world.getBlock(x, y + 1, z) != this) {
                world.setBlockToAir(x, y, z);
                broken = true;
            }
            if (!legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)) {
                world.setBlockToAir(x, y, z);
                broken = true;
                if (world.getBlock(x, y + 1, z) == this) world.setBlockToAir(x, y + 1, z);
            }
            if (broken) {
                if (!world.isRemote) dropBlockAsItem(world, x, y, z, meta, 0);
            } else {
                boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z) || world.isBlockIndirectlyGettingPowered(x, y + 1, z);
                if ((powered || neighbor.canProvidePower()) && neighbor != this) func_150014_a(world, x, y, z, powered);
            }
        } else {
            if (world.getBlock(x, y - 1, z) != this) world.setBlockToAir(x, y, z);
            if (neighbor != this) onNeighborBlockChange(world, x, y - 1, z, neighbor);
        }
    }

    /** Placed only below the height limit, on solid ground, with room for both halves. */
    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (!mcc$modDoor()) return super.canPlaceBlockAt(world, x, y, z);
        return y < world.getHeight() - 1 && legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)
                && super.canPlaceBlockAt(world, x, y, z) && super.canPlaceBlockAt(world, x, y + 1, z);
    }

    @Override
    public int getMobilityFlag() {
        return mcc$modDoor() ? 1 : super.getMobilityFlag();
    }

    /** A player in creative mode breaking the upper half also removes the lower one (no drop). */
    @Override
    public void onBlockHarvested(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockHarvested")) return; // a mod's block running in a vanilla one: the game removes the other half itself
        if (player != null && legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities) && (meta & 8) != 0 && world.getBlock(x, y - 1, z) == this) {
            world.setBlockToAir(x, y - 1, z);
        }
        super.onBlockHarvested(world, x, y, z, meta, player);
    }

    /** The state of a door 1.7.10 did not have (spruce, a modern mod's) that a hand opens, read as a plain {@code block}; null for every other block. */
    private static net.minecraft.world.level.block.state.BlockState mcc$newDoor(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, Block block, int x, int y, int z) {
        if (block == null || block.mcc$vanilla == null || block.mcc$vanilla.legacyId() >= 0) return null;
        return org.kylebeep.legacyconnector.core.NewDoors.of(world.mcc$modernState(x, y, z), 175);
    }

    private static int mcc$metadata(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        var other = mcc$newDoor(world, world.getBlock(x, y, z), x, y, z);
        return other == null ? world.getBlockMetadata(x, y, z) : org.kylebeep.legacyconnector.core.NewDoors.metadata(other);
    }

    /**
     * Whether mobs take the block for the wooden door: 1.7.10's only one, or a door of another wood that came later. {@code Blocks.wooden_door} answers for
     * those too ({@link #getFullMetadata}, {@link #func_150014_a}).
     */
    public static boolean mcc$isWoodenDoor(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, Block block, int x, int y, int z) {
        return block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.wooden_door || mcc$newDoor(world, block, x, y, z) != null;
    }

    /** The lower half's facing and open bits, plus bit 8 for the upper half and bit 16 for a right-hinged door (as 1.7.10 combined both halves). */
    public int getFullMetadata(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        int meta = mcc$metadata(world, x, y, z);
        boolean upper = (meta & 8) != 0;
        int lower = upper ? mcc$metadata(world, x, y - 1, z) : meta;
        int top = upper ? meta : mcc$metadata(world, x, y + 1, z);
        return (lower & 7) | (upper ? 8 : 0) | ((top & 1) != 0 ? 16 : 0);
    }

    /** The lower half drops the door item; a door of a mod that names none drops the game's, iron or wood by its material. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        if (!mcc$modDoor()) return super.getItemDropped(meta, random, fortune);
        return (meta & 8) != 0 ? null : mcc$doorItem();
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$modDoor() ? mcc$doorItem() : super.getItem(world, x, y, z);
    }

    private legacyconnector.v1_7_10.net.minecraft.item.Item mcc$doorItem() {
        return blockMaterial == Material.iron ? legacyconnector.v1_7_10.net.minecraft.init.Items.iron_door : legacyconnector.v1_7_10.net.minecraft.init.Items.wooden_door;
    }

    /** The box follows the metadata before the ray is tried on it. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition collisionRayTrace(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.util.Vec3 start, legacyconnector.v1_7_10.net.minecraft.util.Vec3 end) {
        if (mcc$vanilla == null) setBlockBoundsBasedOnState(world, x, y, z);
        return super.collisionRayTrace(world, x, y, z, start, end);
    }
}
