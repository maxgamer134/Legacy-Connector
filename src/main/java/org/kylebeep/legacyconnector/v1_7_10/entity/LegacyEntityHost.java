package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** Host of a non-living legacy entity (projectiles, orbs, special items, ...). */
public class LegacyEntityHost extends net.minecraft.world.entity.Entity implements LegacyHost, IEntityWithComplexSpawn {
    static final EntityDataAccessor<CompoundTag> WATCHER = SynchedEntityData.defineId(LegacyEntityHost.class, EntityDataSerializers.COMPOUND_TAG);

    private Entity legacy;
    private float width = -1.0F;
    private float height = -1.0F;
    /** The legacy entity gave a size of its own, 0 x 0 too. No start value: the game asks for the dimensions before this class is constructed. */
    private boolean ownSize;

    public LegacyEntityHost(EntityType<? extends LegacyEntityHost> type, Level level, Entity adopted) {
        super(type, level);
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
        return LegacyHosts.customPick(legacy) ? LegacyHosts.pick(legacy) : super.getPickResult();
    }

    @Override
    public float maxUpStep() {
        return legacy != null ? legacy.mcc$localStepHeight() : super.maxUpStep();
    }

    @Override
    public Entity mcc$legacy() {
        return legacy;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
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

    private boolean notifyingDead;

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
        legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker.mcc$noteRemoved(legacy, level());
        super.remove(reason);
        if (level() != null && level().isClientSide()) notifyClientRemoved();
    }

