package org.kylebeep.legacyconnector.client.renderoracle;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.neoforged.neoforge.client.ClientHooks;
import org.kylebeep.legacyconnector.core.glsl.UniformCache;

/**
 * Draws the same moment of the game several times, a switch off and on in turn, and compares the pictures (called by client scenarios, between two
 * frames). No tick passes in between, so only what follows the clock or a random number moves; the pictures drawn with the same setting say how much.
 */
public final class StillFrames {
    private StillFrames() {}

    private static final int TRIES = 5;

    private static final java.util.Map<String, String> VIEWS = new java.util.LinkedHashMap<>();

    /** Compares the view the player has now with and without {@link UniformCache}; the answer is logged and kept for {@link #summary}. */
    public static String view(String name) {
        String line = name + ": " + uniformCache();
        VIEWS.put(name, line);
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").info(line);
        return line;
    }

    /** Compares the view the player has now with display lists and vertex buffers written out on every draw and drawn from the GPU. */
    public static String storedDraws(String name) {
        String line;
        try {
            line = name + ": " + compare(org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists::setBake);
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.setBake(true);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").info(line);
        return line;
    }

    /** How many of the views compared so far are the same, and what was found for each. */
    public static String summary() {
        long same = VIEWS.values().stream().filter(l -> l.contains(": PICTURE same")).count();
        return "PICTURES " + same + " of " + VIEWS.size() + " same; " + String.join("; ", VIEWS.values());
    }

    private static String uniformCache() {
        if (!UniformCache.ON) return "PICTURE not compared: legacyconnector.render.uniformCache is off";
        try {
            return compare(UniformCache::setSkipping);
        } finally {
            UniformCache.setSkipping(true);
        }
    }

    private static String compare(Consumer<Boolean> setting) {
        RenderSystem.assertOnRenderThread();
        String last = null;
        for (int i = 1; i <= TRIES; i++) {
            draw(); // settles what the frame before left
            int[][] off = new int[3][], on = new int[2][];
            for (int k = 0; k < 3; k++) {
                setting.accept(false);
                off[k] = draw();
                if (k == 2) break;
                setting.accept(true);
                on[k] = draw();
            }
            last = verdict(off, on);
            if (last.startsWith("PICTURE same")) return last + ", try " + i;
        }
        return last;
    }

    /**
     * {@code off[0], on[0], off[1], on[1], off[2]} in the order drawn: the same picture when no neighbours of different settings differ in more
     * pixels, or by more, than two pictures of one setting do.
     */
    static String verdict(int[][] off, int[][] on) {
        if (colours(off[0]) < 8) return "PICTURE empty: " + colours(off[0]) + " colours";
        long[] noise = max(max(difference(off[0], off[1]), difference(off[1], off[2])), difference(on[0], on[1]));
        long[] across = {0, 0};
        for (int k = 0; k < on.length; k++) across = max(across, max(difference(off[k], on[k]), difference(on[k], off[k + 1])));
        boolean same = across[0] <= noise[0] && across[1] <= noise[1];
        return "PICTURE " + (same ? "same" : "differs") + ": off to on " + across[0] + " pixels by at most " + across[1] + ", same setting " + noise[0]
                + " pixels by at most " + noise[1] + ", of " + off[0].length;
    }

    /** {pixels that differ, largest difference of a colour channel}. */
    static long[] difference(int[] a, int[] b) {
        if (a.length != b.length) return new long[] {Math.max(a.length, b.length), 255};
        long pixels = 0, most = 0;
        for (int i = 0; i < a.length; i++) {
            int x = a[i], y = b[i];
            if (x == y) continue;
            int d = 0;
            for (int shift = 0; shift < 24; shift += 8) d = Math.max(d, Math.abs((x >> shift & 255) - (y >> shift & 255)));
            if (d == 0) continue; // only alpha, which nobody sees
            pixels++;
            most = Math.max(most, d);
        }
        return new long[] {pixels, most};
    }

    private static long[] max(long[] a, long[] b) {
        return new long[] {Math.max(a[0], b[0]), Math.max(a[1], b[1])};
    }

    /** Different colours, counted up to 8. */
    private static int colours(int[] picture) {
        return (int) java.util.Arrays.stream(picture).map(c -> c & 0xFFFFFF).distinct().limit(8).count();
    }

    /** One frame as {@code Minecraft.runTick} draws it, at the partial tick of the frame before. */
    private static int[] draw() {
        Minecraft mc = Minecraft.getInstance();
        var target = mc.getMainRenderTarget();
        RenderSystem.clear(16640, Minecraft.ON_OSX);
        target.bindWrite(true);
        FogRenderer.setupNoFog();
        RenderSystem.enableCull();
        ClientHooks.fireRenderFramePre(mc.getDeltaTracker());
        mc.gameRenderer.render(mc.getDeltaTracker(), true);
        ClientHooks.fireRenderFramePost(mc.getDeltaTracker());
        target.unbindWrite();
        try (NativeImage image = Screenshot.takeScreenshot(target)) {
            return image.getPixelsABGR();
        }
    }
}
