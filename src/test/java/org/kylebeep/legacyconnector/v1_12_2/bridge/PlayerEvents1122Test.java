package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidTank;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.BusBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Events mods of 1.8.9 to 1.12.2 listen to and the layer did not post: who gets a block's drops, and a tank that fills or drains. */
class PlayerEvents1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    public static final class Listens {
        final List<String> heard = new ArrayList<>();

        @SubscribeEvent
        public void harvests(PlayerEvent.HarvestCheck e) {
            heard.add(e.getTargetBlock().getBlock().getRegistryName() + " " + e.canHarvest() + " " + (e.getEntityPlayer() != null));
            e.setCanHarvest(!e.canHarvest());
        }

        @SubscribeEvent
        public void fills(FluidEvent.FluidFillingEvent e) {
            heard.add("+" + e.getAmount() + " of " + e.getFluid().amount);
        }

        @SubscribeEvent
        public void drains(FluidEvent.FluidDrainingEvent e) {
            heard.add("-" + e.getAmount() + " of " + (e.getFluid() == null ? "none" : e.getFluid().amount));
        }
    }

    private interface Run {
        void run() throws Exception;
    }

    private static List<String> listening(Run run) throws Exception {
        var listener = new Listens();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            run.run();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        return listener.heard;
    }

    @Test
    void theModsDecideWhoGetsTheDrops() throws Exception {
        var bus = BusBuilder.builder().build();
        org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.register(bus);
        var level = BlocksLevel.of(Map.of()).withServer().writable();
        var player = AServerPlayer.source(level);
        assertEquals(List.of("minecraft:stone false true", "minecraft:stone true true"), listening(() -> {
            assertTrue(asked(bus, player, Blocks.STONE, false));
            assertFalse(asked(bus, player, Blocks.STONE, true));
            assertTrue(asked(bus, player, Blocks.DIRT, true), "nobody is asked about a block any hand harvests");
        }));
        assertFalse(asked(bus, player, Blocks.STONE, false), "without a listener the game's answer stays");
    }

    private static boolean asked(net.neoforged.bus.api.IEventBus bus, net.minecraft.world.entity.player.Player player, Block block, boolean harvests) {
        return bus.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck(player, block.defaultBlockState(), player.level(), BlockPos.ZERO,
                harvests)).canHarvest();
    }

    @Test
    void aTankOfAMachineTellsWhatMoves() throws Exception {
        var water = new FluidStack(FluidRegistry.WATER, 600);
        assertEquals(List.of("+600 of 600", "+400 of 1000", "-300 of 700", "-700 of none"), listening(() -> {
            var tank = new FluidTank(1000);
            tank.setTileEntity(new TileEntity() {
            });
            tank.fill(water, false);
            tank.fill(water, true);
            tank.fill(water, true);
            tank.drain(300, false);
            tank.drain(300, true);
            tank.drain(5000, true);
        }));
        assertEquals(List.of(), listening(() -> new FluidTank(1000).fill(water, true)), "a tank without a machine tells nobody");
    }
}
