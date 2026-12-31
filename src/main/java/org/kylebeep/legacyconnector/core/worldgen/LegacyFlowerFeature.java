package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * The flowers of bone meal on grass. The game takes the first feature of the kind {@code minecraft:flower} in the biome; a mod's biome has a flower list of its
 * own instead ({@code BiomeGenBase.plantFlower}), and its land's flowers come from its decorator. So such a biome lists one flower feature that places nothing
 * in the land and asks the mod's biome for one flower at each spot of the bone meal. For the game's biomes see {@link #withAdded}.
 */
public final class LegacyFlowerFeature extends OwnTurnFeature<NoneFeatureConfiguration> {
    /** The placed feature, last in a mod biome's last step: there it moves no other feature's place in the order, which their random numbers come from. */
    public static final String ID = "legacyconnector:legacy_flowers";
    public static final int STEP = 10;

    /** The flower lists of one old version. */
    public interface Source {
        /** Grows one flower of the mod's biome there, where it can stay; false when the biome is no mod's of this version. */
        boolean plant(WorldGenLevel level, Holder<Biome> biome, BlockPos pos);

        /** Whether a mod changed what grows in a biome of the game. */
        boolean changed();

        /** Draws a flower for a biome of the game; true when it was a mod's, false when it was one of the game's own. */
        boolean plantAdded(WorldGenLevel level, Holder<Biome> biome, BlockPos pos);
    }

    /** Whether a biome is one of the game's: another mod's reads as one of them to an old mod, but what was added to that one does not grow in it. */
    public static boolean gamesOwn(Holder<Biome> biome) {
        return biome.unwrapKey().map(k -> "minecraft".equals(k.location().getNamespace())).orElse(true);
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();

    public static void addSource(Source source) {
        SOURCES.add(source);
    }

    /** The game's own flower features of the place when mods may have added others to them, null for the feature of a mod's biome. */
    private final List<ConfiguredFeature<?, ?>> game;

    public LegacyFlowerFeature() {
        this(null);
    }

    private LegacyFlowerFeature(List<ConfiguredFeature<?, ?>> game) {
        super(NoneFeatureConfiguration.CODEC);
        this.game = game;
    }

    /** What bone meal draws from in place of the biome's flowers: the same list, but for the biomes and grass mods added flowers to. */
    public static List<ConfiguredFeature<?, ?>> withAdded(List<ConfiguredFeature<?, ?>> flowers) {
        for (Source s : SOURCES) {
            if (!s.changed()) continue;
            var one = new ConfiguredFeature<>(new LegacyFlowerFeature(flowers), NoneFeatureConfiguration.INSTANCE);
            return List.of(new ConfiguredFeature<>(Feature.FLOWER, new RandomPatchConfiguration(1, 0, 0, Holder.direct(new PlacedFeature(Holder.direct(one), List.of())))));
        }
        return flowers;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        var level = ctx.level();
        var pos = ctx.origin();
        var biome = level.getBiome(pos);
        for (Source s : SOURCES) if (s.plant(level, biome, pos)) return true;
        if (game == null) return false;
        for (Source s : SOURCES) if (s.changed() && s.plantAdded(level, biome, pos)) return true;
        if (game.isEmpty() || !(game.get(0).config() instanceof RandomPatchConfiguration patch)) return false;
        return patch.feature().value().place(level, ctx.chunkGenerator(), ctx.random(), pos);
    }
}
