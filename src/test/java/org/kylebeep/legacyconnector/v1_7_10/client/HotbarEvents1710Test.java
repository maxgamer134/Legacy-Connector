package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.GuiIngameForge;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderGameOverlayEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/**
 * GuiIngameForge.renderHotbar posted the HOTBAR element once before and once after the bar, and was called once a frame. Mods that listen to
 * RenderGameOverlayEvent itself hear both and count them: one that lets its overlay live for a number of events loses it early when there are more.
 */
class HotbarEvents1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Overlay {
        final List<String> seen = new ArrayList<>();

        @SubscribeEvent
        public void any(RenderGameOverlayEvent event) {
            if (event.type == ElementType.HOTBAR) seen.add(event.getClass().getSimpleName());
        }
    }

    /** The game's layers in one frame, as NeoForge's GuiLayerManager goes through them. */
    private static void frame(IEventBus bus, GuiGraphics gui) throws ReflectiveOperationException {
        for (var field : VanillaGuiLayers.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != ResourceLocation.class) continue;
            var name = (ResourceLocation) field.get(null);
            if (!bus.post(new RenderGuiLayerEvent.Pre(gui, DeltaTracker.ONE, name, (g, d) -> {})).isCanceled()) {
                bus.post(new RenderGuiLayerEvent.Post(gui, DeltaTracker.ONE, name, (g, d) -> {}));
            }
        }
    }

    @Test
    void aFrameHasOneBeforeAndOneAfterTheBar() throws Exception {
        IEventBus bus = BusBuilder.builder().build();
        HudEvents1710.registerLayers(bus);
        var overlay = new Overlay();
        MinecraftForge.EVENT_BUS.register(overlay);
        boolean hotbar = GuiIngameForge.renderHotbar;
        try (var game = new RunningGame()) {
            Allocated.set(game.minecraft, Minecraft.class, "window", Allocated.of(Window.class));
            Allocated.set(game.minecraft, Minecraft.class, "mouseHandler", Allocated.of(MouseHandler.class));
            var scale = Allocated.of(OptionInstance.class);
            Allocated.set(scale, OptionInstance.class, "value", 1);
            Allocated.set(game.minecraft.options, Options.class, "guiScale", scale);
            var gui = Allocated.of(GuiGraphics.class);
            Allocated.set(gui, GuiGraphics.class, "pose", new PoseStack());
            Allocated.set(gui, GuiGraphics.class, "minecraft", game.minecraft);

            frame(bus, gui);
            assertEquals(List.of("Pre", "Post"), overlay.seen);
            for (int i = 1; i < 5; i++) frame(bus, gui);
            assertEquals(10, overlay.seen.size(), "five frames");

            overlay.seen.clear();
            game.hud(false);
            frame(bus, gui);
            assertEquals(List.of(), overlay.seen, "F1");
            game.hud(true);
            GuiIngameForge.renderHotbar = false;
            frame(bus, gui);
            assertEquals(List.of(), overlay.seen, "switched off");
        } finally {
            GuiIngameForge.renderHotbar = hotbar;
            MinecraftForge.EVENT_BUS.unregister(overlay);
        }
    }
}
