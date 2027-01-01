package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.LinkedHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** LevelRenderer.renderSky draws the sky's disc with the shader that is set, which the game sets before it: so does the old renderSky, and the caller's comes back. */
class VanillaSkyShaderTest {
    private static final class Sky extends LevelRenderer {
        static ShaderInstance drawnWith;

        private Sky() {
            super(null, null, null, null);
        }

        @Override
        public void renderSky(Matrix4f view, Matrix4f projection, float partialTick, Camera camera, boolean foggy, Runnable fog) {
            drawnWith = RenderSystem.getShader();
        }
    }

    private static java.lang.reflect.Field open(Class<?> owner, String name) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @Test
    void theDiscHasItsShader() throws ReflectiveOperationException {
        GameForTests.boot();
        var thread = open(RenderSystem.class, "renderThread");
        var position = open(GameRenderer.class, "positionShader");
        var set = open(RenderSystem.class, "shader");
        Object threadBefore = thread.get(null), positionBefore = position.get(null), setBefore = set.get(null);
        try (var game = new RunningGame()) {
            var mc = game.minecraft;
            var camera = Allocated.of(Camera.class);
            Allocated.set(camera, Camera.class, "position", Vec3.ZERO);
            var renderer = Allocated.of(GameRenderer.class);
            Allocated.set(renderer, GameRenderer.class, "mainCamera", camera);
            Allocated.set(mc, Minecraft.class, "gameRenderer", renderer);
            var level = Allocated.of(ClientLevel.class);
            Allocated.set(level, ClientLevel.class, "effects", new DimensionSpecialEffects.OverworldEffects());
            Allocated.set(mc, Minecraft.class, "level", level);
            var bosses = Allocated.of(BossHealthOverlay.class);
            Allocated.set(bosses, BossHealthOverlay.class, "events", new LinkedHashMap<>());
            var gui = Allocated.of(Gui.class);
            Allocated.set(gui, Gui.class, "bossOverlay", bosses);
            Allocated.set(mc, Minecraft.class, "gui", gui);
            Allocated.set(mc, Minecraft.class, "levelRenderer", Allocated.of(Sky.class));
            var own = Allocated.of(ShaderInstance.class);
            var mods = Allocated.of(ShaderInstance.class);
            thread.set(null, Thread.currentThread());
            position.set(null, own);
            set.set(null, mods);
            VanillaSky.draw(0.5F);
            assertSame(own, Sky.drawnWith);
            assertSame(mods, RenderSystem.getShader());
        } finally {
            thread.set(null, threadBefore);
            position.set(null, positionBefore);
            set.set(null, setBefore);
            Sky.drawnWith = null;
        }
    }
}
