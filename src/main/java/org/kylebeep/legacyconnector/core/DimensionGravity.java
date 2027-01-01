package org.kylebeep.legacyconnector.core;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

/**
 * The gravity of a legacy dimension whose provider names a reduction ({@code getGravity()}), for hosts where no coremod hook of the mod answers for it. The
 * reduction is a modifier that is not saved; the entity's own base value stays. Versions up to 0.6.3 wrote the base value instead, and that one is saved with
 * the entity: {@link #restoreBase} puts it back.
 */
public final class DimensionGravity {
    private static final double NORMAL = 0.08D;

    private DimensionGravity() {}

    /** Gravity of a living entity: 0.08 less the provider's reduction. */
    public static double living(float reduction) {
        return Math.max(0.002D, Math.min(0.2D, NORMAL - reduction));
    }

    /** What is given back to a falling item each tick, so that it falls with {@code max(0.002, 0.04 - reduction / 1.75)} (the 1.7.10 and 1.12.2 formula). */
    public static double givenToItem(float reduction) {
        return (0.03999999910593033D - Math.max(0.002D, 0.03999999910593033D - reduction / 1.75D)) * 0.98D;
    }

    /** Sets the level's reduction; null takes it away. */
    public static void apply(LivingEntity living, ResourceLocation id, Float reduction) {
        var attribute = living.getAttribute(Attributes.GRAVITY);
        if (attribute == null) return;
        if (reduction == null) {
            if (attribute.hasModifier(id)) attribute.removeModifier(id);
        } else {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(id, living(reduction) - NORMAL, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** A base value that is exactly what an older version wrote for one of this server's dimensions becomes the entity type's own again. */
    @SuppressWarnings("unchecked")
    public static void restoreBase(LivingEntity living, java.util.function.Function<ServerLevel, Float> reductionOf) {
        var attribute = living.getAttribute(Attributes.GRAVITY);
        if (attribute == null || living.getServer() == null) return;
        var type = (net.minecraft.world.entity.EntityType<? extends LivingEntity>) living.getType();
        double own = DefaultAttributes.hasSupplier(type) && DefaultAttributes.getSupplier(type).hasAttribute(Attributes.GRAVITY)
                ? DefaultAttributes.getSupplier(type).getBaseValue(Attributes.GRAVITY) : NORMAL;
        double base = attribute.getBaseValue();
        if (base == own) return;
        for (ServerLevel level : living.getServer().getAllLevels()) {
            Float reduction = reductionOf.apply(level);
            if (reduction != null && writtenBefore(base, reduction)) {
                attribute.setBaseValue(own);
                return;
            }
        }
    }

    static boolean writtenBefore(double base, float reduction) {
        return Math.abs(base - living(reduction)) < 1.0E-9D;
    }
}
