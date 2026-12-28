package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 TNT minecart (a view ignites and counts down as the modern one). */
public class EntityMinecartTNT extends EntityMinecart {
    public EntityMinecartTNT(World world) {
        super(world);
    }

    public EntityMinecartTNT(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    protected EntityMinecartTNT(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getDefaultDisplayTile() {
        return legacyconnector.v1_12_2.net.minecraft.init.Blocks.TNT.getDefaultState();
    }

    @Override
    public Type getType() {
        return Type.TNT;
    }

    /** 1.12's countdown field (a hosted cart counts it itself; a view reads the modern cart's fuse). */

    public static int mcc$get$minecartTNTFuse(EntityMinecartTNT c) {
        return c.getFuseTicks();
    }

    public static void mcc$set$minecartTNTFuse(EntityMinecartTNT c, int v) {
        c.mcc$fuse = v;
    }

    private int mcc$fuse = -1;

    public void ignite() {
        if (mcc$entity instanceof net.minecraft.world.entity.vehicle.minecart.MinecartTNT t && !mcc$hosted()) t.primeFuse();
        else {
            mcc$fuse = 80;
            World world = mcc$get$world(this);
            if (world == null || world.isRemote) return;
            world.setEntityState(this, (byte) 10); // the clients light theirs
            if (!isSilent()) {
                world.playSound(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_TNT_PRIMED,
                        legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS, 1.0F, 1.0F);
            }
        }
    }

    public int getFuseTicks() {
        if (mcc$entity instanceof net.minecraft.world.entity.vehicle.minecart.MinecartTNT t && !mcc$hosted()) return t.getFuse();
        return mcc$fuse;
    }

    public boolean isIgnited() {
        if (mcc$entity instanceof net.minecraft.world.entity.vehicle.minecart.MinecartTNT t && !mcc$hosted()) return t.isPrimed();
        return mcc$fuse > -1;
    }

    /** 1.12: a lit cart does not resist on or under a rail. */
    @Override
    public float getExplosionResistance(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return !isIgnited() || !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(state)
                && !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(world, pos.up()) ? super.getExplosionResistance(explosion, world, pos, state) : 0.0F;
    }

    /** 1.12: a lit cart leaves rails (and the block under one) standing. */
    @Override
    public boolean canExplosionDestroyBlock(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, float power) {
        return !isIgnited() || !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(state)
                && !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(world, pos.up()) ? super.canExplosionDestroyBlock(explosion, world, pos, state, power) : false;
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$cart() != null && mcc$ownTag(tag)) return;
        tag.setInteger("TNTFuse", getFuseTicks());
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$cart() != null && mcc$ownTag(tag)) return;
        if (!tag.hasKey("TNTFuse", 99)) return;
        mcc$fuse = tag.getInteger("TNTFuse");
        if (mcc$cart() != null) mcc$readKept(tag, "TNTFuse");
    }

    // ------------------------------------------------------------------ a mod's TNT cart: 1.12.2's own fuse

    private double mcc$speedSquared(legacyconnector.v1_12_2.net.minecraft.entity.Entity e) {
        return mcc$get$motionX(e) * mcc$get$motionX(e) + mcc$get$motionZ(e) * mcc$get$motionZ(e);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$cart() != null) return;
        if (mcc$fuse > 0) {
            --mcc$fuse;
            mcc$get$world(this).spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SMOKE_NORMAL, mcc$get$posX(this),
                    mcc$get$posY(this) + 0.5D, mcc$get$posZ(this), 0.0D, 0.0D, 0.0D);
        } else if (mcc$fuse == 0) {
            explodeCart(mcc$speedSquared(this));
        }
        if (mcc$get$collidedHorizontally(this)) {
            double speed = mcc$speedSquared(this);
            if (speed >= 0.009999999776482582D) explodeCart(speed);
        }
    }

    /** A burning arrow sets it off. */
    @Override
    public boolean attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        if (mcc$cart() == null && source != null && source.getImmediateSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow arrow
                && arrow.isBurning()) {
            explodeCart(mcc$speedSquared(arrow) + mcc$get$motionY(arrow) * mcc$get$motionY(arrow));
        }
        return super.attackEntityFrom(source, amount);
    }

    /** Fire, an explosion or a hard bump light it instead of breaking it. */
    @Override
    public void killMinecart(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        if (mcc$cart() != null) {
            super.killMinecart(source);
            return;
        }
        boolean explosion = source != null && source.isExplosion();
        if (source != null && source.isFireDamage() || explosion || mcc$speedSquared(this) >= 0.009999999776482582D) {
            if (mcc$fuse < 0) {
                ignite();
                mcc$fuse = rand.nextInt(20) + rand.nextInt(20);
            }
            return;
        }
        super.killMinecart(source);
        if (mcc$get$world(this).getGameRules().getBoolean("doEntityDrops")) {
            entityDropItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.TNT, 1), 0.0F);
        }
    }

    /** The faster it rolled, the harder it blows. */
    protected void explodeCart(double speedSquared) {
        World world = mcc$get$world(this);
        if (world == null || world.isRemote) return;
        double speed = Math.min(Math.sqrt(speedSquared), 5.0D);
        world.createExplosion(this, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), (float) (4.0D + rand.nextDouble() * 1.5D * speed), true);
        setDead();
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
        if (mcc$cart() == null && distance >= 3.0F) {
            float f = distance / 10.0F;
            explodeCart(f * f);
        }
        super.fall(distance, damageMultiplier);
    }

    @Override
    public void onActivatorRailPass(int x, int y, int z, boolean receivingPower) {
        if (mcc$cart() != null) super.onActivatorRailPass(x, y, z, receivingPower);
        else if (receivingPower && mcc$fuse < 0) ignite();
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (id == 10 && mcc$cart() == null) ignite();
        else super.handleStatusUpdate(id);
    }
}
