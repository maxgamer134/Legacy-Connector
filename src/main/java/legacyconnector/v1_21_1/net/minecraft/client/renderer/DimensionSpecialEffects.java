package legacyconnector.v1_21_1.net.minecraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Sky, fog and cloud rules of a dimension, as in Minecraft 1.21.1 and older. Newer versions keep them in the dimension's data. */
public abstract class DimensionSpecialEffects {
    private static final Map<Identifier, DimensionSpecialEffects> EFFECTS = new ConcurrentHashMap<>();
    private static final DimensionSpecialEffects OVERWORLD = new OverworldEffects();

    static {
        EFFECTS.put(Identifier.withDefaultNamespace("overworld"), OVERWORLD);
        EFFECTS.put(Identifier.withDefaultNamespace("the_nether"), new NetherEffects());
        EFFECTS.put(Identifier.withDefaultNamespace("the_end"), new EndEffects());
    }

    private final float[] sunrise = new float[4];
    private final float cloudLevel;
    private final boolean hasGround;
    private final SkyType skyType;
    private final boolean forceBrightLightmap;
    private final boolean constantAmbientLight;

    public DimensionSpecialEffects(float cloudLevel, boolean hasGround, SkyType skyType, boolean forceBrightLightmap, boolean constantAmbientLight) {
        this.cloudLevel = cloudLevel;
        this.hasGround = hasGround;
        this.skyType = skyType;
        this.forceBrightLightmap = forceBrightLightmap;
        this.constantAmbientLight = constantAmbientLight;
    }

    /** The effects registered under that name; the overworld's for an unknown one, as before. */
    public static DimensionSpecialEffects byId(@Nullable Identifier id) {
        return id == null ? OVERWORLD : EFFECTS.getOrDefault(id, OVERWORLD);
    }

    public static void register(Identifier id, DimensionSpecialEffects effects) {
        EFFECTS.put(id, effects);
    }

    public float @Nullable [] getSunriseColor(float timeOfDay, float partialTick) {
        float height = Mth.cos(timeOfDay * Mth.TWO_PI);
        if (height < -0.4f || height > 0.4f) return null;
        float t = height / 0.4f * 0.5f + 0.5f;
        float alpha = 1.0f - (1.0f - Mth.sin(t * Mth.PI)) * 0.99f;
        sunrise[0] = t * 0.3f + 0.7f;
        sunrise[1] = t * t * 0.7f + 0.2f;
        sunrise[2] = 0.2f;
        sunrise[3] = alpha * alpha;
        return sunrise;
    }

    public float getCloudHeight() {
        return cloudLevel;
    }

    public boolean hasGround() {
        return hasGround;
    }

    public abstract Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness);

    public abstract boolean isFoggyAt(int x, int z);

    public SkyType skyType() {
        return skyType;
    }

    public boolean forceBrightLightmap() {
        return forceBrightLightmap;
    }

    public boolean constantAmbientLight() {
        return constantAmbientLight;
    }

    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack pose, double x, double y, double z, Matrix4f view,
            Matrix4f projection) {
        return false;
    }

    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view, Camera camera, Matrix4f projection, boolean foggy,
            Runnable setupFog) {
        return false;
    }

    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture light, double x, double y, double z) {
        return false;
    }

    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return false;
    }

    public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightRedFlicker, float skyLight, int pixelX,
            int pixelY, Vector3f colors) {
    }

    public enum SkyType {
        NONE,
        NORMAL,
        END
    }

    public static class OverworldEffects extends DimensionSpecialEffects {
        public static final int CLOUD_LEVEL = 192;

        public OverworldEffects() {
            super(192.0f, true, SkyType.NORMAL, false, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
            return color.multiply(brightness * 0.94f + 0.06f, brightness * 0.94f + 0.06f, brightness * 0.91f + 0.09f);
        }

        @Override
        public boolean isFoggyAt(int x, int z) {
            return false;
        }
    }

    public static class NetherEffects extends DimensionSpecialEffects {
        public NetherEffects() {
            super(Float.NaN, true, SkyType.NONE, false, true);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
            return color;
        }

        @Override
        public boolean isFoggyAt(int x, int z) {
            return true;
        }
    }

    public static class EndEffects extends DimensionSpecialEffects {
        public EndEffects() {
            super(Float.NaN, false, SkyType.END, true, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
            return color.scale(0.15f);
        }

        @Override
        public boolean isFoggyAt(int x, int z) {
            return false;
        }

        @Override
        public float @Nullable [] getSunriseColor(float timeOfDay, float partialTick) {
            return null;
        }
    }
}
