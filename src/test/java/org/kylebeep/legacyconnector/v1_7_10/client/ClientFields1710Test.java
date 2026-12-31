package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Fields of 1.7.10's client classes that mods write or read directly. */
class ClientFields1710Test {
    /** The game without its window: which screen it shows. */
    static class Shown extends net.minecraft.client.Minecraft {
        int opened;

        Shown() {
            super(null);
        }

        @Override
        public boolean isSameThread() {
            return true;
        }

        @Override
        public void setScreen(Screen next) {
            opened++;
            screen = next;
        }
    }

    private Shown game;
    private net.minecraft.client.Minecraft before;

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @BeforeEach
    void start() throws Exception {
        before = net.minecraft.client.Minecraft.getInstance();
        game = Allocated.of(Shown.class);
        put(game);
    }

    @AfterEach
    void stop() throws Exception {
        put(before);
    }

    private static void put(net.minecraft.client.Minecraft value) throws Exception {
        var f = net.minecraft.client.Minecraft.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, value);
    }

    @Test
    void aScreenPutInTheFieldIsShown() {
        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen own = new GuiScreen() {};
        Minecraft.mcc$set$currentScreen(mc, own);
        assertSame(own, ((LegacyScreen) game.screen).legacy());
        assertSame(own, Minecraft.mcc$get$currentScreen(mc));
        Minecraft.mcc$set$currentScreen(mc, own);
        assertEquals(1, game.opened, "it was there already");
    }

    @Test
    void nullInTheFieldClosesTheScreen() {
        Minecraft mc = Minecraft.getMinecraft();
        game.screen = new LegacyScreen(new GuiScreen() {});
        Minecraft.mcc$set$currentScreen(mc, null);
        assertNull(game.screen);
        assertEquals(1, game.opened);
    }

    @Test
    void aModernModsScreenIsNotClosedOrBroughtBack() throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        Screen modern = modernmod.ModernScreenForTests.make();
        game.screen = modern;
        GuiScreen seen = Minecraft.mcc$get$currentScreen(mc);
        assertNotNull(seen, "old code sees that a screen is open");
        Minecraft.mcc$set$currentScreen(mc, seen);
        Minecraft.mcc$set$currentScreen(mc, null);
        assertSame(modern, game.screen, "null does not close it");
        assertEquals(0, game.opened);
        game.screen = null; // it closed itself
        Minecraft.mcc$set$currentScreen(mc, seen);
        assertNull(game.screen, "a view kept from before does not bring it back");
        assertEquals(0, game.opened);
    }

    @Test
    void aModernModsScreenComesBackAfterTheModsOwn() throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        Screen modern = modernmod.ModernScreenForTests.make();
        game.screen = modern;
        GuiScreen seen = Minecraft.mcc$get$currentScreen(mc);
        GuiScreen own = new GuiScreen() {};
        Minecraft.mcc$set$currentScreen(mc, own);
        assertSame(own, ((LegacyScreen) game.screen).legacy());
        Minecraft.mcc$set$currentScreen(mc, seen);
        assertSame(modern, game.screen);
    }

    @Test
    void theVignetteIsTheGames() throws Exception {
        Gui hud = Allocated.of(Gui.class);
        Allocated.set(game, net.minecraft.client.Minecraft.class, "gui", hud);
        hud.vignetteBrightness = 0.75F;
        assertEquals(0.75F, GuiIngame.mcc$get$prevVignetteBrightness(null));
        GuiIngame.mcc$set$prevVignetteBrightness(null, 0.0F);
        assertEquals(0.0F, hud.vignetteBrightness);
    }

    @Test
    void theZoomIsTheGames() throws Exception {
        GameRenderer view = Allocated.of(GameRenderer.class);
        Allocated.set(game, net.minecraft.client.Minecraft.class, "gameRenderer", view);
        EntityRenderer.mcc$set$fovModifierHand(null, 1.15F);
        EntityRenderer.mcc$set$fovModifierHandPrev(null, 1.1F);
        assertEquals(1.15F, EntityRenderer.mcc$get$fovModifierHand(null));
        assertEquals(1.1F, EntityRenderer.mcc$get$fovModifierHandPrev(null));
        for (var field : java.util.Map.of("fov", 1.15F, "oldFov", 1.1F).entrySet()) {
            var f = GameRenderer.class.getDeclaredField(field.getKey());
            f.setAccessible(true);
            assertEquals(field.getValue(), f.get(view));
        }
    }

    @Test
    void inTheFrontViewLabelsOverBlocksAreTurnedAround() throws Exception {
        var viewer = Allocated.of(net.minecraft.world.entity.animal.Pig.class);
        viewer.yRotO = 30;
        viewer.setYRot(50);
        viewer.xRotO = 10;
        viewer.setXRot(20);
        var tiles = TileEntityRendererDispatcher.instance;
        var entities = RenderManager.instance;
        float[] old = {tiles.field_147562_h, tiles.field_147563_i, entities.playerViewY, entities.playerViewX};
        try {
            LegacyBlockEntityRenderer.view(tiles, entities, viewer, 0.25F, false);
            assertArrayEquals(new float[] {35, 12.5F, 35, 12.5F}, new float[] {tiles.field_147562_h, tiles.field_147563_i, entities.playerViewY, entities.playerViewX});
            LegacyBlockEntityRenderer.view(tiles, entities, viewer, 0.25F, true);
            assertArrayEquals(new float[] {35, 12.5F, 215, 12.5F}, new float[] {tiles.field_147562_h, tiles.field_147563_i, entities.playerViewY, entities.playerViewX});
        } finally {
            tiles.field_147562_h = old[0];
            tiles.field_147563_i = old[1];
            entities.playerViewY = old[2];
            entities.playerViewX = old[3];
        }
    }
}
