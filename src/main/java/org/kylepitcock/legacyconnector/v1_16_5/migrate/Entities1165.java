package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.List;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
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

    /** {@code entity.getAllSlots()}: a living entity's hand and armour stacks; 1.17 moved the method down to {@code LivingEntity}. */
    public static Iterable<ItemStack> getAllSlots(Entity entity) {
        return entity instanceof LivingEntity living ? living.getAllSlots() : List.of();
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

    /** {@code super.canStandOnFluid(fluid)} inside a 1.16 override: the default of a living entity, no. */
    public static boolean canStandOnFluidDefault(LivingEntity living, Fluid fluid) {
        return false;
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

    /** {@code Mth.average(values)}: the mean of the values. */
    public static double average(long[] values) {
        long sum = 0L;
        for (long v : values) sum += v;
        return (double) sum / (double) values.length;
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

    // ---- round 4 (wide rows): LivingEntity.flyingSpeed (a field until 1.19.3, the protected getFlyingSpeed() since)

    /** Implemented by every living entity ({@code mixin/LivingEntityFlyingSpeed1165Mixin}). */
    public interface FlyingSpeed {
        float legacyconnector$flyingSpeed();

        void legacyconnector$setFlyingSpeed(float speed);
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
     * {@code AbstractFish.checkFishSpawnRules(type, level, reason, pos, random)} (1.16; 1.17 moved it to {@code WaterAnimal} as
     * {@code checkSurfaceWaterAnimalSpawnRules}): water at the position, between the sea level's band, as 1.21.1 decides for its own fish.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean checkFishSpawnRules(net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.level.LevelAccessor level,
            net.minecraft.world.entity.MobSpawnType reason, net.minecraft.core.BlockPos pos, java.util.Random random) {
        return net.minecraft.world.entity.animal.WaterAnimal.checkSurfaceWaterAnimalSpawnRules((net.minecraft.world.entity.EntityType) type, level, reason, pos,
                level.getRandom());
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

    /** The stand-in key a 1.16 mod reads as {@code LivingEntity.DATA_EFFECT_COLOR_ID}: an int key on the particle list's slot, never registered itself. */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> EFFECT_COLOR = new net.minecraft.network.syncher.EntityDataAccessor<>(
            EFFECT_PARTICLES == null ? -1 : EFFECT_PARTICLES.id(), net.minecraft.network.syncher.EntityDataSerializers.INT);

    /** {@code LivingEntity.DATA_EFFECT_COLOR_ID}: a key that {@link #setData}/{@link #getData} translate to the effect particle list. */
    public static net.minecraft.network.syncher.EntityDataAccessor<Integer> effectColorAccessor() {
        return EFFECT_COLOR;
    }

    /**
     * {@code entityData.set(key, value)} in a 1.16 mod: the effect colour becomes the particle list (0 = no swirls, a colour = one particle of it), as
     * 1.16 drew one colour of swirls; any other key is set as is.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setData(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor key, Object value) {
        if (key == EFFECT_COLOR && EFFECT_PARTICLES != null) {
            int colour = value instanceof Integer i ? i : 0;
            data.set(EFFECT_PARTICLES, colour == 0 ? java.util.List.of()
                    : java.util.List.of(net.minecraft.core.particles.ColorParticleOption.create(net.minecraft.core.particles.ParticleTypes.ENTITY_EFFECT, 0xFF000000 | colour)));
            return;
        }
        data.set(key, value);
    }

    /** {@code entityData.get(key)} in a 1.16 mod: the effect colour is the first coloured particle's (0 without one); any other key as is. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object getData(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor key) {
        if (key == EFFECT_COLOR && EFFECT_PARTICLES != null) {
            for (net.minecraft.core.particles.ParticleOptions p : data.get(EFFECT_PARTICLES)) {
                if (p instanceof net.minecraft.core.particles.ColorParticleOption c)
                    return Math.round(c.getRed() * 255) << 16 | Math.round(c.getGreen() * 255) << 8 | Math.round(c.getBlue() * 255);
            }
            return 0;
        }
        return data.get(key);
    }
}
