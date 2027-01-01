package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;

/**
 * Effects without a colour. Until 1.20.1 {@code LivingEntity.tickEffects} drew the swirls round a mob only while the mixed colour of its effects was above
 * 0, so a mod's effect with the colour 0 showed none. Today every visible effect has particles of its own, and such an effect gives off black ones.
 */
public final class ColourlessEffects {
    private ColourlessEffects() {}

    /** The effects that may give off particles: all but the hosted mods' effects of colour 0; the same collection when none is left out. */
    public static Collection<MobEffectInstance> withParticles(Collection<MobEffectInstance> effects) {
        List<MobEffectInstance> shown = null;
        for (MobEffectInstance effect : effects) {
            if (!hidden(effect)) continue;
            if (shown == null) shown = new ArrayList<>(effects);
            shown.remove(effect);
        }
        return shown == null ? effects : shown;
    }

    private static boolean hidden(MobEffectInstance instance) {
        var effect = instance.getEffect().value();
        if ((effect.getColor() & 0xFFFFFF) != 0) return false;
        var id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        return id != null && LegacyProblems.isLegacyNamespace(id.getNamespace());
    }
}
