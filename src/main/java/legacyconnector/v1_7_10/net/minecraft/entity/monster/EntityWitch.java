package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.IRangedAttackMob;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10 witch: throws harming, slowness, poison and weakness potions; whether it is drinking is watcher slot 21. A plain one is the
 * modern witch; mods' witches (Botania's Gaia guardian) run here.
 */
public class EntityWitch extends EntityMob implements IRangedAttackMob {
    /** View of a modern witch. */
    public EntityWitch(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    private static final AttributeModifier mcc$drinkingPenalty =
            new AttributeModifier(java.util.UUID.fromString("5CD17E52-A79A-43D3-A529-90FDE04B181E"), "Drinking speed penalty", -0.25D, 0).setSaved(false);
    /** Ticks until the potion in its hand is drunk. */
    private int witchAttackTimer;

    public EntityWitch(World world) {
        super(world);
        // 1.7.10's constructor: a mod's witch inherits this task list
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIArrowAttack(this, 1.0D, 60, 10.0F));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget(this, EntityPlayer.class, 0, true));
    }

    /** Drinks what helps it: water breathing under water, fire resistance on fire, healing when hurt, swiftness to reach a target far off. */
    @Override
    public void onLivingUpdate() {
        World world = mcc$world();
        if (mcc$hosted() && world != null && !world.isRemote) {
            if (getAggressive()) {
                if (witchAttackTimer-- <= 0) {
                    setAggressive(false);
                    ItemStack held = getHeldItem();
                    setCurrentItemOrArmor(0, null);
                    if (held != null && held.getItem() == Items.potionitem) {
                        java.util.List<PotionEffect> effects = Items.potionitem.getEffects(held);
                        if (effects != null) for (PotionEffect effect : effects) addPotionEffect(new PotionEffect(effect));
                    }
                    getEntityAttribute(SharedMonsterAttributes.movementSpeed).removeModifier(mcc$drinkingPenalty);
                }
            } else {
                int potion = -1;
                if (rand.nextFloat() < 0.15F && isInsideOfMaterial(legacyconnector.v1_7_10.net.minecraft.block.material.Material.water) && !isPotionActive(Potion.waterBreathing)) potion = 8237;
                else if (rand.nextFloat() < 0.15F && isBurning() && !isPotionActive(Potion.fireResistance)) potion = 16307;
                else if (rand.nextFloat() < 0.05F && getHealth() < getMaxHealth()) potion = 16341;
                else if (rand.nextFloat() < 0.25F && mcc$wantsSpeed()) potion = 16274;
                else if (rand.nextFloat() < 0.25F && mcc$wantsSpeed()) potion = 16274;
                if (potion > -1) {
                    setCurrentItemOrArmor(0, new ItemStack(Items.potionitem, 1, potion));
                    witchAttackTimer = getHeldItem().getMaxItemUseDuration();
                    setAggressive(true);
                    var speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
                    speed.removeModifier(mcc$drinkingPenalty);
                    speed.applyModifier(mcc$drinkingPenalty);
                }
            }
            if (rand.nextFloat() < 7.5E-4F) world.setEntityState(this, (byte) 15);
        }
        super.onLivingUpdate();
    }

    private boolean mcc$wantsSpeed() {
        EntityLivingBase target = getAttackTarget();
        return target != null && !isPotionActive(Potion.moveSpeed) && target.getDistanceSqToEntity(this) > 121.0D;
    }

    /** Client: the sparkles over its hat. */
    @Override
    public void handleHealthUpdate(byte state) {
        if (state != 15 || !mcc$hosted()) {
            super.handleHealthUpdate(state);
            return;
        }
        for (int i = 0; i < rand.nextInt(35) + 10; ++i) {
            mcc$world().spawnParticle("witchMagic", mcc$get$posX(this) + rand.nextGaussian() * 0.12999999523162842D,
                    mcc$get$boundingBox(this).maxY + 0.5D + rand.nextGaussian() * 0.12999999523162842D,
                    mcc$get$posZ(this) + rand.nextGaussian() * 0.12999999523162842D, 0.0D, 0.0D, 0.0D);
        }
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("applyPotionDamageCalculations") || super.mcc$answers(method);
    }

    /** Its own magic does nothing to it, other magic little. */
    @Override
    protected float applyPotionDamageCalculations(DamageSource source, float amount) {
        float left = super.applyPotionDamageCalculations(source, amount);
        if (!mcc$hosted() || source == null) return left;
        if (source.getEntity() == this) left = 0.0F;
        return source.isMagicDamage() ? (float) (left * 0.15D) : left;
    }

    /** One to three times up to two of one thing (more with looting) of glowstone, sugar, redstone, spider eye, glass bottle, gunpowder and, twice as often, sticks. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Item[] drops = {Items.glowstone_dust, Items.sugar, Items.redstone, Items.spider_eye, Items.glass_bottle, Items.gunpowder, Items.stick, Items.stick};
        for (int kinds = rand.nextInt(3) + 1; kinds > 0; --kinds) {
            int count = rand.nextInt(3);
            Item item = drops[rand.nextInt(drops.length)];
            if (looting > 0) count += rand.nextInt(looting + 1);
            for (int i = 0; i < count; ++i) dropItem(item, 1);
        }
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        getDataWatcher().addObject(21, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(26.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    public void setAggressive(boolean aggressive) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Witch witch && !mcc$hosted()) {
            witch.setUsingItem(aggressive);
            return;
        }
        getDataWatcher().updateObject(21, (byte) (aggressive ? 1 : 0));
    }

    public boolean getAggressive() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Witch w && !mcc$hosted()) return w.isDrinkingPotion();
        return getDataWatcher().getWatchableObjectByte(21) == 1;
    }

    @Override
    protected String getLivingSound() {
        return "mob.witch.idle";
    }

    @Override
    protected String getHurtSound() {
        return "mob.witch.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.witch.death";
    }

    @Override
    public void attackEntityWithRangedAttack(EntityLivingBase target, float distanceFactor) {
        if (getAggressive()) return;
        World world = mcc$world();
        EntityPotion potion = new EntityPotion(world, this, 32732);
        mcc$set$rotationPitch(potion, mcc$get$rotationPitch(potion) + 20.0F);
        double dx = mcc$get$posX(target) + mcc$get$motionX(target) - mcc$get$posX(this);
        double dy = mcc$get$posY(target) + target.getEyeHeight() - 1.100000023841858D - mcc$get$posY(this);
        double dz = mcc$get$posZ(target) + mcc$get$motionZ(target) - mcc$get$posZ(this);
        float dist = (float) Math.sqrt(dx * dx + dz * dz);
        if (dist >= 8.0F && !target.isPotionActive(legacyconnector.v1_7_10.net.minecraft.potion.Potion.moveSlowdown)) potion.setPotionDamage(32698);
        else if (target.getHealth() >= 8.0F && !target.isPotionActive(legacyconnector.v1_7_10.net.minecraft.potion.Potion.poison)) potion.setPotionDamage(32660);
        else if (dist <= 3.0F && !target.isPotionActive(legacyconnector.v1_7_10.net.minecraft.potion.Potion.weakness) && rand.nextFloat() < 0.25F) potion.setPotionDamage(32696);
        potion.setThrowableHeading(dx, dy + dist * 0.2F, dz, 0.75F, 8.0F);
        world.spawnEntityInWorld(potion);
    }
}
