package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** A mod's subclass in {@code Minecraft.entityRenderer}: its overrides run around the modern steps, which are their {@code super} calls. */
class RendererOverrides1122Test {
    private static final List<String> LOG = new ArrayList<>();
    private static RuntimeException fails;

    public static class Around extends EntityRenderer {
        public Around() {
            super(null, null);
        }

        @Override
        public void updateCameraAndRender(float partialTicks, long nanoTime) {
            LOG.add("before frame " + partialTicks);
            super.updateCameraAndRender(partialTicks, nanoTime);
            LOG.add("after frame");
        }

        @Override
        public void renderWorld(float partialTicks, long finishTimeNano) {
            LOG.add("before world");
            if (fails != null) throw fails;
            super.renderWorld(partialTicks, finishTimeNano);
            LOG.add("after world");
        }
    }

    public static class Copied extends EntityRenderer {
        public Copied() {
            super(null, null);
        }

        @Override
        public void updateCameraAndRender(float partialTicks, long nanoTime) {
            LOG.add("own frame");
        }

        @Override
        public void getMouseOver(float partialTicks) {
            LOG.add("own search");
            RendererOverrides1122.targeted();
        }
    }

    private static void frame() {
        RendererOverrides1122.frame(0.5F, 0L, () -> {
            LOG.add("frame");
            RendererOverrides1122.world(0.5F, 0L, () -> LOG.add("world"));
        });
    }

    @BeforeEach
    @AfterEach
    void reset() throws Exception {
        LOG.clear();
        fails = null;
        RendererOverrides1122.replaced(null);
        var failures = RendererOverrides1122.class.getDeclaredField("FAILURES");
        failures.setAccessible(true);
        java.util.Arrays.fill((int[]) failures.get(null), 0);
    }

    @Test
    void eachOverrideRunsAroundTheStepItStoodFor() throws Exception {
        frame();
        assertEquals(List.of("frame", "world"), LOG);
        LOG.clear();
        RendererOverrides1122.replaced(Allocated.of(Around.class));
        frame();
        assertEquals(List.of("before frame 0.5", "frame", "before world", "world", "after world", "after frame"), LOG);
    }

    /** {@code Minecraft.renderGlobal} draws nothing while the modern renderer draws the frame's world, and only then. */
    @Test
    void thePassesOfTheFrameAreTheGamesOwnOnlyWhileItsWorldIsDrawn() throws Exception {
        var seen = new ArrayList<Boolean>();
        Runnable look = () -> seen.add(org.kylebeep.legacyconnector.client.SecondWorldView.gameDraws());
        long frames = org.kylebeep.legacyconnector.client.SecondWorldView.frames();
        look.run();
        RendererOverrides1122.frame(0.5F, 0L, () -> {
            look.run(); // before the world: a render tick handler draws a view of its own
            RendererOverrides1122.world(0.5F, 0L, look);
            look.run();
        });
        assertEquals(List.of(false, false, true, false), seen);
        assertEquals(frames + 1, org.kylebeep.legacyconnector.client.SecondWorldView.frames());
        assertThrows(IllegalStateException.class, () -> RendererOverrides1122.world(0.5F, 0L, () -> {
            throw new IllegalStateException();
        }));
        seen.clear();
        look.run();
        org.kylebeep.legacyconnector.client.SecondWorldView.inGameWorld(() -> org.kylebeep.legacyconnector.client.SecondWorldView.inGameWorld(look));
        look.run();
        assertEquals(List.of(false, true, false), seen);
    }

    /** What a mod's copy of the old frame draws before the modern one lies under it. */
    @Test
    void aFrameOfAModIsKnownUntilItsSuperCall() throws Exception {
        var seen = new ArrayList<Boolean>();
        before = () -> seen.add(RendererOverrides1122.beforeFrame());
        RendererOverrides1122.replaced(Allocated.of(Asking.class));
        seen.add(RendererOverrides1122.beforeFrame());
        frame();
        seen.add(RendererOverrides1122.beforeFrame());
        assertEquals(List.of(false, true, false, false), seen);
    }

    private static Runnable before;

    public static class Asking extends EntityRenderer {
        public Asking() {
            super(null, null);
        }

        @Override
        public void updateCameraAndRender(float partialTicks, long nanoTime) {
            before.run();
            super.updateCameraAndRender(partialTicks, nanoTime);
            before.run();
        }
    }

    @Test
    void aStepWithoutItsSuperCallIsStillDoneOnce() throws Exception {
        RendererOverrides1122.replaced(Allocated.of(Copied.class));
        frame();
        assertEquals(List.of("own frame", "frame", "world"), LOG);
        LOG.clear();
        RendererOverrides1122.pick(0.5F, () -> LOG.add("search"));
        assertEquals(List.of("own search"), LOG, "it found its own target");
    }

    @Test
    void aWorldDrawnOutsideAFrameIsNotTheFrames() throws Exception {
        RendererOverrides1122.replaced(Allocated.of(Around.class));
        RendererOverrides1122.world(0.5F, 0L, () -> LOG.add("world"));
        assertEquals(List.of("world"), LOG);
    }

    @Test
    void aFailingOverrideCostsNoPicture() throws Exception {
        RendererOverrides1122.replaced(Allocated.of(Around.class));
        fails = new IllegalStateException("the mod's");
        frame();
        assertEquals(List.of("before frame 0.5", "frame", "before world", "world", "after frame"), LOG);
    }

    @Test
    void theGamesOwnFailureStaysTheGames() throws Exception {
        RendererOverrides1122.replaced(Allocated.of(Around.class));
        var games = new IllegalStateException("the game's");
        assertSame(games, assertThrows(IllegalStateException.class, () -> RendererOverrides1122.frame(0.5F, 0L, () -> {
            throw games;
        })));
    }
}
