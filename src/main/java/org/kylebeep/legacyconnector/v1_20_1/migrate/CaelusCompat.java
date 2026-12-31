package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.kylebeep.legacyconnector.util.Declared;

/** Caelus 3 (1.20.1) to 7 (1.21.1): the API moved to {@code com.illusivesoulworks.caelus} and hands out the flight attribute as a holder (reflection: no compile dependency). */
public final class CaelusCompat {
    private CaelusCompat() {}

    @SuppressWarnings("unchecked")
    public static Attribute flightAttribute(Object api) {
        try {
            return ((Holder<Attribute>) Declared.publicMethod(api.getClass(), "getFallFlyingAttribute").invoke(api)).value();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Caelus API without getFallFlyingAttribute", e);
        }
    }

    /** {@code CaelusApi.canFly(entity)}: true only when the API allows it, which is what {@code canFallFly(entity, false)} answers now. */
    public static boolean canFly(Object api, LivingEntity entity) {
        try {
            return (Boolean) Declared.publicMethod(api.getClass(), "canFallFly", LivingEntity.class, boolean.class).invoke(api, entity, false);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Caelus API without canFallFly", e);
        }
    }
}
