package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidEvent;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTank;
import net.neoforged.bus.api.BusBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.HostedBeds;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Events mods of 1.7.10 listen to and the layer did not post: getting up, the harvest check of a direct question, a tank that fills or drains. */
class PlayerEvents1710Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    public static final class Listens {
        final List<String> heard = new ArrayList<>();
        PlayerWakeUpEvent woke;

        @SubscribeEvent
        public void wakes(PlayerWakeUpEvent e) {
            woke = e;
            heard.add(e.wakeImmediatly + " " + e.updateWorld + " " + e.setSpawn);
        }

        @SubscribeEvent
        public void harvests(PlayerEvent.HarvestCheck e) {
            heard.add(e.block == Blocks.stone ? "stone" : "other");
            e.success = !e.success;
        }

        @SubscribeEvent
        public void fills(FluidEvent.FluidFillingEvent e) {
            heard.add("+" + e.amount + " of " + e.fluid.amount + " at " + e.x + " " + e.y + " " + e.z);
        }

        @SubscribeEvent
        public void drains(FluidEvent.FluidDrainingEvent e) {
            heard.add("-" + e.amount + " of " + (e.fluid == null ? "none" : e.fluid.amount));
        }
    }

    private interface Run {
        void run(Listens listener) throws Exception;
    }

    private static List<String> listening(Run run) throws Exception {
        var listener = new Listens();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            run.run(listener);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        return listener.heard;
    }

    @Test
    void gettingUpIsHeard() throws Exception {
        var bus = BusBuilder.builder().build();
        ForgeEvents1710.register(bus);
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().writable());
        assertEquals(List.of("false true true", "true true false", "false false false"), listening(l -> {
            bus.post(new net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent(player, false, true));
            assertNotNull(l.woke.entityPlayer);
            bus.post(new net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent(player, true, true));
            HostedBeds.waking(false, () -> bus.post(new net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent(player, false, false)));
        }));
    }

    @Test
    void thePlayersOwnAnswerAsksTheMods() throws Exception {
        var player = (EntityPlayer) EntityBridge.wrap(AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().writable()));
        assertFalse(player.canHarvestBlock(Blocks.stone), "an empty hand");
        assertEquals(List.of("stone"), listening(l -> assertTrue(player.canHarvestBlock(Blocks.stone))));
    }

    @Test
    void theGameAsksOnlyAboutBlocksThatNeedATool() throws Exception {
        var bus = BusBuilder.builder().build();
        ForgeEvents1710.register(bus);
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().writable());
        assertEquals(List.of("stone"), listening(l -> {
            for (var block : List.of(net.minecraft.world.level.block.Blocks.DIRT, net.minecraft.world.level.block.Blocks.STONE)) {
                assertTrue(bus.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck(player, block.defaultBlockState(), player.level(),
                        net.minecraft.core.BlockPos.ZERO, block == net.minecraft.world.level.block.Blocks.DIRT)).canHarvest());
            }
        }));
    }

    @Test
    void aTankOfAMachineTellsWhatMoves() throws Exception {
        var tile = new TileEntity() {
        };
        tile.xCoord = 1;
        tile.yCoord = 2;
        tile.zCoord = 3;
        class Tank extends FluidTank {
            Tank(TileEntity of) {
                super(1000);
                tile = of;
            }
        }
        var water = new FluidStack(FluidRegistry.WATER, 600);
        assertEquals(List.of("+600 of 600 at 1 2 3", "+400 of 1000 at 1 2 3", "-300 of 700", "-700 of none"), listening(l -> {
            var tank = new Tank(tile);
            tank.fill(water, false);
            tank.fill(water, true);
            tank.fill(water, true);
            tank.drain(300, false);
            tank.drain(300, true);
            tank.drain(5000, true);
        }));
        assertEquals(List.of(), listening(l -> new Tank(null).fill(water, true)), "a tank without a machine tells nobody");
    }
}
