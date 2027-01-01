package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBreakDoor;
import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveThroughVillage;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIZombieAttack;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/**
 * 1.12.2 zombie. A view of a modern zombie reads and changes the modern one (child, arms raised); a mod's subclass is a hosted mob
 * with the 1.12 zombie AI, attributes, sounds and loot.
 */
public class EntityZombie extends EntityMob {
    public static final IAttribute SPAWN_REINFORCEMENTS_CHANCE = new RangedAttribute(null, "zombie.spawnReinforcements", 0.0D, 0.0D, 1.0D)
            .setDescription("Spawn Reinforcements Chance");
    private static final DataParameter<Boolean> IS_CHILD =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityZombie.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.Zombie.class, "DATA_BABY_ID");
    private static final DataParameter<Integer> VILLAGER_TYPE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityZombie.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.monster.Zombie.class,
                    (v, m) -> v.isVillager() ? v.getVillagerType() + 1 : 0,
                    (v, m, value) -> v.mcc$setVillager(value > 0, value - 1));
    private static final DataParameter<Boolean> ARMS_RAISED =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityZombie.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.Zombie.class,
                    (v, m) -> m.isAggressive(),
                    (v, m, value) -> m.setAggressive(value));
    private static final java.util.UUID BABY_SPEED_BOOST_ID = java.util.UUID.fromString("B9766B59-9566-4402-BC1F-2EE2A276D836");
    private static final AttributeModifier BABY_SPEED_BOOST = new AttributeModifier(BABY_SPEED_BOOST_ID, "Baby speed boost", 0.5D, 1);
    private final EntityAIBreakDoor breakDoor = new EntityAIBreakDoor(this);
    private boolean mcc$canBreakDoors;

    public EntityZombie(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.95F);
    }

    protected EntityZombie(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Zombie mcc$zombie() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Zombie z ? z : null;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(IS_CHILD, false);
        dataManager.register(VILLAGER_TYPE, 0);
        dataManager.register(ARMS_RAISED, false);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new EntityAISwimming(this));
        tasks.addTask(2, new EntityAIZombieAttack(this, 1.0D, false));
        tasks.addTask(5, new EntityAIMoveTowardsRestriction(this, 1.0D));
        tasks.addTask(7, new EntityAIWanderAvoidWater(this, 1.0D));
        tasks.addTask(8, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new EntityAILookIdle(this));
        applyEntityAI();
    }

    protected void applyEntityAI() {
        tasks.addTask(6, new EntityAIMoveThroughVillage(this, 1.0D, false));
        targetTasks.addTask(1, new EntityAIHurtByTarget(this, true, EntityPigZombie.class));
        targetTasks.addTask(2, new EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true));
        targetTasks.addTask(3, new EntityAINearestAttackableTarget<>(this, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class, false));
        targetTasks.addTask(3, new EntityAINearestAttackableTarget<>(this, EntityIronGolem.class, true));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(35.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.23000000417232513D);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(3.0D);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(2.0D);
        getAttributeMap().registerAttribute(SPAWN_REINFORCEMENTS_CHANCE).setBaseValue(rand.nextDouble() * ForgeModContainer.zombieSummonBaseChance);
    }

    public void setArmsRaised(boolean raised) {
        var z = mcc$zombie();
        if (z != null) z.setAggressive(raised);
        else dataManager.set(ARMS_RAISED, raised);
    }

    public boolean isArmsRaised() {
        var z = mcc$zombie();
        return z != null ? z.isAggressive() : Boolean.TRUE.equals(dataManager.get(ARMS_RAISED));
    }

    public boolean isBreakDoorsTaskSet() {
        var z = mcc$zombie();
        return z != null ? z.canBreakDoors() : mcc$canBreakDoors;
    }

    public void setBreakDoorsAItask(boolean enabled) {
        var z = mcc$zombie();
        if (z != null) {
            z.setCanBreakDoors(enabled);
            return;
        }
        if (mcc$canBreakDoors == enabled) return;
        mcc$canBreakDoors = enabled;
        if (getNavigator() instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround ground) ground.setBreakDoors(enabled);
        if (enabled) tasks.addTask(1, breakDoor);
        else tasks.removeTask(breakDoor);
    }

    @Override
    public boolean isChild() {
        var z = mcc$zombie();
        return z != null ? z.isBaby() : Boolean.TRUE.equals(dataManager.get(IS_CHILD));
    }

    public void setChild(boolean child) {
        var z = mcc$zombie();
        if (z != null) {
            z.setBaby(child);
            return;
        }
        dataManager.set(IS_CHILD, child);
        World world = mcc$get$world(this);
        var speed = getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED);
        if (world != null && !world.isRemote && speed != null) {
            speed.removeModifier(BABY_SPEED_BOOST);
            if (child) speed.applyModifier(BABY_SPEED_BOOST);
        }
        setChildSize(child);
    }

    public void setChildSize(boolean child) {
        multiplySize(child ? 0.5F : 1.0F);
    }

    private float mcc$zombieWidth = -1.0F;
    private float mcc$zombieHeight;

    /** As in 1.12.2: the first size is applied, a later one only by the next {@link #multiplySize} (a mod's zombie sets its size and then multiplies). */
    @Override
    public final void setSize(float width, float height) {
        boolean sized = mcc$zombieWidth > 0.0F && mcc$zombieHeight > 0.0F;
        mcc$zombieWidth = width;
        mcc$zombieHeight = height;
        if (!sized) multiplySize(1.0F);
    }

    protected final void multiplySize(float size) {
        // a view of the game's zombie has no size of its own until a mod sets one
        boolean sized = mcc$zombieWidth > 0.0F && mcc$zombieHeight > 0.0F;
        super.setSize((sized ? mcc$zombieWidth : mcc$get$zombieWidth(this)) * size, (sized ? mcc$zombieHeight : mcc$get$zombieHeight(this)) * size);
    }

    /** Phantom: the size of the grown zombie; of the game's zombies the size of their kind. */
    @Deprecated
    public float zombieWidth;
    @Deprecated
    public float zombieHeight;

    public static float mcc$get$zombieWidth(EntityZombie e) {
        var z = e.mcc$hosted() ? null : e.mcc$zombie();
        return z != null ? z.getType().getWidth() : e.mcc$zombieWidth;
    }

    public static void mcc$set$zombieWidth(EntityZombie e, float v) {
        e.mcc$zombieWidth = v;
    }

    public static float mcc$get$zombieHeight(EntityZombie e) {
        var z = e.mcc$hosted() ? null : e.mcc$zombie();
        return z != null ? z.getType().getHeight() : e.mcc$zombieHeight;
    }

    public static void mcc$set$zombieHeight(EntityZombie e, float v) {
        e.mcc$zombieHeight = v;
    }

    // ------------------------------------------------------------------ 1.8 to 1.10: the villager zombie was a value of this class

    /** 1.8 to 1.10: whether this is a zombie villager. */
    public boolean isVillager() {
        var z = mcc$zombie();
        if (z != null && !mcc$hosted()) return org.kylebeep.legacyconnector.core.EntityKinds.typeOf(z) == net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER;
        Integer type = dataManager.get(VILLAGER_TYPE);
        return type != null && type > 0;
    }

    /** 1.8: makes it a zombie villager of any profession, or a plain zombie. */
    public void setVillager(boolean villager) {
        if (villager != isVillager()) mcc$setVillager(villager, -1);
    }

    /** 1.9: makes it a zombie villager of that profession (1.12's ids 0 to 5). */
    public void setVillagerType(int profession) {
        mcc$setVillager(true, profession);
    }

    /** 1.9 and 1.10, Forge: the same with the profession itself; null for a plain zombie. */
    public void setVillagerType(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession profession) {
        mcc$setVillager(profession != null, legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getId(profession));
    }

    /** 1.9: the profession's id. */
    public int getVillagerType() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.ZombieVillager v && !mcc$hosted()) {
            return legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.mcc$legacyProfession(v.getVillagerData().getProfession());
        }
        Integer type = dataManager.get(VILLAGER_TYPE);
        return type == null ? 0 : Math.max(type - 1, 0);
    }

    /** 1.9 and 1.10, Forge: the profession, null for a plain zombie. */
    public legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession getVillagerTypeForge() {
        return isVillager() ? legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry.getById(getVillagerType()) : null;
    }

    private void mcc$setVillager(boolean villager, int profession) {
        var z = mcc$zombie();
        if (z == null || mcc$hosted()) {
            dataManager.set(VILLAGER_TYPE, villager ? Math.max(profession, 0) + 1 : 0);
            return;
        }
        org.kylebeep.legacyconnector.core.EntityKinds.become(z, villager ? net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER
                : net.minecraft.world.entity.EntityType.ZOMBIE, e -> {
            if (e != mcc$entity) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(this, e);
            if (profession >= 0 && e instanceof net.minecraft.world.entity.monster.ZombieVillager v
                    && !(e == z && legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.mcc$reads(e, v.getVillagerData().getProfession(), profession))) {
                v.setVillagerData(v.getVillagerData().setProfession(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.mcc$modernProfession(profession)));
            }
        });
    }

    /** 1.8 to 1.10 (and 1.12's zombie villager): whether it is being cured. */
    public boolean isConverting() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.ZombieVillager v && !mcc$hosted() && v.isConverting();
    }

    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        if (isChild()) experienceValue = (int) (experienceValue * 2.5F);
        return super.getExperiencePoints(player);
    }

    /** Whether it burns in daylight (husks and mods' zombies override this). */
    protected boolean shouldBurnInDay() {
        return true;
    }

    @Override
    public void onLivingUpdate() {
        World world = mcc$get$world(this);
        if (mcc$hosted() && world != null && !world.isRemote && world.isDaytime() && !isChild() && shouldBurnInDay()) {
            mcc$burnInSun(new BlockPos(mcc$get$posX(this), mcc$get$posY(this) + getEyeHeight(), mcc$get$posZ(this)));
        }
        super.onLivingUpdate();
    }

    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        boolean hit = super.attackEntityAsMob(target);
        if (hit && mcc$entity != null && isBurning() && getHeldItemMainhand().isEmpty() && rand.nextFloat() < mcc$entity.level().getCurrentDifficultyAt(
                mcc$entity.blockPosition()).getEffectiveDifficulty() * 0.3F) {
            target.setFire(2 * (int) mcc$entity.level().getCurrentDifficultyAt(mcc$entity.blockPosition()).getEffectiveDifficulty());
        }
        return hit;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.ZOMBIE_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.ZOMBIE_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.ZOMBIE_DEATH);
    }

    protected SoundEvent getStepSound() {
        return legacy(SoundEvents.ZOMBIE_STEP);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute getCreatureAttribute() {
        return legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEAD;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/zombie");
    }

    @Override
    protected void setEquipmentBasedOnDifficulty(DifficultyInstance difficulty) {
        super.setEquipmentBasedOnDifficulty(difficulty);
        if (rand.nextFloat() < (mcc$entity != null && mcc$entity.level().getDifficulty() == net.minecraft.world.Difficulty.HARD ? 0.05F : 0.01F)) {
            int i = rand.nextInt(3);
            var item = i == 0 ? legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_SWORD : legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_SHOVEL;
            setItemStackToSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item));
        }
    }

    @Override
    public IEntityLivingData onInitialSpawn(DifficultyInstance difficulty, IEntityLivingData livingdata) {
        livingdata = super.onInitialSpawn(difficulty, livingdata);
        if (mcc$hosted()) {
            float f = difficulty == null ? 0.0F : difficulty.getClampedAdditionalDifficulty();
            World world = mcc$get$world(this);
            setCanPickUpLoot(rand.nextFloat() < 0.55F * f);
            if (livingdata == null) livingdata = new GroupData(world.rand.nextFloat() < ForgeModContainer.zombieBabyChance);
            if (livingdata instanceof GroupData group && group.isChild) {
                setChild(true);
                mcc$mountChicken(world, difficulty);
            }
            setBreakDoorsAItask(rand.nextFloat() < f * 0.1F);
            if (difficulty != null) {
                setEquipmentBasedOnDifficulty(difficulty);
                setEnchantmentBasedOnDifficulty(difficulty);
            }
            mcc$wearPumpkin();
            getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).applyModifier(new AttributeModifier("Random spawn bonus", rand.nextDouble() * 0.05000000074505806D, 0));
            double range = rand.nextDouble() * 1.5D * f;
            if (range > 1.0D) getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).applyModifier(new AttributeModifier("Random zombie-spawn bonus", range, 2));
            if (rand.nextFloat() < f * 0.05F) {
                getEntityAttribute(SPAWN_REINFORCEMENTS_CHANCE).applyModifier(new AttributeModifier("Leader zombie bonus", rand.nextDouble() * 0.25D + 0.5D, 0));
                getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).applyModifier(new AttributeModifier("Leader zombie bonus", rand.nextDouble() * 3.0D + 1.0D, 2));
                setBreakDoorsAItask(true);
            }
        }
        return livingdata;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$zombie() != null && mcc$ownTag(tag)) return;
        if (isChild()) tag.setBoolean("IsBaby", true);
        tag.setBoolean("CanBreakDoors", isBreakDoorsTaskSet());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$zombie() != null && mcc$ownTag(tag)) return;
        if (tag.getBoolean("IsBaby")) setChild(true);
        setBreakDoorsAItask(tag.getBoolean("CanBreakDoors"));
    }

    @Override
    public float getEyeHeight() {
        return mcc$zombie() != null ? super.getEyeHeight() : isChild() ? 0.93F : 1.74F;
    }

    @Override
    public double getYOffset() {
        return isChild() ? 0.0D : -0.45D;
    }

    /** The head a charged creeper's blast drops: the zombie head (skull meta 2; husks and villagers drop it too, as in 1.12.2). */
    protected legacyconnector.v1_12_2.net.minecraft.item.ItemStack getSkullDrop() {
        return new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.SKULL, 1, 2);
    }

    /** A child rides a chicken standing near, one in twenty, or brings its own. */
    private void mcc$mountChicken(World world, DifficultyInstance difficulty) {
        if (world.rand.nextFloat() < 0.05D) {
            var near = world.getEntitiesWithinAABB(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityChicken.class, getEntityBoundingBox().grow(5.0D, 3.0D, 5.0D),
                    legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.IS_STANDALONE);
            if (near.isEmpty()) return;
            var chicken = (legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityChicken) near.get(0);
            chicken.setChickenJockey(true);
            startRiding(chicken);
        } else if (world.rand.nextFloat() < 0.05D) {
            var chicken = new legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityChicken(world);
            chicken.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), 0.0F);
            chicken.onInitialSpawn(difficulty, null);
            chicken.setChickenJockey(true);
            world.spawnEntity(chicken);
            startRiding(chicken);
        }
    }

    /** Hurt, on hard difficulty by chance, it calls another zombie; a mod's event may allow or forbid that or send its own. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!super.attackEntityFrom(source, amount)) return false;
        World world = mcc$get$world(this);
        if (!mcc$hosted() || world == null || world.isRemote) return true;
        legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target = getAttackTarget();
        if (target == null && source != null && source.getTrueSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase by) target = by;
        int x = MathHelper.floor(mcc$get$posX(this)), y = MathHelper.floor(mcc$get$posY(this)), z = MathHelper.floor(mcc$get$posZ(this));
        double chance = getEntityAttribute(SPAWN_REINFORCEMENTS_CHANCE).getAttributeValue();
        var event = legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.fireZombieSummonAid(this, world, x, y, z, target, chance);
        if (event.getResult() == Event.Result.DENY) return true;
        boolean allowed = event.getResult() == Event.Result.ALLOW;
        if (!allowed && (target == null || world.getDifficulty() != legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.HARD || rand.nextFloat() >= chance
                || !world.getGameRules().getBoolean("doMobSpawning"))) return true;
        EntityZombie aid = allowed && event.getCustomSummonedAid() != null ? event.getCustomSummonedAid() : new EntityZombie(world);
        if (mcc$placeAid(world, rand, aid, target, x, y, z)) {
            getEntityAttribute(SPAWN_REINFORCEMENTS_CHANCE).applyModifier(new AttributeModifier("Zombie reinforcement caller charge", -0.05000000074505806D, 0));
            var called = aid.getEntityAttribute(SPAWN_REINFORCEMENTS_CHANCE);
            if (called != null) called.applyModifier(new AttributeModifier("Zombie reinforcement callee charge", -0.05000000074505806D, 0));
        }
        return true;
    }

    /** Places a called zombie 7 to 40 blocks from the summoner: in the dark, on solid ground, away from players. Whether a spot was found. */
    public static boolean mcc$placeAid(World world, java.util.Random rand, EntityZombie aid,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, int x, int y, int z) {
        for (int i = 0; i < 50; ++i) {
            int ax = x + MathHelper.getInt(rand, 7, 40) * MathHelper.getInt(rand, -1, 1);
            int ay = y + MathHelper.getInt(rand, 7, 40) * MathHelper.getInt(rand, -1, 1);
            int az = z + MathHelper.getInt(rand, 7, 40) * MathHelper.getInt(rand, -1, 1);
            BlockPos ground = new BlockPos(ax, ay - 1, az);
            if (!world.isSideSolid(ground, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP) || world.getLightFromNeighbors(new BlockPos(ax, ay, az)) >= 10) continue;
            aid.setPosition(ax, ay, az);
            if (world.isAnyPlayerWithinRangeAt(ax, ay, az, 7.0D) || !world.checkNoEntityCollision(aid.getEntityBoundingBox(), aid)
                    || !world.getCollisionBoxes(aid, aid.getEntityBoundingBox()).isEmpty() || world.containsAnyLiquid(aid.getEntityBoundingBox())) continue;
            world.spawnEntity(aid);
            if (target != null) aid.setAttackTarget(target);
            aid.onInitialSpawn(world.getDifficultyForLocation(new BlockPos(aid)), null);
            return true;
        }
        return false;
    }

    /** A killed villager rises as a zombie: always on hard difficulty, every other time on normal. */
    @Override
    public void onKillEntity(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase victim) {
        super.onKillEntity(victim);
        World world = mcc$get$world(this);
        if (!mcc$hosted() || world == null || world.isRemote || !(victim instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager villager)) return;
        var difficulty = world.getDifficulty();
        boolean hard = difficulty == legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.HARD;
        if (!hard && (difficulty != legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.NORMAL || rand.nextBoolean())) return;
        var risen = new EntityZombieVillager(world);
        risen.copyLocationAndAnglesFrom(villager);
        world.removeEntity(villager);
        risen.onInitialSpawn(world.getDifficultyForLocation(new BlockPos(risen)), new GroupData(false));
        if (risen.mcc$entity instanceof net.minecraft.world.entity.monster.ZombieVillager to && villager.mcc$entity instanceof net.minecraft.world.entity.npc.Villager from) {
            to.setVillagerData(from.getVillagerData());
        } else {
            risen.setProfession(villager.getProfession());
        }
        risen.setChild(villager.isChild());
        risen.setNoAI(villager.isAIDisabled());
        if (villager.hasCustomName()) {
            risen.setCustomNameTag(villager.getCustomNameTag());
            risen.setAlwaysRenderNameTag(villager.getAlwaysRenderNameTag());
        }
        world.spawnEntity(risen);
        world.playEvent(null, 1026, new BlockPos(this), 0);
    }

    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);
        if (mcc$hosted() && !mcc$get$world(this).isRemote) mcc$leaveHead(cause, getSkullDrop());
    }

    @Override
    protected void playStepSound(BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        playSound(getStepSound(), 0.15F, 1.0F);
    }

    /** A child on a chicken leaves eggs alone. */
    @Override
    public boolean canEquipItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return !(stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.EGG && isChild() && isRiding()) && super.canEquipItem(stack);
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        if (IS_CHILD.equals(key) && mcc$zombie() == null) setChildSize(isChild());
        super.notifyDataManagerChange(key);
    }

    /** What the zombies of one group share: whether they are children. */
    class GroupData implements IEntityLivingData {
        public boolean isChild;

        private GroupData(boolean isChild) {
            this.isChild = isChild;
        }
    }
}
