package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@code EntityRenderer.fovModifierHand} of 1.7.10 and 1.12.2: {@code += (wanted - it) * 0.5F} a tick, a field of each renderer that starts at 0. */
class RendererZoomTest {
    private float now = 1.0F, before = 1.0F;

    @BeforeEach
    @AfterEach
    void gamesOwn() {
        RendererZoom.reset();
    }

    private void frame(Object renderer) {
        float[] own = RendererZoom.change(renderer, now, before);
        if (own == null) return;
        now = own[0];
        before = own[1];
    }

    private void tick(Object renderer, float wanted) {
        frame(renderer);
        before = now;
        now = Math.clamp(now + (wanted - now) * 0.5F, 0.1F, 1.5F);
    }

    @Test
    void aNewRendererStartsAtNothingAndEasesUp() {
        Object mods = new Object();
        frame(mods);
        assertTrue(RendererZoom.empty(now, before), "until its first tick the view has no angle");
        tick(mods, 1.2F);
        assertEquals(0.0F, before);
        assertEquals(0.6F, now, 1e-6);
        assertFalse(RendererZoom.empty(now, before));
        tick(mods, 1.2F);
        assertEquals(0.9F, now, 1e-6);
    }

    @Test
    void theGamesOwnStandsStillAndTheModsGoesOnWhereItStood() {
        Object mods = new Object(), games = RendererZoom.games();
        tick(mods, 1.2F);
        tick(mods, 1.2F);
        frame(games);
        assertEquals(1.0F, now);
        assertEquals(1.0F, before);
        tick(games, 1.3F);
        assertEquals(1.15F, now, 1e-6);
        frame(mods);
        assertEquals(0.9F, now, 1e-6);
        assertEquals(0.6F, before, 1e-6);
        assertNull(RendererZoom.change(mods, now, before), "the same renderer keeps the counter it has");
    }

    @Test
    void theGameBeforeItsFirstTickKeepsItsOwnWay() {
        assertFalse(RendererZoom.empty(0.0F, 0.0F));
    }

    @Test
    void oldCodeReachesTheCounterOfARendererNotInUse() {
        Object mods = new Object();
        assertNull(RendererZoom.kept(null, false), "the one in use");
        RendererZoom.kept(mods, true)[0] = 1.0F;
        frame(mods);
        assertArrayEquals(new float[] {1.0F, 0.0F}, new float[] {now, before});
        assertNull(RendererZoom.kept(mods, true));
        assertEquals(1.0F, RendererZoom.kept(null, false)[0]);
    }

    /** The places the mixin names are in the game: require = 0 would leave a missing one out without a word. */
    @Test
    void theHooksHaveTheirPlaces() throws Exception {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = net.minecraft.client.renderer.GameRenderer.class.getResourceAsStream("GameRenderer.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        assertTrue(node.methods.stream().anyMatch(m -> m.name.equals("tickFov") && m.desc.equals("()V")));
        var level = node.methods.stream().filter(m -> m.name.equals("renderLevel")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/client/DeltaTracker;)V", level.desc);
        int matrices = 0;
        for (var insn : level.instructions) {
            if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.name.equals("getProjectionMatrix") && call.desc.equals("(D)Lorg/joml/Matrix4f;")) matrices++;
        }
        assertEquals(2, matrices, "the frame's own first, then the one of the search for what is in view");
    }
}
