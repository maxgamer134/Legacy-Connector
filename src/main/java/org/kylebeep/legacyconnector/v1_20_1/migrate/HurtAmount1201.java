package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * The {@code amount} of {@code actuallyHurt(DamageSource, float)}. Up to 1.20.1 the method kept the hit in that variable: the hurt event, the armor and the
 * enchantments each read it and stored what they left, so a mod changed a hit by changing the variable, or by passing another amount to {@code super}. NeoForge
 * 21.1 reads the {@link DamageContainer} instead and never the variable. Here the variable holds the same steps again, and an amount that is not the one the
 * layer or the game put there is a mod's: it goes into the container before the next step reads that.
 *
 * <p>The amount is set, not added or scaled, so nothing counts twice when a listener or the container's own functions change the hit as well. Only entities
 * whose hit an old mod can touch are looked at ({@link #watched}); for all others the variable and the container stay as NeoForge has them.
 */
public final class HurtAmount1201 {
    /** The amount the variable holds while no mod has changed it; every {@link DamageContainer} has it (by mixin), at first the amount it was made with. */
    public interface Passed {
        float lc$passed();

        void lc$passed(float amount);
    }

    private static final ClassValue<Boolean> WATCHED = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return touched(type);
        }
    };

    private HurtAmount1201() {
    }

    /** Whether the entity's class is an old mod's, or an old mod's mixin has to do with the hits of it or of a class above it. */
    static boolean touched(Class<?> type) {
        for (Class<?> c = type; c != null && LivingEntity.class.isAssignableFrom(c); c = c.getSuperclass()) {
            if (LegacyHookTargets.changesHits(c.getName().replace('.', '/')) || LegacyCallers.fromTranslatedJar(c)) return true;
        }
        return false;
    }

    private static boolean watched(LivingEntity entity) {
        return WATCHED.get(entity.getClass());
    }

    /** {@code hurt} gave the container this amount and passes the same one on. */
    public static void given(DamageContainer container, float amount) {
        if (container instanceof Passed p) p.lc$passed(amount);
    }

    /** {@code hurt}, inside the time after another hit: it passes on what is above that one. */
    public static void aboveLastHit(DamageContainer container, float lastHurt) {
        if (container instanceof Passed p) p.lc$passed(p.lc$passed() - lastHurt);
    }

    /** The start of the method, up to the hurt event with its listeners; false when the method is to stop there. */
    public static boolean start(LivingEntity entity, DamageSource source, DamageContainer container, LocalFloatRef amount) {
        boolean watched = watched(entity);
        float left = DamageHooks1201.hurt(entity, source, container, before(watched, container, amount.get()));
        put(watched, container, amount, left);
        return !(left <= 0);
    }

    /** What the next step takes: {@code damage}, read from the container, or the amount a mod put into the variable since the last step. */
    public static float next(LivingEntity entity, DamageContainer container, LocalFloatRef amount, float damage) {
        return next(watched(entity), container, amount, damage);
    }

    static float next(boolean watched, DamageContainer container, LocalFloatRef amount, float damage) {
        if (!changed(watched, container, amount.get())) {
            put(watched, container, amount, damage);
            return damage;
        }
        float own = amount.get();
        container.setNewDamage(own);
        given(container, own);
        return own;
    }

    /** A step of the method stored what it left of the hit. */
    public static void left(LivingEntity entity, DamageContainer container, LocalFloatRef amount, float left) {
        put(watched(entity), container, amount, left);
    }

    /** The hit is over: another call for the same container (an override that calls {@code super} twice) is a hit of its own, whatever its amount. */
    public static void done(DamageContainer container) {
        given(container, Float.NaN);
    }

    static float before(boolean watched, DamageContainer container, float amount) {
        return changed(watched, container, amount) ? amount : container.getNewDamage();
    }

    static void put(boolean watched, DamageContainer container, LocalFloatRef amount, float left) {
        if (!watched) return;
        amount.set(left);
        given(container, left);
    }

    private static boolean changed(boolean watched, DamageContainer container, float amount) {
        return watched && container instanceof Passed p && amount != p.lc$passed();
    }
}
