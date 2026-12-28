package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.concurrent.atomic.AtomicInteger;
import mezz.jei.api.IModPlugin;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** A translated mod's recipe viewer plugin is built on the viewer's first call, once, and gets every call. */
class LazyJeiPlugin1201Test {
    static final AtomicInteger BUILT = new AtomicInteger();
    static final AtomicInteger REFRESHED = new AtomicInteger();

    /** Reads its mod's state in its constructor, as such plugins do. */
    public static final class ModPlugin implements IModPlugin {
        final int seenAtConstruction = STATE.get();

        public ModPlugin() {
            BUILT.incrementAndGet();
        }

        @Override
        public Identifier getPluginUid() {
            return Identifier.fromNamespaceAndPath("lctest", "plugin_" + seenAtConstruction);
        }

        public void onRuntimeRefreshed() {
            REFRESHED.incrementAndGet();
        }
    }

    static final AtomicInteger STATE = new AtomicInteger();

    /** What the loader generates for {@link ModPlugin}. */
    static final class Generated extends LazyJeiPlugin {
        Generated() {
            super(ModPlugin.class.getName());
        }
    }

    @Test
    void thePluginIsBuiltOnTheFirstCallAfterItsModSetItsStateUp() {
        BUILT.set(0);
        STATE.set(0);
        Generated viewerBuiltThis = new Generated(); // while mods are constructed
        assertEquals(0, BUILT.get(), "not built while mods are still being constructed");
        STATE.set(7); // the mod's constructor finishes
        assertEquals("plugin_7", viewerBuiltThis.getPluginUid().getPath(), "built on the first call, seeing the mod's state");
        assertEquals(1, BUILT.get());
        IModPlugin target = viewerBuiltThis.target();
        viewerBuiltThis.getPluginUid();
        assertSame(target, viewerBuiltThis.target(), "built once");
        assertEquals(1, BUILT.get());
        REFRESHED.set(0);
        viewerBuiltThis.onRuntimeRefreshed();
        assertEquals(1, REFRESHED.get(), "a call newer viewers make is handed on too");
    }
}
