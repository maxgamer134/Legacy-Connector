package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.List;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;
import net.neoforged.neoforge.common.NeoForgeMod;

/**
 * 1.16 entity, effect and math members that later versions renamed, reshaped or dropped (forward stage A1), and the constants that 1.17's new
 * parameters get when a 1.16 call has none to give.
 */
public final class Entities1165 {
    private Entities1165() {}

    /** No player: the new player parameter of a 1.17 method a 1.16 caller had none for ({@code BucketItem.checkExtraContent}). */
    public static Player noPlayer() {
        return null;
    }

    /** No entity: the source of an effect a 1.16 caller added or updated ({@code onEffectAdded}, {@code onEffectUpdated}). */
    public static Entity noEntity() {
        return null;
    }

    /** The fish bucket's empty sound: Forge 36's {@code FishBucketItem} played it; 1.17's {@code MobBucketItem} takes it as a parameter. */
    public static java.util.function.Supplier<SoundEvent> fishSound() {
        return () -> SoundEvents.BUCKET_EMPTY_FISH;
    }

    /** {@code entity.setLocationFromBoundingbox()} (gone in 1.17): the position follows a box the mod moved (bottom centre); the box stays as it is. */
    public static void setLocationFromBoundingbox(Entity entity) {
        net.minecraft.world.phys.Vec3 at = entity.getBoundingBox().getBottomCenter();
        entity.setPosRaw(at.x, at.y, at.z);
    }

    /** {@code entity.setPosAndOldPos(x, y, z)}: the position, and the previous tick's positions set to it (no interpolation). */
    public static void setPosAndOldPos(Entity entity, double x, double y, double z) {
        entity.setPos(x, y, z);
        entity.xo = x;
        entity.yo = y;
        entity.zo = z;
        entity.xOld = x;
        entity.yOld = y;
        entity.zOld = z;
    }

    /** Forge 36's {@code IForgeEntity.getEntity()} / {@code IForgeEffect.getEffect()}: the object itself. */
    public static Entity self(Entity entity) {
        return entity;
    }

    public static MobEffect self(MobEffect effect) {
        return effect;
    }

    /** {@code entity.canBeRiddenInWater(rider)}: NeoForge asks per fluid type. */
    public static boolean canBeRiddenInWater(Entity entity, Entity rider) {
        return entity.canBeRiddenUnderFluidType(NeoForgeMod.WATER_TYPE.value(), rider);
    }

    /** {@code living.canStandOnFluid(fluid)}: 1.17 asks with the fluid state. */
    public static boolean canStandOnFluid(LivingEntity living, Fluid fluid) {
        return living.canStandOnFluid(fluid.defaultFluidState());
    }

    /** The fluid of a fluid state: the 1.16 parameter of a {@code canStandOnFluid(Fluid)} override that 1.21.1 asks with the state (bridge). */
    public static Fluid fluidOf(net.minecraft.world.level.material.FluidState state) {
        return state.getType();
    }

    /** The fluid of {@code super.canStandOnFluid(fluid)} inside a 1.16 override, as the state the parent's method (a strider's says yes to lava) takes since 1.18. */
    public static net.minecraft.world.level.material.FluidState stateOf(Fluid fluid) {
        return fluid.defaultFluidState();
    }

    /** {@code living.hurtDir}: read through the getter. */
    public static float hurtDir(LivingEntity living) {
        return living.getHurtDir();
    }

