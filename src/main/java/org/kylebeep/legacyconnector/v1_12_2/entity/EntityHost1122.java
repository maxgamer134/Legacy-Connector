package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLeashKnot;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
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
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** Host of a non-living 1.12.2 entity (projectiles, orbs, special items, vehicles, ...). */
public class EntityHost1122 extends net.minecraft.world.entity.Entity implements Host1122, IEntityWithComplexSpawn {
    static final EntityDataAccessor<CompoundTag> DATA = SynchedEntityData.defineId(EntityHost1122.class, EntityDataSerializers.COMPOUND_TAG);

    private Entity legacy;
    private float width = -1.0F;
    private float height = -1.0F;
    /** The legacy entity gave a size of its own, 0 x 0 too. No start value: the game asks for the dimensions before this class is constructed. */
    private boolean ownSize;
    private int failedTicks;
    /** Every tick failed: no more in this session ({@link org.kylebeep.legacyconnector.core.StoppedTicks}). */
    private boolean stopped;
    private final HookState1122 hooks = new HookState1122();

    public EntityHost1122(EntityType<? extends EntityHost1122> type, Level level, Entity adopted) {
        super(type, level);
        if (adopted != null) {
            legacy = adopted;
        } else {
            Class<?> cls = Hosts1122.classFor(type);
            if (cls != null) legacy = Hosts1122.construct(cls, this, level);
        }
        if (legacy != null) EntityBridge1122.bind(legacy, this);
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

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (accessor == DATA && legacy != null && level().isClientSide()) DataSync1122.apply(legacy, entityData.get(DATA));
    }

