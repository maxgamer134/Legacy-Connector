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

/** 1.12.2 creeper. A view swells, ignites and explodes as the modern creeper; a mod's subclass runs the 1.12 fuse
 * (state, ignition, charged explosions, lingering potion clouds) itself. */
public class EntityCreeper extends EntityMob {
    public EntityCreeper(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.7F);
    }

    protected EntityCreeper(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Creeper mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Creeper m ? m : null;
    }

    private static final DataParameter<Integer> STATE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityCreeper.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.monster.Creeper.class, "DATA_SWELL_DIR");
    private static final DataParameter<Boolean> POWERED =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityCreeper.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.Creeper.class, "DATA_IS_POWERED");
    private static final DataParameter<Boolean> IGNITED =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityCreeper.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.Creeper.class, "DATA_IS_IGNITED");
    // State of a mod's own creeper subclass (no modern Creeper behind it); a view of a modern creeper reads and writes the modern fields instead.
    private int lastActiveTimeLocal;
    private int timeSinceIgnitedLocal;
    private int fuseTimeLocal = 30;
    private int explosionRadiusLocal = 3;

    /** Phantoms: the 1.12 fuse fields, over the modern creeper's own ({@code oldSwell}, {@code swell}, {@code maxSwell}, {@code explosionRadius}), so a mod that resets the fuse (a flower stopping creepers) is seen by the modern fuse. */
    @Deprecated
    public int lastActiveTime;
    @Deprecated
    public int timeSinceIgnited;
    @Deprecated
    public int fuseTime;
    @Deprecated
    public int explosionRadius;

    public static int mcc$get$lastActiveTime(EntityCreeper e) {
        var m = e.mcc$self();
        return m != null ? m.oldSwell : e.lastActiveTimeLocal;
    }

    public static void mcc$set$lastActiveTime(EntityCreeper e, int v) {
        var m = e.mcc$self();
        if (m != null) m.oldSwell = v; else e.lastActiveTimeLocal = v;
    }

    public static int mcc$get$timeSinceIgnited(EntityCreeper e) {
        var m = e.mcc$self();
        return m != null ? m.swell : e.timeSinceIgnitedLocal;
    }

    public static void mcc$set$timeSinceIgnited(EntityCreeper e, int v) {
        var m = e.mcc$self();
        if (m != null) m.swell = v; else e.timeSinceIgnitedLocal = v;
    }

    public static int mcc$get$fuseTime(EntityCreeper e) {
        var m = e.mcc$self();
        return m != null ? m.maxSwell : e.fuseTimeLocal;
    }

    public static void mcc$set$fuseTime(EntityCreeper e, int v) {
        var m = e.mcc$self();
        if (m != null) m.maxSwell = v; else e.fuseTimeLocal = v;
    }

    public static int mcc$get$explosionRadius(EntityCreeper e) {
        var m = e.mcc$self();
        return m != null ? m.explosionRadius : e.explosionRadiusLocal;
    }

    public static void mcc$set$explosionRadius(EntityCreeper e, int v) {
        var m = e.mcc$self();
        if (m != null) m.explosionRadius = v; else e.explosionRadiusLocal = v;
    }
    private int droppedSkulls;
    @Deprecated
    public EntityPlayer attackingPlayer;

    public static EntityPlayer mcc$get$attackingPlayer(EntityCreeper e) {
        var l = e.mcc$entity instanceof net.minecraft.world.entity.LivingEntity m ? m.getLastHurtByMob() : null;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(l) instanceof EntityPlayer p ? p : null;
    }

    public static void mcc$set$attackingPlayer(EntityCreeper e, EntityPlayer v) {
        if (v != null) e.setRevengeTarget(v);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(STATE, -1);
        dataManager.register(POWERED, false);
        dataManager.register(IGNITED, false);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAICreeperSwell(this));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity(this, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityOcelot.class, 6.0F, 1.0D, 1.2D));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee(this, 1.0D, false));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.8D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.25D);
    }

    @Override
    public int getMaxFallHeight() {
        return getAttackTarget() == null ? 3 : 3 + (int) (getHealth() - 1.0F);
    }

    /** -1 idle, 1 swelling. */
    public int getCreeperState() {
        var m = mcc$self();
        if (m != null) return m.getSwellDir();
        Integer s = dataManager.get(STATE);
        return s == null ? -1 : s;
    }

    public void setCreeperState(int state) {
        var m = mcc$self();
        if (m != null) m.setSwellDir(state);
        else dataManager.set(STATE, state);
    }

    public boolean getPowered() {
        var m = mcc$self();
        return m != null ? m.isPowered() : Boolean.TRUE.equals(dataManager.get(POWERED));
    }

    public boolean hasIgnited() {
        var m = mcc$self();
        return m != null ? m.isIgnited() : Boolean.TRUE.equals(dataManager.get(IGNITED));
    }

    public void ignite() {
        var m = mcc$self();
        if (m != null) m.ignite();
        else dataManager.set(IGNITED, true);
    }

    /** How far the swelling has got, for the flash and the swollen model (0..1). */
    public float getCreeperFlashIntensity(float partialTicks) {
        var m = mcc$self();
        if (m != null) return m.getSwelling(partialTicks);
        return (lastActiveTimeLocal + (timeSinceIgnitedLocal - lastActiveTimeLocal) * partialTicks) / (fuseTimeLocal - 2);
    }

    @Override
    public void onUpdate() {
        if (mcc$hosted() && isEntityAlive()) {
            lastActiveTimeLocal = timeSinceIgnitedLocal;
            if (hasIgnited()) setCreeperState(1);
            int i = getCreeperState();
            if (i > 0 && timeSinceIgnitedLocal == 0) playSound(legacy(SoundEvents.CREEPER_PRIMED), 1.0F, 0.5F);
            timeSinceIgnitedLocal += i;
            if (timeSinceIgnitedLocal < 0) timeSinceIgnitedLocal = 0;
            if (timeSinceIgnitedLocal >= fuseTimeLocal) {
                timeSinceIgnitedLocal = fuseTimeLocal;
                explode();
            }
        }
        super.onUpdate();
    }

    private void explode() {
        var m = mcc$entity;
        if (m == null || m.level().isClientSide()) return;
        float f = getPowered() ? 2.0F : 1.0F;
        m.level().explode(m, m.getX(), m.getY(), m.getZ(), explosionRadiusLocal * f, net.minecraft.world.level.Level.ExplosionInteraction.MOB);
        setDead();
        spawnLingeringCloud();
    }

    private void spawnLingeringCloud() {
        var m = mcc$entity;
        if (!(m instanceof net.minecraft.world.entity.LivingEntity l) || l.getActiveEffects().isEmpty()) return;
        var cloud = new net.minecraft.world.entity.AreaEffectCloud(m.level(), m.getX(), m.getY(), m.getZ());
        cloud.setRadius(2.5F);
        cloud.setRadiusOnUse(-0.5F);
        cloud.setWaitTime(10);
        cloud.setDuration(cloud.getDuration() / 2);
        cloud.setRadiusPerTick(-cloud.getRadius() / cloud.getDuration());
        for (var effect : l.getActiveEffects()) cloud.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect));
        m.level().addFreshEntity(cloud);
    }

    @Override
    public void onStruckByLightning(legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt) {
        if (mcc$self() != null) {
            super.onStruckByLightning(bolt);
            return;
        }
        super.onStruckByLightning(bolt);
        dataManager.set(POWERED, true);
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
        super.fall(distance, damageMultiplier);
        timeSinceIgnitedLocal = (int) (timeSinceIgnitedLocal + distance * 1.5F);
        if (timeSinceIgnitedLocal > fuseTimeLocal - 5) timeSinceIgnitedLocal = fuseTimeLocal - 5;
    }

    /** Whether a charged creeper's explosion may still drop a mob head (one per charged creeper). */
    public boolean ableToCauseSkullDrop() {
        return getPowered() && droppedSkulls < 1;
    }

    public void incrementDroppedSkulls() {
        ++droppedSkulls;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        if (getPowered()) tag.setBoolean("powered", true);
        tag.setShort("Fuse", (short) mcc$get$fuseTime(this));
        tag.setByte("ExplosionRadius", (byte) mcc$get$explosionRadius(this));
        tag.setBoolean("ignited", hasIgnited());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        dataManager.set(POWERED, tag.getBoolean("powered"));
        if (tag.hasKey("Fuse", 99)) mcc$set$fuseTime(this, tag.getShort("Fuse"));
        if (tag.hasKey("ExplosionRadius", 99)) mcc$set$explosionRadius(this, tag.getByte("ExplosionRadius"));
        if (tag.getBoolean("ignited")) ignite();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.CREEPER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.CREEPER_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/creeper");
    }

    /** It only blows up. */
    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        return mcc$hosted() || super.attackEntityAsMob(target);
    }

    /** The records with the ids from RECORD_13 to RECORD_WAIT, which the old game drew one of. */
    private static final legacyconnector.v1_12_2.net.minecraft.item.Item[] MCC_RECORDS = {
        legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_13, legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_CAT,
        legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_BLOCKS, legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_CHIRP,
        legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_FAR, legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_MALL,
        legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_MELLOHI, legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_STAL,
        legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_STRAD, legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_WARD,
        legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_11, legacyconnector.v1_12_2.net.minecraft.init.Items.RECORD_WAIT};

    /** Flint and steel lights it. */
    @Override
    protected boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        var held = player.getHeldItem(hand);
        if (!mcc$hosted() || held.getItem() != legacyconnector.v1_12_2.net.minecraft.init.Items.FLINT_AND_STEEL) return super.processInteract(player, hand);
        World world = mcc$get$world(this);
        world.playSound(player, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacy(SoundEvents.FLINTANDSTEEL_USE), getSoundCategory(), 1.0F,
                rand.nextFloat() * 0.4F + 0.8F);
        player.swingArm(hand);
        if (world.isRemote) return true;
        ignite();
        held.damageItem(1, player);
        return true;
    }

    /** Shot by a skeleton it leaves a record; blown up by another, charged one, its head. */
    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);
        World world = mcc$get$world(this);
        if (!mcc$hosted() || cause == null || world.isRemote || !world.getGameRules().getBoolean("doMobLoot")) return;
        if (cause.getTrueSource() instanceof EntitySkeleton) {
            dropItem(MCC_RECORDS[rand.nextInt(MCC_RECORDS.length)], 1);
        } else {
            mcc$leaveHead(cause, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.SKULL, 1, 4));
        }
    }
}
