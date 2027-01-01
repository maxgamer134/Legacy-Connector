package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import forestry.api.arboriculture.ITreeSpecies;
import forestry.api.core.genetics.IGenome;
import forestry.core.platform.worldgen.AbstractForestryFeature;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITree;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenerator;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.world.ITreeGenData;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** How a tree grows: Forestry CE's trees for legacy callers, and the trees of legacy mods for Forestry CE's saplings. */
final class TreeGeneration {
    private TreeGeneration() {}

    private static final AtomicBoolean FAILED = new AtomicBoolean();

    /** A tree of Forestry CE's. */
    record Modern(ResourceLocation id) implements ITreeGenerator {
        private ITreeSpecies species() {
            return ModernTrees.type().getSpecies(id);
        }

        private IGenome genome(ITreeGenome genome) {
            return genome == null ? species().getDefaultGenome() : ModernTrees.toModernGenome(genome);
        }

        @Override
        public WorldGenerator getWorldGenerator(ITreeGenData data) {
            ITreeGenome own = data instanceof ITree tree ? tree.getGenome() : null;
            return new WorldGenerator() {
                @Override
                public boolean generate(World world, Random random, int x, int y, int z) {
                    ITreeSpecies s = species();
                    LevelAccessor level = world.mcc$access();
                    return s.getGenerator().getTreeFeature(s) instanceof AbstractForestryFeature feature
                            && feature.place(genome(own), level, RandomSource.create(random.nextLong()), new BlockPos(x, y, z), false);
                }
            };
        }

        @Override
        public void setLogBlock(ITreeGenome genome, World world, int x, int y, int z, ForgeDirection facing) {
            Direction side = facing == null || facing == ForgeDirection.UNKNOWN ? Direction.UP : Direction.from3DDataValue(facing.ordinal());
            species().getGenerator().setLogBlock(genome(genome), world.mcc$access(), new BlockPos(x, y, z), side);
        }

        /** Leaves that are only for show are blocks of their own in Forestry CE. */
        @Override
        public void setLeaves(ITreeGenome genome, World world, GameProfile owner, int x, int y, int z, boolean decorative) {
            LevelAccessor level = world.mcc$access();
            BlockPos pos = new BlockPos(x, y, z);
            if (decorative && species().getDecorativeLeaves().getItem() instanceof BlockItem item) {
                var state = item.getBlock().defaultBlockState();
                level.setBlock(pos, state.hasProperty(LeavesBlock.PERSISTENT) ? state.setValue(LeavesBlock.PERSISTENT, true) : state, 3);
            } else {
                species().getGenerator().setLeaves(genome(genome), level, pos, level.getRandom());
            }
        }

        @Override public void setLogBlock(World world, int x, int y, int z, ForgeDirection facing) { setLogBlock(null, world, x, y, z, facing); }
        @Override public void setLeaves(World world, GameProfile owner, int x, int y, int z, boolean decorative) { setLeaves(null, world, owner, x, y, z, decorative); }
    }

    /** A legacy mod's tree. */
    record Own(IAlleleTreeSpecies species) implements forestry.api.arboriculture.ITreeGenerator {
        @Override
        public Feature<NoneFeatureConfiguration> getTreeFeature(forestry.api.arboriculture.ITreeGenData data) {
            return new Grown(data);
        }

        private static ITree tree(IGenome genome) {
            return new TreeIndividual(ModernTrees.toLegacyGenome(genome), null);
        }

        @Override
        public boolean setLogBlock(IGenome genome, LevelAccessor level, BlockPos pos, Direction side) {
            return run(level, pos, world -> tree(genome).setLogBlock(world, pos.getX(), pos.getY(), pos.getZ(), ForgeDirection.getOrientation(side.get3DDataValue())));
        }

        @Override
        public boolean setLeaves(IGenome genome, LevelAccessor level, BlockPos pos, RandomSource random) {
            return run(level, pos, world -> tree(genome).setLeaves(world, null, pos.getX(), pos.getY(), pos.getZ()));
        }

        private boolean run(LevelAccessor level, BlockPos pos, java.util.function.Consumer<World> what) {
            World world = World.mcc$wrap(level);
            if (world == null || species.getGenerator() == null) return false;
            var before = level.getBlockState(pos);
            try {
                what.accept(world);
            } catch (RuntimeException | LinkageError e) {
                failed(species, e);
            }
            return level.getBlockState(pos) != before;
        }
    }

    private static void failed(IAlleleTreeSpecies species, Throwable e) {
        if (FAILED.compareAndSet(false, true)) AlleleRegistry.LOG.error("The legacy tree {} could not grow (logged once)", species == null ? "?" : species.getUID(), e);
    }

    /** What a sapling of Forestry CE's grows into; whether there is room and light is the mod's generator's to say, as it was in Forestry 4. */
    private static final class Grown extends AbstractForestryFeature {
        private final forestry.api.arboriculture.ITreeGenData data;

        Grown(forestry.api.arboriculture.ITreeGenData data) {
            this.data = data;
        }

        @Override public IGenome getDefaultGenome() { return data.getDefaultGenome(); }

        @Override
        public boolean place(IGenome genome, LevelAccessor level, RandomSource random, BlockPos pos, boolean forced) {
            World world = World.mcc$wrap(level);
            ITree tree = Own.tree(genome);
            var species = tree.getGenome().getPrimary();
            if (world == null || species.getGenerator() == null) return false;
            try {
                WorldGenerator generator = tree.getTreeGenerator(world, pos.getX(), pos.getY(), pos.getZ(), forced);
                return generator != null && generator.generate(world, new Random(random.nextLong()), pos.getX(), pos.getY(), pos.getZ());
            } catch (RuntimeException | LinkageError e) {
                failed(species, e);
                return false;
            }
        }
    }
}
