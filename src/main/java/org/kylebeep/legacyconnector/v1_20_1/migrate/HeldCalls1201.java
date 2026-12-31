package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;

/**
 * Mixin hooks of a call that passed or answered a registry object in 1.20.1 and has it in a {@link Holder} in 1.21.1 (attributes, effects, enchantments,
 * sounds, game events, armour materials...): what the old handler gets and what becomes of its answer (loader {@code CallShape1201.Row.held}).
 */
public final class HeldCalls1201 {
    private HeldCalls1201() {}

    /** The object in the holder, as 1.20.1's class of it. */
    @SuppressWarnings("unchecked")
    public static Object value(Holder<?> holder) {
        if (holder == null) return null;
        Object value = holder.value();
        if (value instanceof Enchantment) return LegacyEnchantments.legacy((Holder<Enchantment>) holder);
        if (value instanceof ArmorMaterial) return ArmorCompat.material((Holder<ArmorMaterial>) holder);
        if (value instanceof MapDecorationType) return LegacyMapDecorationType.of((Holder<MapDecorationType>) holder);
        return value;
    }

    /** The holder of the object a handler put in place of the one in {@code given}; the same object keeps its holder. */
    @SuppressWarnings("unchecked")
    public static Holder<?> replaced(Holder<?> given, Object value) {
        if (value == null) return null;
        if (given != null && value.equals(value(given))) return given;
        if (value instanceof LegacyEnchantment e) return MixinTargetCompat.withEnchantment((Holder<Enchantment>) given, e);
        if (value instanceof LegacyArmorMaterial m) return ArmorCompat.lookup(m);
        if (value instanceof LegacyMapDecorationType t) return LegacyMapDecorationType.holder(t);
        if (value instanceof net.minecraft.world.entity.ai.attributes.Attribute a) return HolderCompat.holder(a);
        return HolderCompat.holderOf(value);
    }

    /** {@link #replaced} for a call's answer: the handler's, and the holder the call made ({@code null} where the handler stands for the call). */
    public static Holder<?> answered(Object value, Holder<?> given) {
        return replaced(given, value);
    }

    /**
     * The {@code Operation} an old {@code @WrapOperation} handler gets.
     *
     * @param given the operands the game makes the call with
     * @param places per old operand, its place among them (comma separated), {@code h} before one that is in a holder; {@code >h} at the end when the call
     *        answers a holder
     */
    @SuppressWarnings("unchecked")
    public static <R> Operation<R> operation(Operation<R> original, Object[] given, String places) {
        boolean answersHolder = places.endsWith(">h");
        String named = answersHolder ? places.substring(0, places.length() - 2) : places;
        return old -> {
            String[] at = named.isEmpty() ? new String[0] : named.split(",");
            if (old.length != at.length) throw new IllegalArgumentException("Legacy Connector: the wrapped call takes " + at.length + " values, the mod passed " + old.length);
            Object[] now = given.clone();
            for (int i = 0; i < at.length; i++) {
                boolean held = at[i].charAt(0) == 'h';
                int place = Integer.parseInt(held ? at[i].substring(1) : at[i]);
                now[place] = held ? replaced((Holder<?>) given[place], old[i]) : old[i];
            }
            Object answer = original.call(now);
            return (R) (answersHolder ? value((Holder<?>) answer) : answer);
        };
    }
}
