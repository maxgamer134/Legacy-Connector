package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.ForgeModContainer;
import legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;

/** 1.7.10 zombie state: baby flag in watcher slot 12, villager flag in slot 13. */
public class EntityZombie extends EntityMob {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityZombie(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityZombie(World world) {
        super(world);
        // 1.7.10's constructor: a mod's zombie (Thaumcraft's brainy zombies) adds to this task list instead of building it
        mcc$breakDoors();
        // 1.6.4 and older: every zombie breaks doors, and the tasks behind that stand one place further up
        boolean older = Ids.idEraClass(getClass());
        int shift = older ? 1 : 0;
        tasks.addTask(0, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        if (older) tasks.addTask(1, mcc$breakDoors);
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide(this, EntityPlayer.class, 1.0D, false));
        tasks.addTask(4 - shift, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide(this,
                legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager.class, 1.0D, true));
        tasks.addTask(5 - shift, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction(this, 1.0D));
        tasks.addTask(6 - shift, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveThroughVillage(this, 1.0D, false));
        tasks.addTask(7 - shift, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(8 - shift, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8 - shift, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true));
        targetTasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget(this,
                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 0, true));
        targetTasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget(this,
                legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager.class, 0, false));
        mcc$kindSize(0.6F, 1.8F);
    }

    /** The chance a hurt zombie calls reinforcements (subclasses set it: Thaumcraft's brainy zombies turn it off). */
    protected static final legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttribute field_110186_bp =
            new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.RangedAttribute("zombie.spawnReinforcements", 0.0D, 0.0D, 1.0D)
                    .setDescription("Spawn Reinforcements Chance");

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.followRange).setBaseValue(40.0D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.23000000417232513D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
        getAttributeMap().registerAttribute(field_110186_bp).setBaseValue(rand.nextDouble() * ForgeModContainer.zombieSummonBaseChance);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(12, (byte) 0);
        dataWatcher.addObject(13, (byte) 0);
        dataWatcher.addObject(14, (byte) 0);
    }

    public boolean isVillager() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.zombie.Zombie z && !mcc$hosted())
            return org.kylebeep.legacyconnector.core.EntityKinds.typeOf(z) == net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER;
        return dataWatcher.getWatchableObjectByte(13) == 1;
    }

    private final legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBreakDoor mcc$breakDoors = new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBreakDoor(this);
    private boolean mcc$breaksDoors;

    /** {@code func_146070_a}: lets the zombie break doors down (adds or removes the break-door task). */
    public void func_146070_a(boolean breakDoors) {
        if (mcc$zombie() != null) mcc$zombie().setCanBreakDoors(breakDoors);
        if (mcc$breaksDoors == breakDoors) return;
        mcc$breaksDoors = breakDoors;
        if (breakDoors) tasks.addTask(1, mcc$breakDoors);
        else tasks.removeTask(mcc$breakDoors);
    }

    /** A vanilla zombie becomes a modern zombie villager (or back); a mod's own keeps the value. */
    public void setVillager(boolean villager) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.zombie.Zombie z && !mcc$hosted()) {
            if (villager != isVillager()) org.kylebeep.legacyconnector.core.EntityKinds.become(z, villager ? net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER
                    : net.minecraft.world.entity.EntityType.ZOMBIE, e -> org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.bind(this, e));
            return;
        }
        dataWatcher.updateObject(13, (byte) (villager ? 1 : 0));
    }

    private float mcc$baseWidth = -1.0F;
    private float mcc$baseHeight;

    /** 1.7.10 keeps the size of the grown zombie: the first one set is applied, a later one waits for the next {@link #func_146069_a} (1.6.4 and older: at once). */
    @Override
    public void setSize(float width, float height) {
        if (!mcc$hosted() || Ids.idEraClass(getClass())) {
            super.setSize(width, height);
            return;
        }
        boolean sized = mcc$baseWidth > 0.0F && mcc$baseHeight > 0.0F;
        mcc$baseWidth = width;
        mcc$baseHeight = height;
        if (!sized) func_146069_a(1.0F);
    }

    /** {@code func_146069_a}: the size of the grown zombie times {@code scale}. */
    protected final void func_146069_a(float scale) {
        if (mcc$hosted()) super.setSize(mcc$baseWidth * scale, mcc$baseHeight * scale);
    }

    /** {@code func_146071_k}: half the size for a child. */
    public void func_146071_k(boolean child) {
        func_146069_a(child ? 0.5F : 1.0F);
    }

    public boolean isChild() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.zombie.Zombie z && !mcc$hosted()) return z.isBaby();
        return dataWatcher.getWatchableObjectByte(12) == 1;
    }

    public void setChild(boolean child) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.zombie.Zombie z && !mcc$hosted()) {
            z.setBaby(child);
            return;
        }
        boolean older = Ids.idEraClass(getClass());
        if (Ids.before16(getClass())) child = true; // 1.5.2 and older made it a child whatever they were told
        dataWatcher.updateObject(12, (byte) (child ? 1 : 0));
        if (mcc$world() != null && !mcc$world().isRemote) {
            var speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            speed.removeModifier(babySpeedBoostModifier);
            if (child) speed.applyModifier(babySpeedBoostModifier);
        }
        if (!older) func_146071_k(child);
    }

    private static final java.util.UUID babySpeedBoostUUID = java.util.UUID.fromString("B9766B59-9566-4402-BC1F-2EE2A276D836");
    private static final AttributeModifier babySpeedBoostModifier = new AttributeModifier(babySpeedBoostUUID, "Baby speed boost", 0.5D, 1);

    /** 1.7.10: seldom (more often on hard) an iron sword or shovel on top of the armour. */
    @Override
    protected void addRandomArmor() {
        super.addRandomArmor();
        if (!mcc$hosted() || mcc$entity.level().isClientSide()) return;
        if (rand.nextFloat() >= (mcc$entity.level().getDifficulty() == net.minecraft.world.Difficulty.HARD ? 0.05F : 0.01F)) return;
        setCurrentItemOrArmor(0, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(rand.nextInt(3) == 0
                ? legacyconnector.v1_7_10.net.minecraft.init.Items.iron_sword : legacyconnector.v1_7_10.net.minecraft.init.Items.iron_shovel));
    }

    /**
     * A spawned zombie: the first of a group settles whether they are children and villagers; a child may ride a chicken. Then its gear and the bonuses, all by
     * the local difficulty. 1.6.4 had neither the chickens nor the rule for doors.
     */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        World world = mcc$world();
        if (!mcc$hosted() || world.isRemote || Ids.before16(getClass())) return data;
        boolean older = Ids.idEraClass(getClass());
        float tension = mcc$localDifficulty();
        setCanPickUpLoot(rand.nextFloat() < 0.55F * tension);
        if (data == null) data = new GroupData(world.rand.nextFloat() < (older ? 0.05F : ForgeModContainer.zombieBabyChance), world.rand.nextFloat() < 0.05F);
        if (data instanceof GroupData group) {
            if (group.field_142046_b) setVillager(true);
            if (group.field_142048_a) {
                setChild(true);
                if (!older) mcc$mountChicken(world);
            }
        }
        if (!older) func_146070_a(rand.nextFloat() < tension * 0.1F);
        addRandomArmor();
        enchantEquipment();
        mcc$wearPumpkin();
        getEntityAttribute(SharedMonsterAttributes.knockbackResistance).applyModifier(new AttributeModifier("Random spawn bonus", rand.nextDouble() * 0.05000000074505806D, 0));
        double range = rand.nextDouble() * 1.5D * (older ? 1.0D : tension);
        if (older || range > 1.0D) getEntityAttribute(SharedMonsterAttributes.followRange).applyModifier(new AttributeModifier("Random zombie-spawn bonus", range, 2));
        if (rand.nextFloat() < tension * 0.05F) {
            getEntityAttribute(field_110186_bp).applyModifier(new AttributeModifier("Leader zombie bonus", rand.nextDouble() * 0.25D + 0.5D, 0));
            getEntityAttribute(SharedMonsterAttributes.maxHealth).applyModifier(new AttributeModifier("Leader zombie bonus", rand.nextDouble() * 3.0D + 1.0D, 2));
            if (!older) func_146070_a(true);
        }
        return data;
    }

    private void mcc$mountChicken(World world) {
        if (world.rand.nextFloat() < 0.05D) {
            var near = world.selectEntitiesWithinAABB(EntityChicken.class, mcc$get$boundingBox(this).expand(5.0D, 3.0D, 5.0D), IEntitySelector.field_152785_b);
            if (near.isEmpty()) return;
            EntityChicken chicken = (EntityChicken) near.get(0);
            chicken.func_152117_i(true);
            mountEntity(chicken);
        } else if (world.rand.nextFloat() < 0.05D) {
            EntityChicken chicken = new EntityChicken(world);
            chicken.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), 0.0F);
            mcc$setUp(chicken, EntitySpawnReason.JOCKEY);
            chicken.func_152117_i(true);
            world.spawnEntityInWorld(chicken);
            mountEntity(chicken);
        }
    }

    /** 1.5.2 and older set a spawned mob up here, and a mod's own method took the place of this one: no children and no bonuses yet. */
    @Override
    public void initCreature() {
        if (!mcc$hosted() || mcc$world().isRemote || !Ids.before16(getClass())) return;
        setCanPickUpLoot(rand.nextFloat() < mcc$oldPickUpChance());
        if (mcc$world().rand.nextFloat() < 0.05F) setVillager(true);
        addRandomArmor();
        enchantEquipment();
        mcc$wearPumpkin();
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("playStepSound") || super.mcc$answers(method);
    }

    /** A grown one burns by day; one that rides a chicken after a target steers it. */
    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) {
            if (!isChild()) mcc$burnInDaylight();
            if (!Ids.idEraClass(getClass()) && getAttackTarget() != null && mcc$get$ridingEntity(this) instanceof EntityChicken chicken) {
                chicken.getNavigator().setPath(getNavigator().getPath(), 1.5D);
            }
        }
        super.onLivingUpdate();
    }

    /** A golden apple starts the cure of a weakened zombie villager. */
    @Override
    public boolean interact(EntityPlayer player) {
        if (!mcc$hosted()) return super.interact(player);
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() != Items.golden_apple || held.getItemDamage() != 0 || !isVillager() || !isPotionActive(Potion.weakness)) return false;
        if (!PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) ItemStack.mcc$set$stackSize(held, ItemStack.mcc$get$stackSize(held) - 1);
        if (ItemStack.mcc$get$stackSize(held) <= 0) player.inventory.setInventorySlotContents(InventoryPlayer.mcc$get$currentItem(player.inventory), null);
        if (!mcc$world().isRemote) startConversion(rand.nextInt(2401) + 3600);
        return true;
    }

    /** Hurt on hard, it may call another zombie from 7 to 40 blocks away (1.6 and later); mods decide with {@code SummonAidEvent}. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!super.attackEntityFrom(source, amount)) return false;
        if (!mcc$hosted() || Ids.before16(getClass())) return true;
        EntityLivingBase target = getAttackTarget();
        if (target == null && getEntityToAttack() instanceof EntityLivingBase living) target = living;
        if (target == null && source.getEntity() instanceof EntityLivingBase living) target = living;
        World world = mcc$world();
        int x = Mth.floor(mcc$get$posX(this)), y = Mth.floor(mcc$get$posY(this)), z = Mth.floor(mcc$get$posZ(this));
        var chance = getEntityAttribute(field_110186_bp);
        var event = ForgeEventFactory.fireZombieSummonAid(this, world, x, y, z, target, chance.getAttributeValue());
        if (event.getResult() == Event.Result.DENY) return true;
        boolean allowed = event.getResult() == Event.Result.ALLOW;
        if (!allowed && (target == null || World.mcc$get$difficultySetting(world) != EnumDifficulty.HARD || rand.nextFloat() >= chance.getAttributeValue())) return true;
        if (world.isRemote) return true;
        EntityZombie aid = allowed && event.customSummonedAid != null ? event.customSummonedAid : new EntityZombie(world);
        if (mcc$placeAid(world, rand, aid, target, x, y, z)) {
            chance.applyModifier(new AttributeModifier("Zombie reinforcement caller charge", -0.05000000074505806D, 0));
            aid.getEntityAttribute(field_110186_bp).applyModifier(new AttributeModifier("Zombie reinforcement callee charge", -0.05000000074505806D, 0));
        }
        return true;
    }

    /** Places a called zombie 7 to 40 blocks from the summoner: in the dark, on solid ground. Whether a spot was found. */
    public static boolean mcc$placeAid(World world, java.util.Random rand, EntityZombie aid, EntityLivingBase target, int x, int y, int z) {
        for (int i = 0; i < 50; i++) {
            int ax = x + mcc$away(rand), ay = y + mcc$away(rand), az = z + mcc$away(rand);
            if (!World.doesBlockHaveSolidTopSurface(world, ax, ay - 1, az) || world.getBlockLightValue(ax, ay, az) >= 10) continue;
            aid.setPosition(ax, ay, az);
            var box = mcc$get$boundingBox(aid);
            if (!world.checkNoEntityCollision(box) || !world.getCollidingBoundingBoxes(aid, box).isEmpty() || world.isAnyLiquid(box)) continue;
            world.spawnEntityInWorld(aid);
            if (target != null) aid.setAttackTarget(target);
            mcc$setUp(aid, EntitySpawnReason.REINFORCEMENT);
            return true;
        }
        return false;
    }

    private static int mcc$away(java.util.Random rand) {
        return MathHelper.getRandomIntegerInRange(rand, 7, 40) * MathHelper.getRandomIntegerInRange(rand, -1, 1);
    }

    /** A burning zombie with empty hands may set its victim on fire. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        boolean hit = super.attackEntityAsMob(target);
        if (hit && mcc$hosted()) {
            int difficulty = World.mcc$get$difficultySetting(mcc$world()).getDifficultyId();
            if (getHeldItem() == null && isBurning() && rand.nextFloat() < difficulty * 0.3F) target.setFire(2 * difficulty);
        }
        return hit;
    }

    @Override
    public int getTotalArmorValue() {
        return mcc$hosted() ? Math.min(super.getTotalArmorValue() + 2, 20) : super.getTotalArmorValue();
    }

    /** A child is worth two and a half times as much. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        if (mcc$hosted() && isChild() && !Ids.idEraClass(getClass())) experienceValue = (int) (experienceValue * 2.5F);
        return super.getExperiencePoints(player);
    }

    @Override
    protected Item getDropItem() {
        return Items.rotten_flesh;
    }

    @Override
    protected void dropRareDrop(int looting) {
        switch (rand.nextInt(3)) {
            case 0 -> dropItem(Items.iron_ingot, 1);
            case 1 -> dropItem(Items.carrot, 1);
            default -> dropItem(Items.potato, 1);
        }
    }

    @Override
    public void handleHealthUpdate(byte state) {
        if (state == 16 && mcc$hosted()) {
            mcc$world().playSound(mcc$get$posX(this) + 0.5D, mcc$get$posY(this) + 0.5D, mcc$get$posZ(this) + 0.5D, "mob.zombie.remedy", 1.0F + rand.nextFloat(), rand.nextFloat() * 0.7F + 0.3F, false);
        } else {
            super.handleHealthUpdate(state);
        }
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEAD;
    }

    @Override
    protected String getLivingSound() {
        return "mob.zombie.say";
    }

    @Override
    protected String getHurtSound() {
        return "mob.zombie.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.zombie.death";
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.zombie.step", 0.15F, 1.0F);
    }

    /** Ticks until a mod's zombie villager being cured turns back into a villager. */
    private int conversionTime;

    private net.minecraft.world.entity.monster.zombie.Zombie mcc$zombie() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.zombie.Zombie z && !mcc$hosted() ? z : null;
    }

    /**
     * A villager it killed rises as a zombie villager (on normal difficulty half of the time, always on hard), keeping its
     * profession, trades and experience; a modern zombie does this itself.
     */
    @Override
    public void onKillEntity(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase victim) {
        super.onKillEntity(victim);
        if (victim == null || !(mcc$entity != null && mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var z = mcc$zombie();
        if (z != null) {
            if (victim.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living) z.killedEntity(level, living);
            return;
        }
        var difficulty = level.getDifficulty();
        if (difficulty != net.minecraft.world.Difficulty.NORMAL && difficulty != net.minecraft.world.Difficulty.HARD) return;
        if (!(victim.mcc$entity instanceof net.minecraft.world.entity.npc.villager.Villager villager)) return;
        if (difficulty != net.minecraft.world.Difficulty.HARD && rand.nextBoolean()) return;
        var converted = villager.convertTo(net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER, false);
        if (converted == null) return;
        converted.finalizeSpawn(level, level.getCurrentDifficultyAt(converted.blockPosition()), net.minecraft.world.entity.EntitySpawnReason.CONVERSION,
                new net.minecraft.world.entity.monster.zombie.Zombie.ZombieGroupData(false, true));
        converted.setVillagerData(villager.getVillagerData());
        converted.setGossips(villager.getGossips().store(net.minecraft.nbt.NbtOps.INSTANCE));
        converted.setTradeOffers(villager.getOffers().copy());
        converted.setVillagerXp(villager.getVillagerXp());
        net.neoforged.neoforge.event.EventHooks.onLivingConvert(villager, converted);
        level.levelEvent(null, 1026, mcc$entity.blockPosition(), 0);
    }

    /** Starts curing a zombie villager: it turns back after {@code ticks} (sooner near iron bars and beds). */
    protected void startConversion(int ticks) {
        var z = mcc$zombie();
        if (z != null) {
            if (z instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.startZombieConversion(zv, ticks);
            return;
        }
        conversionTime = ticks;
        dataWatcher.updateObject(14, (byte) 1);
        removePotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.Potion.weakness.id);
        int amplifier = Math.min(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$difficultySetting(mcc$world()).getDifficultyId() - 1, 0);
        addPotionEffect(new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.Potion.damageBoost.id, ticks, amplifier));
        mcc$world().setEntityState(this, (byte) 16);
    }

    public boolean isConverting() {
        var z = mcc$zombie();
        if (z != null) return z instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv && zv.isConverting();
        return dataWatcher.getWatchableObjectByte(14) == 1;
    }

    /** Ticks a mod's zombie's cure on. */
    @Override
    public void onUpdate() {
        if (mcc$hosted() && !mcc$world().isRemote && isConverting()) {
            conversionTime -= getConversionTimeBoost();
            if (conversionTime <= 0) {
                convertToVillager();
                return;
            }
        }
        super.onUpdate();
    }

    /** Replaces the zombie with a (nauseous) villager. */
    protected void convertToVillager() {
        legacyconnector.v1_7_10.net.minecraft.world.World world = mcc$world();
        var villager = new legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager(world);
        villager.copyLocationAndAnglesFrom(this);
        villager.onSpawnWithEgg(null);
        villager.setLookingForHome();
        if (isChild()) villager.setGrowingAge(-24000);
        world.removeEntity(this);
        world.spawnEntityInWorld(villager);
        villager.addPotionEffect(new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.Potion.confusion.id, 200, 0));
        world.playAuxSFXAtEntity(null, 1017, (int) mcc$get$posX(this), (int) mcc$get$posY(this), (int) mcc$get$posZ(this), 0);
    }

    /** How fast the cure goes: 1, plus a little for iron bars and beds nearby. */
    protected int getConversionTimeBoost() {
        int boost = 1;
        if (rand.nextFloat() < 0.01F) {
            legacyconnector.v1_7_10.net.minecraft.world.World world = mcc$world();
            int found = 0;
            int cx = (int) mcc$get$posX(this), cy = (int) mcc$get$posY(this), cz = (int) mcc$get$posZ(this);
            for (int x = cx - 4; x < cx + 4 && found < 14; ++x) {
                for (int y = cy - 4; y < cy + 4 && found < 14; ++y) {
                    for (int z = cz - 4; z < cz + 4 && found < 14; ++z) {
                        var block = world.getBlock(x, y, z);
                        if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_bars || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.bed) {
                            if (rand.nextFloat() < 0.3F) ++boost;
                            ++found;
                        }
                    }
                }
            }
        }
        return boost;
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /**
     * 1.7.10's zombie spawn data: whether the zombie spawns as a child ({@code field_142048_a}) and as a villager ({@code field_142046_b}). In 1.21 this
     * is the baby/jockey ZombieGroupData; coremod hooks get this view of it (coremod place {@code CoremodSitesServer.ZOMBIE_GROUP}).
     */
    public static class GroupData implements legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData {
        public boolean field_142048_a;
        public boolean field_142046_b;

        public GroupData(boolean child, boolean villager) {
            this.field_142048_a = child;
            this.field_142046_b = villager;
        }
    }

    /** 1.7.10 and 1.6.4: not while it is being cured; 1.5.2 and older had no such rule. */
    @Override
    protected boolean canDespawn() {
        return !isConverting() || legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass());
    }

    /** {@code func_146072_bX}: whether it breaks doors down. */
    public boolean func_146072_bX() {
        var z = mcc$zombie();
        return z != null ? z.canBreakDoors() : mcc$breaksDoors;
    }

    private int mcc$conversionTime() {
        var z = mcc$zombie();
        if (z == null) return conversionTime;
        var saved = new net.minecraft.nbt.CompoundTag(); // a private field of the modern class
        z.addAdditionalSaveData(saved);
        return saved.getIntOr("ConversionTime", 0);
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        if (isChild()) tag.setBoolean("IsBaby", true);
        if (isVillager()) tag.setBoolean("IsVillager", true);
        tag.setInteger("ConversionTime", isConverting() ? mcc$conversionTime() : -1);
        tag.setBoolean("CanBreakDoors", func_146072_bX());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag, "CanBreakDoors")) return;
        if (tag.getBoolean("IsBaby")) setChild(true);
        if (tag.getBoolean("IsVillager")) setVillager(true);
        if (tag.hasKey("ConversionTime", 99) && tag.getInteger("ConversionTime") > -1) startConversion(tag.getInteger("ConversionTime"));
        func_146070_a(tag.getBoolean("CanBreakDoors"));
    }
}
