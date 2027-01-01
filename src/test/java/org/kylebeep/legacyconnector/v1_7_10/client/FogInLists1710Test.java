package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.junit.jupiter.api.Test;

/** {@code GL_FOG_COORDINATE_SOURCE} set inside a list that is only compiled belongs to the list: it counts once the list is called. */
class FogInLists1710Test {
    private static final int SOURCE = 0x8450, COORD = 0x8451;

    @Test
    void theSourceIsSetByTheCallOfTheList() {
        Map<String, Runnable> ways = new TreeMap<>(Map.of("glFogi", () -> GL11.glFogi(SOURCE, COORD), "glFogf", () -> GL11.glFogf(SOURCE, COORD)));
        ways.forEach((name, set) -> {
            RenderContext.mcc$fogSource(0);
            int list = DisplayLists.generate(1);
            DisplayLists.begin(list, DisplayLists.GL_COMPILE);
            set.run();
            DisplayLists.end();
            assertEquals(false, RenderContext.state().fogCoord, name + " while the list was compiled");
            DisplayLists.setBake(false); // baking needs a graphics context
            try {
                DisplayLists.call(list);
                assertEquals(true, RenderContext.state().fogCoord, name + " when the list is called");
            } finally {
                DisplayLists.setBake(true);
                RenderContext.mcc$fogSource(0);
                RenderContext.state().bakeOwn = false;
            }
        });
    }
}
