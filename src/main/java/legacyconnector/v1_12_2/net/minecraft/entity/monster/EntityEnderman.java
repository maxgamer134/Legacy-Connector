package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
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

/** 1.12.2 enderman: carries a block, screams when provoked, teleports. A view reads the modern enderman; the carriable-block
 * registry ({@link #setCarriable}) is the one the layer already kept for mods. */
public class EntityEnderman extends EntityMob {
    public EntityEnderman(World world) {
        super(world);
        mcc$kindSize(0.6F, 2.9F);
        if (mcc$hosted()) {
            mcc$set$stepHeight(this, 1.0F);
            setPathPriority(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType.WATER, -1.0F);
        }
    }

    protected EntityEnderman(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.EnderMan mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.EnderMan m ? m : null;
    }

    /** Phantom: the tick of the last stare scream and of the last change of target. */
    @Deprecated
    public int lastCreepySound;
    private int mcc$local_lastCreepySound;
    @Deprecated
    public int targetChangeTime;
    private int mcc$local_targetChangeTime;

    public static int mcc$get$lastCreepySound(EntityEnderman e) {
        var m = e.mcc$self();
        return m != null ? Math.max(0, org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ENDERMAN_LAST_CREEPY_SOUND.getInt(m)) : e.mcc$local_lastCreepySound;
    }

    public static void mcc$set$lastCreepySound(EntityEnderman e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ENDERMAN_LAST_CREEPY_SOUND.set(m, v);
        else e.mcc$local_lastCreepySound = v;
    }

    public static int mcc$get$targetChangeTime(EntityEnderman e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ENDERMAN_TARGET_CHANGE_TIME.getInt(m) : e.mcc$local_targetChangeTime;
    }

    public static void mcc$set$targetChangeTime(EntityEnderman e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ENDERMAN_TARGET_CHANGE_TIME.set(m, v);
        else e.mcc$local_targetChangeTime = v;
    }

