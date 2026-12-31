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

/** 1.12.2 vex: a small flying summon that charges through walls. */
public class EntityVex extends EntityMob {
    public EntityVex(World world) {
        super(world);
        mcc$set$isImmuneToFire(this, true);
        moveHelper = new Flight();
        mcc$kindSize(0.4F, 0.8F);
        experienceValue = 3;
    }

    /** Straight through the air to where it wants to be. */
    private final class Flight extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper {
        Flight() {
            super(EntityVex.this);
        }

        @Override
        public void onUpdateMoveHelper() {
            if (action != Action.MOVE_TO) return;
            EntityVex vex = EntityVex.this;
            double x = posX - mcc$get$posX(vex), y = posY - mcc$get$posY(vex), z = posZ - mcc$get$posZ(vex);
            double way = MathHelper.sqrt(x * x + y * y + z * z);
            if (way < getEntityBoundingBox().getAverageEdgeLength()) {
                action = Action.WAIT;
                mcc$set$motionX(vex, mcc$get$motionX(vex) * 0.5D);
                mcc$set$motionY(vex, mcc$get$motionY(vex) * 0.5D);
                mcc$set$motionZ(vex, mcc$get$motionZ(vex) * 0.5D);
                return;
            }
            mcc$set$motionX(vex, mcc$get$motionX(vex) + x / way * 0.05D * speed);
            mcc$set$motionY(vex, mcc$get$motionY(vex) + y / way * 0.05D * speed);
            mcc$set$motionZ(vex, mcc$get$motionZ(vex) + z / way * 0.05D * speed);
            var target = getAttackTarget();
            float yaw = target == null ? -((float) MathHelper.atan2(mcc$get$motionX(vex), mcc$get$motionZ(vex))) * 57.295776F
                    : -((float) MathHelper.atan2(mcc$get$posX(target) - mcc$get$posX(vex), mcc$get$posZ(target) - mcc$get$posZ(vex))) * 57.295776F;
            mcc$set$rotationYaw(vex, yaw);
            mcc$set$renderYawOffset(vex, yaw);
        }
    }

    private void mcc$flyToEyes(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        var eyes = target.getPositionEyes(1.0F);
        getMoveHelper().setMoveTo(eyes.x, eyes.y, eyes.z, 1.0D);
    }

    private final class Charge extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        Charge() {
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            return getAttackTarget() != null && !getMoveHelper().isUpdating() && rand.nextInt(7) == 0 && getDistanceSq(getAttackTarget()) > 4.0D;
        }

        @Override
        public boolean shouldContinueExecuting() {
            return getMoveHelper().isUpdating() && isCharging() && getAttackTarget() != null && getAttackTarget().isEntityAlive();
        }

        @Override
        public void startExecuting() {
            mcc$flyToEyes(getAttackTarget());
            setCharging(true);
            playSound(legacy(SoundEvents.VEX_CHARGE), 1.0F, 1.0F);
        }

        @Override
        public void resetTask() {
            setCharging(false);
        }

