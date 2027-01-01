package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * 1.12.2 falling block. {@code new EntityFallingBlock(world, x, y, z, state)} is a modern falling block of that state (it falls, lands
 * and drops as the modern one); its fields (fall time, drop, hurting, tile entity data) read and write the modern entity. A mod's
 * subclass is hosted: it falls, lands, drops and hurts by 1.12.2's rules here.
 */
public class EntityFallingBlock extends Entity {
    protected static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos> ORIGIN = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(6,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BLOCK_POS, EntityFallingBlock.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN,
            e -> e.getOrigin(),
            (e, pos) -> e.setOrigin(pos));

    @Deprecated
    public int fallTime;
    @Deprecated
    public boolean shouldDropItem;
    @Deprecated
    public NBTTagCompound tileEntityData;
    @Deprecated
    public IBlockState fallTile;
    private IBlockState mcc$fallTile;
    private int mcc$fallTime;
    private boolean mcc$shouldDropItem = true;
    private NBTTagCompound mcc$tileEntityData;
    private boolean mcc$hurtEntities;
    private BlockPos mcc$origin = BlockPos.ORIGIN;

    public EntityFallingBlock(World world) {
        super(world);
    }

    public EntityFallingBlock(World world, double x, double y, double z, IBlockState state) {
        super(world);
        mcc$fallTile = state;
        mcc$set$preventEntitySpawning(this, true);
        mcc$kindSize(0.98F, 0.98F);
        setPosition(x, y + (1.0F - mcc$get$height(this)) / 2.0F, z);
        mcc$set$motionX(this, 0.0D);
        mcc$set$motionY(this, 0.0D);
        mcc$set$motionZ(this, 0.0D);
        mcc$set$prevPosX(this, x);
        mcc$set$prevPosY(this, y);
        mcc$set$prevPosZ(this, z);
        setOrigin(new BlockPos(mcc$x(), mcc$y(), mcc$z()));
        mcc$applyState(state);
    }

