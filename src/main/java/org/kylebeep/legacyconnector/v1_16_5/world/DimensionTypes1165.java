package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Map;
import java.util.OptionalLong;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.kylebeep.legacyconnector.v1_17_1.world.BiomeZoomer1171;
import org.kylebeep.legacyconnector.v1_17_1.world.FuzzyOffsetBiomeZoomer1171;

/**
 * Forward stage A1: 1.16's dimension types. 1.16 built a dimension type with its constructor (protected: mods called it through an access transformer or
 * a subclass of their own) from the parts 1.21.1's record still has, plus three it lost: whether the dimension makes an ender dragon fight (1.21.1 makes
 * one for the end level only), its biome zoomer (1.21.1 zooms every dimension the same way) and a world 256 blocks high from y 0 (1.17 added the height
 * range). The constructors make the record for 0 to 256 and keep the two lost parts beside it (by identity), for {@code createDragonFight()} and
 * {@code getBiomeZoomer()}. 1.16's monster light rule (block and sky light together at most a random 0 to 7) is 1.21.1's {@code UniformInt(0, 7)} with
 * no separate block light limit (15). A mod's subclass of the type extends a generated base class (the loader's record stand-in) that makes the record
 * the same way. Also 1.16's default nether and end generators and dimensions.
 */
public final class DimensionTypes1165 {
    private record Lost(boolean createDragonFight, BiomeZoomer1171 zoomer) {
    }

    private static final Map<DimensionType, Lost> LOST = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private DimensionTypes1165() {
    }

    /** 1.16's {@code new DimensionType(fixedTime, skyLight, ceiling, ultraWarm, natural, scale, piglinSafe, bedWorks, anchorWorks, raids, logicalHeight, infiniburn, effects, ambientLight)}. */
    public static DimensionType create(OptionalLong fixedTime, boolean hasSkyLight, boolean hasCeiling, boolean ultraWarm, boolean natural, double coordinateScale,
            boolean piglinSafe, boolean bedWorks, boolean respawnAnchorWorks, boolean hasRaids, int logicalHeight, ResourceLocation infiniburn,
            ResourceLocation effectsLocation, float ambientLight) {
        return create(fixedTime, hasSkyLight, hasCeiling, ultraWarm, natural, coordinateScale, false, piglinSafe, bedWorks, respawnAnchorWorks, hasRaids,
                logicalHeight, FuzzyOffsetBiomeZoomer1171.INSTANCE, infiniburn, effectsLocation, ambientLight);
    }

    /** 1.16's sixteen-part constructor (with the dragon fight and the biome zoomer). */
    public static DimensionType create(OptionalLong fixedTime, boolean hasSkyLight, boolean hasCeiling, boolean ultraWarm, boolean natural, double coordinateScale,
            boolean createDragonFight, boolean piglinSafe, boolean bedWorks, boolean respawnAnchorWorks, boolean hasRaids, int logicalHeight,
            BiomeZoomer1171 zoomer, ResourceLocation infiniburn, ResourceLocation effectsLocation, float ambientLight) {
        DimensionType made = new DimensionType(fixedTime, hasSkyLight, hasCeiling, ultraWarm, natural, coordinateScale, bedWorks, respawnAnchorWorks, 0, 256,
                Math.max(0, Math.min(256, logicalHeight)), TagKey.create(Registries.BLOCK, infiniburn), effectsLocation, ambientLight,
                new DimensionType.MonsterSettings(piglinSafe, hasRaids, UniformInt.of(0, 7), 15));
        LOST.put(made, new Lost(createDragonFight, zoomer == null ? FuzzyOffsetBiomeZoomer1171.INSTANCE : zoomer));
        return made;
    }

    /** Called by a generated record stand-in after its super call: the subclass instance keeps what the factory-made record kept. */
    public static void adopt(DimensionType made, DimensionType self) {
        Lost lost = LOST.get(made);
        if (lost != null) LOST.put(self, lost);
    }

    /** 1.16's {@code createDragonFight()}: as made, else whether it is an end type (1.16's built-in end was the only one). */
    public static boolean createDragonFight(DimensionType type) {
        Lost lost = LOST.get(type);
        if (lost != null) return lost.createDragonFight();
        return BuiltinDimensionTypes.END_EFFECTS.equals(type.effectsLocation());
    }

    /** 1.16's {@code getBiomeZoomer()}: as made, else the fuzzy offset zoom 1.21.1 uses for every dimension. */
    public static BiomeZoomer1171 biomeZoomer(DimensionType type) {
        Lost lost = LOST.get(type);
        return lost != null ? lost.zoomer() : FuzzyOffsetBiomeZoomer1171.INSTANCE;
    }

