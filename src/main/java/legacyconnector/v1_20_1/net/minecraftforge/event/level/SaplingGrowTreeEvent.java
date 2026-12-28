package legacyconnector.v1_20_1.net.minecraftforge.event.level;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Forge's sapling growth event (1.16.5 to 1.20.1), posted from NeoForge's {@code BlockGrowFeatureEvent} ({@code Forge1201Events}) for saplings, mushrooms
 * and fungi: a result of DENY stops the growth, a feature set here grows instead.
 */
public class SaplingGrowTreeEvent extends LevelEvent {
    private final BlockPos pos;
    private final RandomSource randomSource;

    /** 1.18.2 and 1.19.2 (Forge 40 and 43): without a feature. */
    public SaplingGrowTreeEvent(LevelAccessor level, RandomSource randomSource, BlockPos pos) {
        this(level, randomSource, pos, null);
    }

    public SaplingGrowTreeEvent(LevelAccessor level, RandomSource randomSource, BlockPos pos,
            net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> feature) {
        super(level);
        this.pos = pos;
        this.randomSource = randomSource;
        this.feature = feature;
    }

    public BlockPos getPos() {
        return pos;
    }

    public RandomSource getRandomSource() {
        return randomSource;
    }

    private net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> feature;

    /** The feature about to grow: the one the caller asked with, or what a handler set; null when the caller named none (Forge's {@code saplingGrowTree}). */
    public net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> getFeature() {
        return feature;
    }

    public void setFeature(net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> feature) {
        this.feature = feature;
    }

    /** {@code setFeature(key)} of 1.20.1 (the feature as a resource key): looked up in the level's registries; an unknown key leaves no feature, as in Forge 47. */
    public void setFeature(net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> key) {
        this.feature = getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE).get(key).orElse(null);
    }
}
