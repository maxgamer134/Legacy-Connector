package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * A coremod patch that anchors on 1.20.1's {@code EntityModel.renderToBuffer} (four colour floats) finds 1.21.1's (one packed int); the guard fits an
 * alpha hook to it. A target's own methodDesc is not rewritten.
 */
class JsCoremodPackedColour1201Test {
    @Test
    void theAnchorDescriptorBecomesThePackedOne() {
        String script = "ASM.findFirstMethodCall(m, ASM.MethodType.VIRTUAL, 'net/minecraft/client/model/EntityModel', 'renderToBuffer', '"
                + JsCoremods1201.RENDER_FLOATS + "')";
        String out = JsCoremods1201.packedColour(script);
        assertTrue(out.contains("'" + JsCoremods1201.RENDER_PACKED + "'"), out);
        assertTrue(!out.contains(JsCoremods1201.RENDER_FLOATS), out);
    }

    @Test
    void aTargetMethodDescIsLeft() {
        String script = "'target': {'type': 'METHOD', 'methodDesc': '" + JsCoremods1201.RENDER_FLOATS + "'}";
        assertEquals(script, JsCoremods1201.packedColour(script));
    }

    @Test
    void theGuardFitsAnAlphaHookAndUndoesOtherCode() {
        String g = JsCoremods1201.GUARD;
        assertTrue(g.contains("lcPackedAlpha(copy, before, false)"));
        assertTrue(g.contains("lcPackedAlpha(out ? out : method, realBefore, true)"));
        assertTrue(g.contains("org/kylepitcock/legacyconnector/v1_20_1/migrate/PackedColor1201"));
        assertTrue(g.contains(JsCoremods1201.RENDER_PACKED));
    }
}
