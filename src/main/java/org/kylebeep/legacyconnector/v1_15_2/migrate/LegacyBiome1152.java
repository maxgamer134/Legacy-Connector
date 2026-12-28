package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeMembers1165;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165;

/**
 * The super class of a biome a 1.14/1.15 mod makes: {@code class MyBiome extends Biome { MyBiome() { super(new Biome.BiomeBuilder()...); addFeature(...);
 * addSpawn(...); } }}. 1.16 made biomes data and 1.21.1's class is final to mods, without that constructor, so the loader puts this class between
 * ({@code SuperStandIn1165Pass}). The game gets the biome as the data the layer writes when it is registered; what the mod adds to the object after the
 * super constructor (features, carvers, spawns, structures) is kept by object ({@link Biomes1152}) and joins the registry's biome when it loads.
 */
public class LegacyBiome1152 extends Biome {
    /** 1.15's {@code parent} (the biome this one is a variant of, by id), or null. */
    private final String parent;

    public LegacyBiome1152(BiomeBuilder builder) {
        this(builder, BiomeBuilder1152.of(builder));
    }

    private LegacyBiome1152(BiomeBuilder builder, BiomeBuilder1152.Values values) {
        this(built(builder, values), values);
    }

    private LegacyBiome1152(Biome built, BiomeBuilder1152.Values values) {
        super(built.getModifiedClimateSettings(), built.getSpecialEffects(), built.getGenerationSettings(), built.getMobSettings());
        parent = values.parent;
        BiomeTerrain1165.adopt(built, this, values.surface == null ? ConfiguredSurfaceBuilder1165.named("GRASS") : values.surface);
        if (values.category != null) BiomeMembers1165.setBiomeCategory(this, values.category);
        Biomes1152.subscribe();   // its colours are applied when it loads, also without additions
    }

    /** The parts of the biome: 1.15's builder had the water colours, the sky colour came from the temperature, the fog's was the dimension's. */
    private static Biome built(BiomeBuilder builder, BiomeBuilder1152.Values values) {
        builder.generationSettings(new BiomeGenerationSettings.PlainBuilder().build()).mobSpawnSettings(new MobSpawnSettings.Builder().build());
        // built once for the temperature the sky colour needs (the builder does not tell it)
        float temperature = BiomeTerrain1165.build(builder.specialEffects(effects(values, 0))).getBaseTemperature();
        return BiomeTerrain1165.build(builder.specialEffects(effects(values, skyColor(temperature))));
    }

    private static BiomeSpecialEffects effects(BiomeBuilder1152.Values values, int sky) {
        return new BiomeSpecialEffects.Builder().waterColor(values.waterColor).waterFogColor(values.waterFogColor).fogColor(0xC0D8FF).skyColor(sky)
                .ambientMoodSound(net.minecraft.world.attribute.AmbientMoodSettings.LEGACY_CAVE_SETTINGS).build();
    }

    /** 1.15's {@code Biome.calculateSkyColor()}. */
    static int skyColor(float temperature) {
        float f = net.minecraft.util.Mth.clamp(temperature / 3.0F, -1.0F, 1.0F);
        return net.minecraft.util.Mth.hsvToRgb(0.62222224F - f * 0.05F, 0.5F + f * 0.1F, 1.0F);
    }

    public String getParent() {
        return parent;
    }

    public boolean isMutated() {
        return parent != null;
    }

    /**
     * The colours of the biome when the mod's class overrides {@code getSkyColor()}, {@code getGrassColor(x, z)} or {@code getFoliageColor()}, or their 1.14 forms (1.15 asked
     * the biome; 1.16 made them data): the game's biome gets the constant. A grass colour that changes with the place is read once, at the origin.
     */
    BiomeSpecialEffects ownColors(BiomeSpecialEffects current) {
        net.minecraft.core.BlockPos origin = net.minecraft.core.BlockPos.ZERO;
        java.util.OptionalInt sky = overridden("getSkyColor") ? read(this::getSkyColor)
                : overridden("getSkyColor", float.class) ? read(() -> getSkyColor(getBaseTemperature())) : java.util.OptionalInt.empty();
        java.util.OptionalInt foliage = overridden("getFoliageColor") ? read(this::getFoliageColor)
                : overridden("getFoliageColor", net.minecraft.core.BlockPos.class) ? read(() -> getFoliageColor(origin)) : java.util.OptionalInt.empty();
        java.util.OptionalInt grass = overridden("getGrassColor", double.class, double.class) ? read(() -> getGrassColor(0.0D, 0.0D))
                : overridden("getGrassColor", net.minecraft.core.BlockPos.class) ? read(() -> getGrassColor(origin)) : java.util.OptionalInt.empty();
        if (sky.isEmpty() && foliage.isEmpty() && grass.isEmpty()) return null;
        BiomeSpecialEffects.Builder out = new BiomeSpecialEffects.Builder().fogColor(current.getFogColor()).waterColor(current.getWaterColor())
                .waterFogColor(current.getWaterFogColor()).skyColor(sky.orElse(current.getSkyColor()));
        current.getAmbientMoodSettings().ifPresent(out::ambientMoodSound);
        if (foliage.isPresent()) out.foliageColorOverride(foliage.getAsInt());
        if (grass.isPresent()) out.grassColorOverride(grass.getAsInt());
        return out.build();
    }

    // ------------------------------------------------------------------ 1.14's forms of the three questions, which a mod's biome overrides

    public int getGrassColor(net.minecraft.core.BlockPos pos) {
        return getGrassColor((double) pos.getX(), (double) pos.getZ());
    }

    public int getFoliageColor(net.minecraft.core.BlockPos pos) {
        return getFoliageColor();
    }

    public int getSkyColor(float temperature) {
        return skyColor(temperature);
    }

    /** 1.14's {@code biome.getGrassColor(pos)} of any biome. */
    public static int grassColor(Biome biome, net.minecraft.core.BlockPos pos) {
        return biome instanceof LegacyBiome1152 own ? own.getGrassColor(pos) : biome.getGrassColor(pos.getX(), pos.getZ());
    }

    /** 1.14's {@code biome.getFoliageColor(pos)} of any biome. */
    public static int foliageColor(Biome biome, net.minecraft.core.BlockPos pos) {
        return biome instanceof LegacyBiome1152 own ? own.getFoliageColor(pos) : biome.getFoliageColor();
    }

    /** 1.14's {@code biome.getSkyColor(temperature)} of any biome. */
    public static int skyColor(Biome biome, float temperature) {
        return biome instanceof LegacyBiome1152 own ? own.getSkyColor(temperature) : biome.getSkyColor();
    }

    private boolean overridden(String name, Class<?>... parameters) {
        try {
            Class<?> owner = Declared.publicMethod(getClass(), name, parameters).getDeclaringClass();
            return owner != Biome.class && owner != LegacyBiome1152.class;
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    private static java.util.OptionalInt read(java.util.function.IntSupplier color) {
        try {
            return java.util.OptionalInt.of(color.getAsInt() & 0xFFFFFF);
        } catch (RuntimeException | LinkageError e) {
            return java.util.OptionalInt.empty();   // a colour made of client classes, on a server
        }
    }
}
