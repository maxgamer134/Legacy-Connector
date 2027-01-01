package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerInteractEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;

/** LeftClickBlock.getHitVec: ForgeHooks.rayTraceEyeHitVec, the place the player looks at, and null when the look meets nothing. */
class LeftClickPlace1122Test {
    public static final class Hears {
        final List<Vec3d> places = new ArrayList<>();

        @SubscribeEvent
        public void clicked(PlayerInteractEvent.LeftClickBlock event) {
            places.add(event.getHitVec());
        }
    }

    private static void register(net.neoforged.bus.api.IEventBus bus) {
        try {
            var interactions = EventBridge1122.class.getDeclaredMethod("registerInteractions", net.neoforged.bus.api.IEventBus.class);
            interactions.setAccessible(true);
            interactions.invoke(null, bus);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void thePlaceIsWhereThePlayerLooks() throws ReflectiveOperationException {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var at = new BlockPos(0, 65, 3);
        var player = AServerPlayer.source(BlocksLevel.of(Map.of(at, Blocks.STONE.defaultBlockState())).withServer().withWorldData());
        player.setPos(0.25, 64, 0.5);
        player.setYRot(0); // south
        player.setXRot(0);
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var events = new GameEvents().through(LeftClickPlace1122Test::register, LeftClickBlock.class)) {
            var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            bus.post(new LeftClickBlock(player, at, Direction.NORTH, LeftClickBlock.Action.START));
            player.setXRot(-90);
            bus.post(new LeftClickBlock(player, at, Direction.NORTH, LeftClickBlock.Action.START));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        assertEquals(2, mod.places.size());
        var place = mod.places.get(0);
        assertEquals(0.25, place.x, 1.0E-6);
        assertEquals(64 + player.getEyeHeight(), place.y, 1.0E-5);
        assertEquals(3.0, place.z, 1.0E-6);
        assertNull(mod.places.get(1));
    }
}
