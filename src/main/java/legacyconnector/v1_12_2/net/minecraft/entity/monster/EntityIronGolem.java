package legacyconnector.v1_12_2.net.minecraft.entity.monster;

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

/** 1.12.2 iron golem: guards villages; a view reads the modern golem (player created, holding a rose). */
public class EntityIronGolem extends EntityGolem {
    public EntityIronGolem(World world) {
        super(world);
        mcc$kindSize(1.4F, 2.7F);
    }

    protected EntityIronGolem(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.IronGolem mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.IronGolem m ? m : null;
    }

    /** Phantom: the ticks until the golem looks for its village again. The game's golem has no such timer (it no longer keeps to a village), so for it
     * this holds only what a mod writes. */
    @Deprecated
    public int homeCheckTimer;
    private int mcc$local_homeCheckTimer;

    public static int mcc$get$homeCheckTimer(EntityIronGolem e) {
        return e.mcc$local_homeCheckTimer;
    }

    public static void mcc$set$homeCheckTimer(EntityIronGolem e, int v) {
        e.mcc$local_homeCheckTimer = v;
    }

    protected static final DataParameter<Byte> PLAYER_CREATED =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityIronGolem.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.animal.IronGolem.class, "DATA_FLAGS_ID");
    private int attackTimer;
    private int holdRoseTick;

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(PLAYER_CREATED, (byte) 0);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee(this, 1.0D, true));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveTowardsTarget(this, 0.9D, 32.0F));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveThroughVillage(this, 0.6D, true));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction(this, 1.0D));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookAtVillager(this));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.6D));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 6.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIDefendVillage(this));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this,
                legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 10, false, true,
                (com.google.common.base.Predicate<legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving>) e -> e != null && IMob.VISIBLE_MOB_SELECTOR.apply(e) && !(e instanceof EntityCreeper)));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(100.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.25D);
        getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0D);
    }

    public boolean isPlayerCreated() {
        var m = mcc$self();
        if (m != null) return m.isPlayerCreated();
        Byte b = dataManager.get(PLAYER_CREATED);
        return b != null && (b & 1) != 0;
    }

    public void setPlayerCreated(boolean created) {
        var m = mcc$self();
        if (m != null) {
            m.setPlayerCreated(created);
            return;
        }
        Byte b = dataManager.get(PLAYER_CREATED);
        byte v = b == null ? 0 : b;
        dataManager.set(PLAYER_CREATED, (byte) (created ? v | 1 : v & -2));
    }

    public int getAttackTimer() {
        var m = mcc$self();
        return m != null ? m.getAttackAnimationTick() : attackTimer;
    }

    public int getHoldRoseTick() {
        var m = mcc$self();
        return m != null ? m.getOfferFlowerTick() : holdRoseTick;
    }

    public void setHoldingRose(boolean holding) {
        var m = mcc$self();
        if (m != null) m.offerFlower(holding);
        else {
            holdRoseTick = holding ? 400 : 0;
            mcc$get$world(this).setEntityState(this, (byte) (holding ? 11 : 34));
        }
    }

    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        attackTimer = 10;
        if (mcc$entity != null) mcc$entity.level().broadcastEntityEvent(mcc$entity, (byte) 4);
        boolean hit = target != null && target.attackEntityFrom(DamageSource.causeMobDamage(this), (float) (7 + rand.nextInt(15)));
        if (hit) {
            mcc$set$motionY(target, mcc$get$motionY(target) + 0.4000000059604645D);
            applyEnchantments(this, target);
        }
        playSound(legacy(SoundEvents.IRON_GOLEM_ATTACK), 1.0F, 1.0F);
        return hit;
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (attackTimer > 0) --attackTimer;
        if (holdRoseTick > 0) --holdRoseTick;
        if (!mcc$hosted()) return;
        double mx = mcc$get$motionX(this), mz = mcc$get$motionZ(this);
        if (mx * mx + mz * mz > 2.500000277905201E-7D && rand.nextInt(5) == 0) {
            var world = mcc$get$world(this);
            var state = world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$x()),
                    legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$y() - 0.20000000298023224D), legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$z())));
            if (state.getMaterial() != legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) {
                float width = mcc$get$width(this);
                world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BLOCK_CRACK, mcc$x() + (rand.nextFloat() - 0.5D) * width,
                        getEntityBoundingBox().minY + 0.1D, mcc$z() + (rand.nextFloat() - 0.5D) * width, 4.0D * (rand.nextFloat() - 0.5D), 0.5D,
                        (rand.nextFloat() - 0.5D) * 4.0D, legacyconnector.v1_12_2.net.minecraft.block.Block.getStateId(state));
            }
        }
    }

    @Override
    public boolean canAttackClass(Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase> cls) {
        if (isPlayerCreated() && EntityPlayer.class.isAssignableFrom(cls)) return false;
        return cls != EntityCreeper.class && super.canAttackClass(cls);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() == null) tag.setBoolean("PlayerCreated", isPlayerCreated());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() == null) setPlayerCreated(tag.getBoolean("PlayerCreated"));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.IRON_GOLEM_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.IRON_GOLEM_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/iron_golem");
    }

    private legacyconnector.v1_12_2.net.minecraft.village.Village village;

    /** The village it guards (the nearest within 32 blocks); a mod's own golem looks for it every 70 to 119 ticks. */
    public legacyconnector.v1_12_2.net.minecraft.village.Village getVillage() {
        if (mcc$hosted()) return village;
        var world = mcc$get$world(this);
        return world == null ? null : world.getVillageCollection().getNearestVillage(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(mcc$x(), mcc$y(), mcc$z()), 32);
    }

    /** Now and then it looks which village it is in and keeps to it. */
    @Override
    protected void updateAITasks() {
        if (mcc$hosted() && --mcc$local_homeCheckTimer <= 0) {
            mcc$local_homeCheckTimer = 70 + rand.nextInt(50);
            village = mcc$get$world(this).getVillageCollection().getNearestVillage(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this), 32);
            if (village == null) detachHome();
            else setHomePosAndDistance(village.getCenter(), (int) (village.getVillageRadius() * 0.6F));
        }
        super.updateAITasks();
    }

    /** It does not drown. */
    @Override
    protected int decreaseAirSupply(int air) {
        return mcc$hosted() ? air : super.decreaseAirSupply(air);
    }

    /** A monster that bumps into it may become its target. */
    @Override
    protected void collideWithEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity other) {
        if (mcc$hosted() && other instanceof IMob && !(other instanceof EntityCreeper) && getRNG().nextInt(20) == 0) {
            setAttackTarget((legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) other);
        }
        super.collideWithEntity(other);
    }

    /** 4: it strikes, 11 and 34: it holds a rose out and takes it back. */
    @Override
    public void handleStatusUpdate(byte id) {
        if (!mcc$hosted()) {
            super.handleStatusUpdate(id);
        } else if (id == 4) {
            attackTimer = 10;
            playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_IRONGOLEM_ATTACK, 1.0F, 1.0F);
        } else if (id == 11) {
            holdRoseTick = 400;
        } else if (id == 34) {
            holdRoseTick = 0;
        } else {
            super.handleStatusUpdate(id);
        }
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        if (!mcc$hosted()) super.playStepSound(pos, block);
        else playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_IRONGOLEM_STEP, 1.0F, 1.0F);
    }

    /** The village takes it ill when a player kills its golem. */
    @Override
    public void onDeath(DamageSource cause) {
        if (mcc$hosted() && !isPlayerCreated() && village != null && mcc$get$attackingPlayer(this) != null) {
            village.modifyPlayerReputation(mcc$get$attackingPlayer(this).getUniqueID(), -5);
        }
        super.onDeath(cause);
    }
}