    protected EntityFallingBlock(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private net.minecraft.world.entity.item.FallingBlockEntity mcc$falling() {
        return mcc$entity instanceof net.minecraft.world.entity.item.FallingBlockEntity f ? f : null;
    }

    /** Gives the modern falling block its state (through its saved data: the modern entity has no setter). */
    private void mcc$applyState(IBlockState state) {
        var f = mcc$falling();
        if (f == null || state == null) return;
        var tag = new net.minecraft.nbt.CompoundTag();
        f.saveWithoutId(tag);
        tag.put("BlockState", net.minecraft.nbt.NbtUtils.writeBlockState(StatesBridge1122.toModern(state)));
        f.load(tag);
    }

    public static IBlockState mcc$get$fallTile(EntityFallingBlock e) {
        // not through getBlock(): subclasses override it to return fallTile (TerraFirmaCraft), which recursed forever
        return e.mcc$fallingState();
    }

    public static void mcc$set$fallTile(EntityFallingBlock e, IBlockState v) {
        e.mcc$fallTile = v;
        e.mcc$applyState(v);
    }

    public static int mcc$get$fallTime(EntityFallingBlock e) {
        var f = e.mcc$falling();
        return f != null ? f.time : e.mcc$fallTime;
    }

    public static void mcc$set$fallTime(EntityFallingBlock e, int v) {
        var f = e.mcc$falling();
        if (f != null) f.time = v;
        e.mcc$fallTime = v;
    }

    public static boolean mcc$get$shouldDropItem(EntityFallingBlock e) {
        var f = e.mcc$falling();
        return f != null ? f.dropItem : e.mcc$shouldDropItem;
    }

    public static void mcc$set$shouldDropItem(EntityFallingBlock e, boolean v) {
        var f = e.mcc$falling();
        if (f != null) f.dropItem = v;
        e.mcc$shouldDropItem = v;
    }

    public static NBTTagCompound mcc$get$tileEntityData(EntityFallingBlock e) {
        var f = e.mcc$falling();
        if (f != null) return f.blockData == null ? null : new NBTTagCompound(f.blockData);
        return e.mcc$tileEntityData;
    }

    public static void mcc$set$tileEntityData(EntityFallingBlock e, NBTTagCompound v) {
        var f = e.mcc$falling();
        if (f != null) f.blockData = v == null ? null : v.mcc$modern().copy();
        e.mcc$tileEntityData = v;
    }

    /** Phantom fields: {@link #mcc$get$hurtEntities}, {@link #mcc$get$fallHurtMax}, {@link #mcc$get$fallHurtAmount}. */
    @Deprecated
    private boolean hurtEntities;
    @Deprecated
    private int fallHurtMax;
    @Deprecated
    private float fallHurtAmount;
    private int mcc$fallHurtMax = 40;
    private float mcc$fallHurtAmount = 2.0F;

    /** hurtEntities: whether the block damages what it lands on (anvils). */
    public static boolean mcc$get$hurtEntities(EntityFallingBlock e) {
        var f = e.mcc$falling();
        return f != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.fallingHurts(f) : e.mcc$hurtEntities;
    }

    public static void mcc$set$hurtEntities(EntityFallingBlock e, boolean v) {
        var f = e.mcc$falling();
        if (f != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setFallingHurts(f, v);
        e.mcc$hurtEntities = v;
    }

    /** fallHurtMax: the most damage a landing deals. */
    public static int mcc$get$fallHurtMax(EntityFallingBlock e) {
        var f = e.mcc$falling();
        return f != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.fallDamageMax(f) : e.mcc$fallHurtMax;
    }

    public static void mcc$set$fallHurtMax(EntityFallingBlock e, int v) {
        var f = e.mcc$falling();
        if (f != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setFallDamageMax(f, v);
        e.mcc$fallHurtMax = v;
    }

    /** fallHurtAmount: the damage per block fallen. */
    public static float mcc$get$fallHurtAmount(EntityFallingBlock e) {
        var f = e.mcc$falling();
        return f != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.fallDamagePerDistance(f) : e.mcc$fallHurtAmount;
    }

    public static void mcc$set$fallHurtAmount(EntityFallingBlock e, float v) {
        var f = e.mcc$falling();
        if (f != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setFallDamagePerDistance(f, v);
        e.mcc$fallHurtAmount = v;
    }

    public void setHurtEntities(boolean hurt) {
        mcc$hurtEntities = hurt;
        var f = mcc$falling();
        if (f != null && hurt) f.setHurtsEntities(2.0F, 40);
    }

    public void setOrigin(BlockPos pos) {
        mcc$origin = pos;
        var f = mcc$falling();
        if (f != null && pos != null) f.setStartPos(pos.mcc$modern());
    }

    public BlockPos getOrigin() {
        var f = mcc$falling();
        return f != null ? BlockPos.mcc$of(f.getStartPos()) : mcc$origin;
    }

    public IBlockState getBlock() {
        return mcc$fallingState();
    }

    private IBlockState mcc$fallingState() {
        var f = mcc$falling();
        return f != null ? StatesBridge1122.toLegacy(f.getBlockState()) : mcc$fallTile;
    }

    public World getWorldObj() {
        return mcc$get$world(this);
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    protected void entityInit() {
    }

    @Override
    public void onUpdate() {
        if (!mcc$hosted() || mcc$falling() != null) {
            super.onUpdate();
            return;
        }
        World world = mcc$get$world(this);
        boolean client = mcc$entity.level().isClientSide();
        IBlockState tile = mcc$fallTile;
        if (tile == null || tile.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) {
            // the client learns the block from the mod's own spawn data, if it sends it
            if (!client) setDead();
            return;
        }
        var block = tile.getBlock();
        mcc$set$prevPosX(this, mcc$x());
        mcc$set$prevPosY(this, mcc$y());
        mcc$set$prevPosZ(this, mcc$z());
        if (mcc$fallTime++ == 0) {
            BlockPos start = new BlockPos(mcc$x(), mcc$y(), mcc$z());
            if (world.getBlockState(start).getBlock() == block) {
                world.setBlockToAir(start);
            } else if (!client) {
                setDead();
                return;
            }
        }
        if (!hasNoGravity()) mcc$set$motionY(this, mcc$get$motionY(this) - 0.03999999910593033D);
        move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        if (!client && !mcc$get$isDead(this)) {
            BlockPos here = new BlockPos(mcc$x(), mcc$y(), mcc$z());
            boolean drops = mcc$shouldDropItem && world.getGameRules().getBoolean("doEntityDrops");
            if (!mcc$get$onGround(this)) {
                var level = mcc$entity.level();
                boolean outside = here.getY() < level.getMinBuildHeight() + 1 || here.getY() > level.getMaxBuildHeight();
                if (mcc$fallTime > 100 && outside || mcc$fallTime > 600) {
                    if (drops) mcc$dropBlock(tile);
                    setDead();
                }
            } else {
                IBlockState hit = world.getBlockState(here);
                BlockPos under = new BlockPos(mcc$x(), mcc$y() - 0.009999999776482582D, mcc$z());
                if (world.isAirBlock(under) && legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.canFallThrough(world.getBlockState(under))) {
                    mcc$set$onGround(this, false);
                    return;
                }
                mcc$set$motionX(this, mcc$get$motionX(this) * 0.699999988079071D);
                mcc$set$motionZ(this, mcc$get$motionZ(this) * 0.699999988079071D);
                mcc$set$motionY(this, mcc$get$motionY(this) * -0.5D);
                if (hit.getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.PISTON_EXTENSION) {
                    setDead();
                    if (world.mayPlace(block, here, true, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, null)
                            && !legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.canFallThrough(world.getBlockState(here.down()))
                            && world.setBlockState(here, tile, 3)) {
                        if (block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFalling falling) falling.onEndFalling(world, here, tile, hit);
                        mcc$landTile(world, here, tile);
                    } else if (drops) {
                        mcc$dropBlock(tile);
                    }
                }
            }
        }
        mcc$set$motionX(this, mcc$get$motionX(this) * 0.9800000190734863D);
        mcc$set$motionY(this, mcc$get$motionY(this) * 0.9800000190734863D);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * 0.9800000190734863D);
    }

    private void mcc$dropBlock(IBlockState tile) {
        entityDropItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(tile.getBlock(), 1, tile.getBlock().damageDropped(tile)), 0.0F);
    }

    /** The carried tile entity data goes into the landed block's tile entity. */
    private void mcc$landTile(World world, BlockPos here, IBlockState tile) {
        if (mcc$tileEntityData == null || !tile.getBlock().hasTileEntity(tile)) return;
        var te = world.getTileEntity(here);
        if (te == null) return;
        NBTTagCompound tag = te.writeToNBT(new NBTTagCompound());
        for (Object key : mcc$tileEntityData.getKeySet()) {
            String k = (String) key;
            if (!k.equals("x") && !k.equals("y") && !k.equals("z")) tag.setTag(k, mcc$tileEntityData.getTag(k).copy());
        }
        te.readFromNBT(tag);
        te.markDirty();
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
        if (!mcc$hosted() || mcc$falling() != null) {
            super.fall(distance, damageMultiplier);
            return;
        }
        if (!mcc$hurtEntities || mcc$fallTile == null) return;
        int blocks = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(distance - 1.0F);
        if (blocks <= 0) return;
        var source = mcc$fallTile.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.ANVIL
                ? legacyconnector.v1_12_2.net.minecraft.util.DamageSource.ANVIL : legacyconnector.v1_12_2.net.minecraft.util.DamageSource.FALLING_BLOCK;
        float damage = Math.min(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(blocks * mcc$fallHurtAmount), mcc$fallHurtMax);
        for (Object o : mcc$get$world(this).getEntitiesWithinAABBExcludingEntity(this, getEntityBoundingBox())) ((Entity) o).attackEntityFrom(source, damage);
    }

    @Override
    public boolean canBeCollidedWith() {
        return !mcc$get$isDead(this);
    }

    @Override
    public boolean ignoreItemEntityData() {
        return true;
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$falling() != null && mcc$ownTag(tag)) return;
        IBlockState state = getBlock();
        var block = state == null ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR : state.getBlock();
        var id = legacyconnector.v1_12_2.net.minecraft.block.Block.REGISTRY.getNameForObject(block);
        tag.setString("Block", id == null ? "" : id.toString());
        tag.setByte("Data", (byte) (state == null ? 0 : block.getMetaFromState(state)));
        tag.setInteger("Time", mcc$get$fallTime(this));
        tag.setBoolean("DropItem", mcc$get$shouldDropItem(this));
        tag.setBoolean("HurtEntities", mcc$get$hurtEntities(this));
        tag.setFloat("FallHurtAmount", mcc$get$fallHurtAmount(this));
        tag.setInteger("FallHurtMax", mcc$get$fallHurtMax(this));
        if (mcc$get$tileEntityData(this) != null) tag.setTag("TileEntityData", mcc$get$tileEntityData(this));
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$falling() != null && mcc$hasRead(tag, "Block", "BlockState")) return;
        int data = tag.getByte("Data") & 255;
        var block = tag.hasKey("Block", 8) ? legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(tag.getString("Block"))
                : legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(tag.hasKey("TileID", 99) ? tag.getInteger("TileID") : tag.getByte("Tile") & 255);
        // a block that is gone falls as sand, as air does
        if (block == null || block.getDefaultState().getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) mcc$set$fallTile(this, legacyconnector.v1_12_2.net.minecraft.init.Blocks.SAND.getDefaultState());
        else mcc$set$fallTile(this, block.getStateFromMeta(data));
        mcc$set$fallTime(this, tag.getInteger("Time"));
        if (tag.hasKey("HurtEntities", 99)) {
            mcc$set$hurtEntities(this, tag.getBoolean("HurtEntities"));
            // the layer's saves from before had no amounts
            if (tag.hasKey("FallHurtAmount") || !mcc$ownTag(tag)) {
                mcc$set$fallHurtAmount(this, tag.getFloat("FallHurtAmount"));
                mcc$set$fallHurtMax(this, tag.getInteger("FallHurtMax"));
            }
        } else if (block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.ANVIL) {
            mcc$set$hurtEntities(this, true);
        }
        if (tag.hasKey("DropItem", 99)) mcc$set$shouldDropItem(this, tag.getBoolean("DropItem"));
        if (tag.hasKey("TileEntityData", 10)) mcc$set$tileEntityData(this, tag.getCompoundTag("TileEntityData"));
    }

    @Override
    public boolean canBeAttackedWithItem() {
        return false;
    }

    @Override
    public boolean canRenderOnFire() {
        return false;
    }
}
