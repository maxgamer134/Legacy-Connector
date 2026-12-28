package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSapling;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/** Places a vanilla configured feature for a legacy vanilla generator (trees, grass patches). */
final class ModernFeature {
    private ModernFeature() {}

    /**
     * A legacy vanilla tree generator: 1.7.10 and older grew a tree only on soil (grass, dirt, farmland, or a block that holds saplings).
     * The modern tree feature has no such test (a placed feature's predicate does that) and puts dirt under its trunk wherever it starts,
     * so mod biome decorators, which hand it the topmost block, planted oaks on the canopies of other trees.
     *
     * @param height the numbers 1.7.10's tree takes for its size before it looks at the place: a refused tree has taken them, and what follows depends on it
     */
    static boolean tree(World world, String id, Random random, int x, int y, int z, Consumer<Random> height) {
        if (!onSoil(world, x, y, z)) {
            height.accept(random);
            return false;
        }
        return place(world, id, random, x, y, z);
    }

    /** A tree that has taken all its numbers of the mod's random already. */
    static boolean tree(World world, String id, Random random, int x, int y, int z) {
        return tree(world, id, random, x, y, z, r -> {});
    }

    private static boolean onSoil(World world, int x, int y, int z) {
        var below = world.getBlock(x, y - 1, z);
        if (below == null || below == Blocks.air) return false;
        if (below == Blocks.grass || below == Blocks.dirt || below == Blocks.farmland) return true;
        var state = BlockBridge.toModern(below, world.getBlockMetadata(x, y - 1, z));
        if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) return false;
        return state.is(BlockTags.DIRT) && !state.is(net.minecraft.world.level.block.Blocks.MYCELIUM) || state.is(net.minecraft.world.level.block.Blocks.FARMLAND)
                || below.canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, (BlockSapling) Blocks.sapling);
    }

    static boolean place(World world, String id, Random random, int x, int y, int z) {
        if (!(world.mcc$level() instanceof WorldGenLevel level)) return false;
        var server = level.getLevel();
        var feature = server.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getValue(Identifier.withDefaultNamespace(id));
        if (feature == null) return false;
        return feature.place(level, server.getChunkSource().getGenerator(), org.kylebeep.legacyconnector.core.worldgen.DrawnRandom.of(random), new BlockPos(x, y, z));
    }
}
