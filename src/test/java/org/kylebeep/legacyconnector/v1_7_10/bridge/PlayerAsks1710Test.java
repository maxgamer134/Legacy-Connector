package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Two questions about a player that the old Forge put to its mods: whether the tool gets the block's drops, and that the player woke up. */
class PlayerAsks1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static net.neoforged.bus.api.IEventBus bus() {
        return net.neoforged.bus.api.BusBuilder.builder().build();
    }

    private static net.minecraft.world.entity.player.Player player() throws ReflectiveOperationException {
        var player = org.kylebeep.legacyconnector.Allocated.of(Slotted.class);
        org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(player));
        return player;
    }

    /** A player with the field the mixin gives every entity in the game. */
    static final class Slotted extends net.minecraft.server.level.ServerPlayer implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        private Slotted() {
            super(null, null, null, null);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    public static final class Mod {
        final java.util.List<String> told = new java.util.ArrayList<>();

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void harvest(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck event) {
            told.add("harvest " + event.success);
            event.success = !event.success;
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void woke(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerWakeUpEvent event) {
            told.add("woke " + event.wakeImmediatly + " " + event.updateWorld + " " + event.setSpawn);
        }
    }

    private final Mod mod = new Mod();

    @BeforeEach
    void listen() {
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(mod);
    }

    @AfterEach
    void stop() {
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(mod);
    }

    @Test
    void theModAnswersTheGamesQuestion() throws ReflectiveOperationException {
        var bus = bus();
        ForgeEvents1710.register(bus);
        var player = player();
        var state = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var event = bus.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck(player, state, null, net.minecraft.core.BlockPos.ZERO, false));
        assertEquals(java.util.List.of("harvest false"), mod.told);
        assertTrue(event.canHarvest());
    }

    private static net.minecraft.world.entity.player.Player player(boolean client) throws ReflectiveOperationException {
        var level = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerLevel.class);
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.world.level.Level.class, "isClientSide", client);
        var player = player();
        org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.Entity.class, "level", level);
        return player;
    }

    /** The third is whether the bed becomes the spawn point: on the server when nothing woke the player at once, on the client never. */
    @Test
    void wakingUpIsTold() throws ReflectiveOperationException {
        var bus = bus();
        ForgeEvents1710.register(bus);
        bus.post(new net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent(player(false), true, false));
        bus.post(new net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent(player(false), false, true));
        bus.post(new net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent(player(true), false, false));
        assertEquals(java.util.List.of("woke true false false", "woke false true true", "woke false false false"), mod.told);
    }
}
