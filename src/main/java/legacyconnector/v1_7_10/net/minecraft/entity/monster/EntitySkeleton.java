package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.stats.AchievementList;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderHell;

/** 1.7.10 skeleton: the type (0 skeleton, 1 wither skeleton) lives in watcher slot 13. */
public class EntitySkeleton extends EntityMob implements legacyconnector.v1_7_10.net.minecraft.entity.IRangedAttackMob {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntitySkeleton(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntitySkeleton(World world) {
        super(world);
        // 1.7.10's constructor: a mod's skeleton inherits these tasks; without them it stands still and never picks a target
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIRestrictSun(this));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFleeSun(this, 1.0D));
        tasks.addTask(5, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 8.0F));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 0, true));
        mcc$kindSize(0.6F, 1.8F);
        if (mcc$entity != null && !mcc$entity.level().isClientSide()) setCombatTask();
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
    }

    @Override
    protected void addRandomArmor() {
        super.addRandomArmor();
        setCurrentItemOrArmor(0, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.bow));
    }

    /** A spawned skeleton: in the Nether four of five are wither skeletons with a stone sword, the others get armour and a bow. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        if (!mcc$hosted()) {
            addRandomArmor();
            enchantEquipment();
            setCombatTask();
        } else if (!mcc$world().isRemote && !Ids.before16(getClass())) {
            mcc$equip(0.55F * mcc$localDifficulty());
        }
        return data;
    }

    /** 1.5.2 and older set a spawned mob up here, and a mod's own method took the place of this one. */
    @Override
    public void initCreature() {
        if (mcc$hosted() && !mcc$world().isRemote && Ids.before16(getClass())) mcc$equip(mcc$oldPickUpChance());
    }

    private void mcc$equip(float pickUpChance) {
        mcc$attacks();
        if (World.mcc$get$provider(mcc$world()) instanceof WorldProviderHell && getRNG().nextInt(5) > 0) {
            tasks.addTask(4, aiAttackOnCollide);
            setSkeletonType(1);
            setCurrentItemOrArmor(0, new ItemStack(Items.stone_sword));
            if (!Ids.before16(getClass())) getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(4.0D);
        } else {
            tasks.addTask(4, aiArrowAttack);
            addRandomArmor();
            enchantEquipment();
        }
        setCanPickUpLoot(rand.nextFloat() < pickUpChance);
        mcc$wearPumpkin();
    }

    @Override
    public boolean mcc$answers(String method) {
        return switch (method) {
            case "playStepSound", "updateRidden", "getYOffset" -> true;
            default -> super.mcc$answers(method);
        };
    }

    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) {
            mcc$burnInDaylight();
            if (mcc$world().isRemote && getSkeletonType() == 1) setSize(0.72F, 2.34F);
        }
        super.onLivingUpdate();
    }

    /** It faces the way its mount does. */
    @Override
    public void updateRidden() {
        super.updateRidden();
        if (mcc$get$ridingEntity(this) instanceof EntityCreature mount) mcc$set$renderYawOffset(this, mcc$get$renderYawOffset(mount));
    }

    @Override
    public double getYOffset() {
        return mcc$hosted() ? super.getYOffset() - 0.5D : super.getYOffset();
    }

    /** Shot by a player from 50 blocks away or more: the sniper achievement. */
    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (mcc$hosted() && source.getSourceOfDamage() instanceof EntityArrow && source.getEntity() instanceof EntityPlayer player) {
            double dx = mcc$get$posX(player) - mcc$get$posX(this), dz = mcc$get$posZ(player) - mcc$get$posZ(this);
            if (dx * dx + dz * dz >= 2500.0D) player.triggerAchievement(AchievementList.snipeSkeleton);
        }
    }

    @Override
    public boolean attackEntityAsMob(Entity target) {
        if (!super.attackEntityAsMob(target)) return false;
        if (mcc$hosted() && getSkeletonType() == 1 && target instanceof EntityLivingBase living) living.addPotionEffect(new PotionEffect(Potion.wither.id, 200));
        return true;
    }

    @Override
    protected Item getDropItem() {
        return Items.arrow;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        boolean wither = getSkeletonType() == 1;
        int n = wither ? rand.nextInt(3 + looting) - 1 : rand.nextInt(3 + looting);
        for (int i = 0; i < n; i++) dropItem(wither ? Items.coal : Items.arrow, 1);
        n = rand.nextInt(3 + looting);
        for (int i = 0; i < n; i++) dropItem(Items.bone, 1);
    }

    @Override
    protected void dropRareDrop(int looting) {
        if (getSkeletonType() == 1) entityDropItem(new ItemStack(Items.skull, 1, 1), 0.0F);
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEAD;
    }

    @Override
    protected String getLivingSound() {
        return "mob.skeleton.say";
    }

    @Override
    protected String getHurtSound() {
        return "mob.skeleton.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.skeleton.death";
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.skeleton.step", 0.15F, 1.0F);
    }

    @Override
    public void setCurrentItemOrArmor(int slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        super.setCurrentItemOrArmor(slot, stack);
        if (slot == 0 && mcc$hosted() && !mcc$entity.level().isClientSide()) setCombatTask();
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (tag.hasKey("SkeletonType")) setSkeletonType(tag.getByte("SkeletonType"));
        setCombatTask();
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setByte("SkeletonType", (byte) getSkeletonType());
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(13, (byte) 0);
    }

    public int getSkeletonType() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton s && !mcc$hosted())
            return org.kylebeep.legacyconnector.core.EntityKinds.typeOf(s) == net.minecraft.world.entity.EntityType.WITHER_SKELETON ? 1 : 0;
        return dataWatcher.getWatchableObjectByte(13);
    }

    /** A vanilla skeleton becomes the modern entity of that type; a mod's own keeps the value. */
    public void setSkeletonType(int type) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton s && !mcc$hosted()) {
            if (type != getSkeletonType()) org.kylebeep.legacyconnector.core.EntityKinds.become(s, type == 1 ? net.minecraft.world.entity.EntityType.WITHER_SKELETON
                    : net.minecraft.world.entity.EntityType.SKELETON, e -> org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.bind(this, e));
            return;
        }
        dataWatcher.updateObject(13, (byte) type);
        isImmuneToFire = type == 1;
        if (type == 1) setSize(0.72F, 2.34F);
        else setSize(0.6F, 1.8F);
    }

    private legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIArrowAttack aiArrowAttack;
    private legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide aiAttackOnCollide;

    private void mcc$attacks() {
        if (aiArrowAttack != null) return;
        aiArrowAttack = new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIArrowAttack(this, 1.0D, 20, 60, 15.0F);
        aiAttackOnCollide = new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide(this, EntityPlayer.class, 1.2D, false);
    }

    /**
     * Picks the attack for what it holds: arrows with a bow, melee otherwise (a modern skeleton re-picks its own weapon goal).
     */
    public void setCombatTask() {
        if (!mcc$hosted()) {
            if (mcc$entity instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton s) s.reassessWeaponGoal();
            return;
        }
        mcc$attacks();
        tasks.removeTask(aiAttackOnCollide);
        tasks.removeTask(aiArrowAttack);
        var held = getHeldItem();
        if (held != null && held.getItem() == legacyconnector.v1_7_10.net.minecraft.init.Items.bow) tasks.addTask(4, aiArrowAttack);
        else tasks.addTask(4, aiAttackOnCollide);
    }

    /** Shoots an arrow at the target (stronger with Power, knocking back with Punch, burning with Flame or as a wither skeleton). */
    @Override
    public void attackEntityWithRangedAttack(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        if (!mcc$hosted()) {
            if (mcc$entity instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton s && target != null
                    && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living) {
                s.performRangedAttack(living, distanceFactor);
            }
            return;
        }
        legacyconnector.v1_7_10.net.minecraft.world.World world = mcc$world();
        int difficulty = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$difficultySetting(world).getDifficultyId();
        var arrow = new legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow(world, this, target, 1.6F, 14 - difficulty * 4);
        var held = getHeldItem();
        int power = legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(48, held);
        int punch = legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(49, held);
        arrow.setDamage(distanceFactor * 2.0F + rand.nextGaussian() * 0.25D + difficulty * 0.11F);
        if (power > 0) arrow.setDamage(arrow.getDamage() + power * 0.5D + 0.5D);
        if (punch > 0) arrow.setKnockbackStrength(punch);
        if (legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(50, held) > 0 || getSkeletonType() == 1) arrow.setFire(100);
        playSound("random.bow", 1.0F, 1.0F / (getRNG().nextFloat() * 0.4F + 0.8F));
        world.spawnEntityInWorld(arrow);
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }
}
