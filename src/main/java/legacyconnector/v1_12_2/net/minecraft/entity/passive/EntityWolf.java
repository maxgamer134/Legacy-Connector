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

/** 1.12.2 wolf: views read the modern wolf (anger, collar, begging, wetness animations); mods' subclasses keep the 1.12 state. */
public class EntityWolf extends EntityTameable {
    public EntityWolf(World world) {
        super(world);
        mcc$kindSize(0.6F, 0.85F);
        if (!mcc$existingNativeView()) setTamed(false);
    }

    protected EntityWolf(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.Wolf mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.Wolf m ? m : null;
    }

    private static final DataParameter<Float> DATA_HEALTH_ID =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityWolf.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.FLOAT, net.minecraft.world.entity.animal.Wolf.class,
                    (v, m) -> m.getHealth(),
                    (v, m, value) -> {});
    private static final DataParameter<Boolean> BEGGING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityWolf.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.animal.Wolf.class, "DATA_INTERESTED_ID");
    private static final DataParameter<Integer> COLLAR_COLOR =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityWolf.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.Wolf.class,
                    (v, m) -> 15 - m.getCollarColor().getId(),
                    (v, m, value) -> v.setCollarColor(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byDyeDamage(value)));
    private float headRotationCourse;
    private float headRotationCourseOld;
    private boolean isWet;
    private boolean isShaking;
    private float timeWolfIsShaking;
    private float prevTimeWolfIsShaking;

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(DATA_HEALTH_ID, 1.0F); // what a new living entity's health is until its attributes are there; the AI step sets it
        dataManager.register(BEGGING, false);
        dataManager.register(COLLAR_COLOR, 14);
    }

    @Override
    protected void initEntityAI() {
        aiSit = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISit(this);
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, aiSit);
        tasks.addTask(3, new AIAvoidEntity(this, EntityLlama.class, 24.0F, 1.5D, 1.5D));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILeapAtTarget(this, 0.4F));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee(this, 1.0D, true));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowOwner(this, 1.0D, 10.0F, 2.0F));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBeg(this, 8.0F));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIOwnerHurtByTarget(this));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIOwnerHurtTarget(this));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true));
        targetTasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITargetNonTamed<>(this, EntityAnimal.class, false,
                e -> e instanceof EntitySheep || e instanceof EntityRabbit));
        targetTasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this,
                legacyconnector.v1_12_2.net.minecraft.entity.monster.AbstractSkeleton.class, false));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(8.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.30000001192092896D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(2.0D);
    }

    /** The wolf's anger was a third flag; the game's own counts it down. */
    @Override
    byte mcc$tameFlags(net.minecraft.world.entity.TamableAnimal animal) {
        return (byte) (super.mcc$tameFlags(animal) & ~2 | (isAngry() ? 2 : 0));
    }

    @Override
    void mcc$tameFlags(net.minecraft.world.entity.TamableAnimal animal, byte flags) {
        super.mcc$tameFlags(animal, (byte) (flags & ~2));
        if (isAngry() != ((flags & 2) != 0)) setAngry((flags & 2) != 0);
    }

    public boolean isAngry() {
        var m = mcc$self();
        if (m != null) return m.isAngry();
        Byte b = dataManager.get(TAMED);
        return b != null && (b & 2) != 0;
    }

    public void setAngry(boolean angry) {
        var m = mcc$self();
        if (m != null) {
            if (angry) m.startPersistentAngerTimer();
            else m.stopBeingAngry();
            return;
        }
        Byte b = dataManager.get(TAMED);
        byte v = b == null ? 0 : b;
        dataManager.set(TAMED, (byte) (angry ? v | 2 : v & -3));
    }

    /** A wild wolf is angry as long as it has a target; the game's own wolf keeps its anger itself. */
    @Override
    public void setAttackTarget(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        super.setAttackTarget(target);
        if (mcc$self() != null) return;
        if (target == null) setAngry(false);
        else if (!isTamed()) setAngry(true);
    }

    public legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor getCollarColor() {
        var m = mcc$self();
        if (m != null) return legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byMetadata(m.getCollarColor().getId());
        Integer c = dataManager.get(COLLAR_COLOR);
        return legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byDyeDamage(c == null ? 14 : c);
    }

    public void setCollarColor(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor color) {
        if (color == null) return;
        var m = mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setCollarColor(m, net.minecraft.world.item.DyeColor.byId(color.getMetadata()));
        else dataManager.set(COLLAR_COLOR, color.getDyeDamage());
    }

    public boolean isBegging() {
        var m = mcc$self();
        return m != null ? m.isInterested() : Boolean.TRUE.equals(dataManager.get(BEGGING));
    }

    public void setBegging(boolean begging) {
        dataManager.set(BEGGING, begging);
    }

    public boolean isWolfWet() {
        var m = mcc$self();
        return m != null ? m.isWet() : isWet;
    }

    /** Head tilt while begging (client animation). */
    public float getInterestedAngle(float partialTicks) {
        var m = mcc$self();
        if (m != null) return m.getHeadRollAngle(partialTicks);
        return (headRotationCourseOld + (headRotationCourse - headRotationCourseOld) * partialTicks) * 0.15F * (float) Math.PI;
    }

    /** Body roll while shaking off water (client animation). */
    public float getShakeAngle(float partialTicks, float offset) {
        var m = mcc$self();
        if (m != null) return m.getBodyRollAngle(partialTicks, offset);
        float f = (prevTimeWolfIsShaking + (timeWolfIsShaking - prevTimeWolfIsShaking) * partialTicks + offset) / 1.8F;
        f = Math.max(0.0F, Math.min(1.0F, f));
        return (float) (Math.sin(f * Math.PI) * Math.sin(f * Math.PI * 11.0D) * 0.15F * Math.PI);
    }

    /** How dark the wolf's fur is while wet (client rendering): 0.75 fading to 1 as it shakes the water off. */
    public float getShadingWhileWet(float partialTicks) {
        var m = mcc$self();
        if (m != null) return m.getWetShade(partialTicks);
        return 0.75F + (prevTimeWolfIsShaking + (timeWolfIsShaking - prevTimeWolfIsShaking) * partialTicks) / 2.0F * 0.25F;
    }

    public float getTailRotation() {
        var m = mcc$self();
        if (m != null) return m.getTailAngle();
        if (isAngry()) return 1.5393804F;
        return isTamed() ? (0.55F - (getMaxHealth() - dataManager.get(DATA_HEALTH_ID)) * 0.02F) * (float) Math.PI : (float) Math.PI / 5F;
    }

    /** On land again it shakes the water off, and a wolf without a target calms down. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        World world = mcc$get$world(this);
        if (world.isRemote) return;
        if (isWet && !isShaking && !hasPath() && mcc$get$onGround(this)) {
            isShaking = true;
            timeWolfIsShaking = 0.0F;
            prevTimeWolfIsShaking = 0.0F;
            world.setEntityState(this, (byte) 8);
        }
        if (getAttackTarget() == null && isAngry()) setAngry(false);
    }

    /** The clients see the health in the tail. */
    @Override
    protected void updateAITasks() {
        if (mcc$self() == null) dataManager.set(DATA_HEALTH_ID, getHealth());
        else super.updateAITasks();
    }

    /** 8: it begins to shake. */
    @Override
    public void handleStatusUpdate(byte id) {
        if (mcc$hosted() && id == 8) {
            isShaking = true;
            timeWolfIsShaking = 0.0F;
            prevTimeWolfIsShaking = 0.0F;
        } else {
            super.handleStatusUpdate(id);
        }
    }

    /**
     * Declared here as in 1.12 (mods' mixins on EntityWolf inject into it): a view of a vanilla wolf whose class carries mods' mixins
     * is ticked by {@code MixedViews1122}, which calls this for the injected code; the modern wolf ticks itself.
     */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        headRotationCourseOld = headRotationCourse;
        headRotationCourse += ((isBegging() ? 1.0F : 0.0F) - headRotationCourse) * 0.4F;
        if (isWet()) {
            isWet = true;
            isShaking = false;
            timeWolfIsShaking = 0.0F;
            prevTimeWolfIsShaking = 0.0F;
        } else if (isShaking) {
            if (timeWolfIsShaking == 0.0F) {
                playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_WOLF_SHAKE, getSoundVolume(), (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            }
            prevTimeWolfIsShaking = timeWolfIsShaking;
            timeWolfIsShaking += 0.05F;
            if (prevTimeWolfIsShaking >= 2.0F) {
                isWet = false;
                isShaking = false;
                prevTimeWolfIsShaking = 0.0F;
                timeWolfIsShaking = 0.0F;
            }
            if (timeWolfIsShaking > 0.4F) {
                float feet = (float) getEntityBoundingBox().minY;
                int drops = (int) (legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin((timeWolfIsShaking - 0.4F) * (float) Math.PI) * 7.0F);
                float width = mcc$get$width(this);
                for (int i = 0; i < drops; ++i) {
                    float dx = (rand.nextFloat() * 2.0F - 1.0F) * width * 0.5F;
                    float dz = (rand.nextFloat() * 2.0F - 1.0F) * width * 0.5F;
                    mcc$get$world(this).spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.WATER_SPLASH, mcc$get$posX(this) + dx, feet + 0.8F,
                            mcc$get$posZ(this) + dz, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
                }
            }
        }
    }

    /**
     * Declared here as in 1.12 (mods' mixins on EntityWolf inject into it). When the modern wolf's interaction is forwarded to a view
     * ({@code MixedViews1122}), only the mods' injected code runs: the modern wolf does its own taming, feeding and sitting afterwards.
     */
    @Override
    protected boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (org.kylebeep.legacyconnector.v1_12_2.entity.MixedViews1122.forwarding()) return false;
        if (!mcc$hosted()) return super.processInteract(player, hand);
        var stack = player.getHeldItem(hand);
        World world = mcc$get$world(this);
        if (isTamed()) {
            if (!stack.isEmpty()) {
                if (stack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFood food) {
                    if (food.isWolfsFavoriteMeat() && dataManager.get(DATA_HEALTH_ID) < 20.0F) {
                        // read before the stack shrinks: the last piece leaves an empty stack
                        int healed = food.getHealAmount(stack);
                        if (!player.isCreative()) stack.shrink(1);
                        heal(healed);
                        return true;
                    }
                } else if (stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.DYE) {
                    var color = legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byDyeDamage(stack.mcc$rawDamage());
                    if (color != getCollarColor()) {
                        setCollarColor(color);
                        if (!player.isCreative()) stack.shrink(1);
                        return true;
                    }
                }
            }
            if (isOwner(player) && !world.isRemote && !isBreedingItem(stack)) {
                aiSit.setSitting(!isSitting());
                mcc$set$isJumping(this, false);
                getNavigator().clearPath();
                setAttackTarget(null);
            }
        } else if (stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.BONE && !isAngry()) {
            if (!player.isCreative()) stack.shrink(1);
            if (!world.isRemote) {
                if (rand.nextInt(3) == 0 && !legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onAnimalTame(this, player)) {
                    setTamedBy(player);
                    getNavigator().clearPath();
                    setAttackTarget(null);
                    aiSit.setSitting(true);
                    setHealth(20.0F);
                    playTameEffect(true);
                    world.setEntityState(this, (byte) 7);
                } else {
                    playTameEffect(false);
                    world.setEntityState(this, (byte) 6);
                }
            }
            return true;
        }
        return super.processInteract(player, hand);
    }

    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        if (target == null) return false;
        var damage = getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
        boolean hit = target.attackEntityFrom(DamageSource.causeMobDamage(this), damage == null ? 2.0F : (float) (int) damage.getAttributeValue());
        if (hit) applyEnchantments(this, target);
        return hit;
    }

    @Override
    public void setTamed(boolean tamed) {
        super.setTamed(tamed);
        if (mcc$self() != null) return;
        var health = getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(tamed ? 20.0D : 8.0D);
        // 4 for a wild one as well
        var damage = getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(4.0D);
    }

    @Override
    public boolean shouldAttackEntity(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase owner) {
        if (target instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCreeper
                || target instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityGhast) return false;
        if (target instanceof EntityWolf w && w.isTamed() && w.getOwner() == owner) return false;
        if (target instanceof EntityPlayer p && owner instanceof EntityPlayer o && !o.canAttackPlayer(p)) return false;
        return !(target instanceof AbstractHorse h && h.isTame());
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        tag.setBoolean("Angry", isAngry());
        tag.setByte("CollarColor", (byte) getCollarColor().getDyeDamage());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$hasRead(tag, "Angry", "AngerTime")) return;
        setAngry(tag.getBoolean("Angry"));
        if (tag.hasKey("CollarColor", 99)) setCollarColor(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.byDyeDamage(tag.getByte("CollarColor")));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (isAngry()) return legacy(SoundEvents.WOLF_GROWL);
        if (rand.nextInt(3) == 0) return legacy(isTamed() && (mcc$self() != null ? getHealth() : dataManager.get(DATA_HEALTH_ID)) < 10.0F ? SoundEvents.WOLF_WHINE : SoundEvents.WOLF_PANT);
        return legacy(SoundEvents.WOLF_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.WOLF_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.WOLF_DEATH);
    }

    @Override
    public float getEyeHeight() {
        return mcc$get$height(this) * 0.8F;
    }

    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!mcc$hosted()) return super.isBreedingItem(stack);
        return stack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFood food && food.isWolfsFavoriteMeat();
    }

    @Override
    public EntityWolf createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        EntityWolf pup = new EntityWolf(mcc$get$world(this));
        var owner = getOwnerId();
        if (owner != null) {
            pup.setOwnerId(owner);
            pup.setTamed(true);
        }
        return pup;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/wolf");
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_WOLF_STEP, 0.15F, 1.0F);
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        var attacker = source.getTrueSource();
        if (aiSit != null) aiSit.setSitting(false);
        // other mobs hurt it about half as much
        if (attacker != null && !(attacker instanceof EntityPlayer) && !(attacker instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow)) {
            amount = (amount + 1.0F) / 2.0F;
        }
        return super.attackEntityFrom(source, amount);
    }

    @Override
    public int getVerticalFaceSpeed() {
        return isSitting() ? 20 : super.getVerticalFaceSpeed();
    }

    @Override
    public int getMaxSpawnedInChunk() {
        return 8;
    }

    @Override
    public boolean canBeLeashedTo(EntityPlayer player) {
        return !isAngry() && super.canBeLeashedTo(player);
    }

    /** Only tamed ones breed, with one that does not sit. */
    @Override
    public boolean canMateWith(EntityAnimal other) {
        if (!mcc$hosted()) return super.canMateWith(other);
        if (other == this || !isTamed() || !(other instanceof EntityWolf mate) || !mate.isTamed() || mate.isSitting()) return false;
        return isInLove() && mate.isInLove();
    }

    /** A wild wolf keeps away from llamas that look strong. */
    class AIAvoidEntity extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity {
        private final EntityWolf wolf;

        AIAvoidEntity(EntityWolf wolf, Class<?> classToAvoid, float distance, double farSpeed, double nearSpeed) {
            super(wolf, classToAvoid, distance, farSpeed, nearSpeed);
            this.wolf = wolf;
        }

        @Override
        public boolean shouldExecute() {
            return super.shouldExecute() && closestLivingEntity instanceof EntityLlama llama && !wolf.isTamed() && llama.getStrength() >= rand.nextInt(5);
        }

        @Override
        public void startExecuting() {
            setAttackTarget(null);
            super.startExecuting();
        }

        @Override
        public void updateTask() {
            setAttackTarget(null);
            super.updateTask();
        }
    }
}