    /** {@code Player.createPlayerUUID(name)}: the offline player's id, {@code UUIDUtil}'s since 1.19. */
    public static java.util.UUID offlineUuid(String name) {
        return net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name);
    }

    /** {@code Mth.rotWrap(angle)}: the angle wrapped to [-180, 180) degrees. */
    public static float rotWrap(double angle) {
        while (angle >= 180.0) angle -= 360.0;
        while (angle < -180.0) angle += 360.0;
        return (float) angle;
    }

    // ---- round 4 (wide rows): Mob.lootTable (a ResourceLocation until 1.20.4, a loot table key since; private), read, written or by a mixin accessor

    private static final java.lang.reflect.Field MOB_LOOT_TABLE = mobLootTableField();

    private static java.lang.reflect.Field mobLootTableField() {
        try {
            java.lang.reflect.Field f = net.minecraft.world.entity.Mob.class.getDeclaredField("lootTable");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("Mob.lootTable not found: 1.16 mods' loot table changes of mobs do nothing");
            return null;
        }
    }

    /** {@code mob.lootTable}: the table a mod or a spawn set for the mob, or null for its default. */
    public static net.minecraft.resources.ResourceLocation mobLootTable(net.minecraft.world.entity.Mob mob) {
        try {
            Object v = MOB_LOOT_TABLE == null ? null : MOB_LOOT_TABLE.get(mob);
            return v instanceof net.minecraft.resources.ResourceKey<?> key ? key.location() : null;
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** {@code mob.lootTable = id}: null goes back to the mob's default table. */
    public static void setMobLootTable(net.minecraft.world.entity.Mob mob, net.minecraft.resources.ResourceLocation id) {
        if (MOB_LOOT_TABLE == null) return;
        try {
            MOB_LOOT_TABLE.set(mob, id == null ? null : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id));
        } catch (IllegalAccessException e) {
            // left as it was
        }
    }

    // ---- Entity.remove() and remove(keepData) (Forge 36; 1.17 removes with a reason)

    /** The removals running on this thread, innermost last: the entity and the reason 1.21.1 gave. */
    private static final ThreadLocal<java.util.ArrayDeque<Object[]>> REMOVING = ThreadLocal.withInitial(java.util.ArrayDeque::new);

    /**
     * {@code remove(reason)} of a class with a 1.16 {@code remove()} or {@code remove(keepData)} override ({@code self:} rows of mc-bridges.tsv): the game
     * killed or discarded the entity, where Forge 36 called {@code remove()}, whose default is {@code remove(false)}. The reason is kept for the overrides'
     * super calls, which hand it to 1.21.1's own {@code remove(reason)}.
     */
    public static void remove(Object self, Entity.RemovalReason reason) {
        java.util.ArrayDeque<Object[]> removing = REMOVING.get();
        removing.addLast(new Object[] {self, reason});
        try {
            if (self instanceof Hooks1165.Remove r) r.remove();
            else ((Hooks1165.RemoveKeep) self).remove(false);
        } finally {
            removing.removeLast();
        }
    }

    /** The client's level drops an entity: one whose class has a 1.16 {@code remove()} or {@code remove(keepData)} is asked. False when it has none. */
    public static boolean removedByClient(Entity entity, Entity.RemovalReason reason) {
        if (!(entity instanceof Hooks1165.Remove) && !(entity instanceof Hooks1165.RemoveKeep)) return false;
        entity.remove(reason);
        if (!entity.isRemoved()) entity.setRemoved(reason);   // an override that kept the entity: the client's level holds it no longer all the same
        return true;
    }

    /** {@code super.remove()}: Forge 36's {@code remove(false)}, which a 1.16 {@code remove(keepData)} override of the entity answers. */
    public static void removeDefault(Entity entity) {
        SuperCalls.consume(entity, "remove()V");
        if (entity instanceof Hooks1165.RemoveKeep keep) keep.remove(false);
        else removeAsGame(entity, reasonOf(entity, Entity.RemovalReason.DISCARDED));
    }

    /** {@code super.remove(keepData)}: Forge 36 marked the entity removed; 1.21.1 removes it with the reason of the removal running (see {@link #keepReason}). */
    public static void removeKeepDefault(Entity entity, boolean keepData) {
        SuperCalls.consume(entity, "remove(Z)V");
        removeAsGame(entity, reasonOf(entity, keepReason(keepData)));
    }

    /** {@code entity.remove(keepData)}: the entity's own 1.16 override, else 1.21.1's removal (Forge 36's method never called {@code remove()}). */
    public static void remove(Entity entity, boolean keepData) {
        if (entity instanceof Hooks1165.RemoveKeep keep) keep.remove(keepData);
        else removeAsGame(entity, keepReason(keepData));
    }

    /** The 1.16 field {@code Entity.removed}. */
    public static boolean isRemoved(Entity entity) {
        return entity.isRemoved();
    }

    /**
     * A write of {@code Entity.removed = true} (Forge 36 deprecated the field for {@code remove(keepData)}, whose override often writes it): the entity is
     * removed as 1.21.1 does, without the 1.16 overrides, as the bare write never ran them. Writing {@code false} makes a removed entity whole again, so the
     * same object can join a level: a mod that keeps its entities itself takes them out when their chunk unloads and adds them when it loads, and moving a
     * player to another level did it too. 1.21.1 refuses an entity that still has its removal reason ({@code ServerLevel.addEntity}).
     */
    public static void setRemoved(Entity entity, boolean removed) {
        if (removed == entity.isRemoved()) return;
        if (removed) removeAsGame(entity, reasonOf(entity, Entity.RemovalReason.DISCARDED));
        else entity.revive();
    }

    /** A removal that kept the entity's data (Forge 36 {@code remove(true)}, its capabilities left valid) was an unload, not a kill. */
    private static Entity.RemovalReason keepReason(boolean keepData) {
        return keepData ? Entity.RemovalReason.UNLOADED_TO_CHUNK : Entity.RemovalReason.DISCARDED;
    }

    /** The reason of the removal of {@code entity} running on this thread, or {@code fallback} (a mod's own call, outside any removal). */
    static Entity.RemovalReason reasonOf(Entity entity, Entity.RemovalReason fallback) {
        java.util.Iterator<Object[]> it = REMOVING.get().descendingIterator();
        while (it.hasNext()) {
            Object[] r = it.next();
            if (r[0] == entity) return (Entity.RemovalReason) r[1];
        }
        return fallback;
    }

    /** For each class: 1.21.1's {@code remove(reason)} as the super class of its topmost 1.16 override has it (unbound), or null without one. */
    private static final ClassValue<java.lang.invoke.MethodHandle> GAME_REMOVE = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            return Hooks1165.aboveOverrides(type, "remove", java.lang.invoke.MethodType.methodType(void.class, Entity.RemovalReason.class),
                    Hooks1165.Remove.class, Hooks1165.RemoveKeep.class);
        }
    };

    /**
     * 1.21.1's {@code remove(reason)} of the entity without its 1.16 overrides: what Forge 36's own {@code Entity.remove(keepData)} did (mark it removed),
     * with the reason, through any 1.21.1 override above them ({@code LivingEntity}'s). Calling {@code remove(reason)} virtually would run the overrides again.
     */
    static void removeAsGame(Entity entity, Entity.RemovalReason reason) {
        keepPassengers(entity);
        java.lang.invoke.MethodHandle h = GAME_REMOVE.get(entity.getClass());
        if (h == null) {
            entity.remove(reason);
            return;
        }
        try {
            h.invoke(entity, reason);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- round 4 (wide rows): LivingEntity.flyingSpeed (a field until 1.19.3, the protected getFlyingSpeed() since)

    /** Implemented by every living entity ({@code mixin/LivingEntityFlyingSpeed1165Mixin}). */
    public interface FlyingSpeed {
        float legacyconnector$flyingSpeed();

        void legacyconnector$setFlyingSpeed(float speed);

        /** The value a legacy mod wrote, or NaN when none is in force. */
        float legacyconnector$writtenFlyingSpeed();
    }

    /** {@code living.flyingSpeed}: the entity's air speed now. */
    public static float flyingSpeed(LivingEntity living) {
        return living instanceof FlyingSpeed f ? f.legacyconnector$flyingSpeed() : 0.02F;
    }

    /** {@code living.flyingSpeed = speed}: kept on the entity, which answers 1.21.1's {@code getFlyingSpeed()} with it from now on. */
    public static void setFlyingSpeed(LivingEntity living, float speed) {
        if (living instanceof FlyingSpeed f) f.legacyconnector$setFlyingSpeed(speed);
    }

    /**
     * {@code AbstractFish.checkFishSpawnRules(type, level, reason, pos, random)} (1.16; 1.17 replaced it with {@code WaterAnimal}'s surface rule, which adds
     * a height band): 1.16's own rule, water at the position and above it.
     */
    public static boolean checkFishSpawnRules(net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.level.LevelAccessor level,
            net.minecraft.world.entity.MobSpawnType reason, net.minecraft.core.BlockPos pos, java.util.Random random) {
        return level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.WATER)
                && level.getBlockState(pos.above()).is(net.minecraft.world.level.block.Blocks.WATER);
    }

    // ---- round 4 (wide rows): LivingEntity.DATA_EFFECT_COLOR_ID (1.20.5 syncs a list of effect particles instead of one colour)

    private static final net.minecraft.network.syncher.EntityDataAccessor<java.util.List<net.minecraft.core.particles.ParticleOptions>> EFFECT_PARTICLES = effectParticles();

    @SuppressWarnings("unchecked")
    private static net.minecraft.network.syncher.EntityDataAccessor<java.util.List<net.minecraft.core.particles.ParticleOptions>> effectParticles() {
        try {
            java.lang.reflect.Field f = LivingEntity.class.getDeclaredField("DATA_EFFECT_PARTICLES");
            f.setAccessible(true);
            return (net.minecraft.network.syncher.EntityDataAccessor<java.util.List<net.minecraft.core.particles.ParticleOptions>>) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The stand-in key a mod up to 1.20.1 reads as {@code LivingEntity.DATA_EFFECT_COLOR_ID}: an int key on the particle list's slot, never registered itself. */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> EFFECT_COLOR = new net.minecraft.network.syncher.EntityDataAccessor<>(
            EFFECT_PARTICLES == null ? -1 : EFFECT_PARTICLES.id(), net.minecraft.network.syncher.EntityDataSerializers.INT);

    /** {@code LivingEntity.DATA_EFFECT_COLOR_ID}: a key that {@link #setColour}/{@link #getColour} translate to the effect particle list. */
    public static net.minecraft.network.syncher.EntityDataAccessor<Integer> effectColorAccessor() {
        return EFFECT_COLOR;
    }

    /**
     * {@code entityData.set(key, value)} in a mod up to 1.20.1: the effect colour becomes the particle list (0 = no swirls, a colour = one particle of it),
     * as those versions drew one colour of swirls; any other key is set as is.
     */
    public static void setColour(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor<?> key, Object value) {
        setColour(data, key, value, false);
    }

    /** 1.19.3's {@code entityData.set(key, value, force)}: sent to the players even when the value is the one it had. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setColour(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor key, Object value, boolean force) {
        if (key == EFFECT_COLOR && EFFECT_PARTICLES != null) {
            int colour = value instanceof Integer i ? i : 0;
            data.set(EFFECT_PARTICLES, colour == 0 ? java.util.List.of()
                    : java.util.List.of(net.minecraft.core.particles.ColorParticleOption.create(net.minecraft.core.particles.ParticleTypes.ENTITY_EFFECT, 0xFF000000 | colour)), force);
            return;
        }
        data.set(key, value, force);
    }

    /** {@link #setColour} in a mod up to 1.18.2, which knew a cat's type by its number too. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setData(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor key, Object value) {
        if (value instanceof Integer type && key != EFFECT_COLOR && key == catVariantKey()) {
            data.set(key, org.kylebeep.legacyconnector.v1_18_2.migrate.CatTypes1182.variant(type));
            return;
        }
        setColour(data, key, value, false);
    }

    /** {@code Cat.DATA_TYPE_ID} held the number of the cat's type up to 1.18.2; 1.21.1's key of the same use holds the variant. */
    private static net.minecraft.network.syncher.EntityDataAccessor<?> catVariantKey() {
        return org.kylebeep.legacyconnector.mixin.CatVariantKeyAccessor.legacyconnector$variantKey();
    }

    /** {@code entityData.get(key)} in a mod up to 1.20.1: the effect colour is the first coloured particle's (0 without one); any other key as is. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object getColour(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor key) {
        if (key == EFFECT_COLOR && EFFECT_PARTICLES != null) {
            for (net.minecraft.core.particles.ParticleOptions p : data.get(EFFECT_PARTICLES)) {
                if (p instanceof net.minecraft.core.particles.ColorParticleOption c)
                    return Math.round(c.getRed() * 255) << 16 | Math.round(c.getGreen() * 255) << 8 | Math.round(c.getBlue() * 255);
            }
            return 0;
        }
        // a key nothing defined on this entity: a NullPointerException, which a mod catches to learn that it has to define it (the array of
        // 1.20.5 ends there and throws its own exception)
        if (key.id() >= data.itemsById.length) throw new NullPointerException("no entity data with the id " + key.id());
        return data.get(key);
    }

    /** {@link #getColour} in a mod up to 1.18.2, which knew a cat's type by its number too. */
    @SuppressWarnings("unchecked")
    public static Object getData(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor<?> key) {
        Object value = getColour(data, key);
        if (value instanceof net.minecraft.core.Holder<?> h && key == catVariantKey()) {
            return org.kylebeep.legacyconnector.v1_18_2.migrate.CatTypes1182.typeOf(
                    ((net.minecraft.core.Holder<net.minecraft.world.entity.animal.CatVariant>) h).unwrapKey().orElse(null));
        }
        return value;
    }

    /** 1.16's {@code Entity.getIndirectPassengers()}: a new set of every passenger, theirs included; 1.17 answers the same entities as an {@code Iterable}. */
    public static java.util.Collection<Entity> indirectPassengers(Entity entity) {
        java.util.Set<Entity> all = new java.util.HashSet<>();
        addIndirect(entity, all);
        return all;
    }

    private static void addIndirect(Entity vehicle, java.util.Set<Entity> all) {
        for (Entity e : passengers(vehicle)) {
            if (all.add(e)) addIndirect(e, all);
        }
    }

    // ---- passengers of a vehicle removed by 1.16 code

    /** The direct passengers each vehicle had when 1.16 code removed it (weak keys; only vehicles that had any). */
    private static final java.util.Map<Entity, List<Entity>> PASSENGERS_AT_REMOVAL = new com.google.common.collect.MapMaker().weakKeys().makeMap(); // by identity: both sides' objects of an entity are equal (same id)

    /**
     * 1.16's {@code Entity.remove()} only marked the entity removed: its passengers stayed on it until the world's next tick dismounted them, so a mod
     * could remove an entity and then walk its riders (Quark's stoneling removes itself, then each of its indirect passengers). 1.21.1's removal
     * dismounts them at once. The passengers are recorded here before every removal that 1.16 code asks for; {@link #passengers} answers them for the
     * removed vehicle.
     */
    private static void keepPassengers(Entity entity) {
        if (!entity.isRemoved() && entity.isVehicle()) PASSENGERS_AT_REMOVAL.put(entity, List.copyOf(entity.getPassengers()));
    }

    /** {@code entity.remove()} (no override in the mod's class): 1.21.1's {@code discard()}, the passengers kept for 1.16 reads. */
    public static void discard(Entity entity) {
        keepPassengers(entity);
        entity.discard();
    }

    /** {@code entity.getPassengers()}: for a vehicle 1.16 code removed, the passengers it had then (1.16 had not dismounted them yet). */
    public static List<Entity> passengers(Entity entity) {
        if (entity.isRemoved()) {
            List<Entity> kept = PASSENGERS_AT_REMOVAL.get(entity);
            if (kept != null) return kept;
        }
        return entity.getPassengers();
    }

    /** {@code entity.resetPos()} (gone since 1.17): out of the blocks it is in, upwards, and at rest; a player also stands up, healed. */
    public static void resetPos(Entity entity) {
        if (entity instanceof Player) entity.setPose(net.minecraft.world.entity.Pose.STANDING);
        for (double y = entity.getY(); y > entity.level().getMinBuildHeight() && y < entity.level().getMaxBuildHeight(); y++) {
            entity.setPos(entity.getX(), y, entity.getZ());
            if (entity.level().noCollision(entity)) break;
        }
        entity.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        entity.setXRot(0.0F);
        if (entity instanceof Player player) {
            player.setHealth(player.getMaxHealth());
            player.deathTime = 0;
        }
    }

    /** The 1.17 answer for a 1.16 entity's own {@code isMovementNoisy()}: steps, swimming and landing are heard (and felt by sculk), or nothing is. */
    public static Entity.MovementEmission movement(boolean noisy) {
        return noisy ? Entity.MovementEmission.ALL : Entity.MovementEmission.NONE;
    }

    /** {@code getMovementEmission()} is protected. */
    private static java.lang.reflect.Method emission;

    /** {@code entity.isMovementNoisy()}, super calls included (the bridge of a mod's override passes those on, see {@code SuperCalls}). */
    public static boolean isMovementNoisy(Entity entity) {
        try {
            java.lang.reflect.Method m = emission;
            if (m == null) {
                m = Entity.class.getDeclaredMethod("getMovementEmission");
                m.setAccessible(true);
                emission = m;
            }
            return ((Entity.MovementEmission) m.invoke(entity)).emitsAnything();
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }
}
