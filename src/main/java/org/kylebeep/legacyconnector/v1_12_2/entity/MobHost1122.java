package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.compat.srparasites.SrpStationary1122;

/**
 * Host of a 1.12.2 living entity. Being a vanilla {@link PathfinderMob} gives the legacy entity real navigation, movement, look and
 * jump control, attributes, equipment, combat and despawning; the legacy object's overrides run in their place (tick -> onUpdate,
 * aiStep -> onLivingUpdate, the server AI step -> the legacy task lists and updateAITasks, ...).
 */
public class MobHost1122 extends PathfinderMob implements LivingHost1122, org.kylebeep.legacyconnector.core.LimbSwing.Touch, IEntityWithComplexSpawn, net.minecraft.world.entity.monster.RangedAttackMob,
        net.minecraft.world.entity.PlayerRideableJumping, net.minecraft.world.entity.OwnableEntity, org.kylebeep.legacyconnector.util.TravelSide.Hosted {
    static final EntityDataAccessor<CompoundTag> DATA = SynchedEntityData.defineId(MobHost1122.class, EntityDataSerializers.COMPOUND_TAG);

    private Entity legacy;
    private boolean srpStationary;
    private float width = -1.0F;
    private float height = -1.0F;
    /** The legacy entity gave a size of its own, 0 x 0 too. No start value: the game asks for the dimensions before this class is constructed. */
    private boolean ownSize;
    private int failedTicks;
    /** Every tick failed: no more in this session ({@link org.kylebeep.legacyconnector.core.StoppedTicks}). */
    private boolean stopped;

    /** What is left of a mob that stands still ({@link #stopped}): it can be hit, dies and goes, and despawns by the game's rules. No code of the mod runs. */
    private void stand() {
        if (invulnerableTime > 0) invulnerableTime--;
        if (hurtTime > 0) hurtTime--;
        noActionTime++;
        if (isDeadOrDying()) gameTickDeath();
    }
    private final HookState1122 hooks = new HookState1122();
    private ServerLevel dropLevel;
    private DamageSource dropSource;
    private boolean dropRecentlyHit;

    public MobHost1122(EntityType<? extends MobHost1122> type, Level level, Entity adopted) {
        super(type, level);
        // Run replacement helpers in the native control phase, after the mob's AI and navigation.
        moveControl = new net.minecraft.world.entity.ai.control.MoveControl(this) {
            @Override
            public void setWantedPosition(double x, double y, double z, double speed) {
                super.setWantedPosition(x, y, z, speed);
                if (legacy instanceof EntityLiving l && l.getMoveHelper() != null
                        && l.getMoveHelper().getClass() != legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper.class) {
                    l.getMoveHelper().setMoveTo(x, y, z, speed);
                }
            }

            @Override
            public void strafe(float forward, float strafe) {
                super.strafe(forward, strafe);
                if (legacy instanceof EntityLiving l && l.getMoveHelper() != null
                        && l.getMoveHelper().getClass() != legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper.class) {
                    l.getMoveHelper().strafe(forward, strafe);
                }
            }

            @Override
            public void tick() {
                if (legacy instanceof EntityLiving l && l.getMoveHelper() != null
                        && l.getMoveHelper().getClass() != legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper.class) {
                    try {
                        l.getMoveHelper().onUpdateMoveHelper();
                    } finally {
                        LiveStacks1122.flushAll();
                    }
                } else super.tick();
            }

            @Override
            protected float rotlerp(float from, float to, float most) {
                return super.rotlerp(from, to, upTo189() ? org.kylebeep.legacyconnector.core.LegacyMobRules.walkingTurn(most) : most);
            }
        };
        lookControl = new net.minecraft.world.entity.ai.control.LookControl(this) {
            @Override
            public void setLookAt(double x, double y, double z, float yaw, float pitch) {
                super.setLookAt(x, y, z, yaw, pitch);
                if (legacy instanceof EntityLiving l && l.getLookHelper() != null
                        && l.getLookHelper().getClass() != legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityLookHelper.class) {
                    l.getLookHelper().setLookPosition(x, y, z, yaw, pitch);
                }
            }

            @Override
            public void tick() {
                if (legacy instanceof EntityLiving l && l.getLookHelper() != null
                        && l.getLookHelper().getClass() != legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityLookHelper.class) {
                    try {
                        l.getLookHelper().onUpdateLook();
                    } finally {
                        LiveStacks1122.flushAll();
                    }
                } else super.tick();
            }
        };
        jumpControl = new net.minecraft.world.entity.ai.control.JumpControl(this) {
            @Override
            public void jump() {
                super.jump();
                if (legacy instanceof EntityLiving l && l.getJumpHelper() != null
                        && l.getJumpHelper().getClass() != legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityJumpHelper.class) {
                    l.getJumpHelper().setJumping();
                }
            }

            @Override
            public void tick() {
                if (legacy instanceof EntityLiving l && l.getJumpHelper() != null
                        && l.getJumpHelper().getClass() != legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityJumpHelper.class) {
                    try {
                        l.getJumpHelper().doJump();
                    } finally {
                        LiveStacks1122.flushAll();
                    }
                } else super.tick();
            }
        };
        if (adopted != null) {
            legacy = adopted;
        } else {
            Class<?> cls = Hosts1122.classFor(type);
            if (cls != null) legacy = Hosts1122.construct(cls, this, level);
        }
        if (legacy != null) EntityBridge1122.bind(legacy, this);
        syncNavigation();
    }

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return HostNavigations1122.ground(this, level);
    }

    /** The legacy navigator the modern navigation was last chosen for. */
    private Object boundNavigator;

    /**
     * Chooses the modern navigation for the legacy navigator, again whenever the mob replaces it (a mob that swaps between a ground and a
     * swimming navigator as it enters and leaves water assigns {@code navigator} at runtime).
     */
    private void syncNavigation() {
        if (!(legacy instanceof EntityLiving l)) return;
        var legacyNav = l.getNavigator();
        if (legacyNav == null || legacyNav == boundNavigator) return;
        boolean first = boundNavigator == null;
        boundNavigator = legacyNav;
        var processor = legacyNav.getNodeProcessor();
        var current = navigation;
        switch (navigationKind(legacyNav, legacy)) {
            case FLYING -> {
                if (current instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation) return;
                var control = HostNavigations1122.flying(this, level());
                if (processor != null) {
                    control.setCanFloat(processor.getCanSwim());
                    control.setCanOpenDoors(processor.getCanOpenDoors());
                    control.setCanPassDoors(processor.getCanEnterDoors());
                }
                navigation = control;
            }
            case WATER -> {
                if (!(current instanceof net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation)) {
                    navigation = HostNavigations1122.water(this, level());
                }
            }
            default -> {
                if (!first && !(current instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation)) navigation = createNavigation(level());
            }
        }
        if (current != navigation && current != null) current.stop();
    }

    private enum NavigationKind { GROUND, FLYING, WATER }

    /**
     * The modern navigation that moves the mob like its 1.12 navigator: a swimmer's stays in water (a ground navigation clamps
     * targets to the floor and refuses water nodes, so fish lay still on the bottom), a flyer's flies. A mod's own navigator that
     * extends PathNavigate directly (not the ground one) is a swimmer when its node processor is, and otherwise a flyer when the mob
     * floats (no gravity) or finds its nodes with a processor of its own: 1.12's ground walking lives in PathNavigateGround.
     */
    private static NavigationKind navigationKind(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate nav, Entity legacy) {
        if (nav instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateFlying) return NavigationKind.FLYING;
        if (nav instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateSwimmer) return NavigationKind.WATER;
        if (nav instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround) return NavigationKind.GROUND;
        var processor = nav.getNodeProcessor();
        if (processor instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.SwimNodeProcessor) return NavigationKind.WATER;
        boolean floats;
        try {
            floats = legacy.hasNoGravity();
        } catch (RuntimeException | LinkageError e) {
            floats = false;
        }
        if (floats) return NavigationKind.FLYING;
        if (processor != null && !(processor instanceof legacyconnector.v1_12_2.net.minecraft.pathfinding.WalkNodeProcessor)) return NavigationKind.FLYING;
        return NavigationKind.GROUND;
    }

    /**
     * Modern random strolls and spawn placement rate positions with this; 1.12 mobs rated them with {@code getBlockPathWeight} (fish
     * prefer water, many mobs grass or darkness). Without this every water position of a fish scored 0 and was never picked.
     */
    @Override
    public float getWalkTargetValue(net.minecraft.core.BlockPos pos, net.minecraft.world.level.LevelReader reader) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature creature
                && Hosts1122.answers(legacy.getClass(), "getBlockPathWeight", legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class)) {
            try {
                return creature.getBlockPathWeight(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
            } catch (RuntimeException | LinkageError e) {
                Hosts1122.failed(legacy.getClass(), "getBlockPathWeight", e);
            }
        }
        return super.getWalkTargetValue(pos, reader);
    }

    /** The counter it burns down from once it is out of the fire; asked before there is a legacy entity too. */
    @Override
    protected int getFireImmuneTicks() {
        return legacy != null ? legacy.getFireImmuneTicks() : super.getFireImmuneTicks();
    }

    @Override
    public Entity mcc$legacy() {
        return legacy;
    }

    private EntityLivingBase living() {
        return legacy instanceof EntityLivingBase l ? l : null;
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.DamageSource legacySource(DamageSource source) {
        return legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (accessor == DATA && legacy != null && level().isClientSide()) DataSync1122.apply(legacy, entityData.get(DATA));
    }

    @Override
    protected void registerGoals() {
        // the legacy entity schedules its own AI tasks (EntityAITasks)
    }

    // ------------------------------------------------------------------ ticking

    private final org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Parts parts = new org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Parts();

    @Override
    public boolean isMultipartEntity() {
        return getParts().length > 0;
    }

    /** The legacy entity's hit boxes (see {@link org.kylebeep.legacyconnector.core.host.LegacyPartEntity}). */
    @Override
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        // on a client whose spawn data has not arrived there is no legacy entity to ask yet
        if (legacy == null) return new net.neoforged.neoforge.entity.PartEntity<?>[0];
        return parts.get(this, () -> Hosts1122.parts(legacy));
    }

    @Override
    public void tick() {
        if (legacy == null) {
            if (!level().isClientSide()) discard();
            return;
        }
        if (stopped) {
            stand();
            return;
        }
        if (BlockedUpdates1122.blocks(this, legacy)) return;
        var ticking = legacy;
        ticking.mcc$beginTick();
        try {
            legacy.onUpdate();
            // 1.12 called it from EntityLiving.onUpdate; the modern mob only keeps the lead
            if (!level().isClientSide() && ticking instanceof EntityLiving l) {
                l.mcc$updateLeashedState();
                l.mcc$updateControlFlags();
            }
            mcc$followEyes();
            failedTicks = 0;
            unread.works();
        } catch (RuntimeException | LinkageError e) {
            if (Hosts1122.tickFailed(this, legacy.getClass(), e, ++failedTicks)) stopped = true;
        } finally {
            ticking.mcc$endTick();
        }
        parts.follow();
        if (!level().isClientSide()) {
            CompoundTag changed = DataSync1122.changed(legacy);
            if (changed != null) entityData.set(DATA, changed);
        }
    }

    @Override
    public void mcc$superTick() {
        if (!level().isClientSide()) reportEquipment();
        super.tick();
    }

    /** What a mod's own slots held at the last look; null until the mob ticks, or if it leaves its slots to the game. */
    private org.kylebeep.legacyconnector.core.EquipmentReports equipmentReports;

    @Override
    public boolean isSilent() {
        return org.kylebeep.legacyconnector.core.EquipmentReports.quiet(equipmentReports) || super.isSilent();
    }

    @Override
    protected boolean doesEmitEquipEvent(net.minecraft.world.entity.EquipmentSlot slot) {
        return !org.kylebeep.legacyconnector.core.EquipmentReports.quiet(equipmentReports) && super.doesEmitEquipEvent(slot);
    }

    /** Before the game's own look at the slots, which {@code super.tick()} takes. */
    void reportEquipment() {
        if (!Hosts1122.overrides(legacy.getClass(), "getItemStackFromSlot", legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.class)) return;
        if (equipmentReports == null) equipmentReports = new org.kylebeep.legacyconnector.core.EquipmentReports();
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot != net.minecraft.world.entity.EquipmentSlot.BODY) equipmentReports.look(this, slot);
        }
    }

    @Override
    public void baseTick() {
        if (legacy == null) super.baseTick();
        else legacy.onEntityUpdate();
    }

    @Override
    public void mcc$superBaseTick() {
        super.baseTick();
    }

    @Override
    public void aiStep() {
        EntityLivingBase l = living();
        if (l == null) super.aiStep();
        else {
            boolean anchorStationary = srpStationary && !level().isClientSide();
            double anchorX = anchorStationary ? Entity.mcc$get$prevPosX(legacy) : 0.0D;
            double anchorZ = anchorStationary ? Entity.mcc$get$prevPosZ(legacy) : 0.0D;
            l.onLivingUpdate();
            if (anchorStationary) SrpStationary1122.restoreHorizontalPosition(legacy, anchorX, anchorZ);
        }
    }

    /** The modern update walks to the target the mob's fields name: its own setPositionAndRotationDirect may only write them, without a super call. */
    @Override
    public void mcc$walkToOwnTarget() {
        if (!(legacy instanceof EntityLiving l) || l.mcc$interpolationSteps <= 0 || !HookState1122.customLerp(legacy)) return;
        double[] to = l.mcc$interpolationTarget;
        super.lerpTo(to[0], to[1], to[2], (float) to[3], (float) to[4], l.mcc$interpolationSteps--);
    }

    @Override
    public void mcc$superAiStep() {
        super.aiStep();
        // 1.12 counted the interpolation steps down in onLivingUpdate; the modern entity counts its own
        if (legacy instanceof EntityLiving l && !HookState1122.customLerp(legacy)) l.mcc$interpolationSteps = lerpSteps;
    }

    @Override
    protected void customServerAiStep() {
        syncNavigation();
        if (legacy instanceof EntityLiving l) l.mcc$serverAiStep();
    }

    @Override
    protected net.minecraft.network.chat.Component getTypeName() {
        var name = Hosts1122.displayName(getType());
        return name != null ? name : super.getTypeName();
    }

    // ------------------------------------------------------------------ damage, death, drops

    @Override
    public boolean skipAttackInteraction(net.minecraft.world.entity.Entity attacker) {
        return legacy != null ? legacy.hitByEntity(EntityBridge1122.wrap(attacker)) : super.skipAttackInteraction(attacker);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (legacy == null) return super.hurt(source, amount);
        if (HookState1122.ownFireDamage(legacy, source, amount)) return false;
        return legacy.attackEntityFrom(legacySource(source), amount);
    }

    @Override
    public void lavaHurt() {
        if (!HookState1122.ownLavaDamage(legacy)) super.lavaHurt();
    }

    @Override
    public boolean mcc$superHurt(DamageSource source, float amount) {
        DamageSource before = hitBy;
        hitBy = source;
        try {
            return super.hurt(source, amount);
        } finally {
            hitBy = before;
        }
    }

    /** The container of the game's hit that the mod's damageEntity is handling now. */
    private net.neoforged.neoforge.common.damagesource.DamageContainer gameHit;

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        EntityLivingBase l = living();
        if (l == null || !Hosts1122.overrides(legacy.getClass(), "damageEntity", legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class, float.class)) {
            super.actuallyHurt(source, amount);
        } else {
            var before = gameHit;
            gameHit = damageContainers.isEmpty() ? null : damageContainers.peek();
            try {
                l.mcc$damageEntity(legacySource(source), amount);
            } finally {
                gameHit = before;
            }
        }
    }

    @Override
    public void mcc$superActuallyHurt(DamageSource source, float amount) {
        // NeoForge's actuallyHurt takes the amount from the damage container, not from its argument. Inside the game's own hit the mod's
        // damageEntity passes on what it made of the amount; any other call (the mod's own damage, also while a canceled attack left a
        // container behind) gets a container of its own.
        if (gameHit != null && !damageContainers.isEmpty() && damageContainers.peek() == gameHit) {
            gameHit = null;
            if (amount != damageContainers.peek().getNewDamage()) damageContainers.peek().setNewDamage(amount);
            super.actuallyHurt(source, amount);
            return;
        }
        damageContainers.push(new net.neoforged.neoforge.common.damagesource.DamageContainer(source, amount));
        try {
            super.actuallyHurt(source, amount);
        } finally {
            damageContainers.pop();
        }
    }

    /**
     * The /kill command (and anything else calling {@code kill()}): genericKill damage first, through the legacy attackEntityFrom. A legacy mob
     * that refuses direct damage (bosses taking damage only through their parts) is still killed, as the command promises: health 0 and the
     * mob's own death, so its death animation, drops and death hooks run as they would after a fatal hit.
     */
    @Override
    public void kill() {
        if (legacy != null && Hosts1122.answers(legacy.getClass(), "onKillCommand")) {
            legacy.onKillCommand();
            return;
        }
        super.kill();
        if (legacy == null || isRemoved() || isDeadOrDying()) return;
        setHealth(0.0F);
        die(damageSources().genericKill());
        if (!isDeadOrDying() && !isRemoved()) discard();
    }

    @Override
    public void die(DamageSource source) {
        EntityLivingBase l = living();
        if (l == null) super.die(source);
        else l.onDeath(legacySource(source));
    }

    @Override
    public void mcc$superDie(DamageSource source) {
        super.die(source);
    }

    /** 1.12.2 walked at {@code getAIMoveSpeed()}. */
    @Override
    public float getSpeed() {
        EntityLivingBase l = living();
        if (l == null || !Hosts1122.overrides(l.getClass(), "getAIMoveSpeed")) return super.getSpeed();
        return l.getAIMoveSpeed();
    }

    @Override
    public float mcc$superSpeed() {
        return super.getSpeed();
    }

    /** The table of a hosted mob is rolled by its {@code dropLoot}, which {@link #dropCustomDeathLoot} calls next: a mod's own may leave it out. */
    @Override
    protected void dropFromLootTable(DamageSource source, boolean recentlyHit) {
        if (living() instanceof EntityLiving l && l.mcc$lootTable() != null) return;
        super.dropFromLootTable(source, recentlyHit);
    }

    @Override
    public void mcc$superDropTable(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, boolean recentlyHit) {
        if (!(level() instanceof ServerLevel server)) return;
        super.dropFromLootTable(dropSource != null ? dropSource : source != null ? source.mcc$modern(server) : damageSources().generic(), recentlyHit);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        EntityLivingBase l = living();
        if (l == null) {
            super.dropCustomDeathLoot(level, source, recentlyHit);
            return;
        }
        dropLevel = level;
        dropSource = source;
        dropRecentlyHit = recentlyHit;
        try {
            int looting = 0;
            if (source.getEntity() instanceof LivingEntity killer) {
                var enchantments = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
                looting = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(
                        enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOOTING), killer);
            }
            var legacySource = legacySource(source);
            looting = ForgeEvents1122.lootingLevel(l, legacySource, looting);
            l.mcc$looting = Math.max(0, looting);
            l.mcc$dropLoot(recentlyHit, looting, legacySource);
        } catch (RuntimeException | LinkageError e) {
            Hosts1122.failed(legacy.getClass(), "dropping its loot", e);
        } finally {
            dropLevel = null;
            dropSource = null;
        }
    }

    @Override
    public void mcc$superDropEquipment() {
        if (dropLevel != null) super.dropCustomDeathLoot(dropLevel, dropSource, dropRecentlyHit);
    }

    @Override
    protected net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() {
        if (legacy instanceof EntityLiving l) {
            var table = l.mcc$lootTable();
            if (table != null) {
                return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                        "minecraft".equals(table.getNamespace()) ? legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.mcc$game(table)
                        : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(UnitIds1122.modernModId(table.getNamespace()),
                                table.getPath()));
            }
        }
        return super.getDefaultLootTable();
    }

    @Override
    protected int getBaseExperienceReward() {
        EntityLivingBase l = living();
        return l != null ? l.mcc$experience() : super.getBaseExperienceReward();
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        EntityLivingBase l = living();
        if (l != null && (!(l instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob) || Hosts1122.answers(legacy.getClass(), "attackEntityAsMob", Entity.class))) {
            Entity t = EntityBridge1122.wrap(target);
            return t != null && l.attackEntityAsMob(t);
        }
        return super.doHurtTarget(target);
    }

    @Override
    public boolean mcc$superDoHurtTarget(net.minecraft.world.entity.Entity target) {
        return super.doHurtTarget(target);
    }

    @Override
    public void travel(net.minecraft.world.phys.Vec3 input) {
        EntityLivingBase l = living();
        if (l == null || inTravel || !Hosts1122.answers(legacy.getClass(), "travel", float.class, float.class, float.class)) {
            super.travel(input);
            return;
        }
        limbTouched = false;
        l.travel((float) input.x, (float) input.y, (float) input.z);
        // a client copy whose override neither reached the base nor wrote the limb fields still walks from its position deltas
        if (!limbTouched && level().isClientSide()) calculateEntityAnimation(false);
    }

    private boolean inTravel;
    private boolean limbTouched;

    @Override
    public void mcc$limbTouched() {
        limbTouched = true;
    }

    @Override
    public void calculateEntityAnimation(boolean flying) {
        limbTouched = true;
        super.calculateEntityAnimation(flying);
    }

    @Override
    public void mcc$superTravel(float strafe, float vertical, float forward) {
        inTravel = true;
        try {
            super.travel(new net.minecraft.world.phys.Vec3(strafe, vertical, forward));
        } finally {
            inTravel = false;
        }
    }

    @Override
    public void jumpFromGround() {
        EntityLivingBase l = living();
        if (l != null && !inJump && (Hosts1122.answers(legacy.getClass(), "jump") || legacy.mcc$answers("jump"))) {
            inJump = true;
            try {
                l.mcc$jump();
            } finally {
                inJump = false;
            }
        } else {
            super.jumpFromGround();
        }
    }

    private boolean inJump;

    /** What the places on its way cost the mob: the shore nothing, and the water nothing to a mob of 1.8.x. */
    @Override
    public float getPathfindingMalus(net.minecraft.world.level.pathfinder.PathType type) {
        float cost = super.getPathfindingMalus(type);
        if (living() == null) return cost;
        boolean freeWater = type == net.minecraft.world.level.pathfinder.PathType.WATER && upTo189();
        return org.kylebeep.legacyconnector.core.LegacyMobRules.pathCost(type, cost, freeWater, false);
    }

    /** Airborne speed: the legacy entity's {@code jumpMovementFactor}, 0.02 unless the mod sets it (leapers, hoverers, ridden mounts). */
    @Override
    protected float getFlyingSpeed() {
        EntityLivingBase l = living();
        return l != null ? l.mcc$airSpeed() : super.getFlyingSpeed();
    }

    /** Mobs sank in water four times as fast ({@link org.kylebeep.legacyconnector.core.LegacySwim#sunk}); in lava both games sink alike. */
    @Override
    public net.minecraft.world.phys.Vec3 getFluidFallingAdjustedMovement(double gravity, boolean falling, net.minecraft.world.phys.Vec3 motion) {
        if (living() == null || !isInWater()) return super.getFluidFallingAdjustedMovement(gravity, falling, motion);
        return new net.minecraft.world.phys.Vec3(motion.x, org.kylebeep.legacyconnector.core.LegacySwim.sunk(this, motion.y, gravity), motion.z);
    }

    /** 1.12.2's {@code handleJumpWater} and {@code handleJumpLava}: how the mob rises in a liquid. */
    @Override
    public void jumpInFluid(net.neoforged.neoforge.fluids.FluidType type) {
        EntityLivingBase l = living();
        boolean lava = type == net.neoforged.neoforge.common.NeoForgeMod.LAVA_TYPE.value();
        String own = lava ? "handleJumpLava" : type == net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value() ? "handleJumpWater" : null;
        if (l != null && own != null && (Hosts1122.overrides(legacy.getClass(), own) || legacy.mcc$answers(own))) l.mcc$handleJump(lava);
        else if (l != null) org.kylebeep.legacyconnector.core.LegacySwim.rise(this, type);
        else super.jumpInFluid(type);
    }

    /**
     * 1.12 {@code getJumpUpwardsMotion}: how fast the mob leaves the ground, before Jump Boost. The game reads the attribute that is also a horse's jump
     * strength, which counted only for the jump its rider makes; a horse that jumps by itself does so like every mob.
     */
    @Override
    protected float getJumpPower(float multiplier) {
        EntityLivingBase l = living();
        if (l == null || !(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse)
                && !Hosts1122.answers(legacy.getClass(), "getJumpUpwardsMotion")) return super.getJumpPower(multiplier);
        return l.mcc$jumpUpwardsMotion() * multiplier * getBlockJumpFactor() + getJumpBoostPower();
    }

    /** 1.12 {@code getWaterSlowDown}: the share of its speed the mob keeps each tick in water. */
    @Override
    protected float getWaterSlowDown() {
        EntityLivingBase l = living();
        return l != null && Hosts1122.answers(legacy.getClass(), "getWaterSlowDown") ? l.mcc$waterSlowDown() : super.getWaterSlowDown();
    }

    // 1.12's callbacks for an effect that started, changed or ended; the attribute changes the legacy base made are the modern base's

    @Override
    protected void onEffectAdded(net.minecraft.world.effect.MobEffectInstance effect, net.minecraft.world.entity.Entity source) {
        super.onEffectAdded(effect, source);
        var changed = effectFor("onNewPotionEffect", effect, POTION);
        if (changed != null) living().mcc$onNewPotionEffect(changed);
    }

    @Override
    protected void onEffectUpdated(net.minecraft.world.effect.MobEffectInstance effect, boolean forced, net.minecraft.world.entity.Entity source) {
        super.onEffectUpdated(effect, forced, source);
        var changed = effectFor("onChangedPotionEffect", effect, POTION, boolean.class);
        if (changed != null) living().mcc$onChangedPotionEffect(changed, forced);
    }

    @Override
    protected void onEffectRemoved(net.minecraft.world.effect.MobEffectInstance effect) {
        super.onEffectRemoved(effect);
        var changed = effectFor("onFinishedPotionEffect", effect, POTION);
        if (changed != null) living().mcc$onFinishedPotionEffect(changed);
    }

    private static final Class<?> POTION = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.class;

    /** The legacy view of an effect when the mod's class has the callback, else null. */
    private legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect effectFor(String callback, net.minecraft.world.effect.MobEffectInstance effect, Class<?>... params) {
        return living() != null && Hosts1122.overrides(legacy.getClass(), callback, params)
                ? legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(effect) : null;
    }

    /** The eat-grass goal finished: 1.12 {@code eatGrassBonus} (a sheep's fleece grows back). */
    @Override
    public void ate() {
        super.ate();
        if (legacy instanceof EntityLiving l) l.eatGrassBonus();
    }

    @Override
    public void mcc$superJump() {
        super.jumpFromGround();
    }

    @Override
    public void mcc$superTickEffects() {
        super.tickEffects();
    }

    @Override
    public void mcc$superEffectsDirty() {
        super.updateEffectVisibility();
    }

    @Override
    public void mcc$superEffectMetadata() {
        super.updateInvisibilityStatus();
    }

    @Override
    public void mcc$superRemoveBubbles() {
        super.removeEffectParticles();
    }

    /** 1.12's {@code updatePotionEffects}, {@code markPotionsDirty} is the modern flag's. */
    @Override
    protected void tickEffects() {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.overrides(legacy.getClass(), "updatePotionEffects")) l.mcc$updatePotionEffects();
        else super.tickEffects();
    }

    /** 1.12's {@code updatePotionMetadata} (an armour stand stays as visible as it was made). */
    @Override
    protected void updateInvisibilityStatus() {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.answers(legacy.getClass(), "updatePotionMetadata")) l.mcc$updatePotionMetadata();
        else super.updateInvisibilityStatus();
    }

    @Override
    public void onEnterCombat() {
        super.onEnterCombat();
        if (living() != null) living().sendEnterCombat();
    }

    @Override
    public void onLeaveCombat() {
        super.onLeaveCombat();
        if (living() != null) living().sendEndCombat();
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.IRangedAttackMob r
                && EntityBridge1122.wrap(target) instanceof EntityLivingBase t) {
            r.attackEntityWithRangedAttack(t, power);
        }
    }

    @Override
    public void setTarget(LivingEntity target) {
        if (legacy instanceof EntityLiving l && !inSetTarget && Hosts1122.answers(legacy.getClass(), "setAttackTarget", EntityLivingBase.class)) {
            inSetTarget = true;
            try {
                l.setAttackTarget(target == null ? null : (EntityLivingBase) EntityBridge1122.wrap(target));
            } finally {
                inSetTarget = false;
            }
        } else {
            super.setTarget(target);
        }
    }

    private boolean inSetTarget;

    @Override
    public void mcc$superSetTarget(LivingEntity target) {
        super.setTarget(target);
    }

    // ------------------------------------------------------------------ falling, the void, lightning, riding

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (legacy == null || hooks.inFall) return super.causeFallDamage(distance, multiplier, source);
        return hooks.fall(legacy, distance, multiplier, source);
    }

    @Override
    public void mcc$superFall(float distance, float multiplier) {
        hooks.superFall(distance, multiplier, (d, m, s) -> super.causeFallDamage(d, m, s), damageSources().fall());
    }

    @Override
    public void checkBelowWorld() {
        if (legacy == null) super.checkBelowWorld();
        else if (org.kylebeep.legacyconnector.core.OldVoid.below(getY(), level().getMinBuildHeight())) onBelowWorld();
    }

    @Override
    protected void onBelowWorld() {
        if (legacy == null) super.onBelowWorld();
        else legacy.mcc$outOfWorld();
    }

    @Override
    public void mcc$superOutOfWorld() {
        super.onBelowWorld();
    }

    @Override
    public void thunderHit(ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        if (legacy == null) super.thunderHit(level, bolt);
        else legacy.onStruckByLightning(HookState1122.wrapBolt(bolt));
    }

    @Override
    public void mcc$superThunderHit(ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        super.thunderHit(level, bolt);
    }

    /** 1.12 mounts name their steering rider through {@code getControllingPassenger} (horses: the first passenger; mods: any); modern steering follows it. */
    @Override
    public LivingEntity getControllingPassenger() {
        if (legacy != null && Hosts1122.answers(legacy.getClass(), "getControllingPassenger")) {
            Entity rider = legacy.getControllingPassenger();
            if (rider != null && rider.mcc$entity instanceof LivingEntity living && HostForwards1122.steers(legacy, living)) return living;
            return null;
        }
        return super.getControllingPassenger();
    }

    /**
     * 1.12 ran {@code travel} on the server too while a player steered the mount: there the class turns it to its rider, counts a boost and ends a jump.
     * The game leaves it out for a mount its player moves.
     */
    @Override
    protected void tickRidden(Player rider, net.minecraft.world.phys.Vec3 input) {
        super.tickRidden(rider, input);
        if (!level().isClientSide() && !isControlledByLocalInstance() && legacy != null
                && Hosts1122.answers(legacy.getClass(), "travel", float.class, float.class, float.class)) travel(input);
    }

    /** 1.12 {@code getVerticalFaceSpeed}: how fast the mob nods (a sitting wolf slower). */
    @Override
    public int getMaxHeadXRot() {
        if (legacy instanceof EntityLiving l && Hosts1122.answers(legacy.getClass(), "getVerticalFaceSpeed")) return l.getVerticalFaceSpeed();
        return super.getMaxHeadXRot();
    }

    /** 1.12 {@code getHorizontalFaceSpeed}: how fast the mob turns its head sideways when it looks around idly. */
    @Override
    public int getHeadRotSpeed() {
        if (legacy instanceof EntityLiving l && Hosts1122.answers(legacy.getClass(), "getHorizontalFaceSpeed")) return l.getHorizontalFaceSpeed();
        return super.getHeadRotSpeed();
    }

    private boolean inTeam;
    private final org.kylebeep.legacyconnector.core.entity.NamedTeams.Named namedTeam = new org.kylebeep.legacyconnector.core.entity.NamedTeams.Named();

    /** 1.12 {@code getTeam}: a tamed animal is of its owner's team. */
    @Override
    public net.minecraft.world.scores.PlayerTeam getTeam() {
        if (legacy == null || inTeam || !Hosts1122.answers(legacy.getClass(), "getTeam")) return super.getTeam();
        inTeam = true;
        try {
            var team = legacy.getTeam();
            if (team == null) return null;
            return team instanceof legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam t
                    ? org.kylebeep.legacyconnector.core.entity.NamedTeams.answered(this, namedTeam, t.mcc$modern()) : super.getTeam();
        } finally {
            inTeam = false;
        }
    }

    // IJumpingMount (1.12): the rider's jump key charges the mount's jump power; the modern client shows the jump bar for canJump()
    @Override
    public void onPlayerJump(int power) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.IJumpingMount m) m.setJumpPower(power);
    }

    @Override
    public boolean canJump() {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.IJumpingMount m && m.canJump();
    }

    @Override
    public void handleStartJump(int power) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.IJumpingMount m) m.handleStartJump(power);
    }

    @Override
    public void handleStopJump() {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.IJumpingMount m) m.handleStopJump();
    }

    @Override
    protected void positionRider(net.minecraft.world.entity.Entity passenger, net.minecraft.world.entity.Entity.MoveFunction callback) {
        if (org.kylebeep.legacyconnector.core.host.PartRiding.place(this, passenger)) return;
        // always by the old rule: three quarters up the mount, where the modern seat is on its top
        if (living() != null) legacy.updatePassenger(EntityBridge1122.wrap(passenger));
        else super.positionRider(passenger, callback);
    }

    @Override
    public void mcc$superPositionRider(net.minecraft.world.entity.Entity passenger) {
        super.positionRider(passenger, net.minecraft.world.entity.Entity::setPos);
    }

    @Override
    public void rideTick() {
        if (legacy != null && Hosts1122.answers(legacy.getClass(), "updateRidden")) legacy.updateRidden();
        else super.rideTick();
    }

    @Override
    public void mcc$superRideTick() {
        super.rideTick();
    }

    /**
     * Client: the server's velocity packet. 1.12 delivered it through setVelocity, which projectiles that move themselves override (they keep
     * the packet's velocity next to the interpolated position).
     */
    @Override
    public void lerpMotion(double x, double y, double z) {
        if (legacy != null && Hosts1122.overrides(legacy.getClass(), "setVelocity", double.class, double.class, double.class)) legacy.setVelocity(x, y, z);
        else super.lerpMotion(x, y, z);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (legacy != null && HookState1122.customLerp(legacy)) legacy.setPositionAndRotationDirect(x, y, z, yaw, pitch, steps, false);
        else {
            if (legacy instanceof EntityLiving l) l.mcc$interpolateTo(x, y, z, yaw, pitch, steps);
            super.lerpTo(x, y, z, yaw, pitch, steps);
        }
    }

    @Override
    public void mcc$superLerpMotion(double x, double y, double z) {
        super.lerpMotion(x, y, z);
    }

    @Override
    public net.minecraft.world.item.ItemStack mcc$superPickResult() {
        return org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.listed(super.getPickResult());
    }

    @Override
    public net.minecraft.world.entity.LivingEntity mcc$superControllingPassenger() {
        return super.getControllingPassenger();
    }

    @Override
    public void mcc$superLerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (legacy != null && Hosts1122.answers(legacy.getClass(), "handleStatusUpdate", byte.class)) legacy.handleStatusUpdate(id);
        else super.handleEntityEvent(id);
    }

    @Override
    public void mcc$superHandleEntityEvent(byte id) {
        super.handleEntityEvent(id);
    }

    @Override
    public boolean isPushedByFluid() {
        if (legacy != null && Hosts1122.answers(legacy.getClass(), "isPushedByWater")) return legacy.isPushedByWater();
        return super.isPushedByFluid();
    }

    @Override
    public void startSeenByPlayer(net.minecraft.server.level.ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (legacy != null) HookState1122.startTracking(legacy, player);
    }

    @Override
    public void stopSeenByPlayer(net.minecraft.server.level.ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (legacy != null) HookState1122.stopTracking(legacy, player);
    }

    // ------------------------------------------------------------------ collisions, effects, kills

    private static final Class<?>[] ARMOR_PARAMS = {float.class};
    private static final Class<?>[] DAMAGE_PARAMS = {legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class, float.class};
    private static final Class<?>[] FLOAT_PARAM = {float.class};

    @Override
    protected void doPush(net.minecraft.world.entity.Entity other) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.answers(legacy.getClass(), "collideWithEntity", Entity.class)) l.mcc$collideWithEntity(EntityBridge1122.wrap(other));
        else super.doPush(other);
    }

    @Override
    public void mcc$superDoPush(net.minecraft.world.entity.Entity other) {
        super.doPush(other);
    }

    /** Another entity touches this one: a mod's own {@code applyEntityCollision} (a mob that explodes, shoves or cannot be moved) answers it. */
    @Override
    public void push(net.minecraft.world.entity.Entity other) {
        if (legacy != null && (Hosts1122.answers(legacy.getClass(), "applyEntityCollision", Entity.class) || legacy.mcc$answers("applyEntityCollision"))) {
            var wrapped = EntityBridge1122.wrap(other);
            if (wrapped != null) legacy.applyEntityCollision(wrapped);
        } else {
            mcc$superPush(other);
        }
    }

    @Override
    public void mcc$superPush(net.minecraft.world.entity.Entity other) {
        org.kylebeep.legacyconnector.core.LegacyMobRules.collide(this, other, legacy == null ? 0.0F : legacy.entityCollisionReduction, true);
    }

    @Override
    protected float getDamageAfterMagicAbsorb(DamageSource source, float amount) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.answers(legacy.getClass(), "applyPotionDamageCalculations", DAMAGE_PARAMS)) {
            return l.mcc$applyPotionDamageCalculations(legacySource(source), amount);
        }
        return super.getDamageAfterMagicAbsorb(source, amount);
    }

    @Override
    public float mcc$superMagicAbsorb(DamageSource source, float amount) {
        return super.getDamageAfterMagicAbsorb(source, amount);
    }

    @Override
    protected float getDamageAfterArmorAbsorb(DamageSource source, float amount) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.overrides(legacy.getClass(), "applyArmorCalculations", DAMAGE_PARAMS)) {
            return l.mcc$applyArmorCalculations(legacySource(source), amount);
        }
        return mcc$superArmorAbsorb(source, amount);
    }

    /** The game's own armour: 1.8 had 1.7.10's, 1.9 brought the modern one. */
    @Override
    public float mcc$superArmorAbsorb(DamageSource source, float amount) {
        if (living() == null || !upTo189()) return super.getDamageAfterArmorAbsorb(source, amount);
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) return amount;
        hurtArmor(source, amount);
        return org.kylebeep.legacyconnector.core.LegacyMobRules.afterArmour(amount, getArmorValue());
    }

    /** The mod's {@code damageArmor}: a mob with armour of its own wears it here. */
    @Override
    protected void hurtArmor(DamageSource source, float amount) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.overrides(legacy.getClass(), "damageArmor", ARMOR_PARAMS)) l.mcc$damageArmor(amount);
        else super.hurtArmor(source, amount);
    }

    /** 1.12.2 {@code getCollisionBorderSize}: how far beyond its box the crosshair still finds the entity (a fireball: one block). */
    @Override
    public float getPickRadius() {
        return legacy != null && Hosts1122.answers(legacy.getClass(), "getCollisionBorderSize") ? legacy.getCollisionBorderSize() : super.getPickRadius();
    }

    /** A legacy getTotalArmorValue override (a fixed armour value instead of the ARMOR attribute) is the armour the damage formula and the HUD read. */
    @Override
    public int getArmorValue() {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.overrides(legacy.getClass(), "getTotalArmorValue")) return l.getTotalArmorValue();
        return super.getArmorValue();
    }

    @Override
    public int mcc$superArmorValue() {
        return super.getArmorValue();
    }

    /**
     * A legacy entity that keeps its equipment itself (overrides {@code getItemStackFromSlot}, e.g. a mannequin holding a suit in its own
     * list) answers for its slots: vanilla's equipment sync to the clients, the armour value and the armour layers read getItemBySlot,
     * as 1.12's EntityLivingBase.onUpdate read getItemStackFromSlot to send SPacketEntityEquipment. Without this the client copy never
     * got the stacks and drew the entity bare.
     */
    @Override
    public net.minecraft.world.item.ItemStack getItemBySlot(net.minecraft.world.entity.EquipmentSlot slot) {
        EntityLivingBase l = living();
        if (l != null && !inEquipment && slot != net.minecraft.world.entity.EquipmentSlot.BODY
                && Hosts1122.overrides(legacy.getClass(), "getItemStackFromSlot", legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.class)) {
            inEquipment = true;
            try {
                return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernRead(l.getItemStackFromSlot(EntityLivingBase.mcc$slot(slot)));
            } catch (RuntimeException e) {
                Hosts1122.failed(legacy.getClass(), "getItemStackFromSlot", e);
            } finally {
                inEquipment = false;
            }
        }
        return super.getItemBySlot(slot);
    }

    /** The other half: equipment set by vanilla (the client's equipment packet, commands, dispensers) goes to a legacy setItemStackToSlot override. */
    @Override
    public void setItemSlot(net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.world.item.ItemStack stack) {
        EntityLivingBase l = living();
        if (l != null && !inEquipment && slot != net.minecraft.world.entity.EquipmentSlot.BODY
                && Hosts1122.answers(legacy.getClass(), "setItemStackToSlot", legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.class,
                        legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)) {
            inEquipment = true;
            try {
                l.setItemStackToSlot(EntityLivingBase.mcc$slot(slot), org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack));
                return;
            } catch (RuntimeException e) {
                Hosts1122.failed(legacy.getClass(), "setItemStackToSlot", e);
            } finally {
                inEquipment = false;
            }
        }
        super.setItemSlot(slot, stack);
    }

    /** Set while a legacy equipment override runs: its super call (the shim's slot view) reaches the host's own slots. */
    private boolean inEquipment;

    /**
     * While set, the slots answer as the host's own: the shim's own slot access (the {@code super} of a legacy {@code getItemStackFromSlot} or
     * {@code setItemStackToSlot}, {@link LiveStacks1122.Equipment}) must not ask the override again, or one that calls super for a slot it does
     * not keep would recurse.
     *
     * @return what it was, to put back afterwards
     */
    public boolean mcc$ownSlots(boolean own) {
        boolean was = inEquipment;
        inEquipment = own;
        return was;
    }

    /**
     * Both were virtual: healing by an effect or a command, damage and loading all went through a mob's own {@code heal} and {@code setHealth} (a boss
     * that cannot be healed while it appears or limits what one hit takes, a mob that shows its damage from a value it keeps there).
     */
    @Override
    public void setHealth(float health) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.overrides(legacy.getClass(), "setHealth", FLOAT_PARAM)) l.setHealth(health);
        else super.setHealth(health);
    }

    @Override
    public void mcc$superSetHealth(float health) {
        super.setHealth(health);
    }

    @Override
    public void heal(float amount) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.overrides(legacy.getClass(), "heal", FLOAT_PARAM)) l.heal(amount);
        else super.heal(amount);
    }

    @Override
    public void mcc$superHeal(float amount) {
        super.heal(amount);
    }

    /** {@code setAir(300)}: out of the water a mob had all its breath again at once. */
    @Override
    protected int increaseAirSupply(int air) {
        return living() == null ? super.increaseAirSupply(air) : getMaxAirSupply();
    }

    @Override
    protected int decreaseAirSupply(int air) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.answers(legacy.getClass(), "decreaseAirSupply", int.class)) return l.mcc$decreaseAirSupply(air);
        return super.decreaseAirSupply(air);
    }

    @Override
    public int mcc$superDecreaseAirSupply(int air) {
        return super.decreaseAirSupply(air);
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        EntityLivingBase l = living();
        // any water of 1.12 (a mod's own water fluid too, see FluidBridge1122.isWaterType)
        if (l != null && org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.isWaterType(type)) {
            return org.kylebeep.legacyconnector.core.LegacyMobRules.drowns(l.canBreatheUnderwater(), super.canDrownInFluidType(type),
                    getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD));
        }
        return super.canDrownInFluidType(type);
    }

    /** Set while the loot of a death is dropped, and who killed the mob: its experience waits for the end of the dying. */
    private boolean droppingLoot;
    private net.minecraft.world.entity.Entity killedBy;

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        droppingLoot = legacy != null;
        try {
            super.dropAllDeathLoot(level, source);
        } finally {
            droppingLoot = false;
        }
    }

    @Override
    public void dropExperience(net.minecraft.world.entity.Entity killer) {
        if (droppingLoot) killedBy = killer;
        else super.dropExperience(killer);
    }

    /**
     * 1.12.2's {@code onDeathUpdate}: the experience comes in the twentieth tick, just before the body goes, not with the hit that kills. A mob whose own
     * {@code onDeathUpdate} does not call the game's gives none.
     */
    private void gameTickDeath() {
        if (legacy != null && deathTime == 19 && !isRemoved() && !level().isClientSide()) {
            super.dropExperience(killedBy);
            killedBy = null;
        }
        super.tickDeath();
    }

    @Override
    protected void tickDeath() {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.answers(legacy.getClass(), "onDeathUpdate")) l.mcc$onDeathUpdate(); // the dragon's own death is the game class's, not a mod's
        else gameTickDeath();
    }

    private boolean inLegacySetDead;
    /** LC_DEBUG=removal in the client/server test scripts logs a stack trace for every hosted mob removal (finds who discards an entity). */
    private static final boolean TRACE_REMOVAL = String.valueOf(System.getenv("LC_DEBUG")).contains("removal");

    /**
     * 1.12's death animation ends in {@code setDead()}, which mods override to do their last act (Kindred Legacy hands the owner the
     * tameable's summon item). The modern game removes a killed mob without it, so the mod's override runs here, once, before the removal.
     */
    @Override
    public void remove(net.minecraft.world.entity.Entity.RemovalReason reason) {
        if (TRACE_REMOVAL && !level().isClientSide() && !isRemoved() && legacy != null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Removal").warn("{} removed ({}) at {}", legacy.getClass().getName(), reason, blockPosition(),
                    new Throwable("removal trace"));
        }
        if (reason == RemovalReason.KILLED && !inLegacySetDead && !isRemoved() && legacy != null
                && (Hosts1122.overrides(legacy.getClass(), "setDead") || legacy.mcc$answers("setDead"))) {
            inLegacySetDead = true;
            try {
                legacy.setDead();
            } catch (Throwable t) {
                Hosts1122.failed(legacy.getClass(), "setDead", t);
            } finally {
                inLegacySetDead = false;
            }
            if (isRemoved()) return;
        }
        super.remove(reason);
    }

    /** The server took the entity away: the game's client sets it removed without {@link #remove}, where the old one called {@code setDead()}. */
    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        if (legacy != null) Hosts1122.setDead(legacy);
    }

    @Override
    public void mcc$superTickDeath() {
        gameTickDeath();
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.answers(legacy.getClass(), "isPotionApplicable", legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.class)) {
            var wrapped = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(effect);
            if (wrapped != null) return l.isPotionApplicable(wrapped);
        }
        return super.canBeAffected(effect);
    }

    /** Set while the mob's own {@code addPotionEffect} runs: what reaches the game from there is no longer asked about. */
    private boolean givingEffect;

    /** 1.12: every effect came through {@code addPotionEffect}, where a mob may refuse it (a wither) or change it. */
    @Override
    public boolean addEffect(net.minecraft.world.effect.MobEffectInstance effect, net.minecraft.world.entity.Entity source) {
        EntityLivingBase l = living();
        if (l == null || givingEffect || level().isClientSide() || !Hosts1122.answers(legacy.getClass(), "addPotionEffect", POTION)) return super.addEffect(effect, source);
        var wrapped = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(effect);
        if (wrapped == null) return super.addEffect(effect, source);
        var before = getEffect(effect.getEffect());
        var was = before == null ? null : new net.minecraft.world.effect.MobEffectInstance(before);
        givingEffect = true;
        try {
            l.addPotionEffect(wrapped);
        } finally {
            givingEffect = false;
        }
        return !java.util.Objects.equals(was, getEffect(effect.getEffect()));
    }

    private boolean inWeb;

    /** 1.12's web called {@code setInWeb}, which spiders and withers leave empty. */
    @Override
    public void makeStuckInBlock(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.phys.Vec3 speed) {
        if (legacy == null || inWeb || !state.is(net.minecraft.world.level.block.Blocks.COBWEB) || !Hosts1122.answers(legacy.getClass(), "setInWeb")) {
            super.makeStuckInBlock(state, speed);
            return;
        }
        inWeb = true;
        try {
            legacy.setInWeb();
        } finally {
            inWeb = false;
        }
    }

    @Override
    public boolean isInvertedHealAndHarm() {
        EntityLivingBase l = living();
        if (l != null && Hosts1122.overrides(legacy.getClass(), "isEntityUndead")) return l.isEntityUndead();
        if (l != null && Hosts1122.answers(legacy.getClass(), "getCreatureAttribute")) {
            return l.getCreatureAttribute() == legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEAD;
        }
        return super.isInvertedHealAndHarm();
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        boolean result = super.killedEntity(level, victim);
        if (legacy != null && EntityBridge1122.wrap(victim) instanceof EntityLivingBase v) legacy.onKillEntity(v);
        return result;
    }

    @Override
    public boolean fireImmune() {
        return legacy != null ? legacy.mcc$fireImmune() || super.fireImmune() : super.fireImmune();
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy instanceof EntityLiving l ? Sounds1122.modern(l.mcc$ambientSound()) : super.getAmbientSound();
    }

    /** 1.12 played the ambient sound through {@code playLivingSound}, which mods override (a mammoth's trumpet, a pitch change): run theirs. */
    @Override
    public void playAmbientSound() {
        if (legacy instanceof EntityLiving l) l.playLivingSound();
        else super.playAmbientSound();
    }

    /** 1.12 turned the body in {@code updateDistance}, which mods override (a turret that keeps facing one way), as they do the helper it asks. */
    @Override
    protected float tickHeadTurn(float yaw, float movement) {
        EntityLivingBase l = living();
        if (l != null && (Hosts1122.overrides(l.getClass(), "updateDistance", float.class, float.class) || Hosts1122.overrides(l.getClass(), "createBodyHelper")
                || l.mcc$answers("createBodyHelper")))
            return l.mcc$turnBody(yaw, movement);
        return super.tickHeadTurn(yaw, movement);
    }

    /** 1.12 played the hurt sound through {@code playHurtSound}, which mods override (their own pitch, two sounds, none). */
    @Override
    protected void playHurtSound(DamageSource source) {
        EntityLivingBase l = living();
        if (l == null || !Hosts1122.overrides(l.getClass(), "playHurtSound", legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class)) {
            super.playHurtSound(source);
            return;
        }
        ambientSoundTime = -getAmbientSoundInterval(); // Mob's part of the method
        l.mcc$playHurtSound(legacySource(source));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        EntityLivingBase l = living();
        return l != null ? Sounds1122.modern(l.mcc$hurtSound(legacySource(source))) : super.getHurtSound(source);
    }

    @Override
    protected SoundEvent getDeathSound() {
        EntityLivingBase l = living();
        return l != null ? Sounds1122.modern(l.mcc$deathSound()) : super.getDeathSound();
    }

    @Override
    protected SoundEvent getSwimSound() {
        return legacy == null ? super.getSwimSound() : orSilence(Sounds1122.modern(legacy.mcc$swimSound()));
    }

    @Override
    protected SoundEvent getSwimSplashSound() {
        return legacy == null ? super.getSwimSplashSound() : orSilence(Sounds1122.modern(legacy.mcc$splashSound()));
    }

    /** 1.12 had one splash sound for slow and fast. */
    @Override
    protected SoundEvent getSwimHighSpeedSplashSound() {
        return legacy == null ? super.getSwimHighSpeedSplashSound() : orSilence(Sounds1122.modern(legacy.mcc$splashSound()));
    }

    private static SoundEvent orSilence(SoundEvent sound) {
        return sound == null ? net.minecraft.sounds.SoundEvents.EMPTY : sound;
    }

    private float nextFlap = 1.0F;

    /** 1.12 {@code makeFlySound}: asked in the air each time the mob moved past the distance {@code playFlySound} answered last. */
    @Override
    protected boolean isFlapping() {
        if (legacy == null || !Hosts1122.answers(legacy.getClass(), "makeFlySound")) return super.isFlapping();
        return moveDist > nextFlap && legacy.mcc$makeFlySound();
    }

    @Override
    protected void onFlap() {
        if (legacy != null) nextFlap = legacy.mcc$playFlySound(moveDist);
        else super.onFlap();
    }

    /** 1.12 {@code getFallSound(height)}: more than 4 blocks is the big fall. A mod's null is silence. */
    @Override
    public Fallsounds getFallSounds() {
        EntityLivingBase l = living();
        if (l == null) return super.getFallSounds();
        SoundEvent small = Sounds1122.modern(l.mcc$fallSound(4)), big = Sounds1122.modern(l.mcc$fallSound(5));
        return new Fallsounds(small == null ? net.minecraft.sounds.SoundEvents.EMPTY : small, big == null ? net.minecraft.sounds.SoundEvents.EMPTY : big);
    }

    @Override
    protected float getSoundVolume() {
        EntityLivingBase l = living();
        return l != null ? l.mcc$soundVolume() : super.getSoundVolume();
    }

    @Override
    public float getVoicePitch() {
        EntityLivingBase l = living();
        return l != null ? l.mcc$soundPitch() : super.getVoicePitch();
    }

    @Override
    public int getAmbientSoundInterval() {
        return legacy instanceof EntityLiving l ? l.getTalkInterval() : super.getAmbientSoundInterval();
    }

    private boolean inSoundSource;

    /**
     * The sound category of the legacy entity: 1.12's EntityMob (and mods overriding getSoundCategory) play as HOSTILE, but a host is a
     * PathfinderMob, whose modern ambient/hurt/death/step sounds played as NEUTRAL (Scape and Run: Parasites' mobs followed the "Friendly
     * Creatures" slider, #110). The legacy default asks the host back, hence the guard.
     */
    @Override
    public net.minecraft.sounds.SoundSource getSoundSource() {
        if (legacy == null || inSoundSource) return super.getSoundSource();
        inSoundSource = true;
        try {
            var category = legacy.getSoundCategory();
            return category != null ? category.mcc$modern() : super.getSoundSource();
        } catch (RuntimeException | LinkageError e) {
            return super.getSoundSource();
        } finally {
            inSoundSource = false;
        }
    }

    // ------------------------------------------------------------------ spawning, despawning, interaction, size

    private net.minecraft.world.level.ServerLevelAccessor spawnLevel;
    private net.minecraft.world.entity.MobSpawnType spawnType;

    /** A mod's {@code onInitialSpawn} runs as the modern spawn finalization; its {@code super} call reaches the modern one. */
    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
            net.minecraft.world.entity.MobSpawnType type, net.minecraft.world.entity.SpawnGroupData data) {
        if (!(legacy instanceof EntityLiving l)) {
            return super.finalizeSpawn(level, difficulty, type, data);
        }
        spawnLevel = level;
        spawnType = type;
        boolean region = !(level instanceof ServerLevel);
        if (region) l.mcc$worldOverride = level;
        try {
            var result = l.onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance.mcc$of(difficulty), SpawnData1122.Group.legacy(data));
            return SpawnData1122.Group.modern(result);
        } catch (RuntimeException | LinkageError e) {
            Hosts1122.failed(legacy.getClass(), "onInitialSpawn", e);
            return data;
        } finally {
            if (region) l.mcc$worldOverride = null;
            spawnLevel = null;
            spawnType = null;
        }
    }

    /** The modern spawn finalization (random follow range bonus, left-handedness) for the base {@code onInitialSpawn}. */
    public net.minecraft.world.entity.SpawnGroupData mcc$superFinalizeSpawn(net.minecraft.world.DifficultyInstance difficulty,
            net.minecraft.world.entity.SpawnGroupData data) {
        var level = spawnLevel != null ? spawnLevel : level() instanceof ServerLevel sl ? sl : null;
        if (level == null) return data;
        if (!(level instanceof ServerLevel sl && sl.getServer().isSameThread())) {
            // off the server thread (chunk population on a worker, e.g. C2ME) the level's RandomSource may be bound to the
            // server thread: apply the vanilla follow range bonus and left-handedness with a thread-safe source instead
            var rnd = net.minecraft.util.RandomSource.createThreadSafe();
            var follow = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
            if (follow != null) {
                follow.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        net.minecraft.resources.ResourceLocation.withDefaultNamespace("random_spawn_bonus"), rnd.triangle(0.0, 0.11485000171139358),
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
            setLeftHanded(rnd.nextFloat() < 0.05F);
            return data;
        }
        return super.finalizeSpawn(level, difficulty, spawnType != null ? spawnType : net.minecraft.world.entity.MobSpawnType.NATURAL, data);
    }

    @Override
    public boolean checkSpawnRules(net.minecraft.world.level.LevelAccessor level, net.minecraft.world.entity.MobSpawnType reason) {
        if (!(legacy instanceof EntityLiving l)) return super.checkSpawnRules(level, reason);
        // during chunk generation `level` is the generation region, not the entity's level
        boolean region = !(level instanceof ServerLevel);
        if (region) l.mcc$worldOverride = level;
        try {
            // 1.12's natural spawner checked the class's spawn placement (EntitySpawnPlacementRegistry) before getCanSpawnHere
            if ((reason == net.minecraft.world.entity.MobSpawnType.NATURAL || reason == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION)
                    && level != null) {
                var placement = legacyconnector.v1_12_2.net.minecraft.entity.EntitySpawnPlacementRegistry.getPlacementForEntity(l.getClass());
                if (!org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.placementAllows(placement, org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level),
                        new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(l))) {
                    return false;
                }
            }
            // 1.12's chunk-generation spawning (WorldEntitySpawner.performWorldGenSpawning) only checked the placement type and isNotColliding,
            // never getCanSpawnHere: animals spawn on any solid ground there, not only on their spawnable block (Candy World's gummy bears
            // on gummy blocks, which natural spawning refuses)
            if (reason == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION) return true;
            return l.getCanSpawnHere();
        } catch (RuntimeException | LinkageError e) {
            // a rule that throws refuses every spawn of the class: say so once instead of leaving a mob that never appears
            return org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("getCanSpawnHere", l, e, false);
        } finally {
            if (region) l.mcc$worldOverride = null;
        }
    }

    @Override
    public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        if (!(legacy instanceof EntityLiving l) || !(level instanceof ServerLevel)) return super.checkSpawnObstruction(level);
        try {
            return l.isNotColliding();
        } catch (RuntimeException | LinkageError e) {
            return super.checkSpawnObstruction(level);
        }
    }

    /**
     * Despawning goes through the legacy {@code despawnEntity}, as in 1.12: a boss that overrides it with nothing stays however far the players are,
     * one that calls super gets the game's rules. What Peaceful removes goes afterwards (Twilight Forest's bosses put their spawner back first).
     */
    @Override
    public void checkDespawn() {
        if (!(legacy instanceof EntityLiving l) || level().isClientSide()) {
            super.checkDespawn();
            return;
        }
        try {
            // the old game asked from the AI step (updateEntityActionState), which a mob without AI never reaches: a statue is not despawned
            if (!l.isAIDisabled()) l.mcc$despawnEntity();
        } catch (RuntimeException | LinkageError e) {
            super.checkDespawn();
        }
    }

    /** The game's own despawn rules: what the base {@code EntityLiving.despawnEntity} does. */
    public void mcc$vanillaDespawn() {
        super.checkDespawn();
    }

    @Override
    public boolean removeWhenFarAway(double distanceSq) {
        return legacy instanceof EntityLiving l ? l.mcc$canDespawn() : super.removeWhenFarAway(distanceSq);
    }

    @Override
    public boolean requiresCustomPersistence() {
        return super.requiresCustomPersistence() || legacy instanceof EntityLiving l && l.isNoDespawnRequired();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        // a living entity that is no EntityLiving (a stand, a dummy, an easel) has only Entity's own hook
        if (legacy != null && !(legacy instanceof EntityLiving)) return HookState1122.interact(legacy, player, hand, level().isClientSide());
        if (!(legacy instanceof EntityLiving l) || !(EntityBridge1122.wrap(player) instanceof EntityPlayer p)) return InteractionResult.PASS;
        try {
            if (l.mcc$processInteract(p, HookState1122.hand(hand))) return InteractionResult.sidedSuccess(level().isClientSide());
            // the game's own shears know NeoForge's IShearable only (a mod's shears are asked by the game after this)
            if (l instanceof legacyconnector.v1_12_2.net.minecraftforge.common.IShearable && player.getItemInHand(hand).getItem() instanceof net.minecraft.world.item.ShearsItem
                    && legacyconnector.v1_12_2.net.minecraft.item.ItemShears.mcc$shear(player.isCreative() ? p.getHeldItem(HookState1122.hand(hand)).copy() : p.getHeldItem(HookState1122.hand(hand)), l)) {
                return InteractionResult.SUCCESS;
            }
            // nor do its saddle and dyes know a mod's pig and sheep
            if (AnimalItems1122.interact(player.getItemInHand(hand), p, l, HookState1122.hand(hand))) return InteractionResult.sidedSuccess(level().isClientSide());
            return InteractionResult.PASS;
        } finally {
            LiveStacks1122.flushAll();
        }
    }

    @Override
    public InteractionResult mcc$superMobInteract(Player player, InteractionHand hand) {
        return super.mobInteract(player, hand);
    }

    @Override
    public InteractionResult interactAt(Player player, net.minecraft.world.phys.Vec3 vec, InteractionHand hand) {
        if (legacy == null) return InteractionResult.PASS;
        return HookState1122.interactAt(legacy, player, vec, hand);
    }

    @Override
    public void playerTouch(Player player) {
        if (legacy != null && EntityBridge1122.wrap(player) instanceof EntityPlayer p) legacy.onCollideWithPlayer(p);
    }

    @Override
    public boolean isPickable() {
        return legacy == null ? super.isPickable() : legacy.canBeCollidedWith();
    }

    /** A mob is solid to others when its class gives a box for that ({@code getCollisionBoundingBox}: a shulker, a mod's living platform). */
    @Override
    public boolean canBeCollidedWith() {
        if (legacy == null || !Hosts1122.answers(legacy.getClass(), "getCollisionBoundingBox")) return super.canBeCollidedWith();
        return legacy.getCollisionBoundingBox() != null;
    }

    @Override
    public boolean isPushable() {
        return legacy == null ? super.isPushable() : legacy.canBePushed();
    }

    @Override
    public void mcc$setSize(float width, float height) {
        // still in the legacy entity's constructor: its size is its type's (spawn room checks read the type)
        if (legacy == null) org.kylebeep.legacyconnector.core.host.LegacyTypeSize.constructed(getType(), width, height);
        if (width == this.width && height == this.height) return;
        this.width = width;
        this.height = height;
        ownSize = width >= 0 && height >= 0;
        refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        // without a size of its own a mob keeps the one its type was made with, and still has its own eyes
        var size = ownSize ? EntityDimensions.scalable(width, height) : super.getDefaultDimensions(pose);
        if (legacy == null || askingEyes) return size.withEyeHeight(legacy == null ? eyes = size.height() * 0.85F : size.height() * 0.85F);
        askingEyes = true;
        try {
            return size.withEyeHeight(eyes = legacy.getEyeHeight());
        } finally {
            askingEyes = false;
        }
    }

    /**
     * The mob is being asked for its eyes. The old rule takes them from the height, and a mod that works out {@code getBbHeight} from the dimensions comes back
     * here for that: the size alone answers it. (No start value: the game asks for the dimensions before this class is constructed.)
     */
    private boolean askingEyes;

    /** Forge's {@code updateEquipmentIfNeeded}: the mob takes the item in its own way (a villager keeps food). */
    @Override
    protected void pickUpItem(net.minecraft.world.entity.item.ItemEntity item) {
        if (legacy instanceof EntityLiving l && EntityBridge1122.wrap(item) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem found) {
            l.mcc$pickUp(found);
        } else {
            super.pickUpItem(item);
        }
    }

    /** A slot only the mob itself knows ({@code replaceItemInInventory}: a villager's from 300 on). */
    @Override
    public net.minecraft.world.entity.SlotAccess getSlot(int slot) {
        var known = super.getSlot(slot);
        if (known != net.minecraft.world.entity.SlotAccess.NULL || mcc$askingSlot || legacy == null
                || !Hosts1122.answers(legacy.getClass(), "replaceItemInInventory", int.class, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class)) {
            return known;
        }
        return new net.minecraft.world.entity.SlotAccess() {
            @Override
            public net.minecraft.world.item.ItemStack get() {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }

            @Override
            public boolean set(net.minecraft.world.item.ItemStack stack) {
                mcc$askingSlot = true;
                try {
                    return legacy.replaceItemInInventory(slot, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack));
                } finally {
                    mcc$askingSlot = false;
                }
            }
        };
    }

    private boolean mcc$askingSlot;

    /** The eye height the dimensions were last made with. */
    private float eyes;

    /** The mob's own eye height ({@code getEyeHeight}), looked at again when it changes. */
    private void mcc$followEyes() {
        if (legacy.getEyeHeight() != eyes) refreshDimensions();
    }

    /** What a lead does is in the legacy {@code updateLeashedState}, run by {@link #tick}. */
    @Override
    public boolean handleLeashAtDistance(net.minecraft.world.entity.Entity holder, float distance) {
        return legacy == null && super.handleLeashAtDistance(holder, distance);
    }

    // ------------------------------------------------------------------ saving and spawn data

    // ---- gear drop chances (OwnDropChances)

    private void showDropChances() {
        if (legacy instanceof EntityLiving l) l.mcc$showDropChances(this);
    }

    private void takeDropChance(net.minecraft.world.entity.EquipmentSlot slot) {
        if (legacy instanceof EntityLiving l && slot.getType() != net.minecraft.world.entity.EquipmentSlot.Type.ANIMAL_ARMOR) {
            l.mcc$takeDropChance(slot, org.kylebeep.legacyconnector.core.OwnDropChances.of(this, slot));
        }
    }

    @Override
    protected float getEquipmentDropChance(net.minecraft.world.entity.EquipmentSlot slot) {
        showDropChances();
        float chance = super.getEquipmentDropChance(slot);
        if (!(legacy instanceof EntityLiving)) return chance;
        return replacing ? org.kylebeep.legacyconnector.core.OwnDropChances.replaced(chance, random) : org.kylebeep.legacyconnector.core.OwnDropChances.rolled(chance);
    }

    /** While a picked up item takes the place of what the mob has: that drops by a rule of its own. */
    private boolean replacing;

    @Override
    public net.minecraft.world.item.ItemStack equipItemIfPossible(net.minecraft.world.item.ItemStack stack) {
        replacing = true;
        try {
            return super.equipItemIfPossible(stack);
        } finally {
            replacing = false;
        }
    }

    @Override
    public void setDropChance(net.minecraft.world.entity.EquipmentSlot slot, float chance) {
        super.setDropChance(slot, chance);
        takeDropChance(slot);
    }

    @Override
    public void setGuaranteedDrop(net.minecraft.world.entity.EquipmentSlot slot) {
        super.setGuaranteedDrop(slot);
        takeDropChance(slot);
    }

    private void readDropChances(CompoundTag tag) {
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot.getType() != net.minecraft.world.entity.EquipmentSlot.Type.ANIMAL_ARMOR
                    && org.kylebeep.legacyconnector.core.OwnDropChances.counts(tag, slot, this)) takeDropChance(slot);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        showDropChances();
        super.addAdditionalSaveData(tag);
        if (legacy instanceof EntityLiving) org.kylebeep.legacyconnector.core.OwnDropChances.mark(tag);
        if (legacy == null || unread.write(tag)) return;
        // a throwing writeEntityToNBT must not fail the chunk save: the last good legacy keys are saved instead
        lastGoodNbt = org.kylebeep.legacyconnector.core.NbtSaveGuard.guardInPlace(tag, lastGoodNbt, () -> {
            legacy.mcc$saveExtended(new NBTTagCompound(tag));
            legacy.mcc$writeEntityToNBT(new NBTTagCompound(tag));
            legacy.mcc$writeCaps(new NBTTagCompound(tag));
        }, legacy, net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(getType()), blockPosition().toShortString());
        org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.stamp(tag, legacy);
        // a legacy owned entity (tameable) also exposes its owner the modern way: "Owner" as a UUID int array, as vanilla tameables save it
        UUID owner = getOwnerUUID();
        if (owner != null && !tag.contains("Owner")) tag.putUUID("Owner", owner);
    }

    /** {@code /execute on owner}, owner checks of vanilla code: the owner of a legacy {@code IEntityOwnable} (tamed animals). */
    @Override
    public UUID getOwnerUUID() {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.IEntityOwnable owned) {
            try {
                return owned.getOwnerId();
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }
        return null;
    }

    @Override
    public boolean shouldBeSaved() {
        return super.shouldBeSaved() && Hosts1122.legacyKeeps(this, false);
    }

    @Override
    public boolean saveAsPassenger(CompoundTag tag) {
        return Hosts1122.legacyKeeps(this, true) && super.saveAsPassenger(tag);
    }

    private final org.kylebeep.legacyconnector.core.UnreadEntityNbt unread = new org.kylebeep.legacyconnector.core.UnreadEntityNbt();

    /** The legacy keys of this entity's last successful save (see NbtSaveGuard). */
    private CompoundTag lastGoodNbt;

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        readDropChances(tag);
        if (legacy == null) return;
        unread.read(tag, legacy.mcc$halfMade, saved -> {
            CompoundTag data = org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.entity(saved, legacy);
            legacy.mcc$loadExtended(new NBTTagCompound(data));
            legacy.mcc$readEntityFromNBT(new NBTTagCompound(data));
            legacy.mcc$readCaps(new NBTTagCompound(data));
        }, e -> Hosts1122.nbtFailure(this, "reading", e));
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        SpawnData1122.write(this, legacy, buf);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        Entity read = SpawnData1122.read(this, legacy, buf);
        if (legacy == null && read != null) {
            legacy = read;
            srpStationary = SrpStationary1122.isStationary(legacy);
            EntityBridge1122.bind(legacy, this);
        }
    }

    // ------------------------------------------------------------------ 1.12.2 methods the game asked the entity (HostForwards1122)

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        HostForwards1122.added(legacy);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        HostForwards1122.removed(legacy);
    }

    @Override
    public boolean shouldBlockExplode(net.minecraft.world.level.Explosion explosion, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, float power) {
        Boolean own = HostForwards1122.explosionDestroys(legacy, explosion, pos, state, power);
        return own != null ? own : super.shouldBlockExplode(explosion, level, pos, state, power);
    }

    @Override
    public float getBlockExplosionResistance(net.minecraft.world.level.Explosion explosion, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.material.FluidState fluid, float resistance) {
        Float own = HostForwards1122.explosionResistance(legacy, explosion, pos, state);
        return own != null ? own : super.getBlockExplosionResistance(explosion, level, pos, state, fluid, resistance);
    }

    @Override
    public boolean legacyconnector$ownSteering() {
        return HostForwards1122.ownSteering(legacy);
    }

    @Override
    public boolean isControlledByLocalInstance() {
        Boolean here = HostForwards1122.steeredHere(legacy);
        return here != null ? here : super.isControlledByLocalInstance();
    }

    @Override
    public boolean isAlliedTo(net.minecraft.world.entity.Entity other) {
        Boolean own = HostForwards1122.allied(legacy, other);
        return own != null ? own : super.isAlliedTo(other);
    }

    @Override
    public boolean is(net.minecraft.world.entity.Entity other) {
        return super.is(other) || HostForwards1122.sameEntity(legacy, other);
    }

    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        Boolean rides = HostForwards1122.canRide(legacy, vehicle);
        return rides != null ? rides && super.canRide(vehicle) : super.canRide(vehicle);
    }

    @Override
    protected boolean canAddPassenger(net.minecraft.world.entity.Entity passenger) {
        Boolean fits = HostForwards1122.canFit(legacy, passenger);
        return fits != null ? fits : super.canAddPassenger(passenger);
    }

    @Override
    protected void addPassenger(net.minecraft.world.entity.Entity passenger) {
        if (!HostForwards1122.addPassenger(legacy, passenger)) super.addPassenger(passenger);
    }

    @Override
    public net.minecraft.world.phys.Vec3 getVehicleAttachmentPoint(net.minecraft.world.entity.Entity vehicle) {
        return HostForwards1122.seat(legacy, this, vehicle, super.getVehicleAttachmentPoint(vehicle));
    }

    @Override
    protected void removePassenger(net.minecraft.world.entity.Entity passenger) {
        if (!HostForwards1122.removePassenger(legacy, passenger) || HostForwards1122.leftOver(this, passenger)) super.removePassenger(passenger);
    }

    /** {@code doBlockCollisions}: the blocks the entity stands in; a mod's own method answers in place of the modern one. */
    @Override
    protected void checkInsideBlocks() {
        if (!HostForwards1122.blockCollisions(legacy)) super.checkInsideBlocks();
    }

    @Override
    protected void onInsideBlock(net.minecraft.world.level.block.state.BlockState state) {
        super.onInsideBlock(state);
        HostForwards1122.insideBlock(legacy, state);
    }

    /** {@code applyOrientationToEntity}: a rider turned its view. */
    @Override
    public void onPassengerTurned(net.minecraft.world.entity.Entity passenger) {
        if (!HostForwards1122.riderTurned(legacy, passenger)) super.onPassengerTurned(passenger);
    }

    /** {@code shouldSetPosAfterLoading}: whether the position is set again after the mod's own data was read. */
    @Override
    protected boolean repositionEntityAfterLoad() {
        Boolean again = HostForwards1122.setsPosAfterLoading(legacy);
        return again != null ? again : super.repositionEntityAfterLoad();
    }

    /** Forge's {@code shouldRiderSit}: a vehicle one stands on says false, and the renderers ask the vehicle. */
    @Override
    public boolean shouldRiderSit() {
        Boolean sits = HostForwards1122.riderSits(legacy);
        return sits != null ? sits : super.shouldRiderSit();
    }

    @Override
    public boolean canRiderInteract() {
        Boolean interact = HostForwards1122.riderInteract(legacy);
        return interact != null ? interact : super.canRiderInteract();
    }

    @Override
    public boolean dismountsUnderwater() {
        Boolean off = HostForwards1122.dismountsUnderwater(legacy, getFirstPassenger());
        return off != null ? off : super.dismountsUnderwater();
    }

    @Override
    public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return super.isInvulnerableTo(source) || HostForwards1122.invulnerable(legacy, source);
    }

    /** A mod's {@code isInLava}: whether the entity is in lava (it burns, swims and jumps there by it). */
    @Override
    public boolean isInLava() {
        Boolean lava = HostForwards1122.inLava(legacy);
        return lava != null ? lava : super.isInLava();
    }

    @Override
    public boolean isAttackable() {
        Boolean answer = HostForwards1122.attackable(legacy);
        return answer != null ? answer : super.isAttackable();
    }

    @Override
    public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
        Boolean answer = HostForwards1122.immuneToExplosions(legacy);
        return answer != null ? answer : super.ignoreExplosion(explosion);
    }

    @Override
    public boolean isInvulnerable() {
        Boolean answer = HostForwards1122.invulnerableFlag(legacy);
        return answer != null ? answer : super.isInvulnerable();
    }

    @Override
    public net.minecraft.world.level.material.PushReaction getPistonPushReaction() {
        var answer = HostForwards1122.pushReaction(legacy);
        return answer != null ? answer : super.getPistonPushReaction();
    }

    @Override
    public boolean canCollideWith(net.minecraft.world.entity.Entity other) {
        return super.canCollideWith(other) || !isPassengerOfSameVehicle(other) && HostForwards1122.collidesWith(legacy, other);
    }

    @Override
    protected boolean shouldDropLoot() {
        Boolean answer = HostForwards1122.dropsLoot(legacy);
        return answer != null ? answer : super.shouldDropLoot();
    }

    @Override
    public boolean shouldDropExperience() {
        Boolean answer = HostForwards1122.dropsLoot(legacy);
        return answer != null ? answer : super.shouldDropExperience();
    }

    @Override
    public boolean isAffectedByPotions() {
        Boolean answer = HostForwards1122.hitByPotions(legacy);
        return answer != null ? answer : super.isAffectedByPotions();
    }

    @Override
    protected void pushEntities() {
        if (!HostForwards1122.pushesEntities(legacy)) super.pushEntities();
    }

    // ------------------------------------------------------------------ Entity hooks the modern movement code reaches

    /** 1.12 {@code canTriggerWalking}: false means no step sounds, trampling or step events. */
    @Override
    protected net.minecraft.world.entity.Entity.MovementEmission getMovementEmission() {
        if (legacy != null && !legacy.mcc$canTriggerWalking()) return net.minecraft.world.entity.Entity.MovementEmission.NONE;
        return super.getMovementEmission();
    }

    /** 1.12 {@code updateFallState}, called by move() with the block landed on. */
    @Override
    protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        if (legacy == null || hooks.inFallState || !HookState1122.customFallState(legacy)) superCheckFallDamage(y, onGround, state, pos);
        else hooks.fallState(legacy, y, onGround, state, pos);
    }

    /** Set for the one question {@code LivingEntity.checkFallDamage} opens with, whether it still has to look for water. */
    private boolean waterLooked;

    /** The old {@code updateFallState} asked {@code handleWaterMovement} of a mob that is not in water; the modern one looks for water itself, past the mod's method. */
    private void superCheckFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        if (!super.isInWater()) {
            Boolean water = HostForwards1122.inWater(legacy, this::splash);
            if (water != null) {
                wasTouchingWater = water;
                waterLooked = true;
            }
        }
        try {
            super.checkFallDamage(y, onGround, state, pos);
        } finally {
            waterLooked = false;
        }
    }

    @Override
    public boolean isInWater() {
        if (waterLooked) {
            waterLooked = false;
            return true;
        }
        return super.isInWater();
    }

    /** 1.12 {@code playStepSound(pos, block)}. */
    @Override
    protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (legacy != null && HookState1122.customStepSound(legacy)) {
            legacy.mcc$playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos),
                    org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.legacyBlock(state));
        } else {
            super.playStepSound(pos, state);
        }
    }

    /** 1.12 / Forge {@code getPickedResult}: the stack the middle click gives. */
    @Override
    public net.minecraft.world.item.ItemStack getPickResult() {
        if (legacy != null && HookState1122.customPick(legacy)) {
            var stack = legacy.getPickedResult(null);
            return stack == null || stack.isEmpty() ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        }
        return org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.listed(super.getPickResult());
    }

    /** 1.12 {@code isOnLadder}. */
    @Override
    public boolean onClimbable() {
        if (legacy != null && !hooks.inLadder && Hosts1122.answers(legacy.getClass(), "isOnLadder")) return hooks.ladder((EntityLivingBase) legacy);
        return super.onClimbable();
    }

    @Override
    public boolean mcc$superOnClimbable() {
        return super.onClimbable();
    }

    /** 1.12 {@code isMovementBlocked}: the mob stands still (freezes, is held) while it says so. */
    @Override
    protected boolean isImmobile() {
        if (legacy instanceof EntityLivingBase l && Hosts1122.answers(legacy.getClass(), "isMovementBlocked")) return l.mcc$isMovementBlocked();
        return super.isImmobile();
    }

    /** 1.12 {@code getMaxSpawnedInChunk}: the biggest spawn pack. */
    @Override
    public int getMaxSpawnClusterSize() {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving l && Hosts1122.answers(legacy.getClass(), "getMaxSpawnedInChunk")) return l.getMaxSpawnedInChunk();
        return super.getMaxSpawnClusterSize();
    }

    // ------------------------------------------------------------------ hooks only a mod's own override answers (HostForwards1122)

    /** {@code canRenderOnFire}: whether flames are drawn on the entity. */
    @Override
    public boolean displayFireAnimation() {
        Boolean flames = HostForwards1122.rendersOnFire(legacy);
        return flames != null ? flames : super.displayFireAnimation();
    }

    /** {@code getMaxFallHeight}: how deep a drop the mob's paths take. */
    @Override
    public int getMaxFallDistance() {
        Integer height = HostForwards1122.maxFall(legacy);
        return height != null ? height : super.getMaxFallDistance();
    }

    /** {@code setRevengeTarget}: a mod refuses, redirects or notes who hurt the mob; its call of super stores the attacker. */
    @Override
    public void setLastHurtByMob(LivingEntity attacker) {
        if (!HostForwards1122.revenge(legacy, attacker)) super.setLastHurtByMob(attacker);
    }

    @Override
    public void mcc$superLastHurtByMob(LivingEntity attacker) {
        super.setLastHurtByMob(attacker);
    }

    /** Set while the game looks at the fluids around an entity whose {@code handleWaterMovement} the mod has: water's push and splash are then the mod's. */
    private boolean waterAnswered;

    private void splash() {
        if (!firstTick) doWaterSplashEffect();
    }

    /** A mod's {@code handleWaterMovement}: whether the entity is in water (a fish or ghost that never is, a boat that floats); it does its own pushing. */
    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() {
        boolean fluid = mcc$updateWater();
        if (!Boolean.FALSE.equals(HostForwards1122.inLava(legacy))) return fluid;
        // jumping looks at the height of the fluid, not at isInLava: one that is not in lava hops off its ground instead of swimming up
        forgeFluidTypeHeight.removeDouble(net.neoforged.neoforge.common.NeoForgeMod.LAVA_TYPE.value());
        return wasTouchingWater || isInFluidType();
    }

    private boolean mcc$updateWater() {
        Boolean water = HostForwards1122.inWater(legacy, this::splash);
        if (water == null) return super.updateInWaterStateAndDoFluidPushing();
        float fall = fallDistance;
        int fire = getRemainingFireTicks();
        waterAnswered = true;
        try {
            super.updateInWaterStateAndDoFluidPushing();
        } finally {
            waterAnswered = false;
        }
        if (wasTouchingWater) {
            fallDistance = fall;
            setRemainingFireTicks(fire);
            if (!water) forgeFluidTypeHeight.removeDouble(net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value());
        }
        wasTouchingWater = water;
        return water || isInFluidType();
    }

    /** The flow of lava carried nobody in the old games. */
    @Override
    public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type) {
        if (living() != null && type == net.neoforged.neoforge.common.NeoForgeMod.LAVA_TYPE.value()) return false;
        return (!waterAnswered || !org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.isWaterType(type)) && super.isPushedByFluid(type);
    }

    @Override
    protected void doWaterSplashEffect() {
        if (!waterAnswered) super.doWaterSplashEffect();
    }

    /** 1.12 {@code setPartying}: a jukebox nearby began or stopped playing (the client tells the mobs around it). */
    @Override
    public void setRecordPlayingNearby(net.minecraft.core.BlockPos jukebox, boolean playing) {
        EntityLivingBase l = living();
        if (l != null) l.setPartying(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(jukebox), playing);
    }

    /** {@code isInRangeToRenderDist}, as the hosts of the other entity kinds ask it. */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        if (legacy != null && Hosts1122.overrides(legacy.getClass(), "isInRangeToRenderDist", double.class)) return legacy.isInRangeToRenderDist(distance);
        return super.shouldRenderAtSqrDistance(distance);
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        Boolean own = HostForwards1122.ignoresTriggers(legacy);
        return own != null ? own : super.isIgnoringBlockTriggers();
    }

    @Override
    public boolean isInvisibleTo(net.minecraft.world.entity.player.Player viewer) {
        Boolean own = HostForwards1122.invisibleTo(legacy, viewer);
        return own != null ? own : super.isInvisibleTo(viewer);
    }

    /** The hit being taken: its push asks the mob's {@code knockBack}, other pushes (a sprinting player's extra one) never did. */
    @javax.annotation.Nullable
    private DamageSource hitBy;

    @Override
    public void knockback(double strength, double x, double z) {
        if (hitBy != null && HostForwards1122.knockBack(legacy, hitBy.getEntity(), (float) strength, x, z)) return;
        if (living() == null) super.knockback(strength, x, z);
        else if (hitBy != null || !upTo189()) mcc$knockBack(strength, x, z);
        else org.kylebeep.legacyconnector.core.LegacyKnockback.shove(this, strength, x, z);
    }

    /** The game's own {@code knockBack}: what a blow, a mod's call or a mod class's {@code super.knockBack} does. 1.8 knew one strength. */
    public void mcc$knockBack(double strength, double x, double z) {
        boolean old = upTo189();
        org.kylebeep.legacyconnector.core.LegacyKnockback.knock(this, old ? 0.4F : strength, x, z, old);
    }

    /** Whether the mob's mod is written for 1.8.x, whose rules for mobs are 1.7.10's in places. */
    private boolean upTo189() {
        return legacy != null && org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(legacy.getClass()).startsWith("1.8");
    }

    /** 1.12's {@code move}, {@code isGlowing} and {@code spawnRunningParticles} of a mod's class. */
    @Override
    public void move(net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 by) {
        if (!HostForwards1122.moved(legacy, type, by)) super.move(type, by);
    }

    @Override
    public boolean isCurrentlyGlowing() {
        Boolean answer = HostForwards1122.glowing(legacy, level());
        return answer != null ? answer : super.isCurrentlyGlowing();
    }

    @Override
    protected void spawnSprintParticle() {
        if (!HostForwards1122.runningParticles(legacy)) super.spawnSprintParticle();
    }

    @Override
    protected void completeUsingItem() {
        if (!HostForwards1122.itemUseFinished(legacy)) super.completeUsingItem();
    }

    @Override
    public void mcc$superCompleteUsingItem() {
        super.completeUsingItem();
    }
}
