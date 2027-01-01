package legacyconnector.v1_12_2.net.minecraft.entity.passive;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/**
 * 1.12.2 bat (hangs upside down; a view reads the modern bat). It flies from random point to random point near itself and hangs under solid
 * blocks until a player comes close; mods' bats extend it and rely on that flight.
 */
public class EntityBat extends EntityAmbientCreature {
    /** The point it flies to. */
    private BlockPos spawnPosition;

    public EntityBat(World world) {
        super(world);
        mcc$kindSize(0.5F, 0.9F);
        if (!mcc$existingNativeView()) setIsBatHanging(true);
    }

    protected EntityBat(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.ambient.Bat mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.ambient.Bat m ? m : null;
    }

    private static final DataParameter<Byte> HANGING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityBat.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.ambient.Bat.class, "DATA_ID_FLAGS");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(HANGING, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(6.0D);
    }

    public boolean getIsBatHanging() {
        var m = mcc$self();
        if (m != null) return m.isResting();
        Byte b = dataManager.get(HANGING);
        return b != null && (b & 1) != 0;
    }

    public void setIsBatHanging(boolean hanging) {
        var m = mcc$self();
        if (m != null) {
            m.setResting(hanging);
            return;
        }
        dataManager.set(HANGING, (byte) (hanging ? 1 : 0));
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
    }

    @Override
    protected void updateFallState(double y, boolean onGroundIn, IBlockState state, BlockPos pos) {
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean doesEntityNotTriggerPressurePlate() {
        return true;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void collideWithEntity(Entity other) {
    }

    @Override
    protected void collideWithNearbyEntities() {
    }

    @Override
    protected float getSoundVolume() {
        return 0.1F;
    }

    @Override
    protected float getSoundPitch() {
        return super.getSoundPitch() * 0.95F;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$self() != null) return; // the game's own bat has done this in its own tick
        if (getIsBatHanging()) {
            mcc$set$motionX(this, 0.0D);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, 0.0D);
            mcc$set$posY(this, MathHelper.floor(mcc$get$posY(this)) + 1.0D - mcc$get$height(this));
        } else {
            mcc$set$motionY(this, mcc$get$motionY(this) * 0.6000000238418579D);
        }
    }

    @Override
    protected void updateAITasks() {
        super.updateAITasks();
        World world = mcc$get$world(this);
        BlockPos here = new BlockPos(this);
        BlockPos above = here.up();
        if (getIsBatHanging()) {
            if (world.getBlockState(above).isNormalCube()) {
                if (rand.nextInt(200) == 0) mcc$set$rotationYawHead(this, rand.nextInt(360));
                if (world.getNearestPlayerNotCreative(this, 4.0D) != null) {
                    setIsBatHanging(false);
                    world.playEvent(null, 1025, here, 0);
                }
            } else {
                setIsBatHanging(false);
                world.playEvent(null, 1025, here, 0);
            }
            return;
        }
        if (spawnPosition != null && (!world.isAirBlock(spawnPosition) || spawnPosition.getY() < 1)) spawnPosition = null;
        int x = (int) mcc$get$posX(this), y = (int) mcc$get$posY(this), z = (int) mcc$get$posZ(this);
        if (spawnPosition == null || rand.nextInt(30) == 0 || spawnPosition.distanceSq(x, y, z) < 4.0D) {
            spawnPosition = new BlockPos(x + rand.nextInt(7) - rand.nextInt(7), y + rand.nextInt(6) - 2, z + rand.nextInt(7) - rand.nextInt(7));
        }
        double dx = spawnPosition.getX() + 0.5D - mcc$get$posX(this);
        double dy = spawnPosition.getY() + 0.1D - mcc$get$posY(this);
        double dz = spawnPosition.getZ() + 0.5D - mcc$get$posZ(this);
        double mx = mcc$get$motionX(this) + (Math.signum(dx) * 0.5D - mcc$get$motionX(this)) * 0.10000000149011612D;
        double mz = mcc$get$motionZ(this) + (Math.signum(dz) * 0.5D - mcc$get$motionZ(this)) * 0.10000000149011612D;
        mcc$set$motionX(this, mx);
        mcc$set$motionY(this, mcc$get$motionY(this) + (Math.signum(dy) * 0.699999988079071D - mcc$get$motionY(this)) * 0.10000000149011612D);
        mcc$set$motionZ(this, mz);
        float heading = (float) (MathHelper.atan2(mz, mx) * 57.2957763671875D) - 90.0F;
        float turn = MathHelper.wrapDegrees(heading - mcc$get$rotationYaw(this));
        mcc$set$moveForward(this, 0.5F);
        mcc$set$rotationYaw(this, mcc$get$rotationYaw(this) + turn);
        if (rand.nextInt(100) == 0 && world.getBlockState(above).isNormalCube()) setIsBatHanging(true);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable(source)) return false;
        if (!mcc$get$world(this).isRemote && getIsBatHanging()) setIsBatHanging(false);
        return super.attackEntityFrom(source, amount);
    }

    /** Below sea level in the dark (brighter places will do around Halloween), and then only every other time. */
    @Override
    public boolean getCanSpawnHere() {
        if (mcc$entity == null) return super.getCanSpawnHere();
        // while a chunk is generated its region is read, not the level
        var region = mcc$region();
        net.minecraft.world.level.LevelReader level = region != null ? region : mcc$entity.level();
        var at = net.minecraft.core.BlockPos.containing(mcc$get$posX(this), getEntityBoundingBox().minY, mcc$get$posZ(this));
        if (at.getY() >= mcc$get$world(this).getSeaLevel()) return false;
        int limit = 4;
        var today = mcc$get$world(this).getCurrentDate();
        int month = today.get(java.util.Calendar.MONTH) + 1, day = today.get(java.util.Calendar.DAY_OF_MONTH);
        if (month == 10 && day >= 20 || month == 11 && day <= 3) limit = 7;
        else if (rand.nextBoolean()) return false;
        return level.getMaxLocalRawBrightness(at) <= rand.nextInt(limit) && super.getCanSpawnHere();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return getIsBatHanging() && rand.nextInt(4) != 0 ? null : legacy(SoundEvents.BAT_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.BAT_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.BAT_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/bat");
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        tag.setByte("BatFlags", (byte) (getIsBatHanging() ? 1 : 0));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        setIsBatHanging((tag.getByte("BatFlags") & 1) != 0);
    }

    @Override
    public float getEyeHeight() {
        return mcc$hosted() ? mcc$get$height(this) / 2.0F : super.getEyeHeight();
    }
}
