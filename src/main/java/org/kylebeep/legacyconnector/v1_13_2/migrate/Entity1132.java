package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.LegacyEntitySizes;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;

/** Entity, attribute and effect members of 1.13.2 (forward stage Y0). */
public final class Entity1132 {
    private Entity1132() {}

    /** Forge 25's {@code builder.tracker(range, updateFrequency, sendVelocityUpdates)}; the range was in blocks, now it is in chunks. */
    public static EntityType.Builder<?> tracker(EntityType.Builder<?> builder, int range, int updateFrequency, boolean velocityUpdates) {
        return builder.clientTrackingRange(range <= 0 ? 1 : org.kylebeep.legacyconnector.core.host.TrackingRange.chunks(range)).updateInterval(updateFrequency).setShouldReceiveVelocityUpdates(velocityUpdates);
    }

    /** Forge 25's {@code ActionResult.newResult(type, value)}. */
    public static net.minecraft.world.InteractionResultHolder<?> newResult(net.minecraft.world.InteractionResult result, Object value) {
        return new net.minecraft.world.InteractionResultHolder<>(result, value);
    }

    /** 1.13 {@code enchantment.getEntityEquipment(entity)}: what the entity has in the enchantment's slots, in their order, without the empty ones. */
    public static java.util.List<ItemStack> enchantedGear(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment enchantment, LivingEntity entity) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (EquipmentSlot slot : enchantment.mcc$slots()) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty()) out.add(stack);
        }
        return out;
    }

    // ------------------------------------------------------------------ motionX/Y/Z (one vector since 1.14)

    public static double motionX(Entity entity) {
        return entity.getDeltaMovement().x;
    }

    public static double motionY(Entity entity) {
        return entity.getDeltaMovement().y;
    }

    public static double motionZ(Entity entity) {
        return entity.getDeltaMovement().z;
    }

    public static void setMotionX(Entity entity, double x) {
        Vec3 v = entity.getDeltaMovement();
        entity.setDeltaMovement(x, v.y, v.z);
    }

    public static void setMotionY(Entity entity, double y) {
        Vec3 v = entity.getDeltaMovement();
        entity.setDeltaMovement(v.x, y, v.z);
    }

    public static void setMotionZ(Entity entity, double z) {
        Vec3 v = entity.getDeltaMovement();
        entity.setDeltaMovement(v.x, v.y, z);
    }

    // ------------------------------------------------------------------ width and height (the entity type's dimensions since 1.14)

    public static float width(Entity entity) {
        return entity.getBbWidth();
    }

    public static float height(Entity entity) {
        return entity.getBbHeight();
    }

    public static void setWidth(Entity entity, float width) {
        LegacyEntitySizes.setWidth(entity, width);
    }

    public static void setHeight(Entity entity, float height) {
        LegacyEntitySizes.setHeight(entity, height);
    }

    public static void setSize(Entity entity, float width, float height) {
        LegacyEntitySizes.setSize(entity, width, height);
    }

    /** After a fireball's constructor that was told its size. */
    public static void setSize(Object entity, float width, float height) {
        setSize((Entity) entity, width, height);
    }

    /** {@code getDistanceSqToCenter(pos)}. */
    public static double distanceToCenterSqr(Entity entity, BlockPos pos) {
        return entity.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    // ------------------------------------------------------------------ entity types, attributes, effects, item damage

    /** {@code EntityType.Builder.create(class, factory)}: 1.13 sorted entities into spawn categories by their class. */
    public static <T extends Entity> EntityType.Builder<T> entityType(Class<? extends T> type, Function<? super Level, ? extends T> factory) {
        return EntityType.Builder.of(new ClassFactory<T>(type, factory), category(type));
    }

    /** A mod type's factory, which keeps the class it was built with: 1.21.1 types have none. */
    record ClassFactory<T extends Entity>(Class<? extends T> type, Function<? super Level, ? extends T> factory) implements EntityType.EntityFactory<T> {
        @Override
        public T create(EntityType<T> made, Level level) {
            return factory.apply(level);
        }
    }

    private static java.util.Map<EntityType<?>, Class<?>> gameClasses;

    /**
     * {@code entityType.getEntityClass()}: a mod's type keeps its class; the game's types say theirs in the type of their {@code EntityType} constant. Another
     * type answers {@code Entity}.
     */
    public static Class<?> entityClass(EntityType<?> type) {
        try {
            for (var field : EntityType.class.getDeclaredFields()) {
                if (field.getType() != EntityType.EntityFactory.class) continue;
                field.setAccessible(true);
                if (field.get(type) instanceof ClassFactory<?> own) return own.type();
            }
            if (gameClasses == null) gameClasses = constantClasses(EntityType.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return gameClasses.getOrDefault(type, Entity.class);
    }

    /** The class each {@code static EntityType<X>} constant of the holder names in its type. */
    static java.util.Map<EntityType<?>, Class<?>> constantClasses(Class<?> holder) throws ReflectiveOperationException {
        var classes = new java.util.HashMap<EntityType<?>, Class<?>>();
        for (var field : holder.getDeclaredFields()) {
            if (field.getType() == EntityType.class && java.lang.reflect.Modifier.isStatic(field.getModifiers())
                    && field.getGenericType() instanceof java.lang.reflect.ParameterizedType generic
                    && generic.getActualTypeArguments()[0] instanceof Class<?> entity) {
                classes.put((EntityType<?>) field.get(null), entity);
            }
        }
        return classes;
    }

    private static MobCategory category(Class<?> type) {
        if (Enemy.class.isAssignableFrom(type)) return MobCategory.MONSTER;
        if (WaterAnimal.class.isAssignableFrom(type)) return MobCategory.WATER_CREATURE;
        if (AmbientCreature.class.isAssignableFrom(type)) return MobCategory.AMBIENT;
        if (Animal.class.isAssignableFrom(type)) return MobCategory.CREATURE;
        return MobCategory.MISC;
    }

    /** {@code new AttributeModifier(id, name, amount, operation)} with the operation as its number (add, multiply base, multiply total). */
    public static AttributeModifier modifier(UUID id, String name, double amount, int operation) {
        return HolderCompat.newModifier(id, name, amount, AttributeModifier.Operation.values()[operation]);
    }

    /** {@code new AttributeModifier(name, amount, operation)}: its id is random. */
    public static AttributeModifier modifier(String name, double amount, int operation) {
        return org.kylebeep.legacyconnector.v1_15_2.migrate.Modifiers1152.named(name, amount, AttributeModifier.Operation.values()[operation]);
    }

    public static int operation(AttributeModifier modifier) {
        return modifier.operation().ordinal();
    }

    /** {@code IMob.MOB_SELECTOR} and {@code VISIBLE_MOB_SELECTOR}. */
    public static java.util.function.Predicate<Entity> enemies() {
        return entity -> entity instanceof Enemy;
    }

    public static java.util.function.Predicate<Entity> visibleEnemies() {
        return entity -> entity instanceof Enemy && !entity.isInvisible();
    }

    /** {@code new Potion(isBadEffect, color)}: one that is not bad counted as beneficial (the upper row of the HUD) only after {@link #beneficial}. */
    public static MobEffectCategory effectCategory(boolean bad) {
        return bad ? MobEffectCategory.HARMFUL : MobEffectCategory.NEUTRAL;
    }

    /** {@code potion.setBeneficial()}. A bad effect stays bad: 1.13 kept two flags, and the red text goes by that one. */
    public static net.minecraft.world.effect.MobEffect beneficial(net.minecraft.world.effect.MobEffect effect) {
        if (effect.category == MobEffectCategory.NEUTRAL) effect.category = MobEffectCategory.BENEFICIAL;
        return effect;
    }

    /** {@code potion.isBadEffect()}. */
    public static boolean isBadEffect(net.minecraft.world.effect.MobEffect effect) {
        return effect.getCategory() == MobEffectCategory.HARMFUL;
    }

    /** {@code potion.registerPotionAttributeModifier(attribute, uuid, amount, operation)}: the operation was a number. */
    public static net.minecraft.world.effect.MobEffect effectModifier(net.minecraft.world.effect.MobEffect effect,
            net.minecraft.world.entity.ai.attributes.Attribute attribute, String id, double amount, int operation) {
        return HolderCompat.addEffectModifier(effect, attribute, id, amount, AttributeModifier.Operation.values()[operation]);
    }

    /** {@code horse.getHorseSize()} of 1.13: the scale its model and seat are drawn with. */
    public static float horseSize(net.minecraft.world.entity.animal.horse.AbstractHorse horse) {
        return horse.isBaby() ? 0.5F : 1.0F;
    }

    /** Forge 25's {@code stack.getHorseArmorType()}. */
    public static HorseArmorType1132 horseArmorType(ItemStack stack) {
        return HorseArmorType1132.func_188580_a(stack);
    }

    /**
     * {@code stack.damageItem(amount, entity)}: 1.13 played the break effect itself, for whatever stack it was. A worn or held stack breaks in its
     * slot; any other stack (one in the inventory, a tool a mod keeps) is damaged without one and only the break sound plays.
     */
    public static void damageItem(ItemStack stack, int amount, LivingEntity entity) {
        for (EquipmentSlot s : EquipmentSlot.values()) {
            if (entity.getItemBySlot(s) == stack) {
                stack.hurtAndBreak(amount, entity, s);
                return;
            }
        }
        if (entity.level() instanceof net.minecraft.server.level.ServerLevel level) {
            stack.hurtAndBreak(amount, level, entity, item -> level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    net.minecraft.sounds.SoundEvents.ITEM_BREAK, entity.getSoundSource(), 0.8F, 0.8F + level.random.nextFloat() * 0.4F));
        }
    }

    // ------------------------------------------------------------------ spawning

    /** What the game told a mob it is being spawned with: 1.13's {@code onInitialSpawn(difficulty, data, tag)} passes only the difficulty on to its super call. */
    private record Spawning(net.minecraft.world.DifficultyInstance difficulty, java.lang.ref.WeakReference<net.minecraft.world.level.LevelAccessor> level,
            net.minecraft.world.entity.MobSpawnType reason) {}

    private static final ThreadLocal<Spawning> SPAWNING = new ThreadLocal<>();

    /** Before a mod's {@code onInitialSpawn}: a chunk being generated hands its region over, and the super call has to work in that region, not in the level. */
    public static net.minecraft.world.DifficultyInstance spawning(net.minecraft.world.level.LevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
            net.minecraft.world.entity.MobSpawnType reason) {
        SPAWNING.set(new Spawning(difficulty, new java.lang.ref.WeakReference<>(level), reason));
        return difficulty;
    }

    private static Spawning spawning(net.minecraft.world.DifficultyInstance difficulty) {
        Spawning now = SPAWNING.get();
        return now != null && difficulty != null && now.difficulty() == difficulty ? now : null;
    }

    /** The level a mob is spawned in: the one the game named with this difficulty, else the mob's own. */
    public static net.minecraft.world.level.ServerLevelAccessor spawnLevel(Entity entity, net.minecraft.world.DifficultyInstance difficulty) {
        Spawning now = spawning(difficulty);
        return now != null && now.level().get() instanceof net.minecraft.world.level.ServerLevelAccessor told ? told
                : (net.minecraft.world.level.ServerLevelAccessor) entity.level();
    }

    /** 1.13's {@code onInitialSpawn} was not told why; a mod that calls it puts the mob into the world itself. */
    public static net.minecraft.world.entity.MobSpawnType spawnReason(Entity entity, net.minecraft.world.DifficultyInstance difficulty) {
        Spawning now = spawning(difficulty);
        return now != null ? now.reason() : net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED;
    }

    /** {@code setDropItemsWhenDead(drop)}: 1.13.2's body is empty. */
    public static void dropItemsWhenDead(Entity entity, boolean drop) {}

    // ------------------------------------------------------------------ the bobber of a fishing rod

    /** {@code setLureSpeed(level)}: each level is 20 * 5 ticks less to wait. */
    public static void setLureSpeed(net.minecraft.world.entity.projectile.FishingHook hook, int level) {
        hook.lureSpeed = org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.lureTicks(level);
    }

    public static void setLuck(net.minecraft.world.entity.projectile.FishingHook hook, int level) {
        hook.luck = level;
    }

    // ------------------------------------------------------------------ methods that took plain numbers

    public static Vec3 vec(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    public static Vec3 vec(float x, float y, float z) {
        return new Vec3(x, y, z);
    }

    public static double x(Vec3 v) {
        return v.x;
    }

    public static double y(Vec3 v) {
        return v.y;
    }

    public static double z(Vec3 v) {
        return v.z;
    }

    public static float fx(Vec3 v) {
        return (float) v.x;
    }

    public static float fy(Vec3 v) {
        return (float) v.y;
    }

    public static float fz(Vec3 v) {
        return (float) v.z;
    }

    /** The (squared) distance {@code canDespawn()} was asked at: just beyond the 128 blocks where a mob goes at once. */
    public static double farAway(Entity mob) {
        return 128.0 * 128.0 + 1.0;
    }

    /** {@code arrow.onHitEntity(hit)} took the hit of any kind. */
    public static net.minecraft.world.phys.EntityHitResult entityHit(net.minecraft.world.phys.HitResult hit) {
        return hit instanceof net.minecraft.world.phys.EntityHitResult entity ? entity : new net.minecraft.world.phys.EntityHitResult(World1132.hitEntity(hit), hit.getLocation());
    }

    /** 1.13's {@code entity.moveRelative(strafe, up, forward, friction)}. */
    public static void moveRelative(Entity entity, float strafe, float up, float forward, float friction) {
        entity.moveRelative(friction, new net.minecraft.world.phys.Vec3(strafe, up, forward));
    }
}
