package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIDefendVillage;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIHurtByTarget;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookAtVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveThroughVillage;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveTowardsTarget;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.village.Village;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10 iron golem: whether a player built it is bit 0 of watcher slot 16 (such golems never attack players). A plain one is the
 * modern iron golem; mods' golems run here.
 */
public class EntityIronGolem extends EntityGolem {
    /** View of a modern iron golem. */
    public EntityIronGolem(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityIronGolem(World world) {
        super(world);
        mcc$kindSize(1.4F, 2.9F);
        mcc$avoidWater();
        tasks.addTask(1, new EntityAIAttackOnCollide(this, 1.0D, true));
        tasks.addTask(2, new EntityAIMoveTowardsTarget(this, 0.9D, 32.0F));
        tasks.addTask(3, new EntityAIMoveThroughVillage(this, 0.6D, true));
        tasks.addTask(4, new EntityAIMoveTowardsRestriction(this, 1.0D));
        tasks.addTask(5, new EntityAILookAtVillager(this));
        tasks.addTask(6, new EntityAIWander(this, 0.6D));
        tasks.addTask(7, new EntityAIWatchClosest(this, EntityPlayer.class, 6.0F));
        tasks.addTask(8, new EntityAILookIdle(this));
        targetTasks.addTask(1, new EntityAIDefendVillage(this));
        targetTasks.addTask(2, new EntityAIHurtByTarget(this, false));
        targetTasks.addTask(3, new EntityAINearestAttackableTarget(this, EntityLiving.class, 0, false, true, IMob.mobSelector));
    }

    private net.minecraft.world.entity.animal.IronGolem mcc$golem() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.IronGolem g && !mcc$hosted() ? g : null;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(100.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    public boolean isPlayerCreated() {
        var g = mcc$golem();
        if (g != null) return g.isPlayerCreated();
        return (dataWatcher.getWatchableObjectByte(16) & 1) != 0;
    }

    public void setPlayerCreated(boolean created) {
        var g = mcc$golem();
        if (g != null) {
            g.setPlayerCreated(created);
            return;
        }
        byte flags = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, (byte) (created ? flags | 1 : flags & -2));
    }

    /** Phantom: {@link #getHoldRoseTick} ({@link #mcc$get$holdRoseTick}). */
    @Deprecated
    public int holdRoseTick;
    private int mcc$holdRoseTick;

    /** Phantom: {@link #getAttackTimer} ({@link #mcc$get$attackTimer}). */
    @Deprecated
    public int attackTimer;
    private int mcc$attackTimer;

    public static int mcc$get$holdRoseTick(EntityIronGolem e) {
        var g = e.mcc$golem();
        return g != null ? g.getOfferFlowerTick() : e.mcc$holdRoseTick;
    }

    public static void mcc$set$holdRoseTick(EntityIronGolem e, int v) {
        var g = e.mcc$golem();
        if (g != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.IRON_GOLEM_HOLD_ROSE_TICK.set(g, v);
        else e.mcc$holdRoseTick = v;
    }

    public static int mcc$get$attackTimer(EntityIronGolem e) {
        var g = e.mcc$golem();
        return g != null ? g.getAttackAnimationTick() : e.mcc$attackTimer;
    }

    public static void mcc$set$attackTimer(EntityIronGolem e, int v) {
        var g = e.mcc$golem();
        if (g != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.IRON_GOLEM_ATTACK_TIMER.set(g, v);
        else e.mcc$attackTimer = v;
    }

    /** Ticks since the golem started its swing (the arm animation); a mod's golem counts it down itself. */
    public int getAttackTimer() {
        var g = mcc$golem();
        return g != null ? g.getAttackAnimationTick() : mcc$attackTimer;
    }

    /** Ticks left that the golem holds out a poppy to a villager child (0 when it does not). */
    public int getHoldRoseTick() {
        var g = mcc$golem();
        return g != null ? g.getOfferFlowerTick() : mcc$holdRoseTick;
    }

    public void setHoldingRose(boolean holding) {
        var g = mcc$golem();
        if (g != null) {
            g.offerFlower(holding);
            return;
        }
        mcc$holdRoseTick = holding ? 400 : 0;
        mcc$world().setEntityState(this, (byte) 11);
    }

    @Override
    public boolean canAttackClass(Class<?> cls) {
        if (isPlayerCreated() && legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class.isAssignableFrom(cls)) return false;
        return super.canAttackClass(cls);
    }

    /** Throws the target up into the air (7 to 21 damage). */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        if (mcc$golem() != null) return super.attackEntityAsMob(target);
        mcc$attackTimer = 10;
        mcc$world().setEntityState(this, (byte) 4);
        boolean hit = target.attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.causeMobDamage(this), 7 + rand.nextInt(15));
        if (hit) mcc$set$motionY(target, mcc$get$motionY(target) + 0.4000000059604645D);
        playSound("mob.irongolem.throw", 1.0F, 1.0F);
        return hit;
    }

    private int homeCheckTimer;
    private Village villageObj;

    /** The village it guards (null: none within 32 blocks). */
    public Village getVillage() {
        if (mcc$golem() == null) return villageObj;
        // the game's golem looks for none itself: the one 1.7.10's would have found
        return World.mcc$get$villageCollectionObj(mcc$world()).findNearestVillage(MathHelper.floor_double(mcc$get$posX(this)),
                MathHelper.floor_double(mcc$get$posY(this)), MathHelper.floor_double(mcc$get$posZ(this)), 32);
    }

    /** It looks for its village every three seconds or so and keeps to the inner part of it. */
    @Override
    protected void updateAITick() {
        if (--homeCheckTimer <= 0) {
            homeCheckTimer = 70 + rand.nextInt(50);
            villageObj = World.mcc$get$villageCollectionObj(mcc$world()).findNearestVillage(MathHelper.floor_double(mcc$get$posX(this)),
                    MathHelper.floor_double(mcc$get$posY(this)), MathHelper.floor_double(mcc$get$posZ(this)), 32);
            if (villageObj == null) {
                detachHome();
            } else {
                ChunkCoordinates center = villageObj.getCenter();
                setHomeArea(center.posX, center.posY, center.posZ, (int) (villageObj.getVillageRadius() * 0.6F));
            }
        }
        super.updateAITick();
    }

    @Override
    public boolean mcc$answers(String method) {
        return switch (method) {
            case "collideWithEntity", "decreaseAirSupply", "playStepSound" -> true;
            default -> super.mcc$answers(method);
        };
    }

    /** It needs no air. */
    @Override
    protected int decreaseAirSupply(int air) {
        return air;
    }

    /** A monster that touches it becomes its target now and then. */
    @Override
    protected void collideWithEntity(Entity other) {
        if (mcc$hosted() && other instanceof IMob && other instanceof EntityLivingBase living && getRNG().nextInt(20) == 0) setAttackTarget(living);
        super.collideWithEntity(other);
    }

    /** Counts the arm and the poppy down; its steps throw up bits of the ground. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        if (mcc$attackTimer > 0) --mcc$attackTimer;
        if (mcc$holdRoseTick > 0) --mcc$holdRoseTick;
        double mx = mcc$get$motionX(this), mz = mcc$get$motionZ(this);
        if (mx * mx + mz * mz <= 2.500000277905201E-7D || rand.nextInt(5) != 0) return;
        World world = mcc$world();
        int x = MathHelper.floor_double(mcc$get$posX(this)), y = MathHelper.floor_double(mcc$get$posY(this) - 0.20000000298023224D - yOffset), z = MathHelper.floor_double(mcc$get$posZ(this));
        Block block = world.getBlock(x, y, z);
        if (block.getMaterial() == Material.air) return;
        float width = mcc$get$width(this);
        world.spawnParticle("blockcrack_" + Block.getIdFromBlock(block) + "_" + world.getBlockMetadata(x, y, z), mcc$get$posX(this) + (rand.nextFloat() - 0.5D) * width,
                mcc$get$boundingBox(this).minY + 0.1D, mcc$get$posZ(this) + (rand.nextFloat() - 0.5D) * width, 4.0D * (rand.nextFloat() - 0.5D), 0.5D, (rand.nextFloat() - 0.5D) * 4.0D);
    }

    @Override
    public void handleHealthUpdate(byte state) {
        if (state == 4 && mcc$hosted()) {
            mcc$attackTimer = 10;
            playSound("mob.irongolem.throw", 1.0F, 1.0F);
        } else if (state == 11 && mcc$hosted()) {
            mcc$holdRoseTick = 400;
        } else {
            super.handleHealthUpdate(state);
        }
    }

    /** The village thinks worse of a player who kills its golem. */
    @Override
    public void onDeath(legacyconnector.v1_7_10.net.minecraft.util.DamageSource source) {
        if (mcc$hosted() && !isPlayerCreated() && mcc$get$attackingPlayer(this) != null && villageObj != null) {
            villageObj.setReputationForPlayer(mcc$get$attackingPlayer(this).getCommandSenderName(), -5);
        }
        super.onDeath(source);
    }

    @Override
    protected void playStepSound(int x, int y, int z, Block block) {
        playSound("mob.irongolem.walk", 1.0F, 1.0F);
    }

    /** Up to two poppies and three to five iron ingots. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int poppies = rand.nextInt(3);
        for (int i = 0; i < poppies; i++) dropItemWithOffset(Item.getItemFromBlock(Blocks.red_flower), 1, 0.0F);
        int ingots = 3 + rand.nextInt(3);
        for (int i = 0; i < ingots; i++) dropItem(Items.iron_ingot, 1);
    }

    @Override
    protected String getHurtSound() {
        return "mob.irongolem.hit";
    }

    @Override
    protected String getDeathSound() {
        return "mob.irongolem.death";
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("PlayerCreated", isPlayerCreated());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setPlayerCreated(tag.getBoolean("PlayerCreated"));
    }
}
