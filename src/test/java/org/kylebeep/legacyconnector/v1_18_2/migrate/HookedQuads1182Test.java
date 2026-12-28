package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A chunk builder that asks models itself gets what old mods' hooks of the block renderer answer, once per block and only when there is a hook. */
class HookedQuads1182Test {
    private static final BakedQuad WHOLE = new BakedQuad(new int[32], -1, Direction.UP, null, true);
    private static final BakedQuad CUT = new BakedQuad(new int[32], -1, Direction.UP, null, true);
    private static final List<BakedQuad> OWN = List.of(WHOLE);

    private int runs;
    private final List<BakedQuad> drawn = new ArrayList<>();

    @BeforeEach
    @AfterEach
    void forget() {
        HookedQuads1182.forget();
        Render1182.setLayer(null);
    }

    /** The block renderer's method with a mod's hook that cuts the upper face, as the translated mixin runs it. */
    private void hookedMethod(boolean smooth) {
        runs++;
        for (int i = 0; i < 7; i++) {
            Direction side = i == 6 ? null : Direction.values()[i];
            Render1182.layered(null, null);
            drawn.addAll(Render1182.unlayer(side == Direction.UP ? List.of(CUT) : OWN, null, null, side, null, null, null));
        }
    }

    private List<BakedQuad> ask(Direction side, boolean smooth, HookedQuads1182.Renderer renderer) {
        return HookedQuads1182.quads(side, () -> smooth, renderer);
    }

    @Test
    void theHooksAnswerIsUsedOncePerBlockAndNothingIsDrawn() {
        HookedQuads1182.begin();
        assertSame(CUT, ask(Direction.UP, true, this::hookedMethod).get(0));
        assertSame(WHOLE, ask(Direction.NORTH, true, this::hookedMethod).get(0));
        assertSame(WHOLE, ask(null, true, this::hookedMethod).get(0));
        assertEquals(2, runs, "the first block: the other method once, to know of its hooks");
        HookedQuads1182.begin(); // the same block built again is asked again: what is set into it may have gone
        assertEquals(OWN, ask(Direction.UP, true, smooth -> {
            runs++;
            for (Direction side : Direction.values()) {
                Render1182.layered(null, null);
                Render1182.unlayer(OWN, null, null, side, null, null, null);
            }
        }));
        assertEquals(3, runs);
        assertEquals(List.of(), drawn);
    }

    @Test
    void withoutAHookNobodyIsAskedAgain() {
        for (int block = 0; block < 3; block++) {
            for (boolean smooth : new boolean[] {true, false}) {
                HookedQuads1182.begin();
                assertNull(ask(Direction.UP, smooth, s -> runs++));
            }
        }
        assertEquals(2, runs, "each method once");
    }

    @Test
    void aHookOfOneMethodOnlyIsFound() {
        HookedQuads1182.begin();
        HookedQuads1182.Renderer smoothOnly = smooth -> {
            if (smooth) hookedMethod(true);
        };
        assertNull(ask(Direction.UP, false, smoothOnly));
        HookedQuads1182.begin();
        assertSame(CUT, ask(Direction.UP, true, smoothOnly).get(0));
        HookedQuads1182.begin();
        assertNull(ask(Direction.UP, false, smoothOnly), "nothing left of the block before");
    }

    @Test
    void theGamesOwnDrawingIsUntouched() {
        hookedMethod(true);
        assertEquals(7, drawn.size());
        HookedQuads1182.begin();
        assertThrows(IllegalStateException.class, () -> ask(Direction.UP, true, s -> {
            throw new IllegalStateException();
        }));
        drawn.clear();
        hookedMethod(true);
        assertEquals(7, drawn.size(), "a failed question does not swallow later drawing");
        assertNull(Render1182.currentLayer());
    }
}
