package legacyconnector.v1_7_10.net.minecraft.block;

import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/**
 * Vanilla 1.7.10 stairs: look and properties come from the model block. Metadata bits 0-1 are the facing
 * (0 east, 1 west, 2 south, 3 north), bit 2 upside-down. Rendered with the modern stairs model.
 */
public class BlockStairs extends Block {
    public final Block field_150149_b;
    public final int field_150151_M;

    public BlockStairs(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        // 1.7.10 built each vanilla stair from its full block; mods read the pair back (stairs of a block, a stair's material)
        String[] model = mcc$vanillaModel(info.legacyName());
        this.field_150149_b = model == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.vanilla(model[0], Block.class);
        this.field_150151_M = model == null ? 0 : Integer.parseInt(model[1]);
    }

    /** The full block and metadata 1.7.10 built a vanilla stair from ({@code {name, meta}}), or null for a name that is no vanilla stair. */
    public static String[] mcc$vanillaModel(String legacyName) {
        String name = legacyName.substring(legacyName.indexOf(':') + 1);
        return switch (name) {
            case "oak_stairs" -> new String[] {"planks", "0"};
            case "spruce_stairs" -> new String[] {"planks", "1"};
            case "birch_stairs" -> new String[] {"planks", "2"};
            case "jungle_stairs" -> new String[] {"planks", "3"};
            case "acacia_stairs" -> new String[] {"planks", "4"};
            case "dark_oak_stairs" -> new String[] {"planks", "5"};
            case "stone_stairs" -> new String[] {"cobblestone", "0"};
            case "brick_stairs" -> new String[] {"brick_block", "0"};
            case "stone_brick_stairs" -> new String[] {"stonebrick", "0"};
            case "nether_brick_stairs" -> new String[] {"nether_brick", "0"};
            case "sandstone_stairs" -> new String[] {"sandstone", "0"};
            case "quartz_stairs" -> new String[] {"quartz_block", "0"};
            default -> null;
        };
    }

