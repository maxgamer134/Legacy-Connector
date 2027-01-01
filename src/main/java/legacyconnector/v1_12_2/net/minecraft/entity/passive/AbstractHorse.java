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

/**
 * 1.12.2 horse base (horses, donkeys, mules, llamas, undead horses). A view reads and changes the modern horse (tame, owner, saddle,
 * temper, rearing, eating and mouth animations, jump strength); a mod's subclass keeps the 1.12 state in its data and NBT and runs 1.12's own code.
 */
public abstract class AbstractHorse extends EntityAnimal implements legacyconnector.v1_12_2.net.minecraft.inventory.IInventoryChangedListener,
        legacyconnector.v1_12_2.net.minecraft.entity.IJumpingMount {
    private static final DataParameter<Byte> STATUS =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(AbstractHorse.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.animal.horse.AbstractHorse.class, "DATA_ID_FLAGS");
    private static final DataParameter<com.google.common.base.Optional<java.util.UUID>> OWNER_UNIQUE_ID =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(AbstractHorse.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.OPTIONAL_UNIQUE_ID, net.minecraft.world.entity.animal.horse.AbstractHorse.class,
                    (v, m) -> com.google.common.base.Optional.fromNullable(m.getOwnerUUID()),
                    (v, m, value) -> m.setOwnerUUID(value.orNull()));
    protected static final legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute JUMP_STRENGTH =
            new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute(null, "horse.jumpStrength", 0.7D, 0.0D, 2.0D)
                    .setDescription("Jump Strength").setShouldWatch(true);
    @Deprecated
    public int tailCounter;
    private int mcc$tailCounter;
    protected int temper;
    protected boolean horseJumping;
    protected float jumpPower;
    protected boolean canGallop = true;
    /** Ticks of galloping, for the gallop sound (plain state: the modern counter is the host's own). */
    protected int gallopTime;
    /** Charging a jump: the reared horse may still slide. */
    private boolean allowStandSliding;
    protected legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHorseChest horseChest;

    public AbstractHorse(World world) {
        super(world);
        mcc$kindSize(1.3964844F, 1.6F);
        // a view of a horse keeps its own step height attribute
        if (!mcc$existingNativeView()) mcc$set$stepHeight(this, 1.0F);
        try {
            initHorseChest();
        } catch (RuntimeException | LinkageError e) {
            // a subclass's inventory size needing state its constructor sets later: made again on first use
        }
    }

    // ------------------------------------------------------------------ inventory

    /** Slots of the horse's inventory: saddle and armor. */
    protected int getInventorySize() {
        return 2;
    }

    /** (Re)makes the inventory at the current size, keeping what fits, and listens to it (saddle state). */
    protected void initHorseChest() {
        if (mcc$horse() != null) { // the game's horse has its inventory, and makes room in it with the chest
            if (horseChest instanceof GameChest) return;
            horseChest = new GameChest();
            horseChest.addInventoryChangeListener(this);
            return;
        }
        legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHorseChest old = horseChest;
        horseChest = new legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHorseChest("HorseChest", getInventorySize());
        horseChest.setCustomName(getName());
        if (old != null) {
            old.removeInventoryChangeListener(this);
            int n = Math.min(old.getSizeInventory(), horseChest.getSizeInventory());
            for (int i = 0; i < n; ++i) {
                var stack = old.getStackInSlot(i);
                if (!stack.isEmpty()) horseChest.setInventorySlotContents(i, stack.copy());
            }
        }
        horseChest.addInventoryChangeListener(this);
        updateHorseSlots();
    }

    private final class GameChest extends legacyconnector.v1_12_2.net.minecraft.inventory.ContainerHorseChest {
        GameChest() {
            super("HorseChest", 2);
        }

        @Override
        protected net.minecraft.world.Container mcc$live() {
            var h = mcc$horse();
            return h == null ? null : new org.kylebeep.legacyconnector.core.HorseSlots(h);
        }

        @Override
        protected String mcc$liveName() {
            return AbstractHorse.this.getName();
        }
    }

    /** Saddled while the saddle slot holds something. */
    protected void updateHorseSlots() {
        var world = mcc$get$world(this);
        if (world != null && !world.isRemote && mcc$horse() == null && horseChest != null) {
            setHorseSaddled(!horseChest.getStackInSlot(0).isEmpty() && canBeSaddled());
        }
    }

    /** Opens the horse's inventory for its rider or owner (a tamed horse). */
    public void openGUI(EntityPlayer player) {
        var world = mcc$get$world(this);
        if (world == null || world.isRemote || player == null || !isTame()) return;
        if (isBeingRidden() && !isPassenger(player)) return;
        var h = mcc$horse();
        if (h != null) {
            if (player.mcc$player() != null) h.openCustomInventoryScreen(player.mcc$player());
            return;
        }
        if (horseChest == null) initHorseChest();
        horseChest.setCustomName(getName());
        player.openGuiHorseInventory(this, horseChest);
    }

    // ------------------------------------------------------------------ riding, mood, eating, breeding

    /** The player takes the horse's facing and mounts it. */
    protected void mountTo(EntityPlayer player) {
        mcc$set$rotationYaw(player, mcc$get$rotationYaw(this));
        mcc$set$rotationPitch(player, mcc$get$rotationPitch(this));
        setEatingHaystack(false);
        setRearing(false);
        var world = mcc$get$world(this);
        if (world != null && !world.isRemote) player.startRiding(this);
    }

    /** Rears up with its angry sound (bucking a rider off). */
    public void makeMad() {
        var h = mcc$horse();
        if (h != null) {
            h.makeMad();
            return;
        }
        makeHorseRear();
        var sound = getAngrySound();
        if (sound != null) playSound(sound, getSoundVolume(), getSoundPitch());
    }

    /** The plain horse has no voice of its own: each kind asks this one first, then names its sound. */
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getAngrySound() {
        openHorseMouth();
        makeHorseRear();
        return null;
    }

    /** Opens the mouth for a sound; the server counts how long. The game's own horse does it itself. */
    private void openHorseMouth() {
        if (!mcc$hosted() || mcc$get$world(this).isRemote) return;
        mcc$local_openMouthCounter = 1;
        setHorseWatchableBoolean(64, true);
    }

    /** Rears up, on the side that moves the horse. */
    private void makeHorseRear() {
        if (!canPassengerSteer()) return;
        mcc$set$jumpRearingCounter(this, 1);
        setRearing(true);
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getHurtSound(DamageSource source) {
        if (!mcc$hosted()) return super.getHurtSound(source);
        openHorseMouth();
        if (getRNG().nextInt(3) == 0) makeHorseRear();
        return null;
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getDeathSound() {
        if (!mcc$hosted()) return super.getDeathSound();
        openHorseMouth();
        return null;
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getAmbientSound() {
        if (!mcc$hosted()) return super.getAmbientSound();
        openHorseMouth();
        if (getRNG().nextInt(10) == 0 && !isMovementBlocked()) makeHorseRear();
        return null;
    }

    @Override
    protected float getSoundVolume() {
        return 0.8F;
    }

    @Override
    public int getTalkInterval() {
        return 400;
    }

    /** Feeding: heals, grows foals, raises temper and puts tame adults in love (golden food), as 1.12's horse food did. */
    protected boolean handleEating(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        boolean ate = false;
        float heal = 0.0F;
        int growth = 0;
        int temperGain = 0;
        Object item = stack == null || stack.isEmpty() ? null : stack.getItem().mcc$modern;
        if (item == net.minecraft.world.item.Items.WHEAT) {
            heal = 2.0F;
            growth = 20;
            temperGain = 3;
        } else if (item == net.minecraft.world.item.Items.SUGAR) {
            heal = 1.0F;
            growth = 30;
            temperGain = 3;
        } else if (item == net.minecraft.world.item.Items.HAY_BLOCK) {
            heal = 20.0F;
            growth = 180;
        } else if (item == net.minecraft.world.item.Items.APPLE) {
            heal = 3.0F;
            growth = 60;
            temperGain = 3;
        } else if (item == net.minecraft.world.item.Items.GOLDEN_CARROT || item == net.minecraft.world.item.Items.GOLDEN_APPLE) {
            boolean apple = item == net.minecraft.world.item.Items.GOLDEN_APPLE;
            heal = apple ? 10.0F : 4.0F;
            growth = apple ? 240 : 60;
            temperGain = apple ? 10 : 5;
            if (isTame() && getGrowingAge() == 0 && !isInLove()) {
                ate = true;
                setInLove(player);
            }
        }
        if (getHealth() < getMaxHealth() && heal > 0.0F) {
            heal(heal);
            ate = true;
        }
        var world = mcc$get$world(this);
        boolean server = world != null && !world.isRemote;
        if (isChild() && growth > 0) {
            if (world != null) {
                float width = mcc$get$width(this);
                world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_HAPPY,
                        mcc$get$posX(this) + getRNG().nextFloat() * width * 2.0F - width, mcc$get$posY(this) + 0.5D + getRNG().nextFloat() * mcc$get$height(this),
                        mcc$get$posZ(this) + getRNG().nextFloat() * width * 2.0F - width, 0.0D, 0.0D, 0.0D);
            }
            if (server) addGrowth(growth);
            ate = true;
        }
        if (temperGain > 0 && (ate || !isTame()) && getTemper() < getMaxTemper()) {
            ate = true;
            if (server) increaseTemper(temperGain);
        }
        if (ate) openHorseMouth();
        if (ate && !isSilent()) {
            playSound(org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.HORSE_EAT), 1.0F,
                    1.0F + (getRNG().nextFloat() - getRNG().nextFloat()) * 0.2F);
        }
        return ate;
    }

    /** Ready to breed: a tame, healthy, in-love adult nobody rides. */
    protected boolean canMate() {
        return !isBeingRidden() && !isRiding() && isTame() && !isChild() && getHealth() >= getMaxHealth() && isInLove();
    }

    /** Random max health for a foal's average (15 to 30). */
    protected float getModifiedMaxHealth() {
        return 15.0F + getRNG().nextInt(8) + getRNG().nextInt(9);
    }

    /** Random jump strength for a foal's average (0.4 to 1.0). */
    protected double getModifiedJumpStrength() {
        return 0.4000000059604645D + getRNG().nextDouble() * 0.2D + getRNG().nextDouble() * 0.2D + getRNG().nextDouble() * 0.2D;
    }

    /** Random speed for a foal's average (0.1125 to 0.3375). */
    protected double getModifiedMovementSpeed() {
        return (0.44999998807907104D + getRNG().nextDouble() * 0.3D + getRNG().nextDouble() * 0.3D + getRNG().nextDouble() * 0.3D) * 0.25D;
    }

    /** A foal's health, jump strength and speed: the average of both parents and a random value. */
    protected void setOffspringAttributes(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable mate, AbstractHorse child) {
        double health = getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).getBaseValue()
                + mate.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).getBaseValue() + getModifiedMaxHealth();
        child.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(health / 3.0D);
        var jump = getEntityAttribute(JUMP_STRENGTH);
        var mateJump = mate.getEntityAttribute(JUMP_STRENGTH);
        var childJump = child.getEntityAttribute(JUMP_STRENGTH);
        if (jump != null && mateJump != null && childJump != null) {
            childJump.setBaseValue((jump.getBaseValue() + mateJump.getBaseValue() + getModifiedJumpStrength()) / 3.0D);
        }
        double speed = getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getBaseValue()
                + mate.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getBaseValue() + getModifiedMovementSpeed();
        child.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(speed / 3.0D);
    }

    protected AbstractHorse(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
        if (mcc$horse() != null) initHorseChest();
    }

    /** 1.12 only asked for the way to the nearest bred horse and dropped the answer: following the parent is a task of its own (EntityAIFollowParent). */
    protected void followMother() {
        var h = mcc$horse();
        if (h != null) {
            org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.followMommy(h);
            return;
        }
        if (!isBreeding() || !isChild() || isEatingHaystack()) return;
        AbstractHorse mother = getClosestHorse(this, 16.0D);
        if (mother != null && getDistanceSq(mother) > 4.0D) getNavigator().getPathToEntityLiving(mother);
    }

    /** The nearest horse with the "bred" flag. */
    protected AbstractHorse getClosestHorse(legacyconnector.v1_12_2.net.minecraft.entity.Entity of, double distance) {
        double best = Double.MAX_VALUE;
        AbstractHorse closest = null;
        var world = mcc$get$world(this);
        if (world == null) return null;
        for (Object o : world.getEntitiesWithinAABBExcludingEntity(of, of.getEntityBoundingBox().expand(distance, distance, distance))) {
            if (!(o instanceof AbstractHorse other) || !other.isBreeding()) continue;
            double d = other.getDistanceSq(mcc$get$posX(of), mcc$get$posY(of), mcc$get$posZ(of));
            if (d < best) {
                best = d;
                closest = other;
            }
        }
        return closest;
    }

    protected net.minecraft.world.entity.animal.horse.AbstractHorse mcc$horse() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h ? h : null;
    }

    /** Phantom: the counters and the head, rearing and mouth animation of the game's horse. */
    @Deprecated
    public int eatingCounter;
    private int mcc$local_eatingCounter;
    @Deprecated
    public int openMouthCounter;
    private int mcc$local_openMouthCounter;
    @Deprecated
    public int jumpRearingCounter;
    private int mcc$local_jumpRearingCounter;
    @Deprecated
    public int sprintCounter;
    private int mcc$local_sprintCounter;
    @Deprecated
    public float headLean;
    private float mcc$local_headLean;
    @Deprecated
    public float prevHeadLean;
    private float mcc$local_prevHeadLean;
    @Deprecated
    public float rearingAmount;
    private float mcc$local_rearingAmount;
    @Deprecated
    public float prevRearingAmount;
    private float mcc$local_prevRearingAmount;
    @Deprecated
    public float mouthOpenness;
    private float mcc$local_mouthOpenness;
    @Deprecated
    public float prevMouthOpenness;
    private float mcc$local_prevMouthOpenness;

    public static int mcc$get$eatingCounter(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_EATING_COUNTER.getInt(m) : e.mcc$local_eatingCounter;
    }

    public static void mcc$set$eatingCounter(AbstractHorse e, int v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_EATING_COUNTER.set(m, v);
        else e.mcc$local_eatingCounter = v;
    }

    public static int mcc$get$openMouthCounter(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_OPEN_MOUTH_COUNTER.getInt(m) : e.mcc$local_openMouthCounter;
    }

    public static void mcc$set$openMouthCounter(AbstractHorse e, int v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_OPEN_MOUTH_COUNTER.set(m, v);
        else e.mcc$local_openMouthCounter = v;
    }

    public static int mcc$get$jumpRearingCounter(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_JUMP_REARING_COUNTER.getInt(m) : e.mcc$local_jumpRearingCounter;
    }

    public static void mcc$set$jumpRearingCounter(AbstractHorse e, int v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_JUMP_REARING_COUNTER.set(m, v);
        else e.mcc$local_jumpRearingCounter = v;
    }

    public static int mcc$get$sprintCounter(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_SPRINT_COUNTER.getInt(m) : e.mcc$local_sprintCounter;
    }

    public static void mcc$set$sprintCounter(AbstractHorse e, int v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_SPRINT_COUNTER.set(m, v);
        else e.mcc$local_sprintCounter = v;
    }

    public static float mcc$get$headLean(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_HEAD_LEAN.getFloat(m) : e.mcc$local_headLean;
    }

    public static void mcc$set$headLean(AbstractHorse e, float v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_HEAD_LEAN.set(m, v);
        else e.mcc$local_headLean = v;
    }

    public static float mcc$get$prevHeadLean(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_PREV_HEAD_LEAN.getFloat(m) : e.mcc$local_prevHeadLean;
    }

    public static void mcc$set$prevHeadLean(AbstractHorse e, float v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_PREV_HEAD_LEAN.set(m, v);
        else e.mcc$local_prevHeadLean = v;
    }

    public static float mcc$get$rearingAmount(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_REARING_AMOUNT.getFloat(m) : e.mcc$local_rearingAmount;
    }

    public static void mcc$set$rearingAmount(AbstractHorse e, float v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_REARING_AMOUNT.set(m, v);
        else e.mcc$local_rearingAmount = v;
    }

    public static float mcc$get$prevRearingAmount(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_PREV_REARING_AMOUNT.getFloat(m) : e.mcc$local_prevRearingAmount;
    }

    public static void mcc$set$prevRearingAmount(AbstractHorse e, float v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_PREV_REARING_AMOUNT.set(m, v);
        else e.mcc$local_prevRearingAmount = v;
    }

    public static float mcc$get$mouthOpenness(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_MOUTH_OPENNESS.getFloat(m) : e.mcc$local_mouthOpenness;
    }

    public static void mcc$set$mouthOpenness(AbstractHorse e, float v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_MOUTH_OPENNESS.set(m, v);
        else e.mcc$local_mouthOpenness = v;
    }

    public static float mcc$get$prevMouthOpenness(AbstractHorse e) {
        var m = e.mcc$horse();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_PREV_MOUTH_OPENNESS.getFloat(m) : e.mcc$local_prevMouthOpenness;
    }

    public static void mcc$set$prevMouthOpenness(AbstractHorse e, float v) {
        var m = e.mcc$horse();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.HORSE_PREV_MOUTH_OPENNESS.set(m, v);
        else e.mcc$local_prevMouthOpenness = v;
    }

    public static int mcc$get$tailCounter(AbstractHorse e) {
        var h = e.mcc$horse();
        return h != null ? h.tailCounter : e.mcc$tailCounter;
    }

    public static void mcc$set$tailCounter(AbstractHorse e, int v) {
        var h = e.mcc$horse();
        if (h != null) h.tailCounter = v;
        else e.mcc$tailCounter = v;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(STATUS, (byte) 0);
        dataManager.register(OWNER_UNIQUE_ID, com.google.common.base.Optional.absent());
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPanic(this, 1.2D));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIRunAroundLikeCrazy(this, 1.2D));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMate(this, 1.0D, AbstractHorse.class));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.7D));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 6.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(JUMP_STRENGTH);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(53.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.22499999403953552D);
    }

    protected boolean getHorseWatchableBoolean(int mask) {
        Byte b = dataManager.get(STATUS);
        return b != null && (b & mask) != 0;
    }

    protected void setHorseWatchableBoolean(int mask, boolean value) {
        Byte b = dataManager.get(STATUS);
        byte v = b == null ? 0 : b;
        dataManager.set(STATUS, (byte) (value ? v | mask : v & ~mask));
    }

    public boolean isTame() {
        var h = mcc$horse();
        return h != null ? h.isTamed() : getHorseWatchableBoolean(2);
    }

    public void setHorseTamed(boolean tamed) {
        var h = mcc$horse();
        if (h != null) h.setTamed(tamed);
        else setHorseWatchableBoolean(2, tamed);
    }

    public java.util.UUID getOwnerUniqueId() {
        var h = mcc$horse();
        if (h != null) return h.getOwnerUUID();
        var id = dataManager.get(OWNER_UNIQUE_ID);
        return id == null ? null : id.orNull();
    }

    public void setOwnerUniqueId(java.util.UUID id) {
        var h = mcc$horse();
        if (h != null) h.setOwnerUUID(id);
        else dataManager.set(OWNER_UNIQUE_ID, com.google.common.base.Optional.fromNullable(id));
    }

    public boolean setTamedBy(EntityPlayer player) {
        var h = mcc$horse();
        if (h != null && player != null && player.mcc$player() != null) return h.tameWithName(player.mcc$player());
        setOwnerUniqueId(player == null ? null : player.getUniqueID());
        setHorseTamed(true);
        if (player instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP mp) legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.TAME_ANIMAL.trigger(mp, this);
        if (mcc$get$world(this) != null) mcc$get$world(this).setEntityState(this, (byte) 7);
        return true;
    }

    public boolean isHorseSaddled() {
        var h = mcc$horse();
        return h != null ? h.isSaddled() : getHorseWatchableBoolean(4);
    }

    public void setHorseSaddled(boolean saddled) {
        var h = mcc$horse();
        if (h != null) {
            if (saddled && !h.isSaddled()) h.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), null);
            return;
        }
        setHorseWatchableBoolean(4, saddled);
    }

    public boolean isBreeding() {
        var h = mcc$horse();
        return h != null ? h.isBred() : getHorseWatchableBoolean(8);
    }

    public void setBreeding(boolean breeding) {
        var h = mcc$horse();
        if (h != null) h.setBred(breeding);
        else setHorseWatchableBoolean(8, breeding);
    }

    public boolean isEatingHaystack() {
        var h = mcc$horse();
        return h != null ? h.isEating() : getHorseWatchableBoolean(16);
    }

    public void setEatingHaystack(boolean eating) {
        var h = mcc$horse();
        if (h != null) h.setEating(eating);
        else setHorseWatchableBoolean(16, eating);
    }

    public boolean isRearing() {
        var h = mcc$horse();
        return h != null ? h.isStanding() : getHorseWatchableBoolean(32);
    }

    public void setRearing(boolean rearing) {
        var h = mcc$horse();
        if (h != null) {
            h.setStanding(rearing);
            return;
        }
        if (rearing) setEatingHaystack(false);
        setHorseWatchableBoolean(32, rearing);
    }

    public int getTemper() {
        var h = mcc$horse();
        return h != null ? h.getTemper() : temper;
    }

    public void setTemper(int temper) {
        var h = mcc$horse();
        if (h != null) h.setTemper(temper);
        else this.temper = temper;
    }

    public int increaseTemper(int amount) {
        var h = mcc$horse();
        if (h != null) return h.modifyTemper(amount);
        int i = net.minecraft.util.Mth.clamp(getTemper() + amount, 0, getMaxTemper());
        setTemper(i);
        return i;
    }

    public int getMaxTemper() {
        return 100;
    }

    public double getHorseJumpStrength() {
        var h = mcc$horse();
        if (h != null) return h.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
        var a = getEntityAttribute(JUMP_STRENGTH);
        return a == null ? 0.7D : a.getAttributeValue();
    }

    public float getGrassEatingAmount(float partialTicks) {
        var h = mcc$horse();
        return h != null ? h.getEatAnim(partialTicks) : mcc$local_prevHeadLean + (mcc$local_headLean - mcc$local_prevHeadLean) * partialTicks;
    }

    public float getRearingAmount(float partialTicks) {
        var h = mcc$horse();
        return h != null ? h.getStandAnim(partialTicks) : mcc$local_prevRearingAmount + (mcc$local_rearingAmount - mcc$local_prevRearingAmount) * partialTicks;
    }

    public float getMouthOpennessAngle(float partialTicks) {
        var h = mcc$horse();
        return h != null ? h.getMouthAnim(partialTicks) : mcc$local_prevMouthOpenness + (mcc$local_mouthOpenness - mcc$local_prevMouthOpenness) * partialTicks;
    }

    /** The child scale (half size growing to full). */
    public float getHorseSize() {
        return 0.5F;
    }

    public boolean isHorseJumping() {
        return horseJumping;
    }

    public void setHorseJumping(boolean jumping) {
        horseJumping = jumping;
    }

    public void setJumpPower(int power) {
        if (!isHorseSaddled()) return;
        if (power < 0) {
            power = 0;
        } else {
            allowStandSliding = true;
            makeHorseRear();
        }
        jumpPower = power >= 90 ? 1.0F : 0.4F + 0.4F * power / 90.0F;
    }

    public boolean canJump() {
        return isHorseSaddled();
    }

    public void handleStartJump(int power) {
        allowStandSliding = true;
        makeHorseRear();
    }

    public void handleStopJump() {
    }

    public boolean canEatGrass() {
        return true;
    }

    public boolean canBeSaddled() {
        return true;
    }

    /** 1.12: the first passenger steers (the host asks this for every AbstractHorse, mod subclasses included). */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getControllingPassenger() {
        var passengers = getPassengers();
        return passengers.isEmpty() ? null : passengers.get(0);
    }

    public boolean wearsArmor() {
        return false;
    }

    public boolean isArmor(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return false;
    }

    public void onInventoryChanged(legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventory) {
        boolean saddled = isHorseSaddled();
        updateHorseSlots();
        if (mcc$get$ticksExisted(this) > 20 && !saddled && isHorseSaddled()) playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_SADDLE, 0.5F, 1.0F);
    }

    @Override
    public boolean canBeSteered() {
        return getControllingPassenger() instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
        if (!mcc$hosted()) {
            super.fall(distance, damageMultiplier);
            return;
        }
        if (distance > 1.0F) playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_LAND, 0.4F, 1.0F);
        int damage = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil((distance * 0.5F - 3.0F) * damageMultiplier);
        if (damage <= 0) return;
        mcc$hurtByFall(damage);
        mcc$landingSound();
    }

    /** The fall hurts the horse and everyone on it. */
    final void mcc$hurtByFall(int damage) {
        attackEntityFrom(DamageSource.FALL, damage);
        if (!isBeingRidden()) return;
        for (var rider : getRecursivePassengers()) rider.attackEntityFrom(DamageSource.FALL, damage);
    }

    /** The step sound of the block below; 1.12 took the horse's old yaw off the height it looked at, so it is mostly silent. */
    final void mcc$landingSound() {
        var world = mcc$get$world(this);
        var state = world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(mcc$get$posX(this),
                mcc$get$posY(this) - 0.2D - mcc$get$prevRotationYaw(this), mcc$get$posZ(this)));
        if (state.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR || isSilent()) return;
        var sound = state.getBlock().getSoundType();
        world.playSound(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), sound.getStepSound(), getSoundCategory(),
                sound.getVolume() * 0.5F, sound.getPitch() * 0.75F);
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        if (!mcc$hosted()) {
            super.playStepSound(pos, block);
            return;
        }
        if (block.getDefaultState().getMaterial().isLiquid()) return;
        var sound = block.getSoundType();
        var snow = legacyconnector.v1_12_2.net.minecraft.init.Blocks.SNOW_LAYER;
        if (mcc$get$world(this).getBlockState(pos.up()).getBlock() == snow) sound = snow.getSoundType();
        var step = legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_STEP;
        if (isBeingRidden() && canGallop) {
            ++gallopTime;
            if (gallopTime > 5) {
                if (gallopTime % 3 == 0) playGallopSound(sound);
                return;
            }
            step = legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_STEP_WOOD;
        } else if (sound == legacyconnector.v1_12_2.net.minecraft.block.SoundType.WOOD) {
            step = legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_STEP_WOOD;
        }
        playSound(step, sound.getVolume() * 0.15F, sound.getPitch());
    }

    // ------------------------------------------------------------------ the living horse (a mod's own; the game's own horse lives by itself)

    /** One spawned horse in five is a foal. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        data = super.onInitialSpawn(difficulty, data);
        if (mcc$hosted() && getRNG().nextInt(5) == 0) setGrowingAge(-24000);
        return data;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        if (mcc$local_openMouthCounter > 0 && ++mcc$local_openMouthCounter > 30) {
            mcc$local_openMouthCounter = 0;
            setHorseWatchableBoolean(64, false);
        }
        if (canPassengerSteer() && mcc$local_jumpRearingCounter > 0 && ++mcc$local_jumpRearingCounter > 20) {
            mcc$local_jumpRearingCounter = 0;
            setRearing(false);
        }
        if (mcc$tailCounter > 0 && ++mcc$tailCounter > 8) mcc$tailCounter = 0;
        if (mcc$local_sprintCounter > 0 && ++mcc$local_sprintCounter > 300) mcc$local_sprintCounter = 0;
        mcc$local_prevHeadLean = mcc$local_headLean;
        mcc$local_headLean = mcc$towards(mcc$local_headLean, isEatingHaystack(), 0.4F);
        mcc$local_prevRearingAmount = mcc$local_rearingAmount;
        if (isRearing()) {
            mcc$local_headLean = 0.0F;
            mcc$local_prevHeadLean = 0.0F;
            mcc$local_rearingAmount = mcc$towards(mcc$local_rearingAmount, true, 0.4F);
        } else {
            allowStandSliding = false;
            float r = mcc$local_rearingAmount;
            mcc$local_rearingAmount = Math.max(0.0F, r + (0.8F * r * r * r - r) * 0.6F - 0.05F);
        }
        mcc$local_prevMouthOpenness = mcc$local_mouthOpenness;
        mcc$local_mouthOpenness = mcc$towards(mcc$local_mouthOpenness, getHorseWatchableBoolean(64), 0.7F);
    }

    private static float mcc$towards(float amount, boolean up, float part) {
        return up ? Math.min(1.0F, amount + (1.0F - amount) * part + 0.05F) : Math.max(0.0F, amount - amount * part - 0.05F);
    }

    /** It heals and grazes now and then. */
    @Override
    public void onLivingUpdate() {
        if (!mcc$hosted()) {
            super.onLivingUpdate();
            return;
        }
        if (getRNG().nextInt(200) == 0) mcc$tailCounter = 1;
        super.onLivingUpdate();
        var world = mcc$get$world(this);
        if (world.isRemote) return;
        if (getRNG().nextInt(900) == 0 && mcc$get$deathTime(this) == 0) heal(1.0F);
        if (canEatGrass()) {
            if (!isEatingHaystack() && !isBeingRidden() && getRNG().nextInt(300) == 0
                    && world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$get$posX(this)),
                            legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$get$posY(this)) - 1, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(mcc$get$posZ(this)))).getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.GRASS) {
                setEatingHaystack(true);
            }
            if (isEatingHaystack() && ++mcc$local_eatingCounter > 50) {
                mcc$local_eatingCounter = 0;
                setEatingHaystack(false);
            }
        }
        followMother();
    }

    /** Its rider does not hurt it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (mcc$hosted()) {
            var attacker = source.getTrueSource();
            if (isBeingRidden() && attacker != null && isRidingOrBeingRiddenBy(attacker)) return false;
        }
        return super.attackEntityFrom(source, amount);
    }

    /** What it carries falls out. */
    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);
        if (!mcc$hosted() || mcc$get$world(this).isRemote || horseChest == null) return;
        for (int i = 0; i < horseChest.getSizeInventory(); ++i) {
            var stack = horseChest.getStackInSlot(i);
            if (!stack.isEmpty()) entityDropItem(stack, 0.0F);
        }
    }

    @Override
    public boolean canBePushed() {
        return mcc$hosted() ? !isBeingRidden() : super.canBePushed();
    }

    @Override
    protected boolean isMovementBlocked() {
        if (!mcc$hosted()) return super.isMovementBlocked();
        return super.isMovementBlocked() && isBeingRidden() && isHorseSaddled() || isEatingHaystack() || isRearing();
    }

    @Override
    public boolean isOnLadder() {
        return !mcc$hosted() && super.isOnLadder();
    }

    @Override
    public float getEyeHeight() {
        return mcc$hosted() ? mcc$get$height(this) : super.getEyeHeight();
    }

    @Override
    public int getMaxSpawnedInChunk() {
        return 6;
    }

    @Override
    public void setScaleForAge(boolean child) {
        setScale(child ? getHorseSize() : 1.0F);
    }

    /** No undead horse on a lead. */
    @Override
    public boolean canBeLeashedTo(EntityPlayer player) {
        return super.canBeLeashedTo(player) && (!mcc$hosted() || getCreatureAttribute() != legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEAD);
    }

    /** On a lead that pulls it stops grazing. */
    @Override
    protected void onLeashDistance(float distance) {
        if (distance > 6.0F && isEatingHaystack()) setEatingHaystack(false);
    }

    /** Its food is not an animal's breeding food: see {@link #handleEating}. */
    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return false;
    }

    /** Each kind names its own partners. */
    @Override
    public boolean canMateWith(EntityAnimal other) {
        return !mcc$hosted() && super.canMateWith(other);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        return null;
    }

    /** Whether the stack is a spawn egg (one item in 1.12, one item for each mob now). */
    static boolean mcc$spawnEgg(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return !stack.isEmpty() && org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack).getItem() instanceof net.minecraft.world.item.SpawnEggItem;
    }

    /** A use of an undead horse: only a tame one is ridden. */
    final boolean mcc$undeadInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        var stack = player.getHeldItem(hand);
        if (mcc$spawnEgg(stack)) return super.processInteract(player, hand);
        if (!isTame()) return false;
        if (isChild()) return super.processInteract(player, hand);
        if (player.isSneaking()) {
            openGUI(player);
            return true;
        }
        if (isBeingRidden()) return super.processInteract(player, hand);
        if (!stack.isEmpty()) {
            if (stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE && !isHorseSaddled()) {
                openGUI(player);
                return true;
            }
            if (stack.interactWithEntity(player, this, hand)) return true;
        }
        mountTo(player);
        return true;
    }

    // ------------------------------------------------------------------ riding

    /** Saddled, it goes where its rider looks and jumps with the charge of the jump key. */
    @Override
    public void travel(float strafe, float vertical, float forward) {
        if (!mcc$hosted()) {
            super.travel(strafe, vertical, forward);
            return;
        }
        if (!isBeingRidden() || !canBeSteered() || !isHorseSaddled()) {
            mcc$set$jumpMovementFactor(this, 0.02F);
            super.travel(strafe, vertical, forward);
            return;
        }
        var rider = (legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) getControllingPassenger();
        float yaw = mcc$get$rotationYaw(rider);
        mcc$set$rotationYaw(this, yaw);
        mcc$set$prevRotationYaw(this, yaw);
        mcc$set$rotationPitch(this, mcc$get$rotationPitch(rider) * 0.5F);
        setRotation(mcc$get$rotationYaw(this), mcc$get$rotationPitch(this));
        mcc$set$renderYawOffset(this, mcc$get$rotationYaw(this));
        mcc$set$rotationYawHead(this, mcc$get$renderYawOffset(this));
        strafe = mcc$get$moveStrafing(rider) * 0.5F;
        forward = mcc$get$moveForward(rider);
        if (forward <= 0.0F) {
            forward *= 0.25F;
            gallopTime = 0;
        }
        if (mcc$get$onGround(this) && jumpPower == 0.0F && isRearing() && !allowStandSliding) {
            strafe = 0.0F;
            forward = 0.0F;
        }
        if (jumpPower > 0.0F && !isHorseJumping() && mcc$get$onGround(this)) {
            double up = getHorseJumpStrength() * jumpPower;
            var boost = legacyconnector.v1_12_2.net.minecraft.init.MobEffects.JUMP_BOOST;
            if (isPotionActive(boost)) up += (getActivePotionEffect(boost).getAmplifier() + 1) * 0.1F;
            mcc$set$motionY(this, up);
            setHorseJumping(true);
            mcc$set$isAirBorne(this, true);
            if (forward > 0.0F) {
                float sin = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(mcc$get$rotationYaw(this) * 0.017453292F);
                float cos = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(mcc$get$rotationYaw(this) * 0.017453292F);
                mcc$set$motionX(this, mcc$get$motionX(this) + -0.4F * sin * jumpPower);
                mcc$set$motionZ(this, mcc$get$motionZ(this) + 0.4F * cos * jumpPower);
                playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_JUMP, 0.4F, 1.0F);
            }
            jumpPower = 0.0F;
        }
        mcc$set$jumpMovementFactor(this, getAIMoveSpeed() * 0.1F);
        if (canPassengerSteer()) {
            setAIMoveSpeed((float) getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue());
            super.travel(strafe, vertical, forward);
        } else if (rider instanceof EntityPlayer) {
            mcc$set$motionX(this, 0.0D);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, 0.0D);
        }
        if (mcc$get$onGround(this)) {
            jumpPower = 0.0F;
            setHorseJumping(false);
        }
        mcc$set$prevLimbSwingAmount(this, mcc$get$limbSwingAmount(this));
        double dx = mcc$get$posX(this) - mcc$get$prevPosX(this);
        double dz = mcc$get$posZ(this) - mcc$get$prevPosZ(this);
        float moved = Math.min(1.0F, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(dx * dx + dz * dz) * 4.0F);
        mcc$set$limbSwingAmount(this, mcc$get$limbSwingAmount(this) + (moved - mcc$get$limbSwingAmount(this)) * 0.4F);
        mcc$set$limbSwing(this, mcc$get$limbSwing(this) + mcc$get$limbSwingAmount(this));
    }

    /** Declared here so that the rider of a mod's horse sits at 1.12's height. */
    @Override
    public double getMountedYOffset() {
        return super.getMountedYOffset();
    }

    /** A rider leans back with the rearing horse. */
    @Override
    public void updatePassenger(legacyconnector.v1_12_2.net.minecraft.entity.Entity passenger) {
        super.updatePassenger(passenger);
        if (!mcc$hosted() || passenger == null) return;
        if (passenger instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving living) mcc$set$renderYawOffset(this, mcc$get$renderYawOffset(living));
        float rearing = mcc$local_prevRearingAmount;
        if (rearing <= 0.0F) return;
        float sin = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(mcc$get$renderYawOffset(this) * 0.017453292F);
        float cos = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(mcc$get$renderYawOffset(this) * 0.017453292F);
        float back = 0.7F * rearing;
        passenger.setPosition(mcc$get$posX(this) + back * sin, mcc$get$posY(this) + getMountedYOffset() + passenger.getYOffset() + 0.15F * rearing,
                mcc$get$posZ(this) - back * cos);
        if (passenger instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) mcc$set$renderYawOffset(living, mcc$get$renderYawOffset(this));
    }

    /** Hearts when it accepts a rider, smoke when it throws one off. */
    protected void spawnHorseParticles(boolean tamed) {
        var kind = tamed ? legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.HEART : legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SMOKE_NORMAL;
        var random = getRNG();
        float width = mcc$get$width(this);
        for (int i = 0; i < 7; ++i) {
            double mx = random.nextGaussian() * 0.02D, my = random.nextGaussian() * 0.02D, mz = random.nextGaussian() * 0.02D;
            mcc$get$world(this).spawnParticle(kind, mcc$get$posX(this) + random.nextFloat() * width * 2.0F - width,
                    mcc$get$posY(this) + 0.5D + random.nextFloat() * mcc$get$height(this), mcc$get$posZ(this) + random.nextFloat() * width * 2.0F - width, mx, my, mz);
        }
    }

    @Override
    public void handleStatusUpdate(byte id) {
        if (mcc$hosted() && (id == 7 || id == 6)) spawnHorseParticles(id == 7);
        else super.handleStatusUpdate(id);
    }

    // ------------------------------------------------------------------ its inventory from outside

    /** 400 the saddle, 401 the armour, from 500 on the chest. */
    @Override
    public boolean replaceItemInInventory(int slot, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!mcc$hosted()) return super.replaceItemInInventory(slot, stack);
        if (horseChest == null) initHorseChest();
        int own = slot - 400;
        if (own >= 0 && own < 2 && own < horseChest.getSizeInventory()) {
            if (own == 0 && stack.getItem() != legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE) return false;
            if (own == 1 && !(wearsArmor() && isArmor(stack))) return false;
            horseChest.setInventorySlotContents(own, stack);
            updateHorseSlots();
            return true;
        }
        int chest = slot - 500 + 2;
        if (chest < 2 || chest >= horseChest.getSizeInventory()) return false;
        horseChest.setInventorySlotContents(chest, stack);
        return true;
    }

    /** The stack behind a slot of {@link #replaceItemInInventory}. */
    public final legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$replaceSlot(int slot) {
        if (slot == 499) return this instanceof AbstractChestHorse chested && chested.hasChest() ? new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST) : legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        int own = slot >= 500 ? slot - 498 : slot - 400;
        return own < 0 || slot > 401 && slot < 500 ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : mcc$chestSlot(own);
    }

    private legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.InvWrapper mcc$items;

    @Override
    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        return mcc$hosted() && capability != null && capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                || super.hasCapability(capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        if (!mcc$hosted() || capability == null
                || (Object) capability != legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return super.getCapability(capability, facing);
        }
        if (horseChest == null) initHorseChest();
        if (mcc$items == null || mcc$items.getInv() != horseChest) mcc$items = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.InvWrapper(horseChest);
        return (T) mcc$items;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$horse() != null && mcc$ownTag(tag)) return;
        tag.setBoolean("EatingHaystack", isEatingHaystack());
        tag.setBoolean("Bred", isBreeding());
        tag.setInteger("Temper", getTemper());
        tag.setBoolean("Tame", isTame());
        if (getOwnerUniqueId() != null) tag.setString("OwnerUUID", getOwnerUniqueId().toString());
        var saddle = mcc$chestSlot(0);
        if (!saddle.isEmpty()) tag.setTag("SaddleItem", saddle.writeToNBT(new NBTTagCompound()));
        // not a key of 1.12.2: the layer's builds before SaddleItem know only this one, and a player may go back to one
        if (mcc$ownTag(tag)) tag.setBoolean("Saddle", !saddle.isEmpty());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$horse() != null && mcc$ownTag(tag)) {
            // the rest has the same names today
            if (!mcc$hasRead(tag, "OwnerUUID", "Owner") && !mcc$ownerId(tag).isEmpty()) setOwnerUniqueId(java.util.UUID.fromString(mcc$ownerId(tag)));
            return;
        }
        setEatingHaystack(tag.getBoolean("EatingHaystack"));
        setBreeding(tag.getBoolean("Bred"));
        setTemper(tag.getInteger("Temper"));
        setHorseTamed(tag.getBoolean("Tame"));
        String owner = mcc$ownerId(tag);
        if (!owner.isEmpty()) setOwnerUniqueId(java.util.UUID.fromString(owner));
        // a horse that has the attribute of the first horse saves ("Speed") runs by a quarter of it
        var speed = getAttributeMap().getAttributeInstanceByName("Speed");
        if (speed != null) getEntityAttribute(legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(speed.getBaseValue() * 0.25D);
        var saddle = tag.hasKey("SaddleItem", 10) ? new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(tag.getCompoundTag("SaddleItem"))
                : tag.getBoolean("Saddle") ? new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE) // the layer's saves had this
                : legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        if (saddle.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE) mcc$chestSlot(0, saddle);
        updateHorseSlots();
    }

    /** How many slots there are: the game's horse counts its columns, a mod's has the size its class gave its inventory. */
    final int mcc$chestSlots(int columns) {
        if (mcc$horse() != null) return 2 + 3 * columns;
        if (horseChest == null) initHorseChest();
        return horseChest.getSizeInventory();
    }

    /** A stack of the horse's inventory: 0 the saddle, 1 the armour or the carpet, from 2 on the chest. The game's own horse is asked for what it has now. */
    final legacyconnector.v1_12_2.net.minecraft.item.ItemStack mcc$chestSlot(int slot) {
        var h = mcc$horse();
        if (h != null) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(slot == 1 ? h.getBodyArmorItem() : h.getSlot(slot == 0 ? 400 : 498 + slot).get());
        }
        if (horseChest == null) initHorseChest();
        return slot < horseChest.getSizeInventory() ? horseChest.getStackInSlot(slot) : legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    }

    final void mcc$chestSlot(int slot, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var h = mcc$horse();
        if (h != null) {
            var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
            if (slot == 1) h.setBodyArmorItem(modern);
            else h.getSlot(slot == 0 ? 400 : 498 + slot).set(modern);
            return;
        }
        if (horseChest == null) initHorseChest();
        if (slot < horseChest.getSizeInventory()) horseChest.setInventorySlotContents(slot, stack);
    }

    /** The sound of a gallop step on a block of this sound type. */
    protected void playGallopSound(legacyconnector.v1_12_2.net.minecraft.block.SoundType soundTypeIn) {
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_HORSE_GALLOP, soundTypeIn.getVolume() * 0.15F, soundTypeIn.getPitch());
    }

    private EntityHorse.AnyHorse mcc$anyHorse;

    /** This animal as 1.10.2's {@code EntityHorse} (see {@link EntityHorse#mcc$anyHorse}); the same object each time. */
    EntityHorse mcc$anyHorse() {
        if (mcc$anyHorse == null) mcc$anyHorse = new EntityHorse.AnyHorse(this);
        mcc$anyHorse.mcc$sync();
        return mcc$anyHorse;
    }

    /** After this view got another modern animal (a changed horse kind). */
    public void mcc$rebound() {
        if (mcc$anyHorse != null) mcc$anyHorse.mcc$sync();
    }
}
