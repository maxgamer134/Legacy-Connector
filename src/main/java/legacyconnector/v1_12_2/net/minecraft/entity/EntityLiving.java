package legacyconnector.v1_12_2.net.minecraft.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityJumpHelper;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityLookHelper;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntitySenses;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * 1.12.2 EntityLiving: the AI task lists, helpers, navigation, drops and the mob state the host keeps (target, name tag, persistence,
 * equipment drop chances, leash). A host ticks the legacy task lists and updateAITasks as its server AI step; the vanilla move, look
 * and jump controls stand behind the legacy helpers unless a mod replaces them.
 */
public abstract class EntityLiving extends EntityLivingBase {
    /** No AI (1) and left-handed (2). */
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Byte> AI_FLAGS = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(11,
            legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, EntityLiving.class, (byte) 0,
            e -> (byte) ((e.isAIDisabled() ? 1 : 0) | (e.isLeftHanded() ? 2 : 0)),
            (e, flags) -> {
                e.setNoAI((flags & 1) != 0);
                e.setLeftHanded((flags & 2) != 0);
            });

    /** Where a creature type spawns (1.12's {@code EntityLiving.SpawnPlacementType}). */
    public enum SpawnPlacementType {
        ON_GROUND(null), IN_AIR(null), IN_WATER(null);

        private final java.util.function.BiPredicate<legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos> spawnPredicate;

        /** A placement type with its own rule (Forge's {@code EnumHelper.addSpawnPlacementType}); null is the vanilla rule of the constant. */
        SpawnPlacementType(java.util.function.BiPredicate<legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos> spawnPredicate) {
            this.spawnPredicate = spawnPredicate;
        }

        /** Whether a creature placed this way may spawn at the position (the mod's rule, or the vanilla one of the constant). */
        public boolean canSpawnAt(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            if (spawnPredicate != null) return spawnPredicate.test(world, pos);
            return org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.placementAllows(this, world, pos);
        }

        public boolean mcc$hasCustomRule() {
            return spawnPredicate != null;
        }
    }

    /** Phantom: see {@link #mcc$get$livingSoundTime}. */
    @Deprecated
    public int livingSoundTime;
    protected int experienceValue;
    protected EntityLookHelper lookHelper;
    protected EntityMoveHelper moveHelper;
    protected EntityJumpHelper jumpHelper;
    private EntityBodyHelper bodyHelper;
    protected PathNavigate navigator;
    public final EntityAITasks tasks;
    public final EntityAITasks targetTasks;
    protected EntitySenses senses;
    /** Phantom: the worn armor, feet first (redirected to {@link #mcc$get$inventoryArmor}); a snapshot, change armor through setItemStackToSlot. */
    @Deprecated
    protected legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> inventoryArmor;
    protected float[] inventoryHandsDropChances = new float[2];
    protected float[] inventoryArmorDropChances = new float[4];
    protected ResourceLocation deathLootTable;
    protected long deathLootTableSeed;
    private boolean mcc$noAI;

    public EntityLiving(World world) {
        super(world);
        this.tasks = new EntityAITasks(null);
        this.targetTasks = new EntityAITasks(null);
        this.lookHelper = new EntityLookHelper(this);
        this.moveHelper = new EntityMoveHelper(this);
        this.jumpHelper = new EntityJumpHelper(this);
        mcc$bodyHelper();
        this.senses = new EntitySenses(this);
        java.util.Arrays.fill(inventoryHandsDropChances, 0.085F);
        java.util.Arrays.fill(inventoryArmorDropChances, 0.085F);
        try {
            this.navigator = createNavigator(world);
        } catch (RuntimeException | LinkageError e) {
            this.navigator = new legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround(this, world);
        }
        if (mcc$entity != null && !mcc$hosted()) {
            // a view of a vanilla mob (made through its World constructor): legacy tasks a mod adds run as modern goals
            tasks.mcc$bindGoals(this, false);
            targetTasks.mcc$bindGoals(this, true);
        } else if (world != null && !world.isRemote) {
            try {
                initEntityAI();
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("initEntityAI of {} failed: {}", getClass().getName(), e.toString());
            }
        }
    }

