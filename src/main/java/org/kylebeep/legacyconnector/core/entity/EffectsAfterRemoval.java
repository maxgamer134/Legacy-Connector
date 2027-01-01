package org.kylebeep.legacyconnector.core.entity;

import java.util.LinkedHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * A mod takes an entity out of the world. The old game only marked it dead, and a mod may ask, save or spawn it after that; today's game empties a
 * mob's effects as it leaves ({@code LivingEntity.triggerOnDeathMobEffects}), so they are put back.
 */
public final class EffectsAfterRemoval {
    private EffectsAfterRemoval() {}

    public static void discard(Entity entity) {
        if (!(entity instanceof LivingEntity living) || living.getActiveEffectsMap().isEmpty()) {
            entity.discard();
            return;
        }
        var held = new LinkedHashMap<>(living.getActiveEffectsMap());
        // one that is gone already had its effects told so; a mod that removes it twice must not tell them again
        if (entity.isRemoved()) living.getActiveEffectsMap().clear();
        entity.discard();
        held.forEach(living.getActiveEffectsMap()::putIfAbsent);
    }
}
