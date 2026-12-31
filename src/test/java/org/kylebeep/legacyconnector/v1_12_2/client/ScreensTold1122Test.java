package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiOpenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog;
import testmod1122.SidePanelGui;

/** What Forge 1.12.2 told its handlers about screens, boxes and fog, read from its bytecode. */
class ScreensTold1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Openings {
        final List<GuiScreen> seen = new ArrayList<>();
        boolean refuse;

        @SubscribeEvent
        public void opening(GuiOpenEvent e) {
            seen.add(e.getGui());
            if (refuse) e.setCanceled(true);
        }
    }

    private static LegacyContainerScreen1122 screen(SidePanelGui gui) throws ReflectiveOperationException {
        var screen = Allocated.of(LegacyContainerScreen1122.class);
        Allocated.set(screen, LegacyContainerScreen1122.class, "legacy", gui);
        return screen;
    }

    @Test
    void aContainerScreenTheServerOpensIsAnnouncedOnce() throws ReflectiveOperationException {
        var gui = Allocated.of(SidePanelGui.class);
        var screen = screen(gui);
        var handler = new Openings();
        MinecraftForge.EVENT_BUS.register(handler);
        try {
            // one a mod shows itself was announced before
            ScreenEvents1122.onOpening(new ScreenEvent.Opening(null, screen));
            assertEquals(0, handler.seen.size());
            ScreenEvents1122.openedByServer(screen);
            var opening = new ScreenEvent.Opening(null, screen);
            ScreenEvents1122.onOpening(opening);
            assertEquals(1, handler.seen.size());
            assertSame(gui, handler.seen.get(0));
            assertFalse(opening.isCanceled());
            assertSame(screen, opening.getNewScreen());
            ScreenEvents1122.onOpening(new ScreenEvent.Opening(null, screen));
            assertEquals(1, handler.seen.size(), "once for each time the server opens it");
            handler.refuse = true;
            ScreenEvents1122.openedByServer(screen);
            var refused = new ScreenEvent.Opening(null, screen);
            ScreenEvents1122.onOpening(refused);
            assertTrue(refused.isCanceled());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
        }
    }

    @Test
    void aBoxAboutNoItemHasItsOwnLines() {
        var parts = List.of(ClientTooltipComponent.create(Component.literal("Sort").withStyle(ChatFormatting.GOLD).getVisualOrderText()),
                ClientTooltipComponent.create(Component.literal("by name").getVisualOrderText()));
        assertEquals(List.of("\u00a76Sort", "by name"), ClientEvents1122.boxLines(ItemStack.EMPTY, parts));
    }

    @Test
    void theFogOfTheDistanceIsNotTheFogOfALiquid() {
        assertTrue(LegacyFog.ofDistance(FogType.NONE, null));
        assertFalse(LegacyFog.ofDistance(FogType.WATER, null));
        assertFalse(LegacyFog.ofDistance(FogType.LAVA, null));
        assertFalse(ClientEvents1122.inLiquid(null));
        assertFalse(ClientEvents1122.inLiquid(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState()));
        assertTrue(ClientEvents1122.inLiquid(legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER.getDefaultState()));
        assertTrue(ClientEvents1122.inLiquid(legacyconnector.v1_12_2.net.minecraft.init.Blocks.LAVA.getDefaultState()));
    }

    @Test
    void theCameraAngleIsHalfATurnFromTheViewers() {
        assertEquals(270.0F, ClientEvents1122.oldYaw(90.0F));
    }
}
