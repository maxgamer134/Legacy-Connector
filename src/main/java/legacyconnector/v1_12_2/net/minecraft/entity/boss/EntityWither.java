package legacyconnector.v1_12_2.net.minecraft.entity.boss;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob;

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

/** 1.12.2 wither: three heads with their own targets, an invulnerable charge-up, armour below half health. A view
 * reads the modern wither. */
public class EntityWither extends legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob implements legacyconnector.v1_12_2.net.minecraft.entity.IRangedAttackMob {
    public EntityWither(World world) {
        super(world);
        if (mcc$self() == null) { // the game's wither has its bar already
            mcc$local_bossInfo = new legacyconnector.v1_12_2.net.minecraft.world.BossInfoServer(getDisplayName(), legacyconnector.v1_12_2.net.minecraft.world.BossInfo.Color.PURPLE, legacyconnector.v1_12_2.net.minecraft.world.BossInfo.Overlay.PROGRESS);
            mcc$local_bossInfo.setDarkenSky(true);
        }
        if (!mcc$existingNativeView()) setHealth(getMaxHealth());
        mcc$kindSize(0.9F, 3.5F);
        if (getNavigator() instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround ground) ground.setCanSwim(true);
        experienceValue = 50;
    }

    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> FIRST_HEAD_TARGET =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityWither.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.boss.wither.WitherBoss.class, "DATA_TARGET_A");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> SECOND_HEAD_TARGET =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityWither.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.boss.wither.WitherBoss.class, "DATA_TARGET_B");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> THIRD_HEAD_TARGET =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityWither.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.boss.wither.WitherBoss.class, "DATA_TARGET_C");
    @SuppressWarnings("unchecked")
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer>[] HEAD_TARGETS =
            new legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter[] {FIRST_HEAD_TARGET, SECOND_HEAD_TARGET, THIRD_HEAD_TARGET};
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> INVULNERABILITY_TIME =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityWither.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.boss.wither.WitherBoss.class, "DATA_ID_INV");
    private static final com.google.common.base.Predicate<Entity> MCC$NOT_UNDEAD = e -> e instanceof EntityLivingBase living
            && living.getCreatureAttribute() != legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEAD && living.attackable();

    private final float[] xRotationHeads = new float[2];
    private final float[] yRotationHeads = new float[2];
    private final int[] nextHeadUpdate = new int[2];
    private final int[] idleHeadUpdates = new int[2];
    /** Phantom: the bar the players see; in a view of the game's wither a legacy view of the game's bar. Mods read and replace it by reflection. */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.world.BossInfoServer bossInfo;
    private legacyconnector.v1_12_2.net.minecraft.world.BossInfoServer mcc$local_bossInfo;
    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 MCC$BAR =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.world.entity.boss.wither.WitherBoss.class, "bossEvent");

    public static legacyconnector.v1_12_2.net.minecraft.world.BossInfoServer mcc$get$bossInfo(EntityWither wither) {
        var self = wither.mcc$self();
        if (self == null || !(MCC$BAR.getObject(self) instanceof net.minecraft.server.level.ServerBossEvent bar)) return wither.mcc$local_bossInfo;
        var known = wither.mcc$local_bossInfo;
        if (known == null || known.mcc$modern() != bar) wither.mcc$local_bossInfo = known = legacyconnector.v1_12_2.net.minecraft.world.BossInfoServer.mcc$wrap(bar);
        return known;
    }

    /** The mod's bar takes the place of the game's: the wither fills it from now on, and who saw the old one sees it. */
    public static void mcc$set$bossInfo(EntityWither wither, legacyconnector.v1_12_2.net.minecraft.world.BossInfoServer value) {
        wither.mcc$local_bossInfo = value;
        var self = wither.mcc$self();
        if (self == null || value == null || !(MCC$BAR.getObject(self) instanceof net.minecraft.server.level.ServerBossEvent bar) || bar == value.mcc$modern()) return;
        var watching = java.util.List.copyOf(bar.getPlayers());
        bar.removeAllPlayers();
        MCC$BAR.setObject(self, value.mcc$modern());
        for (var player : watching) value.mcc$modern().addPlayer(player);
    }

    protected EntityWither(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.boss.wither.WitherBoss mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss m ? m : null;
    }

    /** Phantom: the ticks until the wither, once hurt, breaks the blocks around it. */
    @Deprecated
    public int blockBreakCounter;
    private int mcc$local_blockBreakCounter;

    public static int mcc$get$blockBreakCounter(EntityWither e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.WITHER_BLOCK_BREAK_COUNTER.getInt(m) : e.mcc$local_blockBreakCounter;
    }

    public static void mcc$set$blockBreakCounter(EntityWither e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.WITHER_BLOCK_BREAK_COUNTER.set(m, v);
        else e.mcc$local_blockBreakCounter = v;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        for (var head : HEAD_TARGETS) dataManager.register(head, 0);
        dataManager.register(INVULNERABILITY_TIME, 0);
    }

    /** While it charges up it does nothing at all. */
    private final class Charging extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        Charging() {
            setMutexBits(7);
        }

        @Override
        public boolean shouldExecute() {
            return getInvulTime() > 0;
        }
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new Charging());
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackRanged(this, 1.0D, 40, 20.0F));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 0, false, false, MCC$NOT_UNDEAD));
    }

    /** It rises to its target and flies at it; the two small heads turn to theirs. */
    @Override
    public void onLivingUpdate() {
        if (!mcc$hosted()) {
            super.onLivingUpdate();
            return;
        }
        var world = mcc$get$world(this);
        double motionY = mcc$get$motionY(this) * 0.6000000238418579D;
        if (!world.isRemote && getWatchedTargetId(0) > 0) {
            Entity target = world.getEntityByID(getWatchedTargetId(0));
            if (target != null) {
                double y = mcc$get$posY(this), targetY = mcc$get$posY(target);
                if (y < targetY || !isArmored() && y < targetY + 5.0D) {
                    if (motionY < 0.0D) motionY = 0.0D;
                    motionY += (0.5D - motionY) * 0.6000000238418579D;
                }
                double x = mcc$get$posX(target) - mcc$get$posX(this), z = mcc$get$posZ(target) - mcc$get$posZ(this);
                double square = x * x + z * z;
                if (square > 9.0D) {
                    double away = MathHelper.sqrt(square);
                    double motionX = mcc$get$motionX(this), motionZ = mcc$get$motionZ(this);
                    mcc$set$motionX(this, motionX + (x / away * 0.5D - motionX) * 0.6000000238418579D);
                    mcc$set$motionZ(this, motionZ + (z / away * 0.5D - motionZ) * 0.6000000238418579D);
                }
            }
        }
        mcc$set$motionY(this, motionY);
        double motionX = mcc$get$motionX(this), motionZ = mcc$get$motionZ(this);
        if (motionX * motionX + motionZ * motionZ > 0.05000000074505806D) mcc$set$rotationYaw(this, (float) MathHelper.atan2(motionZ, motionX) * 57.295776F - 90.0F);
        super.onLivingUpdate();
        for (int i = 0; i < 2; i++) {
            int id = getWatchedTargetId(i + 1);
            Entity target = id > 0 ? world.getEntityByID(id) : null;
            if (target != null) {
                double x = mcc$get$posX(target) - mcc$headX(i + 1);
                double y = mcc$get$posY(target) + target.getEyeHeight() - mcc$headY(i + 1);
                double z = mcc$get$posZ(target) - mcc$headZ(i + 1);
                double away = MathHelper.sqrt(x * x + z * z);
                float yaw = (float) (MathHelper.atan2(z, x) * 57.29577951308232D) - 90.0F;
                float pitch = (float) -(MathHelper.atan2(y, away) * 57.29577951308232D);
                xRotationHeads[i] = mcc$turn(xRotationHeads[i], pitch, 40.0F);
                yRotationHeads[i] = mcc$turn(yRotationHeads[i], yaw, 10.0F);
            } else {
                yRotationHeads[i] = mcc$turn(yRotationHeads[i], mcc$get$renderYawOffset(this), 10.0F);
            }
        }
        boolean armored = isArmored();
        for (int head = 0; head < 3; head++) {
            double x = mcc$headX(head), y = mcc$headY(head), z = mcc$headZ(head);
            world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x + rand.nextGaussian() * 0.30000001192092896D, y + rand.nextGaussian() * 0.30000001192092896D,
                    z + rand.nextGaussian() * 0.30000001192092896D, 0.0D, 0.0D, 0.0D);
            if (armored && world.rand.nextInt(4) == 0) {
                world.spawnParticle(EnumParticleTypes.SPELL_MOB, x + rand.nextGaussian() * 0.30000001192092896D, y + rand.nextGaussian() * 0.30000001192092896D,
                        z + rand.nextGaussian() * 0.30000001192092896D, 0.699999988079071D, 0.699999988079071D, 0.5D);
            }
        }
        if (getInvulTime() > 0) {
            for (int i = 0; i < 3; i++) {
                world.spawnParticle(EnumParticleTypes.SPELL_MOB, mcc$get$posX(this) + rand.nextGaussian(), mcc$get$posY(this) + rand.nextFloat() * 3.3F,
                        mcc$get$posZ(this) + rand.nextGaussian(), 0.699999988079071D, 0.699999988079071D, 0.8999999761581421D);
            }
        }
    }

    @Override
    protected void updateAITasks() {
        if (!mcc$hosted()) {
            super.updateAITasks();
            return;
        }
        var world = mcc$get$world(this);
        int age = mcc$get$ticksExisted(this);
        double posX = mcc$get$posX(this), posY = mcc$get$posY(this), posZ = mcc$get$posZ(this);
        if (getInvulTime() > 0) {
            int left = getInvulTime() - 1;
            if (left <= 0) {
                world.newExplosion(this, posX, posY + getEyeHeight(), posZ, 7.0F, false, ForgeEventFactory.getMobGriefingEvent(world, this));
                world.playBroadcastSound(1023, new BlockPos(this), 0);
            }
            setInvulTime(left);
            if (age % 10 == 0) heal(10.0F);
            return;
        }
        super.updateAITasks();
        for (int head = 1; head < 3; head++) {
            if (age < nextHeadUpdate[head - 1]) continue;
            nextHeadUpdate[head - 1] = age + 10 + rand.nextInt(10);
            var difficulty = world.getDifficulty();
            if ((difficulty == EnumDifficulty.NORMAL || difficulty == EnumDifficulty.HARD) && idleHeadUpdates[head - 1]++ > 15) {
                mcc$shootAt(head + 1, MathHelper.nextDouble(rand, posX - 10.0D, posX + 10.0D), MathHelper.nextDouble(rand, posY - 5.0D, posY + 5.0D),
                        MathHelper.nextDouble(rand, posZ - 10.0D, posZ + 10.0D), true);
                idleHeadUpdates[head - 1] = 0;
            }
            int watched = getWatchedTargetId(head);
            if (watched > 0) {
                Entity target = world.getEntityByID(watched);
                if (target != null && target.isEntityAlive() && getDistanceSq(target) <= 900.0D && canEntityBeSeen(target)
                        && !(target instanceof EntityPlayer player && legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$disableDamage(EntityPlayer.mcc$get$capabilities(player)))) {
                    mcc$shootAt(head + 1, (EntityLivingBase) target);
                    nextHeadUpdate[head - 1] = age + 40 + rand.nextInt(20);
                    idleHeadUpdates[head - 1] = 0;
                } else {
                    updateWatchedTargetId(head, 0);
                }
                continue;
            }
            List<Object> near = new ArrayList<>(world.getEntitiesWithinAABB(EntityLivingBase.class, getEntityBoundingBox().grow(20.0D, 8.0D, 20.0D),
                    com.google.common.base.Predicates.and(MCC$NOT_UNDEAD, legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.NOT_SPECTATING)));
            for (int i = 0; i < 10 && !near.isEmpty(); i++) {
                var found = (EntityLivingBase) near.get(rand.nextInt(near.size()));
                if (found != this && found.isEntityAlive() && canEntityBeSeen(found)) {
                    if (!(found instanceof EntityPlayer player && legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$disableDamage(EntityPlayer.mcc$get$capabilities(player)))) updateWatchedTargetId(head, found.getEntityId());
                    break;
                }
                near.remove(found);
            }
        }
        updateWatchedTargetId(0, getAttackTarget() != null ? getAttackTarget().getEntityId() : 0);
        int breaking = mcc$get$blockBreakCounter(this);
        if (breaking > 0) {
            mcc$set$blockBreakCounter(this, --breaking);
            if (breaking == 0 && ForgeEventFactory.getMobGriefingEvent(world, this)) mcc$breakBlocks(world, MathHelper.floor(posX), MathHelper.floor(posY), MathHelper.floor(posZ));
        }
        if (age % 20 == 0) heal(1.0F);
        mcc$local_bossInfo.setPercent(getHealth() / getMaxHealth());
    }

    private void mcc$breakBlocks(World world, int x, int y, int z) {
        boolean broken = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 3; dy++) {
                    var pos = new BlockPos(x + dx, y + dy, z + dz);
                    var state = world.getBlockState(pos);
                    var block = state.getBlock();
                    if (!block.isAir(state, world, pos) && block.canEntityDestroy(state, world, pos, this) && ForgeEventFactory.onEntityDestroyBlock(this, pos, state)) {
                        broken = world.destroyBlock(pos, true) || broken;
                    }
                }
            }
        }
        if (broken) world.playEvent(null, 1022, new BlockPos(this), 0);
    }

    private double mcc$headX(int head) {
        if (head <= 0) return mcc$get$posX(this);
        return mcc$get$posX(this) + MathHelper.cos((mcc$get$renderYawOffset(this) + 180 * (head - 1)) * 0.017453292F) * 1.3D;
    }

    private double mcc$headY(int head) {
        return mcc$get$posY(this) + (head <= 0 ? 3.0D : 2.2D);
    }

    private double mcc$headZ(int head) {
        if (head <= 0) return mcc$get$posZ(this);
        return mcc$get$posZ(this) + MathHelper.sin((mcc$get$renderYawOffset(this) + 180 * (head - 1)) * 0.017453292F) * 1.3D;
    }

    private static float mcc$turn(float from, float to, float most) {
        return from + MathHelper.clamp(MathHelper.wrapDegrees(to - from), -most, most);
    }

    private void mcc$shootAt(int head, EntityLivingBase target) {
        mcc$shootAt(head, mcc$get$posX(target), mcc$get$posY(target) + target.getEyeHeight() * 0.5D, mcc$get$posZ(target), head == 0 && rand.nextFloat() < 0.001F);
    }

    private void mcc$shootAt(int head, double x, double y, double z, boolean blue) {
        var world = mcc$get$world(this);
        world.playEvent(null, 1024, new BlockPos(this), 0);
        double fromX = mcc$headX(head), fromY = mcc$headY(head), fromZ = mcc$headZ(head);
        var skull = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityWitherSkull(world, this, x - fromX, y - fromY, z - fromZ);
        if (blue) skull.setInvulnerable(true);
        mcc$set$posY(skull, fromY);
        mcc$set$posX(skull, fromX);
        mcc$set$posZ(skull, fromZ);
        world.spawnEntity(skull);
    }

    /** Nothing while it charges up, no arrows below half health, nothing from its own kind; being hurt makes it break what is around it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        Entity from = source.getTrueSource();
        if (source == DamageSource.DROWN || from instanceof EntityWither) return false;
        if (getInvulTime() > 0 && source != DamageSource.OUT_OF_WORLD) return false;
        if (isArmored() && source.getImmediateSource() instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow) return false;
        if (from instanceof EntityLivingBase living && !(from instanceof EntityPlayer) && living.getCreatureAttribute() == getCreatureAttribute()) return false;
        if (mcc$get$blockBreakCounter(this) <= 0) mcc$set$blockBreakCounter(this, 20);
        for (int i = 0; i < idleHeadUpdates.length; i++) idleHeadUpdates[i] += 3;
        return super.attackEntityFrom(source, amount);
    }

    @Override
    protected void dropFewItems(boolean hitByPlayer, int looting) {
        if (!mcc$hosted()) {
            super.dropFewItems(hitByPlayer, looting);
            return;
        }
        var star = dropItem(legacyconnector.v1_12_2.net.minecraft.init.Items.NETHER_STAR, 1);
        if (star != null) star.setNoDespawn();
    }

    @Override
    protected void despawnEntity() {
        if (mcc$hosted()) mcc$set$idleTime(this, 0);
        else super.despawnEntity();
    }

    @Override
    protected boolean canBeRidden(Entity vehicle) {
        return false;
    }

    @Override
    public void addTrackingPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
        super.addTrackingPlayer(player);
        if (mcc$hosted()) mcc$local_bossInfo.addPlayer(player);
    }

    @Override
    public void removeTrackingPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
        super.removeTrackingPlayer(player);
        if (mcc$hosted()) mcc$local_bossInfo.removePlayer(player);
    }

    @Override
    public void setCustomNameTag(String name) {
        super.setCustomNameTag(name);
        if (mcc$hosted() && mcc$local_bossInfo != null) mcc$local_bossInfo.setName(getDisplayName());
    }

    public static boolean canDestroyBlock(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(block.getDefaultState());
        return net.minecraft.world.entity.boss.wither.WitherBoss.canDestroy(modern);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(300.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.6000000238418579D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(40.0D);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(4.0D);
    }

    public int getInvulTime() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.getInvulnerableTicks() : dataManager.get(INVULNERABILITY_TIME);
    }

    public void setInvulTime(int ticks) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) m.setInvulnerableTicks(ticks);
        else dataManager.set(INVULNERABILITY_TIME, ticks);
    }

    public int getWatchedTargetId(int head) {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.getAlternativeTarget(head) : dataManager.get(HEAD_TARGETS[head]);
    }

    public void updateWatchedTargetId(int head, int id) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) m.setAlternativeTarget(head, id);
        else dataManager.set(HEAD_TARGETS[head], id);
    }

    /** Below half health: arrows bounce off. */
    public boolean isArmored() {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.isPowered() : getHealth() <= getMaxHealth() / 2.0F;
    }

    /** 1.12: starts the 220-tick charge-up at a third of its health. */
    public void ignite() {
        setInvulTime(220);
        setHealth(getMaxHealth() / 3.0F);
    }

    public float getHeadYRotation(int head) {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.getHeadYRot(head) : yRotationHeads[head];
    }

    public float getHeadXRotation(int head) {
        var m = mcc$self();
        return m != null && !mcc$hosted() ? m.getHeadXRot(head) : xRotationHeads[head];
    }

    /** No effect takes hold of a wither. */
    @Override
    public void addPotionEffect(legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect effect) {
    }

    @Override
    public void setInWeb() {
    }

    @Override
    public boolean isNonBoss() {
        return false;
    }

    @Override
    public boolean isImmuneToFire() {
        return true;
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute getCreatureAttribute() {
        return legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEAD;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$hosted() || mcc$self() == null) tag.setInteger("Invul", getInvulTime());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$hosted() || mcc$self() == null) setInvulTime(tag.getInteger("Invul"));
        if (mcc$hosted() && hasCustomName()) mcc$local_bossInfo.setName(getDisplayName());
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.WITHER_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.WITHER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.WITHER_DEATH);
    }

    @Override
    public void attackEntityWithRangedAttack(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, float distanceFactor) {
        // the host of a mod's wither asks this method itself
        if (!mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.monster.RangedAttackMob r && target != null && target.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
            r.performRangedAttack(l, distanceFactor);
            return;
        }
        if (target != null) mcc$shootAt(0, target);
    }

    @Override
    public void setSwingingArms(boolean swinging) {
    }

    /** It glows. */
    @Override
    public int getBrightnessForRender() {
        return 15728880;
    }
}