    protected EntityLiving(LivingEntity modern) {
        super(modern);
        this.tasks = new EntityAITasks(null);
        this.targetTasks = new EntityAITasks(null);
        this.lookHelper = new EntityLookHelper(this);
        this.moveHelper = new EntityMoveHelper(this);
        this.jumpHelper = new EntityJumpHelper(this);
        this.senses = new EntitySenses(this);
        this.navigator = new legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround(this, null);
        java.util.Arrays.fill(inventoryHandsDropChances, 0.085F);
        java.util.Arrays.fill(inventoryArmorDropChances, 0.085F);
        // views of vanilla mobs: legacy tasks a mod adds run as modern goals
        tasks.mcc$bindGoals(this, false);
        targetTasks.mcc$bindGoals(this, true);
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

    protected void initEntityAI() {
    }

    /** What turns the mob's body after its head; mods return their own (a body that never turns, a slow one). */
    protected EntityBodyHelper createBodyHelper() {
        return new EntityBodyHelper(this);
    }

    private EntityBodyHelper mcc$bodyHelper() {
        if (bodyHelper == null) {
            try {
                bodyHelper = createBodyHelper();
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("createBodyHelper of {} failed: {}", getClass().getName(), e.toString());
            }
            if (bodyHelper == null) bodyHelper = new EntityBodyHelper(this);
        }
        return bodyHelper;
    }

    /** A mob's body follows its helper; the easing of {@link EntityLivingBase#updateDistance} is for the others. */
    @Override
    protected float updateDistance(float yaw, float distance) {
        mcc$bodyHelper().updateRenderAngles();
        return distance;
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> mcc$get$inventoryArmor(EntityLiving e) {
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> list = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.withSize(4, ItemStack.EMPTY);
        EntityEquipmentSlot[] slots = {EntityEquipmentSlot.FEET, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.HEAD};
        for (int i = 0; i < 4; i++) list.set(i, e.getItemStackFromSlot(slots[i]));
        return list;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        // 16 for every mob whose class does not say otherwise; a mob of the game's has its own number already
        if (mcc$entity == null || mcc$hosted()) getAttributeMap().registerAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(16.0D);
        else getAttributeMap().mcc$register(SharedMonsterAttributes.FOLLOW_RANGE);
    }

    protected PathNavigate createNavigator(World world) {
        return new legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround(this, world);
    }

    public float getPathPriority(PathNodeType type) {
        Mob m = mcc$mob();
        return m == null || type == null ? 0.0F : m.getPathfindingMalus(type.mcc$modern());
    }

    public void setPathPriority(PathNodeType type, float priority) {
        Mob m = mcc$mob();
        if (m != null && type != null) m.setPathfindingMalus(type.mcc$modern(), priority);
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
        return mcc$base$getAttackTarget();
    }

    /** The value of {@link #getAttackTarget()}, for the phantom field accessor (mods override the getter to read the field). */
    private EntityLivingBase mcc$base$getAttackTarget() {
        Mob m = mcc$mob();
        return m == null ? null : EntityBridge1122.wrap(m.getTarget()) instanceof EntityLivingBase t ? t : null;
    }


    public void setAttackTarget(EntityLivingBase target) {
        Mob m = mcc$mob();
        if (m == null) return;
        LivingEntity t = target == null ? null : target.mcc$living();
        if (m instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 h && h.mcc$legacy() == this) h.mcc$superSetTarget(t);
        else m.setTarget(t);
    }

    public boolean canAttackClass(Class<? extends EntityLivingBase> cls) {
        String n = cls.getSimpleName();
        return !n.equals("EntityGhast");
    }

    public void eatGrassBonus() {
    }

    public int getTalkInterval() {
        return 80;
    }

    public void playLivingSound() {
        var sound = getAmbientSound();
        if (sound != null) playSound(sound, getSoundVolume(), getSoundPitch());
    }

    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getAmbientSound() {
        return null;
    }

    public final legacyconnector.v1_12_2.net.minecraft.util.SoundEvent mcc$ambientSound() {
        return getAmbientSound();
    }

    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        if (experienceValue <= 0) return experienceValue;
        int xp = experienceValue;
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            float chance = slot.getSlotType() == EntityEquipmentSlot.Type.HAND ? inventoryHandsDropChances[slot.getIndex()] : inventoryArmorDropChances[slot.getIndex()];
            if (!getItemStackFromSlot(slot).isEmpty() && chance <= 1.0F) xp += 1 + rand.nextInt(3);
        }
        return xp;
    }

