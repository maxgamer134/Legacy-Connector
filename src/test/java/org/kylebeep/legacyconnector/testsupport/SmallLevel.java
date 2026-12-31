package org.kylebeep.legacyconnector.testsupport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.Allocated;

/** A server level that is a map of blocks in full light, made without a server: enough for the ticks of the game's own blocks. */
public class SmallLevel extends ServerLevel {
    public Map<BlockPos, BlockState> blocks;
    /** Sounds played and particles sent, by name. */
    public List<String> effects;

    @SuppressWarnings("DataFlowIssue")
    private SmallLevel() {
        super(null, null, null, null, null, null, null, false, 0, null, false, null);
    }

    public static SmallLevel make() {
        try {
            var level = Allocated.of(SmallLevel.class);
            level.blocks = new HashMap<>();
            level.effects = new ArrayList<>();
            Allocated.set(level, Level.class, "random", RandomSource.create(1));
            return level;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** What runs with the game's water in the water tag, which no data pack fills in a unit test; the tags are as before after it. */
    public static void withWaterTag(Runnable test) {
        try {
            var water = net.minecraft.world.level.material.Fluids.WATER.builtInRegistryHolder();
            var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            bind.setAccessible(true);
            var before = water.tags().toList();
            bind.invoke(water, List.of(net.minecraft.tags.FluidTags.WATER));
            try {
                test.run();
            } finally {
                bind.invoke(water, before);
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    public SmallLevel with(BlockPos pos, BlockState state) {
        blocks.put(pos.immutable(), state);
        return this;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int depth) {
        with(pos, state);
        return true;
    }

    @Override
    public boolean destroyBlock(BlockPos pos, boolean drop, Entity by, int depth) {
        return setBlock(pos, Blocks.AIR.defaultBlockState(), 3, depth);
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        return 15;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darken) {
        return 15;
    }

    @Override
    public int getMaxLocalRawBrightness(BlockPos pos) {
        return 15;
    }

    @Override
    public DimensionType dimensionType() {
        return new DimensionType(java.util.OptionalLong.empty(), true, false, false, true, 1, true, false, -64, 384, 384, net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD,
                net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0,
                new DimensionType.MonsterSettings(false, false, net.minecraft.util.valueproviders.ConstantInt.of(0), 0));
    }

    @Override
    public net.minecraft.world.flag.FeatureFlagSet enabledFeatures() {
        return net.minecraft.world.flag.FeatureFlags.VANILLA_SET;
    }

    @Override
    public boolean isAreaLoaded(BlockPos center, int range) {
        return true;
    }

    @Override
    public void neighborChanged(BlockPos pos, Block block, BlockPos from) {}

    @Override
    public void neighborChanged(BlockState state, BlockPos pos, Block block, BlockPos from, boolean moving) {}

    @Override
    public void scheduleTick(BlockPos pos, Block block, int delay) {}

    @Override
    public void playSound(Player player, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch) {
        effects.add(sound.getLocation().getPath());
    }

    @Override
    public <T extends ParticleOptions> int sendParticles(T type, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        effects.add(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(type.getType()).getPath() + " x" + count + " at " + x + "," + y + "," + z);
        return count;
    }
}
