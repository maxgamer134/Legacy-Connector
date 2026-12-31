package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.ArrayList;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;

/**
 * Methods of a 1.7.10 entity that the game asked it and that the hosts forward when the mod's class declares them (the 1.12.2 twin is
 * {@code HostForwards1122}). A null (or false) answer means "not overridden": the host keeps the modern behaviour. Some legacy defaults
 * answer through the modern method; a mod's override that calls {@code super} then comes back here and is sent on to the modern method.
 */
public final class HostForwards1710 {
    private static final Class<?>[] LIVING = {EntityLivingBase.class};
    private static final Class<?>[] EXPLODED = {legacyconnector.v1_7_10.net.minecraft.world.Explosion.class, legacyconnector.v1_7_10.net.minecraft.world.World.class,
            int.class, int.class, int.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class};
    private static final Class<?>[] EXPLODED_POWER = {legacyconnector.v1_7_10.net.minecraft.world.Explosion.class, legacyconnector.v1_7_10.net.minecraft.world.World.class,
            int.class, int.class, int.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class, float.class};
    private static final ThreadLocal<ArrayList<Object>> ACTIVE = ThreadLocal.withInitial(ArrayList::new);

    private HostForwards1710() {}

    private static boolean declares(Entity legacy, String name, Class<?>... params) {
        return legacy != null && LegacyHosts.overrides(legacy.getClass(), name, params);
    }

