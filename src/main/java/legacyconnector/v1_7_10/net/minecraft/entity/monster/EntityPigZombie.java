package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 zombie pigman: a zombie that is immune to fire. */
public class EntityPigZombie extends EntityZombie {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityPigZombie(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityPigZombie(World world) {
        super(world);
        this.isImmuneToFire = true;
    }

    /** Anywhere there is room, whatever the light, but in no peaceful world. */
    @Override
    public boolean getCanSpawnHere() {
        return !mcc$peaceful() && mcc$freeSpot();
    }

    /** Anger level of a mod's pigman (ticks it stays angry). */
    private int angerLevel;

    /** Turns hostile towards the entity (for 20-40 seconds); a modern zombified piglin gets angry by its own rules. */
    public void becomeAngryAt(legacyconnector.v1_7_10.net.minecraft.entity.Entity target) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.zombie.ZombifiedPiglin piglin && !mcc$hosted()) {
            if (target != null && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living) {
                piglin.setTarget(living);
                piglin.setPersistentAngerTarget(living.getUUID());
                piglin.startPersistentAngerTimer();
            }
            return;
        }
        entityToAttack = target;
        angerLevel = 400 + rand.nextInt(400);
        randomSoundDelay = rand.nextInt(40);
    }

    /** 1.7.10: zombie pigmen keep the old AI (it walks at the fixed old-AI speed). */
    @Override
    public boolean isAIEnabled() {
        return false;
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setShort("Anger", (short) (mcc$entity instanceof net.minecraft.world.entity.monster.zombie.ZombifiedPiglin p && !mcc$hosted() ? p.getRemainingPersistentAngerTime() : angerLevel));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag, "Anger")) return;
        if (mcc$entity instanceof net.minecraft.world.entity.monster.zombie.ZombifiedPiglin p && !mcc$hosted()) p.setRemainingPersistentAngerTime(tag.getShort("Anger"));
        else angerLevel = tag.getShort("Anger");
    }

    private static final java.util.UUID field_110189_bq = java.util.UUID.fromString("49455A49-7EC5-45BA-B886-3B90B23A1718");
    private static final AttributeModifier field_110190_br = new AttributeModifier(field_110189_bq, "Attacking speed boost", 0.45D, 0).setSaved(false);
    /** Ticks until its angry cry. */
    private int randomSoundDelay;
    /** The target the speed was last set for. */
    private Entity field_110191_bu;

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(field_110186_bp).setBaseValue(0.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.5D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(5.0D);
    }

    /** Faster while it has a target; it cries out a moment after it got angry. */
    @Override
    public void onUpdate() {
        if (mcc$hosted()) {
            if (field_110191_bu != entityToAttack && !mcc$world().isRemote) {
                var speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
                speed.removeModifier(field_110190_br);
                if (entityToAttack != null) speed.applyModifier(field_110190_br);
            }
            field_110191_bu = entityToAttack;
            if (randomSoundDelay > 0 && --randomSoundDelay == 0) {
                playSound("mob.zombiepig.zpigangry", getSoundVolume() * 2.0F, ((rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F) * 1.8F);
            }
        }
        super.onUpdate();
    }

    /** Peaceful until it was made angry. */
    @Override
    protected Entity findPlayerToAttack() {
        return angerLevel == 0 ? null : super.findPlayerToAttack();
    }

    /** Hit by a player, it and every other within 32 blocks turn on that player. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable()) return false;
        if (source.getEntity() instanceof EntityPlayer player) {
            for (Object near : mcc$world().getEntitiesWithinAABBExcludingEntity(this, mcc$get$boundingBox(this).expand(32.0D, 32.0D, 32.0D))) {
                if (near instanceof EntityPigZombie other) other.becomeAngryAt(player);
            }
            becomeAngryAt(player);
        }
        return super.attackEntityFrom(source, amount);
    }

    @Override
    public boolean interact(EntityPlayer player) {
        return false;
    }

    @Override
    protected void addRandomArmor() {
        setCurrentItemOrArmor(0, new ItemStack(Items.golden_sword));
    }

    /** Set up as a zombie, but never as a villager, and it settles nothing for the others of its group. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        super.onSpawnWithEgg(data);
        setVillager(false);
        return data;
    }

    @Override
    public void initCreature() {
        super.initCreature();
        setVillager(false);
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int n = rand.nextInt(2 + looting);
        for (int i = 0; i < n; i++) dropItem(Items.rotten_flesh, 1);
        n = rand.nextInt(2 + looting);
        for (int i = 0; i < n; i++) dropItem(Items.gold_nugget, 1);
    }

    @Override
    protected void dropRareDrop(int looting) {
        dropItem(Items.gold_ingot, 1);
    }

    @Override
    protected String getLivingSound() {
        return "mob.zombiepig.zpig";
    }

    @Override
    protected String getHurtSound() {
        return "mob.zombiepig.zpighurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.zombiepig.zpigdeath";
    }
}
