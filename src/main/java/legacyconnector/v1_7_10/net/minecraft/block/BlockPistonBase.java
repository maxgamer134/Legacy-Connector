package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityPiston;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.Facing;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10 {@code BlockPistonBase}: the static piston rules mods call and what a mod's own piston inherits (it extends, pushes and pulls as in
 * 1.7.10, through the modern moving piston); the vanilla pistons themselves are the modern ones.
 */
public class BlockPistonBase extends legacyconnector.v1_7_10.net.minecraft.block.Block {
    /** Whether this is the sticky piston. */
    protected boolean isSticky;

    public BlockPistonBase(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        this.isSticky = info.legacyName().endsWith("sticky_piston");
    }

    protected BlockPistonBase(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    public BlockPistonBase(boolean p0) {
        this(Material.piston);
        this.isSticky = p0;
        setStepSound(soundTypePiston);
        setHardness(0.5F);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabRedstone);
    }

    // ------------------------------------------------------------------ a mod's own piston (the vanilla ones are the modern blocks)

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockPlacedBy")) return; // a mod's block running in a vanilla one
        world.setBlockMetadataWithNotify(x, y, z, determineOrientation(world, x, y, z, placer), 2);
        if (mcc$vanilla != null) super.onNeighborBlockChange(world, x, y, z, this); // the game's piston looks for power itself
        else if (!world.isRemote) updatePistonState(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) super.onNeighborBlockChange(world, x, y, z, neighbor);
        else if (!world.isRemote) updatePistonState(world, x, y, z);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (mcc$vanilla != null) super.onBlockAdded(world, x, y, z);
        else if (!world.isRemote && world.getTileEntity(x, y, z) == null) updatePistonState(world, x, y, z);
    }

    /** Extends or retracts (block event 0 or 1) when the power changed. */
    private void updatePistonState(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int facing = getPistonOrientation(meta);
        if (facing == 7) return;
        boolean powered = isIndirectlyPowered(world, x, y, z, facing);
        if (powered && !isExtended(meta)) {
            if (canExtend(world, x, y, z, facing)) world.addBlockEvent(x, y, z, this, 0, facing);
        } else if (!powered && isExtended(meta)) {
            world.setBlockMetadataWithNotify(x, y, z, facing, 2);
            world.addBlockEvent(x, y, z, this, 1, facing);
        }
    }

    /** Power from any side but the face, and from around the block above (1.7.10's quasi-connectivity). */
    private boolean isIndirectlyPowered(World world, int x, int y, int z, int facing) {
        return facing != 0 && world.getIndirectPowerOutput(x, y - 1, z, 0)
                || facing != 1 && world.getIndirectPowerOutput(x, y + 1, z, 1)
                || facing != 2 && world.getIndirectPowerOutput(x, y, z - 1, 2)
                || facing != 3 && world.getIndirectPowerOutput(x, y, z + 1, 3)
                || facing != 5 && world.getIndirectPowerOutput(x + 1, y, z, 5)
                || facing != 4 && world.getIndirectPowerOutput(x - 1, y, z, 4)
                || world.getIndirectPowerOutput(x, y, z, 0)
                || world.getIndirectPowerOutput(x, y + 2, z, 1)
                || world.getIndirectPowerOutput(x, y + 1, z - 1, 2)
                || world.getIndirectPowerOutput(x, y + 1, z + 1, 3)
                || world.getIndirectPowerOutput(x - 1, y + 1, z, 4)
                || world.getIndirectPowerOutput(x + 1, y + 1, z, 5);
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int facing) {
        if (mcc$vanilla != null) return super.onBlockEventReceived(world, x, y, z, id, facing);
        if (!world.isRemote) {
            boolean powered = isIndirectlyPowered(world, x, y, z, facing);
            if (powered && id == 1) {
                world.setBlockMetadataWithNotify(x, y, z, facing | 8, 2);
                return false;
            }
            if (!powered && id == 0) return false;
        }
        if (id == 0) {
            if (!tryExtend(world, x, y, z, facing)) return false;
            world.setBlockMetadataWithNotify(x, y, z, facing | 8, 2);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "tile.piston.out", 0.5F, world.rand.nextFloat() * 0.25F + 0.6F);
        } else if (id == 1) {
            retract(world, x, y, z, facing);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "tile.piston.in", 0.5F, world.rand.nextFloat() * 0.15F + 0.6F);
        }
        return true;
    }

    private void retract(World world, int x, int y, int z, int facing) {
        int dx = Facing.offsetsXForSide[facing], dy = Facing.offsetsYForSide[facing], dz = Facing.offsetsZForSide[facing];
        if (world.getTileEntity(x + dx, y + dy, z + dz) instanceof TileEntityPiston head) head.clearPistonTileEntity();
        world.setBlock(x, y, z, Blocks.piston_extension, facing, 3);
        world.setTileEntity(x, y, z, BlockPistonMoving.getTileEntity(this, facing, facing, false, true));
        if (!isSticky) {
            world.setBlockToAir(x + dx, y + dy, z + dz);
            return;
        }
        int px = x + dx * 2, py = y + dy * 2, pz = z + dz * 2;
        Block pulled = world.getBlock(px, py, pz);
        int meta = world.getBlockMetadata(px, py, pz);
        boolean stillMoving = false;
        if (pulled == Blocks.piston_extension && world.getTileEntity(px, py, pz) instanceof TileEntityPiston moving
                && moving.getPistonOrientation() == facing && moving.isExtending()) {
            // still on its way out: it ends there and is not pulled back
            Block carried = moving.getStoredBlockID();
            int carriedMeta = moving.getBlockMetadata();
            moving.clearPistonTileEntity();
            pulled = carried;
            meta = carriedMeta;
            stillMoving = true;
        }
        if (!stillMoving && pulled.getMaterial() != Material.air && canPushBlock(pulled, world, px, py, pz, false)
                && (pulled.getMobilityFlag() == 0 || pulled == Blocks.piston || pulled == Blocks.sticky_piston)) {
            world.setBlock(x + dx, y + dy, z + dz, Blocks.piston_extension, meta, 3);
            world.setTileEntity(x + dx, y + dy, z + dz, BlockPistonMoving.getTileEntity(pulled, meta, facing, false, false));
            world.setBlockToAir(px, py, pz);
        } else if (!stillMoving) {
            world.setBlockToAir(x + dx, y + dy, z + dz);
        }
    }

    /** An extended piston is a quarter shorter on its face. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        if (mcc$gamesOutline(world)) {
            super.setBlockBoundsBasedOnState(world, x, y, z);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (!isExtended(meta)) {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            return;
        }
        switch (getPistonOrientation(meta)) {
            case 0 -> setBlockBounds(0.0F, 0.25F, 0.0F, 1.0F, 1.0F, 1.0F);
            case 1 -> setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.75F, 1.0F);
            case 2 -> setBlockBounds(0.0F, 0.0F, 0.25F, 1.0F, 1.0F, 1.0F);
            case 3 -> setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.75F);
            case 4 -> setBlockBounds(0.25F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            case 5 -> setBlockBounds(0.0F, 0.0F, 0.0F, 0.75F, 1.0F, 1.0F);
            default -> { }
        }
    }

    @Override
    public void setBlockBoundsForItemRender() {
        if (mcc$vanilla != null) super.setBlockBoundsForItemRender();
        else setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Entities bump into the whole block, extended or not. */
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, java.util.List list, Entity entity) {
        if (mcc$vanilla == null) setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
    }

    /** 1.4.7: the constructor's tile is the head only; the open front, the back and the sides were tiles 110, 109 and 108 of the block's sheet. */
    private int mcc$tile147(int side, int meta) {
        int facing = getPistonOrientation(meta);
        if (facing > 5) return blockIndexInTexture;
        if (side == facing) {
            boolean whole = !isExtended(meta) && minX <= 0.0D && minY <= 0.0D && minZ <= 0.0D && maxX >= 1.0D && maxY >= 1.0D && maxZ >= 1.0D;
            return whole ? blockIndexInTexture : 110;
        }
        return side == (facing ^ 1) ? 109 : 108;
    }

    /** The face (the inner one while extended or drawn as a part), the back and the sides. */
    @Override
    public IIcon getIcon(int side, int meta) {
        if (mcc$vanilla == null && blockIndexInTexture >= 0) return mcc$sheetTile(mcc$tile147(side, meta) - blockIndexInTexture);
        if (mcc$vanilla != null || topIcon == null) return super.getIcon(side, meta);
        int facing = getPistonOrientation(meta);
        if (facing > 5) return topIcon;
        if (side == facing) {
            boolean whole = !isExtended(meta) && minX <= 0.0D && minY <= 0.0D && minZ <= 0.0D && maxX >= 1.0D && maxY >= 1.0D && maxZ >= 1.0D;
            return whole ? topIcon : innerTopIcon;
        }
        return side == Facing.oppositeSide[facing] ? bottomIcon : blockIcon;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        if (mcc$vanilla == null) setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    /** Whether the up to 12 blocks in front can move. The world's bottom layer and its top stop the push, as y 0 and the build height did. */
    private static boolean canExtend(World world, int x, int y, int z, int facing) {
        int bx = x + Facing.offsetsXForSide[facing], by = y + Facing.offsetsYForSide[facing], bz = z + Facing.offsetsZForSide[facing];
        for (int i = 0; i < 13; ++i) {
            if (by <= world.mcc$buildBottom() || by >= world.getHeight()) return false;
            Block block = world.getBlock(bx, by, bz);
            if (block.isAir(world, bx, by, bz)) break;
            if (!canPushBlock(block, world, bx, by, bz, true)) return false;
            if (block.getMobilityFlag() == 1) break;
            if (i == 12) return false;
            bx += Facing.offsetsXForSide[facing];
            by += Facing.offsetsYForSide[facing];
            bz += Facing.offsetsZForSide[facing];
        }
        return true;
    }

    /** {@code func_150079_i}: pushes the blocks in front one step and starts the head; false when they cannot move. */
    public boolean tryExtend(World world, int x, int y, int z, int facing) {
        int dx = Facing.offsetsXForSide[facing], dy = Facing.offsetsYForSide[facing], dz = Facing.offsetsZForSide[facing];
        int bx = x + dx, by = y + dy, bz = z + dz;
        for (int i = 0; i < 13; ++i) {
            if (by <= world.mcc$buildBottom() || by >= world.getHeight()) return false;
            Block block = world.getBlock(bx, by, bz);
            if (block.isAir(world, bx, by, bz)) break;
            if (!canPushBlock(block, world, bx, by, bz, true)) return false;
            if (block.getMobilityFlag() == 1) {
                // breaks: with its drops, a snow layer without
                block.dropBlockAsItemWithChance(world, bx, by, bz, world.getBlockMetadata(bx, by, bz), block instanceof BlockSnow ? -1.0F : 1.0F, 0);
                world.setBlockToAir(bx, by, bz);
                break;
            }
            if (i == 12) return false;
            bx += dx;
            by += dy;
            bz += dz;
        }
        int ex = bx, ey = by, ez = bz;
        Block[] moved = new Block[13];
        int count = 0;
        while (bx != x || by != y || bz != z) {
            int fx = bx - dx, fy = by - dy, fz = bz - dz;
            Block block = world.getBlock(fx, fy, fz);
            int meta = world.getBlockMetadata(fx, fy, fz);
            if (block == this && fx == x && fy == y && fz == z) {
                int head = facing | (isSticky ? 8 : 0);
                world.setBlock(bx, by, bz, Blocks.piston_extension, head, 4);
                world.setTileEntity(bx, by, bz, BlockPistonMoving.getTileEntity(Blocks.piston_head, head, facing, true, false));
            } else {
                world.setBlock(bx, by, bz, Blocks.piston_extension, meta, 4);
                world.setTileEntity(bx, by, bz, BlockPistonMoving.getTileEntity(block, meta, facing, true, false));
            }
            moved[count++] = block;
            bx = fx;
            by = fy;
            bz = fz;
        }
        count = 0;
        bx = ex;
        by = ey;
        bz = ez;
        while (bx != x || by != y || bz != z) {
            bx -= dx;
            by -= dy;
            bz -= dz;
            world.notifyBlocksOfNeighborChange(bx, by, bz, moved[count++]);
        }
        return true;
    }

    /** The facing (0-5) of a piston's metadata. */
    public static int getPistonOrientation(int meta) {
        return meta & 7;
    }

    /** 1.7.10's private rule for what a piston moves (mods ask it by reflection for their own pushing blocks). */
    private static boolean canPushBlock(legacyconnector.v1_7_10.net.minecraft.block.Block block,
            legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, boolean breaking) {
        if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.obsidian) return false;
        if (block != legacyconnector.v1_7_10.net.minecraft.init.Blocks.piston
                && block != legacyconnector.v1_7_10.net.minecraft.init.Blocks.sticky_piston) {
            if (block.getBlockHardness(world, x, y, z) == -1.0F || block.getMobilityFlag() == 2) return false;
            if (block.getMobilityFlag() == 1) return breaking;
        } else if (isExtended(world.getBlockMetadata(x, y, z))) {
            return false;
        }
        return !block.hasTileEntity(world.getBlockMetadata(x, y, z));
    }

    /** Whether a piston's metadata says it is extended. */
    public static boolean isExtended(int meta) {
        return (meta & 8) != 0;
    }

    public static int determineOrientation(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        if (Math.abs((float) legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(entity) - x) < 2.0F && Math.abs((float) legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(entity) - z) < 2.0F) {
            double eye = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(entity) + 1.82D - entity.yOffset;
            if (eye - y > 2.0D) return 1;
            if (y - eye > 0.0D) return 0;
        }
        int facing = (int) Math.floor(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(entity) * 4.0F / 360.0F + 0.5D) & 3;
        return facing == 0 ? 2 : facing == 1 ? 5 : facing == 2 ? 3 : facing == 3 ? 4 : 0;
    }

    public legacyconnector.v1_7_10.net.minecraft.util.IIcon topIcon, bottomIcon, innerTopIcon;

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        blockIcon = register.registerIcon("piston_side");
        topIcon = register.registerIcon(isSticky ? "piston_top_sticky" : "piston_top_normal");
        innerTopIcon = register.registerIcon("piston_inner");
        bottomIcon = register.registerIcon("piston_bottom");
    }

    /** The piston textures by name ("piston_side", "piston_top_normal", "piston_top_sticky", "piston_inner"). */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon getPistonBaseIcon(String name) {
        legacyconnector.v1_7_10.net.minecraft.util.IIcon icon = switch (name) {
            case "piston_side" -> legacyconnector.v1_7_10.net.minecraft.init.Blocks.piston.blockIcon;
            case "piston_top_normal" -> legacyconnector.v1_7_10.net.minecraft.init.Blocks.piston.topIcon;
            case "piston_top_sticky" -> legacyconnector.v1_7_10.net.minecraft.init.Blocks.sticky_piston.topIcon;
            case "piston_inner" -> legacyconnector.v1_7_10.net.minecraft.init.Blocks.piston.innerTopIcon;
            default -> null;
        };
        if (icon != null) return icon;
        return switch (name) {
            case "piston_side", "piston_top_normal", "piston_top_sticky", "piston_inner" -> mcc$vanillaIcon(name);
            default -> null;
        };
    }

    /** The icon of the piston head's face. */
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getPistonExtensionTexture() {
        return topIcon != null ? topIcon : mcc$vanillaIcon(isSticky ? "piston_top_sticky" : "piston_top_normal");
    }

    public void func_150070_b(float x1, float y1, float z1, float x2, float y2, float z2) {
        setBlockBounds(x1, y1, z1, x2, y2, z2);
    }

    /** Whether this is the sticky kind, for the 1.4.7 facade. */
    public boolean mcc$sticky() {
        return isSticky;
    }
}
