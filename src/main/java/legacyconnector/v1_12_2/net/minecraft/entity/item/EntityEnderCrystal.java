package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 end crystal: beam target and base plate over the modern crystal. */
public class EntityEnderCrystal extends legacyconnector.v1_12_2.net.minecraft.entity.Entity {
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<com.google.common.base.Optional<legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos>> BEAM_TARGET =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityEnderCrystal.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.OPTIONAL_BLOCK_POS, net.minecraft.world.entity.boss.enderdragon.EndCrystal.class,
                    (v, m) -> com.google.common.base.Optional.fromNullable(v.getBeamTarget()),
                    (v, m, value) -> v.setBeamTarget(value.orNull()));
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> SHOW_BOTTOM =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityEnderCrystal.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.boss.enderdragon.EndCrystal.class, "DATA_SHOW_BOTTOM");

    /** Phantom: the spin counter (redirected to {@code mcc$get$innerRotation}). */
    @Deprecated
    public int innerRotation;
    private int mcc$local_innerRotation;

    public static int mcc$get$innerRotation(EntityEnderCrystal e) {
        var m = e.mcc$self();
        return m != null ? m.time : e.mcc$local_innerRotation;
    }

    public static void mcc$set$innerRotation(EntityEnderCrystal e, int v) {
        var m = e.mcc$self();
        if (m != null) m.time = v;
        else e.mcc$local_innerRotation = v;
    }

    public EntityEnderCrystal(World world) {
        super(world);
        mcc$set$preventEntitySpawning(this, true);
        mcc$kindSize(2.0F, 2.0F);
        if (!mcc$existingNativeView()) mcc$set$innerRotation(this, rand.nextInt(100000));
    }

    public EntityEnderCrystal(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
    }

    protected EntityEnderCrystal(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.boss.enderdragon.EndCrystal mcc$self() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal m ? m : null;
    }

    @Override
    protected void entityInit() {
        dataManager.register(BEAM_TARGET, com.google.common.base.Optional.absent());
        dataManager.register(SHOW_BOTTOM, true);
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    /** A mod's crystal spins, and in the End keeps the fire under it burning. */
    @Override
    public void onUpdate() {
        if (!mcc$hosted()) {
            super.onUpdate();
            return;
        }
        mcc$set$prevPosX(this, mcc$get$posX(this));
        mcc$set$prevPosY(this, mcc$get$posY(this));
        mcc$set$prevPosZ(this, mcc$get$posZ(this));
        mcc$local_innerRotation++;
        World world = mcc$get$world(this);
        if (world.isRemote || !(World.mcc$get$provider(world) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldProviderEnd)) return;
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this);
        if (world.getBlockState(at).getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.FIRE) {
            world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.FIRE.getDefaultState());
        }
    }

    /** Any hit but the dragon's blows a mod's crystal up; an explosion only takes it away. */
    @Override
    public boolean attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source) || source.getTrueSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon) return false;
        World world = mcc$get$world(this);
        if (!mcc$get$isDead(this) && !world.isRemote) {
            setDead();
            if (!source.isExplosion()) world.createExplosion(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), 6.0F, true);
        }
        return true;
    }

    /** One with a beam is drawn from any distance. */
    @Override
    public boolean isInRangeToRenderDist(double distance) {
        return super.isInRangeToRenderDist(distance) || getBeamTarget() != null;
    }

    public void setBeamTarget(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        var m = mcc$self();
        if (m != null) m.setBeamTarget(pos == null ? null : pos.mcc$modern());
        else dataManager.set(BEAM_TARGET, com.google.common.base.Optional.fromNullable(pos));
    }

    public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getBeamTarget() {
        var m = mcc$self();
        if (m != null) return m.getBeamTarget() == null ? null : legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(m.getBeamTarget());
        return dataManager.get(BEAM_TARGET).orNull();
    }

    public void setShowBottom(boolean show) {
        var m = mcc$self();
        if (m != null) m.setShowBottom(show);
        else dataManager.set(SHOW_BOTTOM, show);
    }

    public boolean shouldShowBottom() {
        var m = mcc$self();
        return m != null ? m.showsBottom() : dataManager.get(SHOW_BOTTOM);
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        if (getBeamTarget() != null) tag.setTag("BeamTarget", legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.createPosTag(getBeamTarget()));
        tag.setBoolean("ShowBottom", shouldShowBottom());
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        if (tag.hasKey("BeamTarget", 10)) setBeamTarget(legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.getPosFromTag(tag.getCompoundTag("BeamTarget")));
        if (tag.hasKey("ShowBottom", 1)) setShowBottom(tag.getBoolean("ShowBottom"));
    }
}
