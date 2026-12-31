package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.advancements.critereon.EntityFlagsPredicate;
import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.core.HolderSet;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.food.FoodProperties;

/**
 * Factories for the 1.19.2/1.20.1 constructors of classes that are records in 1.21.1, used by the generated base class of a mod's subclass
 * ({@code RecordStandIns1165} in the loader): the base class builds the record here, then hands its parts to the record's own constructor, so the
 * mod's subclass is that record.
 */
public final class RecordFactories1201 {
    private RecordFactories1201() {}

    /**
     * {@code new FoodProperties(nutrition, saturationModifier, isMeat, canAlwaysEat, fastFood, effects)} (the constructor behind 1.19.2/1.20.1's builder):
     * the saturation is nutrition x modifier x 2 as the builder computes it, a fast food eats in 0.8 s instead of 1.6 s, and each (effect, chance) pair
     * becomes a possible effect (the effect a supplier in Forge's list, an instance in vanilla's). {@code isMeat} is kept as for foods built with the
     * builder ({@link FoodMeat1201}).
     */
    public static FoodProperties food(int nutrition, float saturationModifier, boolean isMeat, boolean canAlwaysEat, boolean fastFood, List<?> effects) {
        FoodProperties food = new FoodProperties(nutrition, FoodConstants.saturationByModifier(nutrition, saturationModifier), canAlwaysEat, fastFood ? 0.8F : 1.6F,
                Optional.empty(), possibleEffects(effects));
        return isMeat ? FoodMeat1201.mark(food) : food;
    }

    /** 1.20.1's (effect, chance) pairs of a food as 1.21.1's possible effects: the constructor's list, and what a mod food's own {@code getEffects()} answers. */
    public static List<FoodProperties.PossibleEffect> possibleEffects(List<?> effects) {
        List<FoodProperties.PossibleEffect> out = new ArrayList<>();
        if (effects != null) {
            for (Object o : effects) {
                if (!(o instanceof Pair<?, ?> pair)) continue;
                float chance = pair.getSecond() instanceof Number n ? n.floatValue() : 1F;
                Supplier<MobEffectInstance> effect;
                if (pair.getFirst() instanceof Supplier<?> s) effect = () -> (MobEffectInstance) s.get();
                else if (pair.getFirst() instanceof MobEffectInstance e) effect = () -> e;
                else continue;
                out.add(new FoodProperties.PossibleEffect(effect, chance));
            }
        }
        return List.copyOf(out);
    }

    /** {@code new EntityFlagsPredicate(isOnFire, isCrouching, isSprinting, isSwimming, isBaby)} (null = any): 1.21.1 adds on-ground and flying, left open. */
    public static EntityFlagsPredicate entityFlags(Boolean onFire, Boolean crouching, Boolean sprinting, Boolean swimming, Boolean baby) {
        return new EntityFlagsPredicate(Optional.empty(), Optional.ofNullable(onFire), Optional.ofNullable(crouching), Optional.ofNullable(sprinting),
                Optional.ofNullable(swimming), Optional.empty(), Optional.ofNullable(baby));
    }

    /**
     * {@code new EntityTypePredicate()} (an abstract class until 1.20.5, whose subclasses answer {@code matches(type)} themselves): a record with no types;
     * the subclass's own {@code matches} still decides, as every 1.21.1 caller asks it.
     */
    public static EntityTypePredicate entityTypes() {
        return new EntityTypePredicate(HolderSet.empty());
    }

    // ---- EntityFlagsPredicate.Builder fields: Boolean (null = any) until 1.20.5, Optional<Boolean> since; read and written by a mod's builder subclass

    private static final java.util.Map<String, java.lang.reflect.Field> FLAG_FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.lang.reflect.Field flagField(String name) {
        return FLAG_FIELDS.computeIfAbsent(name, n -> {
            try {
                java.lang.reflect.Field f = EntityFlagsPredicate.Builder.class.getDeclaredField(n);
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static Boolean flag(Object builder, String name) {
        try {
            Optional<Boolean> v = (Optional<Boolean>) flagField(name).get(builder);
            return v == null ? null : v.orElse(null);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static void setFlag(Object builder, String name, Boolean value) {
        try {
            flagField(name).set(builder, Optional.ofNullable(value));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Boolean builderIsOnFire(Object builder) {
        return flag(builder, "isOnFire");
    }

    public static void setBuilderIsOnFire(Object builder, Boolean value) {
        setFlag(builder, "isOnFire", value);
    }

    public static Boolean builderIsCrouching(Object builder) {
        return flag(builder, "isCrouching");
    }

    public static void setBuilderIsCrouching(Object builder, Boolean value) {
        setFlag(builder, "isCrouching", value);
    }

    public static Boolean builderIsSprinting(Object builder) {
        return flag(builder, "isSprinting");
    }

    public static void setBuilderIsSprinting(Object builder, Boolean value) {
        setFlag(builder, "isSprinting", value);
    }

    public static Boolean builderIsSwimming(Object builder) {
        return flag(builder, "isSwimming");
    }

    public static void setBuilderIsSwimming(Object builder, Boolean value) {
        setFlag(builder, "isSwimming", value);
    }

    public static Boolean builderIsBaby(Object builder) {
        return flag(builder, "isBaby");
    }

    public static void setBuilderIsBaby(Object builder, Boolean value) {
        setFlag(builder, "isBaby", value);
    }
}
