package legacyconnector.v1_7_10.net.minecraft.entity;

import java.util.Arrays;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITasks;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityJumpHelper;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityLookHelper;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityMoveHelper;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntitySenses;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.pathfinding.PathNavigate;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * 1.7.10 EntityLiving: AI (task lists or the old updateEntityActionState AI), helpers, drops and the mob state the
 * host keeps (target, name tag, persistence, equipment drop chances, leash).
 */
public abstract class EntityLiving extends EntityLivingBase {
    /** The inventory slot (1 boots .. 4 helmet) an item wears in; 0 when it is not armor. */
    public static int getArmorPosition(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (stack != null && stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor) {
            return switch (armor.armorType) {
                case 0 -> 4;
                case 1 -> 3;
                case 2 -> 2;
                case 3 -> 1;
                default -> 0;
            };
        }
        return 0;
    }

    public int livingSoundTime;
    protected int experienceValue;
    protected EntityLookHelper lookHelper;
    protected EntityMoveHelper moveHelper;
    protected EntityJumpHelper jumpHelper;
    private EntityBodyHelper bodyHelper;
    protected PathNavigate navigator;
    /** 1.5.2: chance per armour slot to pick up dropped loot (mods read and write it). */
    public float[] pickUpLootProability = new float[] {0.085F, 0.085F, 0.085F, 0.085F, 0.085F};
    public final EntityAITasks tasks;
    public final EntityAITasks targetTasks;
    protected EntitySenses senses;
    protected float[] equipmentDropChances = new float[5];
    protected float defaultPitch;
    protected int numTicksToChaseTarget;
    private Entity mcc$lookTarget;

    public EntityLiving(World world) {
        super(world);
        this.tasks = new EntityAITasks();
        this.targetTasks = new EntityAITasks();
        this.lookHelper = new EntityLookHelper(this);
        this.moveHelper = new EntityMoveHelper(this);
        this.jumpHelper = new EntityJumpHelper(this);
        this.senses = new EntitySenses(this);
        this.navigator = new PathNavigate(this, world);
        Arrays.fill(equipmentDropChances, 0.085F);
    }

    /** Declared here as well as in the parent, as in the original: mods look it up in this class by reflection. */
    @Override
    public boolean isAIEnabled() {
        return false;
    }

    protected EntityLiving(LivingEntity modern) {
        super(modern);
        this.tasks = new EntityAITasks();
        this.targetTasks = new EntityAITasks();
        // a mob of the game had them too: mods' AI tasks for vanilla mobs read the navigator in their constructor
        this.lookHelper = new EntityLookHelper(this);
        this.moveHelper = new EntityMoveHelper(this);
        this.jumpHelper = new EntityJumpHelper(this);
        this.senses = new EntitySenses(this);
        this.navigator = new PathNavigate(this, mcc$get$worldObj(this));
        // tasks mods add to a modern mob (vanilla's, or another mod's) run as its goals
        // a vanilla mob on 1.7.10's old AI (zombie pigmen, spiders, endermen...: isAIEnabled false) never ran the task lists, so tasks a mod adds to it are no-ops there
        // (Witchery adds a "target Elle" goal to every EntityZombie, which includes the pigman, and 1.7.10 pigmen ignored it); only vanilla types are skipped, other mods' mobs keep their goals
        boolean oldAi = !isAIEnabled() && "minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(modern.getType()).getNamespace());
        if (!oldAi && modern instanceof org.kylebeep.legacyconnector.mixin.MobGoalsAccess goals) {
            this.tasks.mcc$host(modern instanceof Mob m ? m : null, goals.legacyconnector$goals(), false);
            this.targetTasks.mcc$host(modern instanceof Mob m ? m : null, goals.legacyconnector$targets(), true);
        }
    }

    @Override
    public void mcc$left() {
        super.mcc$left();
        tasks.mcc$left();
        targetTasks.mcc$left();
    }

    private Mob mcc$mob() {
        return mcc$entity instanceof Mob m ? m : null;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        var range = getAttributeMap().registerAttribute(SharedMonsterAttributes.followRange);
        // 16 for every mob whose class does not say otherwise; a mob of the game's has its own number already
        if (mcc$entity == null || mcc$hosted()) range.setBaseValue(16.0D);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(11, Byte.valueOf((byte) 0));
        dataWatcher.addObject(10, "");
    }

    /** The body of a mob on the task AI follows its helper; the easing of {@link EntityLivingBase#func_110146_f} is for the others. */
    @Override
    protected float func_110146_f(float yaw, float movement) {
        if (!isAIEnabled()) return super.func_110146_f(yaw, movement);
        if (bodyHelper == null) bodyHelper = new EntityBodyHelper(this);
        bodyHelper.updateRenderAngles();
        return movement;
    }

    public EntityLookHelper getLookHelper() {
        return lookHelper;
    }

    public EntityMoveHelper getMoveHelper() {
        return moveHelper;
    }

    public EntityJumpHelper getJumpHelper() {
        return jumpHelper;
    }

    public PathNavigate getNavigator() {
        return navigator;
    }

    public EntitySenses getEntitySenses() {
        return senses;
    }

    public EntityLivingBase getAttackTarget() {
        Mob m = mcc$mob();
        return m == null || m.getTarget() == null ? null : (EntityLivingBase) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(m.getTarget());
    }

