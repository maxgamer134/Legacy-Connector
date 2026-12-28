package org.kylebeep.legacyconnector.v1_18_2.client;

import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.Level;

/** 1.18.2's {@code LightTexture.getBrightness(level, light)}: an instance method; 1.19's is static and takes the
 * level's dimension type (the same numbers: 1.18.2 read them from the type's ramp). Client only (LightTexture). */
public final class Light1182 {
    private Light1182() {}

    public static float getBrightness(LightTexture texture, Level level, int light) {
        return LightTexture.getBrightness(level.dimensionType(), light);
    }
}
