package org.kylebeep.legacyconnector.v1_18_2.world;

import com.mojang.serialization.Lifecycle;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import org.kylebeep.legacyconnector.v1_16_5.world.DimensionTypes1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.18.2's dimension types made in code. 1.18.2 built a dimension type with {@code DimensionType.create} from the parts 1.21.1's record still has, plus
 * whether the dimension makes an ender dragon fight (1.21.1 makes one for the end only), kept beside the record by identity for {@code
 * createDragonFight()}. 1.18.2's monster light rule (the brighter of sky and block light at most a random 0 to 7) is 1.21.1's {@code UniformInt(0, 7)}
 * with no separate block light limit (15). Also the layer's stand-ins of {@code DimensionType.registerBuiltin} and {@code defaultDimensions}, gone since
 * 1.19 (dimension types and dimensions are data): a mod's mixin of them (mixin-targets C rows) runs where {@link ModDimensions1182} writes them as data.
 */
public final class DimensionTypes1182 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");
    private static final Map<DimensionType, Boolean> DRAGON_FIGHT = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    /** The game's own nether and end stems {@link #defaultDimensions} made (by identity): a mod's stem under the same key replaced one of them. */
    private static final Set<LevelStem> GAMES_OWN = java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private DimensionTypes1182() {
    }

    /**
     * 1.18.2's {@code DimensionType.create(fixedTime, skyLight, ceiling, ultraWarm, natural, scale, dragonFight, piglinSafe, bedWorks, anchorWorks,
     * raids, minY, height, logicalHeight, infiniburn, effects, ambientLight)}.
     */
    public static DimensionType create(OptionalLong fixedTime, boolean hasSkyLight, boolean hasCeiling, boolean ultraWarm, boolean natural, double coordinateScale,
            boolean createDragonFight, boolean piglinSafe, boolean bedWorks, boolean respawnAnchorWorks, boolean hasRaids, int minY, int height, int logicalHeight,
            TagKey<Block> infiniburn, Identifier effectsLocation, float ambientLight) {
        DimensionType made = new DimensionType(fixedTime, hasSkyLight, hasCeiling, ultraWarm, natural, coordinateScale, bedWorks, respawnAnchorWorks, minY, height,
                logicalHeight, infiniburn, effectsLocation, ambientLight, new DimensionType.MonsterSettings(piglinSafe, hasRaids, UniformInt.of(0, 7), 15));
        DRAGON_FIGHT.put(made, createDragonFight);
        return made;
    }

    /** 1.18.2's {@code createDragonFight()}: as made, else whether it is an end type (1.18.2's built-in end was the only one). */
    public static boolean createDragonFight(DimensionType type) {
        Boolean made = DRAGON_FIGHT.get(type);
        if (made != null) return made;
        return DimensionTypes1165.createDragonFight(type);
    }

    /**
     * 1.18.2's {@code DimensionType.registerBuiltin(registries)}: registered the game's dimension types into the writable access and returned it. 1.21.1's
     * types are data: the access the layer passes already holds them ({@link ModDimensions1182}), and the mods' mixins add theirs at its end.
     */
    public static WritableAccess1182 registerBuiltin(WritableAccess1182 registries) {
        return registries;
    }

    /** 1.18.2's {@code DimensionType.defaultDimensions(registries, seed)}: {@link #defaultDimensions(RegistryAccess, long, boolean)} with cached biome sources. */
    public static Registry<LevelStem> defaultDimensions(RegistryAccess registries, long seed) {
        return defaultDimensions(registries, seed, true);
    }

    /**
     * 1.18.2's {@code DimensionType.defaultDimensions(registries, seed, cached)}: a registry with the nether and the end (the world settings added the
     * overworld). A stem whose parts the registries lack is left out (the layer writes the mods' stems only; the game's own come from data).
     */
    public static Registry<LevelStem> defaultDimensions(RegistryAccess registries, long seed, boolean cached) {
        MappedRegistry<LevelStem> out = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.experimental());
        gamesOwn(out, LevelStem.NETHER, registries, BuiltinDimensionTypes.NETHER, () -> DimensionTypes1165.defaultNetherGenerator(
                registries.registryOrThrow(Registries.BIOME), registries.registryOrThrow(Registries.NOISE_SETTINGS), seed));
        gamesOwn(out, LevelStem.END, registries, BuiltinDimensionTypes.END, () -> DimensionTypes1165.defaultEndGenerator(
                registries.registryOrThrow(Registries.BIOME), registries.registryOrThrow(Registries.NOISE_SETTINGS), seed));
        return out;
    }

    private static void gamesOwn(MappedRegistry<LevelStem> out, ResourceKey<LevelStem> key, RegistryAccess registries, ResourceKey<DimensionType> type,
            java.util.function.Supplier<ChunkGenerator> generator) {
        try {
            LevelStem stem = new LevelStem(registries.registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(type), generator.get());
            GAMES_OWN.add(stem);
            out.register(key, stem, RegistrationInfo.BUILT_IN);
        } catch (RuntimeException e) {
            LOG.debug("1.18.2 default dimension {} left out: {}", key.location(), e.toString());
        }
    }

    /** True for a stem {@link #defaultDimensions} made for the game itself (not one a mod's mixin put there). */
    static boolean isGamesOwn(LevelStem stem) {
        return GAMES_OWN.contains(stem);
    }
}