    protected BlockStairs(Block model, int modelMeta) {
        super(model == null ? null : model.getMaterial());
        this.field_150149_b = model;
        this.field_150151_M = modelMeta;
        if (model != null) {
            this.setHardness(model.mcc$hardness());
            // 1.7.10: setResistance(model.blockResistance / 3), so the stairs keep the model's resistance (it was a fifth of it)
            this.setResistance(model.blockResistance / 3.0F);
            this.setStepSound(model.stepSound);
        }
        this.setLightOpacity(255);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBlock);
        // not in 1.7.10's constructor (mods wrote it themselves): the modern light needs it to light the steps
        this.useNeighborBrightness = true;
    }

    @Override
    public IIcon getIcon(int side, int meta) {
        return field_150149_b == null || mcc$vanilla != null ? super.getIcon(side, meta) : field_150149_b.getIcon(side, field_150151_M);
    }

    // 1.7.10 stairs hand these to their model block (a mod's stairs of an ore, a soul sand or a machine block behave as it does). A vanilla
    // stair's model is a plain vanilla block and the stair itself acts natively, so its delegations only matter for resistance.

    /** The model block of a mod's stairs; null for vanilla stairs and stairs without a model. */
    public final Block mcc$modModel() {
        return mcc$vanilla == null ? field_150149_b : null;
    }

    @Override
    public float getExplosionResistance(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        return field_150149_b != null ? field_150149_b.getExplosionResistance(entity) : super.getExplosionResistance(entity);
    }

    @Override
    public void randomDisplayTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$modModel() != null) mcc$modModel().randomDisplayTick(world, x, y, z, random);
    }

    @Override
    public void onBlockClicked(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$modModel() != null) mcc$modModel().onBlockClicked(world, x, y, z, player);
    }

    @Override
    public void onBlockDestroyedByPlayer(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta) {
        if (mcc$modModel() != null) mcc$modModel().onBlockDestroyedByPlayer(world, x, y, z, meta);
    }

    @Override
    public int getMixedBrightnessForBlock(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return mcc$modModel() != null ? mcc$modModel().getMixedBrightnessForBlock(world, x, y, z) : super.getMixedBrightnessForBlock(world, x, y, z);
    }

    @Override
    public int getRenderBlockPass() {
        return mcc$modModel() != null ? mcc$modModel().getRenderBlockPass() : super.getRenderBlockPass();
    }

    @Override
    public int tickRate(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        return mcc$modModel() != null ? mcc$modModel().tickRate(world) : super.tickRate(world);
    }

    @Override
    public void velocityToAddToEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, legacyconnector.v1_7_10.net.minecraft.util.Vec3 velocity) {
        if (mcc$modModel() != null) mcc$modModel().velocityToAddToEntity(world, x, y, z, entity, velocity);
    }

    @Override
    public boolean isCollidable() {
        return mcc$modModel() != null ? mcc$modModel().isCollidable() : super.isCollidable();
    }

    @Override
    public boolean canCollideCheck(int meta, boolean includeLiquid) {
        return mcc$modModel() != null ? mcc$modModel().canCollideCheck(meta, includeLiquid) : super.canCollideCheck(meta, includeLiquid);
    }

    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$modModel() != null ? mcc$modModel().canPlaceBlockAt(world, x, y, z) : super.canPlaceBlockAt(world, x, y, z);
    }

    @Override
    public void onBlockAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$modModel() == null) {
            super.onBlockAdded(world, x, y, z);
            return;
        }
        onNeighborBlockChange(world, x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air);
        mcc$modModel().onBlockAdded(world, x, y, z);
    }

    @Override
    public void breakBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Block block, int meta) {
        if (mcc$modModel() != null) mcc$modModel().breakBlock(world, x, y, z, block, meta);
        else super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void onEntityWalking(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (mcc$modModel() != null) mcc$modModel().onEntityWalking(world, x, y, z, entity);
    }

    @Override
    public void updateTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$modModel() != null) mcc$modModel().updateTick(world, x, y, z, random);
        else super.updateTick(world, x, y, z, random);
    }

    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        // 1.7.10 passes side 0 and no hit position
        if (mcc$modModel() != null) return mcc$modModel().onBlockActivated(world, x, y, z, player, 0, 0.0F, 0.0F, 0.0F);
        return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
    }

    @Override
    public void onBlockDestroyedByExplosion(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion) {
        if (mcc$modModel() != null) mcc$modModel().onBlockDestroyedByExplosion(world, x, y, z, explosion);
        else super.onBlockDestroyedByExplosion(world, x, y, z, explosion);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.block.material.MapColor getMapColor(int meta) {
        return mcc$modModel() != null ? mcc$modModel().getMapColor(field_150151_M) : super.getMapColor(meta);
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public int getRenderType() {
        return 10;
    }

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        // icons come from the model block
    }

    /**
     * Vanilla 1.7.10: the stairs face away from the placing entity (metadata bits 0-1 from its yaw, keeping the upside-down bit that
     * {@link #onBlockPlaced} set). Without it every mod's stairs kept metadata 0 and faced east whichever way they were placed.
     */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (placer == null) return;
        int facing = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(
                legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(placer) * 4.0F / 360.0F + 0.5D) & 3;
        int upside = world.getBlockMetadata(x, y, z) & 4;
        int dir = switch (facing) {
            case 0 -> 2;
            case 1 -> 1;
            case 2 -> 3;
            default -> 0;
        };
        world.setBlockMetadataWithNotify(x, y, z, dir | upside, 2);
    }

    /** Vanilla 1.7.10: placed against a ceiling, or on the upper half of a side, the stairs are upside down (bit 2). */
    @Override
    public int onBlockPlaced(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
        return side != 0 && (side == 1 || !(hitY > 0.5D)) ? meta : meta | 4;
    }

    /**
     * Vanilla 1.7.10: the collision is the slab half plus the step (and the quarter of an inner corner), so entities walk up the stairs; the
     * inherited full cube had to be jumped onto.
     */
    @Override
    public void addCollisionBoxesToList(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB mask, java.util.List list, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        setBaseBounds(world, x, y, z);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        boolean full = func_150145_f(world, x, y, z);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        if (full && func_150144_g(world, x, y, z)) super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    public static boolean isBlockStairs(Block block) {
        return block instanceof BlockStairs;
    }

    /** The bounds of the stairs' slab half (upper half when bit 4 is set). */
    public void setBaseBounds(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if ((world.getBlockMetadata(x, y, z) & 4) != 0) setBlockBounds(0.0F, 0.5F, 0.0F, 1.0F, 1.0F, 1.0F);
        else setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
    }

    private boolean mcc$sameStairs(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int meta) {
        return isBlockStairs(world.getBlock(x, y, z)) && world.getBlockMetadata(x, y, z) == meta;
    }

    /**
     * Sets the bounds of the step (the half-height box on top of the slab), shortened where a neighbouring stair turns an outer
     * corner; false when it was shortened (the shape is then finished by the corner piece).
     */
    public boolean func_150145_f(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int dir = meta & 3;
        float y1 = 0.5F, y2 = 1.0F;
        if ((meta & 4) != 0) {
            y1 = 0.0F;
            y2 = 0.5F;
        }
        float x1 = 0.0F, x2 = 1.0F, z1 = 0.0F, z2 = 0.5F;
        boolean full = true;
        if (dir == 0) {
            x1 = 0.5F;
            z2 = 1.0F;
            Block b = world.getBlock(x + 1, y, z);
            int m = world.getBlockMetadata(x + 1, y, z);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                int d = m & 3;
                if (d == 3 && !mcc$sameStairs(world, x, y, z + 1, meta)) {
                    z2 = 0.5F;
                    full = false;
                } else if (d == 2 && !mcc$sameStairs(world, x, y, z - 1, meta)) {
                    z1 = 0.5F;
                    full = false;
                }
            }
        } else if (dir == 1) {
            x2 = 0.5F;
            z2 = 1.0F;
            Block b = world.getBlock(x - 1, y, z);
            int m = world.getBlockMetadata(x - 1, y, z);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                int d = m & 3;
                if (d == 3 && !mcc$sameStairs(world, x, y, z + 1, meta)) {
                    z2 = 0.5F;
                    full = false;
                } else if (d == 2 && !mcc$sameStairs(world, x, y, z - 1, meta)) {
                    z1 = 0.5F;
                    full = false;
                }
            }
        } else if (dir == 2) {
            z1 = 0.5F;
            z2 = 1.0F;
            Block b = world.getBlock(x, y, z + 1);
            int m = world.getBlockMetadata(x, y, z + 1);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                int d = m & 3;
                if (d == 1 && !mcc$sameStairs(world, x + 1, y, z, meta)) {
                    x2 = 0.5F;
                    full = false;
                } else if (d == 0 && !mcc$sameStairs(world, x - 1, y, z, meta)) {
                    x1 = 0.5F;
                    full = false;
                }
            }
        } else if (dir == 3) {
            Block b = world.getBlock(x, y, z - 1);
            int m = world.getBlockMetadata(x, y, z - 1);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                int d = m & 3;
                if (d == 1 && !mcc$sameStairs(world, x + 1, y, z, meta)) {
                    x2 = 0.5F;
                    full = false;
                } else if (d == 0 && !mcc$sameStairs(world, x - 1, y, z, meta)) {
                    x1 = 0.5F;
                    full = false;
                }
            }
        }
        setBlockBounds(x1, y1, z1, x2, y2, z2);
        return full;
    }

    /** Sets the bounds of the extra quarter step of an inner corner; false (bounds unchanged) when there is none. */
    public boolean func_150144_g(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int dir = meta & 3;
        float y1 = 0.5F, y2 = 1.0F;
        if ((meta & 4) != 0) {
            y1 = 0.0F;
            y2 = 0.5F;
        }
        float x1 = 0.0F, x2 = 0.5F, z1 = 0.5F, z2 = 1.0F;
        boolean corner = false;
        if (dir == 0) {
            Block b = world.getBlock(x - 1, y, z);
            int m = world.getBlockMetadata(x - 1, y, z);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                int d = m & 3;
                if (d == 3 && !mcc$sameStairs(world, x, y, z - 1, meta)) {
                    z1 = 0.0F;
                    z2 = 0.5F;
                    corner = true;
                } else if (d == 2 && !mcc$sameStairs(world, x, y, z + 1, meta)) {
                    z1 = 0.5F;
                    z2 = 1.0F;
                    corner = true;
                }
            }
        } else if (dir == 1) {
            Block b = world.getBlock(x + 1, y, z);
            int m = world.getBlockMetadata(x + 1, y, z);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                x1 = 0.5F;
                x2 = 1.0F;
                int d = m & 3;
                if (d == 3 && !mcc$sameStairs(world, x, y, z - 1, meta)) {
                    z1 = 0.0F;
                    z2 = 0.5F;
                    corner = true;
                } else if (d == 2 && !mcc$sameStairs(world, x, y, z + 1, meta)) {
                    z1 = 0.5F;
                    z2 = 1.0F;
                    corner = true;
                }
            }
        } else if (dir == 2) {
            Block b = world.getBlock(x, y, z - 1);
            int m = world.getBlockMetadata(x, y, z - 1);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                z1 = 0.0F;
                z2 = 0.5F;
                int d = m & 3;
                if (d == 1 && !mcc$sameStairs(world, x - 1, y, z, meta)) {
                    corner = true;
                } else if (d == 0 && !mcc$sameStairs(world, x + 1, y, z, meta)) {
                    x1 = 0.5F;
                    x2 = 1.0F;
                    corner = true;
                }
            }
        } else if (dir == 3) {
            Block b = world.getBlock(x, y, z + 1);
            int m = world.getBlockMetadata(x, y, z + 1);
            if (isBlockStairs(b) && (meta & 4) == (m & 4)) {
                int d = m & 3;
                if (d == 1 && !mcc$sameStairs(world, x - 1, y, z, meta)) {
                    corner = true;
                } else if (d == 0 && !mcc$sameStairs(world, x + 1, y, z, meta)) {
                    x1 = 0.5F;
                    x2 = 1.0F;
                    corner = true;
                }
            }
        }
        if (corner) setBlockBounds(x1, y1, z1, x2, y2, z2);
        return corner;
    }

    /** The two quarters of the upper (0-3) or lower half that stairs leave open, by direction and half ({@code field_150150_a}). */
    private static final int[][] MCC$OPEN = {{2, 6}, {3, 7}, {2, 3}, {6, 7}, {0, 4}, {1, 5}, {0, 1}, {4, 5}};

    /** A ray goes through the open corner: of the eighths of the block that are there, the hit nearest to the start. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition collisionRayTrace(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.util.Vec3 start, legacyconnector.v1_7_10.net.minecraft.util.Vec3 end) {
        if (mcc$vanilla != null) return super.collisionRayTrace(world, x, y, z, start, end);
        int meta = world.getBlockMetadata(x, y, z);
        int[] open = MCC$OPEN[(meta & 3) + ((meta & 4) == 4 ? 4 : 0)];
        var from = start.addVector(-x, -y, -z);
        var to = end.addVector(-x, -y, -z);
        legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition nearest = null;
        double farthest = 0.0D;
        for (int i = 0; i < 8; i++) {
            if (i == open[0] || i == open[1]) continue;
            double x1 = 0.5D * (i % 2), y1 = 0.5D * (i / 2 % 2), z1 = 0.5D * (i / 4 % 2);
            var hit = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x1, y1, z1, x1 + 0.5D, y1 + 0.5D, z1 + 0.5D).calculateIntercept(from, to);
            if (hit == null) continue;
            double toEnd = hit.hitVec.squareDistanceTo(to);
            if (toEnd > farthest) {
                nearest = hit;
                farthest = toEnd;
            }
        }
        return nearest == null ? null
                : new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(x, y, z, nearest.sideHit, nearest.hitVec.addVector(x, y, z));
    }
}