    private static <T> T guarded(Entity legacy, String what, Supplier<T> call) {
        var active = ACTIVE.get();
        for (int i = 0; i < active.size(); i += 2) if (active.get(i) == legacy && active.get(i + 1) == what) return null;
        active.add(legacy);
        active.add(what);
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            LegacyHosts.failed(legacy.getClass(), what, e);
            return null;
        } finally {
            active.remove(active.size() - 1);
            active.remove(active.size() - 1);
        }
    }

    /** {@code doBlockCollisions}: true when the mod's method ran in place of the modern one. */
    public static boolean blockCollisions(Entity legacy) {
        return declares(legacy, "doBlockCollisions") && guarded(legacy, "doBlockCollisions", () -> {
            legacy.doBlockCollisions();
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code canRenderOnFire}: whether flames are drawn on the entity. */
    public static Boolean rendersOnFire(Entity legacy) {
        if (declares(legacy, "canRenderOnFire")) return guarded(legacy, "canRenderOnFire", legacy::canRenderOnFire);
        // 1.7.10 drew the flames by isBurning(), which a blaze answers by its attack and not by a fire it cannot catch
        return legacy != null && legacy.mcc$answers("isBurning") ? guarded(legacy, "isBurning", legacy::isBurning) : null;
    }

    /** {@code shouldSetPosAfterLoading}: true but for the hanging entities, which place themselves while they read their data; null leaves it to the game. */
    public static Boolean setsPosAfterLoading(Entity legacy) {
        return legacy == null ? null : guarded(legacy, "shouldSetPosAfterLoading", legacy::mcc$setsPosAfterLoading);
    }

    /** Forge's {@code canRiderInteract}: a rider may hit and use things around it. */
    public static Boolean riderInteract(Entity legacy) {
        return declares(legacy, "canRiderInteract") ? guarded(legacy, "canRiderInteract", legacy::canRiderInteract) : null;
    }

    /** {@code getSplashSound}: the sound of falling into water. */
    public static net.minecraft.sounds.SoundEvent splashSound(Entity legacy) {
        if (!declares(legacy, "getSplashSound")) return null;
        String name = guarded(legacy, "getSplashSound", legacy::mcc$splashSound);
        return name == null ? null : SoundBridge.soundOrSilence(name);
    }

    /**
     * {@code handleWaterMovement}: whether the entity is in water after it; the splash runs when the game's own method finds the entity falling in. Also asked
     * without a method of the mod's while the entity touches a mod's water, which the modern game does not see ({@link ModWater1710}), and for items and
     * orbs, whose own method only pushed them, in the game's water too.
     */
    public static Boolean inWater(Entity legacy, Runnable splash) {
        return declares(legacy, "handleWaterMovement") || ModWater1710.onlyPushed(legacy) || ModWater1710.touches(legacy)
                ? guarded(legacy, "handleWaterMovement", () -> legacy.mcc$handleWater(splash)) : null;
    }

    /** {@code handleLavaMovement}: whether the entity is in lava; also asked while it is in a mod's lava, which the modern game does not see. */
    public static Boolean inLava(Entity legacy) {
        return declares(legacy, "handleLavaMovement") || legacy != null && legacy.mcc$answers("handleLavaMovement") || ModLava1710.touches(legacy)
                ? guarded(legacy, "handleLavaMovement", legacy::handleLavaMovement) : null;
    }

    /** The shim's classes that light themselves (magma cube, blaze, wither, fireball, orb...): what a mod's subclass inherits. */
    private static final ClassValue<Boolean> LIT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            Class<?> c = type;
            while (c != null && !c.getName().startsWith("legacyconnector.")) c = c.getSuperclass();
            try {
                return c != null && org.kylebeep.legacyconnector.util.Declared.publicOwner(c, "getBrightnessForRender", float.class) != Entity.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    /**
     * {@code getBrightnessForRender} of an entity whose class (the mod's, or the old game's below it) lights itself: the light the old render manager drew it
     * with, full when it burns. The packing (sky &lt;&lt; 20 | block &lt;&lt; 4) is the modern one. Null: the light where it stands.
     */
    public static Integer brightness(Entity legacy, float partial) {
        if (legacy == null || !declares(legacy, "getBrightnessForRender", float.class) && !LIT.get(legacy.getClass())) return null;
        return guarded(legacy, "getBrightnessForRender", () -> legacy.isBurning() ? 15728880 : legacy.getBrightnessForRender(partial));
    }

    /** {@code func_145774_a} (Forge's {@code shouldExplodeBlock}): the exploding entity may spare a block. */
    public static Boolean explosionDestroys(Entity legacy, net.minecraft.world.level.Explosion explosion, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, float power) {
        if (state.isAir() || !declares(legacy, "func_145774_a", EXPLODED_POWER) && !(legacy != null && legacy.mcc$answers("func_145774_a"))) return null;
        var world = legacy.mcc$world();
        return guarded(legacy, "func_145774_a", () -> legacy.func_145774_a(EventBridge1710.legacyExplosion(world, explosion), world, pos.getX(), pos.getY(), pos.getZ(),
                BlockBridge.legacyBlock(state), power));
    }

    /** {@code func_145772_a} (Forge's {@code getExplosionResistance}): how well a block resists the explosion of this entity; same units as the modern. */
    public static Float explosionResistance(Entity legacy, net.minecraft.world.level.Explosion explosion, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {
        if (state.isAir() || !declares(legacy, "getExplosionResistance", EXPLODED) && !(legacy != null && legacy.mcc$answers("getExplosionResistance"))) return null;
        var world = legacy.mcc$world();
        return guarded(legacy, "getExplosionResistance", () -> legacy.getExplosionResistance(EventBridge1710.legacyExplosion(world, explosion), world,
                pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyBlock(state)));
    }

    /** {@code getMaxSafePointTries}: how deep a drop the mob's paths take. */
    public static Integer maxFall(Entity legacy) {
        return declares(legacy, "getMaxSafePointTries") || legacy != null && legacy.mcc$answers("getMaxSafePointTries") ? guarded(legacy, "getMaxSafePointTries", legacy::getMaxSafePointTries) : null;
    }

    /** {@code allowLeashing}: whether a lead can be put on the mob. */
    public static Boolean leashable(Entity legacy) {
        return legacy instanceof EntityLiving living ? guarded(legacy, "allowLeashing", living::allowLeashing) : null;
    }

    /** {@code isEntityInvulnerable}: what the mod's class refuses all damage with. */
    public static boolean invulnerable(Entity legacy) {
        return declares(legacy, "isEntityInvulnerable") && Boolean.TRUE.equals(guarded(legacy, "isEntityInvulnerable", legacy::isEntityInvulnerable));
    }

    /**
     * {@code isInRangeToRenderDist}: how far off the mod's entity is still drawn; null when neither its class nor the game's it extends says anything of its
     * own. The game's own method multiplies the distance by {@code renderDistanceWeight} (10 for every arrow), which the modern one knows nothing of: a small
     * shot was gone after a dozen blocks.
     */
    public static Boolean inRenderRange(Entity legacy, double distanceSq) {
        if (legacy == null || legacy.renderDistanceWeight == 1.0D && !declares(legacy, "isInRangeToRenderDist", double.class)
                && !legacy.mcc$answers("isInRangeToRenderDist")) return null;
        return guarded(legacy, "isInRangeToRenderDist", () -> legacy.isInRangeToRenderDist(distanceSq));
    }

    /** Whether the mod's class has a {@code collideWithNearbyEntities} of its own. */
    public static boolean pushesItself(Entity legacy) {
        return legacy instanceof EntityLivingBase && declares(legacy, "collideWithNearbyEntities");
    }

    /** {@code collideWithNearbyEntities}: true when the mod's method ran in place of the modern pushing. */
    public static boolean pushesEntities(Entity legacy) {
        if (!(legacy instanceof EntityLivingBase living) || !pushesItself(legacy)) return false;
        return guarded(legacy, "collideWithNearbyEntities", () -> {
            living.mcc$collideWithNearbyEntities();
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code setRevengeTarget}: true when the mod's method took the attacker (null: forgotten). */
    public static boolean revenge(Entity legacy, net.minecraft.world.entity.LivingEntity attacker) {
        if (!(legacy instanceof EntityLivingBase living) || !declares(legacy, "setRevengeTarget", LIVING) && !legacy.mcc$answers("setRevengeTarget")) return false;
        var view = attacker == null ? null : EntityBridge.wrap(attacker) instanceof EntityLivingBase l ? l : null;
        if (attacker != null && view == null) return false;
        return guarded(legacy, "setRevengeTarget", () -> {
            living.setRevengeTarget(view);
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code doesEntityNotTriggerPressurePlate}: the entity sets off no pressure plate or tripwire. */
    public static Boolean ignoresTriggers(Entity legacy) {
        return declares(legacy, "doesEntityNotTriggerPressurePlate")
                ? guarded(legacy, "doesEntityNotTriggerPressurePlate", legacy::doesEntityNotTriggerPressurePlate) : null;
    }

    /** {@code isInvisibleToPlayer}: whether the mob is drawn at all for the player who looks. */
    public static Boolean invisibleTo(Entity legacy, net.minecraft.world.entity.player.Player viewer) {
        if (!declares(legacy, "isInvisibleToPlayer", legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class)) return null;
        var player = viewer == null ? null : (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) EntityBridge.wrap(viewer);
        return guarded(legacy, "isInvisibleToPlayer", () -> legacy.isInvisibleToPlayer(player));
    }

    /** {@code knockBack} for a hit by an entity: true when the mod's method ran in place of the push (bosses that stand their ground); its super call pushes as the game does. */
    public static boolean knockBack(Entity legacy, net.minecraft.world.entity.Entity attacker, float strength, double x, double z) {
        return attacker != null && ownKnockBack(legacy) && pushed(legacy, EntityBridge.wrap(attacker), strength, x, z);
    }

    private static boolean ownKnockBack(Entity legacy) {
        return declares(legacy, "knockBack", Entity.class, float.class, double.class, double.class);
    }

    static boolean pushed(Entity legacy, Entity by, float strength, double x, double z) {
        return legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living && ownKnockBack(legacy) && by != null && guarded(legacy, "knockBack", () -> {
            living.knockBack(by, strength, x, z);
            return Boolean.TRUE;
        }) != null;
    }

    private static final Class<?>[] MOVE = {double.class, double.class, double.class};

    /** A mod's class has its own {@code moveEntity}, or the old game's does (a picture or frame that something moves falls off its wall). */
    private static boolean movesItself(Entity legacy) {
        return legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityHanging || declares(legacy, "moveEntity", MOVE);
    }

    /** {@code moveEntity}: true when the mod's method ran in place of the modern one (an entity nothing can push, one that is slowed down). */
    public static boolean moved(Entity legacy, net.minecraft.world.phys.Vec3 by) {
        return movesItself(legacy) && guarded(legacy, "moveEntity", () -> {
            legacy.moveEntity(by.x, by.y, by.z);
            return Boolean.TRUE;
        }) != null;
    }

    /** Runs the game's own move for the legacy base method: a mod that calls its own moveEntity has been through its override already. */
    public static void baseMove(Entity legacy, Runnable move) {
        if (!movesItself(legacy)) {
            move.run();
            return;
        }
        var active = ACTIVE.get();
        active.add(legacy);
        active.add("moveEntity");
        try {
            move.run();
        } finally {
            active.remove(active.size() - 1);
            active.remove(active.size() - 1);
        }
    }

    /** {@code updatePotionEffects}: true when the mod's method ran in place of the modern one. */
    public static boolean potionEffects(Entity legacy) {
        return legacy instanceof EntityLivingBase living && declares(legacy, "updatePotionEffects") && guarded(legacy, "updatePotionEffects", () -> {
            living.mcc$updatePotionEffects();
            return Boolean.TRUE;
        }) != null;
    }
}
