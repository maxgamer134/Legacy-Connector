package org.kylebeep.legacyconnector.client;

import net.minecraft.client.multiplayer.ClientLevel;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_14_4.client.DimensionSky1144;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;

/**
 * Whether a hosted mod has a say in the light map, which then is made again every tick, as in the game. A performance mod makes it only when the time of
 * day or an effect it knows of changed; a mod's hook or dimension may follow anything else.
 */
public final class LightMapTicks {
    private static final ClassValue<Boolean> OF_HOSTED_MOD = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return LegacyDimensionEffects.class.isAssignableFrom(type) || LegacyDimensionEffects1122.class.isAssignableFrom(type) || LegacyCallers.fromTranslatedJar(type);
        }
    };

    private LightMapTicks() {}

    public static boolean needed(ClientLevel level) {
        return hooked() || level != null && (ofHostedMod(level.effects()) || DimensionSky1144.hasOwn(level));
    }

    static boolean ofHostedMod(Object effects) {
        return effects != null && OF_HOSTED_MOD.get(effects.getClass());
    }

    private static boolean hooked() {
        return CoremodLightmap1122.any() || CoremodLightmap1122.WORLD_BRIGHTNESS_1710.listed() || CoremodSites1122.WORLD_BRIGHTNESS.listed()
                || CoremodSites1122.SKY_BRIGHTNESS_SCALE.listed() || CoremodSites1122.SKY_BRIGHTNESS_FLOOR.listed()
                || CoremodSites.Client.NIGHT_VISION_ACTIVE.listed() || CoremodSites.Client.NIGHT_VISION_GATE.listed() || CoremodSites.Client.NIGHT_VISION_AMOUNT.listed();
    }
}
