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

/** 1.12.2 zombie pigman (the modern zombified piglin): neutral until hurt, then angry with its group. */
public class EntityPigZombie extends EntityZombie {
    public EntityPigZombie(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.95F);
    }

    protected EntityPigZombie(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.ZombifiedPiglin mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.ZombifiedPiglin m ? m : null;
    }

    /** Phantom: the ticks until the angry sound that follows the pigman getting angry. */
    @Deprecated
    public int randomSoundDelay;
    private int mcc$local_randomSoundDelay;

    public static int mcc$get$randomSoundDelay(EntityPigZombie e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PIG_ZOMBIE_RANDOM_SOUND_DELAY.getInt(m) : e.mcc$local_randomSoundDelay;
    }

    public static void mcc$set$randomSoundDelay(EntityPigZombie e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PIG_ZOMBIE_RANDOM_SOUND_DELAY.set(m, v);
        else e.mcc$local_randomSoundDelay = v;
    }

    private static final java.util.UUID ATTACK_SPEED_BOOST_MODIFIER_UUID = java.util.UUID.fromString("49455A49-7EC5-45BA-B886-3B90B23A1718");
    private static final legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier ATTACK_SPEED_BOOST_MODIFIER =
            new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(ATTACK_SPEED_BOOST_MODIFIER_UUID, "Attacking speed boost", 0.05D, 0).setSaved(false);
    private int angerLevel;
    private java.util.UUID angerTargetUUID;

    @Override
    protected void applyEntityAI() {
        targetTasks.addTask(1, new AIHurtByAggressor(this));
        targetTasks.addTask(2, new AITargetAggressor(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SPAWN_REINFORCEMENTS_CHANCE).setBaseValue(0.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.23000000417232513D);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(5.0D);
    }

    /** The light, the ground and the biome do not matter to it. */
    @Override
    public boolean getCanSpawnHere() {
        return !mcc$peaceful();
    }

    @Override
    protected boolean shouldBurnInDay() {
        return false;
    }

    public boolean isAngry() {
        var m = mcc$self();
        return m != null ? m.isAngry() : angerLevel > 0;
    }

    /** Becomes angry at an entity for 400 to 800 ticks (1.12). */
    public void becomeAngryAt(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        var m = mcc$self();
        if (m != null && target != null && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
            m.setTarget(l);
            m.startPersistentAngerTimer();
            return;
        }
        angerLevel = 400 + rand.nextInt(400);
        mcc$set$randomSoundDelay(this, rand.nextInt(40));
        if (target instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase l) setRevengeTarget(l);
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable(source)) return false;
        if (mcc$self() == null && source != null && source.getTrueSource() instanceof EntityPlayer p) becomeAngryAt(p);
        return super.attackEntityFrom(source, amount);
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        var m = mcc$self();
        var by = m != null ? m.getPersistentAngerTarget() : angerTargetUUID;
        tag.setShort("Anger", (short) (m != null ? m.getRemainingPersistentAngerTime() : angerLevel));
        tag.setString("HurtBy", by == null ? "" : by.toString());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$hasRead(tag, "Anger", "AngerTime")) return;
        angerLevel = tag.getShort("Anger");
        String s = tag.getString("HurtBy");
        var m = mcc$self();
        if (m != null) m.setRemainingPersistentAngerTime(angerLevel);
        if (s.isEmpty()) return;
        angerTargetUUID = java.util.UUID.fromString(s);
        if (m != null) m.setPersistentAngerTarget(angerTargetUUID);
        var world = mcc$get$world(this);
        var player = world == null ? null : world.getPlayerEntityByUUID(angerTargetUUID);
        setRevengeTarget(player);
        if (player != null) {
            mcc$set$attackingPlayer(this, player);
            mcc$set$recentlyHit(this, getRevengeTimer());
        }
    }

    @Override
    public boolean isImmuneToFire() {
        return true;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.ZOMBIFIED_PIGLIN_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.ZOMBIFIED_PIGLIN_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.ZOMBIFIED_PIGLIN_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/zombified_piglin");
    }

    /** Angry it walks faster and soon shouts; it stays after the player it was angry at when it was saved. */
    @Override
    protected void updateAITasks() {
        if (mcc$self() == null) {
            var speed = getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED);
            if (isAngry()) {
                if (!isChild() && !speed.hasModifier(ATTACK_SPEED_BOOST_MODIFIER)) speed.applyModifier(ATTACK_SPEED_BOOST_MODIFIER);
                --angerLevel;
            } else if (speed.hasModifier(ATTACK_SPEED_BOOST_MODIFIER)) {
                speed.removeModifier(ATTACK_SPEED_BOOST_MODIFIER);
            }
            int delay = mcc$get$randomSoundDelay(this);
            if (delay > 0) {
                mcc$set$randomSoundDelay(this, delay - 1);
                if (delay == 1) {
                    playSound(legacy(SoundEvents.ZOMBIFIED_PIGLIN_ANGRY), getSoundVolume() * 2.0F, ((rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F) * 1.8F);
                }
            }
            if (angerLevel > 0 && angerTargetUUID != null && getRevengeTarget() == null) {
                var player = mcc$get$world(this).getPlayerEntityByUUID(angerTargetUUID);
                setRevengeTarget(player);
                mcc$set$attackingPlayer(this, player);
                mcc$set$recentlyHit(this, getRevengeTimer());
            }
        }
        super.updateAITasks();
    }

    @Override
    public void setRevengeTarget(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        super.setRevengeTarget(target);
        if (target != null) angerTargetUUID = target.getUniqueID();
    }

    /** Water below or around it, other mobs and blocks in its way keep it from spawning; the light does not. */
    @Override
    public boolean isNotColliding() {
        World world = mcc$get$world(this);
        if (!mcc$hosted() || mcc$region() != null || world == null) return super.isNotColliding();
        var box = getEntityBoundingBox();
        return world.checkNoEntityCollision(box, this) && world.getCollisionBoxes(this, box).isEmpty() && !world.containsAnyLiquid(box);
    }

    @Override
    protected void setEquipmentBasedOnDifficulty(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty) {
        setItemStackToSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.GOLDEN_SWORD));
    }

    /** Only an angry one keeps players from sleeping. */
    @Override
    public boolean isPreventingPlayerRest(EntityPlayer player) {
        return isAngry();
    }

    @Override
    protected boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return !mcc$hosted() && super.processInteract(player, hand);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.item.ItemStack getSkullDrop() {
        return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    }

    /** Makes the others angry with it. */
    static class AIHurtByAggressor extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget {
        public AIHurtByAggressor(EntityPigZombie pigman) {
            super(pigman, true);
        }

        @Override
        protected void setEntityAttackTarget(legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature creature, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
            super.setEntityAttackTarget(creature, target);
            if (creature instanceof EntityPigZombie pigman) pigman.becomeAngryAt(target);
        }
    }

    /** Looks for players only while it is angry. */
    static class AITargetAggressor extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<EntityPlayer> {
        public AITargetAggressor(EntityPigZombie pigman) {
            super(pigman, EntityPlayer.class, true);
        }

        @Override
        public boolean shouldExecute() {
            return ((EntityPigZombie) taskOwner).isAngry() && super.shouldExecute();
        }
    }
}
