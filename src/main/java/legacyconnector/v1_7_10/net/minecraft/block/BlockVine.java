package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.util.Direction;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * Vines: climbable, spread over solid blocks. As 1.7.10: the metadata bits are the sides the vine hangs on (1 south, 2 west,
 * 4 north, 8 east; 0 under a block), it has no collision box and its outline is a thin plate on those sides. Mods' vines inherit
 * this (Witchery's Spanish moss, drawn as a full cube while these were missing).
 */
public class BlockVine extends Block implements legacyconnector.v1_7_10.net.minecraftforge.common.IShearable {
    public BlockVine(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public BlockVine() {
        super(Material.vine);
        setTickRandomly(true);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
    }

    /** Forge: shears take the vine itself. */
    @Override
    public boolean isShearable(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item, IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
        java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> ret = new java.util.ArrayList<>();
        ret.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(this, 1, 0));
        return ret;
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float f = 0.0625F;
        int meta = world.getBlockMetadata(x, y, z);
        float x1 = 1.0F, y1 = 1.0F, z1 = 1.0F, x2 = 0.0F, y2 = 0.0F, z2 = 0.0F;
        boolean any = meta > 0;
        if ((meta & 2) != 0) {
            x2 = Math.max(x2, f);
            x1 = 0.0F;
            y1 = 0.0F;
            y2 = 1.0F;
            z1 = 0.0F;
            z2 = 1.0F;
        }
        if ((meta & 8) != 0) {
            x1 = Math.min(x1, 1.0F - f);
            x2 = 1.0F;
            y1 = 0.0F;
            y2 = 1.0F;
            z1 = 0.0F;
            z2 = 1.0F;
        }
        if ((meta & 4) != 0) {
            z2 = Math.max(z2, f);
            z1 = 0.0F;
            x1 = 0.0F;
            x2 = 1.0F;
            y1 = 0.0F;
            y2 = 1.0F;
        }
        if ((meta & 1) != 0) {
            z1 = Math.min(z1, 1.0F - f);
            z2 = 1.0F;
            x1 = 0.0F;
            x2 = 1.0F;
            y1 = 0.0F;
            y2 = 1.0F;
        }
        if (!any) {
            y1 = Math.min(y1, 1.0F - f);
            x1 = 0.0F;
            x2 = 1.0F;
            y2 = 1.0F;
            z1 = 0.0F;
            z2 = 1.0F;
        }
        setBlockBounds(x1, y1, z1, x2, y2, z2);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public boolean isLadder(IBlockAccess world, int x, int y, int z, EntityLivingBase entity) {
        return true;
    }

    /** Hangs on the block it was placed against (clicked face 2 -> bit 1, 3 -> 4, 4 -> 8, 5 -> 2), as 1.7.10. */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
        int bits = switch (side) {
            case 2 -> 1;
            case 3 -> 4;
            case 4 -> 8;
            case 5 -> 2;
            default -> 0;
        };
        return bits != 0 ? bits : meta;
    }

    /** 1.7.10 asked only for a free spot here; what it hangs on is asked with the side. */
    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return mcc$spotFree(world, x, y, z);
    }

    @Override
    public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
        // 1.7.10: against the block behind the clicked face (side 1 tests the block above, side 0 never holds)
        if (side == 0) return false;
        int ox = side == 4 ? 1 : side == 5 ? -1 : 0, oy = side == 1 ? 1 : 0, oz = side == 2 ? 1 : side == 3 ? -1 : 0;
        Block against = world.getBlock(x + ox, y + oy, z + oz);
        return against != null && func_150093_a(against);
    }

    @Override
    public int getBlockColor() {
        return legacyconnector.v1_7_10.net.minecraft.world.ColorizerFoliage.getFoliageColorBasic();
    }

    @Override
    public int getRenderColor(int meta) {
        return legacyconnector.v1_7_10.net.minecraft.world.ColorizerFoliage.getFoliageColorBasic();
    }

    @Override
    public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
        return world.mcc$blockTint(x, y, z, 1);
    }

    /** {@code func_150093_a}: whether a vine can hang on this block. A mod's vine answers for itself. */
    public boolean func_150093_a(Block block) {
        return block.renderAsNormalBlock() && block.getMaterial().blocksMovement();
    }

    /** Lets go of the sides without a block or a vine above that hangs on the same side; false when nothing holds the vine any more. */
    private boolean mcc$stays(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z), left = meta;
        for (int i = 0; i <= 3; i++) {
            int side = 1 << i;
            if ((meta & side) != 0 && !func_150093_a(world.getBlock(x + Direction.offsetX[i], y, z + Direction.offsetZ[i]))
                    && (world.getBlock(x, y + 1, z) != this || (world.getBlockMetadata(x, y + 1, z) & side) == 0)) {
                left &= ~side;
            }
        }
        if (left == 0 && !func_150093_a(world.getBlock(x, y + 1, z))) return false;
        if (left != meta) world.setBlockMetadataWithNotify(x, y, z, left, 2);
        return true;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        if (!world.isRemote && !mcc$stays(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    /** Spreading, as 1.7.10 (1.4.7 to 1.6.4 do the same): one tick in four, up, down or sideways, not sideways or up with five vines around. */
    @Override
    public void updateTick(World world, int x, int y, int z, java.util.Random random) {
        if (world.isRemote || world.rand.nextInt(4) != 0) return;
        int free = 5;
        boolean crowded = false;
        search:
        for (int i = x - 4; i <= x + 4; i++) {
            for (int j = z - 4; j <= z + 4; j++) {
                for (int k = y - 1; k <= y + 1; k++) {
                    if (world.getBlock(i, k, j) == this && --free <= 0) {
                        crowded = true;
                        break search;
                    }
                }
            }
        }
        int meta = world.getBlockMetadata(x, y, z);
        int side = world.rand.nextInt(6), dir = Direction.facingToDirection[side];
        if (side == 1 && y < 255 && world.isAirBlock(x, y + 1, z)) {
            if (crowded) return;
            int up = world.rand.nextInt(16) & meta;
            if (up > 0) {
                for (int i = 0; i <= 3; i++) {
                    if (!func_150093_a(world.getBlock(x + Direction.offsetX[i], y + 1, z + Direction.offsetZ[i]))) up &= ~(1 << i);
                }
                if (up > 0) world.setBlock(x, y + 1, z, this, up, 2);
            }
        } else if (side >= 2 && side <= 5 && (meta & 1 << dir) == 0) {
            if (crowded) return;
            int nx = x + Direction.offsetX[dir], nz = z + Direction.offsetZ[dir];
            Block next = world.getBlock(nx, y, nz);
            if (next.getMaterial() == Material.air) {
                int a = dir + 1 & 3, b = dir + 3 & 3;
                int ax = Direction.offsetX[a], az = Direction.offsetZ[a], bx = Direction.offsetX[b], bz = Direction.offsetZ[b];
                if ((meta & 1 << a) != 0 && func_150093_a(world.getBlock(nx + ax, y, nz + az))) {
                    world.setBlock(nx, y, nz, this, 1 << a, 2);
                } else if ((meta & 1 << b) != 0 && func_150093_a(world.getBlock(nx + bx, y, nz + bz))) {
                    world.setBlock(nx, y, nz, this, 1 << b, 2);
                } else if ((meta & 1 << a) != 0 && world.isAirBlock(nx + ax, y, nz + az) && func_150093_a(world.getBlock(x + ax, y, z + az))) {
                    world.setBlock(nx + ax, y, nz + az, this, 1 << (dir + 2 & 3), 2);
                } else if ((meta & 1 << b) != 0 && world.isAirBlock(nx + bx, y, nz + bz) && func_150093_a(world.getBlock(x + bx, y, z + bz))) {
                    world.setBlock(nx + bx, y, nz + bz, this, 1 << (dir + 2 & 3), 2);
                } else if (func_150093_a(world.getBlock(nx, y + 1, nz))) {
                    world.setBlock(nx, y, nz, this, 0, 2);
                }
            } else if (next.getMaterial().isOpaque() && next.renderAsNormalBlock()) {
                world.setBlockMetadataWithNotify(x, y, z, meta | 1 << dir, 2);
            }
        } else if (y > 1) {
            Block below = world.getBlock(x, y - 1, z);
            if (below.getMaterial() == Material.air) {
                int down = world.rand.nextInt(16) & meta;
                if (down > 0) world.setBlock(x, y - 1, z, this, down, 2);
            } else if (below == this) {
                int down = world.rand.nextInt(16) & meta, there = world.getBlockMetadata(x, y - 1, z);
                if (there != (there | down)) world.setBlockMetadataWithNotify(x, y - 1, z, there | down, 2);
            }
        }
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return null;
    }

    /** Nothing: only shears give the vine. */
    @Override
    public int quantityDropped(java.util.Random random) {
        return 0;
    }
}
