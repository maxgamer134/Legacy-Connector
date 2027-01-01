package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class VanillaBlockProperties1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** 1.12.2 metadata of what hangs on a wall, there and back; a torch's 0 is a standing torch (nothing is turned as it is placed). */
    @Test
    void torchesLeversAndButtonsKeepTheWallOfTheirMetadata() {
        var facing = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        net.minecraft.core.Direction[] sides = {net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.NORTH};
        for (var modern : new net.minecraft.world.level.block.Block[] {Blocks.TORCH, Blocks.REDSTONE_TORCH, Blocks.LEVER, Blocks.STONE_BUTTON}) {
            Block legacy = Vanilla1122.blockForModern(modern);
            for (int meta = 1; meta <= 4; meta++) {
                var state = StatesBridge1122.toModern(legacy.getStateFromMeta(meta));
                assertEquals(sides[meta - 1], state.getValue(facing), modern + ":" + meta);
                assertEquals(meta, legacy.getMetaFromState(StatesBridge1122.toLegacy(state)), modern + ":" + meta);
            }
        }
        Block torch = Vanilla1122.blockForModern(Blocks.TORCH);
        assertEquals(Blocks.TORCH.defaultBlockState(), StatesBridge1122.toModern(torch.getStateFromMeta(0)));
        assertEquals(Blocks.TORCH.defaultBlockState(), StatesBridge1122.toModern(torch.getDefaultState()));
    }

    @Test
    void plainVanillaBlocksHaveTheirRealHardnessAndResistance() {
        Block cobble = Vanilla1122.block("COBBLESTONE");
        assertEquals(2.0F, hardness(cobble));
        assertEquals(Blocks.COBBLESTONE.getExplosionResistance(), cobble.getExplosionResistance(null));
        assertEquals(-1.0F, hardness(Vanilla1122.block("BEDROCK")));
        assertEquals(2.0F, hardness(Vanilla1122.block("OAK_STAIRS")));
    }

    @Test
    void modernStandInsAndOnDemandVanillaWrappersHaveTheirRealProperties() {
        assertEquals(Blocks.COPPER_BLOCK.defaultDestroyTime(), hardness(Vanilla1122.standInBlock(Blocks.COPPER_BLOCK)));
        Block torch = Vanilla1122.blockForModern(Blocks.TORCH);
        assertEquals(Blocks.TORCH.defaultBlockState().getLightEmission(), torch.getLightValue(torch.getDefaultState()));
    }

    @Test
    void typedVanillaWrappersKeepTheSameProperties() {
        Block stone = VanillaBlocks1122.block("STONE", new legacyconnector.v1_12_2.net.minecraft.block.BlockStone());
        assertEquals(1.5F, hardness(stone));
        assertEquals(Blocks.STONE.getExplosionResistance(), stone.getExplosionResistance(null));
    }

    /** Blocks.registerBlocks makes these of the class Block, whose state container is empty: a state's text is the name, and every metadata is that state. */
    @Test
    void plainBlocksHaveOneStateWithoutAProperty() {
        assertEquals(13, Vanilla1122.PLAIN.size());
        for (String field : Vanilla1122.PLAIN) {
            Block block = Vanilla1122.block(field);
            String name = "minecraft:" + field.toLowerCase(java.util.Locale.ROOT);
            var state = block.getDefaultState();
            assertTrue(state.getProperties().isEmpty(), field);
            assertEquals(name, state.toString());
            assertEquals(1, block.getBlockState().getValidStates().size(), field);
            assertSame(state, block.getStateFromMeta(5), field);
            assertEquals(0, block.getMetaFromState(state), field);
            var modern = StatesBridge1122.toModern(state);
            assertNotNull(modern, field);
            assertFalse(modern.isAir(), field);
            assertEquals(name, StatesBridge1122.toLegacy(modern).toString());
        }
    }

    /** No block of the game has the property of our stand-ins: all others have a class of their own here. */
    @Test
    void noBlockOfTheGameHasAPropertyOfOurs() throws Exception {
        var found = new java.util.TreeSet<String>();
        for (var f : legacyconnector.v1_12_2.net.minecraft.init.Blocks.class.getFields()) {
            if (!(f.get(null) instanceof Block b)) continue;
            for (var p : b.getBlockState().getProperties()) if (p == Vanilla1122.VanillaBlock.META) found.add(f.getName());
        }
        assertEquals(java.util.Set.of(), found);
    }

    private static float hardness(Block block) {
        return block.getDefaultState().getBlockHardness(null, new BlockPos(0, 0, 0));
    }
}
