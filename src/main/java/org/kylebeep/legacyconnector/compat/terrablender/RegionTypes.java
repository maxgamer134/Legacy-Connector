package org.kylebeep.legacyconnector.compat.terrablender;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Set;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import terrablender.api.RegionType;
import terrablender.api.SurfaceRuleManager.RuleCategory;

/**
 * Region types a mod added to TerraBlender's enum (a dimension of its own with regions). TerraBlender 3 (1.16.5 to 1.20.1) prepared the biomes of any
 * type and left the surface rules to the type: the noise settings were told the type ({@code setRegionType}) and every type but the nether's got the
 * overworld's rules unless the mod's own mixin answered first. TerraBlender 4 tells the settings a rule category and refuses to start the server for a
 * type it does not know. Only loaded with TerraBlender.
 */
public final class RegionTypes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TerraBlender");
    /** The types TerraBlender itself has (END is no region type of 4.1, but would be its own if it became one). */
    private static final Set<String> OWN = Set.of("OVERWORLD", "NETHER", "END");

    private RegionTypes() {}

    public static boolean added(RegionType type) {
        return type != null && !OWN.contains(type.name());
    }

    /** The ordinal TerraBlender's own choice of a category may see: an added type passes as the overworld, as it did in TerraBlender 3. */
    public static int knownOrdinal(RegionType type) {
        return added(type) ? RegionType.OVERWORLD.ordinal() : type.ordinal();
    }

    /** The rule category of a type: for an added one the category the mod added under the same name, else {@code chosen}. */
    public static RuleCategory category(RegionType type, RuleCategory chosen) {
        if (added(type)) {
            for (RuleCategory c : RuleCategory.values()) if (c.name().equals(type.name())) return c;
        }
        return chosen;
    }

    /**
     * TerraBlender 3's {@code IExtendedNoiseGeneratorSettings.setRegionType}: gone from the 4.x interface, but a mod's mixin written for 3.x still puts it
     * on the noise settings and waits for the call to use the mod's own surface rules.
     */
    public static void tell(Object settings, RegionType type) {
        if (type == null) return;
        Method old;
        try {
            old = Declared.publicMethod(settings.getClass(), "setRegionType", RegionType.class);
        } catch (NoSuchMethodException none) {
            return;
        }
        try {
            old.invoke(settings, type);
        } catch (IllegalAccessException | InvocationTargetException e) {
            LOG.warn("The noise settings did not take the region type {}; a mod's surface rules for it may be missing", type, e);
        }
    }
}
