package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.FluidProof;
import org.kylebeep.legacyconnector.core.WaterKindsAsked;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import testmod1710.Asked1710;

/** Which blocks of a mod a flowing liquid washes away, and that what is washed away gives what the mod gave, once. */
class WashedAway1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private static java.lang.reflect.Field type;
    private static Object before;
    private static RegistryAsItWas blocks;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
        blocks.restore();
    }

    private static BlockState host(String name, Block legacy) {
        legacy.setBlockName(name);
        org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.register(legacy, null, name, "testwash", new Object[0]);
        var state = ((net.minecraft.world.level.block.Block) legacy.mcc$modern).defaultBlockState();
        state.initCache();
        return state;
    }

    private static void check(boolean goes, String name, Block legacy) {
        var state = host(name, legacy);
        for (var fluid : new net.minecraft.world.level.material.Fluid[] {Fluids.FLOWING_WATER, Fluids.FLOWING_LAVA}) {
            assertEquals(goes, FluidProof.holds(WaterKindsAsked.flowsInto(state, fluid), state, fluid, today -> WaterKindsAsked.flowsInto(today, fluid)), name + " " + fluid);
        }
    }

    @Test
    void aBlockOfAKindTodaysGameHasDoesAsThatOne() {
        check(false, "rungs", new Asked1710.Rungs());
        check(true, "flame", new Asked1710.Flame());
        check(false, "tallow_candle", new Asked1710.Flame());
        check(false, "wax_candle", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
        check(true, "candle_lever", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
    }

    /** What the mod's own code answers comes before a name; one that answers as the vanilla block of its class does is still that block's kind. */
    @Test
    void theModsOwnAnswerComesBeforeItsName() {
        check(true, "own_candle", new Asked1710.SaysItself());
        check(true, "gas_lantern", new Asked1710.Of(new Asked1710.Gate()));
        check(false, "own_rungs", new Asked1710.OwnRungs());
    }

    /** What is kept is the very state it was, with the properties it had: nothing of water is written into a world. */
    @Test
    void aKeptBlockGetsNoStateOfItsOwn() {
        var plain = host("plain_box", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron));
        var kept = host("kept_candle", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
        assertEquals(java.util.Set.copyOf(plain.getProperties()), java.util.Set.copyOf(kept.getProperties()));
        assertEquals(false, kept.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED));
        assertEquals(true, kept.getFluidState().isEmpty());
        var saved = BlockState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, kept).getOrThrow();
        FluidProof.holds(true, kept, Fluids.WATER, today -> WaterKindsAsked.flowsInto(today, Fluids.WATER));
        assertEquals(kept, BlockState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow());
    }

    /** No such kind today: the material alone, as in the original. */
    @Test
    void theMaterialDecidesForEveryOther() {
        check(true, "wire", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
        check(true, "cable", new Asked1710.Cable(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
        check(true, "boxed_wire", new Asked1710.Low(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
        check(false, "box", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron));
        check(false, "iron_torch", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron));
    }

    /** Mobs do not plan their way through a low machine, but through a wire with a box; a teleport lands on what blocks movement, whatever its box. */
    @Test
    void theMaterialDecidesForMobsAndTeleports() {
        for (boolean blocks : new boolean[] {true, false}) {
            var state = host("low_" + blocks, new Asked1710.Low(blocks ? legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron : legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
            assertEquals(!blocks, state.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND), "path " + blocks);
            assertEquals(blocks, state.blocksMotion(), "ground " + blocks);
        }
    }

    /** Entity.isEntityInsideOpaqueBlock asked isNormalCube: a whole cube, but none that gives power. */
    @Test
    void whatGivesPowerDoesNotSuffocate() {
        var level = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        assertEquals(true, host("cube", new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron)).isSuffocating(level, BlockPos.ZERO));
        assertEquals(false, host("powering", new Asked1710.Powering()).isSuffocating(level, BlockPos.ZERO));
    }

    /** A path asks for many cells: the material is asked once for a state. */
    @Test
    void theMaterialIsAskedOnceForAllPaths() {
        var gate = new Asked1710.Gate();
        gate.shut = true;
        var state = host("gated", new Asked1710.Of(gate));
        assertEquals(false, state.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND));
        int asked = gate.asked;
        for (int i = 0; i < 50; i++) state.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND);
        assertEquals(asked, gate.asked);
    }

    /** WaterFluid.beforeDestroyingBlock asks for the drops while the tile entity is there, then the block is set. */
    @Test
    void itGivesItselfAndItsContentsOnce() throws Exception {
        var holder = new Asked1710.Holder();
        var state = host("holder", holder);
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().withServer();
        // one that stops is asked through its chunk, which has no tile entities here
        org.kylebeep.legacyconnector.Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        // the water asks for its next tick as soon as it is there
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "fluidTicks",
                new net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.material.Fluid>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE) {
                    @Override
                    public void schedule(net.minecraft.world.ticks.ScheduledTick<net.minecraft.world.level.material.Fluid> tick) {}
                });
        var tile = new LegacyBlockEntity(AT, Blocks.STONE.defaultBlockState());
        var held = new Asked1710.Holder.Tile();
        held.items = 3;
        tile.replaceLegacy(held);
        tile.setLevel(level);
        level.tiles = new HashMap<>(Map.of(AT, tile));
        level.writes = true;
        state.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, AT.getCenter())
                .withParameter(LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withOptionalParameter(LootContextParams.BLOCK_ENTITY, tile));
        level.setBlock(AT, Fluids.FLOWING_WATER.getFlowing(7, false).createLegacyBlock(), 3);
        assertEquals(List.of("itself, holding 3", "its 3"), holder.gave);
    }
}
