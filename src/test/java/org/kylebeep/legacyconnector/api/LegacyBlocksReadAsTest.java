package org.kylebeep.legacyconnector.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * The public contract of {@link LegacyBlocks#readAs}, seen through the reads and writes legacy code goes through: the named version family
 * reads the other state, writes keep the state they were given, the first pairing wins and pairings do not chain. The table is global and is
 * never emptied, so every test uses states of its own, ones no other test reads (waterlogged stairs).
 */
class LegacyBlocksReadAsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The pairings are the whole JVM's: the next test reads the blocks as they are. */
    @org.junit.jupiter.api.AfterAll
    static void noPairings() throws Exception {
        for (String field : List.of("V1710", "V1122")) {
            var pairs = org.kylebeep.legacyconnector.api.internal.BlockReadAs.class.getDeclaredField(field);
            pairs.setAccessible(true);
            ((java.util.Map<?, ?>) pairs.get(null)).clear();
        }
    }

    private static BlockState wet(Block stairs) {
        return stairs.defaultBlockState().setValue(StairBlock.WATERLOGGED, true);
    }

    @Test
    void legacy1710ReadsTheOtherStateAndWritesKeepItsOwn() {
        BlockState from = wet(Blocks.BRICK_STAIRS);
        BlockState to = Blocks.SPONGE.defaultBlockState();
        var own = BlockBridge.legacyBlock(from);
        int ownMeta = BlockBridge.legacyMeta(from);
        var old1122 = StatesBridge1122.toLegacy(from);
        assertNotSame(own, BlockBridge.legacyBlock(to), "control: two different blocks before the pairing");

        LegacyBlocks.readAs(from, to, LegacyVersion.V1_7_10);

        assertSame(BlockBridge.legacyBlock(to), BlockBridge.legacyBlock(from));
        assertEquals(BlockBridge.legacyMeta(to), BlockBridge.legacyMeta(from));
        // writes: the block that is there, and what writing its own legacy block and metadata gives
        assertSame(own, BlockBridge.rawLegacyBlock(from));
        assertSame(Blocks.BRICK_STAIRS, BlockBridge.toModern(own, ownMeta).getBlock());
        // the other family is not touched
        assertEquals(old1122, StatesBridge1122.toLegacy(from));
    }

    @Test
    void legacy1122ReadsTheOtherStateAndWritesKeepItsOwn() {
        BlockState from = wet(Blocks.STONE_BRICK_STAIRS);
        BlockState to = Blocks.SPONGE.defaultBlockState();
        var own = StatesBridge1122.toLegacy(from);
        var old1710 = BlockBridge.legacyBlock(from);
        assertNotEquals(own, StatesBridge1122.toLegacy(to), "control: two different states before the pairing");

        LegacyBlocks.readAs(from, to, LegacyVersion.V1_12_2);

        assertEquals(StatesBridge1122.toLegacy(to), StatesBridge1122.toLegacy(from));
        assertSame(StatesBridge1122.legacyBlock(to), StatesBridge1122.legacyBlock(from));
        assertSame(Blocks.STONE_BRICK_STAIRS, StatesBridge1122.toModern(own).getBlock());
        assertSame(old1710, BlockBridge.legacyBlock(from));
    }

    @Test
    void theFirstPairingWinsAndPairingsDoNotChain() {
        BlockState first = wet(Blocks.SANDSTONE_STAIRS);
        BlockState second = wet(Blocks.NETHER_BRICK_STAIRS);
        LegacyBlocks.readAs(second, Blocks.SPONGE.defaultBlockState(), LegacyVersion.V1_7_10);
        LegacyBlocks.readAs(first, second, LegacyVersion.V1_7_10);
        LegacyBlocks.readAs(first, Blocks.GLOWSTONE.defaultBlockState(), LegacyVersion.V1_7_10);

        assertSame(BlockBridge.rawLegacyBlock(second), BlockBridge.legacyBlock(first));
    }

    @Test
    void versionsThatReadModernStatesIgnoreTheCallAndNullsAreRefused() {
        BlockState from = wet(Blocks.QUARTZ_STAIRS);
        var own1710 = BlockBridge.legacyBlock(from);
        var own1122 = StatesBridge1122.toLegacy(from);
        LegacyBlocks.readAs(from, Blocks.SPONGE.defaultBlockState(), LegacyVersion.V1_20_1);
        LegacyBlocks.readAs(from, Blocks.SPONGE.defaultBlockState(), LegacyVersion.VB1_7_3);
        assertSame(own1710, BlockBridge.legacyBlock(from));
        assertEquals(own1122, StatesBridge1122.toLegacy(from));
        assertThrows(IllegalArgumentException.class, () -> LegacyBlocks.readAs(from, null, LegacyVersion.V1_7_10));
    }
}