    /** The server took the entity away: the game's client sets it removed without {@link #remove}, where the old one called {@code setDead()}. */
    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        notifyClientRemoved();
    }

    /** 1.7.10's WorldClient.removeEntityFromWorld called entity.setDead(), where entities stop looping sounds and client helpers. */
    void notifyClientRemoved() {
        if (legacy == null || notifyingDead) return;
        notifyingDead = true;
        try {
            legacy.setDead();
        } catch (RuntimeException | LinkageError ignored) {
        } finally {
            notifyingDead = false;
        }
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
        return parts.get(this, () -> LegacyHosts.parts(legacy));
    }

    @Override
    public void tick() {
        if (legacy == null) {
            if (!level().isClientSide()) discard();
            return;
        }
        if (stopped) return;
        // 1.7.10 removed a hook whose angler was gone (EntityFishHook.onUpdate); a mod's own onUpdate reads the angler without a check
        if (!level().isClientSide() && LegacyHookState.anglerless(legacy)) {
            discard();
            return;
        }
        var ticked = legacy;
        ticked.mcc$beginTick();
        try {
            legacy.onUpdate();
            failedTicks = 0;
        } catch (RuntimeException | LinkageError e) {
            if (LegacyHosts.tickFailed(this, legacy.getClass(), e, ++failedTicks)) stopped = true;
        } finally {
            ticked.mcc$endTick();
        }
        parts.follow();
    }

    private int failedTicks;
    /** Every tick failed: no more in this session ({@link org.kylebeep.legacyconnector.core.StoppedTicks}). */
    private boolean stopped;

    private static final ThreadLocal<Boolean> NAMING = ThreadLocal.withInitial(() -> false);

    @Override
    protected net.minecraft.network.chat.Component getTypeName() {
        var name = LegacyHosts.displayName(getType());
        if (name != null) return name;
        // an entity no mod registered under a name (a visual trail spawned straight into the world): the legacy name or class, not the shared type's raw key
        if (legacy != null) {
            // the shim's default getCommandSenderName asks this entity for its name again: answer the class on that re-entry (a StackOverflowError otherwise)
            String own = null;
            if (!NAMING.get()) {
                NAMING.set(true);
                try { own = legacy.getCommandSenderName(); } catch (RuntimeException ignored) { } finally { NAMING.set(false); }
            }
            if (own != null && !own.isBlank() && !own.startsWith("entity.")) return net.minecraft.network.chat.Component.literal(own);
            return net.minecraft.network.chat.Component.literal(org.kylebeep.legacyconnector.core.NameMappings.readableName(legacy.getClass().getSimpleName()));
        }
        return super.getTypeName();
    }

    @Override
    public void mcc$superTick() {
        super.tick();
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

    // ------------------------------------------------------------------ damage and interaction

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (legacy == null || LegacyHookState.ownFireDamage(legacy, source, amount)) return false;
        return legacy.attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
    }

    @Override
    public void lavaHurt() {
        if (!LegacyHookState.ownLavaDamage(legacy)) super.lavaHurt();
    }

    @Override
    public boolean mcc$superHurt(DamageSource source, float amount) {
        return super.hurt(source, amount);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (legacy == null || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        var p = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) EntityBridge.wrap(player);
        return org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse.run(legacy, level(), () -> legacy.interactFirst(p)) ? InteractionResult.sidedSuccess(level().isClientSide()) : InteractionResult.PASS;
    }

    /** Entity events from World.setEntityState (a TNT cart priming on the client); modern non-living entities have none of their own. */
    @Override
    public void handleEntityEvent(byte id) {
        if (legacy != null) legacy.handleHealthUpdate(id);
        else super.handleEntityEvent(id);
    }

    /** Legacy carts push and are pushed by their own rule (EntityMinecart.applyEntityCollision), and so does an entity whose class has one. */
    @Override
    public void push(net.minecraft.world.entity.Entity other) {
        if (legacy != null && (legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart
                || LegacyHosts.overrides(legacy.getClass(), "applyEntityCollision", legacyconnector.v1_7_10.net.minecraft.entity.Entity.class))) {
            var wrapped = EntityBridge.wrap(other);
            if (wrapped != null) legacy.applyEntityCollision(wrapped);
        } else {
            super.push(other);
        }
    }

    @Override
    public void mcc$superPush(net.minecraft.world.entity.Entity other) {
        org.kylebeep.legacyconnector.core.LegacyMobRules.collide(this, other, legacy == null ? 0.0F : legacy.entityCollisionReduction, false);
    }

    @Override
    public void playerTouch(Player player) {
        if (legacy != null) legacy.onCollideWithPlayer((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) EntityBridge.wrap(player));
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

    /**
     * 1.7.10 asks {@code canBeCollidedWith} and nothing else: false in Entity itself (iChunUtil's trails are never a target), true for the game's own
     * fireball, which a mod's mob shoots without ever registering it (The Mists of RioV's Demon Angel) and the player hits back.
     */
    @Override
    public boolean isPickable() {
        return legacy != null && legacy.canBeCollidedWith();
    }

    @Override
    public boolean isAttackable() {
        return isPickable() && super.isAttackable();
    }

    /**
     * A legacy entity class the client cannot construct (no {@code (World)} constructor, as the mod's own update and render hook entities have) was
     * never tracked in 1.4.7 either: only registered mod entities were sent. Sending it made the client fail to build it and log an error per spawn
     * (Xycraft's multiblock hooks). An unregistered subclass of a vanilla entity was sent as that vanilla entity (a mod's fireball without a
     * {@code (World)} constructor), so a fallback type is sent when the client can build the class or such a superclass, and only for classes the old
     * tracker knew ({@link LegacyHosts#sentToClients}).
     */
    @Override
    public boolean broadcastToPlayer(net.minecraft.server.level.ServerPlayer player) {
        return (legacy == null || (LegacyHosts.isFallback(getType())
                ? LegacyHosts.sentToClients(legacy.getClass()) && LegacyHosts.clientClass(legacy.getClass()) != null : SPAWNABLE.get(legacy.getClass())))
                && super.broadcastToPlayer(player);
    }

    private static final ClassValue<Boolean> SPAWNABLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> cls) {
            try {
                Declared.constructor(cls, legacyconnector.v1_7_10.net.minecraft.world.World.class);
                return true;
            } catch (NoSuchMethodException e) {
                return false;
            }
        }
    };

    @Override
    public boolean isPushable() {
        return legacy != null && legacy.canBePushed();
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
    public void thunderHit(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        if (legacy == null) super.thunderHit(level, bolt);
        else legacy.onStruckByLightning(LegacyHookState.wrapBolt(bolt));
    }

    @Override
    public void mcc$superThunderHit(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        super.thunderHit(level, bolt);
    }

    @Override
    public net.minecraft.world.phys.Vec3 getVehicleAttachmentPoint(net.minecraft.world.entity.Entity vehicle) {
        return LegacyHookState.seat(legacy, this, vehicle, super.getVehicleAttachmentPoint(vehicle));
    }

    @Override
    protected void positionRider(net.minecraft.world.entity.Entity passenger, net.minecraft.world.entity.Entity.MoveFunction callback) {
        if (org.kylebeep.legacyconnector.core.host.PartRiding.place(this, passenger)) return;
        if (legacy != null && LegacyHookState.customRider(legacy)) legacy.updateRiderPosition();
        else super.positionRider(passenger, callback);
    }

    @Override
    public void mcc$superPositionRider(net.minecraft.world.entity.Entity passenger) {
        super.positionRider(passenger, net.minecraft.world.entity.Entity::setPos);
    }

    @Override
    public void rideTick() {
        if (legacy != null && LegacyHosts.overrides(legacy.getClass(), "updateRidden")) legacy.updateRidden();
        else super.rideTick();
    }

    @Override
    public void mcc$superRideTick() {
        super.rideTick();
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (legacy != null && LegacyHookState.customLerp(legacy)) legacy.setPositionAndRotation2(x, y + legacy.mcc$yShift(), z, yaw, pitch, steps);
        else super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    /**
     * Client: the server's velocity packet. 1.7.10 delivered it through setVelocity, which interpolating projectiles override
     * (they keep the packet's velocity next to the interpolated position and restore it on every position update).
     */
    @Override
    public void lerpMotion(double x, double y, double z) {
        if (legacy != null && (legacy.mcc$answers("setVelocity") || LegacyHosts.overrides(legacy.getClass(), "setVelocity", double.class, double.class, double.class))) legacy.setVelocity(x, y, z);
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

    // ------------------------------------------------------------------ size

    @Override
    public void mcc$setSize(float width, float height) {
        if (width == this.width && height == this.height) return;
        this.width = width;
        this.height = height;
        ownSize = width >= 0 && height >= 0;
        refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return ownSize ? EntityDimensions.scalable(width, height) : super.getDimensions(pose);
    }

    // ------------------------------------------------------------------ saving and spawn data

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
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
    protected void addAdditionalSaveData(CompoundTag tag) {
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
        if (legacy == null || hooks.inFallState || !LegacyHookState.customFallState(legacy)) super.checkFallDamage(y, onGround, state, pos);
        else hooks.fallState(legacy, y, onGround, state, pos);
    }

    @Override
    public void mcc$superFallState(double y, boolean onGround) {
        hooks.superFallState(y, onGround, (yy, g, s, p) -> super.checkFallDamage(yy, g, s, p), this);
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

    /** {@code getSplashSound}: the sound of falling into water. */
    @Override
    protected net.minecraft.sounds.SoundEvent getSwimSplashSound() {
        var own = HostForwards1710.splashSound(legacy);
        return own != null ? own : super.getSwimSplashSound();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getSwimHighSpeedSplashSound() {
        var own = HostForwards1710.splashSound(legacy);
        return own != null ? own : super.getSwimHighSpeedSplashSound();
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

    @Override
    public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type) {
        boolean water = org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.isWaterType(type);
        return !(water ? waterAnswered : waterAsked) && super.isPushedByFluid(type);
    }

    @Override
    protected void doWaterSplashEffect() {
        if (!waterAnswered) super.doWaterSplashEffect();
    }

    @Override
    public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return super.isInvulnerableTo(source)
                || !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && HostForwards1710.invulnerable(legacy);
    }

    /** A lead ends at a mod's own knot, in the middle of its block, where it does at the game's (0.2 above that one, which stands 0.375 up). */
    @Override
    public net.minecraft.world.phys.Vec3 getRopeHoldPosition(float partialTicks) {
        return legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLeashKnot ? getPosition(partialTicks).add(0.0D, 0.075D, 0.0D)
                : super.getRopeHoldPosition(partialTicks);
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

    /** 1.7.10's {@code moveEntity} of a mod's class. */
    @Override
    public void move(net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 by) {
        if (!HostForwards1710.moved(legacy, by)) super.move(type, by);
    }
}
