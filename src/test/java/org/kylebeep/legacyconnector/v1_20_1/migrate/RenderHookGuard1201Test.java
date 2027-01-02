package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Only a class of the handler's own mod that cannot be initialized leaves a render hook out; every other error is thrown on. */
class RenderHookGuard1201Test {
    private static Throwable refused(String className) {
        NoClassDefFoundError e = new NoClassDefFoundError("Could not initialize class " + className);
        e.setStackTrace(new StackTraceElement[] {new StackTraceElement("net.minecraft.client.renderer.LightTexture", "handler$abc000$limit", null, 1),
                new StackTraceElement("net.neoforged.bus.EventBus", "post", null, 1)});
        return e;
    }

    @Test
    void ownDeadClassLeavesTheHookOut() throws Throwable {
        RenderHookGuard1201.failed(refused("own.Blocks"), "m.A.limit()V", "lib,own", c -> "own");
        assertTrue(RenderHookGuard1201.any);
        assertTrue(RenderHookGuard1201.dead("m.A.limit()V"));
    }

    @Test
    void anotherModsClassAndOtherErrorsAreThrownOn() {
        Throwable other = refused("other.Blocks");
        assertSame(other, assertThrows(Throwable.class, () -> RenderHookGuard1201.failed(other, "m.B.limit()V", "own", c -> "other")));
        Throwable missing = new NoSuchMethodError("gone");
        assertSame(missing, assertThrows(Throwable.class, () -> RenderHookGuard1201.failed(missing, "m.B.limit()V", "own", c -> "own")));
        assertFalse(RenderHookGuard1201.dead("m.B.limit()V"));
    }
}
