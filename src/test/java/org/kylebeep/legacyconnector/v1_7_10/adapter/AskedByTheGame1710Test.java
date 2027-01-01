package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.MinedOnClient;
import org.kylebeep.legacyconnector.core.RayPassed;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import testmod1710.Asked1710;

/** What the mixins ask for the game's code: rays and broken blocks of 1.7.10 mods. */
class AskedByTheGame1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);

    private static RegistryAsItWas blocks;

    @AfterAll
    static void close() throws Exception {
        if (blocks != null) blocks.restore();
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
    }

    @Test
    void aRayAsksTheBlock() {
        var ghost = LegacyBlockAdapter.create(new Asked1710.Ghost()).block().defaultBlockState();
        assertTrue(RayPassed.passed(ghost, false));
        assertFalse(RayPassed.passed(ghost, true));
        assertFalse(RayPassed.passed(LegacyBlockAdapter.create(new Asked1710.Plain()).block().defaultBlockState(), false));
    }

    /** BlockDynamicLiquid.func_149807_p named the portals' material, which does not block movement. */
    @Test
    void waterStopsAtAPortalOfAMod() {
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(LegacyBlockAdapter.create(new Asked1710.Portal()).block().defaultBlockState(), net.minecraft.world.level.material.Fluids.WATER));
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(LegacyBlockAdapter.create(new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.plants)).block().defaultBlockState(), net.minecraft.world.level.material.Fluids.WATER));
    }

    /** BlockDynamicLiquid.func_149809_q: not into its own material, nor lava's, nor what blocks movement. */
    @Test
    void aFlowingLiquidAsksTheMaterial() {
        var water = net.minecraft.world.level.material.Fluids.WATER;
        var lava = net.minecraft.world.level.material.Fluids.LAVA;
        var wet = LegacyBlockAdapter.create(new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.water)).block().defaultBlockState();
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(wet, water));
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(wet, lava));
        var hot = LegacyBlockAdapter.create(new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava)).block().defaultBlockState();
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(hot, water));
        var iron = LegacyBlockAdapter.create(new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron)).block().defaultBlockState();
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.refuses(iron, water));
    }

    /** func_149805_n and updateTick asked the material of the block beside and below. */
    @Test
    void lavaOnTheWaterMaterial() throws Exception {
        org.kylebeep.legacyconnector.core.LavaOnOldWaterCheck.of(
                LegacyBlockAdapter.create(new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.water)).block().defaultBlockState(),
                LegacyBlockAdapter.create(new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.plants)).block().defaultBlockState());
    }

    /** A mod whose material fails: the liquid's tick goes on. */
    @Test
    void aMaterialThatFailsDoesNotStopTheLiquid() {
        boolean[] fails = {false};
        var state = LegacyBlockAdapter.create(new Asked1710.Of(new legacyconnector.v1_7_10.net.minecraft.block.material.Material(
                legacyconnector.v1_7_10.net.minecraft.block.material.MapColor.airColor) {
            @Override
            public boolean blocksMovement() {
                if (fails[0]) throw new IllegalStateException("no material now");
                return false;
            }
        })).block().defaultBlockState();
        fails[0] = true;
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.refuses(state, net.minecraft.world.level.material.Fluids.WATER));
    }

    /** BlockDynamicLiquid.func_149807_p asked the material alone: a collision box of the mod's own keeps no water out. */
    @Test
    void waterFlowsIntoALooseBlockWithABox() {
        var carpet = state(new Asked1710.Boxed(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits));
        assertFalse(carpet.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(), "it still stops an entity");
        assertFalse(carpet.blocksMotion());
        assertTrue(carpet.canBeReplaced(net.minecraft.world.level.material.Fluids.WATER));
        var iron = state(new Asked1710.Boxed(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron));
        assertTrue(iron.blocksMotion());
        assertFalse(iron.canBeReplaced(net.minecraft.world.level.material.Fluids.WATER));
        var plant = state(new Asked1710.Boxed(legacyconnector.v1_7_10.net.minecraft.block.material.Material.water));
        assertFalse(plant.canBeReplaced(net.minecraft.world.level.material.Fluids.WATER), "a plant that stands in water stays");
    }

    private static net.minecraft.world.level.block.state.BlockState state(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        var state = LegacyBlockAdapter.create(block).block().defaultBlockState();
        state.initCache();
        return state;
    }

    /** func_149809_q asked the material alone: neither what the block was made with nor its collision box keeps the liquid out. */
    @Test
    void onlyTheMaterialKeepsTheLiquidOut() throws Exception {
        var water = net.minecraft.world.level.material.Fluids.WATER;
        var gate = new Asked1710.Gate();
        gate.shut = true;
        var state = LegacyBlockAdapter.create(new Asked1710.Of(gate)).block().defaultBlockState();
        state.initCache();
        assertTrue(state.blocksMotion());
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.holds(!state.blocksMotion(), state, water, s -> true));
        gate.shut = false;
        gate.asked = 0;
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.holds(!state.blocksMotion(), state, water, s -> true));
        assertTrue(gate.asked > 0, "the material was not asked");

        var boxed = LegacyBlockAdapter.create(new Asked1710.BoxedCube(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits)).block().defaultBlockState();
        boxed.initCache();
        assertFalse(boxed.blocksMotion(), "its box stops an entity, but it is no ground to land on");
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.holds(false, boxed, water, s -> true));
        var from = Blocks.WATER.defaultBlockState();
        var east = net.minecraft.core.Direction.EAST;
        var level = BlocksLevel.of(Map.of(AT, from, AT.relative(east), boxed));
        assertTrue(org.kylebeep.legacyconnector.core.FluidProof.passes(false, east, level, AT, from, AT.relative(east), boxed, water, s -> true));

        var plant = LegacyBlockAdapter.create(new Asked1710.Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material.water)).block().defaultBlockState();
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.holds(false, plant, water, s -> true), "a plant in water stays");
        var iron = LegacyBlockAdapter.create(new Asked1710.BoxedCube(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron)).block().defaultBlockState();
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.holds(true, iron, water, s -> true));
        assertFalse(org.kylebeep.legacyconnector.core.FluidProof.passes(false, east, level, AT, from, AT.relative(east), iron, water, s -> true));
    }

    @Test
    void theClientTellsTheItemAfterTheBlockWent() throws Exception {
        var registry = RegistryAsItWas.open(BuiltInRegistries.ITEM);
        var breaker = new Asked1710.Breaker();
        LegacyItemAdapter host;
        try {
            host = new LegacyItemAdapter(breaker, 0, new net.minecraft.world.item.Item.Properties());
            breaker.mcc$variants.put(0, host);
        } finally {
            registry.restore();
        }
        var stone = Blocks.STONE.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, stone)).withServer();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Holder.direct(host), 1));
        MinedOnClient.tell(MinedOnClient.When.BEFORE_REMOVAL, player, false, level, AT, stone);
        MinedOnClient.tell(MinedOnClient.When.AFTER_REMOVAL, player, true, level, AT, stone);
        assertEquals(List.of(), breaker.asked);
        MinedOnClient.tell(MinedOnClient.When.AFTER_REMOVAL, player, false, level, AT, stone);
        assertEquals(List.of("destroyed"), breaker.asked);
        assertTrue(player.getMainHandItem().isEmpty(), "used up");
    }
}
