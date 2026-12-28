package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * The knockback an arrow carried until 1.20.1 ({@code AbstractArrow.knockback}, {@code setKnockback}, {@code getKnockback}). A bow with Punch set it on the
 * arrow it shot, a mob's bow did so in {@code setEnchantmentEffectsFromEntity}, and {@code onHitEntity} pushed the target by it. 1.21.1 has no such number:
 * {@code doKnockback} asks the enchantments of the weapon that shot the arrow. So
 * <ul>
 *   <li>a number a mod set on an arrow is the one used at the hit, in place of the weapon's (the old setter replaced the value as well);</li>
 *   <li>an arrow class with its own {@code setKnockback} (one that takes no Punch, or adds to it) is told the Punch level of the bow that shot it, and
 *       only what it passes on counts; so is an arrow that already has a number, which Punch replaced.</li>
 * </ul>
 * Every other arrow keeps the game's own rule. The number was never saved with the arrow, and is not here either.
 */
public final class ArrowKnockback1201 {
    private ArrowKnockback1201() {}

    /** By identity (weak keys), and safe across threads. */
    private static final Map<Object, Integer> SET = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Per class: a mod's own {@code setKnockback(int)}. */
    private static final ClassValue<Optional<MethodHandle>> OWN = new ClassValue<>() {
        @Override
        protected Optional<MethodHandle> computeValue(Class<?> type) {
            OwnMethods1201.Own own = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "setKnockback", void.class, int.class);
            return own == null ? Optional.empty() : Optional.of(own.handle());
        }
    };

    /** {@code arrow.setKnockback(n)}: the arrow's own method if its class has one. */
    static void set(Object arrow, int knockback) {
        if (arrow == null) return;
        MethodHandle own = OWN.get(arrow.getClass()).orElse(null);
        if (own == null) {
            store(arrow, knockback);
            return;
        }
        try {
            own.invoke(arrow, knockback);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** The game's own {@code setKnockback(n)}: what {@code super.setKnockback(n)} reaches. */
    static void store(Object arrow, int knockback) {
        if (arrow != null) SET.put(arrow, knockback);
    }

    /** {@code arrow.getKnockback()}: the number set, else the Punch level of the bow that shot it, which the bow would have set. */
    static int get(AbstractArrow arrow) {
        if (arrow == null) return 0;
        Integer set = SET.get(arrow);
        if (set != null) return set;
        return OWN.get(arrow.getClass()).isPresent() ? 0 : punch(arrow, arrow.getWeaponItem());
    }

    /** What pushes the target of a hit; {@code enchanted}: what 1.21.1 reads from the weapon. */
    public static double atHit(Object arrow, double enchanted) {
        Integer set = SET.get(arrow);
        if (set != null) return set;
        return OWN.get(arrow.getClass()).isPresent() ? 0 : enchanted;
    }

    /** A bow made this arrow for a shot. */
    public static void shot(AbstractArrow arrow, ItemStack bow) {
        if (OWN.get(arrow.getClass()).isEmpty() && !SET.containsKey(arrow)) return;
        int punch = punch(arrow, bow);
        if (punch > 0) set(arrow, punch);
    }

    private static int punch(AbstractArrow arrow, ItemStack bow) {
        if (bow == null || bow.isEmpty()) return 0;
        return arrow.level().registryAccess().lookup(Registries.ENCHANTMENT).flatMap(all -> all.get(Enchantments.PUNCH))
                .map(punch -> EnchantmentHelper.getItemEnchantmentLevel(punch, bow)).orElse(0);
    }
}