    /** 1.16's {@code DimensionType.defaultNetherGenerator(biomes, noiseSettings, seed)}: the nether's multi-noise biomes on the nether noise settings. */
    public static ChunkGenerator defaultNetherGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed) {
        MultiNoiseBiomeSource source = MultiNoiseBiomeSource.createFromList(
                new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.NETHER, biomes.asLookup()).parameters());
        return gamesOwn(new NoiseBasedChunkGenerator(source, settings.getHolderOrThrow(NoiseGeneratorSettings.NETHER)));
    }

    /** 1.16's {@code DimensionType.defaultEndGenerator(biomes, noiseSettings, seed)}: the end's biomes on the end noise settings. */
    public static ChunkGenerator defaultEndGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed) {
        // a mod's mixin of 1.16's end source, with end biomes to place: the end is generated with that source
        if (EndBiomeSource1165.changed() && !EndBiomeSource1165.others(biomes).isEmpty()) {
            return new NoiseBasedChunkGenerator(new EndBiomeSource1165(biomes, seed), settings.getHolderOrThrow(NoiseGeneratorSettings.END));
        }
        return gamesOwn(new NoiseBasedChunkGenerator(TheEndBiomeSource.create(biomes.asLookup()), settings.getHolderOrThrow(NoiseGeneratorSettings.END)));
    }

    /** The generators the two methods above made for the game itself (by identity). */
    private static final java.util.Set<ChunkGenerator> GAMES_OWN = java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private static ChunkGenerator gamesOwn(ChunkGenerator made) {
        GAMES_OWN.add(made);
        return made;
    }

    /** True for the game's own nether or end generator, false for one a mod's mixin of the two methods answered instead (BYG's biome sources). */
    static boolean isGamesOwn(ChunkGenerator generator) {
        return GAMES_OWN.contains(generator);
    }

    /**
     * 1.16's {@code DimensionType.defaultDimensions(types, biomes, noiseSettings, seed)}: a registry with the nether and the end (1.16 added the
     * overworld through the world settings).
     */
    public static MappedRegistry<LevelStem> defaultDimensions(Registry<DimensionType> types, Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings,
            long seed) {
        MappedRegistry<LevelStem> out = new MappedRegistry<>(Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.experimental());
        // asked by the layer for the stems mods add at the end (ModDimensions1165): theirs only
        if (COLLECTING.get()) return out;
        out.register(LevelStem.NETHER, new LevelStem(types.getHolderOrThrow(BuiltinDimensionTypes.NETHER), defaultNetherGenerator(biomes, settings, seed)),
                RegistrationInfo.BUILT_IN);
        out.register(LevelStem.END, new LevelStem(types.getHolderOrThrow(BuiltinDimensionTypes.END), defaultEndGenerator(biomes, settings, seed)),
                RegistrationInfo.BUILT_IN);
        return out;
    }

    /** While {@link ModDimensions1165} asks mods' additions: {@link #defaultDimensions} leaves the game's own stems out. */
    static final ThreadLocal<Boolean> COLLECTING = ThreadLocal.withInitial(() -> false);

    /**
     * 1.16's {@code DimensionType.registerBuiltin(registries)}: registered the game's dimension types into the registry holder and returned it. 1.21.1's
     * types are data; this answers the holder as it is. A mod's mixin of the 1.16 method applies here (mixin-targets C row), and the layer calls it
     * when it writes the data pack ({@link ModDimensions1165}), so what the mod registers becomes a {@code dimension_type} file.
     */
    public static net.minecraft.core.RegistryAccess registerBuiltin(net.minecraft.core.RegistryAccess registries) {
        return registries;
    }

    /**
     * A dimension type as the holder 1.18+ takes: the registered holder when the server, or the world being created or loaded, knows the type, else a direct
     * one. A world saved with a direct type cannot be joined again: the type has no number to send to the client.
     */
    public static Holder<DimensionType> holder(MinecraftServer server, DimensionType type) {
        if (server == null) server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            Registry<DimensionType> registry = server.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE);
            var key = registry.getResourceKey(type);
            if (key.isPresent()) return registry.getHolderOrThrow(key.get());
            var constant = RegistrySuppliers1165.constantName(type);
            if (constant != null && registry.containsKey(constant)) return registry.getHolderOrThrow(constant);
        }
        net.minecraft.core.HolderLookup.Provider loading = Generators1165.worldRegistries();
        if (loading != null) {
            var known = loading.lookup(Registries.DIMENSION_TYPE).flatMap(l -> l.listElements().filter(h -> h.value() == type).findFirst());
            if (known.isPresent()) return known.get();
            var constant = RegistrySuppliers1165.constantName(type);
            if (constant != null) {
                var named = loading.lookup(Registries.DIMENSION_TYPE).flatMap(l -> l.get(constant));
                if (named.isPresent()) return named.get();
            }
        }
        return Holder.direct(type);
    }

    /** 1.17's {@code DimensionType.create(...)}: 1.16's parts and the heights. A height the game does not take throws, as it did there. */
    public static DimensionType create(OptionalLong fixedTime, boolean hasSkyLight, boolean hasCeiling, boolean ultraWarm, boolean natural, double coordinateScale,
            boolean createDragonFight, boolean piglinSafe, boolean bedWorks, boolean respawnAnchorWorks, boolean hasRaids, int minY, int height, int logicalHeight,
            BiomeZoomer1171 zoomer, ResourceLocation infiniburn, ResourceLocation effectsLocation, float ambientLight) {
        DimensionType made = new DimensionType(fixedTime, hasSkyLight, hasCeiling, ultraWarm, natural, coordinateScale, bedWorks, respawnAnchorWorks, minY, height,
                logicalHeight, TagKey.create(Registries.BLOCK, infiniburn), effectsLocation, ambientLight,
                new DimensionType.MonsterSettings(piglinSafe, hasRaids, UniformInt.of(0, 7), 15));
        LOST.put(made, new Lost(createDragonFight, zoomer == null ? FuzzyOffsetBiomeZoomer1171.INSTANCE : zoomer));
        return made;
    }
}
