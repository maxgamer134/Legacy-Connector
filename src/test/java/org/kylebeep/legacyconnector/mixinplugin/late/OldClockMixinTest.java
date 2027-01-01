package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Both sides count the tick after the game has moved the day, or not. */
class OldClockMixinTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    Path dir;

    private void counts(String mixin, String target) throws Exception {
        var node = PutBackHooks1165MixinTest.applied(dir, mixin, target);
        var tick = node.methods.stream().filter(m -> m.name.equals("tickTime") && m.desc.equals("()V")).findFirst().orElseThrow();
        int day = -1, count = -1, at = 0, counts = 0;
        for (AbstractInsnNode n : tick.instructions) {
            at++;
            if (!(n instanceof MethodInsnNode call)) continue;
            if (call.name.equals("setDayTime")) day = at;
            if (call.name.endsWith("legacyconnector$oldClock")) {
                count = at;
                counts++;
            }
        }
        assertEquals(1, counts);
        assertTrue(day > 0 && count > day);
    }

    @Test
    void theServer() throws Exception {
        counts("ServerLevelOldClockMixin", "net.minecraft.server.level.ServerLevel");
    }

    @Test
    void theClient() throws Exception {
        counts("ClientLevelOldClockMixin", "net.minecraft.client.multiplayer.ClientLevel");
    }
}
