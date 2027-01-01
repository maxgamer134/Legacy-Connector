package legacyconnector.v1_12_2.net.minecraft.entity;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 hanging entity (paintings, item frames, mods' wall decorations): hangs on the block face at {@link #hangingPosition} facing
 * {@link #facingDirection}. A view reads the modern hanging entity; a mod's subclass places its own box, checks every 100 ticks that
 * its wall is still there and breaks (dropping itself) otherwise, verbatim 1.12.
 */
public abstract class EntityHanging extends Entity {
    private int tickCounter1;
    @Deprecated
    public BlockPos hangingPosition;
    @Deprecated
    public EnumFacing facingDirection;
    private BlockPos mcc$hangingPosition;
    private EnumFacing mcc$facing;

    public EntityHanging(World world) {
        super(world);
        mcc$kindSize(0.5F, 0.5F);
    }

    public EntityHanging(World world, BlockPos pos) {
        this(world);
        mcc$hangingPosition = pos;
    }

    protected EntityHanging(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.decoration.HangingEntity mcc$hanging() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.decoration.HangingEntity h ? h : null;
    }

    public static BlockPos mcc$get$hangingPosition(EntityHanging e) {
        return e.mcc$base$getHangingPosition();
    }

    public static void mcc$set$hangingPosition(EntityHanging e, BlockPos v) {
        e.mcc$hangingPosition = v;
    }

    public static EnumFacing mcc$get$facingDirection(EntityHanging e) {
        var h = e.mcc$hanging();
        return h != null ? EnumFacing.mcc$of(h.getDirection()) : e.mcc$facing;
    }

    public static void mcc$set$facingDirection(EntityHanging e, EnumFacing v) {
        e.mcc$facing = v;
    }

    /** Moves an entity a mod made (not yet in the world) through its saved data: position and facing of the modern hanging entity. */
    protected final void mcc$placeModern(BlockPos pos, EnumFacing facing) {
        var h = mcc$hanging();
        if (h == null || h.isAddedToLevel() || pos == null || facing == null) return;
        var tag = new net.minecraft.nbt.CompoundTag();
        h.saveWithoutId(tag);
        // The entity is read back against its own position (HangingEntity.readAdditionalSaveData rejects a wall more than 16 blocks away
        // and logs "Block-attached entity at invalid position"): a new entity sits at the origin, so move it to the wall first.
        var posTag = new net.minecraft.nbt.ListTag();
        posTag.add(net.minecraft.nbt.DoubleTag.valueOf(pos.getX() + 0.5D));
        posTag.add(net.minecraft.nbt.DoubleTag.valueOf(pos.getY() + 0.5D));
        posTag.add(net.minecraft.nbt.DoubleTag.valueOf(pos.getZ() + 0.5D));
        tag.put("Pos", posTag);
        tag.putInt("TileX", pos.getX());
        tag.putInt("TileY", pos.getY());
        tag.putInt("TileZ", pos.getZ());
        if (h instanceof net.minecraft.world.entity.decoration.ItemFrame) tag.putByte("Facing", (byte) facing.mcc$modern().get3DDataValue());
        else tag.putByte("facing", (byte) facing.mcc$modern().get2DDataValue());
        h.load(tag);
    }

    @Override
    protected void entityInit() {
    }

    /** Faces the entity and sets its box (horizontal facings only for 1.12's base class). */
    protected void updateFacingWithBoundingBox(EnumFacing facing) {
        if (facing == null) return;
        mcc$facing = facing;
        mcc$set$rotationYaw(this, facing.getHorizontalIndex() * 90);
        mcc$set$prevRotationYaw(this, mcc$get$rotationYaw(this));
        updateBoundingBox();
        mcc$placeModern(mcc$hangingPosition, facing);
    }

    protected void updateBoundingBox() {
        if (mcc$facing == null || mcc$hanging() != null) return;
        BlockPos at = mcc$base$getHangingPosition();
        double x = at.getX() + 0.5D;
        double y = at.getY() + 0.5D;
        double z = at.getZ() + 0.5D;
        double offsetW = offs(getWidthPixels());
        double offsetH = offs(getHeightPixels());
        x -= mcc$facing.getXOffset() * 0.46875D;
        z -= mcc$facing.getZOffset() * 0.46875D;
        y += offsetH;
        EnumFacing ccw = mcc$facing.rotateYCCW();
        x += offsetW * ccw.getXOffset();
        z += offsetW * ccw.getZOffset();
        super.setPosition(x, y, z); // not this class's: the block stays the one given, also for a picture centred on the edge of two blocks
        double w = getWidthPixels();
        double h = getHeightPixels();
        double d = getWidthPixels();
        if (mcc$facing.getAxis() == EnumFacing.Axis.Z) d = 1.0D;
        else w = 1.0D;
        w /= 32.0D;
        h /= 32.0D;
        d /= 32.0D;
        setEntityBoundingBox(new AxisAlignedBB(x - w, y - h, z - d, x + w, y + h, z + d));
    }

    /** The box last given, as seen from where the entity is; kept when the game moves the host or measures it anew (a client does both after the spawn). */
    private AxisAlignedBB mcc$hung;

    @Override
    public void setEntityBoundingBox(AxisAlignedBB box) {
        if (box != null && mcc$entity != null && mcc$hosted()) mcc$hung = box.offset(-mcc$entity.getX(), -mcc$entity.getY(), -mcc$entity.getZ());
        super.setEntityBoundingBox(box);
    }

    /** The box of an entity that hangs with its middle at this place, or null before it has one of its own. */
    public final AxisAlignedBB mcc$hungAt(double x, double y, double z) {
        return mcc$hung == null ? null : mcc$hung.offset(x, y, z);
    }

    private double offs(int pixels) {
        return pixels % 32 == 0 ? 0.5D : 0.0D;
    }

    /** 1.12: placing a hanging entity somewhere hangs it on the block there. */
    @Override
    public void setPosition(double x, double y, double z) {
        super.setPosition(x, y, z);
        mcc$movedTo(x, y, z);
    }

    @Override
    public void setLocationAndAngles(double x, double y, double z, float yaw, float pitch) {
        super.setLocationAndAngles(x, y, z, yaw, pitch);
        mcc$movedTo(x, y, z);
    }

    private void mcc$movedTo(double x, double y, double z) {
        if (mcc$hanging() != null) return;
        mcc$hangingPosition = new BlockPos(x, y, z);
        updateBoundingBox();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted() || mcc$entity == null || mcc$entity.level().isClientSide()) return;
        if (tickCounter1++ == 100 && !mcc$get$isDead(this)) {
            tickCounter1 = 0;
            if (!onValidSurface()) {
                setDead();
                onBroken(null);
            }
        }
    }

    /** The wall behind is solid over the whole width and height and no other hanging entity overlaps (1.12). */
    public boolean onValidSurface() {
        var h = mcc$hanging();
        // a modern entity in the world asks itself; one a mod just made (Twilight Forest's tower wings, while their chunk generates) is checked here
        // against the world the mod gave it: the modern check reads the real level, which from a generator thread waits on chunks that wait for it
        if (h != null && h.isAddedToLevel()) return h.survives();
        var m = mcc$entity;
        if (m == null || mcc$facing == null) return true;
        BlockPos at = mcc$hangingPosition != null ? mcc$hangingPosition : mcc$base$getHangingPosition();
        var given = mcc$get$world(this);
        net.minecraft.world.level.LevelAccessor level = given == null ? null : given.mcc$access();
        if (level == null) level = m.level();
        if (!level.noCollision(m)) return false;
        int w = Math.max(1, getWidthPixels() / 16);
        int hh = Math.max(1, getHeightPixels() / 16);
        BlockPos behind = at.offset(mcc$facing.getOpposite());
        EnumFacing ccw = mcc$facing.rotateYCCW();
        for (int i = 0; i < w; ++i) {
            for (int j = 0; j < hh; ++j) {
                int dx = (w - 1) / -2;
                int dy = (hh - 1) / -2;
                BlockPos p = behind.offset(ccw, i + dx).up(j + dy);
                var state = level.getBlockState(p.mcc$modern());
                if (given != null && state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
                    // a mod's block is asked as 1.12.2 asked it
                    if (!mcc$holds(given.getBlockState(p), given, p, mcc$facing)) return false;
                } else if (!state.isSolid() && !net.minecraft.world.level.block.DiodeBlock.isDiode(state)) {
                    return false;
                }
            }
        }
        for (var other : level.getEntities(m, m.getBoundingBox(), e -> e instanceof net.minecraft.world.entity.decoration.HangingEntity
                || org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(e) instanceof EntityHanging)) {
            return false;
        }
        return true;
    }

    /** 1.12.2's test of one block behind: its side holds, or its material is solid, or it is a repeater or comparator. */
    static boolean mcc$holds(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos, EnumFacing facing) {
        return state.isSideSolid(world, pos, facing) || state.getMaterial().isSolid()
                || legacyconnector.v1_12_2.net.minecraft.block.BlockRedstoneDiode.isDiode(state);
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean hitByEntity(Entity attacker) {
        return attacker instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer p && attackEntityFrom(DamageSource.causePlayerDamage(p), 0.0F);
    }

    @Override
    public EnumFacing getHorizontalFacing() {
        EnumFacing f = mcc$get$facingDirection(this);
        return f == null ? super.getHorizontalFacing() : f;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        if (!mcc$get$isDead(this) && mcc$entity != null && !mcc$entity.level().isClientSide()) {
            setDead();
            markVelocityChanged();
            onBroken(source == null ? null : source.getTrueSource());
        }
        return true;
    }

    @Override
    public void move(MoverType type, double x, double y, double z) {
        if (!mcc$hosted()) {
            super.move(type, x, y, z);
            return;
        }
        if (mcc$entity != null && !mcc$entity.level().isClientSide() && !mcc$get$isDead(this) && x * x + y * y + z * z > 0.0D) {
            setDead();
            onBroken(null);
        }
    }

    @Override
    public void addVelocity(double x, double y, double z) {
        if (!mcc$hosted()) {
            super.addVelocity(x, y, z);
            return;
        }
        if (mcc$entity != null && !mcc$entity.level().isClientSide() && !mcc$get$isDead(this) && x * x + y * y + z * z > 0.0D) {
            setDead();
            onBroken(null);
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (mcc$hanging() != null) return;
        EnumFacing f = mcc$facing;
        tag.setByte("Facing", (byte) (f == null ? 0 : f.getHorizontalIndex()));
        BlockPos p = getHangingPosition();
        if (p != null) {
            tag.setInteger("TileX", p.getX());
            tag.setInteger("TileY", p.getY());
            tag.setInteger("TileZ", p.getZ());
        }
        if (mcc$entity == null && mcc$flat != null && f == EnumFacing.SOUTH) org.kylebeep.legacyconnector.core.OldHangings.saveFlat(tag.mcc$modern(), mcc$flat);
    }

    /** On the floor or the ceiling, for one of today's in a mod's own world: it faces south there, and turned another way it hangs as the mod says. */
    private net.minecraft.core.Direction mcc$flat;

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        if (mcc$hanging() != null) return;
        mcc$hangingPosition = new BlockPos(tag.getInteger("TileX"), tag.getInteger("TileY"), tag.getInteger("TileZ"));
        mcc$flat = org.kylebeep.legacyconnector.core.OldHangings.flat(tag.mcc$modern());
        var today = org.kylebeep.legacyconnector.core.OldHangings.today(tag.mcc$modern(), false);
        if (today != null) {
            updateFacingWithBoundingBox(EnumFacing.mcc$of(today.horizontal()));
            return;
        }
        updateFacingWithBoundingBox(EnumFacing.byHorizontalIndex(tag.getByte("Facing")));
    }

    public abstract int getWidthPixels();

    public abstract int getHeightPixels();

    public abstract void onBroken(Entity brokenEntity);

    public abstract void playPlaceSound();

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem entityDropItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, float offsetY) {
        var f = mcc$facing;
        if (f == null || !mcc$hosted()) return super.entityDropItem(stack, offsetY);
        double x = mcc$x() + f.getXOffset() * 0.15F;
        double z = mcc$z() + f.getZOffset() * 0.15F;
        var item = new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem(mcc$get$world(this), x, mcc$y() + offsetY, z, stack);
        item.setDefaultPickupDelay();
        mcc$get$world(this).spawnEntity(item);
        return item;
    }

    public BlockPos getHangingPosition() {
        return mcc$base$getHangingPosition();
    }

    /**
     * The value of {@link #getHangingPosition()}, for the phantom field accessor (mods override the getter to read the field). Never null: 1.12
     * kept the block up to date in setPosition, but on a client the game places the host itself, so a frame that was only sent to the client has
     * no block of its own yet and hangs on the one it is in. Renderers start with this block: without it a mod's item frame was not drawn.
     */
    private BlockPos mcc$base$getHangingPosition() {
        var h = mcc$hanging();
        if (h != null) return BlockPos.mcc$of(h.getPos());
        return mcc$hangingPosition != null ? mcc$hangingPosition : new BlockPos(mcc$x(), mcc$y(), mcc$z());
    }

    /** It places itself while it reads its data. */
    @Override
    protected boolean shouldSetPosAfterLoading() {
        return false;
    }

    /** It turns with the structure that holds it. */
    @Override
    public float getRotatedYaw(legacyconnector.v1_12_2.net.minecraft.util.Rotation rotation) {
        if (mcc$hanging() != null) return super.getRotatedYaw(rotation);
        EnumFacing f = mcc$facing;
        if (f != null && f.getAxis() != EnumFacing.Axis.Y) mcc$facing = rotation.rotate(f);
        float yaw = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.wrapDegrees(Entity.mcc$get$rotationYaw(this));
        return switch (rotation) {
            case CLOCKWISE_180 -> yaw + 180.0F;
            case COUNTERCLOCKWISE_90 -> yaw + 90.0F;
            case CLOCKWISE_90 -> yaw + 270.0F;
            default -> yaw;
        };
    }

    @Override
    public float getMirroredYaw(legacyconnector.v1_12_2.net.minecraft.util.Mirror mirror) {
        if (mcc$hanging() != null || mcc$facing == null) return super.getMirroredYaw(mirror);
        return getRotatedYaw(mirror.toRotation(mcc$facing));
    }

    /** Lightning does nothing to it. */
    @Override
    public void onStruckByLightning(legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt) {
    }
}
