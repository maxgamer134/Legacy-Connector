package legacyconnector.v1_12_2.net.minecraft.entity.passive;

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

/** 1.12.2 skeleton horse (undead). */
public class EntitySkeletonHorse extends AbstractHorse {
    public EntitySkeletonHorse(World world) {
        super(world);
        mcc$kindSize(1.3964844F, 1.6F);
    }

    protected EntitySkeletonHorse(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.equine.SkeletonHorse mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.equine.SkeletonHorse m ? m : null;
    }

    /** Phantom: how long the skeleton trap has been waiting (it disappears after 18000 ticks). */
    @Deprecated
    public int skeletonTrapTime;
    private int mcc$local_skeletonTrapTime;

    public static int mcc$get$skeletonTrapTime(EntitySkeletonHorse e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SKELETON_HORSE_SKELETON_TRAP_TIME.getInt(m) : e.mcc$local_skeletonTrapTime;
    }

    public static void mcc$set$skeletonTrapTime(EntitySkeletonHorse e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SKELETON_HORSE_SKELETON_TRAP_TIME.set(m, v);
        else e.mcc$local_skeletonTrapTime = v;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute getCreatureAttribute() {
        return legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEAD;
    }

    public boolean isTrap() {
        var h = mcc$self();
        return h != null ? h.isTrap() : mcc$trap;
    }

    public void setTrap(boolean trap) {
        var h = mcc$self();
        if (h != null) h.setTrap(trap);
        if (h != null || trap == mcc$trap) return;
        mcc$trap = trap;
        if (trap) tasks.addTask(1, mcc$trapAI = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISkeletonRiders(this));
        else tasks.removeTask(mcc$trapAI);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (mcc$hosted()) super.getAmbientSound();
        return legacy(SoundEvents.SKELETON_HORSE_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        if (mcc$hosted()) super.getHurtSound(source);
        return legacy(SoundEvents.SKELETON_HORSE_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        if (mcc$hosted()) super.getDeathSound();
        return legacy(SoundEvents.SKELETON_HORSE_DEATH);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(15.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.20000000298023224D);
        getEntityAttribute(JUMP_STRENGTH).setBaseValue(getModifiedJumpStrength());
    }

    @Override
    public boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return mcc$hosted() ? mcc$undeadInteract(player, hand) : super.processInteract(player, hand);
    }

    @Override
    public double getMountedYOffset() {
        return super.getMountedYOffset() - 0.1875D;
    }

    /** A trap nobody walks into goes away. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (mcc$hosted() && isTrap() && mcc$local_skeletonTrapTime++ >= 18000) setDead();
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/skeleton_horse");
    }

    private boolean mcc$trap;
    private legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISkeletonRiders mcc$trapAI;

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        tag.setBoolean("SkeletonTrap", isTrap());
        tag.setInteger("SkeletonTrapTime", mcc$get$skeletonTrapTime(this));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        setTrap(tag.getBoolean("SkeletonTrap"));
        mcc$set$skeletonTrapTime(this, tag.getInteger("SkeletonTrapTime"));
    }
}
