package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyGlState;

/**
 * The depth test around what a 1.13.2 or 1.14.4 mod draws itself through GL. Up to 1.14 it was on while entities, block entities, items and the end of the
 * world were drawn, and mods relied on it. Since 1.15 each render type switches it on for its own draw and off afterwards, so such a drawing found it
 * off: a block entity behind a wall was seen through it.
 */
public final class WorldGl1144 {
    private WorldGl1144() {}

    /** Runs {@code draw} with the depth test as 1.14 had it, and puts back what was set before. */
    public static void run(Runnable draw) {
        LegacyGlState state = new LegacyGlState();
        state.save(LegacyGlState.DEPTH_TEST);
        state.save(LegacyGlState.DEPTH_FUNC);
        state.save(LegacyGlState.DEPTH_MASK);
        state.save(LegacyGlState.CULL);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(515); // GL_LEQUAL
        try {
            draw.run();
        } finally {
            state.restore();
        }
    }

    /** Runs a drawing of the game's in the middle of a mod's: its render types leave the depth test off and culling on, the mod goes on with what it had. */
    static void kept(Runnable draw) {
        LegacyGlState state = now();
        try {
            draw.run();
        } finally {
            state.restore();
        }
    }

    /** What {@link #kept} keeps, for a caller to {@code restore()} itself. */
    static LegacyGlState now() {
        LegacyGlState state = new LegacyGlState();
        state.save(LegacyGlState.DEPTH_TEST);
        state.save(LegacyGlState.DEPTH_FUNC);
        state.save(LegacyGlState.CULL);
        return state;
    }
}