    private static final java.util.UUID ATTACKING_SPEED_BOOST_ID = java.util.UUID.fromString("020E0DFB-87AE-4653-9556-831010E291A0");
    private static final legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier ATTACKING_SPEED_BOOST =
            new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(ATTACKING_SPEED_BOOST_ID, "Attacking speed boost", 0.15000000596046448D, 0).setSaved(false);
    private static final DataParameter<com.google.common.base.Optional<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState>> CARRIED_BLOCK =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityEnderman.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.OPTIONAL_BLOCK_STATE, net.minecraft.world.entity.monster.EnderMan.class,
                    (v, m) -> com.google.common.base.Optional.fromNullable(v.getHeldBlockState()),
                    (v, m, value) -> v.setHeldBlockState(value.orNull()));
    private static final DataParameter<Boolean> SCREAMING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityEnderman.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.monster.EnderMan.class, "DATA_CREEPY");

    public static void setCarriable(legacyconnector.v1_12_2.net.minecraft.block.Block block, boolean canCarry) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.mcc$setCarriable(block, canCarry);
    }

    public static boolean getCarriable(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.mcc$isCarriable(block);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(CARRIED_BLOCK, com.google.common.base.Optional.absent());
        dataManager.register(SCREAMING, false);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(40.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.30000001192092896D);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(7.0D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(64.0D);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee(this, 1.0D, false));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D, 0.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        tasks.addTask(10, new AIPlaceBlock(this));
        tasks.addTask(11, new AITakeBlock(this));
        targetTasks.addTask(1, new AIFindPlayer(this));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityEndermite.class, 10, true, false,
                EntityEndermite::isSpawnedByPlayer));
    }

    public void setHeldBlockState(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        var m = mcc$self();
        if (m != null && state != null && state.equals(getHeldBlockState())) return;
        if (m != null) m.setCarriedBlock(state == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state));
        else dataManager.set(CARRIED_BLOCK, com.google.common.base.Optional.fromNullable(state));
    }

    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getHeldBlockState() {
        var m = mcc$self();
        if (m != null) {
            var s = m.getCarriedBlock();
            return s == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(s);
        }
        return dataManager.get(CARRIED_BLOCK).orNull();
    }

    public boolean isScreaming() {
        var m = mcc$self();
        return m != null ? m.isCreepy() : Boolean.TRUE.equals(dataManager.get(SCREAMING));
    }

    /** Teleports to a random spot within 32 blocks (1.12; the modern random teleport for views). */
    protected boolean teleportRandomly() {
        double x = mcc$x() + (rand.nextDouble() - 0.5D) * 64.0D;
        double y = mcc$y() + (rand.nextInt(64) - 32);
        double z = mcc$z() + (rand.nextDouble() - 0.5D) * 64.0D;
        return teleportTo(x, y, z);
    }

    /** Teleports to the spot (or the ground below it) unless an ender teleport event is cancelled or the place is blocked; with the enderman's sound. */
    protected boolean teleportTo(double x, double y, double z) {
        return org.kylebeep.legacyconnector.core.EnderTeleports.teleport(mcc$living(), x, y, z);
    }

    /** Teleports to a spot about sixteen blocks from where it stands, on the side away from the entity (1.12: how an enderman dodges a thrown thing). */
    protected boolean teleportToEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        double dx = mcc$x() - mcc$get$posX(target);
        double dy = mcc$y() + getEyeHeight() / 2.0D - (mcc$get$posY(target) + target.getEyeHeight());
        double dz = mcc$z() - mcc$get$posZ(target);
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len > 0.0D) {
            dx /= len;
            dy /= len;
            dz /= len;
        }
        double x = mcc$x() + (rand.nextDouble() - 0.5D) * 8.0D - dx * 16.0D;
        double y = mcc$y() + (rand.nextInt(16) - 8) - dy * 16.0D;
        double z = mcc$z() + (rand.nextDouble() - 0.5D) * 8.0D - dz * 16.0D;
        return teleportTo(x, y, z);
    }

    /** The blocks an enderman picks up, live: reads and writes go to the registry {@link #setCarriable} fills. */
    public static final java.util.Set<legacyconnector.v1_12_2.net.minecraft.block.Block> CARRIABLE_BLOCKS =
            new org.kylebeep.legacyconnector.v1_12_2.bridge.CarriableView1122();

    @Override
    public float getEyeHeight() {
        return 2.55F;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        var held = getHeldBlockState();
        if (mcc$self() != null && mcc$ownTag(tag) || held == null) return;
        var id = legacyconnector.v1_12_2.net.minecraft.block.Block.REGISTRY.getNameForObject(held.getBlock());
        tag.setString("carried", id == null ? "minecraft:air" : id.toString());
        tag.setShort("carriedData", (short) held.getBlock().getMetaFromState(held));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$hasRead(tag, "carried", "carriedBlockState")) return;
        var block = tag.hasKey("carried", 8) ? legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(tag.getString("carried")) : legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(tag.getShort("carried"));
        var state = block == null ? null : block.getStateFromMeta(tag.getShort("carriedData") & 65535);
        setHeldBlockState(state == null || state.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR ? null : state);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(isScreaming() ? SoundEvents.ENDERMAN_SCREAM : SoundEvents.ENDERMAN_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.ENDERMAN_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.ENDERMAN_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/enderman");
    }

    /** Screams and walks faster while it has a target. */
    @Override
    public void setAttackTarget(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        super.setAttackTarget(target);
        if (!mcc$hosted()) return;
        var speed = getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED);
        if (target == null) {
            mcc$set$targetChangeTime(this, 0);
            dataManager.set(SCREAMING, false);
            speed.removeModifier(ATTACKING_SPEED_BOOST);
        } else {
            mcc$set$targetChangeTime(this, mcc$get$ticksExisted(this));
            dataManager.set(SCREAMING, true);
            if (!speed.hasModifier(ATTACKING_SPEED_BOOST)) speed.applyModifier(ATTACKING_SPEED_BOOST);
        }
    }

    public void playEndermanSound() {
        if (mcc$get$ticksExisted(this) < mcc$get$lastCreepySound(this) + 400) return;
        mcc$set$lastCreepySound(this, mcc$get$ticksExisted(this));
        if (!isSilent()) {
            mcc$get$world(this).playSound(mcc$get$posX(this), mcc$get$posY(this) + getEyeHeight(), mcc$get$posZ(this), legacy(SoundEvents.ENDERMAN_STARE), getSoundCategory(),
                    2.5F, 1.0F, false);
        }
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        if (mcc$hosted() && SCREAMING.equals(key) && isScreaming() && mcc$get$world(this).isRemote) playEndermanSound();
        super.notifyDataManagerChange(key);
    }

    /** Whether the player looks it in the eyes, without a pumpkin on. */
    private boolean shouldAttackPlayer(EntityPlayer player) {
        var helmet = player.getItemStackFromSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD);
        if (helmet.getItem() == legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.init.Blocks.PUMPKIN)) return false;
        var look = player.getLook(1.0F).normalize();
        var to = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(mcc$get$posX(this) - mcc$get$posX(player),
                getEntityBoundingBox().minY + getEyeHeight() - (mcc$get$posY(player) + player.getEyeHeight()), mcc$get$posZ(this) - mcc$get$posZ(player));
        double distance = to.length();
        return look.dotProduct(to.normalize()) > 1.0D - 0.025D / distance && player.canEntityBeSeen(this);
    }

    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) {
            if (mcc$get$world(this).isRemote) mcc$portalParticles();
            mcc$set$isJumping(this, false);
        }
        super.onLivingUpdate();
    }

    private void mcc$portalParticles() {
        World world = mcc$get$world(this);
        float width = mcc$get$width(this), height = mcc$get$height(this);
        for (int i = 0; i < 2; ++i) {
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.PORTAL, mcc$get$posX(this) + (rand.nextDouble() - 0.5D) * width,
                    mcc$get$posY(this) + rand.nextDouble() * height - 0.25D, mcc$get$posZ(this) + (rand.nextDouble() - 0.5D) * width,
                    (rand.nextDouble() - 0.5D) * 2.0D, -rand.nextDouble(), (rand.nextDouble() - 0.5D) * 2.0D);
        }
    }

    /** Water hurts it; the day makes it forget its target and leave. */
    @Override
    protected void updateAITasks() {
        if (mcc$hosted()) {
            if (isWet()) attackEntityFrom(DamageSource.DROWN, 1.0F);
            World world = mcc$get$world(this);
            if (world.isDaytime() && mcc$get$ticksExisted(this) >= mcc$get$targetChangeTime(this) + 600) {
                float brightness = getBrightness();
                if (brightness > 0.5F && world.canSeeSky(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this)) && rand.nextFloat() * 30.0F < (brightness - 0.4F) * 2.0F) {
                    setAttackTarget(null);
                    teleportRandomly();
                }
            }
        }
        super.updateAITasks();
    }

    /** Leaves the block it carries. */
    @Override
    protected void dropEquipment(boolean wasRecentlyHit, int lootingModifier) {
        super.dropEquipment(wasRecentlyHit, lootingModifier);
        var held = mcc$hosted() ? getHeldBlockState() : null;
        if (held == null) return;
        var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(held.getBlock());
        int meta = item.getHasSubtypes() ? held.getBlock().getMetaFromState(held) : 0;
        entityDropItem(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item, 1, meta), 0.0F);
    }

    /** Nothing thrown or shot hits it: it is somewhere else by then. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        if (source instanceof legacyconnector.v1_12_2.net.minecraft.util.EntityDamageSourceIndirect) {
            for (int i = 0; i < 64; ++i) if (teleportRandomly()) return true;
            return false;
        }
        boolean hurt = super.attackEntityFrom(source, amount);
        if (source.isUnblockable() && rand.nextInt(10) != 0) teleportRandomly();
        return hurt;
    }

    /** Waits for a player to look it in the eyes, stares back, and then comes, dodging or closing in by teleporting. */
    static class AIFindPlayer extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<EntityPlayer> {
        private final EntityEnderman enderman;
        private EntityPlayer player;
        private int aggroTime;
        private int teleportTime;

        public AIFindPlayer(EntityEnderman enderman) {
            super(enderman, EntityPlayer.class, false);
            this.enderman = enderman;
        }

        @Override
        public boolean shouldExecute() {
            double reach = getTargetDistance();
            com.google.common.base.Predicate<EntityPlayer> looks = p -> p != null && enderman.shouldAttackPlayer(p);
            player = mcc$get$world(enderman).mcc$nearestAttackablePlayer(enderman.mcc$entity, mcc$get$posX(enderman), mcc$get$posY(enderman), mcc$get$posZ(enderman), reach, reach, null, looks);
            return player != null;
        }

        @Override
        public void startExecuting() {
            aggroTime = 5;
            teleportTime = 0;
        }

        @Override
        public void resetTask() {
            player = null;
            super.resetTask();
        }

        @Override
        public boolean shouldContinueExecuting() {
            if (player != null) {
                if (!enderman.shouldAttackPlayer(player)) return false;
                enderman.faceEntity(player, 10.0F, 10.0F);
                return true;
            }
            return targetEntity != null && targetEntity.isEntityAlive() || super.shouldContinueExecuting();
        }

        @Override
        public void updateTask() {
            if (player != null) {
                if (--aggroTime <= 0) {
                    targetEntity = player;
                    player = null;
                    super.startExecuting();
                }
                return;
            }
            if (targetEntity != null) {
                if (enderman.shouldAttackPlayer(targetEntity)) {
                    if (targetEntity.getDistanceSq(enderman) < 16.0D) enderman.teleportRandomly();
                    teleportTime = 0;
                } else if (targetEntity.getDistanceSq(enderman) > 256.0D && teleportTime++ >= 30 && enderman.teleportToEntity(targetEntity)) {
                    teleportTime = 0;
                }
            }
            super.updateTask();
        }
    }

    /** Puts its block down somewhere near, now and then. */
    static class AIPlaceBlock extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private final EntityEnderman enderman;

        public AIPlaceBlock(EntityEnderman enderman) {
            this.enderman = enderman;
        }

        @Override
        public boolean shouldExecute() {
            return enderman.getHeldBlockState() != null
                    && legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(mcc$get$world(enderman), enderman)
                    && enderman.getRNG().nextInt(2000) == 0;
        }

        @Override
        public void updateTask() {
            var random = enderman.getRNG();
            World world = mcc$get$world(enderman);
            var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(MathHelper.floor(mcc$get$posX(enderman) - 1.0D + random.nextDouble() * 2.0D),
                    MathHelper.floor(mcc$get$posY(enderman) + random.nextDouble() * 2.0D), MathHelper.floor(mcc$get$posZ(enderman) - 1.0D + random.nextDouble() * 2.0D));
            var there = world.getBlockState(pos);
            var below = world.getBlockState(pos.down());
            var held = enderman.getHeldBlockState();
            if (held == null || !canPlaceBlock(world, pos, held.getBlock(), there, below)) return;
            var snapshot = new legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot(world, pos, held);
            if (legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onBlockPlace(enderman, snapshot, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP).isCanceled()) return;
            world.setBlockState(pos, held, 3);
            enderman.setHeldBlockState(null);
        }

        private boolean canPlaceBlock(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block,
                legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState there, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState below) {
            return block.canPlaceBlockAt(world, pos) && there.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR
                    && below.getMaterial() != legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR && below.isFullCube();
        }
    }

    /** Picks a block it can see up near it. */
    static class AITakeBlock extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private final EntityEnderman enderman;

        public AITakeBlock(EntityEnderman enderman) {
            this.enderman = enderman;
        }

        @Override
        public boolean shouldExecute() {
            return enderman.getHeldBlockState() == null
                    && legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(mcc$get$world(enderman), enderman)
                    && enderman.getRNG().nextInt(20) == 0;
        }

        @Override
        public void updateTask() {
            var random = enderman.getRNG();
            World world = mcc$get$world(enderman);
            int x = MathHelper.floor(mcc$get$posX(enderman) - 2.0D + random.nextDouble() * 4.0D);
            int y = MathHelper.floor(mcc$get$posY(enderman) + random.nextDouble() * 3.0D);
            int z = MathHelper.floor(mcc$get$posZ(enderman) - 2.0D + random.nextDouble() * 4.0D);
            var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
            var state = world.getBlockState(pos);
            var hit = world.rayTraceBlocks(new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(MathHelper.floor(mcc$get$posX(enderman)) + 0.5F, y + 0.5F,
                    MathHelper.floor(mcc$get$posZ(enderman)) + 0.5F), new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(x + 0.5F, y + 0.5F, z + 0.5F), false, true, false);
            if (hit == null || !hit.getBlockPos().equals(pos) || !CARRIABLE_BLOCKS.contains(state.getBlock())) return;
            enderman.setHeldBlockState(state);
            world.setBlockToAir(pos);
        }
    }
}