    private void syncData() {
        if (legacy == null || level().isClientSide()) return;
        CompoundTag changed = DataSync1122.changed(legacy);
        if (changed != null) entityData.set(DATA, changed);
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
        if (stopped) return;
        if (BlockedUpdates1122.blocks(this, legacy)) return;
        var ticking = legacy;
        ticking.mcc$beginTick();
        try {
            legacy.onUpdate();
            HostForwards1122.pushedByStands(this, legacy);
            failedTicks = 0;
            unread.works();
        } catch (RuntimeException | LinkageError e) {
            if (Hosts1122.tickFailed(this, legacy.getClass(), e, ++failedTicks)) stopped = true;
        } finally {
            ticking.mcc$endTick();
        }
        parts.follow();
        syncData();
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

    @Override
    protected net.minecraft.network.chat.Component getTypeName() {
        var name = Hosts1122.displayName(getType());
        return name != null ? name : super.getTypeName();
    }

    // ------------------------------------------------------------------ damage and interaction

    @Override
    public boolean skipAttackInteraction(net.minecraft.world.entity.Entity attacker) {
        return legacy != null ? legacy.hitByEntity(EntityBridge1122.wrap(attacker)) : super.skipAttackInteraction(attacker);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (legacy == null || HookState1122.ownFireDamage(legacy, source, amount)) return false;
        return legacy.attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source), amount);
    }

    @Override
    public void lavaHurt() {
        if (!HookState1122.ownLavaDamage(legacy)) super.lavaHurt();
    }

    @Override
    public boolean mcc$superHurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) return false;
        markHurt();
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (legacy == null) return InteractionResult.PASS;
        return HookState1122.interact(legacy, player, hand, level().isClientSide());
    }

    @Override
    public InteractionResult interactAt(Player player, net.minecraft.world.phys.Vec3 vec, InteractionHand hand) {
        if (legacy == null) return InteractionResult.PASS;
        return HookState1122.interactAt(legacy, player, vec, hand);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (legacy != null) legacy.handleStatusUpdate(id);
        else super.handleEntityEvent(id);
    }

    @Override
    public void mcc$superHandleEntityEvent(byte id) {
        super.handleEntityEvent(id);
    }

    @Override
    public void push(net.minecraft.world.entity.Entity other) {
        if (legacy != null && (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat
                || Hosts1122.answers(legacy.getClass(), "applyEntityCollision", Entity.class))) {
            var wrapped = EntityBridge1122.wrap(other);
            if (wrapped != null) legacy.applyEntityCollision(wrapped);
        } else {
            super.push(other);
        }
    }

    @Override
    public void mcc$superPush(net.minecraft.world.entity.Entity other) {
        org.kylebeep.legacyconnector.core.LegacyMobRules.collide(this, other, legacy == null ? 0.0F : legacy.entityCollisionReduction, true);
    }

    @Override
    public void playerTouch(Player player) {
        if (legacy != null && EntityBridge1122.wrap(player) instanceof EntityPlayer p) legacy.onCollideWithPlayer(p);
    }

    /** 1.12.2 {@code getCollisionBorderSize}: how far beyond its box the crosshair still finds the entity (a fireball: one block). */
    @Override
    public float getPickRadius() {
        return legacy != null && Hosts1122.answers(legacy.getClass(), "getCollisionBorderSize") ? legacy.getCollisionBorderSize() : super.getPickRadius();
    }

    @Override
    public boolean isPickable() {
        return legacy != null && legacy.canBeCollidedWith();
    }

    @Override
    public boolean isPushable() {
        return legacy != null && legacy.canBePushed();
    }

    @Override
    public boolean displayFireAnimation() {
        return legacy != null ? legacy.canRenderOnFire() : super.displayFireAnimation();
    }

    @Override
    public boolean canBeCollidedWith() {
        // a mod's boat inherits the 1.12 boat's solid hull
        if (legacy != null && (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat
                || Hosts1122.overrides(legacy.getClass(), "getCollisionBoundingBox"))) {
            return legacy.getCollisionBoundingBox() != null;
        }
        return super.canBeCollidedWith();
    }

    /** A boat's first passenger steers it (the client of a steering player moves the boat); a mod's vehicle names its own steering rider. */
    @Override
    public net.minecraft.world.entity.LivingEntity getControllingPassenger() {
        return HostForwards1122.controller(legacy, mcc$superControllingPassenger());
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
    public float rotate(net.minecraft.world.level.block.Rotation rotation) {
        return legacy == null ? super.rotate(rotation) : legacy.getRotatedYaw(legacyconnector.v1_12_2.net.minecraft.util.Rotation.valueOf(rotation.name()));
    }

    @Override
    public float mirror(net.minecraft.world.level.block.Mirror mirror) {
        return legacy == null ? super.mirror(mirror) : legacy.getMirroredYaw(legacyconnector.v1_12_2.net.minecraft.util.Mirror.valueOf(mirror.name()));
    }

    @Override
    public void thunderHit(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        if (legacy == null) super.thunderHit(level, bolt);
        else legacy.onStruckByLightning(HookState1122.wrapBolt(bolt));
    }

    @Override
    public void mcc$superThunderHit(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        super.thunderHit(level, bolt);
    }

    @Override
    protected void positionRider(net.minecraft.world.entity.Entity passenger, net.minecraft.world.entity.Entity.MoveFunction callback) {
        if (org.kylebeep.legacyconnector.core.host.PartRiding.place(this, passenger)) return;
        if (legacy != null && (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat || HookState1122.customRider(legacy))) legacy.updatePassenger(EntityBridge1122.wrap(passenger));
        else super.positionRider(passenger, callback);
    }

    @Override
    public void mcc$superPositionRider(net.minecraft.world.entity.Entity passenger) {
        super.positionRider(passenger, net.minecraft.world.entity.Entity::setPos);
    }

    @Override
    public void rideTick() {
        if (legacy != null && Hosts1122.overrides(legacy.getClass(), "updateRidden")) legacy.updateRidden();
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
        if (legacy != null && (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFireworkRocket
                || legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderEye
                || Hosts1122.overrides(legacy.getClass(), "setVelocity", double.class, double.class, double.class))) legacy.setVelocity(x, y, z);
        else super.lerpMotion(x, y, z);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (legacy != null && (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat || HookState1122.customLerp(legacy))) {
            legacy.setPositionAndRotationDirect(x, y, z, yaw, pitch, steps, false);
        } else super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    /** Where a boat is on its way to: a packet that only turns it leaves that alone. */
    @Override
    public double lerpTargetX() {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat boat ? boat.mcc$bound(0, super.lerpTargetX()) : super.lerpTargetX();
    }

    @Override
    public double lerpTargetY() {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat boat ? boat.mcc$bound(1, super.lerpTargetY()) : super.lerpTargetY();
    }

    @Override
    public double lerpTargetZ() {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat boat ? boat.mcc$bound(2, super.lerpTargetZ()) : super.lerpTargetZ();
    }

    @Override
    public float lerpTargetYRot() {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat boat ? (float) boat.mcc$bound(3, super.lerpTargetYRot()) : super.lerpTargetYRot();
    }

    @Override
    public float lerpTargetXRot() {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat boat ? (float) boat.mcc$bound(4, super.lerpTargetXRot()) : super.lerpTargetXRot();
    }

    @Override
    public void mcc$superLerpMotion(double x, double y, double z) {
        super.lerpMotion(x, y, z);
    }

    @Override
    public net.minecraft.world.item.ItemStack mcc$superPickResult() {
        return super.getPickResult();
    }

    @Override
    public net.minecraft.world.entity.LivingEntity mcc$superControllingPassenger() {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat
                && getFirstPassenger() instanceof net.minecraft.world.entity.LivingEntity rider) {
            return rider;
        }
        return super.getControllingPassenger();
    }

    @Override
    public void mcc$superLerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    public boolean isPushedByFluid() {
        if (legacy != null && Hosts1122.overrides(legacy.getClass(), "isPushedByWater")) return legacy.isPushedByWater();
        return super.isPushedByFluid();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        if (legacy != null && Hosts1122.answers(legacy.getClass(), "isInRangeToRenderDist", double.class)) return legacy.isInRangeToRenderDist(distance);
        return super.shouldRenderAtSqrDistance(distance);
    }

    // ------------------------------------------------------------------ a mod's own leash knot

    /** The game moves the host itself (a command, a packet): a knot goes to the middle of the block then as well. */
    @Override
    public void setPos(double x, double y, double z) {
        if (legacy instanceof EntityLeashKnot) super.setPos(EntityLeashKnot.mcc$middle(x), EntityLeashKnot.mcc$middle(y), EntityLeashKnot.mcc$middle(z));
        else super.setPos(x, y, z);
    }

    @Override
    protected net.minecraft.world.phys.AABB makeBoundingBox() {
        if (legacy instanceof EntityLeashKnot) return EntityLeashKnot.mcc$box(getX(), getY(), getZ()).mcc$modern();
        var hung = legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityHanging h ? h.mcc$hungAt(getX(), getY(), getZ()) : null;
        return hung != null ? hung.mcc$modern() : super.makeBoundingBox();
    }

    /** Where the game's own knot holds a lead: that one stands 0.375 up in its block, this one in the middle. */
    @Override
    public net.minecraft.world.phys.Vec3 getRopeHoldPosition(float partialTicks) {
        return legacy instanceof EntityLeashKnot ? getPosition(partialTicks).add(0.0D, 0.075D, 0.0D) : super.getRopeHoldPosition(partialTicks);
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
        if (legacy == null) return;
        unread.read(tag, legacy.mcc$halfMade, saved -> {
            CompoundTag data = org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.entity(saved, legacy);
            legacy.mcc$loadExtended(new NBTTagCompound(data));
            legacy.mcc$readEntityFromNBT(new NBTTagCompound(data));
            legacy.mcc$readCaps(new NBTTagCompound(data));
        }, e -> Hosts1122.nbtFailure(this, "reading", e));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (legacy == null || unread.write(tag)) return;
        // a throwing writeEntityToNBT must not fail the chunk save: the last good legacy keys are saved instead
        lastGoodNbt = org.kylebeep.legacyconnector.core.NbtSaveGuard.guardInPlace(tag, lastGoodNbt, () -> {
            legacy.mcc$saveExtended(new NBTTagCompound(tag));
            legacy.mcc$writeEntityToNBT(new NBTTagCompound(tag));
            legacy.mcc$writeCaps(new NBTTagCompound(tag));
        }, legacy, net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(getType()), blockPosition().toShortString());
        org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122.stamp(tag, legacy);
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
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        SpawnData1122.write(this, legacy, buf);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        Entity read = SpawnData1122.read(this, legacy, buf);
        if (legacy == null && read != null) {
            legacy = read;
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
        if (legacy == null || hooks.inFallState || !HookState1122.customFallState(legacy)) super.checkFallDamage(y, onGround, state, pos);
        else hooks.fallState(legacy, y, onGround, state, pos);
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
        return super.getPickResult();
    }

    /** 1.12 {@code onKillCommand} (the /kill command): {@code setDead()} unless the mod does something else there. */
    @Override
    public void kill() {
        if (!Hosts1122.killCommand(legacy)) super.kill();
    }

    private boolean inLegacySetDead;

    /** Killed by something of the modern game: the mod's {@code setDead()} runs first, and mostly removes the entity itself. */
    @Override
    public void remove(net.minecraft.world.entity.Entity.RemovalReason reason) {
        if (reason == RemovalReason.KILLED && !inLegacySetDead && !isRemoved() && legacy != null) {
            inLegacySetDead = true;
            try {
                Hosts1122.setDead(legacy);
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

    // ------------------------------------------------------------------ hooks only a mod's own override answers (HostForwards1122)

    /** {@code getSplashSound}: the sound of falling into water. */
    @Override
    protected net.minecraft.sounds.SoundEvent getSwimSplashSound() {
        var own = HostForwards1122.splashSound(legacy);
        return own != null ? own : super.getSwimSplashSound();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getSwimHighSpeedSplashSound() {
        var own = HostForwards1122.splashSound(legacy);
        return own != null ? own : super.getSwimHighSpeedSplashSound();
    }

    /** Set while the game looks at the fluids around an entity whose {@code handleWaterMovement} the mod has: water's push and splash are then the mod's. */
    private boolean waterAnswered;

    private void splash() {
        if (!firstTick) doWaterSplashEffect();
    }

    /** A mod's {@code handleWaterMovement}: whether the entity is in water (a fish or ghost that never is, a boat that floats); it does its own pushing. */
    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() {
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

    @Override
    public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type) {
        return (!waterAnswered || !org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.isWaterType(type)) && super.isPushedByFluid(type);
    }

    @Override
    protected void doWaterSplashEffect() {
        if (!waterAnswered) super.doWaterSplashEffect();
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        Boolean own = HostForwards1122.ignoresTriggers(legacy);
        return own != null ? own : super.isIgnoringBlockTriggers();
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
}
