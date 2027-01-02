package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * A step height a legacy mod gave an entity that is not living. Legacy entities kept the step height in a field of every entity ({@code stepHeight},
 * {@code maxUpStep}); 1.21.1 keeps it only as the STEP_HEIGHT attribute of living entities, and {@code Entity.maxUpStep()} answers the constant 0 for
 * the rest. A mod's write is kept here, and {@code Entity.maxUpStep()} answers it when one was set (mixin {@code EntityStepHeightMixin}); a subclass
 * that overrides {@code maxUpStep()} (minecarts, living entities) keeps its own answer.
 */
public final class LegacyStepHeight {
    private LegacyStepHeight() {}

    /** Implemented by every {@link Entity} (mixin). */
    public interface Holder {
        float legacyconnector$stepHeight();

        void legacyconnector$setStepHeight(float height);
    }

    /**
     * What a mod's read of the old field answers. Not {@code maxUpStep()} for a living entity: that asks for the controlling passenger, which the field never
     * did, and a mod reads it while the entity is still being built (a pig has no saddle state yet: {@code NullPointerException}).
     */
    public static float field(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return entity.maxUpStep();
        var attributes = living.getAttributes();
        return attributes != null && attributes.hasAttribute(Attributes.STEP_HEIGHT) ? (float) living.getAttributeValue(Attributes.STEP_HEIGHT) : 0.6F;
    }

    /** Sets the step height of an entity that is not living (a living entity's goes to its attribute, which the caller sets). */
    public static void set(Entity entity, float height) {
        if (entity instanceof Holder holder) holder.legacyconnector$setStepHeight(height);
    }

    /** The step height a mod set, or NaN when none was set. */
    public static float get(Entity entity) {
        return entity instanceof Holder holder ? holder.legacyconnector$stepHeight() : Float.NaN;
    }
}
