package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_14_4.client.DimensionSky1144;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimension1152;

/**
 * 1.14's {@code IEnviromentBlockReader} (Mojang {@code BlockAndBiomeGetter}): the view block colour handlers and block rendering get, with the biome and a packed
 * light value. 1.15 made it {@code ILightReader} ({@code BlockAndTintGetter}), which asks for a tint instead of the biome. The class is renamed onto
 * {@code BlockAndTintGetter} (forward/1.14.4/mc-classes.tsv), so a mod's colour handler implements the modern interface; the two methods 1.15 took away come here.
 */
public final class Env1144 {
    private Env1144() {}

    /** {@code getBiome(pos)}: from the level behind the view; a chunk-cache view (block rendering) has none, there the client level answers. */
    public static Biome getBiome(BlockAndTintGetter view, BlockPos pos) {
        if (view instanceof LevelReader level) return level.getBiome(pos).value();
        LevelReader level = clientLevel();
        if (level != null) return level.getBiome(pos).value();
        throw new IllegalStateException("no level to read the biome at " + pos + " from " + view.getClass().getName());
    }

    /** {@code getLightColor(pos, minBlockLight)}: sky light in the high 16 bits, block light (at least the given value) in the low, each times 16. */
    public static int getLightColor(BlockAndTintGetter view, BlockPos pos, int minBlockLight) {
        int sky = view.getBrightness(LightLayer.SKY, pos);
        int block = Math.max(view.getBrightness(LightLayer.BLOCK, pos), minBlockLight);
        return sky << 20 | block << 4;
    }

    /** {@code level.getSkyDarken(partialTicks)}: how bright the sky is (0.2 to 1) by the time and the weather; 1.14 answered on a server too. */
    public static float skyBrightness(Level level, float partialTick) {
        float light = Mth.clamp(Mth.cos(level.getTimeOfDay(partialTick) * Mth.TWO_PI) * 2.0F + 0.2F, 0.0F, 1.0F);
        light *= 1.0F - level.getRainLevel(partialTick) * 5.0F / 16.0F;
        light *= 1.0F - level.getThunderLevel(partialTick) * 5.0F / 16.0F;
        return light * 0.8F + 0.2F;
    }

    // Forge 28 let the dimension answer the four sky calls of a level; IForgeDimension's own answers were the level's ...Body methods, the game's values

    private static LegacyDimension1152 dimension(Level level) {
        return LegacyDimension1152.ofMod(level);
    }

    /** {@code level.getSkyDarken(partialTicks)}, Forge's {@code getSunBrightness}. */
    public static float skyDarken(Level level, float partialTick) {
        LegacyDimension1152 dimension = dimension(level);
        return dimension != null ? dimension.getSunBrightness(partialTick) : skyBrightness(level, partialTick);
    }

    /** {@code level.getStarBrightness(partialTicks)}. */
    public static float starBrightness(Level level, float partialTick) {
        LegacyDimension1152 dimension = dimension(level);
        return dimension != null ? dimension.getStarBrightness(partialTick) : starBrightnessBody(level, partialTick);
    }

    public static float starBrightnessBody(Level level, float partialTick) {
        float dark = Mth.clamp(1.0F - (Mth.cos(level.getTimeOfDay(partialTick) * Mth.TWO_PI) * 2.0F + 0.25F), 0.0F, 1.0F);
        return dark * dark * 0.5F;
    }

    /** {@code level.getSkyColor(pos, partialTicks)}: the client's; a server draws no sky (black). */
    public static Vec3 skyColor(Level level, BlockPos pos, float partialTick) {
        LegacyDimension1152 dimension = dimension(level);
        return dimension != null ? dimension.getSkyColor(pos, partialTick) : skyColorBody(level, pos, partialTick);
    }

    public static Vec3 skyColorBody(Level level, BlockPos pos, float partialTick) {
        return level.isClientSide() ? Client.skyColor(level, pos, partialTick) : Vec3.ZERO;
    }

    /** {@code level.getCloudColor(partialTicks)}, as the sky. */
    public static Vec3 cloudColor(Level level, float partialTick) {
        LegacyDimension1152 dimension = dimension(level);
        return dimension != null ? dimension.getCloudColor(partialTick) : cloudColorBody(level, partialTick);
    }

    public static Vec3 cloudColorBody(Level level, float partialTick) {
        return level.isClientSide() ? Client.cloudColor(level, partialTick) : Vec3.ZERO;
    }

    /** {@code level.getSkyFlashTime()}: the ticks a lightning flash still lights the sky. */
    public static int skyFlashTime(Level level) {
        return level.isClientSide() ? Client.skyFlashTime(level) : 0;
    }

    private static LevelReader clientLevel() {
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return Client.level();
        return null;
    }

    private static final class Client {
        static Vec3 skyColor(Level level, BlockPos pos, float partialTick) {
            return level instanceof net.minecraft.client.multiplayer.ClientLevel client ? DimensionSky1144.own(() -> client.getSkyColor(Vec3.atCenterOf(pos), partialTick)) : Vec3.ZERO;
        }

        static Vec3 cloudColor(Level level, float partialTick) {
            return level instanceof net.minecraft.client.multiplayer.ClientLevel client ? DimensionSky1144.own(() -> client.getCloudColor(partialTick)) : Vec3.ZERO;
        }

        static int skyFlashTime(Level level) {
            return level instanceof net.minecraft.client.multiplayer.ClientLevel client ? client.getSkyFlashTime() : 0;
        }

        static LevelReader level() {
            return net.minecraft.client.Minecraft.getInstance().level;
        }
    }
}