    public void spawnExplosionParticle() {
        Mob m = mcc$mob();
        if (m != null) {
            m.spawnAnim();
            return;
        }
        // in a world of a mod, which has to see it
        var world = mcc$get$world(this);
        if (world == null) return;
        if (!world.isRemote) {
            world.setEntityState(this, (byte) 20);
            return;
        }
        float width = mcc$get$width(this);
        for (int i = 0; i < 20; ++i) {
            double x = rand.nextGaussian() * 0.02D, y = rand.nextGaussian() * 0.02D, z = rand.nextGaussian() * 0.02D;
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.EXPLOSION_NORMAL, mcc$get$posX(this) + rand.nextFloat() * width * 2.0F - width - x * 10.0D,
                    mcc$get$posY(this) + rand.nextFloat() * mcc$get$height(this) - y * 10.0D, mcc$get$posZ(this) + rand.nextFloat() * width * 2.0F - width - z * 10.0D, x, y, z);
        }
    }

    protected Item getDropItem() {
        return null;
    }

    @Override
    protected void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {
        Item item = getDropItem();
        if (item == null) return;
        int n = rand.nextInt(3);
        if (lootingModifier > 0) n += rand.nextInt(lootingModifier + 1);
        for (int i = 0; i < n; i++) dropItem(item, 1);
    }

    /** The mod's loot table for the death drops (null: dropFewItems). */
    protected ResourceLocation getLootTable() {
        return null;
    }

    public final ResourceLocation mcc$lootTable() {
        ResourceLocation table = deathLootTable != null ? deathLootTable : getLootTable();
        return table;
    }

    /** 1.12: the loot table when the mod names one, else dropFewItems; then the equipment. A mod's own that does not call this replaces it all. */
    @Override
    protected void dropLoot(boolean wasRecentlyHit, int lootingModifier, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        if (mcc$lootTable() == null) {
            super.dropLoot(wasRecentlyHit, lootingModifier, source);
            return;
        }
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 h) h.mcc$superDropTable(source, wasRecentlyHit);
        dropEquipment(wasRecentlyHit, lootingModifier);
    }

    public void setMoveForward(float amount) {
        mcc$set$moveForward(this, amount);
    }

    public void setMoveVertical(float amount) {
        mcc$set$moveVertical(this, amount);
    }

    public void setMoveStrafing(float amount) {
        mcc$set$moveStrafing(this, amount);
    }

    protected boolean canDespawn() {
        return true;
    }

    public final boolean mcc$canDespawn() {
        return canDespawn();
    }

    protected void despawnEntity() {
        Mob m = mcc$mob();
        if (m == null || m.level().isClientSide()) return;
        if (m instanceof org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122 host) host.mcc$vanillaDespawn();
        else m.checkDespawn();
    }

    /** The host's despawn check of every tick: a mod's own {@code despawnEntity} decides. */
    public final void mcc$despawnEntity() {
        despawnEntity();
    }

    private boolean mcc$inAiStep;

    /** Whether the mob's tasks run right now. */
    public final boolean mcc$inAiStep() {
        return mcc$inAiStep;
    }

    /** The AI step: the legacy target tasks and tasks, then updateAITasks (the host's server AI step). */
    public final void mcc$serverAiStep() {
        if (isAIDisabled()) return;
        mcc$inAiStep = true;
        try {
            senses.clearSensingCache();
            targetTasks.onUpdateTasks();
            tasks.onUpdateTasks();
            if (navigator != null && navigator.getClass() != legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround.class) navigator.mcc$tickCustom();
            updateAITasks();
        } finally {
            mcc$inAiStep = false;
            org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.flushAll();
        }
    }

    protected void updateAITasks() {
    }

    /** The mob's AI step; the modern Mob.serverAiStep runs the goal selectors, navigation, the legacy task lists ({@link #mcc$serverAiStep}) and the controls. */
    @Override
    protected void updateEntityActionState() {
        super.updateEntityActionState();
    }

    public int getVerticalFaceSpeed() {
        return 40;
    }

    public int getHorizontalFaceSpeed() {
        return 10;
    }

    public void faceEntity(Entity target, float maxYawIncrease, float maxPitchIncrease) {
        double dx = target.mcc$x() - mcc$x();
        double dz = target.mcc$z() - mcc$z();
        double dy;
        if (target instanceof EntityLivingBase l) {
            dy = l.mcc$y() + l.getEyeHeight() - (mcc$y() + getEyeHeight());
        } else {
            var box = target.getEntityBoundingBox();
            dy = (box.minY + box.maxY) / 2.0D - (mcc$y() + getEyeHeight());
        }
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * (180D / Math.PI)) - 90.0F;
        float pitch = (float) -(Math.atan2(dy, dist) * (180D / Math.PI));
        mcc$set$rotationPitch(this, updateRotation(mcc$get$rotationPitch(this), pitch, maxPitchIncrease));
        mcc$set$rotationYaw(this, updateRotation(mcc$get$rotationYaw(this), yaw, maxYawIncrease));
    }

    private float updateRotation(float angle, float target, float maxIncrease) {
        float f = net.minecraft.util.Mth.wrapDegrees(target - angle);
        if (f > maxIncrease) f = maxIncrease;
        if (f < -maxIncrease) f = -maxIncrease;
        return angle + f;
    }

    /** The difficulty where the entity is placed: of the region being generated, or of its level. */
    protected final boolean mcc$peaceful() {
        if (mcc$entity == null) return false;
        var region = mcc$region();
        var level = region != null ? region : mcc$entity.level();
        return level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL;
    }

    /** Whether the mob may spawn where it stands (no collisions; mods add light and block checks). */
    public boolean getCanSpawnHere() {
        Mob m = mcc$mob();
        if (m == null) return true;
        var region = mcc$region();
        if (region != null) {
            var pos = m.blockPosition().below();
            var ground = region.getBlockState(pos);
            return mcc$bears(ground, m) && !org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.refusesSpawn(ground, m);
        }
        var level = m.level();
        var below = m.blockPosition().below();
        var ground = level.getBlockState(below);
        return mcc$bears(ground, m) && !org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.refusesSpawn(ground, m);
    }

    /**
     * 1.12.2's {@code Block.canEntitySpawn} of the game's blocks: yes for every block, air, glass and water too, but magma, which only bears what fire
     * does not hurt. (Whether a natural spawn may take the place is the spawner's question, not the mob's.)
     */
    private static boolean mcc$bears(net.minecraft.world.level.block.state.BlockState ground, Mob m) {
        return !ground.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || m.fireImmune();
    }

    /** Whether the spawn spot is free of blocks, liquids and other entities. */
    public boolean isNotColliding() {
        Mob m = mcc$mob();
        if (m == null) return true;
        var region = mcc$region();
        if (region != null) return !region.containsAnyLiquid(m.getBoundingBox()) && region.noCollision(m) && region.isUnobstructed(m);
        var level = m.level();
        return !level.containsAnyLiquid(m.getBoundingBox()) && level.noCollision(m) && level.isUnobstructed(m);
    }

    public float getRenderSizeModifier() {
        return 1.0F;
    }

    /** How deep a drop its paths take: after a target, as deep as a third of its health bears, less on an easier difficulty. */
    @Override
    public int getMaxFallHeight() {
        if (getAttackTarget() == null) return 3;
        int difficulty = mcc$entity == null ? 2 : mcc$entity.level().getDifficulty().getId();
        return Math.max((int) (getHealth() - getMaxHealth() * 0.33F) - (3 - difficulty) * 4, 0) + 3;
    }

    public int getMaxSpawnedInChunk() {
        return 4;
    }

    public boolean isMaxGroupSize(int size) {
        return false;
    }

    public boolean canBeSteered() {
        return false;
    }

    @Override
    public boolean canPassengerSteer() {
        return (mcc$host() == null || canBeSteered()) && super.canPassengerSteer();
    }

    /** 1.12's own keys, for a mod's own tag (see {@link EntityLivingBase#writeEntityToNBT}). */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$ownTag(tag)) return;
        super.writeEntityToNBT(tag);
        Mob m = mcc$mob();
        tag.setBoolean("CanPickUpLoot", canPickUpLoot());
        tag.setBoolean("PersistenceRequired", m != null && m.persistenceRequired);
        tag.setTag("ArmorItems", mcc$items(mcc$get$inventoryArmor(this)));
        tag.setTag("HandItems", mcc$items(java.util.List.of(getItemStackFromSlot(EntityEquipmentSlot.MAINHAND), getItemStackFromSlot(EntityEquipmentSlot.OFFHAND))));
        // a mod's mob keeps its chances in the arrays (mods write them), a vanilla mob in the modern ones
        boolean own = m == null || mcc$hosted();
        tag.setTag("ArmorDropChances", mcc$chances(own ? inventoryArmorDropChances : m.armorDropChances));
        tag.setTag("HandDropChances", mcc$chances(own ? inventoryHandsDropChances : m.handDropChances));
        tag.setBoolean("Leashed", m != null && org.kylebeep.legacyconnector.core.SavedLiving.leashed(m));
        Entity holder = getLeashHolder();
        if (holder != null) {
            var leash = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            if (holder instanceof EntityLivingBase) {
                leash.setUniqueId("UUID", holder.getUniqueID());
            } else if (holder instanceof EntityHanging hanging) {
                var knot = hanging.getHangingPosition();
                leash.setInteger("X", knot.getX());
                leash.setInteger("Y", knot.getY());
                leash.setInteger("Z", knot.getZ());
            }
            tag.setTag("Leash", leash);
        }
        tag.setBoolean("LeftHanded", isLeftHanded());
        String table = deathLootTable != null ? deathLootTable.toString() : !own && m.lootTable != null ? m.lootTable.location().toString() : null;
        if (table != null) {
            tag.setString("DeathLootTable", table);
            long seed = deathLootTable != null ? deathLootTableSeed : m.lootTableSeed;
            if (seed != 0L) tag.setLong("DeathLootTableSeed", seed);
        }
        if (isAIDisabled()) tag.setBoolean("NoAI", isAIDisabled());
    }

    private static legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList mcc$items(java.util.List<ItemStack> stacks) {
        var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (ItemStack stack : stacks) {
            var item = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            if (!stack.isEmpty()) stack.writeToNBT(item);
            list.appendTag(item);
        }
        return list;
    }

    private static legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList mcc$chances(float[] chances) {
        var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (float chance : chances) list.appendTag(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagFloat(chance));
        return list;
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$ownTag(tag)) {
            // the host has read it, except what only 1.12.2 wrote so
            mcc$olderSlots(tag, "ArmorItems", MCC$ARMOR);
            mcc$olderSlots(tag, "HandItems", MCC$HANDS);
            if (mcc$mob() != null && !tag.mcc$modern().contains("leash") && tag.getBoolean("Leashed")) mcc$readLeash(tag);
            return;
        }
        super.readEntityFromNBT(tag);
        Mob m = mcc$mob();
        if (tag.hasKey("CanPickUpLoot", 1)) setCanPickUpLoot(tag.getBoolean("CanPickUpLoot"));
        if (m != null) m.persistenceRequired = tag.getBoolean("PersistenceRequired");
        mcc$readSlots(tag, "ArmorItems", "ArmorDropChances", MCC$ARMOR);
        mcc$readSlots(tag, "HandItems", "HandDropChances", MCC$HANDS);
        if (m != null && tag.mcc$modern().contains("leash")) {
            m.setLeashData(m.readLeashData(tag.mcc$modern()));
        } else if (m != null && !tag.getBoolean("Leashed")) {
            m.setLeashData(null);
        } else if (m != null) {
            mcc$readLeash(tag);
        }
        setLeftHanded(tag.getBoolean("LeftHanded"));
        if (tag.hasKey("DeathLootTable", 8)) {
            deathLootTable = new ResourceLocation(tag.getString("DeathLootTable"));
            deathLootTableSeed = tag.getLong("DeathLootTableSeed");
        }
        setNoAI(tag.getBoolean("NoAI"));
    }

    private static final EntityEquipmentSlot[] MCC$ARMOR = {EntityEquipmentSlot.FEET, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.HEAD};
    private static final EntityEquipmentSlot[] MCC$HANDS = {EntityEquipmentSlot.MAINHAND, EntityEquipmentSlot.OFFHAND};

    private void mcc$readLeash(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (!tag.hasKey("Leash", 10)) return;
        var leash = tag.getCompoundTag("Leash");
        var knot = leash.hasKey("X", 99) && leash.hasKey("Y", 99) && leash.hasKey("Z", 99)
                ? new net.minecraft.core.BlockPos(leash.getInteger("X"), leash.getInteger("Y"), leash.getInteger("Z")) : null;
        org.kylebeep.legacyconnector.core.SavedLiving.leash(mcc$mob(), leash.hasUniqueId("UUID") ? leash.getUniqueId("UUID") : null, knot);
    }

    private void mcc$readSlots(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag, String items, String chances, EntityEquipmentSlot... slots) {
        if (tag.hasKey(items, 9)) {
            var list = tag.getTagList(items, 10);
            for (int i = 0; i < slots.length; i++) mcc$putLoaded(slots[i], list.getCompoundTagAt(i));
        }
        if (tag.hasKey(chances, 9)) {
            var list = tag.getTagList(chances, 5);
            for (int i = 0; i < Math.min(slots.length, list.tagCount()); i++) mcc$putChance(slots[i], list.getFloatAt(i));
        }
    }

    public void enablePersistence() {
        Mob m = mcc$mob();
        if (m != null) m.setPersistenceRequired();
    }

    public void setDropChance(EntityEquipmentSlot slot, float chance) {
        mcc$putChance(slot, chance);
    }

    /** For the host: the game's chances as these arrays have them now. */
    public final void mcc$showDropChances(Mob host) {
        System.arraycopy(inventoryHandsDropChances, 0, host.handDropChances, 0, Math.min(2, inventoryHandsDropChances.length));
        System.arraycopy(inventoryArmorDropChances, 0, host.armorDropChances, 0, Math.min(4, inventoryArmorDropChances.length));
    }

    /** For the host: the game set or read a chance. */
    public final void mcc$takeDropChance(net.minecraft.world.entity.EquipmentSlot slot, float chance) {
        float[] chances = slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.HAND ? inventoryHandsDropChances : inventoryArmorDropChances;
        if (slot.getIndex() < chances.length) chances[slot.getIndex()] = chance;
    }

    private void mcc$putChance(EntityEquipmentSlot slot, float chance) {
        if (slot.getSlotType() == EntityEquipmentSlot.Type.HAND) inventoryHandsDropChances[slot.getIndex()] = chance;
        else inventoryArmorDropChances[slot.getIndex()] = chance;
        Mob m = mcc$mob();
        if (m != null) m.setDropChance(mcc$slot(slot), chance);
    }

    public boolean canPickUpLoot() {
        Mob m = mcc$mob();
        return m != null && m.canPickUpLoot();
    }

    public void setCanPickUpLoot(boolean canPickup) {
        Mob m = mcc$mob();
        if (m != null) m.setCanPickUpLoot(canPickup);
    }

    public boolean isNoDespawnRequired() {
        return mcc$base$isNoDespawnRequired();
    }

    /** The value of {@link #isNoDespawnRequired()}, for the phantom field accessor (mods override the getter to read the field). */
    private boolean mcc$base$isNoDespawnRequired() {
        Mob m = mcc$mob();
        return m != null && m.isPersistenceRequired();
    }


    /** Whether the stack belongs into the slot; both hands take what one of them takes. */
    public static boolean isItemStackInSlot(EntityEquipmentSlot slot, ItemStack stack) {
        EntityEquipmentSlot own = getSlotForItemStack(stack);
        return own == slot || own == EntityEquipmentSlot.MAINHAND && slot == EntityEquipmentSlot.OFFHAND
                || own == EntityEquipmentSlot.OFFHAND && slot == EntityEquipmentSlot.MAINHAND;
    }

    public static EntityEquipmentSlot getSlotForItemStack(ItemStack stack) {
        if (stack == null) return EntityEquipmentSlot.MAINHAND;
        EntityEquipmentSlot own = stack.getItem() == null ? null : stack.getItem().getEquipmentSlot(stack);
        if (own != null) return own;
        if (stack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor armor) return armor.armorType;
        if (stack.getItem() != null && stack.getItem().isShield(stack, null)) return EntityEquipmentSlot.OFFHAND;
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        if (modern.isEmpty()) return EntityEquipmentSlot.MAINHAND;
        if (modern.getItem() instanceof net.minecraft.world.item.ShieldItem) return EntityEquipmentSlot.OFFHAND;
        var equipable = net.minecraft.world.item.Equipable.get(modern);
        return equipable == null ? EntityEquipmentSlot.MAINHAND : mcc$slot(equipable.getEquipmentSlot());
    }

    public boolean canEquipItem(ItemStack stack) {
        return true;
    }

    /** Declared here as in 1.12 (mods' mixins on EntityLiving shadow it); the slots are the modern mob's. */
    @Override
    public void setItemStackToSlot(EntityEquipmentSlot slot, ItemStack stack) {
        super.setItemStackToSlot(slot, stack);
    }

    /**
     * A picked-up item lying on the ground replaces the held or worn item when it is better (1.12 protected hook of the pick-up loop):
     * by 1.12.2's rules a sword beats anything else in the hand and a weaker sword, a named or enchanted bow a plain one, armor weaker armor; no other
     * item takes the place of a held one. The replaced item drops by its chance, the new one always does, and the mob stays in the world.
     */
    protected void updateEquipmentIfNeeded(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem itemEntity) {
        Mob m = mcc$mob();
        if (m == null || itemEntity == null || !(itemEntity.mcc$entity instanceof net.minecraft.world.entity.item.ItemEntity ie)) return;
        var stack = ie.getItem();
        if (stack.isEmpty() || !canEquipItem(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack))) return;
        ItemStack found = itemEntity.getItem();
        EntityEquipmentSlot slot = getSlotForItemStack(found);
        ItemStack worn = getItemStackFromSlot(slot);
        if (!worn.isEmpty() && !mcc$beats(slot, found, worn)) return;
        boolean hand = slot.getSlotType() == EntityEquipmentSlot.Type.HAND;
        boolean own = m instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 h && h.mcc$legacy() == this;
        float[] chances = hand ? own ? inventoryHandsDropChances : m.handDropChances : own ? inventoryArmorDropChances : m.armorDropChances;
        if (!worn.isEmpty() && rand.nextFloat() - 0.1F < chances[slot.getIndex()]) entityDropItem(worn, 0.0F);
        int count = found.getCount();
        setItemStackToSlot(slot, found.copy());
        chances[slot.getIndex()] = 2.0F;
        if (!org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122.pickupKeepsDespawn(stack)) mcc$set$persistenceRequired(this, true);
        m.onItemPickup(ie);
        onItemPickup(itemEntity, count);
        itemEntity.mcc$taken();
    }

    /** Whether the item on the ground takes the place of the one in the slot. */
    private static boolean mcc$beats(EntityEquipmentSlot slot, ItemStack found, ItemStack worn) {
        boolean newer = found.getMetadata() > worn.getMetadata() || found.hasTagCompound() && !worn.hasTagCompound();
        if (slot.getSlotType() == EntityEquipmentSlot.Type.HAND) {
            if (found.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSword a) {
                if (!(worn.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemSword b)) return true;
                return a.getAttackDamage() == b.getAttackDamage() ? newer : a.getAttackDamage() > b.getAttackDamage();
            }
            return found.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBow && worn.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBow
                    && found.hasTagCompound() && !worn.hasTagCompound();
        }
        if (!(found.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor a)) return false;
        if (!(worn.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor b)) return true;
        if (legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.hasBindingCurse(worn)) return false;
        return a.damageReduceAmount == b.damageReduceAmount ? newer : a.damageReduceAmount > b.damageReduceAmount;
    }

    /** Right-clicking the mob (after the leash and name tag handling); true when it used the click. */
    protected boolean processInteract(EntityPlayer player, EnumHand hand) {
        Mob m = mcc$mob();
        if (m instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 h && h.mcc$legacy() == this && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p) {
            return h.mcc$superMobInteract(p, mcc$hand(hand)).consumesAction();
        }
        // a creature of the game: the mod calls it itself (feeding a wolf bones from a machine), so the game's own answer; not while the game's click is asked about
        if (m instanceof org.kylebeep.legacyconnector.mixin.MobInteractInvoker1122 own && !mcc$hosted() && player != null
                && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p && !org.kylebeep.legacyconnector.v1_12_2.entity.MixedViews1122.forwarding()) {
            return own.legacyconnector$mobInteract(p, mcc$hand(hand)).consumesAction();
        }
        return false;
    }

    public final boolean mcc$processInteract(EntityPlayer player, EnumHand hand) {
        return processInteract(player, hand);
    }

    @Override
    public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
        return processInteract(player, hand);
    }

    public final void mcc$updateLeashedState() {
        updateLeashedState();
    }

    /**
     * The rest of 1.12.2's {@code onUpdate}: every fifth tick a mob may walk and jump again unless another mob rides and steers it, and look about unless
     * it sits in a boat besides. Without it a creature whose lead had snapped ({@code EntityCreature.updateLeashedState}) never walked again.
     */
    public final void mcc$updateControlFlags() {
        if (mcc$get$ticksExisted(this) % 5 != 0) return;
        boolean free = !(getControllingPassenger() instanceof EntityLiving);
        boolean ashore = !(getRidingEntity() instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat);
        tasks.setControlFlag(1, free);
        tasks.setControlFlag(4, free && ashore);
        tasks.setControlFlag(2, free);
    }

    /** The host's call of the protected {@link #updateEquipmentIfNeeded}. */
    public void mcc$pickUp(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem item) {
        if (Entity.mcc$get$isDead(item)) return; // onLivingUpdate passed over dead items; a mod's own one is still in the world until the tick ends
        updateEquipmentIfNeeded(item);
    }

    /** The lead's holder: what a lead does to a creature is in {@code EntityCreature}. */
    protected void updateLeashedState() {
        Mob m = mcc$mob();
        if (!mcc$hosted() || m == null || !m.isLeashed()) return;
        var holder = m.getLeashHolder();
        if (!isEntityAlive() || holder == null || !holder.isAlive()) clearLeashed(true, true);
    }

    public void clearLeashed(boolean sendPacket, boolean dropLead) {
        Mob m = mcc$mob();
        if (m != null) m.dropLeash(sendPacket, dropLead);
    }

    public boolean canBeLeashedTo(EntityPlayer player) {
        Mob m = mcc$mob();
        return m != null && m.canBeLeashed();
    }

    public boolean getLeashed() {
        Mob m = mcc$mob();
        return m != null && m.isLeashed();
    }

    public Entity getLeashHolder() {
        Mob m = mcc$mob();
        return m == null ? null : EntityBridge1122.wrap(m.getLeashHolder());
    }

    public void setLeashHolder(Entity holder, boolean sendAttachNotification) {
        Mob m = mcc$mob();
        if (m != null && holder != null && holder.mcc$entity != null) m.setLeashedTo(holder.mcc$entity, sendAttachNotification);
    }

    public void setNoAI(boolean disable) {
        mcc$noAI = disable;
        Mob m = mcc$mob();
        if (m != null) m.setNoAi(disable);
    }

    public boolean isAIDisabled() {
        Mob m = mcc$mob();
        return m != null ? m.isNoAi() : mcc$noAI;
    }

    public void setLeftHanded(boolean leftHanded) {
        Mob m = mcc$mob();
        if (m != null) m.setLeftHanded(leftHanded);
    }

    public boolean isLeftHanded() {
        Mob m = mcc$mob();
        return m != null && m.isLeftHanded();
    }

    @Override
    public boolean isServerWorld() {
        return super.isServerWorld() && !isAIDisabled();
    }

    public static Item getArmorByChance(EntityEquipmentSlot slot, int chance) {
        String material = switch (chance) {
            case 0 -> "LEATHER";
            case 1 -> "GOLDEN";
            case 2 -> "CHAINMAIL";
            case 3 -> "IRON";
            case 4 -> "DIAMOND";
            default -> null;
        };
        if (material == null) return null;
        String piece = switch (slot) {
            case HEAD -> "_HELMET";
            case CHEST -> "_CHESTPLATE";
            case LEGS -> "_LEGGINGS";
            case FEET -> "_BOOTS";
            default -> null;
        };
        if (piece == null) return null;
        try {
            return (Item) legacyconnector.v1_12_2.net.minecraft.init.Items.class.getField(material + piece).get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ spawning and equipment (area E, 1.12.2)

    /** Client interpolation targets (kept for legacy renderers and movement code; the modern entity interpolates itself). */
    /** The interpolation targets of a mob (the position, the yaw, the pitch) and the ticks left; the fields' accessors in {@link EntityLivingBase} answer them. */
    public final double[] mcc$interpolationTarget = new double[5];
    public int mcc$interpolationSteps;

    /** 1.12's EntityLivingBase: the server's position and rotation become the interpolation targets, reached over {@code increments} ticks. */
    @Override
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
        mcc$interpolateTo(x, y, z, yaw, pitch, increments);
        super.setPositionAndRotationDirect(x, y, z, yaw, pitch, increments, teleport);
    }

    /** Sets the interpolation targets mods read in their own movement code (the modern entity interpolates itself). */
    public final void mcc$interpolateTo(double x, double y, double z, float yaw, float pitch, int increments) {
        mcc$interpolationTarget[0] = x;
        mcc$interpolationTarget[1] = y;
        mcc$interpolationTarget[2] = z;
        mcc$interpolationTarget[3] = yaw;
        mcc$interpolationTarget[4] = pitch;
        mcc$interpolationSteps = increments;
    }
    public float randomYawVelocity;
    public float movedDistance;
    public float prevMovedDistance;
    @Deprecated
    public boolean persistenceRequired;
    @Deprecated
    public EntityLivingBase attackTarget;

    private int mcc$local_livingSoundTime;

    /** Counts up to the next sound a mob makes by itself, from minus its talk interval: the game's own counter. */
    public static int mcc$get$livingSoundTime(EntityLiving e) {
        var m = (e.mcc$entity instanceof net.minecraft.world.entity.Mob mob ? mob : null);
        return m != null ? m.ambientSoundTime : e.mcc$local_livingSoundTime;
    }

    public static void mcc$set$livingSoundTime(EntityLiving e, int v) {
        var m = (e.mcc$entity instanceof net.minecraft.world.entity.Mob mob ? mob : null);
        if (m != null) m.ambientSoundTime = v;
        else e.mcc$local_livingSoundTime = v;
    }

    public static boolean mcc$get$persistenceRequired(EntityLiving e) {
        return e.mcc$base$isNoDespawnRequired();
    }

    public static void mcc$set$persistenceRequired(EntityLiving e, boolean v) {
        if (v) e.enablePersistence();
    }

    public static EntityLivingBase mcc$get$attackTarget(EntityLiving e) {
        return e.mcc$base$getAttackTarget();
    }

    public static void mcc$set$attackTarget(EntityLiving e, EntityLivingBase v) {
        e.setAttackTarget(v);
    }

    /**
     * Called once when the mob is spawned naturally, by a spawner or an egg (1.12: a random follow range bonus and, one time in twenty,
     * left-handedness; the modern spawn finalization does the same). Returns the data shared with the rest of its group.
     */
    /**
     * The modern local difficulty for a spawn: the one the caller passed, or one computed without loading the chunk when off the
     * server thread (world generators spawn mobs on worker threads, where a chunk lookup on the level deadlocks generation).
     */
    private static net.minecraft.world.DifficultyInstance mcc$modernDifficulty(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            net.minecraft.world.entity.Entity m) {
        if (difficulty != null && difficulty.mcc$modern() != null) return difficulty.mcc$modern();
        var level = m.level();
        if (level.getServer() != null && level.getServer().isSameThread()) return level.getCurrentDifficultyAt(m.blockPosition());
        return new net.minecraft.world.DifficultyInstance(level.getDifficulty(), level.getDayTime(), 0L, level.getMoonBrightness());
    }

    public IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty, IEntityLivingData livingdata) {
        var m = mcc$entity;
        if (m instanceof org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122 host && mcc$hosted()) {
            var modernDifficulty = mcc$modernDifficulty(difficulty, m);
            var result = host.mcc$superFinalizeSpawn(modernDifficulty, org.kylebeep.legacyconnector.v1_12_2.entity.SpawnData1122.Group.modern(livingdata));
            var legacy = org.kylebeep.legacyconnector.v1_12_2.entity.SpawnData1122.Group.legacy(result);
            return legacy != null ? legacy : livingdata;
        }
        World world = mcc$get$world(this);
        if (m instanceof Mob modern && world != null && world.mcc$access() instanceof net.minecraft.world.level.ServerLevelAccessor level
                && (!(level instanceof net.minecraft.server.level.ServerLevel live) || live.getServer().isSameThread())) {
            // a mob of the game: its modern spawn setup, which gives it its gear
            modern.finalizeSpawn(level, difficulty == null ? org.kylebeep.legacyconnector.core.LocalDifficulty.at(level, modern.blockPosition()) : mcc$modernDifficulty(difficulty, m),
                    net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, org.kylebeep.legacyconnector.v1_12_2.entity.SpawnData1122.Group.modern(livingdata));
            return livingdata;
        }
        var follow = getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE);
        if (follow != null) {
            follow.applyModifier(new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier("Random spawn bonus", rand.nextGaussian() * 0.05D, 1));
        }
        setLeftHanded(rand.nextFloat() < 0.05F);
        return livingdata;
    }

    /** Gives the mob random armour by difficulty (verbatim 1.12: a 15% chance scaled by the local difficulty). */
    protected void setEquipmentBasedOnDifficulty(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty) {
        if (rand.nextFloat() >= 0.15F * difficulty.getClampedAdditionalDifficulty()) return;
        int i = rand.nextInt(2);
        float f = mcc$get$world(this) != null && mcc$entity != null && mcc$entity.level().getDifficulty() == net.minecraft.world.Difficulty.HARD ? 0.1F : 0.25F;
        if (rand.nextFloat() < 0.095F) ++i;
        if (rand.nextFloat() < 0.095F) ++i;
        if (rand.nextFloat() < 0.095F) ++i;
        boolean first = true;
        for (EntityEquipmentSlot slot : new EntityEquipmentSlot[] {EntityEquipmentSlot.FEET, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.CHEST,
                EntityEquipmentSlot.HEAD}) {
            ItemStack worn = getItemStackFromSlot(slot);
            if (!first && rand.nextFloat() < f) break;
            first = false;
            if (worn.isEmpty()) {
                Item item = getArmorByChance(slot, i);
                if (item != null) setItemStackToSlot(slot, new ItemStack(item));
            }
        }
    }

    /**
     * Enchants the equipment by difficulty as 1.12.2 did: what the main hand holds and the four armour pieces, not the off hand's, with what the enchanting table
     * may give, so neither treasure (mending) nor a curse.
     */
    protected void setEnchantmentBasedOnDifficulty(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty) {
        if (difficulty == null) return;
        float f = difficulty.getClampedAdditionalDifficulty();
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            boolean armour = slot.getSlotType() == EntityEquipmentSlot.Type.ARMOR;
            if (!armour && slot != EntityEquipmentSlot.MAINHAND) continue;
            ItemStack stack = getItemStackFromSlot(slot);
            if (stack.isEmpty() || rand.nextFloat() >= (armour ? 0.5F : 0.25F) * f) continue;
            setItemStackToSlot(slot, legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.addRandomEnchantment(rand, stack,
                    (int) (5.0F + f * rand.nextInt(18)), false));
        }
    }

    /** The legacy data fixers of a mob's NBT; the modern game keeps no legacy fixers. */
    /** 1.12: the mob's armour and hand items are item stacks the fixer walks. */
    public static void registerFixesMob(legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer fixer, Class<?> cls) {
        if (fixer != null) fixer.registerWalker(legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes.ENTITY,
                new legacyconnector.v1_12_2.net.minecraft.util.datafix.walkers.ItemStackDataLists(cls, "ArmorItems", "HandItems"));
    }

    protected void doWaterSplashEffect() {
        var m = mcc$entity;
        if (m != null) m.playSound(net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, 0.2F, 1.0F + (rand.nextFloat() - rand.nextFloat()) * 0.4F);
    }

    /** 1.8: the equipment slot number an item belongs in (0 held, 1 feet to 4 head). */
    public static int getArmorPosition(ItemStack stack) {
        return org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.slotIndexOf(getSlotForItemStack(stack));
    }

    /**
     * Sets a new mob on this one and spawns it. The old game spawned it at once; while this mob is not in the level itself its rider comes with it (the
     * modern spawner adds the riders, and refuses the whole mob when one of them is in the level already).
     */
    protected final void mcc$addRider(EntityLiving rider) {
        rider.startRiding(this);
        if (mcc$entity != null && mcc$entity.isAddedToLevel()) mcc$get$world(this).spawnEntity(rider);
    }

    /** On the 31st of October one mob in four wears a pumpkin, one of ten of them a lit one, and never drops it. */
    protected final void mcc$wearPumpkin() {
        if (!getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty()) return;
        var today = mcc$get$world(this).getCurrentDate();
        if (today.get(java.util.Calendar.MONTH) + 1 != 10 || today.get(java.util.Calendar.DATE) != 31 || rand.nextFloat() >= 0.25F) return;
        setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(rand.nextFloat() < 0.1F ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.LIT_PUMPKIN
                : legacyconnector.v1_12_2.net.minecraft.init.Blocks.PUMPKIN));
        setDropChance(EntityEquipmentSlot.HEAD, 0.0F);
    }

    /** Burns in the sun: a helmet takes the damage for its wearer until it breaks. {@code at} is the block that has to see the sky. */
    protected final void mcc$burnInSun(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos at) {
        float brightness = getBrightness();
        if (brightness <= 0.5F || rand.nextFloat() * 30.0F >= (brightness - 0.4F) * 2.0F || !mcc$get$world(this).canSeeSky(at)) return;
        ItemStack helmet = getItemStackFromSlot(EntityEquipmentSlot.HEAD);
        if (helmet.isEmpty()) {
            setFire(8);
            return;
        }
        if (!helmet.isItemStackDamageable()) return;
        helmet.setItemDamage(helmet.getItemDamage() + rand.nextInt(2));
        if (helmet.getItemDamage() >= helmet.getMaxDamage()) {
            renderBrokenItemStack(helmet);
            setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
        }
    }

    /** A charged creeper's blast leaves this head behind, one for each creeper. */
    protected final void mcc$leaveHead(legacyconnector.v1_12_2.net.minecraft.util.DamageSource cause, ItemStack head) {
        if (cause == null || !(cause.getTrueSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCreeper creeper) || creeper == this
                || !creeper.getPowered() || !creeper.ableToCauseSkullDrop()) return;
        creeper.incrementDroppedSkulls();
        if (!head.isEmpty()) entityDropItem(head, 0.0F);
    }
}
