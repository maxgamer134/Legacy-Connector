package org.kylebeep.legacyconnector.core.host;

import java.lang.reflect.Field;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/** Limits an old mod gave one of the game's attributes (it writes the private fields of the old attribute), carried to the modern attribute, which does the clamping. */
public final class AttributeLimits {
    private AttributeLimits() {}

    private static final class Fields {
        static final Field MIN = ObfuscationReflectionHelper.findField(RangedAttribute.class, "minValue");
        static final Field MAX = ObfuscationReflectionHelper.findField(RangedAttribute.class, "maxValue");
    }

    /**
     * Only the limit the mod changed: the modern game's own limits are not all the old ones. The range only ever grows: another mod may have widened it
     * further, and its mobs keep that.
     */
    public static void carry(Holder<Attribute> modern, boolean minChanged, double min, boolean maxChanged, double max) {
        if (modern == null || !(modern.value() instanceof RangedAttribute ranged)) return;
        try {
            if (minChanged && min < ranged.getMinValue()) Fields.MIN.setDouble(ranged, min);
            if (maxChanged && max > ranged.getMaxValue()) Fields.MAX.setDouble(ranged, max);
        } catch (IllegalAccessException | RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Could not give {} the limits {} to {} a mod set: {}", modern, min, max, e.toString());
        }
    }
}
