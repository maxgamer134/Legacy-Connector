package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.block.BlockColored;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGhast;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemFood;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 wolf: angry is bit 2 of watcher slot 16, collar colour is slot 20. */
public class EntityWolf extends EntityTameable {
    private float tilt, prevTilt;
    private boolean isWet, isShaking;
    private float timeWolfIsShaking, prevTimeWolfIsShaking;

    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityWolf(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityWolf(World world) {
        super(world);
        mcc$kindSize(0.6F, 0.8F);
        mcc$avoidWater();
        mcc$vanillaTasks();
    }

    /** The AI of the 1.7.10 constructor: mods' subclasses inherit it (and some look the tasks up to replace them). */
    private void mcc$vanillaTasks() {
        tasks.addTask(2, aiSit);
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILeapAtTarget(this, 0.4F));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide(this, 1.0D, true));
        tasks.addTask(5, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowOwner(this, 1.0D, 10.0F, 2.0F));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(8, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBeg(this, 8.0F));
        tasks.addTask(9, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 8.0F));
        tasks.addTask(9, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIOwnerHurtByTarget(this));
        targetTasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIOwnerHurtTarget(this));
        targetTasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true));
        targetTasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITargetNonTamed(this, EntitySheep.class, 200, false));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(8.0D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.30000001192092896D);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(18, 0.0F);
        dataWatcher.addObject(19, (byte) 0);
        dataWatcher.addObject(20, (byte) 14); // red wool: 1.7.10 turned red dye's 1 into it (BlockColored.func_150032_b)
    }

    @Override
    public EntityAgeable createChild(EntityAgeable mate) {
        EntityWolf child = new EntityWolf(mcc$world());
        String owner = func_152113_b();
        if (owner != null && !owner.trim().isEmpty()) {
            child.func_152115_b(owner);
            child.setTamed(true);
        }
        return child;
    }

    /** The angle of the wolf's tail: raised while it is tame and healthy, drooping as its health falls; stiff when wild. */
    public float getTailRotation() {
        if (isAngry()) return 1.5393804F;
        return isTamed() ? (0.55F - (20.0F - getHealth()) * 0.02F) * (float) Math.PI : 0.62831855F;
    }

    public boolean isAngry() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) return w.isAngry();
        return (dataWatcher.getWatchableObjectByte(16) & 2) != 0;
    }

    public void setAngry(boolean angry) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) {
            if (angry) w.startPersistentAngerTimer();
            else w.stopBeingAngry();
            return;
        }
        byte flags = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, (byte) (angry ? flags | 2 : flags & -3));
    }

    public int getCollarColor() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) return w.getCollarColor().getId();
        return dataWatcher.getWatchableObjectByte(20) & 15;
    }

    public void setCollarColor(int color) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) {
            org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setCollarColor(w, net.minecraft.world.item.DyeColor.byId(color & 15));
            return;
        }
        dataWatcher.updateObject(20, (byte) (color & 15));
    }

    /** Begging: tilts its head at a player holding food (watcher slot 19; a modern wolf's own "interested" flag). */
    public void func_70918_i(boolean begging) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) w.setIsInterested(begging);
        else dataWatcher.updateObject(19, (byte) (begging ? 1 : 0));
    }

    public boolean func_70922_bv() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) return w.isInterested();
        return dataWatcher.getWatchableObjectByte(19) == 1;
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** The head tilt (radians) of a wolf begging for food. */
    public float getInterestedAngle(float partialTicks) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) return w.getHeadRollAngle(partialTicks);
        return (prevTilt + (tilt - prevTilt) * partialTicks) * 0.15F * (float) Math.PI;
    }

    /** The roll (radians) of a body part while the wolf shakes itself dry; {@code offset} delays the part. */
    public float getShakeAngle(float partialTicks, float offset) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) return w.getBodyRollAngle(partialTicks, offset);
        float f = MathHelper.clamp_float((prevTimeWolfIsShaking + (timeWolfIsShaking - prevTimeWolfIsShaking) * partialTicks + offset) / 1.8F, 0.0F, 1.0F);
        return MathHelper.sin(f * (float) Math.PI) * MathHelper.sin(f * (float) Math.PI * 11.0F) * 0.15F * (float) Math.PI;
    }

    /** Whether the wolf is wet, from the water until it has shaken itself dry. */
    public boolean getWolfShaking() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) return w.getBodyRollAngle(1.0F, 0.0F) != 0.0F;
        return isWet;
    }

    /** How dark the wet fur is drawn (1 dry). */
    public float getShadingWhileShaking(float partialTicks) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.Wolf w && !mcc$hosted()) return w.getWetShade(partialTicks);
        return 0.75F + (prevTimeWolfIsShaking + (timeWolfIsShaking - prevTimeWolfIsShaking) * partialTicks) / 2.0F * 0.25F;
    }

    /** 1.7.10 and 1.6.4: a wild one does after two minutes. 1.5.2: an angry one that is not tame; 1.4.7 and 1.2.5: an angry one. */
    @Override
    protected boolean canDespawn() {
        if (legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass())) {
            return isAngry() && !("1.5.2".equals(legacyconnector.v1_6_4.net.minecraft.util.Ids.versionOf(getClass())) && isTamed());
        }
        return !isTamed() && mcc$get$ticksExisted(this) > 2400;
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setBoolean("Angry", isAngry());
        tag.setByte("CollarColor", (byte) getCollarColor());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$hasRead(tag, "Angry", "AngerTime")) return;
        setAngry(tag.getBoolean("Angry"));
        if (tag.hasKey("CollarColor", 99)) setCollarColor(tag.getByte("CollarColor"));
    }

    /** Tame it has 20 health, wild 8. */
    @Override
    public void setTamed(boolean tamed) {
        super.setTamed(tamed);
        if (mcc$hosted()) getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(tamed ? 20.0D : 8.0D);
    }

    /** One without a target calms down, a wild one with a target is angry. */
    @Override
    public void setAttackTarget(EntityLivingBase target) {
        super.setAttackTarget(target);
        if (!mcc$hosted()) return;
        if (target == null) setAngry(false);
        else if (!isTamed()) setAngry(true);
    }

    /** What the owner sees of its health (the tail) and what a meal is measured by. */
    @Override
    protected void updateAITick() {
        dataWatcher.updateObject(18, Float.valueOf(getHealth()));
    }

    @Override
    protected String getLivingSound() {
        if (isAngry()) return "mob.wolf.growl";
        if (rand.nextInt(3) != 0) return "mob.wolf.bark";
        return isTamed() && dataWatcher.getWatchableObjectFloat(18) < 10.0F ? "mob.wolf.whine" : "mob.wolf.panting";
    }

    @Override
    protected String getHurtSound() {
        return "mob.wolf.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.wolf.death";
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.wolf.step", 0.15F, 1.0F);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("playStepSound") || super.mcc$answers(method);
    }

    @Override
    protected Item getDropItem() {
        return Item.getItemById(-1);
    }

    /** Out of the water, on its feet and without a way to go, it shakes itself. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (mcc$hosted() && !mcc$world().isRemote && isWet && !isShaking && !hasPath() && mcc$get$onGround(this)) {
            isShaking = true;
            timeWolfIsShaking = prevTimeWolfIsShaking = 0.0F;
            mcc$world().setEntityState(this, (byte) 8);
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        prevTilt = tilt;
        tilt += ((func_70922_bv() ? 1.0F : 0.0F) - tilt) * 0.4F;
        if (isWet()) {
            isWet = true;
            isShaking = false;
            timeWolfIsShaking = prevTimeWolfIsShaking = 0.0F;
        } else if (isShaking) {
            if (timeWolfIsShaking == 0.0F) playSound("mob.wolf.shake", getSoundVolume(), (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            prevTimeWolfIsShaking = timeWolfIsShaking;
            timeWolfIsShaking += 0.05F;
            if (prevTimeWolfIsShaking >= 2.0F) {
                isWet = isShaking = false;
                timeWolfIsShaking = prevTimeWolfIsShaking = 0.0F;
            }
            if (timeWolfIsShaking > 0.4F) {
                float width = mcc$get$width(this), y = (float) mcc$get$boundingBox(this).minY;
                int drops = (int) (MathHelper.sin((timeWolfIsShaking - 0.4F) * (float) Math.PI) * 7.0F);
                for (int i = 0; i < drops; i++) {
                    float dx = (rand.nextFloat() * 2.0F - 1.0F) * width * 0.5F, dz = (rand.nextFloat() * 2.0F - 1.0F) * width * 0.5F;
                    mcc$world().spawnParticle("splash", mcc$get$posX(this) + dx, y + 0.8F, mcc$get$posZ(this) + dz, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
                }
            }
        }
    }

    @Override
    public void handleHealthUpdate(byte state) {
        if (state == 8 && mcc$hosted()) {
            isShaking = true;
            timeWolfIsShaking = prevTimeWolfIsShaking = 0.0F;
        } else {
            super.handleHealthUpdate(state);
        }
    }

    @Override
    public int getVerticalFaceSpeed() {
        return isSitting() ? 20 : super.getVerticalFaceSpeed();
    }

    @Override
    public int getMaxSpawnedInChunk() {
        return 8;
    }

    /** Hurt, it stands up; what is no player and no arrow hurts it about half. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable()) return false;
        Entity attacker = source.getEntity();
        aiSit.setSitting(false);
        if (attacker != null && !(attacker instanceof EntityPlayer) && !(attacker instanceof EntityArrow)) amount = (amount + 1.0F) / 2.0F;
        return super.attackEntityFrom(source, amount);
    }

    @Override
    public boolean attackEntityAsMob(Entity target) {
        return mcc$hosted() ? target.attackEntityFrom(DamageSource.causeMobDamage(this), isTamed() ? 4 : 2) : super.attackEntityAsMob(target);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        if (!mcc$hosted()) return super.isBreedingItem(stack);
        return stack != null && stack.getItem() instanceof ItemFood food && food.isWolfsFavoriteMeat();
    }

    /** Tame: meat heals it, dye colours its collar, its owner has it sit or stand up. Wild: a bone tames it one time in three. */
    @Override
    protected boolean interact(EntityPlayer player) {
        if (!mcc$hosted()) return super.interact(player);
        ItemStack held = player.inventory.getCurrentItem();
        World world = mcc$world();
        if (isTamed()) {
            if (held != null && held.getItem() instanceof ItemFood food) {
                if (food.isWolfsFavoriteMeat() && dataWatcher.getWatchableObjectFloat(18) < 20.0F) {
                    int healed = food.getHealAmount(held);
                    mcc$useOne(player, held);
                    heal(healed);
                    return true;
                }
            } else if (held != null && held.getItem() == Items.dye) {
                int color = BlockColored.func_150032_b(held.getItemDamage());
                if (color != getCollarColor()) {
                    setCollarColor(color);
                    mcc$useOne(player, held);
                    return true;
                }
            }
            if (func_152114_e(player) && !world.isRemote && !isBreedingItem(held)) {
                aiSit.setSitting(!isSitting());
                mcc$set$isJumping(this, false);
                setPathToEntity(null);
                setTarget(null);
                setAttackTarget(null);
            }
        } else if (held != null && held.getItem() == Items.bone && !isAngry()) {
            mcc$useOne(player, held);
            if (!world.isRemote) {
                if (rand.nextInt(3) == 0) {
                    setTamed(true);
                    setPathToEntity(null);
                    setAttackTarget(null);
                    aiSit.setSitting(true);
                    setHealth(20.0F);
                    func_152115_b(player.getUniqueID().toString());
                    playTameEffect(true);
                    world.setEntityState(this, (byte) 7);
                } else {
                    playTameEffect(false);
                    world.setEntityState(this, (byte) 6);
                }
            }
            return true;
        }
        return super.interact(player);
    }

    @Override
    public boolean canMateWith(EntityAnimal other) {
        if (!mcc$hosted()) return super.canMateWith(other);
        return other != this && isTamed() && other instanceof EntityWolf wolf && wolf.isTamed() && !wolf.isSitting() && isInLove() && wolf.isInLove();
    }

    /** Whom it attacks for its owner: no creeper or ghast, no other pet of the owner, no player the owner may not hurt, no tame horse. */
    @Override
    public boolean func_142018_a(EntityLivingBase target, EntityLivingBase owner) {
        if (target instanceof EntityCreeper || target instanceof EntityGhast) return false;
        if (target instanceof EntityWolf wolf && wolf.isTamed() && wolf.getOwner() == owner) return false;
        if (target instanceof EntityPlayer victim && owner instanceof EntityPlayer attacker && !attacker.canAttackPlayer(victim)) return false;
        return !(target instanceof EntityHorse horse && horse.isTame());
    }

    @Override
    public float getEyeHeight() {
        return mcc$hosted() ? mcc$get$height(this) * 0.8F : super.getEyeHeight();
    }
}
