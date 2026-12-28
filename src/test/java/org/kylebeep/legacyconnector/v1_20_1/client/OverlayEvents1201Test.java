package org.kylebeep.legacyconnector.v1_20_1.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_20_1.ForgeApiTailClient1201;
import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.GuiOverlayManager;
import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.client.CameraOverlays;
import org.kylebeep.legacyconnector.core.client.CameraOverlays.Part;

/** The five overlays of the camera layer have events of their own, and one can be cancelled without the others. */
class OverlayEvents1201Test {
    private static RenderGuiLayerEvent.Pre pre(Identifier name) {
        return new RenderGuiLayerEvent.Pre(null, DeltaTracker.ONE, name, (g, d) -> {});
    }

    private static RenderGuiLayerEvent.Post post(Identifier name) {
        return new RenderGuiLayerEvent.Post(null, DeltaTracker.ONE, name, (g, d) -> {});
    }

    @Test
    void eachOfTheFiveIsAskedAndOnlyTheCancelledOneIsLeftOut() {
        IEventBus bus = BusBuilder.builder().build();
        OverlayEvents1201.register(bus);
        List<String> seen = new ArrayList<>();
        bus.addListener((RenderGuiLayerEvent.Pre e) -> {
            var overlay = ForgeApiTailClient1201.layerOverlay(e);
            if (e.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) return;
            seen.add("pre " + overlay.id().getPath());
            if (overlay == VanillaGuiOverlay.VIGNETTE.type()) e.setCanceled(true);
        });
        bus.addListener((RenderGuiLayerEvent.Post e) -> {
            if (!e.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS)) seen.add("post " + ForgeApiTailClient1201.layerOverlay(e).id().getPath());
        });

        assertFalse(bus.post(pre(VanillaGuiLayers.CAMERA_OVERLAYS)).isCanceled(), "the layer is drawn for the other four");
        assertEquals(List.of("pre vignette"), seen, "the others are asked when the game comes to them");
        assertTrue(CameraOverlays.cancelled(Part.VIGNETTE));
        CameraOverlays.reach(Part.SPYGLASS);
        assertEquals(List.of("pre vignette", "pre spyglass"), seen, "no Post for a cancelled one, as in Forge");
        // third person or a spyglass: the game goes on to the frost without looking at the helmet
        CameraOverlays.reach(Part.FROSTBITE);
        assertEquals(List.of("post spyglass", "pre helmet", "post helmet", "pre frostbite"), seen.subList(2, seen.size()));
        CameraOverlays.reach(Part.FROSTBITE);
        CameraOverlays.reach(Part.PORTAL);
        assertFalse(CameraOverlays.cancelled(Part.PORTAL));
        bus.post(post(VanillaGuiLayers.CAMERA_OVERLAYS));
        assertEquals(List.of("post frostbite", "pre portal", "post portal"), seen.subList(6, seen.size()));
        assertFalse(CameraOverlays.cancelled(Part.VIGNETTE), "asked again next frame");
        CameraOverlays.reach(Part.PORTAL);
        assertEquals(9, seen.size(), "nothing outside the layer");
    }

    @Test
    void aLayerThatAnotherModDrawsHasAllEventsAndAFailedFrameIsNotFinishedLater() {
        IEventBus bus = BusBuilder.builder().build();
        OverlayEvents1201.register(bus);
        List<String> seen = new ArrayList<>();
        bus.addListener((RenderGuiLayerEvent.Pre e) -> seen.add("pre " + e.getName().getPath()));
        bus.addListener((RenderGuiLayerEvent.Post e) -> seen.add("post " + e.getName().getPath()));
        bus.post(pre(VanillaGuiLayers.CAMERA_OVERLAYS));
        seen.clear();
        bus.post(pre(VanillaGuiLayers.CAMERA_OVERLAYS));
        bus.post(post(VanillaGuiLayers.CAMERA_OVERLAYS));
        seen.removeIf(s -> s.endsWith(VanillaGuiLayers.CAMERA_OVERLAYS.getPath()));
        assertEquals(List.of("pre vignette", "post vignette", "pre spyglass", "post spyglass", "pre helmet", "post helmet", "pre frostbite", "post frostbite",
                "pre portal", "post portal"), seen);
    }

    @Test
    void anotherLayerHasOnlyItsOwnEvent() {
        IEventBus bus = BusBuilder.builder().build();
        OverlayEvents1201.register(bus);
        List<Identifier> seen = new ArrayList<>();
        bus.addListener((RenderGuiLayerEvent.Pre e) -> seen.add(e.getName()));
        bus.post(pre(VanillaGuiLayers.FOOD_LEVEL));
        assertEquals(List.of(VanillaGuiLayers.FOOD_LEVEL), seen);
    }

    @Test
    void overlaysHaveForgesIdsAndAreFoundByBothNames() {
        assertEquals(Identifier.withDefaultNamespace("mount_health"), VanillaGuiOverlay.MOUNT_HEALTH.id());
        assertEquals(VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiOverlay.MOUNT_HEALTH.mcc$layer());
        assertSame(VanillaGuiOverlay.MOUNT_HEALTH.type(), GuiOverlayManager.findOverlay(VanillaGuiLayers.VEHICLE_HEALTH));
        assertSame(VanillaGuiOverlay.MOUNT_HEALTH.type(), GuiOverlayManager.findOverlay(Identifier.withDefaultNamespace("mount_health")));
        assertSame(VanillaGuiOverlay.MOUNT_HEALTH.type(), ForgeApiTailClient1201.layerOverlay(pre(VanillaGuiLayers.VEHICLE_HEALTH)));
        assertNull(VanillaGuiOverlay.mcc$byEvent(VanillaGuiLayers.CAMERA_OVERLAYS), "the shared layer is none of its five");
        assertNotSame(VanillaGuiOverlay.FROSTBITE.type().overlay(), VanillaGuiOverlay.PLAYER_LIST.type().overlay(), "mods compare the renderers");
    }
}
