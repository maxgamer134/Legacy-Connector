package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.client.texture.TextureManager;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** The textures a server set end with the connection: the next server knows nothing of it. */
class TexturesOfALeftServerB173Test {
    @Test
    @SuppressWarnings("unchecked")
    void theTexturesOfTheServerEndToo() throws Exception {
        var field = TextureManager.class.getDeclaredField("OVERRIDES");
        field.setAccessible(true);
        var own = (Map<String, String>) field.get(null);
        own.put("/terrain/sun.png", "/mymod/sun.png");
        try {
            TextureManager.mcc$remoteOverride("/terrain/moon.png", "/server/moon.png");
            TextureManager.mcc$remoteOverride("/terrain/moon.png", "/server/moon2.png");
            TextureManager.mcc$remoteOverride("/terrain/sun.png", "/server/sun.png");
            TextureManager.mcc$remoteOverride("/terrain/sun.png", "");
            WorldStateReset.clientLoggedOut();
            assertNull(TextureManager.override("/terrain/moon.png"));
            assertEquals("/mymod/sun.png", TextureManager.override("/terrain/sun.png"), "what this game's own mod had set");
        } finally {
            own.clear();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void whatIsRememberedStaysBounded() throws Exception {
        for (int i = 0; i < 5000; i++) {
            TextureManager.mcc$remoteOverride("t" + i, "p");
            TextureManager.mcc$remoteOverride("t" + i, "");
        }
        var field = TextureManager.class.getDeclaredField("BEFORE_REMOTE");
        field.setAccessible(true);
        assertTrue(((Map<String, ?>) field.get(null)).isEmpty());
    }
}