        @Override
        public void updateTask() {
            var target = getAttackTarget();
            if (getEntityBoundingBox().intersects(target.getEntityBoundingBox())) {
                attackEntityAsMob(target);
                setCharging(false);
            } else if (getDistanceSq(target) < 9.0D) {
                mcc$flyToEyes(target);
            }
        }
    }

    private final class Roam extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        Roam() {
            setMutexBits(1);
        }

        @Override
        public boolean shouldExecute() {
            return !getMoveHelper().isUpdating() && rand.nextInt(7) == 0;
        }

        @Override
        public boolean shouldContinueExecuting() {
            return false;
        }

        @Override
        public void updateTask() {
            var around = getBoundOrigin();
            if (around == null) around = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(EntityVex.this);
            for (int i = 0; i < 3; i++) {
                var to = around.add(rand.nextInt(15) - 7, rand.nextInt(11) - 5, rand.nextInt(15) - 7);
                if (!mcc$get$world(EntityVex.this).isAirBlock(to)) continue;
                getMoveHelper().setMoveTo(to.getX() + 0.5D, to.getY() + 0.5D, to.getZ() + 0.5D, 0.25D);
                if (getAttackTarget() == null) getLookHelper().setLookPosition(to.getX() + 0.5D, to.getY() + 0.5D, to.getZ() + 0.5D, 180.0F, 20.0F);
                break;
            }
        }
    }

    private final class OwnersTarget extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITarget {
        OwnersTarget() {
            super(EntityVex.this, false);
        }

        @Override
        public boolean shouldExecute() {
            return owner != null && owner.getAttackTarget() != null && isSuitableTarget(owner.getAttackTarget(), false);
        }

        @Override
        public void startExecuting() {
            setAttackTarget(owner.getAttackTarget());
            super.startExecuting();
        }
    }

    @Override
    protected void initEntityAI() {
        super.initEntityAI();
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(4, new Charge());
        tasks.addTask(8, new Roam());
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, 3.0F, 1.0F));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 8.0F));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true, EntityVex.class));
        targetTasks.addTask(2, new OwnersTarget());
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, true));
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        if (mcc$hosted()) {
            setEquipmentBasedOnDifficulty(difficulty);
            setEnchantmentBasedOnDifficulty(difficulty);
        }
        return super.onInitialSpawn(difficulty, data);
    }

    @Override
    protected void setEquipmentBasedOnDifficulty(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty) {
        setItemStackToSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_SWORD));
        setDropChance(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND, 0.0F);
    }

    protected EntityVex(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Vex mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Vex m ? m : null;
    }

    private static final DataParameter<Byte> VEX_FLAGS =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityVex.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.monster.Vex.class, "DATA_FLAGS_ID");
    private legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving owner;
    private legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos boundOrigin;
    private boolean limitedLifespan;
    private int limitedLifeTicks;

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(VEX_FLAGS, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(14.0D);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(4.0D);
    }

    public boolean isCharging() {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) return m.isCharging();
        Byte b = dataManager.get(VEX_FLAGS);
        return b != null && (b & 1) != 0;
    }

    public void setCharging(boolean charging) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) {
            m.setIsCharging(charging);
            return;
        }
        Byte b = dataManager.get(VEX_FLAGS);
        byte v = b == null ? 0 : b;
        dataManager.set(VEX_FLAGS, (byte) (charging ? v | 1 : v & -2));
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving getOwner() {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) {
            return m.getOwner() != null && org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(m.getOwner())
                    instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving of ? of : null;
        }
        return owner;
    }

    /** The one whose target it takes over; the game's own vex goes by the game's field. */
    public void setOwner(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving owner) {
        this.owner = owner;
        if (mcc$self() != null && !mcc$hosted()) mcc$self().setOwner(owner != null && owner.mcc$modern() instanceof net.minecraft.world.entity.Mob of ? of : null);
    }

    public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getBoundOrigin() {
        if (mcc$self() != null && !mcc$hosted()) return mcc$self().getBoundOrigin() == null ? null : legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(mcc$self().getBoundOrigin());
        return boundOrigin;
    }

    public void setBoundOrigin(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        boundOrigin = pos;
        if (mcc$self() != null && !mcc$hosted()) mcc$self().setBoundOrigin(pos == null ? null : pos.mcc$modern());
    }

    public void setLimitedLife(int ticks) {
        limitedLifespan = true;
        limitedLifeTicks = ticks;
        if (mcc$self() != null && !mcc$hosted()) mcc$self().setLimitedLife(ticks);
    }

    @Override
    public void onUpdate() {
        mcc$set$noClip(this, true);
        super.onUpdate();
        mcc$set$noClip(this, false);
        setNoGravity(true);
        if (mcc$hosted() && limitedLifespan && --limitedLifeTicks <= 0) {
            limitedLifeTicks = 20;
            attackEntityFrom(DamageSource.STARVE, 1.0F);
        }
    }

    @Override
    public float getBrightness() {
        return 1.0F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.VEX_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.VEX_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.VEX_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/vex");
    }

    /** It glows. */
    @Override
    public int getBrightnessForRender() {
        return 15728880;
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        if (mcc$self() != null && !mcc$hosted()) {
            mcc$writeKept(tag, "BoundX", "BoundY", "BoundZ", "LifeTicks");
            return;
        }
        if (boundOrigin != null) {
            tag.setInteger("BoundX", boundOrigin.getX());
            tag.setInteger("BoundY", boundOrigin.getY());
            tag.setInteger("BoundZ", boundOrigin.getZ());
        }
        if (limitedLifespan) tag.setInteger("LifeTicks", limitedLifeTicks);
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && !mcc$hosted() && mcc$ownTag(tag)) return;
        if (tag.hasKey("BoundX")) setBoundOrigin(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(tag.getInteger("BoundX"), tag.getInteger("BoundY"), tag.getInteger("BoundZ")));
        if (tag.hasKey("LifeTicks")) setLimitedLife(tag.getInteger("LifeTicks"));
    }
}
