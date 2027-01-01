package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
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

/** 1.12.2 guardian: an ocean monument mob with a laser beam (a view reads the modern beam target and animations). */
public class EntityGuardian extends EntityMob {
    public EntityGuardian(World world) {
        super(world);
        experienceValue = 10;
        mcc$kindSize(0.85F, 0.85F);
        mcc$local_clientSideTailAnimation = rand.nextFloat();
        mcc$local_clientSideTailAnimationO = mcc$local_clientSideTailAnimation;
        if (!mcc$existingNativeView()) moveHelper = new GuardianMoveHelper(this);
    }

    /** It swims: no friction of the water and hardly any sinking, only while it neither goes anywhere nor hunts. */
    @Override
    public void travel(float strafe, float vertical, float forward) {
        if (!mcc$hosted() || !isServerWorld() || !isInWater()) {
            super.travel(strafe, vertical, forward);
            return;
        }
        moveRelative(strafe, vertical, forward, 0.1F);
        move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        mcc$set$motionX(this, mcc$get$motionX(this) * 0.8999999761581421D);
        mcc$set$motionY(this, mcc$get$motionY(this) * 0.8999999761581421D);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * 0.8999999761581421D);
        if (!isMoving() && getAttackTarget() == null) mcc$set$motionY(this, mcc$get$motionY(this) - 0.005D);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate createNavigator(World world) {
        return new legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateSwimmer(this, world);
    }

    /** Swims along its path in all three directions, swaying a little, and looks where it goes. */
    static class GuardianMoveHelper extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper {
        private final EntityGuardian guardian;

        GuardianMoveHelper(EntityGuardian guardian) {
            super(guardian);
            this.guardian = guardian;
        }

        @Override
        public void onUpdateMoveHelper() {
            var g = guardian;
            if (action != Action.MOVE_TO || g.getNavigator().noPath()) {
                g.setAIMoveSpeed(0.0F);
                g.mcc$setMoving(false);
                return;
            }
            double dx = posX - mcc$get$posX(g), dy = posY - mcc$get$posY(g), dz = posZ - mcc$get$posZ(g);
            double distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            dy /= distance;
            float yaw = (float) (Math.atan2(dz, dx) * 57.2957763671875D) - 90.0F;
            mcc$set$rotationYaw(g, limitAngle(mcc$get$rotationYaw(g), yaw, 90.0F));
            mcc$set$renderYawOffset(g, mcc$get$rotationYaw(g));
            float wanted = (float) (speed * g.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue());
            g.setAIMoveSpeed(g.getAIMoveSpeed() + (wanted - g.getAIMoveSpeed()) * 0.125F);
            int time = mcc$get$ticksExisted(g) + g.getEntityId();
            double sway = Math.sin(time * 0.5D) * 0.05D;
            double cos = Math.cos(mcc$get$rotationYaw(g) * 0.017453292F), sin = Math.sin(mcc$get$rotationYaw(g) * 0.017453292F);
            mcc$set$motionX(g, mcc$get$motionX(g) + sway * cos);
            mcc$set$motionZ(g, mcc$get$motionZ(g) + sway * sin);
            sway = Math.sin(time * 0.75D) * 0.05D;
            mcc$set$motionY(g, mcc$get$motionY(g) + sway * (sin + cos) * 0.25D + g.getAIMoveSpeed() * dy * 0.1D);
            var look = g.getLookHelper();
            double toX = mcc$get$posX(g) + dx / distance * 2.0D, toY = g.getEyeHeight() + mcc$get$posY(g) + dy / distance, toZ = mcc$get$posZ(g) + dz / distance * 2.0D;
            double x = look.getLookPosX(), y = look.getLookPosY(), z = look.getLookPosZ();
            if (!look.getIsLooking()) {
                x = toX;
                y = toY;
                z = toZ;
            }
            look.setLookPosition(x + (toX - x) * 0.125D, y + (toY - y) * 0.125D, z + (toZ - z) * 0.125D, 10.0F, 40.0F);
            g.mcc$setMoving(true);
        }
    }