    public void setAttackTarget(EntityLivingBase target) {
        Mob m = mcc$mob();
        if (m == null) return;
        LivingEntity t = target == null ? null : target.mcc$living();
        if (m instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superSetTarget(t);
        else m.setTarget(t);
    }

    public boolean canAttackClass(Class<?> cls) {
        String n = cls.getSimpleName();
        return !n.equals("EntityCreeper") && !n.equals("EntityGhast");
    }

    public void eatGrassBonus() {
    }

    public int getTalkInterval() {
        return 80;
    }

    public void playLivingSound() {
        String s = getLivingSound();
        if (s != null) playSound(s, getSoundVolume(), getSoundPitch());
    }

    protected int getExperiencePoints(EntityPlayer player) {
        if (experienceValue <= 0) return experienceValue;
        int xp = experienceValue;
        for (int i = 0; i < 5; i++) {
            if (getEquipmentInSlot(i) != null && equipmentDropChances[i] <= 1.0F) xp += 1 + getRNG().nextInt(3);
        }
        return xp;
    }

    public void spawnExplosionParticle() {
        if (mcc$mob() != null) mcc$mob().spawnAnim();
    }

    protected String getLivingSound() {
        return null;
    }

    protected Item getDropItem() {
        return null;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Item item = getDropItem();
        if (item == null) {
            mcc$vanillaParentLoot(recentlyHit);
            return;
        }
        int n = getRNG().nextInt(3);
        if (looting > 0) n += getRNG().nextInt(looting + 1);
        for (int i = 0; i < n; i++) dropItem(item, 1);
    }

    /** Loot tables of the 1.7.10 vanilla mob classes, by the shim class's simple name. */
    private static final java.util.Map<String, String> MCC_VANILLA_LOOT = java.util.Map.ofEntries(
            java.util.Map.entry("EntityGiantZombie", "giant"),
            java.util.Map.entry("EntitySlime", "slime"),
            java.util.Map.entry("EntityMagmaCube", "magma_cube"),
            java.util.Map.entry("EntitySilverfish", "silverfish"),
            java.util.Map.entry("EntityBat", "bat"));

    /**
     * A mod's mob that extends a vanilla mob and keeps its drops (no getDropItem or dropFewItems of its own): 1.7.10 dropped what the
     * vanilla mob dropped (a mod's zombie its rotten flesh, a mod's cow leather and beef); the shim's vanilla classes have no drop code, so
     * the vanilla mob's modern loot table is rolled for the hosted entity (its rare drops included).
     */
    private void mcc$vanillaParentLoot(boolean recentlyHit) {
        if (!mcc$hosted() || !(mcc$entity instanceof net.minecraft.world.entity.LivingEntity host)
                || !(host.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        String table = null;
        for (Class<?> c = getClass(); c != null && table == null; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.v1_7_10.net.minecraft.entity.")) table = MCC_VANILLA_LOOT.get(c.getSimpleName());
        }
        if (table == null) return;
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("entities/" + table));
        var loot = level.getServer().reloadableRegistries().getLootTable(key);
        var source = host.getLastDamageSource() != null ? host.getLastDamageSource() : host.damageSources().generic();
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, host)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, host.position())
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
        if (recentlyHit && source.getEntity() instanceof net.minecraft.world.entity.player.Player player) {
            params = params.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.LAST_DAMAGE_PLAYER, player).withLuck(player.getLuck());
        }
        loot.getRandomItems(params.create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY), host.getLootTableSeed(),
                host::spawnAtLocation);
    }

    public void setMoveForward(float forward) {
        mcc$set$moveForward(this, forward);
    }

    protected boolean canDespawn() {
        return true;
    }

    protected void despawnEntity() {
        // Despawning is the server's business: Mob.checkDespawn casts the level to a ServerLevel (NeoForge's despawn event), and mods that
        // call despawnEntity from onLivingUpdate (Twilight Forest's hydra) run on the client copy too, where the cast crashed the game.
        var mob = mcc$mob();
        if (mob == null || mob.level().isClientSide) return;
        if (mob instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost host) host.mcc$vanillaDespawn();
        else mob.checkDespawn();
    }

    /** The host's per tick despawn check: a mod's own {@code despawnEntity} decides, as it did in 1.7.10. */
    public final void mcc$despawnEntity() {
        despawnEntity();
    }

    /** The new AI: target tasks, tasks, then custom move/look/jump helpers (vanilla ones are ticked by the host). */
    protected void updateAITasks() {
        mcc$set$entityAge(this, mcc$get$entityAge(this) + 1);
        senses.clearSensingCache();
        targetTasks.onUpdateTasks();
        tasks.onUpdateTasks();
        updateAITick();
        mcc$ownAi = false;
        if (moveHelper != null && moveHelper.getClass() != EntityMoveHelper.class) moveHelper.onUpdateMoveHelper();
        if (lookHelper != null && lookHelper.getClass() != EntityLookHelper.class) lookHelper.onUpdateLook();
        if (jumpHelper != null && jumpHelper.getClass() != EntityJumpHelper.class) jumpHelper.doJump();
    }

    protected void updateAITick() {
    }

    /** The old AI: idle looking around at nearby players. */
    protected void updateEntityActionState() {
        mcc$set$entityAge(this, mcc$get$entityAge(this) + 1);
        mcc$set$moveStrafing(this, 0.0F);
        setMoveForward(0.0F);
        float range = 8.0F;
        if (getRNG().nextFloat() < 0.02F) {
            EntityPlayer p = mcc$world() == null ? null : mcc$world().getClosestPlayerToEntity(this, range);
            mcc$lookTarget = p;
            numTicksToChaseTarget = p == null ? 0 : 10 + getRNG().nextInt(20);
        }
        if (mcc$lookTarget != null) {
            faceEntity(mcc$lookTarget, 10.0F, getVerticalFaceSpeed());
            if (numTicksToChaseTarget-- <= 0 || !mcc$lookTarget.isEntityAlive() || mcc$lookTarget.getDistanceSqToEntity(this) > range * range) {
                mcc$lookTarget = null;
            }
        } else if (getRNG().nextFloat() < 0.05F) {
            randomYawVelocity = (getRNG().nextFloat() - 0.5F) * 20.0F;
        }
        if (mcc$lookTarget == null && randomYawVelocity != 0.0F) {
            mcc$set$rotationYaw(this, mcc$get$rotationYaw(this) + randomYawVelocity);
            mcc$set$rotationPitch(this, defaultPitch);
        }
        if ((isInWater() || handleLavaMovement()) && getRNG().nextFloat() < 0.8F) mcc$pulseJump();
    }

    /** Who the entity is looking at while idle ({@code currentTarget}), or null. */
    public Entity mcc$lookTarget() {
        return mcc$lookTarget;
    }

    public int getVerticalFaceSpeed() {
        return 40;
    }

    public void faceEntity(Entity target, float maxYawChange, float maxPitchChange) {
        double dx = target.mcc$x() - mcc$x();
        double dz = target.mcc$z() - mcc$z();
        double dy = target instanceof EntityLivingBase l
                ? l.mcc$y() + l.getEyeHeight() - (mcc$y() + getEyeHeight())
                : mcc$middle(target) - (mcc$y() + getEyeHeight());
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
        float pitch = (float) -(Math.atan2(dy, dist) * 180.0 / Math.PI);
        mcc$set$rotationPitch(this, updateRotation(mcc$get$rotationPitch(this), pitch, maxPitchChange));
        mcc$set$rotationYaw(this, updateRotation(mcc$get$rotationYaw(this), yaw, maxYawChange));
    }

    /** Half way up the target's box: where a mob looks at something that is not living (an item, a boat). */
    static double mcc$middle(Entity target) {
        var box = Entity.mcc$get$boundingBox(target);
        return box == null ? target.mcc$y() : (box.minY + box.maxY) / 2.0D;
    }

    private float updateRotation(float current, float target, float max) {
        float d = net.minecraft.util.Mth.wrapDegrees(target - current);
        if (d > max) d = max;
        if (d < -max) d = -max;
        return current + d;
    }

    public boolean getCanSpawnHere() {
        return mcc$freeSpot();
    }

    /** The difficulty where the entity is placed: of the region being generated, or of its level. */
    protected final boolean mcc$peaceful() {
        if (mcc$entity == null) return false;
        var level = mcc$around();
        return level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL;
    }

    /** Nothing in the way and no liquid: all that {@code EntityLiving} asks, for the mobs that leave out the rules of the classes between. */
    protected final boolean mcc$freeSpot() {
        Mob m = mcc$mob();
        if (m == null) return true;
        var region = mcc$region();
        if (region != null) {
            // During chunk generation the real level must not be read (its chunks are the ones being generated, so
            // a blocking getChunk deadlocks the worldgen pool): scan the generation region's blocks instead.
            var box = m.getBoundingBox();
            var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int x = net.minecraft.util.Mth.floor(box.minX); x <= net.minecraft.util.Mth.floor(box.maxX); x++) {
                for (int y = net.minecraft.util.Mth.floor(box.minY); y <= net.minecraft.util.Mth.floor(box.maxY); y++) {
                    for (int z = net.minecraft.util.Mth.floor(box.minZ); z <= net.minecraft.util.Mth.floor(box.maxZ); z++) {
                        pos.set(x, y, z);
                        if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x >> 4, z >> 4)) continue;
                        var state = region.getBlockState(pos);
                        if (!state.getCollisionShape(region, pos).isEmpty() || !state.getFluidState().isEmpty()) return false;
                    }
                }
            }
            return true;
        }
        var level = m.level();
        return level.isUnobstructed(m) && level.noCollision(m) && !level.containsAnyLiquid(m.getBoundingBox());
    }

    public float getRenderSizeModifier() {
        return 1.0F;
    }

    public int getMaxSpawnedInChunk() {
        if (mcc$entity instanceof Mob m && !mcc$hosted()) return m.getMaxSpawnClusterSize(); // wolves 8, horses 6, ghasts 1...
        return 4;
    }

    public int getMaxSafePointTries() {
        if (getAttackTarget() == null) return 3;
        // a mob after its target jumps as deep as a third of its health bears, less on an easier difficulty
        int more = (int) (getHealth() - getMaxHealth() * 0.33F) - (3 - mcc$difficultyId()) * 4;
        return Math.max(more, 0) + 3;
    }

    private int mcc$difficultyId() {
        return mcc$entity == null ? 2 : mcc$entity.level().getDifficulty().getId();
    }

    /** 1.7.10's spawn armour: by the local difficulty a set of one tier, from the boots up, stopping at random. Mobs call it from {@code onSpawnWithEgg}. */
    protected void addRandomArmor() {
        float difficulty = mcc$localDifficulty();
        if (rand.nextFloat() >= 0.15F * difficulty) return;
        int tier = rand.nextInt(2);
        float stop = mcc$entity.level().getDifficulty() == net.minecraft.world.Difficulty.HARD ? 0.1F : 0.25F;
        for (int i = 0; i < 3; ++i) if (rand.nextFloat() < 0.095F) ++tier;
        for (int armor = 3; armor >= 0; --armor) {
            var worn = func_130225_q(armor);
            if (armor < 3 && rand.nextFloat() < stop) break;
            if (worn != null) continue;
            Item item = getArmorItemForSlot(armor + 1, tier);
            if (item != null) setCurrentItemOrArmor(armor + 1, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item));
        }
    }

    /** 1.7.10's enchantments on what a mob spawns with, by the local difficulty. */
    protected void enchantEquipment() {
        float difficulty = mcc$localDifficulty();
        if (difficulty <= 0.0F) return;
        for (int slot = 0; slot <= 4; ++slot) {
            var stack = getEquipmentInSlot(slot);
            if (stack == null || rand.nextFloat() >= (slot == 0 ? 0.25F : 0.5F) * difficulty) continue;
            legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.addRandomEnchantment(rand, stack, (int) (5.0F + difficulty * rand.nextInt(18)));
            setCurrentItemOrArmor(slot, stack);
        }
    }

    /** For a constructor: a mod's own mob keeps out of the water; a mob of the game keeps its modern way finding. */
    protected final void mcc$avoidWater() {
        if (mcc$host() != null) getNavigator().setAvoidsWater(true);
    }

    /** For a constructor, likewise: closed doors are in its way no longer. */
    protected final void mcc$breakDoors() {
        if (mcc$host() != null) getNavigator().setBreakDoors(true);
    }

    /** 31 October: a mob without a helmet wears a pumpkin one time in four, one in ten of them lit, and never drops it. */
    protected final void mcc$wearPumpkin() {
        if (getEquipmentInSlot(4) != null) return;
        var date = mcc$world().getCurrentDate();
        if (date.get(java.util.Calendar.MONTH) + 1 != 10 || date.get(java.util.Calendar.DAY_OF_MONTH) != 31 || rand.nextFloat() >= 0.25F) return;
        setCurrentItemOrArmor(4, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(rand.nextFloat() < 0.1F
                ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.lit_pumpkin : legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin));
        setEquipmentDropChance(4, 0.0F);
    }

    /** {@code mob.onSpawnWithEgg(null)} for a mob of the game made by another one: the modern mob's own spawn setup, which gives it its gear. */
    protected static void mcc$setUp(EntityLiving mob, net.minecraft.world.entity.MobSpawnType reason) {
        if (!mob.mcc$setUpByTheGame(reason)) mob.onSpawnWithEgg(null);
    }

    /**
     * A mob of the game gets its gear, its age and 31 October's pumpkin from its modern spawn setup, in the world or the generation region it stands in.
     * False for a mod's own mob, which has the old setup of its class, and where there is no server world to set it up in.
     */
    private boolean mcc$setUpByTheGame(net.minecraft.world.entity.MobSpawnType reason) {
        if (!(mcc$entity instanceof Mob modern) || mcc$hosted()) return false;
        World world = mcc$world();
        if (world == null || !(world.mcc$level() instanceof net.minecraft.world.level.ServerLevelAccessor level)
                || level instanceof net.minecraft.server.level.ServerLevel live && !live.getServer().isSameThread()) return false;
        modern.finalizeSpawn(level, org.kylebeep.legacyconnector.core.LocalDifficulty.at(level, modern.blockPosition()), reason, null);
        return true;
    }

    /**
     * Sets a new mob on this one and spawns it. 1.7.10 spawned it at once; while this mob is not in the level itself its rider comes with it (the modern
     * spawner adds the riders, and refuses the whole mob when one of them is in the level already).
     */
    protected final void mcc$addRider(EntityLiving rider) {
        rider.mountEntity(this);
        if (mcc$entity != null && mcc$entity.isAddedToLevel()) mcc$world().spawnEntityInWorld(rider);
    }

    /** The chance a mob spawned by a mod of 1.5.2 or older picks up loot: 1.4.7's and 1.5.2's {@code pickUpLootProability}, by difficulty. */
    protected final float mcc$oldPickUpChance() {
        return MCC_OLD_PICK_UP[World.mcc$get$difficultySetting(mcc$world()).getDifficultyId()];
    }

    private static final float[] MCC_OLD_PICK_UP = {0.0F, 0.1F, 0.15F, 0.45F};

    /** The local difficulty where a mod's own mob stands, 0 without a world; a view of a vanilla mob was equipped by the modern game. */
    protected final float mcc$localDifficulty() {
        var world = mcc$get$worldObj(this);
        if (!mcc$hosted() || world == null || world.isRemote) return 0.0F;
        return world.getTensionFactorForBlock(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
    }

    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        initCreature();
        return data;
    }

    /**
     * 1.5.2 and 1.4.7: called once when the mob is spawned into the world (equipment, variants); 1.6.4 moved this into {@code onSpawnWithEgg}. A mod that
     * makes a mob of the game calls the one or the other before it spawns it, and both come here.
     */
    public void initCreature() {
        mcc$setUpByTheGame(net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED);
    }

    public boolean canBeSteered() {
        // a vanilla pig (or strider) ridden by a player holding its stick
        if (mcc$entity instanceof Mob m && !mcc$hosted()) return m instanceof net.minecraft.world.entity.ItemSteerable && m.getControllingPassenger() != null;
        return false;
    }

    /** 1.7.10's own keys, for a mod's own tag (see {@link EntityLivingBase#writeEntityToNBT}). */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
    }

    @Override
    void mcc$oldKeys(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.mcc$oldKeys(tag);
        Mob m = mcc$mob();
        tag.setBoolean("CanPickUpLoot", canPickUpLoot());
        tag.setBoolean("PersistenceRequired", mcc$get$persistenceRequired(this));
        var equipment = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        var chances = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        for (int slot = 0; slot < 5; slot++) {
            var item = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
            var stack = getEquipmentInSlot(slot);
            if (stack != null) stack.writeToNBT(item);
            equipment.appendTag(item);
            chances.appendTag(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagFloat(mcc$dropChance(slot)));
        }
        tag.setTag("Equipment", equipment);
        tag.setTag("DropChances", chances);
        tag.setString("CustomName", getCustomNameTag());
        tag.setBoolean("CustomNameVisible", getAlwaysRenderNameTag());
        tag.setBoolean("Leashed", m != null && org.kylebeep.legacyconnector.core.SavedLiving.leashed(m));
        Entity holder = getLeashedToEntity();
        if (holder == null) return;
        var leash = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        if (holder instanceof EntityLivingBase) {
            leash.setLong("UUIDMost", holder.getUniqueID().getMostSignificantBits());
            leash.setLong("UUIDLeast", holder.getUniqueID().getLeastSignificantBits());
        } else if (holder instanceof EntityHanging knot) {
            leash.setInteger("X", EntityHanging.mcc$get$field_146063_b(knot));
            leash.setInteger("Y", EntityHanging.mcc$get$field_146064_c(knot));
            leash.setInteger("Z", EntityHanging.mcc$get$field_146062_d(knot));
        }
        tag.setTag("Leash", leash);
    }

    /** What is really in the hand: a mod's {@code getHeldItem} may answer with an item it only shows. */
    @Override
    org.kylebeep.legacyconnector.core.OldKeys.Held mcc$held() {
        Mob m = mcc$mob();
        if (m == null) return null;
        return new org.kylebeep.legacyconnector.core.OldKeys.Held() {
            @Override
            public net.minecraft.nbt.CompoundTag item() {
                for (var stack : m.getHandSlots()) return (net.minecraft.nbt.CompoundTag) stack.saveOptional(m.registryAccess());
                return new net.minecraft.nbt.CompoundTag();
            }

            @Override
            public float chance() {
                return mcc$dropChance(0);
            }
        };
    }

    /** A mod's mob keeps its chances in the array (mods write it), a vanilla mob in the modern one. */
    private float mcc$dropChance(int slot) {
        Mob m = mcc$mob();
        if (m == null || mcc$hosted()) return equipmentDropChances[slot];
        return slot == 0 ? m.handDropChances[0] : m.armorDropChances[slot - 1];
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        Mob m = mcc$mob();
        if (mcc$ownTag(tag)) {
            // the host has read it, except what only 1.7.10 wrote: a mod's own tag, given to readFromNBT or a command
            super.readEntityFromNBT(tag);
            if (m == null) return;
            tag = mcc$present(tag); // without what the layer added and no mod changed
            if (tag.hasKey("CustomName", 8) && !tag.getString("CustomName").isEmpty()) {
                String name = mcc$savedName(tag); // the host does not understand a plain name with a space
                if (m.getCustomName() == null || !m.getCustomName().getString().equals(name)) setCustomNameTag(name);
            }
            if (tag.hasKey("Equipment", 9)) mcc$readEquipment(tag);
            if (tag.hasKey("DropChances", 9)) mcc$readChances(tag);
            if (!tag.mcc$modern().contains("leash") && tag.getBoolean("Leashed")) mcc$readLeash(tag);
            return;
        }
        tag = mcc$present(tag);
        super.readEntityFromNBT(tag);
        setCanPickUpLoot(tag.getBoolean("CanPickUpLoot"));
        mcc$set$persistenceRequired(this, tag.getBoolean("PersistenceRequired"));
        if (mcc$entity != null && org.kylebeep.legacyconnector.core.SavedName.isOld(tag.mcc$modern())) {
            var name = org.kylebeep.legacyconnector.core.SavedName.name(tag.mcc$modern(), mcc$entity.registryAccess());
            if (name != null) mcc$entity.setCustomName(name);
        } else if (tag.hasKey("CustomName", 8) && !tag.getString("CustomName").isEmpty()) {
            setCustomNameTag(mcc$savedName(tag));
        }
        setAlwaysRenderNameTag(tag.getBoolean("CustomNameVisible"));
        var modern = tag.mcc$modern();
        boolean old = tag.hasKey("Equipment", 9);
        if (old) mcc$readEquipment(tag);
        if (m != null) {
            // the present game's lists: main hand and off hand, feet to head
            for (int slot = 0; slot < 5; slot++) {
                if (old && !org.kylebeep.legacyconnector.core.OldKeys.kept(modern.getList("Equipment", 10).getCompound(slot))) continue;
                var list = modern.getList(slot == 0 ? "HandItems" : "ArmorItems", 10);
                var item = list.getCompound(slot == 0 ? 0 : slot - 1);
                var stack = org.kylebeep.legacyconnector.core.SavedLiving.stack(m, item);
                if (stack != null || !list.isEmpty()) org.kylebeep.legacyconnector.core.SavedLiving.put(m, mcc$slot(slot), stack == null ? net.minecraft.world.item.ItemStack.EMPTY : stack);
            }
        }
        if (tag.hasKey("DropChances", 9)) {
            mcc$readChances(tag);
        } else {
            for (int slot = 0; slot < 5; slot++) {
                var list = modern.getList(slot == 0 ? "HandDropChances" : "ArmorDropChances", 5);
                if (!list.isEmpty()) mcc$putChance(slot, list.getFloat(slot == 0 ? 0 : slot - 1));
            }
        }
        if (m == null) return;
        if (modern.contains("leash")) {
            m.setLeashData(m.readLeashData(modern));
        } else if (!tag.getBoolean("Leashed")) {
            m.setLeashData(null);
        } else {
            mcc$readLeash(tag);
        }
    }

    private void mcc$readEquipment(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        var list = tag.getTagList("Equipment", 10);
        for (int slot = 0; slot < 5; slot++) {
            var item = list.getCompoundTagAt(slot);
            if (!org.kylebeep.legacyconnector.core.OldKeys.kept(item.mcc$modern())) mcc$putLoaded(slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(item));
        }
    }

    private void mcc$readChances(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        var list = tag.getTagList("DropChances", 5);
        for (int slot = 0; slot < Math.min(5, list.tagCount()); slot++) mcc$putChance(slot, list.getFloatAt(slot));
    }

    private void mcc$readLeash(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (!tag.hasKey("Leash", 10)) return;
        var leash = tag.getCompoundTag("Leash");
        var holder = leash.hasKey("UUIDMost", 4) && leash.hasKey("UUIDLeast", 4) ? new java.util.UUID(leash.getLong("UUIDMost"), leash.getLong("UUIDLeast")) : null;
        var knot = leash.hasKey("X", 99) && leash.hasKey("Y", 99) && leash.hasKey("Z", 99)
                ? new net.minecraft.core.BlockPos(leash.getInteger("X"), leash.getInteger("Y"), leash.getInteger("Z")) : null;
        org.kylebeep.legacyconnector.core.SavedLiving.leash(mcc$mob(), holder, knot);
    }

    /**
     * The name, which the present game saves as a JSON text, always with HurtByTimestamp, which 1.7.10 did not know. A name of 1.7.10 may look like one
     * ("[Guard]"), so its own keys decide next. The attributes say nothing: loading adds the present list to an old tag. A tag with neither (a command) has a text where it is an object or in quotes.
     */
    private String mcc$savedName(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        String name = tag.getString("CustomName");
        if (mcc$entity == null || org.kylebeep.legacyconnector.core.SavedName.isOld(tag.mcc$modern())) return name;
        if (!tag.hasKey("HurtByTimestamp") && (tag.hasKey("HealF") || tag.hasKey("Equipment") || !name.startsWith("{") && !name.startsWith("\""))) return name;
        try {
            var text = Component.Serializer.fromJson(name, mcc$entity.registryAccess());
            return text == null ? name : text.getString();
        } catch (RuntimeException e) {
            return name;
        }
    }

    public void enablePersistence() {
        if (mcc$mob() != null) mcc$mob().setPersistenceRequired();
        else if (mcc$entity == null) mcc$local_persistenceRequired = true;
    }

    public void setCustomNameTag(String name) {
        // the text it has already, which a mod reads without its colours and its language
        if (mcc$entity != null && mcc$entity.hasCustomName() && getCustomNameTag().equals(name)) return;
        if (mcc$entity != null) mcc$entity.setCustomName(name == null || name.isEmpty() ? null : Component.literal(name));
        else if (dataWatcher.mcc$gamesSlot(10)) dataWatcher.updateObject(10, name == null ? "" : name);
    }

    public String getCustomNameTag() {
        if (mcc$entity == null) return mcc$ownName();
        return mcc$entity == null || mcc$entity.getCustomName() == null ? "" : mcc$entity.getCustomName().getString();
    }

    public boolean hasCustomNameTag() {
        return mcc$entity != null ? mcc$entity.hasCustomName() : !mcc$ownName().isEmpty();
    }

    public void setAlwaysRenderNameTag(boolean always) {
        if (mcc$entity != null) mcc$entity.setCustomNameVisible(always);
        else if (dataWatcher.mcc$gamesSlot(11)) dataWatcher.updateObject(11, (byte) (always ? 1 : 0));
    }

    public boolean getAlwaysRenderNameTag() {
        return mcc$entity != null ? mcc$entity.isCustomNameVisible() : mcc$ownNameShown();
    }

    public boolean getAlwaysRenderNameTagForRender() {
        return getAlwaysRenderNameTag();
    }

    public void setEquipmentDropChance(int slot, float chance) {
        mcc$putChance(slot, chance);
    }

    /** For the host: the game's chances as this array has them now. */
    public final void mcc$showDropChances(Mob host) {
        for (int slot = 0; slot < Math.min(5, equipmentDropChances.length); slot++) {
            if (slot == 0) host.handDropChances[0] = equipmentDropChances[0];
            else host.armorDropChances[slot - 1] = equipmentDropChances[slot];
        }
    }

    /** For the host: the game set or read a chance; 1.7.10 had none for the off hand. */
    public final void mcc$takeDropChance(net.minecraft.world.entity.EquipmentSlot modern, float chance) {
        if (modern == net.minecraft.world.entity.EquipmentSlot.OFFHAND) return;
        int slot = modern == net.minecraft.world.entity.EquipmentSlot.MAINHAND ? 0 : modern.getIndex() + 1;
        if (slot < equipmentDropChances.length) equipmentDropChances[slot] = chance;
    }

    private void mcc$putChance(int slot, float chance) {
        if (slot >= 0 && slot < equipmentDropChances.length) equipmentDropChances[slot] = chance;
        Mob m = mcc$mob();
        if (m != null) m.setDropChance(mcc$slot(slot), chance);
    }

    public boolean canPickUpLoot() {
        Mob m = mcc$mob();
        return m != null ? m.canPickUpLoot() : mcc$entity == null && mcc$local_canPickUpLoot;
    }

    private boolean mcc$local_canPickUpLoot;

    @Override
    Runnable mcc$leaving() {
        var living = super.mcc$leaving();
        Mob m = mcc$mob();
        String name = m == null || m.getCustomName() == null ? "" : m.getCustomName().getString();
        boolean shown = m != null && m.isCustomNameVisible();
        mcc$local_canPickUpLoot = m != null && m.canPickUpLoot();
        mcc$local_persistenceRequired = m != null && m.persistenceRequired;
        return () -> {
            living.run();
            if (dataWatcher.mcc$gamesSlot(10)) dataWatcher.updateObject(10, name);
            if (dataWatcher.mcc$gamesSlot(11)) dataWatcher.updateObject(11, (byte) (shown ? 1 : 0));
        };
    }

    /** The name of one without an entity of the game, in the watcher's slots as 1.7.10 kept it. */
    private String mcc$ownName() {
        return dataWatcher != null && dataWatcher.mcc$gamesSlot(10) ? dataWatcher.getWatchableObjectString(10) : "";
    }

    private boolean mcc$ownNameShown() {
        return dataWatcher != null && dataWatcher.mcc$gamesSlot(11) && dataWatcher.getWatchableObjectByte(11) == 1;
    }

    @Override
    Runnable mcc$carried() {
        var living = super.mcc$carried();
        String name = mcc$ownName();
        boolean shown = mcc$ownNameShown();
        return () -> {
            living.run();
            Mob m = mcc$mob();
            if (m == null) return;
            if (!name.isEmpty()) m.setCustomName(Component.literal(name));
            if (shown) m.setCustomNameVisible(true);
            if (mcc$local_canPickUpLoot) m.setCanPickUpLoot(true);
            if (mcc$local_persistenceRequired) m.persistenceRequired = true;
        };
    }

    public void setCanPickUpLoot(boolean b) {
        Mob m = mcc$mob();
        if (m != null) m.setCanPickUpLoot(b);
        else if (mcc$entity == null) mcc$local_canPickUpLoot = b;
    }

    public boolean isNoDespawnRequired() {
        Mob m = mcc$mob();
        return m != null ? m.isPersistenceRequired() : mcc$entity == null && mcc$local_persistenceRequired;
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        // a vanilla mob right-clicked by legacy code (a fake player milking, shearing, breeding, taming): the modern mob's interaction
        if (mcc$entity instanceof Mob m && !mcc$hosted() && player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p) {
            try {
                return m.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction();
            } catch (RuntimeException e) {
                return false;
            }
        }
        return interact(player);
    }

    protected boolean interact(EntityPlayer player) {
        return false;
    }

    public void clearLeashed(boolean sendPacket, boolean dropLead) {
        Mob m = mcc$mob();
        if (m != null) m.dropLeash(sendPacket, dropLead);
    }

    public boolean allowLeashing() {
        if (mcc$hosted()) return !getLeashed() && !(this instanceof legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob);
        Mob m = mcc$mob();
        return m != null && m.canBeLeashed();
    }

    public boolean getLeashed() {
        Mob m = mcc$mob();
        return m != null && m.isLeashed();
    }

    public Entity getLeashedToEntity() {
        Mob m = mcc$mob();
        return m == null || m.getLeashHolder() == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(m.getLeashHolder());
    }

    public final void mcc$updateLeashedState() {
        updateLeashedState();
    }

    /**
     * Drops the lead when its holder is gone (the modern mob pulls itself towards the holder and snaps the lead past 10 blocks
     * in its own tick).
     */
    protected void updateLeashedState() {
        Mob m = mcc$mob();
        if (m == null || !m.isLeashed()) return;
        var holder = m.getLeashHolder();
        if (holder == null || !holder.isAlive()) clearLeashed(true, true);
    }

    /** The armor piece for a slot (4 helmet, 3 chestplate, 2 leggings, 1 boots) of a tier (0 leather, 1 gold, 2 chain, 3 iron, 4 diamond). */
    public static Item getArmorItemForSlot(int slot, int tier) {
        if (tier < 0 || tier > 4) return null;
        return switch (slot) {
            case 4 -> new Item[] {Items.leather_helmet, Items.golden_helmet, Items.chainmail_helmet, Items.iron_helmet, Items.diamond_helmet}[tier];
            case 3 -> new Item[] {Items.leather_chestplate, Items.golden_chestplate, Items.chainmail_chestplate, Items.iron_chestplate,
                    Items.diamond_chestplate}[tier];
            case 2 -> new Item[] {Items.leather_leggings, Items.golden_leggings, Items.chainmail_leggings, Items.iron_leggings,
                    Items.diamond_leggings}[tier];
            case 1 -> new Item[] {Items.leather_boots, Items.golden_boots, Items.chainmail_boots, Items.iron_boots, Items.diamond_boots}[tier];
            default -> null;
        };
    }

    public void setLeashedToEntity(Entity holder, boolean sendPacket) {
        Mob m = mcc$mob();
        if (m != null && holder != null && holder.mcc$entity != null) m.setLeashedTo(holder.mcc$entity, sendPacket);
    }

    // ------------------------------------------------------------------ bridges for the host

    private boolean mcc$inAiStep;
    /** The AI step has not reached the game's own updateAITasks yet, which runs the helpers. */
    private boolean mcc$ownAi;
    /** The helpers a mod ran itself in this AI step: 1 move, 2 look, 4 jump; 8, 16, 32: the same from its own helper class. */
    private int mcc$ranHelpers;

    public final boolean mcc$inAiStep() {
        return mcc$inAiStep;
    }

    /** A mod runs one of the game's helpers (or the game's part of its own helper class): 1 move, 2 look, 4 jump. */
    public final void mcc$ranHelper(int which, boolean ownClass) {
        if (mcc$inAiStep) mcc$ranHelpers |= ownClass ? which << 3 : which;
    }

    /** Whether the host leaves out a helper after the AI step: the mod's own AI ran it instead of the game's. */
    public final boolean mcc$helperDone(int which) {
        boolean done = (mcc$ranHelpers & (which | which << 3)) != 0;
        mcc$ranHelpers &= ~(which | which << 3);
        return done;
    }

    @Override
    public final void mcc$serverAiStep() {
        mcc$inAiStep = true;
        mcc$ownAi = true;
        mcc$ranHelpers = 0;
        try {
            if (isAIEnabled()) updateAITasks();
            else updateEntityActionState();
        } finally {
            mcc$inAiStep = false;
            if (!mcc$ownAi) mcc$ranHelpers &= ~7; // the game's AI ran them too
        }
        mcc$applyJump();
    }

    public final int mcc$experience() {
        return getExperiencePoints(mcc$get$attackingPlayer(this)); // onDeathUpdate hands over the player who hurt it last
    }

    public final String mcc$livingSound() {
        return getLivingSound();
    }

    public final boolean mcc$canDespawn() {
        return canDespawn();
    }

    static EquipmentSlot mcc$equipmentSlot(int legacy) {
        return mcc$slot(legacy);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.ItemStack func_130225_q(int armorSlot) {
        return getEquipmentInSlot(armorSlot + 1);
    }
    // The home area of 1.4 to 1.6, where EntityLiving declared it (1.7.10 moved it to EntityCreature); EntityCreature maps it onto the modern restriction.
    private int mcc$homeX, mcc$homeY, mcc$homeZ;
    private float mcc$homeRadius = -1.0F;

    public void setHomeArea(int x, int y, int z, int distance) {
        mcc$homeX = x;
        mcc$homeY = y;
        mcc$homeZ = z;
        mcc$homeRadius = distance;
    }

    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getHomePosition() {
        return new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(mcc$homeX, mcc$homeY, mcc$homeZ);
    }

    public float getMaximumHomeDistance() {
        return mcc$homeRadius;
    }

    public boolean hasHome() {
        return mcc$homeRadius != -1.0F;
    }

    public void detachHome() {
        mcc$homeRadius = -1.0F;
    }

    public boolean isWithinHomeDistance(int x, int y, int z) {
        if (mcc$homeRadius == -1.0F) return true;
        double dx = x - mcc$homeX, dy = y - mcc$homeY, dz = z - mcc$homeZ;
        return dx * dx + dy * dy + dz * dz < mcc$homeRadius * mcc$homeRadius;
    }

    public boolean isWithinHomeDistanceCurrentPosition() {
        return isWithinHomeDistance((int) Math.floor(mcc$get$posX(this)), (int) Math.floor(mcc$get$posY(this)), (int) Math.floor(mcc$get$posZ(this)));
    }

    /** Phantom: whether the mob never despawns. */
    @Deprecated
    public boolean persistenceRequired;

    private boolean mcc$local_persistenceRequired;

    public static boolean mcc$get$persistenceRequired(EntityLiving e) {
        var m = e.mcc$mob();
        return m != null ? m.persistenceRequired : e.mcc$local_persistenceRequired;
    }

    public static void mcc$set$persistenceRequired(EntityLiving e, boolean v) {
        var m = e.mcc$mob();
        if (m != null) m.persistenceRequired = v;
        else e.mcc$local_persistenceRequired = v;
    }
}
