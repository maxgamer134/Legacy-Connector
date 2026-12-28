package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Counts the draws of call sequences recorded from a lightning beam of glow layers, with the depth mask each quad is drawn under. */
class HeldBatchTest {
    private static RenderType glow, core, other;

    @BeforeAll
    static void types() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        glow = net.minecraft.client.renderer.rendertype.RenderTypes.lightning();
        core = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent();
        other = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
    }

    /** The shared buffer and the real depth mask; {@code glow} sets the mask itself, the other types are drawn under the one in force. */
    private static final class Screen {
        final HeldBatch held = new HeldBatch();
        final boolean holding;
        final List<String> quads = new ArrayList<>();
        final List<String> pending = new ArrayList<>();
        RenderType shared;
        boolean mask = true, fixedStarted;
        int draws;

        Screen(boolean holding) {
            this.holding = holding;
        }

        void mask(boolean on) {
            if (!(holding && (on && mask || held.hold(shared, !fixedStarted)))) flush();
            mask = on;
        }

        void quad(RenderType type, String name) {
            if (shared != type) flush();
            shared = type;
            held.given(type, type == glow);
            pending.add(name);
        }

        void flush() {
            if (shared == null) return;
            draws++;
            boolean carries = shared == glow;
            if (carries) held.drawing(mask);
            for (String quad : pending) quads.add(quad + (carries || !mask ? "" : " writes depth"));
            if (carries) mask = held.maskAfter();
            pending.clear();
            shared = null;
        }

        void end() {
            if (held.held()) flush();
        }
    }

    private static Screen beam(boolean holding, int segments, int layers, boolean withCore) {
        Screen s = new Screen(holding);
        for (int segment = 0; segment < segments; segment++) {
            for (int layer = 1; layer < layers; layer++) {
                s.mask(false);
                s.quad(glow, segment + "." + layer);
            }
            s.mask(true);
            if (withCore) s.quad(core, segment + ".core");
        }
        s.end();
        return s;
    }

    @Test
    void theGlowLayersOfABeamAreOneDraw() {
        Screen before = beam(false, 16, 11, false), now = beam(true, 16, 11, false);
        assertEquals(160, before.draws);
        assertEquals(1, now.draws);
        assertEquals(before.quads, now.quads, "same quads, same order, same mask");
        assertTrue(now.mask);
    }

    @Test
    void aCoreOverTheGlowKeepsItsPlace() {
        Screen before = beam(false, 16, 11, true), now = beam(true, 16, 11, true);
        before.flush();
        now.flush();
        assertEquals(176, before.draws);
        assertEquals(32, now.draws); // glow and core of each segment
        assertEquals(before.quads, now.quads);
    }

    @Test
    void whatIsDrawnUnderTheMaskInForceGetsTheSameOne() {
        for (boolean holding : new boolean[] {false, true}) {
            Screen s = new Screen(holding);
            s.mask(false);
            s.quad(glow, "glow");
            s.mask(true);
            s.mask(false);
            s.quad(other, "no depth"); // draws the held glow, whose type would leave the mask on
            s.mask(true);
            s.quad(other, "depth");
            s.flush();
            assertEquals(List.of("glow", "no depth", "depth writes depth"), s.quads, "holding " + holding);
            assertTrue(s.mask);
        }
    }

    @Test
    void onlyTheLastTypeThatCarriesItsMasksWaits() {
        HeldBatch held = new HeldBatch();
        assertFalse(held.hold(null, false));
        held.given(core, false);
        assertFalse(held.hold(core, true));
        held.given(glow, true);
        assertFalse(held.hold(glow, false), "an item waits in a buffer of its own");
        assertFalse(held.hold(other, true), "another type was begun by modern code");
        assertTrue(held.hold(glow, true));
        assertTrue(held.held());
        held.given(glow, true);
        assertFalse(held.held(), "drawn to again: nothing waits past a change");
        held.drawing(false);
        assertTrue(held.maskAfter(), "a batch that did not wait leaves the mask on, as before");
    }

    @Test
    void sortedTypesAreOneBatchOnlyWhenTheOrderDoesNotMatter() {
        assertTrue(HeldBatch.mergeable(false, true, 770, 771, true));
        assertFalse(HeldBatch.mergeable(true, false, 770, 771, true)); // alpha blending
        assertTrue(HeldBatch.mergeable(true, false, 770, 1, true));
        assertFalse(HeldBatch.mergeable(true, true, 770, 1, true)); // depth writes: the first quad hides the next
        assertTrue(HeldBatch.mergeable(true, false, 770, 32772, true));
        assertFalse(HeldBatch.mergeable(true, false, 770, 32772, false)); // glBlendColor set
        assertFalse(HeldBatch.mergeable(true, false, 774, 1, true)); // times the target
    }
}