    private void mcc$setMoving(boolean moving) {
        if (moving != isMoving()) dataManager.set(MOVING, moving);
    }

    protected EntityGuardian(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    /** The random stroll goal a guardian registers (a mod's subclass nudges it with {@code makeUpdate()}); null on a view of a game guardian. */
    protected legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWander wander;

    @Override
    protected void initEntityAI() {
        super.initEntityAI();
        var home = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction(this, 1.0D);
        this.wander = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWander(this, 1.0D, 80);
        tasks.addTask(4, new AIGuardianAttack(this));
        tasks.addTask(5, home);
        tasks.addTask(7, this.wander);
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityGuardian.class, 12.0F, 0.01F));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        this.wander.setMutexBits(3);
        home.setMutexBits(3);
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityLivingBase.class, 10, true, false,
                e -> (e instanceof EntityPlayer || e instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySquid) && e.getDistanceSq(this) > 9.0D));
    }

    /** Aims its beam at a target out of reach until it is charged, then hurts it twice: by magic and as a mob. */
    static class AIGuardianAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private final EntityGuardian guardian;
        private int tickCounter;
        private final boolean isElder;

        public AIGuardianAttack(EntityGuardian guardian) {
            this.guardian = guardian;
            this.isElder = guardian instanceof EntityElderGuardian;
            setMutexBits(3);
        }

        @Override
        public boolean shouldExecute() {
            var target = guardian.getAttackTarget();
            return target != null && target.isEntityAlive();
        }

        @Override
        public boolean shouldContinueExecuting() {
            return super.shouldContinueExecuting() && (isElder || guardian.getDistanceSq(guardian.getAttackTarget()) > 9.0D);
        }

        @Override
        public void startExecuting() {
            tickCounter = -10;
            guardian.getNavigator().clearPath();
            guardian.getLookHelper().setLookPositionWithEntity(guardian.getAttackTarget(), 90.0F, 90.0F);
            mcc$set$isAirBorne(guardian, true);
        }

        @Override
        public void resetTask() {
            guardian.setTargetedEntity(0);
            guardian.setAttackTarget(null);
            guardian.wander.makeUpdate();
        }

        @Override
        public void updateTask() {
            var target = guardian.getAttackTarget();
            guardian.getNavigator().clearPath();
            guardian.getLookHelper().setLookPositionWithEntity(target, 90.0F, 90.0F);
            if (!guardian.canEntityBeSeen(target)) {
                guardian.setAttackTarget(null);
                return;
            }
            World world = guardian.mcc$world();
            if (++tickCounter == 0) {
                guardian.setTargetedEntity(target.getEntityId());
                world.setEntityState(guardian, (byte) 21);
            } else if (tickCounter >= guardian.getAttackDuration()) {
                float magic = 1.0F;
                if (world.getDifficulty() == legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.HARD) magic += 2.0F;
                if (isElder) magic += 2.0F;
                target.attackEntityFrom(DamageSource.causeIndirectMagicDamage(guardian, guardian), magic);
                target.attackEntityFrom(DamageSource.causeMobDamage(guardian), (float) guardian.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).getAttributeValue());
                guardian.setAttackTarget(null);
            }
            super.updateTask();
        }
    }

    protected net.minecraft.world.entity.monster.Guardian mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Guardian m ? m : null;
    }

    /** Phantom: the tail and spike animation of the game's guardian; a mod's own guardian animates in {@link #onLivingUpdate}. */
    @Deprecated
    public float clientSideTailAnimation;
    private float mcc$local_clientSideTailAnimation;
    @Deprecated
    public float clientSideTailAnimationO;
    private float mcc$local_clientSideTailAnimationO;
    @Deprecated
    public float clientSideTailAnimationSpeed;
    private float mcc$local_clientSideTailAnimationSpeed;
    @Deprecated
    public float clientSideSpikesAnimation;
    private float mcc$local_clientSideSpikesAnimation;
    @Deprecated
    public float clientSideSpikesAnimationO;
    private float mcc$local_clientSideSpikesAnimationO;
    @Deprecated
    public int clientSideAttackTime;
    private int mcc$local_clientSideAttackTime;

    public static float mcc$get$clientSideTailAnimation(EntityGuardian e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION.getFloat(m) : e.mcc$local_clientSideTailAnimation;
    }

    public static void mcc$set$clientSideTailAnimation(EntityGuardian e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION.set(m, v);
        else e.mcc$local_clientSideTailAnimation = v;
    }

    public static float mcc$get$clientSideTailAnimationO(EntityGuardian e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION_O.getFloat(m) : e.mcc$local_clientSideTailAnimationO;
    }

    public static void mcc$set$clientSideTailAnimationO(EntityGuardian e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION_O.set(m, v);
        else e.mcc$local_clientSideTailAnimationO = v;
    }

    public static float mcc$get$clientSideTailAnimationSpeed(EntityGuardian e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION_SPEED.getFloat(m) : e.mcc$local_clientSideTailAnimationSpeed;
    }

    public static void mcc$set$clientSideTailAnimationSpeed(EntityGuardian e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_TAIL_ANIMATION_SPEED.set(m, v);
        else e.mcc$local_clientSideTailAnimationSpeed = v;
    }

    public static float mcc$get$clientSideSpikesAnimation(EntityGuardian e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_SPIKES_ANIMATION.getFloat(m) : e.mcc$local_clientSideSpikesAnimation;
    }

    public static void mcc$set$clientSideSpikesAnimation(EntityGuardian e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_SPIKES_ANIMATION.set(m, v);
        else e.mcc$local_clientSideSpikesAnimation = v;
    }

    public static float mcc$get$clientSideSpikesAnimationO(EntityGuardian e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_SPIKES_ANIMATION_O.getFloat(m) : e.mcc$local_clientSideSpikesAnimationO;
    }

    public static void mcc$set$clientSideSpikesAnimationO(EntityGuardian e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_SPIKES_ANIMATION_O.set(m, v);
        else e.mcc$local_clientSideSpikesAnimationO = v;
    }

    public static int mcc$get$clientSideAttackTime(EntityGuardian e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_ATTACK_TIME.getInt(m) : e.mcc$local_clientSideAttackTime;
    }

    public static void mcc$set$clientSideAttackTime(EntityGuardian e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.GUARDIAN_CLIENT_SIDE_ATTACK_TIME.set(m, v);
        else e.mcc$local_clientSideAttackTime = v;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(30.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.5D);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(6.0D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(16.0D);
    }

    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> MOVING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityGuardian.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.Guardian.class, "DATA_ID_MOVING");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> TARGET_ENTITY =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityGuardian.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.monster.Guardian.class, "DATA_ID_ATTACK_TARGET");
    private EntityLivingBase targetedEntity;
    private boolean mcc$touchedGround;

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(MOVING, false);
        dataManager.register(TARGET_ENTITY, 0);
    }

    private void setTargetedEntity(int entityId) {
        dataManager.set(TARGET_ENTITY, entityId);
    }

    @Override
    public void notifyDataManagerChange(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (!TARGET_ENTITY.equals(key)) return;
        mcc$local_clientSideAttackTime = 0;
        targetedEntity = null;
    }

    /** Whether the guardian swims somewhere (its spikes are drawn in while it does). */
    public boolean isMoving() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.isMoving() : Boolean.TRUE.equals(dataManager.get(MOVING));
    }

    protected SoundEvent getFlopSound() {
        return legacy(SoundEvents.GUARDIAN_FLOP);
    }

    /**
     * A mod's own guardian: the tail and spike animation, the flop sound on land, the bubbles behind it and along its beam, and its hops on land, as in
     * 1.12.2. The move helper tells whether it is moving. The game's guardian does all this itself.
     */
    @Override
    public void onLivingUpdate() {
        if (mcc$hosted() && mcc$self() == null) {
            if (mcc$living() != null && mcc$living().level().isClientSide()) mcc$animate();
            if (isInWater()) {
                setAir(300);
            } else if (mcc$get$onGround(this)) {
                mcc$set$motionY(this, mcc$get$motionY(this) + 0.5D);
                mcc$set$motionX(this, mcc$get$motionX(this) + (rand.nextFloat() * 2.0F - 1.0F) * 0.4F);
                mcc$set$motionZ(this, mcc$get$motionZ(this) + (rand.nextFloat() * 2.0F - 1.0F) * 0.4F);
                mcc$set$rotationYaw(this, rand.nextFloat() * 360.0F);
                mcc$set$onGround(this, false);
                mcc$set$isAirBorne(this, true);
            }
            if (hasTargetedEntity()) mcc$set$rotationYaw(this, mcc$get$rotationYawHead(this));
        }
        super.onLivingUpdate();
    }

    private void mcc$animate() {
        boolean water = isInWater(), moving = isMoving();
        float speed = mcc$local_clientSideTailAnimationSpeed;
        mcc$local_clientSideTailAnimationO = mcc$local_clientSideTailAnimation;
        if (!water) {
            speed = 2.0F;
            double motionY = mcc$living().getDeltaMovement().y;
            if (motionY > 0.0D && mcc$touchedGround && !isSilent()) {
                mcc$world().playSound(mcc$x(), mcc$y(), mcc$z(), getFlopSound(), getSoundCategory(), 1.0F, 1.0F, false);
            }
            mcc$touchedGround = motionY < 0.0D && mcc$world().isBlockNormalCube(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this).down(), false);
        } else if (moving) speed = speed < 0.5F ? 4.0F : speed + (0.5F - speed) * 0.1F;
        else speed += (0.125F - speed) * 0.2F;
        mcc$local_clientSideTailAnimationSpeed = speed;
        mcc$local_clientSideTailAnimation += speed;

        float spikes = mcc$local_clientSideSpikesAnimation;
        mcc$local_clientSideSpikesAnimationO = spikes;
        mcc$local_clientSideSpikesAnimation = !water ? rand.nextFloat() : moving ? spikes + (0.0F - spikes) * 0.25F : spikes + (1.0F - spikes) * 0.06F;

        var look = getLook(0.0F);
        float width = mcc$get$width(this);
        float height = mcc$get$height(this);
        for (int i = 0; moving && water && i < 2; i++) {
            mcc$world().spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.WATER_BUBBLE,
                    mcc$x() + (rand.nextDouble() - 0.5D) * width - look.x * 1.5D, mcc$y() + rand.nextDouble() * height - look.y * 1.5D,
                    mcc$z() + (rand.nextDouble() - 0.5D) * width - look.z * 1.5D, 0.0D, 0.0D, 0.0D);
        }

        if (!hasTargetedEntity()) return;
        if (mcc$local_clientSideAttackTime < getAttackDuration()) ++mcc$local_clientSideAttackTime;
        var target = getTargetedEntity();
        if (target == null) return;
        getLookHelper().setLookPositionWithEntity(target, 90.0F, 90.0F);
        getLookHelper().onUpdateLook();
        double charged = getAttackAnimationScale(0.0F);
        double x = target.mcc$x() - mcc$x(), y = target.mcc$y() + mcc$get$height(target) * 0.5F - (mcc$y() + getEyeHeight()), z = target.mcc$z() - mcc$z();
        double far = Math.sqrt(x * x + y * y + z * z);
        for (double at = rand.nextDouble(); at < far; ) {
            at += 1.8D - charged + rand.nextDouble() * (1.7D - charged);
            mcc$world().spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.WATER_BUBBLE, mcc$x() + x / far * at, mcc$y() + y / far * at + getEyeHeight(),
                    mcc$z() + z / far * at, 0.0D, 0.0D, 0.0D);
        }
    }

    public boolean hasTargetedEntity() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.hasActiveAttackTarget() : dataManager.get(TARGET_ENTITY) != 0;
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase getTargetedEntity() {
        var m = mcc$self();
        if (m == null || mcc$hosted()) {
            if (!hasTargetedEntity()) return null;
            World world = mcc$world();
            if (!world.isRemote) return getAttackTarget();
            if (targetedEntity == null && world.getEntityByID(dataManager.get(TARGET_ENTITY)) instanceof EntityLivingBase living) targetedEntity = living;
            return targetedEntity;
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(m.getActiveAttackTarget()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase l ? l : null;
    }

    public float getTailAnimation(float partialTicks) {
        var m = mcc$self();
        return m != null ? m.getTailAnimation(partialTicks) : mcc$local_clientSideTailAnimationO + (mcc$local_clientSideTailAnimation - mcc$local_clientSideTailAnimationO) * partialTicks;
    }

    public float getSpikesAnimation(float partialTicks) {
        var m = mcc$self();
        return m != null ? m.getSpikesAnimation(partialTicks) : mcc$local_clientSideSpikesAnimationO + (mcc$local_clientSideSpikesAnimation - mcc$local_clientSideSpikesAnimationO) * partialTicks;
    }

    /** 1.12: how far the laser charge has progressed (0..1); a guardian model reads it to move the eye and spikes. */
    public float getAttackAnimationScale(float partialTicks) {
        var m = mcc$self();
        return m != null ? m.getAttackAnimationScale(partialTicks) : (mcc$local_clientSideAttackTime + partialTicks) / getAttackDuration();
    }

    public int getAttackDuration() {
        return 80;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isInWater() ? legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_GUARDIAN_AMBIENT : legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_GUARDIAN_AMBIENT_LAND;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return isInWater() ? legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_GUARDIAN_HURT : legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_GUARDIAN_HURT_LAND;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return isInWater() ? legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_GUARDIAN_DEATH : legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_GUARDIAN_DEATH_LAND;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/guardian");
    }

    @Override
    public float getEyeHeight() {
        return mcc$hosted() ? mcc$get$height(this) * 0.5F : super.getEyeHeight();
    }

    @Override
    public int getTalkInterval() {
        return 160;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    /** It turns its head as far up and down as it likes: the beam points where it looks. */
    @Override
    public int getVerticalFaceSpeed() {
        return 180;
    }

    /** Water is where it wants to be. */
    @Override
    public float getBlockPathWeight(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (mcc$entity == null || !mcc$hosted()) return super.getBlockPathWeight(pos);
        World world = mcc$get$world(this);
        return world.getBlockState(pos).getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER
                ? 10.0F + world.getLightBrightness(pos) - 0.5F : super.getBlockPathWeight(pos);
    }

    @Override
    protected boolean isValidLightLevel() {
        return true;
    }

    /** Unlike other monsters it may spawn in a liquid. */
    @Override
    public boolean isNotColliding() {
        if (mcc$entity == null) return true;
        var region = mcc$region();
        var level = region != null ? region : mcc$entity.level();
        return level.isUnobstructed(mcc$entity) && level.noCollision(mcc$entity);
    }

    /** Under the open sky (water does not hide it) only one try in twenty counts. */
    @Override
    public boolean getCanSpawnHere() {
        if (mcc$entity == null) return true;
        return (rand.nextInt(20) == 0 || !mcc$get$world(this).canBlockSeeSky(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this))) && super.getCanSpawnHere();
    }

    /** At rest its spikes hurt who hits it by hand; hit, it soon swims off. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (mcc$hosted()) {
            if (!isMoving() && !source.isMagicDamage() && source.getImmediateSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase by
                    && !source.isExplosion()) by.attackEntityFrom(DamageSource.causeThornsDamage(this), 2.0F);
            if (wander != null) wander.makeUpdate();
        }
        return super.attackEntityFrom(source, amount);
    }
}
