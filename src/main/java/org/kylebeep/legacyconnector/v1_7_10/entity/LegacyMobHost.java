package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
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
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;

/**
 * Host of a legacy living entity. Being a vanilla {@link PathfinderMob} gives the legacy entity real navigation,
 * movement/look/jump control, attributes, equipment, combat and despawning; the legacy object's overrides run in
 * their place (tick -> onUpdate, aiStep -> onLivingUpdate, AI step -> updateAITasks / updateEntityActionState, ...).
 */
public class LegacyMobHost extends PathfinderMob implements LegacyLivingHost, org.kylebeep.legacyconnector.core.LimbSwing.Touch, IEntityWithComplexSpawn,
        net.minecraft.world.entity.monster.RangedAttackMob {
    static final EntityDataAccessor<CompoundTag> WATCHER = SynchedEntityData.defineId(LegacyMobHost.class, EntityDataSerializers.COMPOUND_TAG);

    private Entity legacy;
    /** What water costs the path search under way, when its caller said; null otherwise. */
    private Float mcc$searchWater;
    private float width = -1.0F;
    private float height = -1.0F;
    /** The legacy entity gave a size of its own, 0 x 0 too. No start value: the game asks for the dimensions before this class is constructed. */
    private boolean ownSize;
    private ServerLevel dropLevel;
    private DamageSource dropSource;
    private boolean dropRecentlyHit;

    public LegacyMobHost(EntityType<? extends LegacyMobHost> type, Level level, Entity adopted) {
        super(type, level);
        this.moveControl = new LegacyMoveControl(this);
        this.lookControl = new net.minecraft.world.entity.ai.control.LookControl(this) {
            @Override
            public void tick() {
                if (!helperDone(2)) super.tick();
            }
        };
        this.jumpControl = new net.minecraft.world.entity.ai.control.JumpControl(this) {
            @Override
            public void tick() {
                if (!helperDone(4)) super.tick();
            }
        };
        if (adopted != null) {
            legacy = adopted;
        } else {
            Class<?> cls = LegacyHosts.classFor(type);
            if (cls != null) legacy = LegacyHosts.construct(cls, this, level);
        }
        if (legacy != null) {
            EntityBridge.bind(legacy, this);
            if (!level.isClientSide()) entityData.set(WATCHER, legacy.mcc$dataWatcher().mcc$toTag());
        }
    }

    /** 1.7.10 mods set {@code isImmuneToFire = true} on the entity (Witchery's Elle wades into lava); the modern type is fire immune only by its builder. */
    @Override
    public boolean fireImmune() {
        return (legacy != null && legacy.isImmuneToFire) || super.fireImmune();
    }

    /** Forge {@code getPickedResult}: the stack the middle click gives. */
    @Override
    public net.minecraft.world.item.ItemStack getPickResult() {
        return LegacyHosts.customPick(legacy) ? LegacyHosts.pick(legacy) : LegacySpawnEggs.listed(super.getPickResult());
    }

    /**
     * Modern ground navigation refuses lava and burning blocks (malus -1 / 16) for every mob but the types that set a malus themselves. A 1.7.10 mob with
     * {@code isImmuneToFire} (Witchery's Elle, sent into a lava pool) gets no path into lava and stutters at its edge, so such a mob treats them as plain ground.
     */
    @Override
    public float getPathfindingMalus(net.minecraft.world.level.pathfinder.PathType type) {
        if (type == net.minecraft.world.level.pathfinder.PathType.WATER && mcc$searchWater != null) return mcc$searchWater;
        float malus = super.getPathfindingMalus(type);
        if (malus != 0.0F && legacy != null && legacy.isImmuneToFire && (type == net.minecraft.world.level.pathfinder.PathType.LAVA
                || type == net.minecraft.world.level.pathfinder.PathType.DANGER_FIRE || type == net.minecraft.world.level.pathfinder.PathType.DAMAGE_FIRE)) return 0.0F;
        if (living() == null) return malus;
        // 1.7.10's PathFinder dropped setAvoidsWater for a mob in the water that can swim
        boolean swims = malus < 0.0F && isInWater() && getNavigation().canFloat();
        return org.kylebeep.legacyconnector.core.LegacyMobRules.pathCost(type, malus, true, swims);
    }

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new Navigation1710(this, level);
    }

    /** Sets (or with null clears) what water costs the next search, around {@code World.getEntityPathToXYZ}. */
    public void mcc$searchWater(Float cost) {
        mcc$searchWater = cost;
    }

    @Override
    public Entity mcc$legacy() {
        return legacy;
    }

    private EntityLivingBase living() {
        return legacy instanceof EntityLivingBase l ? l : null;
    }

    private boolean isAm2AirSled() {
        return legacy != null && legacy.getClass().getName().equals("am2.entities.EntityAirSled");
    }

    private EntityPlayer wrap(Player player) {
        return (EntityPlayer) EntityBridge.wrap(player);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WATCHER, new CompoundTag());
    }

    @Override
    public void mcc$syncWatcher(CompoundTag values) {
        entityData.set(WATCHER, values);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (accessor == WATCHER && legacy != null && level().isClientSide()) legacy.mcc$dataWatcher().mcc$fromTag(entityData.get(WATCHER));
    }

    @Override
    protected void registerGoals() {
        // Legacy AI tasks are scheduled by the legacy entity itself (EntityAITasks).
    }

    // ------------------------------------------------------------------ ticking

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
    /** The boss bar of a legacy boss (IBossDisplayData): 1.7.10 showed it to every player that had the boss loaded, not only to those next to it. */
    private net.minecraft.server.level.ServerBossEvent bossEvent;

    private void updateBossBar() {
        if (!(level() instanceof ServerLevel sl)) return;
        if (isRemoved()) {
            clearBossBar();
            return;
        }
        float health, max;
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.IBossDisplayData boss) {
            health = boss.mcc$bossHealth();
            max = boss.getMaxHealth();
        } else {
            return;
        }
        if (health <= 0) {
            clearBossBar();
            return;
        }
        if (bossEvent == null) {
            bossEvent = new net.minecraft.server.level.ServerBossEvent(getDisplayName(), net.minecraft.world.BossEvent.BossBarColor.PURPLE,
                    net.minecraft.world.BossEvent.BossBarOverlay.PROGRESS);
        }
        bossEvent.setProgress(max <= 0 ? 0 : Math.max(0, Math.min(1, health / max)));
        bossEvent.setName(getDisplayName());
        if (tickCount % 20 != 0) return;
        for (var player : sl.players()) {
            boolean near = player.distanceToSqr(this) < 128.0 * 128.0;
            if (near) bossEvent.addPlayer(player);
            else bossEvent.removePlayer(player);
        }
        // A player that left this dimension is no longer in sl.players(): drop it from the bar too.
        for (var viewer : java.util.List.copyOf(bossEvent.getPlayers())) {
            if (viewer.level() != sl) bossEvent.removePlayer(viewer);
        }
    }

    /** Also called when the chunk unloads the entity (remove() is not): the bar must not outlive it. */
    @Override
    public void onRemovedFromLevel() {
        clearBossBar();
        super.onRemovedFromLevel();
    }

    @Override
    public void stopSeenByPlayer(net.minecraft.server.level.ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (bossEvent != null && player.level() != level()) bossEvent.removePlayer(player);
    }

    private void clearBossBar() {
        if (bossEvent == null) return;
        bossEvent.removeAllPlayers();
        bossEvent = null;
    }

    private boolean inLegacySetDead;

    @Override
    public void remove(net.minecraft.world.entity.Entity.RemovalReason reason) {
        if (!inLegacySetDead && LegacyHosts.runsSetDeadOnRemoval(this, legacy, reason)) {
            // the override's own super.setDead() removes the host (discard); then that removal is the one that counts
            inLegacySetDead = true;
            try {
                LegacyHosts.killedSetDead(legacy);
            } finally {
                inLegacySetDead = false;
            }
            if (isRemoved()) return;
        }
        clearBossBar();
        legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker.mcc$noteRemoved(legacy, level());
        super.remove(reason);
    }

    /** The server took the entity away: the game's client sets it removed without {@link #remove}, where the old one called {@code setDead()}. */
    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        if (legacy != null) LegacyHosts.killedSetDead(legacy);
    }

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
        return parts.get(this, () -> LegacyHosts.parts(legacy));
    }

    /**
     * The host whose legacy {@code onUpdate} is running on this thread. Its own motion writes (AI, leaps, its own movement code)
     * are routine: 1.7.10 sent such a mob's position only (velocity went out for {@code velocityChanged} and the tracker's own delta check),
     * so they do not force a velocity packet every tick ({@code Entity.mcc$velocityChanged}).
     *
     * <p>Keep only the innermost tick on each thread: a nested tick can push its caller, and the client and server tick concurrently.
     * Remove the entry on exit from the outermost tick so the thread cannot retain a mob or its world.
     */
    private static final ThreadLocal<LegacyMobHost> TICKING = new ThreadLocal<>();

    public static boolean mcc$inOwnTick(net.minecraft.world.entity.Entity e) {
        return e instanceof LegacyMobHost && TICKING.get() == e;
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
        var ticked = legacy;
        var outer = TICKING.get();
        TICKING.set(this);
        try {
            ticked.mcc$beginTick();
            tickLegacy(ticked);
        } finally {
            if (outer == null) TICKING.remove();
            else TICKING.set(outer);
        }
        parts.follow();
    }

    private void tickLegacy(Entity ticked) {
        try {
            legacy.onUpdate();
            // 1.7.10 called it from EntityLiving.onUpdate; the modern mob only keeps the lead
            if (!level().isClientSide() && legacy instanceof EntityLiving l) l.mcc$updateLeashedState();
            mcc$followEyes();
            failedTicks = 0;
            updateBossBar();
        } catch (RuntimeException | LinkageError e) {
            if (LegacyHosts.tickFailed(this, legacy.getClass(), e, ++failedTicks)) stopped = true;
        } finally {
            ticked.mcc$endTick();
        }
    }

    @Override
    protected net.minecraft.network.chat.Component getTypeName() {
        var name = LegacyHosts.displayName(getType());
        return name != null ? name : super.getTypeName();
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

    /** Before the game's own look at the slots, which {@code super.tick()} takes: the held item is the one slot a mod answers for here. */
    void reportEquipment() {
        if (!LegacyHosts.overrides(legacy.getClass(), "getHeldItem")) return;
        if (equipmentReports == null) equipmentReports = new org.kylebeep.legacyconnector.core.EquipmentReports();
        equipmentReports.look(this, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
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
        else l.onLivingUpdate();
    }

    @Override
    public void mcc$superAiStep() {
        super.aiStep();
    }

    /** Airborne speed: the legacy entity's {@code jumpMovementFactor} (the Travelling Trunk sets 0.04 while it hops after its owner). */
    @Override
    protected float getFlyingSpeed() {
        return legacy instanceof EntityLivingBase l ? l.mcc$airSpeed() : super.getFlyingSpeed();
    }

    @Override
    protected void customServerAiStep() {
        if (legacy instanceof EntityLivingBase l) {
            float before = zza;
            // the modern step has counted the idle time already; the legacy one does it itself (entityAge)
            setNoActionTime(getNoActionTime() - 1);
            l.mcc$serverAiStep();
            // the old AI drives the walk by writing moveForward itself (the Travelling Trunk, slimes, mods' own AI)
            if (zza != before) legacyDrivesForward = zza != 0.0F;
        }
    }

    /** The mob's own AI ran this helper in the AI step just over (1.7.10: 1 move, 2 look, 4 jump). */
    private boolean helperDone(int which) {
        return legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving l && l.mcc$helperDone(which);
    }

    /** The legacy AI wrote the forward input and relies on it staying: the move control that runs after the AI step would reset it. */
    private boolean legacyDrivesForward;

    /**
     * Modern move control, except that an idle one (nothing asked it to move) no longer zeroes the forward input the legacy AI set:
     * in 1.7.10 {@code moveForward} stayed until legacy code changed it, only decaying by 2% a tick.
     */
    private static final class LegacyMoveControl extends net.minecraft.world.entity.ai.control.MoveControl {
        private final LegacyMobHost host;

        LegacyMoveControl(LegacyMobHost host) {
            super(host);
            this.host = host;
        }

        @Override
        public void tick() {
            if (host.helperDone(1)) return;
            if (operation != Operation.WAIT) host.legacyDrivesForward = false;
            boolean keep = host.legacyDrivesForward;
            float zza = host.zza;
            super.tick();
            if (keep) host.zza = zza;
        }

        @Override
        protected float rotlerp(float from, float to, float most) {
            return super.rotlerp(from, to, org.kylebeep.legacyconnector.core.LegacyMobRules.walkingTurn(most));
        }
    }

    // ------------------------------------------------------------------ damage, death, drops

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (legacy == null) return super.hurt(source, amount);
        if (LegacyHookState.ownFireDamage(legacy, source, amount)) return false;
        boolean hit = legacy.attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
        // /kill: 1.7.10's command killed only its sender, so mods filter damage without expecting it; the modern command reaches every
        // entity through this damage type, which vanilla lets past invulnerability. A mob whose own filter refused it dies the vanilla way.
        if (!hit && isAlive() && !level().isClientSide() && source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            return super.hurt(source, amount);
        }
        return hit;
    }

    @Override
    public void lavaHurt() {
        if (!LegacyHookState.ownLavaDamage(legacy)) super.lavaHurt();
    }

    @Override
    public boolean mcc$superHurt(DamageSource source, float amount) {
        DamageSource before = hitBy;
        float beforeAmount = hitAmount;
        hitBy = source;
        hitAmount = amount;
        try {
            return super.hurt(source, amount);
        } finally {
            hitBy = before;
            hitAmount = beforeAmount;
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<Class<?>, Boolean> ARMOR_OVERRIDES = new java.util.concurrent.ConcurrentHashMap<>();

    /** True when the legacy class (or a legacy superclass) overrides getTotalArmorValue (func_70658_aO), 1.7.10's defence hook. */
    private boolean overridesTotalArmor() {
        if (!(legacy instanceof EntityLivingBase)) return false;
        return ARMOR_OVERRIDES.computeIfAbsent(legacy.getClass(), c -> {
            try {
                return Declared.publicOwner(c, "getTotalArmorValue") != EntityLivingBase.class;
            } catch (ReflectiveOperationException | LinkageError e) {
                return false;
            }
        });
    }

    @Override
    public int getArmorValue() {
        return overridesTotalArmor() ? ((EntityLivingBase) legacy).getTotalArmorValue() : WornArmour1710.points(this, super.getArmorValue());
    }

    /** True while the legacy getHeldItem runs: its own super call (the shim's, which reads the modern main hand) gets the stored stack. */
    private boolean heldLookup;

    /**
     * 1.7.10 mobs that compute their held item (Invasion's zombies return a sword picked by their tier from {@code getHeldItem}, with nothing
     * in the equipment array) show and report what the legacy method answers: the modern renderer, the equipment tracker and
     * {@code getMainHandItem} read the main hand here. The stored stack (and the saved NBT, which reads the array directly) is
     * left alone; a class that does not override getHeldItem is untouched. Runs on both sides, and each side answers what its own copy of the
     * mob holds: a mod that reloads its item from the watcher only once per client copy (Invasion: watcher 29 against its own mark) keeps the
     * old one there until the mob is tracked again, as on 1.7.10, whose equipment packet filled the array that getHeldItem override does not read.
     */
    @Override
    public net.minecraft.world.item.ItemStack getItemBySlot(net.minecraft.world.entity.EquipmentSlot slot) {
        net.minecraft.world.item.ItemStack own = super.getItemBySlot(slot);
        if (slot != net.minecraft.world.entity.EquipmentSlot.MAINHAND || heldLookup || !(legacy instanceof EntityLivingBase l)
                || !LegacyHosts.overrides(legacy.getClass(), "getHeldItem")) return own;
        heldLookup = true;
        try {
            net.minecraft.world.item.ItemStack held = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(l.getHeldItem());
            // the mod computed this item itself and its own damage already counts it: the modern equipment scan must not add the item's attribute modifiers (a sword's +damage) on top
            if (held.isEmpty() || held.getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY).modifiers().isEmpty()) return held;
            net.minecraft.world.item.ItemStack shown = held.copy();
            shown.set(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
            return shown;
        } catch (RuntimeException e) {
            return own;
        } finally {
            heldLookup = false;
        }
    }

    @Override
    public void mcc$superSwing() {
        updateSwingTime();
    }

    @Override
    public int mcc$superArmorValue() {
        return WornArmour1710.points(this, super.getArmorValue());
    }

    /** 1.7.10 applyArmorCalculations: damage * (25 - armour) / 25, replacing the 1.21 armour/toughness formula. */
    @Override
    protected float getDamageAfterArmorAbsorb(DamageSource source, float amount) {
        EntityLivingBase l = living();
        if (l != null && LegacyHosts.overrides(legacy.getClass(), "applyArmorCalculations", DAMAGE_PARAMS)) {
            return l.mcc$applyArmorCalculations(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
        }
        if (l == null) return super.getDamageAfterArmorAbsorb(source, amount);
        return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR) ? amount
                : org.kylebeep.legacyconnector.core.LegacyMobRules.afterArmour(amount, getArmorValue());
    }

    /** The container of the game's hit that the mod's damageEntity is handling now. */
    private net.neoforged.neoforge.common.damagesource.DamageContainer gameHit;

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        EntityLivingBase l = living();
        if (l == null) super.actuallyHurt(source, amount);
        else {
            var before = gameHit;
            gameHit = damageContainers.isEmpty() ? null : damageContainers.peek();
            try {
                l.mcc$damageEntity(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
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
        else l.onDeath(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source));
        if (isDeadOrDying() || isRemoved()) clearBossBar();
    }

    @Override
    public void mcc$superDie(DamageSource source) {
        super.die(source);
    }

    /** The modern rule lets no child drop anything; 1.7.10 asked the entity, and a monster's child does. */
    @Override
    protected boolean shouldDropLoot() {
        EntityLivingBase l = living();
        if (l == null) return super.shouldDropLoot();
        try {
            return l.mcc$canDropLoot();
        } catch (RuntimeException | LinkageError e) {
            return super.shouldDropLoot();
        }
    }

    /** 1.7.10 asked the same question before it gave experience. */
    @Override
    public boolean shouldDropExperience() {
        EntityLivingBase l = living();
        if (l == null) return super.shouldDropExperience();
        try {
            return l.mcc$canDropLoot();
        } catch (RuntimeException | LinkageError e) {
            return super.shouldDropExperience();
        }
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
        // Forge's onDeath: what the mob drops is collected on it and shown to the drop listeners before it enters the world
        l.captureDrops = true;
        l.capturedDrops.clear();
        try {
            l.mcc$dropLoot(recentlyHit, org.kylebeep.legacyconnector.v1_7_10.bridge.Drops1710.looting(source));
        } finally {
            dropLevel = null;
            dropSource = null;
            l.captureDrops = false;
            var collected = new java.util.ArrayList<>(l.capturedDrops);
            l.capturedDrops.clear();
            var game = captureDrops(); // the game's list, which its drop event shows
            for (var item : collected) {
                if (item == null) continue;
                if (game != null && item.mcc$entity() instanceof net.minecraft.world.entity.item.ItemEntity drop) game.add(drop);
                else legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(l).spawnEntityInWorld(item);
            }
        }
    }

    @Override
    public void mcc$superDropEquipment() {
        if (dropLevel != null) super.dropCustomDeathLoot(dropLevel, dropSource, dropRecentlyHit);
    }

    @Override
    protected int getBaseExperienceReward() {
        return legacy instanceof EntityLiving l ? l.mcc$experience() : super.getBaseExperienceReward();
    }

    @Override
    public void travel(net.minecraft.world.phys.Vec3 input) {
        // The server steers the Air Sled. Applying its velocity here would also move it past the interpolated position.
        if (level().isClientSide() && isAm2AirSled()) return;
        EntityLivingBase l = living();
        if (l == null || inTravel) {
            super.travel(input);
            return;
        }
        limbTouched = false;
        l.moveEntityWithHeading((float) input.x, (float) input.z);
        // a client copy whose override neither reached the base nor wrote the limb fields still walks from its position deltas
        if (!limbTouched && level().isClientSide()) calculateEntityAnimation(false);
    }

    private boolean inTravel;

    /** {@code moveEntityWithHeading} in water: 0.04 for a mob with the new AI, 0.02 for the others. */
    @Override
    public void moveRelative(float amount, net.minecraft.world.phys.Vec3 input) {
        super.moveRelative(inTravel && isInWater() ? org.kylebeep.legacyconnector.core.LegacyMobRules.paddle(amount, living() != null && living().isAIEnabled()) : amount, input);
    }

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

    /** Mobs sank in water four times as fast ({@link org.kylebeep.legacyconnector.core.LegacySwim#sunk}); in lava both games sink alike. */
    @Override
    public net.minecraft.world.phys.Vec3 getFluidFallingAdjustedMovement(double gravity, boolean falling, net.minecraft.world.phys.Vec3 motion) {
        if (living() == null || !isInWater()) return super.getFluidFallingAdjustedMovement(gravity, falling, motion);
        return new net.minecraft.world.phys.Vec3(motion.x, org.kylebeep.legacyconnector.core.LegacySwim.sunk(this, motion.y, gravity), motion.z);
    }

    /** A mob rose in a liquid by the same step whatever its navigation is ({@link org.kylebeep.legacyconnector.core.LegacySwim}). */
    @Override
    public void jumpInFluid(net.neoforged.neoforge.fluids.FluidType type) {
        if (living() == null) super.jumpInFluid(type);
        else org.kylebeep.legacyconnector.core.LegacySwim.rise(this, type);
    }

    /** The game's own jump: what {@code super.jump()} of a mod's class does. */
    public void mcc$jump() {
        super.jumpFromGround();
    }

    /** 1.7.10's {@code onLivingUpdate} called {@code jump()}: a mod's mob may jump its own way (higher, or not at all). */
    @Override
    public void jumpFromGround() {
        EntityLivingBase l = living();
        if (l != null && (LegacyHosts.overrides(legacy.getClass(), "jump") || legacy.mcc$answers("jump"))) EntityLivingBase.mcc$swapJump(l);
        else super.jumpFromGround();
    }

    /** A horse that jumps by itself does so like every mob; the game reads the attribute that is its strength when a rider makes it jump. */
    @Override
    protected float getJumpPower(float multiplier) {
        if (!(legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse)) return super.getJumpPower(multiplier);
        return 0.42F * multiplier * getBlockJumpFactor() + getJumpBoostPower();
    }

    @Override
    public void mcc$superTravel(float strafe, float forward) {
        inTravel = true;
        // modern travel accelerates with getSpeed(); legacy walking used getAIMoveSpeed() (0.1 on the old AI, where the
        // attribute is only the forward push: HBM's glyphids with speed 1.5 crossed 1.5 blocks per tick)
        EntityLivingBase l = living();
        float before = getSpeed();
        float walk = l == null ? before : l.getAIMoveSpeed();
        float zza = this.zza;
        if (walk != before) {
            setSpeed(walk);
            this.zza = zza;
        }
        try {
            super.travel(new net.minecraft.world.phys.Vec3(strafe, 0.0, forward));
        } finally {
            inTravel = false;
            if (walk != before) {
                setSpeed(before);
                this.zza = zza;
            }
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.IRangedAttackMob r) {
            r.attackEntityWithRangedAttack((EntityLivingBase) EntityBridge.wrap(target), power);
        }
    }

    @Override
    public void mcc$superSetTarget(LivingEntity target) {
        super.setTarget(target);
    }

    // ------------------------------------------------------------------ falling, the void, lightning, riding

    private final LegacyHookState hooks = new LegacyHookState();

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (legacy == null || hooks.inFall) return super.causeFallDamage(distance, multiplier, source);
        return hooks.fall(legacy, distance, multiplier, source);
    }

    @Override
    public void mcc$superFall(float distance) {
        hooks.superFall(distance, (d, m, s) -> super.causeFallDamage(d, m, s), damageSources().fall());
    }

    @Override
    public void checkBelowWorld() {
        if (legacy == null) super.checkBelowWorld();
        else if (org.kylebeep.legacyconnector.core.OldVoid.below(getY(), level().getMinBuildHeight())) onBelowWorld();
    }

    @Override
    protected void onBelowWorld() {
        if (legacy == null) super.onBelowWorld();
        else legacy.mcc$kill();
    }

    @Override
    public void mcc$superKill() {
        super.onBelowWorld();
    }

    @Override
    public void thunderHit(ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        if (legacy == null) super.thunderHit(level, bolt);
        else legacy.onStruckByLightning(LegacyHookState.wrapBolt(bolt));
    }

    @Override
    public void mcc$superThunderHit(ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        super.thunderHit(level, bolt);
    }

    @Override
    public net.minecraft.world.phys.Vec3 getVehicleAttachmentPoint(net.minecraft.world.entity.Entity vehicle) {
        return LegacyHookState.seat(legacy, this, vehicle, super.getVehicleAttachmentPoint(vehicle));
    }

    @Override
    protected void positionRider(net.minecraft.world.entity.Entity passenger, net.minecraft.world.entity.Entity.MoveFunction callback) {
        if (org.kylebeep.legacyconnector.core.host.PartRiding.place(this, passenger)) return;
        // always by the old rule: three quarters up the mount, where the modern seat is on its top; the old field knows the first rider only
        if (living() != null && passenger == getFirstPassenger()) legacy.updateRiderPosition();
        else super.positionRider(passenger, callback);
    }

    @Override
    public void mcc$superPositionRider(net.minecraft.world.entity.Entity passenger) {
        super.positionRider(passenger, net.minecraft.world.entity.Entity::setPos);
    }

    @Override
    public void rideTick() {
        if (legacy != null && (LegacyHosts.overrides(legacy.getClass(), "updateRidden") || legacy.mcc$answers("updateRidden"))) legacy.updateRidden();
        else super.rideTick();
    }

    @Override
    public void mcc$superRideTick() {
        super.rideTick();
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        // the legacy method records the target for mobs that walk there themselves and, unless overridden, comes back as mcc$superLerpTo
        if (legacy != null) legacy.setPositionAndRotation2(x, y + legacy.mcc$yShift(), z, yaw, pitch, steps);
        else super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    /**
     * Client: the server's velocity packet. 1.7.10 delivered it through setVelocity, which interpolating projectiles override
     * (they keep the packet's velocity next to the interpolated position and restore it on every position update).
     */
    @Override
    public void lerpMotion(double x, double y, double z) {
        if (legacy != null && LegacyHosts.overrides(legacy.getClass(), "setVelocity", double.class, double.class, double.class)) legacy.setVelocity(x, y, z);
        else super.lerpMotion(x, y, z);
    }

    @Override
    public void mcc$superLerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (legacy != null && LegacyHookState.customStepSound(legacy)) {
            legacy.mcc$playStepSound(pos.getX(), pos.getY(), pos.getZ(), org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(state));
        } else {
            super.playStepSound(pos, state);
        }
    }

    @Override
    public boolean isPushedByFluid() {
        if (legacy != null && LegacyHosts.overrides(legacy.getClass(), "isPushedByWater")) return legacy.isPushedByWater();
        return super.isPushedByFluid();
    }

    // ------------------------------------------------------------------ collisions, effects, kills

    private static final Class<?>[] DAMAGE_PARAMS = {legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class};
    // hooks asked every tick: one parameter array each (no varargs array per call)
    private static final Class<?>[] COLLIDE_PARAMS = {Entity.class};
    private static final Class<?>[] INT_PARAM = {int.class};
    private static final Class<?>[] FLOAT_PARAM = {float.class};
    private static final Class<?>[] POTION_PARAMS = {legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.class};

    @Override
    protected void doPush(net.minecraft.world.entity.Entity other) {
        EntityLivingBase l = living();
        if (l != null && (LegacyHosts.overrides(legacy.getClass(), "collideWithEntity", COLLIDE_PARAMS) || legacy.mcc$answers("collideWithEntity"))) l.mcc$collideWithEntity(EntityBridge.wrap(other));
        else super.doPush(other);
    }

    @Override
    public void mcc$superDoPush(net.minecraft.world.entity.Entity other) {
        super.doPush(other);
    }

    /** Another entity touches this one: a mod's own {@code applyEntityCollision} (a mob that explodes, shoves or cannot be moved) answers it. */
    @Override
    public void push(net.minecraft.world.entity.Entity other) {
        if (legacy != null && LegacyHosts.overrides(legacy.getClass(), "applyEntityCollision", legacyconnector.v1_7_10.net.minecraft.entity.Entity.class)) {
            var wrapped = EntityBridge.wrap(other);
            if (wrapped != null) legacy.applyEntityCollision(wrapped);
        } else {
            mcc$superPush(other);
        }
    }

    @Override
    public void mcc$superPush(net.minecraft.world.entity.Entity other) {
        org.kylebeep.legacyconnector.core.LegacyMobRules.collide(this, other, legacy == null ? 0.0F : legacy.entityCollisionReduction, false);
    }

    @Override
    protected float getDamageAfterMagicAbsorb(DamageSource source, float amount) {
        EntityLivingBase l = living();
        if (l != null && (LegacyHosts.overrides(legacy.getClass(), "applyPotionDamageCalculations", DAMAGE_PARAMS) || legacy.mcc$answers("applyPotionDamageCalculations"))) {
            return l.mcc$applyPotionDamageCalculations(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
        }
        return super.getDamageAfterMagicAbsorb(source, amount);
    }

    @Override
    public float mcc$superMagicAbsorb(DamageSource source, float amount) {
        return super.getDamageAfterMagicAbsorb(source, amount);
    }

    /**
     * Both were virtual: healing by an effect or a command, damage and loading all went through a mob's own {@code heal} and {@code setHealth} (a boss
     * that cannot be healed while it appears or limits what one hit takes, a mob that shows its damage from a value it keeps there).
     */
    @Override
    public void setHealth(float health) {
        EntityLivingBase l = living();
        if (l != null && LegacyHosts.overrides(legacy.getClass(), "setHealth", FLOAT_PARAM)) l.setHealth(health);
        else super.setHealth(health);
    }

    @Override
    public void mcc$superSetHealth(float health) {
        super.setHealth(health);
    }

    @Override
    public void heal(float amount) {
        EntityLivingBase l = living();
        if (l != null && LegacyHosts.overrides(legacy.getClass(), "heal", FLOAT_PARAM)) l.heal(amount);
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
        if (l != null && (LegacyHosts.overrides(legacy.getClass(), "decreaseAirSupply", INT_PARAM) || legacy.mcc$answers("decreaseAirSupply"))) return l.mcc$decreaseAirSupply(air);
        return super.decreaseAirSupply(air);
    }

    @Override
    public int mcc$superDecreaseAirSupply(int air) {
        return super.decreaseAirSupply(air);
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        EntityLivingBase l = living();
        if (l != null && type == net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value() && l.canBreatheUnderwater()) return false;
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
     * 1.7.10's {@code onDeathUpdate}: the experience comes in the twentieth tick, just before the body goes, not with the hit that kills. A mob whose own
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
        if (l != null && (LegacyHosts.overrides(legacy.getClass(), "onDeathUpdate") || legacy.mcc$answers("onDeathUpdate"))) l.mcc$onDeathUpdate();
        else gameTickDeath();
    }

    @Override
    public void mcc$superTickDeath() {
        gameTickDeath();
    }

    /** Set while the mob's own {@code addPotionEffect} runs: what reaches the game from there is no longer asked about. */
    private boolean givingEffect;

    /** 1.7.10: every effect came through {@code addPotionEffect}, where a mob may refuse it (a wither) or change it. */
    @Override
    public boolean addEffect(net.minecraft.world.effect.MobEffectInstance effect, net.minecraft.world.entity.Entity source) {
        EntityLivingBase l = living();
        if (l == null || givingEffect || level().isClientSide() || !(legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither)
                && !LegacyHosts.overrides(legacy.getClass(), "addPotionEffect", POTION_PARAMS)) return super.addEffect(effect, source);
        var wrapped = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(effect);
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

    /** 1.7.10's web called {@code setInWeb}, which spiders and withers leave empty. */
    @Override
    public void makeStuckInBlock(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.phys.Vec3 speed) {
        if (legacy == null || inWeb || !state.is(net.minecraft.world.level.block.Blocks.COBWEB)
                || !(legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither
                || legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySpider || LegacyHosts.overrides(legacy.getClass(), "setInWeb"))) {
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
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        EntityLivingBase l = living();
        if (l != null && (LegacyHosts.overrides(legacy.getClass(), "isPotionApplicable", POTION_PARAMS) || legacy.mcc$answers("isPotionApplicable"))) {
            var wrapped = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(effect);
            if (wrapped != null) return l.isPotionApplicable(wrapped);
        }
        return super.canBeAffected(effect);
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        boolean result = super.killedEntity(level, victim);
        if (legacy != null && EntityBridge.wrap(victim) instanceof EntityLivingBase v) legacy.onKillEntity(v);
        return result;
    }

    // 1.7.10's callbacks for an effect that started, changed or ended; the attribute changes the legacy base made are the modern base's

    @Override
    protected void onEffectAdded(net.minecraft.world.effect.MobEffectInstance effect, net.minecraft.world.entity.Entity source) {
        super.onEffectAdded(effect, source);
        var changed = effectFor("onNewPotionEffect", effect, POTION_PARAMS);
        if (changed != null) living().mcc$onNewPotionEffect(changed);
    }

    @Override
    protected void onEffectUpdated(net.minecraft.world.effect.MobEffectInstance effect, boolean forced, net.minecraft.world.entity.Entity source) {
        super.onEffectUpdated(effect, forced, source);
        var changed = effectFor("onChangedPotionEffect", effect, POTION_PARAMS[0], boolean.class);
        if (changed != null) living().mcc$onChangedPotionEffect(changed, forced);
    }

    @Override
    protected void onEffectRemoved(net.minecraft.world.effect.MobEffectInstance effect) {
        super.onEffectRemoved(effect);
        var changed = effectFor("onFinishedPotionEffect", effect, POTION_PARAMS);
        if (changed != null) living().mcc$onFinishedPotionEffect(changed);
    }

    /** The legacy view of an effect when the mod's class has the callback, else null. */
    private legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effectFor(String callback, net.minecraft.world.effect.MobEffectInstance effect, Class<?>... params) {
        return living() != null && LegacyHosts.overrides(legacy.getClass(), callback, params)
                ? legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(effect) : null;
    }

    /** The eat-grass goal finished: 1.7.10 {@code eatGrassBonus} (a sheep's fleece grows back). */
    @Override
    public void ate() {
        super.ate();
        if (legacy instanceof EntityLiving l) l.eatGrassBonus();
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected SoundEvent getSwimSound() {
        SoundEvent own = legacy != null && LegacyHosts.overrides(legacy.getClass(), "getSwimSound") ? SoundBridge.soundOrSilence(legacy.mcc$swimSound()) : null;
        return own != null ? own : super.getSwimSound();
    }

    @Override
    protected SoundEvent getSwimSplashSound() {
        SoundEvent own = splashSound();
        return own != null ? own : super.getSwimSplashSound();
    }

    /** 1.7.10 had one splash sound for slow and fast. */
    @Override
    protected SoundEvent getSwimHighSpeedSplashSound() {
        SoundEvent own = splashSound();
        return own != null ? own : super.getSwimHighSpeedSplashSound();
    }

    private SoundEvent splashSound() {
        return legacy != null && LegacyHosts.overrides(legacy.getClass(), "getSplashSound") ? SoundBridge.soundOrSilence(legacy.mcc$splashSound()) : null;
    }

    /**
     * The periodic idle sound (Mob.baseTick's timer, as 1.7.10's onEntityUpdate). Mods that override {@code playLivingSound}
     * (to pick among several sounds, play only in some states, or with their own volume and pitch) have theirs run.
     */
    @Override
    public void playAmbientSound() {
        if (legacy instanceof EntityLiving l && LegacyHookState.customLivingSound(l)) l.playLivingSound();
        else super.playAmbientSound();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy instanceof EntityLiving l ? SoundBridge.sound(l.mcc$livingSound()) : super.getAmbientSound();
    }

    /** 1.7.10 turned the body in {@code func_110146_f}, which mods override (a turret that keeps facing one way). */
    @Override
    protected float tickHeadTurn(float yaw, float movement) {
        EntityLivingBase l = living();
        if (l != null && LegacyHosts.overrides(l.getClass(), "func_110146_f", float.class, float.class)) return l.mcc$turnBody(yaw, movement);
        return super.tickHeadTurn(yaw, movement);
    }

    /** 1.7.10 {@code func_146067_o(damage)}: more than 4 is the big fall. A mod's null is silence. */
    @Override
    public Fallsounds getFallSounds() {
        EntityLivingBase l = living();
        if (l == null) return super.getFallSounds();
        SoundEvent small = SoundBridge.soundOrSilence(l.mcc$fallSound(4)), big = SoundBridge.soundOrSilence(l.mcc$fallSound(5));
        return new Fallsounds(small == null ? net.minecraft.sounds.SoundEvents.EMPTY : small, big == null ? net.minecraft.sounds.SoundEvents.EMPTY : big);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        EntityLivingBase l = living();
        return l != null ? SoundBridge.sound(l.mcc$hurtSound()) : super.getHurtSound(source);
    }

    @Override
    protected SoundEvent getDeathSound() {
        EntityLivingBase l = living();
        return l != null ? SoundBridge.sound(l.mcc$deathSound()) : super.getDeathSound();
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

    // ------------------------------------------------------------------ despawning, interaction, size

    /** The legacy spawn data of one spawn group, carried between its members through the modern group data. */
    private record Group(legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData data) implements net.minecraft.world.entity.SpawnGroupData {
    }

    /**
     * 1.7.10 ran {@code onSpawnWithEgg} for every mob the game itself spawned (natural spawns, spawners, eggs, /summon): that is
     * where a mod's mob gets its weapon, armour and variant (Advanced Lightsabers' ghosts came without their lightsabers). Only the
     * legacy spawn egg item called it.
     */
    @Override
    @SuppressWarnings("deprecation")
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
            net.minecraft.world.entity.MobSpawnType type, net.minecraft.world.entity.SpawnGroupData data) {
        net.minecraft.world.entity.SpawnGroupData modern = super.finalizeSpawn(level, difficulty, type, data instanceof Group ? null : data);
        if (!(legacy instanceof EntityLiving l)) return modern;
        // during chunk generation `level` is the generation region, not the entity's level
        boolean region = !(level instanceof ServerLevel);
        if (region) l.mcc$worldOverride = level;
        try {
            var group = l.onSpawnWithEgg(data instanceof Group g ? g.data() : null);
            return group == null ? modern : new Group(group);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("onSpawnWithEgg", legacy, e, null);
            return modern;
        } finally {
            if (region) l.mcc$worldOverride = null;
        }
    }

    @Override
    public boolean checkSpawnRules(net.minecraft.world.level.LevelAccessor level, net.minecraft.world.entity.MobSpawnType reason) {
        if (!(legacy instanceof EntityLiving l)) return super.checkSpawnRules(level, reason);
        // SpawnerAnimals.performWorldGenSpawning looked at the position only, never at getCanSpawnHere: the animals of a new chunk came on any solid ground
        if (reason == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION) return true;
        // During chunk generation `level` is the generation region, not the entity's level.
        boolean region = !(level instanceof ServerLevel);
        if (region) l.mcc$worldOverride = level;
        try {
            boolean allowed = l.getCanSpawnHere();
            // a spawner's mob was asked only getCanSpawnHere in 1.7.10 (collision included, or not: the mod's rule decides alone); the game asks
            // checkSpawnObstruction right after, which must not veto what the mod allowed (a worm spawned inside its buried spawner's rock)
            mcc$spawnerAllowed = reason == net.minecraft.world.entity.MobSpawnType.SPAWNER && allowed;
            return allowed;
        } catch (RuntimeException | LinkageError e) {
            // a rule that throws must not take the server tick with it: the mob does not spawn, noted once
            return org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("getCanSpawnHere", l, e, false);
        } finally {
            if (region) l.mcc$worldOverride = null;
        }
    }

    private boolean mcc$spawnerAllowed;

    /**
     * A mob on a {@code waterCreature} spawn list spawns IN water: the game's rule that no liquid touches the new mob's box
     * ({@code Mob.checkSpawnObstruction}) rejected every position of the ocean (Aquatic Abyss' fish never spawned naturally). Its own
     * {@code getCanSpawnHere} decides about liquids, as in 1.7.10.
     */
    @Override
    public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        if (mcc$spawnerAllowed) {
            mcc$spawnerAllowed = false;
            return true;
        }
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.listedInWater(legacy.getClass())) {
            return level.isUnobstructed(this);
        }
        return super.checkSpawnObstruction(level);
    }

    /**
     * Despawning goes through the legacy {@code despawnEntity}: a boss that overrides it with nothing (as 1.7.10's dragon did) is
     * never removed for being far from the players, one that calls super gets the game's rules.
     */
    @Override
    public void checkDespawn() {
        if (!(legacy instanceof EntityLiving l) || level().isClientSide) {
            super.checkDespawn();
            return;
        }
        try {
            l.mcc$despawnEntity();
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
        if (legacy == null || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        // the animal first, then the game's own saddle or dye in the hand: the modern items do not know a mod's pig and sheep
        return org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse.run(legacy, level(), () -> legacy.interactFirst(wrap(player))
                || legacy instanceof EntityLivingBase l && AnimalItems1710.interact(player.getItemInHand(hand), wrap(player), l)) ? InteractionResult.sidedSuccess(level().isClientSide()) : InteractionResult.PASS;
    }

    @Override
    public void playerTouch(Player player) {
        if (legacy != null) legacy.onCollideWithPlayer(wrap(player));
    }

    /** Forge 1.7.10 {@code shouldDismountInWater}: a living mount lets its rider go under water. */
    @Override
    public boolean dismountsUnderwater() {
        if (legacy == null) return super.dismountsUnderwater();
        var rider = getFirstPassenger();
        return legacy.shouldDismountInWater(rider == null ? null : EntityBridge.wrap(rider));
    }

    /** Forge 1.7.10 {@code shouldRiderSit}: stand-on vehicles (OreSpawn's Hoverboard) say false, and the renderers ask the vehicle. */
    @Override
    public boolean shouldRiderSit() {
        return legacy == null || legacy.shouldRiderSit();
    }

    @Override
    public boolean isPickable() {
        return legacy == null ? super.isPickable() : legacy.canBeCollidedWith();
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
    public boolean fudgePositionAfterSizeChange(EntityDimensions previous) {
        // AM2 temporarily expands the Air Sled's hitbox upward for movement clearance while keeping its base in place.
        return !isAm2AirSled() && super.fudgePositionAfterSizeChange(previous);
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
        if (legacy != null && !unread.write(tag)) {
            // a throwing writeEntityToNBT must not fail the chunk save: the last good legacy keys are saved instead
            lastGoodNbt = org.kylebeep.legacyconnector.core.NbtSaveGuard.guardInPlace(tag, lastGoodNbt, () -> {
                legacy.mcc$writeEntityToNBT(new NBTTagCompound(tag));
                legacy.mcc$saveExtended(new NBTTagCompound(tag));
            }, legacy, net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(getType()), blockPosition().toShortString());
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return super.shouldBeSaved() && LegacyHosts.legacyKeeps(this);
    }

    private final org.kylebeep.legacyconnector.core.UnreadEntityNbt unread = new org.kylebeep.legacyconnector.core.UnreadEntityNbt();

    /** The legacy keys of this entity's last successful save (see NbtSaveGuard). */
    private CompoundTag lastGoodNbt;

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        readDropChances(tag);
        CompoundTag own = legacy == null ? null : LegacyHosts.ownData(tag, full -> {
            legacy.mcc$writeEntityToNBT(new NBTTagCompound(full));
            legacy.mcc$saveExtended(new NBTTagCompound(full));
        });
        if (own != null) {
            unread.read(own, saved -> {
                legacy.mcc$readEntityFromNBT(new NBTTagCompound(saved));
                legacy.mcc$loadExtended(new NBTTagCompound(saved));
            }, e -> LegacyHosts.nbtFailure(this, "reading", e));
        }
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        LegacySpawnData.write(this, legacy, buf);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        Entity read = LegacySpawnData.read(this, legacy, buf);
        if (legacy == null && read != null) {
            legacy = read;
            EntityBridge.bind(legacy, this);
        }
    }

    // ------------------------------------------------------------------ Entity hooks the modern movement, collision and attack code reaches

    /** 1.7.10 {@code canTriggerWalking}: false means no step sounds, no trampling and no step events. */
    @Override
    protected net.minecraft.world.entity.Entity.MovementEmission getMovementEmission() {
        if (legacy != null && !legacy.mcc$canTriggerWalking()) return net.minecraft.world.entity.Entity.MovementEmission.NONE;
        return super.getMovementEmission();
    }

    /** 1.7.10 {@code updateFallState}, called by moveEntity on every move. */
    @Override
    protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        if (legacy == null || hooks.inFallState || !LegacyHookState.customFallState(legacy)) superCheckFallDamage(y, onGround, state, pos);
        else hooks.fallState(legacy, y, onGround, state, pos);
    }

    /** Set for the one question {@code LivingEntity.checkFallDamage} opens with, whether it still has to look for water. */
    private boolean waterLooked;

    /** The old {@code updateFallState} asked {@code handleWaterMovement} of a mob that is not in water; the modern one looks for water itself, past the mod's method. */
    private void superCheckFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        if (!super.isInWater()) {
            Boolean water = askWater();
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

    @Override
    public void mcc$superFallState(double y, boolean onGround) {
        hooks.superFallState(y, onGround, this::superCheckFallDamage, this);
    }

    /** 1.7.10 {@code getCollisionBorderSize}: the margin the crosshair finds the entity in around its box, a tenth of a block unless a mod says otherwise. */
    @Override
    public float getPickRadius() {
        return legacy != null ? legacy.getCollisionBorderSize() : super.getPickRadius();
    }

    /** 1.7.10 {@code canAttackWithItem} and {@code hitByEntity}: a player's melee attack that this entity swallows. */
    @Override
    public boolean skipAttackInteraction(net.minecraft.world.entity.Entity attacker) {
        if (legacy != null && LegacyHookState.skipAttack(legacy, attacker)) return true;
        return super.skipAttackInteraction(attacker);
    }

    /** 1.7.10 {@code getBoundingBox}: a box other entities collide with makes this entity solid. */
    @Override
    public boolean canBeCollidedWith() {
        if (legacy != null && LegacyHookState.solid(legacy)) return true;
        return super.canBeCollidedWith();
    }

    /** 1.7.10 {@code getCollisionBox(other)}: the box this entity collides with when it touches {@code other}. */
    @Override
    public boolean canCollideWith(net.minecraft.world.entity.Entity other) {
        if (legacy != null && LegacyHookState.collidesWith(legacy, other) && !isPassengerOfSameVehicle(other)) return true;
        return super.canCollideWith(other);
    }

    /** 1.7.10 {@code pushOutOfBlocks}, which items, orbs and players called to get out of a block. */
    @Override
    protected void moveTowardsClosestSpace(double x, double y, double z) {
        if (legacy != null && !hooks.inPushOut && LegacyHookState.customPushOut(legacy)) hooks.pushOut(legacy, x, y, z);
        else super.moveTowardsClosestSpace(x, y, z);
    }

    @Override
    public void mcc$superPushOut(double x, double y, double z) {
        hooks.superPushOut(() -> super.moveTowardsClosestSpace(x, y, z));
    }

    /** 1.7.10 {@code isOnLadder}. */
    @Override
    public boolean onClimbable() {
        if (legacy != null && !hooks.inLadder && LegacyHookState.customLadder(legacy)) return hooks.ladder(legacy);
        return super.onClimbable();
    }

    @Override
    public boolean mcc$superOnClimbable() {
        return super.onClimbable();
    }

    /**
     * Entity events from World.setEntityState (hearts of breeding, taming smoke, a mod's own animation ids): the legacy object sees them first, then
     * the modern ones (hurt flash, death) run.
     */
    @Override
    public void handleEntityEvent(byte id) {
        if (legacy != null && level().isClientSide()) {
            try {
                legacy.handleHealthUpdate(id);
            } catch (RuntimeException | LinkageError ignored) {
                // an event handler must not break the packet that carried it
            }
        }
        super.handleEntityEvent(id);
    }

    /** 1.7.10 {@code getMaxSpawnedInChunk}: the biggest spawn pack of this mob. */
    @Override
    public int getMaxSpawnClusterSize() {
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving l) return l.getMaxSpawnedInChunk();
        return super.getMaxSpawnClusterSize();
    }

    /** 1.7.10 {@code isMovementBlocked}: the mob stands still (held, frozen) while it says so. */
    @Override
    protected boolean isImmobile() {
        if (legacy instanceof EntityLivingBase l && (LegacyHosts.overrides(legacy.getClass(), "isMovementBlocked") || legacy.mcc$answers("isMovementBlocked"))) return l.mcc$isMovementBlocked();
        return super.isImmobile();
    }

    // ------------------------------------------------------------------ hooks only a mod's own override answers (HostForwards1710)

    @Override
    public boolean shouldBlockExplode(net.minecraft.world.level.Explosion explosion, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, float power) {
        Boolean own = HostForwards1710.explosionDestroys(legacy, explosion, pos, state, power);
        return own != null ? own : super.shouldBlockExplode(explosion, level, pos, state, power);
    }

    @Override
    public float getBlockExplosionResistance(net.minecraft.world.level.Explosion explosion, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.material.FluidState fluid, float resistance) {
        Float own = HostForwards1710.explosionResistance(legacy, explosion, pos, state);
        return own != null ? own : super.getBlockExplosionResistance(explosion, level, pos, state, fluid, resistance);
    }

    /** {@code canRenderOnFire}: whether flames are drawn on the entity. */
    @Override
    public boolean displayFireAnimation() {
        Boolean flames = HostForwards1710.rendersOnFire(legacy);
        return flames != null ? flames : super.displayFireAnimation();
    }

    /** {@code doBlockCollisions}: the blocks the entity stands in; a mod's own method answers in place of the modern one. */
    @Override
    protected void checkInsideBlocks() {
        if (!HostForwards1710.blockCollisions(legacy)) super.checkInsideBlocks();
    }

    /** {@code shouldSetPosAfterLoading}: whether the position is set again after the mod's own data was read. */
    @Override
    protected boolean repositionEntityAfterLoad() {
        Boolean again = HostForwards1710.setsPosAfterLoading(legacy);
        return again != null ? again : super.repositionEntityAfterLoad();
    }

    /** Forge's {@code canRiderInteract}: a rider may hit and use things around it. */
    @Override
    public boolean canRiderInteract() {
        Boolean interact = HostForwards1710.riderInteract(legacy);
        return interact != null ? interact : super.canRiderInteract();
    }

    /** {@code getMaxSafePointTries}: how deep a drop the mob's paths take. */
    @Override
    public int getMaxFallDistance() {
        Integer height = HostForwards1710.maxFall(legacy);
        return height != null ? height : super.getMaxFallDistance();
    }

    /** {@code setRevengeTarget}: a mod refuses, redirects or notes who hurt the mob; its call of super stores the attacker. */
    @Override
    public void setLastHurtByMob(LivingEntity attacker) {
        if (!HostForwards1710.revenge(legacy, attacker)) super.setLastHurtByMob(attacker);
    }

    @Override
    public void mcc$superLastHurtByMob(LivingEntity attacker) {
        super.setLastHurtByMob(attacker);
    }

    /** A mod's {@code collideWithNearbyEntities} runs in place of the modern pushing (most switch it off); 1.7.10 called it on the server only. */
    @Override
    protected void pushEntities() {
        if (level() != null && level().isClientSide() && HostForwards1710.pushesItself(legacy)) return;
        if (!HostForwards1710.pushesEntities(legacy)) super.pushEntities();
    }

    /** {@code allowLeashing}: whether a lead can be put on the mob. */
    @Override
    public boolean canBeLeashed() {
        Boolean leash = HostForwards1710.leashable(legacy);
        return leash != null ? leash : super.canBeLeashed();
    }

    /** Set while the game looks at the fluids around an entity whose {@code handleWaterMovement} the mod has: water's push and splash are then the mod's. */
    private boolean waterAnswered;
    /** Set while the old method runs: only water carries the entity along then, the other fluids do when the game looks at them. */
    private boolean waterAsked;

    private Boolean askWater() {
        waterAsked = true;
        try {
            return HostForwards1710.inWater(legacy, this::splash);
        } finally {
            waterAsked = false;
        }
    }

    private void splash() {
        if (!firstTick) doWaterSplashEffect();
    }

    /** A mod's {@code handleLavaMovement}: whether the entity is in lava (it burns, swims and jumps there by it). */
    @Override
    public boolean isInLava() {
        Boolean lava = HostForwards1710.inLava(legacy);
        return lava != null ? lava : super.isInLava();
    }

    /** A mod's {@code handleWaterMovement}: whether the entity is in water (a fish or ghost that never is, a boat that floats); it does its own pushing. */
    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() {
        boolean fluid = mcc$updateWater();
        if (!Boolean.FALSE.equals(HostForwards1710.inLava(legacy))) return fluid;
        // jumping looks at the height of the fluid, not at isInLava: one that is not in lava hops off its ground instead of swimming up
        forgeFluidTypeHeight.removeDouble(net.neoforged.neoforge.common.NeoForgeMod.LAVA_TYPE.value());
        return wasTouchingWater || isInFluidType();
    }

    private boolean mcc$updateWater() {
        Boolean water = askWater();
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
        boolean water = org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.isWaterType(type);
        return !(water ? waterAnswered : waterAsked) && super.isPushedByFluid(type);
    }

    @Override
    protected void doWaterSplashEffect() {
        if (!waterAnswered) super.doWaterSplashEffect();
    }

    private boolean inTeam;
    private final org.kylebeep.legacyconnector.core.entity.NamedTeams.Named namedTeam = new org.kylebeep.legacyconnector.core.entity.NamedTeams.Named();

    /** {@code getTeam}: a mod's own answer; a tamed animal is of its owner's team. */
    @Override
    public net.minecraft.world.scores.PlayerTeam getTeam() {
        if (inTeam || !(legacy instanceof EntityLivingBase l) || !LegacyHosts.overrides(l.getClass(), "getTeam") && !l.mcc$answers("getTeam")) return super.getTeam();
        inTeam = true;
        try {
            var team = l.getTeam();
            if (team == null) return null;
            return team instanceof legacyconnector.v1_7_10.net.minecraft.scoreboard.ScorePlayerTeam t
                    ? org.kylebeep.legacyconnector.core.entity.NamedTeams.answered(this, namedTeam, t.mcc$modern()) : super.getTeam();
        } finally {
            inTeam = false;
        }
    }

    @Override
    public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return super.isInvulnerableTo(source)
                || !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && HostForwards1710.invulnerable(legacy);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSq) {
        Boolean own = HostForwards1710.inRenderRange(legacy, distanceSq);
        return own != null ? own : super.shouldRenderAtSqrDistance(distanceSq);
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        Boolean own = HostForwards1710.ignoresTriggers(legacy);
        return own != null ? own : super.isIgnoringBlockTriggers();
    }

    @Override
    public boolean isInvisibleTo(net.minecraft.world.entity.player.Player viewer) {
        Boolean own = HostForwards1710.invisibleTo(legacy, viewer);
        return own != null ? own : super.isInvisibleTo(viewer);
    }

    /** The hit being taken: its push asks the mob's {@code knockBack}, other pushes (a sprinting player's extra one) never did. */
    @javax.annotation.Nullable
    private DamageSource hitBy;
    private float hitAmount;

    @Override
    public void knockback(double strength, double x, double z) {
        if (hitBy != null && HostForwards1710.knockBack(legacy, hitBy.getEntity(), hitAmount, x, z)) return;
        if (living() == null) super.knockback(strength, x, z);
        else if (hitBy != null) mcc$knockBack(strength, x, z);
        else org.kylebeep.legacyconnector.core.LegacyKnockback.shove(this, strength, x, z);
    }

    /** The game's own {@code knockBack}: what a blow, a mod's call or a mod class's {@code super.knockBack} does. */
    public void mcc$knockBack(double strength, double x, double z) {
        org.kylebeep.legacyconnector.core.LegacyKnockback.knock(this, strength, x, z, true);
    }

    /** 1.7.10's {@code moveEntity} of a mod's class. */
    @Override
    public void move(net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 by) {
        if (!HostForwards1710.moved(legacy, by)) super.move(type, by);
    }

    /** 1.7.10's {@code updatePotionEffects} of a mod's class. */
    @Override
    protected void tickEffects() {
        if (!HostForwards1710.potionEffects(legacy)) super.tickEffects();
    }

    @Override
    public void mcc$superTickEffects() {
        super.tickEffects();
    }
}
