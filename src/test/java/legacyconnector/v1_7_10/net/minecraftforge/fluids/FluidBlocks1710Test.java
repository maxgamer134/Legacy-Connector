package legacyconnector.v1_7_10.net.minecraftforge.fluids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.GridWorld1710;

/** What a 1.7.10 mod's fluid blocks do and answer, as read from the bytecode of Forge's fluid blocks. */
class FluidBlocks1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Remembers the ticks asked for. */
    private static class Grid extends GridWorld1710 {
        List<String> ticks;

        @Override
        public void scheduleBlockUpdate(int x, int y, int z, Block block, int delay) {
            ticks.add(x + " " + y + " " + z + " " + delay);
        }
    }

    private static Grid world() throws ReflectiveOperationException {
        var world = Allocated.of(Grid.class);
        world.reset();
        world.ticks = new ArrayList<>();
        return world;
    }

    /** A plant that counts how often its drops were asked for. */
    private static final class Plant extends Block {
        int dropped;

        Plant() {
            super(Material.plants);
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
            dropped++;
            return null;
        }
    }

    private static BlockFluidFinite pool(String name) {
        return new BlockFluidFinite(new Fluid(name), Material.water);
    }

    private static BlockFluidClassic river(String name) {
        return new BlockFluidClassic(new Fluid(name), Material.water);
    }

    @Test
    void aFluidIsFilledAsHighAsItsLayersAndOneMore() throws Exception {
        var world = world();
        var river = river("river");
        world.setBlock(0, 64, 0, river, 0, 3);
        assertEquals(1.0F, river.getFilledPercentage(world, 0, 64, 0));
        world.setBlock(0, 64, 0, river, 4, 3);
        assertEquals(5 / 8.0F, river.getFilledPercentage(world, 0, 64, 0));
        var pool = pool("pool");
        world.setBlock(0, 64, 0, pool, 3, 3);
        assertEquals(5 / 8.0F, pool.getFilledPercentage(world, 0, 64, 0));
        var gas = new BlockFluidFinite(new Fluid("gas").setDensity(-10), Material.water);
        world.setBlock(0, 64, 0, gas, 3, 3);
        assertEquals(-5 / 8.0F, gas.getFilledPercentage(world, 0, 64, 0));
    }

    @Test
    void aFiniteFluidIsEmptiedBeforeItIsCounted() throws Exception {
        var world = world();
        var pool = pool("drained");
        world.setBlock(0, 64, 0, pool, 3, 3);
        assertTrue(pool.canDrain(world, 0, 64, 0));
        assertEquals(500, pool.drain(world, 0, 64, 0, false).amount);
        assertSame(pool, world.getBlock(0, 64, 0));
        assertEquals(0, pool.drain(world, 0, 64, 0, true).amount);
        assertSame(Blocks.air, world.getBlock(0, 64, 0));
    }

    @Test
    void aFiniteFluidFallsWholeAndFillsWhatIsBelow() throws Exception {
        var world = world();
        var pool = pool("falling");
        world.setBlock(0, 65, 0, pool, 2, 3);
        pool.updateTick(world, 0, 65, 0, new Random(1));
        assertSame(Blocks.air, world.getBlock(0, 65, 0));
        assertSame(pool, world.getBlock(0, 64, 0));
        assertEquals(2, world.getBlockMetadata(0, 64, 0));
        assertEquals(List.of("0 64 0 5"), world.ticks);

        // six on five: eight below, three left, which level out over the four sides
        world = world();
        world.setBlock(0, 64, 0, pool, 4, 3);
        world.setBlock(0, 65, 0, pool, 5, 3);
        pool.updateTick(world, 0, 65, 0, new Random(1));
        assertEquals(7, world.getBlockMetadata(0, 64, 0));
        assertEquals(3, layers(world, pool, 65));
    }

    /** All layers of a fluid at one height around the middle. */
    private static int layers(World world, Block fluid, int y) {
        int sum = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) if (world.getBlock(x, y, z) == fluid) sum += world.getBlockMetadata(x, y, z) + 1;
        }
        return sum;
    }

    @Test
    void aFiniteFluidLevelsOutAndLosesNothing() throws Exception {
        for (int seed = 0; seed < 20; seed++) {
            var world = world();
            var pool = pool("level");
            world.setBlock(0, 63, 0, Blocks.stone, 0, 3);
            world.setBlock(0, 64, 0, pool, 7, 3);
            pool.updateTick(world, 0, 64, 0, new Random(seed));
            assertEquals(8, layers(world, pool, 64));
            int[][] cells = {{0, 0}, {0, -1}, {0, 1}, {-1, 0}, {1, 0}};
            for (int[] at : cells) {
                assertSame(pool, world.getBlock(at[0], 64, at[1]));
                assertTrue(world.getBlockMetadata(at[0], 64, at[1]) <= 1, "one or two layers each");
            }
            assertEquals(4, world.ticks.size());
        }
    }

    @Test
    void aHeavierFiniteFluidChangesPlacesWithALighterOne() throws Exception {
        var world = world();
        var heavy = new BlockFluidFinite(new Fluid("heavy").setDensity(3000), Material.water);
        var light = pool("light");
        world.setBlock(0, 63, 0, Blocks.stone, 0, 3);
        world.setBlock(0, 64, 0, light, 4, 3);
        world.setBlock(0, 65, 0, heavy, 1, 3);
        heavy.updateTick(world, 0, 65, 0, new Random(1));
        assertSame(heavy, world.getBlock(0, 64, 0));
        assertEquals(1, world.getBlockMetadata(0, 64, 0));
        assertSame(light, world.getBlock(0, 65, 0));
        assertEquals(4, world.getBlockMetadata(0, 65, 0));
    }

    @Test
    void onlyWhatIsNoFluidLeavesItsDrops() throws Exception {
        var world = world();
        var heavy = new BlockFluidClassic(new Fluid("sinking").setDensity(3000), Material.water);
        var plant = new Plant();
        world.setBlock(0, 64, 0, plant, 0, 3);
        assertTrue(heavy.displaceIfPossible(world, 0, 64, 0));
        assertEquals(1, plant.dropped);
        int[] dropped = {0};
        var light = new BlockFluidClassic(new Fluid("floating"), Material.water) {
            @Override
            public ArrayList<ItemStack> getDrops(World w, int x, int y, int z, int metadata, int fortune) {
                dropped[0]++;
                return null;
            }
        };
        world.setBlock(0, 64, 0, light, 0, 3);
        assertTrue(heavy.displaceIfPossible(world, 0, 64, 0));
        assertEquals(0, dropped[0]);
        assertFalse(light.displaceIfPossible(world, 0, 64, 0), "itself");
        world.setBlock(0, 64, 0, Blocks.stone, 0, 3);
        assertFalse(heavy.displaceIfPossible(world, 0, 64, 0));
    }

    @Test
    void aFlowingFluidStopsAtWaterAndLava() throws Exception {
        var world = world();
        var river = river("stopping");
        assertTrue(river.canFlowInto(world, 0, 64, 0));
        world.setBlock(0, 64, 0, new Block(Material.water) {}, 0, 3);
        assertFalse(river.canFlowInto(world, 0, 64, 0));
        world.setBlock(0, 64, 0, new Block(Material.lava) {}, 0, 3);
        assertFalse(river.canFlowInto(world, 0, 64, 0));
        world.setBlock(0, 64, 0, new Plant(), 0, 3);
        assertTrue(river.canFlowInto(world, 0, 64, 0));
    }

    /** Unlike 1.12.2's, this getDensity knew no density of the game's water and lava: on a flat floor every fluid takes their place, a lighter one too. */
    @Test
    void waterAndLavaGiveWayToEveryFluidOnAFlatFloor() throws Exception {
        Object[][] cases = {{Blocks.water, 900}, {Blocks.water, 1000}, {Blocks.water, 1100}, {Blocks.lava, 2900}, {Blocks.lava, 3000}, {Blocks.lava, 3100}};
        for (Object[] one : cases) {
            var world = world();
            var liquid = (Block) one[0];
            var river = new BlockFluidClassic(new Fluid("spreads_" + one[1]).setDensity((int) one[1]), Material.water);
            world.setBlock(0, 63, 0, Blocks.stone, 0, 3);
            world.setBlock(0, 64, 0, river, 0, 3);
            int[][] sides = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
            for (int[] at : sides) world.setBlock(at[0], 64, at[1], liquid, 0, 3);
            String what = one[1] + " beside " + liquid.getUnlocalizedName();
            assertEquals(Integer.MAX_VALUE, BlockFluidBase.getDensity(world, 1, 64, 0), what);
            assertTrue(river.canDisplace(world, 1, 64, 0), what);
            assertFalse(river.canFlowInto(world, 1, 64, 0), what);
            river.updateTick(world, 0, 64, 0, new Random(1));
            for (int[] at : sides) assertSame(river, world.getBlock(at[0], 64, at[1]), what);
        }
    }

    @Test
    void aFluidIsDrawnTowardsAnotherOne() throws Exception {
        var world = world();
        var river = river("drawn");
        world.setBlock(1, 64, 0, river("beside"), 0, 3);
        assertTrue(river.shouldSideBeRendered(world, 1, 64, 0, 5));
        world.setBlock(1, 64, 0, river, 0, 3);
        assertFalse(river.shouldSideBeRendered(world, 1, 64, 0, 5));
        world.setBlock(1, 64, 0, Blocks.stone, 0, 3);
        assertFalse(river.shouldSideBeRendered(world, 1, 64, 0, 5));
    }

    @Test
    void aFluidBlockSaysWhatForgesSaid() throws Exception {
        var world = world();
        var river = river("asked");
        assertTrue(river.getTickRandomly());
        assertFalse(river.requiresUpdates());
        assertEquals(1, river.getRenderBlockPass());
        assertEquals(0, new BlockFluidClassic(new Fluid("thin").setViscosity(100), Material.water).tickRate(world));
        assertEquals(0, river.getMaxRenderHeightMeta());
        assertEquals(7, pool("askedtoo").getMaxRenderHeightMeta());
        world.setBlock(0, 64, 0, Blocks.stone, 0, 3);
        assertFalse(river.canPlaceBlockAt(world, 0, 64, 0));
        world.setBlock(0, 64, 0, new Plant(), 0, 3);
        assertTrue(river.canPlaceBlockAt(world, 0, 64, 0));
    }
}
