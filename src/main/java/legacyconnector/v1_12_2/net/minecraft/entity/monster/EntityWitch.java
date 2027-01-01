package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import legacyconnector.v1_12_2.net.minecraft.init.PotionTypes;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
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

/** 1.12.2 witch: throws harmful splash potions and drinks helpful ones. */
public class EntityWitch extends EntityMob implements legacyconnector.v1_12_2.net.minecraft.entity.IRangedAttackMob {
    public EntityWitch(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.95F);
    }

    protected EntityWitch(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Witch mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Witch m ? m : null;
    }

    /** Phantom: the ticks until the witch has finished its potion. */
    @Deprecated
    public int potionUseTimer;
    private int mcc$local_potionUseTimer;

    public static int mcc$get$potionUseTimer(EntityWitch e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.WITCH_POTION_USE_TIMER.getInt(m) : e.mcc$local_potionUseTimer;
    }

    public static void mcc$set$potionUseTimer(EntityWitch e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.WITCH_POTION_USE_TIMER.set(m, v);
        else e.mcc$local_potionUseTimer = v;
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackRanged(this, 1.0D, 60, 10.0F));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(26.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.25D);
    }

    /** Whether the witch holds back its throws while it drinks. */
    public void setDrinkingPotion(boolean drinking) {
        var m = mcc$self();
        if (m != null) m.setUsingItem(drinking);
        else dataManager.set(IS_DRINKING, drinking);
    }

    public boolean isDrinkingPotion() {
        var m = mcc$self();
        return m != null ? m.isDrinkingPotion() : dataManager.get(IS_DRINKING);
    }

    /** Throws a splash potion at the target (harming, or slowness/poison/weakness by distance and state; verbatim 1.12 choice). */
    @Override
    public void attackEntityWithRangedAttack(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        var m = mcc$entity;
        if (m == null || isDrinkingPotion() || target == null || target.mcc$entity == null) return;
        if (m instanceof net.minecraft.world.entity.monster.RangedAttackMob ranged && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l && !mcc$hosted()) {
            ranged.performRangedAttack(l, distanceFactor);
            return;
        }
        var t = target.mcc$entity;
        double dy = t.getEyeY() - 1.100000023841858D;
        double dx = t.getX() + t.getDeltaMovement().x - m.getX();
        double ddy = dy - m.getY();
        double dz = t.getZ() + t.getDeltaMovement().z - m.getZ();
        float f = (float) Math.sqrt(dx * dx + dz * dz);
        var potion = net.minecraft.world.item.alchemy.Potions.HARMING;
        if (f >= 8.0F && !(t instanceof net.minecraft.world.entity.LivingEntity le && le.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN))) {
            potion = net.minecraft.world.item.alchemy.Potions.SLOWNESS;
        } else if (t instanceof net.minecraft.world.entity.LivingEntity le && le.getHealth() >= 8.0F && !le.hasEffect(net.minecraft.world.effect.MobEffects.POISON)) {
            potion = net.minecraft.world.item.alchemy.Potions.POISON;
        } else if (f <= 3.0F && !(t instanceof net.minecraft.world.entity.LivingEntity le && le.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS))
                && rand.nextFloat() < 0.25F) {
            potion = net.minecraft.world.item.alchemy.Potions.WEAKNESS;
        }
        var thrown = new net.minecraft.world.entity.projectile.ThrownPotion(m.level(), (net.minecraft.world.entity.LivingEntity) m);
        thrown.setItem(net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.SPLASH_POTION, potion));
        thrown.setXRot(thrown.getXRot() + 20.0F);
        thrown.shoot(dx, ddy + f * 0.2F, dz, 0.75F, 8.0F);
        m.level().playSound(null, m.getX(), m.getY(), m.getZ(), SoundEvents.WITCH_THROW, m.getSoundSource(), 1.0F, 0.8F + rand.nextFloat() * 0.4F);
        m.level().addFreshEntity(thrown);
    }

    @Override
    public void setSwingingArms(boolean swinging) {
    }

    @Override
    public float getEyeHeight() {
        return 1.62F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.WITCH_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.WITCH_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.WITCH_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/witch");
    }

    private static final java.util.UUID MODIFIER_UUID = java.util.UUID.fromString("5CD17E52-A79A-43D3-A529-90FDE04B181E");
    private static final legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier MODIFIER =
            new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(MODIFIER_UUID, "Drinking speed penalty", -0.25D, 0).setSaved(false);
    private static final DataParameter<Boolean> IS_DRINKING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityWitch.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.Witch.class, "DATA_USING_ITEM");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(IS_DRINKING, false);
    }

    /** Drinks what it needs: air, cold, health or speed. */
    @Override
    public void onLivingUpdate() {
        World world = mcc$get$world(this);
        if (mcc$hosted() && world != null && !world.isRemote) {
            if (isDrinkingPotion()) {
                mcc$set$potionUseTimer(this, mcc$get$potionUseTimer(this) - 1);
                if (mcc$get$potionUseTimer(this) < 0) mcc$drunk();
            } else {
                mcc$drinkWhatItNeeds(world);
            }
            if (rand.nextFloat() < 7.5E-4F) world.setEntityState(this, (byte) 15);
        }
        super.onLivingUpdate();
    }

    private void mcc$drunk() {
        setDrinkingPotion(false);
        var potion = getHeldItemMainhand();
        setItemStackToSlot(EntityEquipmentSlot.MAINHAND, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        if (potion.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.POTIONITEM) {
            for (var effect : legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getEffectsFromStack(potion)) {
                addPotionEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(effect));
            }
        }
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).removeModifier(MODIFIER);
    }

    private void mcc$drinkWhatItNeeds(World world) {
        legacyconnector.v1_12_2.net.minecraft.potion.PotionType type = null;
        if (rand.nextFloat() < 0.15F && isInsideOfMaterial(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER) && !isPotionActive(MobEffects.WATER_BREATHING)) {
            type = PotionTypes.WATER_BREATHING;
        } else if (rand.nextFloat() < 0.15F && (isBurning() || getLastDamageSource() != null && getLastDamageSource().isFireDamage()) && !isPotionActive(MobEffects.FIRE_RESISTANCE)) {
            type = PotionTypes.FIRE_RESISTANCE;
        } else if (rand.nextFloat() < 0.05F && getHealth() < getMaxHealth()) {
            type = PotionTypes.HEALING;
        } else if (rand.nextFloat() < 0.5F && getAttackTarget() != null && !isPotionActive(MobEffects.SPEED) && getAttackTarget().getDistanceSq(this) > 121.0D) {
            type = PotionTypes.SWIFTNESS;
        }
        if (type == null) return;
        setItemStackToSlot(EntityEquipmentSlot.MAINHAND, legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.addPotionToItemStack(
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.POTIONITEM), type));
        mcc$set$potionUseTimer(this, getHeldItemMainhand().getMaxItemUseDuration());
        setDrinkingPotion(true);
        world.playSound(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), legacy(SoundEvents.WITCH_DRINK), getSoundCategory(), 1.0F, 0.8F + rand.nextFloat() * 0.4F);
        var speed = getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED);
        speed.removeModifier(MODIFIER);
        speed.applyModifier(MODIFIER);
    }

    /** Its own potions do nothing to it, other magic little. */
    @Override
    protected float applyPotionDamageCalculations(DamageSource source, float amount) {
        amount = super.applyPotionDamageCalculations(source, amount);
        if (!mcc$hosted()) return amount;
        if (source.getTrueSource() == this) amount = 0.0F;
        return source.isMagicDamage() ? (float) (amount * 0.15D) : amount;
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (!mcc$hosted() || id != 15) {
            super.handleStatusUpdate(id);
            return;
        }
        World world = mcc$get$world(this);
        for (int i = 0; i < rand.nextInt(35) + 10; ++i) {
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL_WITCH, mcc$get$posX(this) + rand.nextGaussian() * 0.12999999523162842D,
                    getEntityBoundingBox().maxY + 0.5D + rand.nextGaussian() * 0.12999999523162842D, mcc$get$posZ(this) + rand.nextGaussian() * 0.12999999523162842D, 0.0D, 0.0D, 0.0D);
        }
    }
}
