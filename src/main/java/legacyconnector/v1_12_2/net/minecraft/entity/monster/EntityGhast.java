package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 ghast: a huge Nether flyer that shoots fireballs. */
public class EntityGhast extends legacyconnector.v1_12_2.net.minecraft.entity.EntityFlying implements IMob {
    public EntityGhast(World world) {
        super(world);
        mcc$kindSize(4.0F, 4.0F);
        experienceValue = 5;
        if (mcc$hosted()) moveHelper = new GhastMoveHelper(this);
    }

    protected EntityGhast(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Ghast mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Ghast m ? m : null;
    }

    private static final DataParameter<Boolean> ATTACKING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityGhast.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.Ghast.class, "DATA_IS_CHARGING");
    private int explosionStrength = 1;

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(ATTACKING, false);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(100.0D);
    }

    public boolean isAttacking() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.isCharging() : Boolean.TRUE.equals(dataManager.get(ATTACKING));
    }

    public void setAttacking(boolean attacking) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) m.setCharging(attacking);
        else dataManager.set(ATTACKING, attacking);
    }

    public int getFireballStrength() {
        return explosionStrength;
    }

    /** 1.12: one try in twenty, anywhere it fits, in any light. */
    @Override
    public boolean getCanSpawnHere() {
        if (mcc$entity == null) return super.getCanSpawnHere();
        var region = mcc$region();
        var level = region != null ? region : mcc$entity.level();
        return mcc$entity.getRandom().nextInt(20) == 0 && level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL && super.getCanSpawnHere();
    }

    @Override
    public boolean isImmuneToFire() {
        return true;
    }

    @Override
    public float getEyeHeight() {
        return 2.6F;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("ExplosionPower", explosionStrength);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("ExplosionPower", 99)) explosionStrength = tag.getInteger("ExplosionPower");
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.GHAST_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.GHAST_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.GHAST_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/ghast");
    }

    /** A ghast faces where it flies, or its target when that is within 64 blocks. */
    public static class AILookAround extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private final EntityGhast parentEntity;

        public AILookAround(EntityGhast ghast) {
            this.parentEntity = ghast;
            setMutexBits(2);
        }

        @Override
        public boolean shouldExecute() {
            return true;
        }

        @Override
        public void updateTask() {
            var g = parentEntity;
            var target = g.getAttackTarget();
            float yaw;
            if (target == null) {
                yaw = -((float) Math.atan2(mcc$get$motionX(g), mcc$get$motionZ(g))) * (180F / (float) Math.PI);
            } else if (target.getDistanceSq(g) < 4096.0D) {
                yaw = -((float) Math.atan2(mcc$get$posX(target) - mcc$get$posX(g), mcc$get$posZ(target) - mcc$get$posZ(g))) * (180F / (float) Math.PI);
            } else {
                return;
            }
            mcc$set$rotationYaw(g, yaw);
            mcc$set$renderYawOffset(g, yaw);
        }
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(5, new AIRandomFly(this));
        tasks.addTask(7, new AILookAround(this));
        tasks.addTask(7, new AIFireballAttack(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFindEntityNearestPlayer(this));
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.SoundCategory getSoundCategory() {
        return legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.HOSTILE;
    }

    @Override
    protected float getSoundVolume() {
        return 10.0F;
    }

    @Override
    public int getMaxSpawnedInChunk() {
        return 1;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$hosted() && !mcc$get$world(this).isRemote && mcc$peaceful()) setDead();
    }

    /** Its own fireball, sent back by a player, kills it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        if (source.getImmediateSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLargeFireball && source.getTrueSource() instanceof EntityPlayer) {
            super.attackEntityFrom(source, 1000.0F);
            return true;
        }
        return super.attackEntityFrom(source, amount);
    }

    /** Cries, and half a second later shoots a fireball at a target it sees within 64 blocks. */
    static class AIFireballAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private final EntityGhast parentEntity;
        public int attackTimer;

        public AIFireballAttack(EntityGhast ghast) {
            this.parentEntity = ghast;
        }

        @Override
        public boolean shouldExecute() {
            return parentEntity.getAttackTarget() != null;
        }

        @Override
        public void startExecuting() {
            attackTimer = 0;
        }

        @Override
        public void resetTask() {
            parentEntity.setAttacking(false);
        }

        @Override
        public void updateTask() {
            var g = parentEntity;
            var target = g.getAttackTarget();
            if (target.getDistanceSq(g) < 4096.0D && g.canEntityBeSeen(target)) {
                World world = mcc$get$world(g);
                ++attackTimer;
                if (attackTimer == 10) world.playEvent(null, 1015, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(g), 0);
                if (attackTimer == 20) {
                    var look = g.getLook(1.0F);
                    double x = mcc$get$posX(g) + look.x * 4.0D, z = mcc$get$posZ(g) + look.z * 4.0D;
                    double y = mcc$get$posY(g) + mcc$get$height(g) / 2.0F + 0.5D;
                    double dx = mcc$get$posX(target) - x, dz = mcc$get$posZ(target) - z;
                    double dy = target.getEntityBoundingBox().minY + mcc$get$height(target) / 2.0F - y;
                    world.playEvent(null, 1016, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(g), 0);
                    var fireball = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLargeFireball(world, g, dx, dy, dz);
                    fireball.explosionPower = g.getFireballStrength();
                    mcc$set$posX(fireball, x);
                    mcc$set$posY(fireball, y);
                    mcc$set$posZ(fireball, z);
                    world.spawnEntity(fireball);
                    attackTimer = -40;
                }
            } else if (attackTimer > 0) {
                --attackTimer;
            }
            g.setAttacking(attackTimer > 10);
        }
    }

    /** Flies to a place up to 16 blocks away on each axis, and to the next one when it is there or the place is too far. */
    static class AIRandomFly extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private final EntityGhast parentEntity;

        public AIRandomFly(EntityGhast ghast) {
            this.parentEntity = ghast;
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            var move = parentEntity.getMoveHelper();
            if (!move.isUpdating()) return true;
            double dx = move.getX() - mcc$get$posX(parentEntity), dy = move.getY() - mcc$get$posY(parentEntity), dz = move.getZ() - mcc$get$posZ(parentEntity);
            double distance = dx * dx + dy * dy + dz * dz;
            return distance < 1.0D || distance > 3600.0D;
        }

        @Override
        public boolean shouldContinueExecuting() {
            return false;
        }

        @Override
        public void startExecuting() {
            var random = parentEntity.getRNG();
            double x = mcc$get$posX(parentEntity) + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            double y = mcc$get$posY(parentEntity) + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            double z = mcc$get$posZ(parentEntity) + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            parentEntity.getMoveHelper().setMoveTo(x, y, z, 1.0D);
        }
    }

    /** Pushes the ghast on towards the place, every few ticks, as long as its body fits all the way. */
    static class GhastMoveHelper extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper {
        private final EntityGhast parentEntity;
        private int courseChangeCooldown;

        public GhastMoveHelper(EntityGhast ghast) {
            super(ghast);
            this.parentEntity = ghast;
        }

        @Override
        public void onUpdateMoveHelper() {
            if (action != Action.MOVE_TO) return;
            double dx = posX - mcc$get$posX(parentEntity), dy = posY - mcc$get$posY(parentEntity), dz = posZ - mcc$get$posZ(parentEntity);
            if (courseChangeCooldown-- > 0) return;
            courseChangeCooldown += parentEntity.getRNG().nextInt(5) + 2;
            double distance = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
            if (isNotColliding(posX, posY, posZ, distance)) {
                mcc$set$motionX(parentEntity, mcc$get$motionX(parentEntity) + dx / distance * 0.1D);
                mcc$set$motionY(parentEntity, mcc$get$motionY(parentEntity) + dy / distance * 0.1D);
                mcc$set$motionZ(parentEntity, mcc$get$motionZ(parentEntity) + dz / distance * 0.1D);
            } else {
                action = Action.WAIT;
            }
        }

        private boolean isNotColliding(double x, double y, double z, double distance) {
            double dx = (x - mcc$get$posX(parentEntity)) / distance, dy = (y - mcc$get$posY(parentEntity)) / distance, dz = (z - mcc$get$posZ(parentEntity)) / distance;
            var box = parentEntity.getEntityBoundingBox();
            for (int i = 1; i < distance; ++i) {
                box = box.offset(dx, dy, dz);
                if (!mcc$get$world(parentEntity).getCollisionBoxes(parentEntity, box).isEmpty()) return false;
            }
            return true;
        }
    }
}
