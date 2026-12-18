package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Modifier;
import net.minecraft.client.renderer.RenderStateShard;
import org.junit.jupiter.api.Test;

/** Forge's access transformer made a render state's setup and clear actions writable; mods' own shards assign them (ATM8 client run 30). */
class RenderStateShardFieldsTest {
    @Test
    void setupAndClearStateAreNotFinal() throws Exception {
        assertFalse(Modifier.isFinal(RenderStateShard.class.getDeclaredField("setupState").getModifiers()));
        assertFalse(Modifier.isFinal(RenderStateShard.class.getDeclaredField("clearState").getModifiers()));
    }
}
