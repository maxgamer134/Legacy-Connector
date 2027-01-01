package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What a mod took out of its framebuffer (-1 in the field) is not deleted with it, as in 1.7.10 and 1.12.2. */
class OwnedTargetTest {
    /** Framebuffer 7 with texture 8 and depth texture 9; no GL object is made. */
    private static OwnedTarget target(boolean useDepth) {
        OwnedTarget target = new OwnedTarget(useDepth) {
            {
                colorTextureId = 8;
                depthBufferId = useDepth ? 9 : -1;
            }
        };
        target.frameBufferId = 7;
        return target;
    }

    private static String held(OwnedTarget target) {
        return target.frameBufferId + " " + target.getColorTextureId() + " " + target.getDepthTextureId();
    }

    @Test
    void everythingIsDeletedWhileTheFieldsNameIt() {
        OwnedTarget target = target(true);
        assertFalse(OwnedTarget.letGo(target, 7, 8, 9));
        assertEquals("7 8 9", held(target));
    }

    @Test
    void theTextureAModKeepsIsNotDeleted() {
        OwnedTarget target = target(true);
        assertTrue(OwnedTarget.letGo(target, 7, -1, 9));
        assertEquals("7 -1 9", held(target));
    }

    @Test
    void theOtherTwoFollowTheSameRule() {
        OwnedTarget target = target(true);
        assertTrue(OwnedTarget.letGo(target, -1, 8, -1));
        assertEquals("-1 8 -1", held(target));
    }

    @Test
    void aFramebufferWithoutDepthHasNothingTakenOut() {
        OwnedTarget target = target(false);
        assertFalse(OwnedTarget.letGo(target, 7, 8, -1));
        assertEquals("7 8 -1", held(target));
    }

    @Test
    void theGamesOwnTargetsStayWhole() {
        assertFalse(OwnedTarget.letGo(null, -1, -1, -1));
    }
}
