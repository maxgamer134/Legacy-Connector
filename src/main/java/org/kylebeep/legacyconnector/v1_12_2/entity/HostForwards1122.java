package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * Methods of a 1.12.2 entity that the game asked it and that the hosts forward when the mod's class declares them: being added to and
 * removed from the world, taking, adding and removing riders, riders interacting and being thrown off under water, invulnerability to a
 * damage source and a living entity's blocked movement. A null answer means "not overridden": the host keeps the modern behaviour. Adding and
 * removing riders call back into the modern method from the legacy default; the guards send that call to the modern one.
 */
public final class HostForwards1122 {
    private static final ThreadLocal<Boolean> IN_ADD = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> IN_REMOVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private HostForwards1122() {}

    private static boolean declares(Entity legacy, String name, Class<?>... params) {
        return legacy != null && Hosts1122.overrides(legacy.getClass(), name, params);
    }

    /** The mod's class or the old game's class of that kind has its own answer. */
    private static boolean answers(Entity legacy, String name, Class<?>... params) {
        return legacy != null && Hosts1122.answers(legacy.getClass(), name, params);
    }

    private static Object run(Entity legacy, String what, java.util.function.Supplier<Object> call) {
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            Hosts1122.failed(legacy.getClass(), what, e);
            return null;
        }
    }

    /** {@code doBlockCollisions}: true when the mod's method ran in place of the modern one. */
    public static boolean blockCollisions(Entity legacy) {
        return declares(legacy, "doBlockCollisions") && run(legacy, "doBlockCollisions", () -> {
            legacy.mcc$doBlockCollisions();
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code onInsideBlock}, asked for each block the entity stands in, after the block's own answer. */
    public static void insideBlock(Entity legacy, net.minecraft.world.level.block.state.BlockState state) {
        if (declares(legacy, "onInsideBlock", legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class)) run(legacy, "onInsideBlock", () -> {
            legacy.mcc$onInsideBlock(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state));
            return Boolean.TRUE;
        });
    }

    /** {@code applyOrientationToEntity}: true when the vehicle took the rider's turn (a boat's own keeps the rider within 105 degrees of the bow). */
    public static boolean riderTurned(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        Entity rider = legacy == null ? null : EntityBridge1122.wrap(passenger);
        return rider != null && run(legacy, "applyOrientationToEntity", () -> {
            legacy.applyOrientationToEntity(rider);
            return Boolean.TRUE;
        }) != null;
    }

    /** Forge 1.12.2's {@code onAddedToWorld}, after the modern entity joined its level. */
    public static void added(Entity legacy) {
        if (declares(legacy, "onAddedToWorld")) run(legacy, "onAddedToWorld", () -> {
            legacy.onAddedToWorld();
            return null;
        });
    }

    /** Forge 1.12.2's {@code onRemovedFromWorld}, after the modern entity left its level. */
    public static void removed(Entity legacy) {
        if (org.kylebeep.legacyconnector.core.LevelMoves.visiting(legacy.mcc$modern())) return;
        if (declares(legacy, "onRemovedFromWorld")) run(legacy, "onRemovedFromWorld", () -> {
            legacy.onRemovedFromWorld();
            return null;
        });
    }

    /** {@code canFitPassenger}: how many riders the entity takes (a two-seat vehicle). */
    public static Boolean canFit(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (legacy == null || !Hosts1122.answers(legacy.getClass(), "canFitPassenger", Entity.class)) return null;
        Entity rider = EntityBridge1122.wrap(passenger);
        return rider == null ? null : (Boolean) run(legacy, "canFitPassenger", () -> legacy.mcc$canFitPassenger(rider));
    }

    /** {@code canBeRidden(vehicle)}, asked of the rider when it mounts: whether it may ride that vehicle (the modern {@code canRide}). */
    public static Boolean canRide(Entity legacy, net.minecraft.world.entity.Entity vehicle) {
        if (!declares(legacy, "canBeRidden", Entity.class)) {
            // the wither and the dragon ride nothing, and neither does a mod's mob built on them
            return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityWither
                    || legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon ? Boolean.FALSE : null;
        }
        Entity mount = vehicle == null ? null : EntityBridge1122.wrap(vehicle);
        return (Boolean) run(legacy, "canBeRidden", () -> legacy.mcc$canBeRidden(mount));
    }

    /** The entity whose old default {@code isOnSameTeam} asks the modern game: its host answers that one question without the mod's class. */
    private static final ThreadLocal<Entity> OLD_DEFAULT = new ThreadLocal<>();

    /** What the old default asks the modern game, whoever called it: a mod's code, or the mod's override through super. */
    public static boolean alliedByTheGame(Entity legacy, net.minecraft.world.entity.Entity other) {
        Entity before = OLD_DEFAULT.get();
        OLD_DEFAULT.set(legacy);
        try {
            return legacy.mcc$entity.isAlliedTo(other);
        } finally {
            if (before == null) OLD_DEFAULT.remove();
            else OLD_DEFAULT.set(before);
        }
    }

    /** {@code Entity.isOnSameTeam(other)} of a mod's class; null for the modern answer, which the old default asks for itself. */
    public static Boolean allied(Entity legacy, net.minecraft.world.entity.Entity other) {
        if (legacy == null || other == null) return null;
        if (OLD_DEFAULT.get() == legacy) {
            OLD_DEFAULT.remove(); // that question alone
            return null;
        }
        if (!Hosts1122.answers(legacy.getClass(), "isOnSameTeam", Entity.class)) return null;
        Entity wrapped = EntityBridge1122.wrap(other);
        return wrapped == null ? null : (Boolean) run(legacy, "isOnSameTeam", () -> legacy.isOnSameTeam(wrapped));
    }

    /**
     * {@code EntityLiving.canBeLeashedTo(player)}, asked when a player uses a lead on the entity; null when neither the class nor the mob it extends overrides it
     * (the modern check then stands).
     */
    public static Boolean leashableBy(Entity legacy, net.minecraft.world.entity.player.Player player) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving living)
                || !Hosts1122.answers(legacy.getClass(), "canBeLeashedTo", legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class)) return null;
        if (!(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer holder)) return null;
        return (Boolean) run(legacy, "canBeLeashedTo", () -> living.canBeLeashedTo(holder));
    }

    /** {@code addPassenger}: true when the mod's method took the rider (its default adds it through the modern method). */
    public static boolean addPassenger(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (IN_ADD.get() || !declares(legacy, "addPassenger", Entity.class)) return false;
        Entity rider = EntityBridge1122.wrap(passenger);
        if (rider == null) return false;
        IN_ADD.set(Boolean.TRUE);
        try {
            return run(legacy, "addPassenger", () -> {
                legacy.mcc$addPassenger(rider);
                return Boolean.TRUE;
            }) != null;
        } finally {
            IN_ADD.set(Boolean.FALSE);
        }
    }

    /** {@code removePassenger}: true when the mod's method handled it. */
    public static boolean removePassenger(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (IN_REMOVE.get() || !declares(legacy, "removePassenger", Entity.class)) return false;
        Entity rider = EntityBridge1122.wrap(passenger);
        if (rider == null) return false;
        IN_REMOVE.set(Boolean.TRUE);
        try {
            return run(legacy, "removePassenger", () -> {
                legacy.mcc$removePassenger(rider);
                return Boolean.TRUE;
            }) != null;
        } finally {
            IN_REMOVE.set(Boolean.FALSE);
        }
    }

    /**
     * A rider that no longer rides {@code host} but is still among its riders after the mod's {@code removePassenger} ran (an override that does not call
     * the default). The game follows both directions; such a rider that is mounted later makes an endless circle.
     */
    public static boolean leftOver(net.minecraft.world.entity.Entity host, net.minecraft.world.entity.Entity passenger) {
        return passenger.getVehicle() != host && host.hasPassenger(passenger);
    }

    /**
     * Where a rider that answers {@code getYOffset} itself sits on {@code vehicle}: 1.12.2 put its feet at the vehicle's y plus the vehicle's mounted offset
     * plus the rider's own offset, whatever the vehicle was (a kite worn by a player sits at the player's feet). The game takes this point off the seat.
     *
     * <p>On a player this holds for every rider: 1.12.2 had it at three quarters of his height, around his eyes, where each of his blows hit it; the game puts
     * it on top of his head, and a player cannot aim at his own rider there.
     */
    public static net.minecraft.world.phys.Vec3 seat(Entity legacy, net.minecraft.world.entity.Entity host, net.minecraft.world.entity.Entity vehicle,
            net.minecraft.world.phys.Vec3 modern) {
        if (legacy == null || vehicle == null || !(vehicle instanceof net.minecraft.world.entity.player.Player) && !declares(legacy, "getYOffset")) return modern;
        Entity mount = EntityBridge1122.wrap(vehicle);
        if (mount == null) return modern;
        Object y = run(legacy, "getYOffset", () -> mount.getMountedYOffset() + legacy.getYOffset());
        return y == null ? modern : new net.minecraft.world.phys.Vec3(modern.x, vehicle.getPassengerRidingPosition(host).y - vehicle.getY() - (Double) y, modern.z);
    }

    /** Whether the modern removePassenger runs because the mod's own method called its default. */
    public static boolean removing() {
        return IN_REMOVE.get();
    }

    /** {@code shouldSetPosAfterLoading}: true but for the hanging entities, which place themselves while they read their data; null leaves it to the game. */
    public static Boolean setsPosAfterLoading(Entity legacy) {
        return legacy == null ? null : (Boolean) run(legacy, "shouldSetPosAfterLoading", legacy::mcc$setsPosAfterLoading);
    }

    /** Forge's {@code canRiderInteract}: a rider may hit and use things around it. */
    public static Boolean riderInteract(Entity legacy) {
        return declares(legacy, "canRiderInteract") ? (Boolean) run(legacy, "canRiderInteract", legacy::canRiderInteract) : null;
    }

    /** {@code shouldRiderSit}: whether the rider is drawn sitting. */
    public static Boolean riderSits(Entity legacy) {
        return declares(legacy, "shouldRiderSit") ? (Boolean) run(legacy, "shouldRiderSit", legacy::shouldRiderSit) : null;
    }

    /** {@code shouldDismountInWater(rider)}: whether the rider is thrown off under water. */
    public static Boolean dismountsUnderwater(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (legacy == null) return null;
        // the default: living mounts let the rider go
        if (!declares(legacy, "shouldDismountInWater", Entity.class)) return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
        Entity rider = passenger == null ? null : EntityBridge1122.wrap(passenger);
        return (Boolean) run(legacy, "shouldDismountInWater", () -> legacy.mcc$shouldDismountInWater(rider));
    }

    /** {@code isEntityInvulnerable(source)}. */
    public static boolean invulnerable(Entity legacy, net.minecraft.world.damagesource.DamageSource source) {
        if (!declares(legacy, "isEntityInvulnerable", legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class)) return false;
        var legacySource = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source);
        return legacySource != null && Boolean.TRUE.equals(run(legacy, "isEntityInvulnerable", () -> legacy.isEntityInvulnerable(legacySource)));
    }

    /** {@code isMovementBlocked} of a living entity (growing, stuck, ridden). */
    public static Boolean movementBlocked(Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !declares(legacy, "isMovementBlocked")) return null;
        return (Boolean) run(legacy, "isMovementBlocked", living::mcc$isMovementBlocked);
    }

    /**
     * The hooks below are answered by the legacy defaults through the modern method (canBeAttackedWithItem asks isAttackable, ...): a mod's
     * override that calls its super method comes back here, and is then sent to the modern method instead of round again.
     */
    private static final ThreadLocal<java.util.ArrayList<Object>> ACTIVE = ThreadLocal.withInitial(java.util.ArrayList::new);

    private static Object guarded(Entity legacy, String what, java.util.function.Supplier<Object> call) {
        var active = ACTIVE.get();
        for (int i = 0; i < active.size(); i += 2) if (active.get(i) == legacy && active.get(i + 1) == what) return null;
        active.add(legacy);
        active.add(what);
        try {
            return run(legacy, what, call);
        } finally {
            active.remove(active.size() - 1);
            active.remove(active.size() - 1);
        }
    }

    /** {@code isInLava}: whether the entity is in lava. */
    public static Boolean inLava(Entity legacy) {
        return declares(legacy, "isInLava") ? (Boolean) guarded(legacy, "isInLava", legacy::isInLava) : null;
    }

    /** The shim's classes that light themselves (magma cube, blaze, wither, fireball, orb...): what a mod's subclass inherits. */
    private static final ClassValue<Boolean> LIT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            Class<?> c = type;
            while (c != null && !c.getName().startsWith("legacyconnector.")) c = c.getSuperclass();
            try {
                return c != null && org.kylebeep.legacyconnector.util.Declared.publicOwner(c, "getBrightnessForRender") != Entity.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    /**
     * {@code getBrightnessForRender} of an entity whose class (the mod's, or the old game's below it) lights itself: the light the old render manager drew it
     * with, full when it burns. The packing (sky &lt;&lt; 20 | block &lt;&lt; 4) is the modern one. Null: the light where it stands.
     */
    public static Integer brightness(Entity legacy) {
        if (legacy == null || !declares(legacy, "getBrightnessForRender") && !LIT.get(legacy.getClass())) return null;
        return (Integer) guarded(legacy, "getBrightnessForRender", () -> legacy.isBurning() ? 15728880 : legacy.getBrightnessForRender());
    }

    /** {@code canBeAttackedWithItem}: whether a player's hit reaches the entity (the modern {@code isAttackable}). */
    public static Boolean attackable(Entity legacy) {
        return answers(legacy, "canBeAttackedWithItem") ? (Boolean) guarded(legacy, "canBeAttackedWithItem", legacy::canBeAttackedWithItem) : null;
    }

    /**
     * An armour stand pushes the rideable carts at it ({@code EntityArmorStand.collideWithNearbyEntities}, half a block at most). The modern stand looks for
     * the game's own carts only, so a mod's cart asks the stands; the push is the cart's own {@code applyEntityCollision}.
     */
    static void pushedByStands(net.minecraft.world.entity.Entity host, Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart cart) || !cart.canBeRidden()) return;
        for (var stand : host.level().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, host.getBoundingBox())) {
            if (stand.distanceToSqr(host) > 0.2D) continue;
            var pusher = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(stand);
            if (pusher != null) legacy.applyEntityCollision(pusher);
        }
    }

    /** {@code isImmuneToExplosions}: explosions neither hurt nor push the entity (the modern {@code ignoreExplosion}). */
    public static Boolean immuneToExplosions(Entity legacy) {
        return answers(legacy, "isImmuneToExplosions") ? (Boolean) guarded(legacy, "isImmuneToExplosions", legacy::isImmuneToExplosions) : null;
    }

    /**
     * {@code canExplosionDestroyBlock}: the exploding entity may spare a block (the modern {@code shouldBlockExplode}); the mod gets the
     * legacy view of the modern explosion.
     */
    public static Boolean explosionDestroys(Entity legacy, net.minecraft.world.level.Explosion explosion, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, float power) {
        if (!answers(legacy, "canExplosionDestroyBlock", legacyconnector.v1_12_2.net.minecraft.world.Explosion.class, legacyconnector.v1_12_2.net.minecraft.world.World.class,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class, float.class)) return null;
        var old = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
        if (old == null) return null;
        var view = legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(legacy.getEntityWorld(), legacy, explosion);
        return (Boolean) guarded(legacy, "canExplosionDestroyBlock",
                () -> legacy.canExplosionDestroyBlock(view, legacy.getEntityWorld(), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), old, power));
    }

    /** {@code getExplosionResistance}: the exploding entity's resistance of a block (the modern {@code getBlockExplosionResistance}; same units). */
    public static Float explosionResistance(Entity legacy, net.minecraft.world.level.Explosion explosion, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {
        if (!answers(legacy, "getExplosionResistance", legacyconnector.v1_12_2.net.minecraft.world.Explosion.class, legacyconnector.v1_12_2.net.minecraft.world.World.class,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class)) return null;
        var old = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
        if (old == null) return null;
        var view = legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(legacy.getEntityWorld(), legacy, explosion);
        return (Float) guarded(legacy, "getExplosionResistance",
                () -> legacy.getExplosionResistance(view, legacy.getEntityWorld(), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), old));
    }

    /** Whether the legacy class answers {@code canPassengerSteer} itself (1.12.2's travel ran on the server whatever it answered). */
    public static boolean ownSteering(Entity legacy) {
        return declares(legacy, "canPassengerSteer");
    }

    /**
     * Whether a rider named by {@code getControllingPassenger} moves the mount. 1.12.2 let a player do that only while the mob's {@code canBeSteered} said yes (a mount
     * that follows food on a stick, a saddle, a tame animal); the mob walked by itself otherwise. The game's own mounts name no controlling rider then.
     */
    public static boolean steers(Entity legacy, net.minecraft.world.entity.LivingEntity rider) {
        if (!(rider instanceof net.minecraft.world.entity.player.Player) || !(legacy instanceof EntityLiving mob) || ownSteering(legacy)) return true;
        return !Boolean.FALSE.equals(guarded(legacy, "canBeSteered", mob::canBeSteered));
    }

    /** {@code canPassengerSteer}: this side moves the entity (its rider steers it here); the modern {@code isControlledByLocalInstance}. */
    public static Boolean steeredHere(Entity legacy) {
        return declares(legacy, "canPassengerSteer") ? (Boolean) guarded(legacy, "canPassengerSteer", legacy::canPassengerSteer) : null;
    }

    /** {@code isEntityEqual(other)}: a part of a multi-part entity counts as the entity (the modern {@code is}); true or null. */
    public static boolean sameEntity(Entity legacy, net.minecraft.world.entity.Entity other) {
        if (other == null || !declares(legacy, "isEntityEqual", Entity.class)) return false;
        Entity wrapped = EntityBridge1122.wrap(other);
        return wrapped != null && Boolean.TRUE.equals(guarded(legacy, "isEntityEqual", () -> legacy.isEntityEqual(wrapped)));
    }

    /** {@code getIsInvulnerable}: the entity's own invulnerable flag (the modern {@code isInvulnerable}). */
    public static Boolean invulnerableFlag(Entity legacy) {
        return declares(legacy, "getIsInvulnerable") ? (Boolean) guarded(legacy, "getIsInvulnerable", legacy::getIsInvulnerable) : null;
    }

    /** {@code getPushReaction}: what a piston does to the entity (the modern {@code getPistonPushReaction}). */
    public static net.minecraft.world.level.material.PushReaction pushReaction(Entity legacy) {
        if (!answers(legacy, "getPushReaction")) return null;
        Object r = guarded(legacy, "getPushReaction", legacy::getPushReaction);
        if (!(r instanceof Enum<?> e)) return null;
        try {
            return net.minecraft.world.level.material.PushReaction.valueOf(e.name());
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /**
     * {@code getCollisionBox(other)}: a box of {@code other} this entity bumps into although {@code other} is not solid by itself (boats
     * and carts against pushable entities); the modern {@code canCollideWith}.
     */
    public static boolean collidesWith(Entity legacy, net.minecraft.world.entity.Entity other) {
        // the layer's own boats and carts answer as the game's did; the rest of its classes have no such box
        boolean vehicle = legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart
                || legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat;
        if (other == null || !vehicle && !declares(legacy, "getCollisionBox", Entity.class)) return false;
        Entity view = EntityBridge1122.wrap(other);
        return view != null && guarded(legacy, "getCollisionBox", () -> legacy.getCollisionBox(view)) != null;
    }

    /** {@code canDropLoot} of a living entity (the modern {@code shouldDropLoot} and {@code shouldDropExperience}): no child, unless the mod's class says so. */
    public static Boolean dropsLoot(Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living)) return null;
        return (Boolean) guarded(legacy, "canDropLoot", living::mcc$canDropLoot);
    }

    /** {@code isPreventingPlayerRest} of a hostile mob: yes unless the mod's class says otherwise, a zombie pigman only while it is angry. */
    public static boolean keepsAwake(Entity legacy, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer sleeper) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob mob)) return false;
        if (mob instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityPigZombie pigman
                && !declares(legacy, "isPreventingPlayerRest", legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class)) return pigman.isAngry();
        return !Boolean.FALSE.equals(guarded(legacy, "isPreventingPlayerRest", () -> mob.isPreventingPlayerRest(sleeper)));
    }

    /** {@code canBeHitWithPotion} of a living entity (the modern {@code isAffectedByPotions}); no armour stand is, a mod's neither. */
    public static Boolean hitByPotions(Entity legacy) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityArmorStand && !declares(legacy, "canBeHitWithPotion")) return false;
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !declares(legacy, "canBeHitWithPotion")) return null;
        return (Boolean) guarded(legacy, "canBeHitWithPotion", living::canBeHitWithPotion);
    }

    /** {@code collideWithNearbyEntities} of a living entity: true when the mod's method ran in place of the modern {@code pushEntities}. */
    public static boolean pushesEntities(Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !answers(legacy, "collideWithNearbyEntities")) return false;
        return guarded(legacy, "collideWithNearbyEntities", () -> {
            living.mcc$collideWithNearbyEntities();
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code getControllingPassenger}, when the mod's class names its steering rider. */
    public static net.minecraft.world.entity.LivingEntity controller(Entity legacy, net.minecraft.world.entity.LivingEntity fallback) {
        if (!declares(legacy, "getControllingPassenger")) return fallback;
        Object rider = run(legacy, "getControllingPassenger", legacy::getControllingPassenger);
        return rider instanceof Entity r && r.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }

    /** {@code canRenderOnFire}: whether flames are drawn on the entity. */
    public static Boolean rendersOnFire(Entity legacy) {
        return declares(legacy, "canRenderOnFire") ? (Boolean) guarded(legacy, "canRenderOnFire", legacy::canRenderOnFire) : null;
    }

    /** {@code getSplashSound}: the sound of falling into water. */
    public static net.minecraft.sounds.SoundEvent splashSound(Entity legacy) {
        if (!declares(legacy, "getSplashSound")) return null;
        return guarded(legacy, "getSplashSound", legacy::mcc$splashSound) instanceof legacyconnector.v1_12_2.net.minecraft.util.SoundEvent s ? Sounds1122.modern(s) : null;
    }

    /** {@code handleWaterMovement}: whether the entity is in water after it; the splash runs when the game's own method finds the entity falling in. */
    public static Boolean inWater(Entity legacy, Runnable splash) {
        return answers(legacy, "handleWaterMovement") ? (Boolean) guarded(legacy, "handleWaterMovement", () -> legacy.mcc$handleWater(splash)) : null;
    }

    /** {@code getMaxFallHeight}: how deep a drop the mob's paths take. */
    public static Integer maxFall(Entity legacy) {
        return answers(legacy, "getMaxFallHeight") ? (Integer) guarded(legacy, "getMaxFallHeight", legacy::getMaxFallHeight) : null;
    }

    private static final Class<?>[] LIVING = {legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class};

    /** {@code setRevengeTarget}: true when the mod's method took the attacker (null: forgotten). */
    public static boolean revenge(Entity legacy, net.minecraft.world.entity.LivingEntity attacker) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !Hosts1122.answers(legacy.getClass(), "setRevengeTarget", LIVING)) return false;
        var view = attacker == null ? null : EntityBridge1122.wrap(attacker) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase l ? l : null;
        if (attacker != null && view == null) return false;
        return guarded(legacy, "setRevengeTarget", () -> {
            living.setRevengeTarget(view);
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code doesEntityNotTriggerPressurePlate}: the entity sets off no pressure plate or tripwire. */
    public static Boolean ignoresTriggers(Entity legacy) {
        return declares(legacy, "doesEntityNotTriggerPressurePlate")
                ? (Boolean) guarded(legacy, "doesEntityNotTriggerPressurePlate", legacy::doesEntityNotTriggerPressurePlate) : null;
    }

    /** {@code isInvisibleToPlayer}: whether the mob is drawn at all for the player who looks. */
    public static Boolean invisibleTo(Entity legacy, net.minecraft.world.entity.player.Player viewer) {
        if (!declares(legacy, "isInvisibleToPlayer", legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class)) return null;
        var player = viewer == null ? null : (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) EntityBridge1122.wrap(viewer);
        return (Boolean) guarded(legacy, "isInvisibleToPlayer", () -> legacy.isInvisibleToPlayer(player));
    }

    /** {@code knockBack} for a hit by an entity: true when the mod's method ran in place of the push (bosses that stand their ground); its super call pushes as the game does. */
    public static boolean knockBack(Entity legacy, net.minecraft.world.entity.Entity attacker, float strength, double x, double z) {
        if (attacker == null || !(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living)
                || !declares(legacy, "knockBack", Entity.class, float.class, double.class, double.class)) return false;
        var by = EntityBridge1122.wrap(attacker);
        return by != null && guarded(legacy, "knockBack", () -> {
            living.knockBack(by, strength, x, z);
            return Boolean.TRUE;
        }) != null;
    }

    private static final Class<?>[] MOVE = {legacyconnector.v1_12_2.net.minecraft.entity.MoverType.class, double.class, double.class, double.class};

    /** {@code move}: true when the mod's method ran in place of the modern one (an entity nothing can push, one that ignores blocks). */
    public static boolean moved(Entity legacy, net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 by) {
        return answers(legacy, "move", MOVE) && guarded(legacy, "move", () -> {
            legacy.move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.mcc$of(type), by.x, by.y, by.z);
            return Boolean.TRUE;
        }) != null;
    }

    /** Runs the game's own move for the legacy base method: a mod that calls its own move has been through its override already. */
    public static void baseMove(Entity legacy, Runnable move) {
        if (!answers(legacy, "move", MOVE)) {
            move.run();
            return;
        }
        var active = ACTIVE.get();
        active.add(legacy);
        active.add("move");
        try {
            move.run();
        } finally {
            active.remove(active.size() - 1);
            active.remove(active.size() - 1);
        }
    }

    /** {@code isGlowing}, which the client asks before it draws an outline. */
    public static Boolean glowing(Entity legacy, net.minecraft.world.level.Level level) {
        return level != null && level.isClientSide() && declares(legacy, "isGlowing") ? (Boolean) guarded(legacy, "isGlowing", legacy::isGlowing) : null;
    }

    /** {@code spawnRunningParticles}: true when the mod's method ran in place of the modern dust. */
    public static boolean runningParticles(Entity legacy) {
        return declares(legacy, "spawnRunningParticles") && guarded(legacy, "spawnRunningParticles", () -> {
            legacy.spawnRunningParticles();
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code onItemUseFinish}: true when the mod's method ran in place of the modern one. */
    public static boolean itemUseFinished(Entity legacy) {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && declares(legacy, "onItemUseFinish")
                && guarded(legacy, "onItemUseFinish", () -> {
                    living.mcc$onItemUseFinish();
                    return Boolean.TRUE;
                }) != null;
    }
}
