package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.blaze3d.pipeline.RenderCall;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.Test;

/** Closing a texture whose set-up still waits in the render queue. */
class PatientDynamicTextureTest {
    @Test
    void aCloseWaitsForTheSetUp() throws Exception {
        assertFalse(RenderSystem.isOnRenderThread());
        var field = RenderSystem.class.getDeclaredField("recordingQueue");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var queue = (ConcurrentLinkedQueue<RenderCall>) field.get(null);
        List<RenderCall> before = new ArrayList<>(queue);
        queue.clear();
        try {
            var texture = new PatientDynamicTexture(new NativeImage(2, 2, true));
            assertEquals(2, queue.size(), "the game's set-up, then ours");
            queue.poll(); // needs a window
            texture.close();
            assertNotNull(texture.getPixels(), "the set-up reads them");
            queue.poll().execute();
            assertNull(texture.getPixels());
            texture.close();
        } finally {
            queue.clear();
            queue.addAll(before);
        }
    }

    private static final class Counted extends PatientDynamicTexture {
        int uploads;

        Counted(int[] source) {
            super(new NativeImage(2, 2, true));
            drawFrom(source);
        }

        @Override
        public void upload() {
            uploads++;
        }
    }

    private static NativeImage held(PatientDynamicTexture texture) throws Exception {
        var f = net.minecraft.client.renderer.texture.DynamicTexture.class.getDeclaredField("pixels");
        f.setAccessible(true);
        return (NativeImage) f.get(texture);
    }

    /** Runs {@code body} with an empty render queue; {@code setUp} stands for the render thread reaching the texture's own entries. */
    private static void queued(java.util.function.Consumer<Runnable> body) throws Exception {
        var field = RenderSystem.class.getDeclaredField("recordingQueue");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var queue = (ConcurrentLinkedQueue<RenderCall>) field.get(null);
        List<RenderCall> before = new ArrayList<>(queue);
        queue.clear();
        try {
            body.accept(() -> {
                queue.poll(); // needs a window
                queue.poll().execute();
            });
        } finally {
            queue.clear();
            queue.addAll(before);
        }
    }

    @Test
    void theCopyGoesOnceTheGraphicsCardHasIt() throws Exception {
        queued(setUp -> {
            try {
                int[] argb = {0xFF102030, 0x80405060, 0, 0xFFFFFFFF};
                var texture = new Counted(argb);
                assertTrue(texture.draw());
                texture.show();
                assertNotNull(held(texture), "the set-up in the queue reads the pixels");
                setUp.run();
                assertTrue(texture.draw());
                texture.show();
                assertEquals(2, texture.uploads);
                assertNull(held(texture));
                NativeImage asked = texture.getPixels();
                assertEquals(0xFF302010, asked.getPixelABGR(0, 0));
                assertEquals(0x80605040, asked.getPixelABGR(1, 0));
                assertTrue(texture.draw());
                texture.show();
                assertSame(asked, held(texture), "whoever asked may still write to them");
                texture.close();
                assertNull(texture.getPixels());
                assertFalse(texture.draw());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test
    void anAnimationKeepsItsCopyAndAFreedTextureCloses() throws Exception {
        queued(setUp -> {
            try {
                var texture = new Counted(new int[4]);
                setUp.run();
                for (int i = 0; i < 3; i++) {
                    assertTrue(texture.draw());
                    texture.show();
                    assertNull(held(texture));
                }
                assertTrue(texture.draw());
                texture.show();
                assertNotNull(held(texture));

                var still = new Counted(new int[4]);
                setUp.run();
                assertTrue(still.draw());
                still.show();
                still.close();
                assertNull(still.getPixels());
                assertFalse(still.draw());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }
}
