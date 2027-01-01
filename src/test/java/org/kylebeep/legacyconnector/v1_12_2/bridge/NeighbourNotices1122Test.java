package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** World.notifyNeighborsOfStateChange of 1.12.2: its third argument is the event's getForceRedstoneUpdate, and a cancelled event ends the call. */
class NeighbourNotices1122Test {
    private static final BlockPos AT = new BlockPos(1, 70, 1);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static NeighborNotifyEvent event(BlockPos at) throws ReflectiveOperationException {
        return new NeighborNotifyEvent(BlocksLevel.of(Map.of()), at, Blocks.STONE.defaultBlockState(), EnumSet.allOf(Direction.class), false);
    }

    @Test
    void theEventKnowsWhetherObserversAreTold() throws ReflectiveOperationException {
        assertFalse(NeighbourNotices1122.observers(event(AT)));
        try (var call = NeighbourNotices1122.calling(AT, true)) {
            assertFalse(NeighbourNotices1122.observers(event(AT.above())), "another place's");
            var first = event(AT);
            assertTrue(NeighbourNotices1122.observers(first));
            NeighbourNotices1122.heard(first, false);
            assertFalse(NeighbourNotices1122.observers(event(AT)), "a neighbour's answer to it");
            assertFalse(call.refused());
        }
        try (var call = NeighbourNotices1122.calling(AT, false)) {
            assertFalse(NeighbourNotices1122.observers(event(AT)));
        }
    }

    public static final class Hears {
        final java.util.List<Boolean> observers = new java.util.ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void listens(legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.NeighborNotifyEvent event) {
        }
    }

    /** World.markAndNotifyBlock passes true: any block set with flag 1, by a mod or by the game. */
    @Test
    void aChangedBlockTellsObserversToo() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var mod = new Hears();
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(mod);
        try (var events = new org.kylebeep.legacyconnector.GameEvents().on(NeighborNotifyEvent.class, e -> {
            mod.observers.add(NeighbourNotices1122.observers(e));
            NeighbourNotices1122.heard(e, false);
        })) {
            NeighbourNotices1122.listening();
            var game = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            NeighbourNotices1122.changed(AT, () -> {
                game.post(new NeighborNotifyEvent(level, AT, Blocks.STONE.defaultBlockState(), EnumSet.allOf(Direction.class), false));
                game.post(new NeighborNotifyEvent(level, AT.above(), Blocks.STONE.defaultBlockState(), EnumSet.allOf(Direction.class), false));
            });
            assertEquals(java.util.List.of(true, false), mod.observers);
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }

    @Test
    void onlyAnOldModsCancellingEndsTheCall() throws ReflectiveOperationException {
        var refused = event(AT);
        try (var outer = NeighbourNotices1122.calling(AT.below(), true)) {
            try (var call = NeighbourNotices1122.calling(AT, true)) {
                NeighbourNotices1122.heard(refused, true);
                assertTrue(call.refused());
            }
            assertFalse(outer.refused());
            assertTrue(NeighbourNotices1122.observers(event(AT.below())), "the outer call goes on");
        }
    }
}
