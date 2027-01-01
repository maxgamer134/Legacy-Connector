package org.kylebeep.legacyconnector.core.host;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * The reach old mods know. The old server counted 5 blocks in every game mode, and outside creative the client took half a block off it. The modern
 * attribute is what the client had left (4.5), and creative mode puts the half block back with a modifier of its own.
 */
public final class BlockReach {
    private static final double OUTSIDE_CREATIVE = 0.5D;
    private static final ResourceLocation CREATIVE = ResourceLocation.withDefaultNamespace("creative_mode_block_range");

    private BlockReach() {}

    public static boolean is(AttributeInstance modern) {
        return modern != null && modern.getAttribute().value() == Attributes.BLOCK_INTERACTION_RANGE.value();
    }

    /** The modifier of creative mode, which no old mod knew. */
    public static boolean hidden(AttributeModifier modifier) {
        return modifier.id().equals(CREATIVE);
    }

    public static double base(AttributeInstance modern) {
        return modern.getBaseValue() + OUTSIDE_CREATIVE;
    }

    public static void setBase(AttributeInstance modern, double old) {
        org.kylebeep.legacyconnector.core.ModBaseValues.set(modern, old - OUTSIDE_CREATIVE);
    }

    /** The old value: the modifiers over the old base, in the order both games apply them. */
    public static double value(AttributeInstance modern) {
        double added = base(modern);
        for (var m : modern.getModifiers()) if (m.operation() == AttributeModifier.Operation.ADD_VALUE && !hidden(m)) added += m.amount();
        double value = added;
        for (var m : modern.getModifiers()) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE && !hidden(m)) value += added * m.amount();
        for (var m : modern.getModifiers()) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL && !hidden(m)) value *= 1.0D + m.amount();
        return modern.getAttribute().value().sanitizeValue(value);
    }

    public static void removeModifiers(AttributeInstance modern) {
        var creative = modern.getModifier(CREATIVE);
        modern.removeModifiers();
        if (creative != null) modern.addTransientModifier(creative);
    }

    public static double of(LivingEntity player) {
        var modern = player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        return modern == null ? 5.0D : value(modern);
    }

    public static void set(LivingEntity player, double reach) {
        var modern = player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        if (modern != null) setBase(modern, reach);
    }
}
