package org.kylebeep.legacyconnector.v1_17_1.world;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import org.junit.jupiter.api.Test;

/** Looking {@link OreTargets1171} up must not read blocks; they are read when a mod first asks for a list. */
class OreTargetsBuiltLate1171Test {
    private static final String NAME = "org.kylebeep.legacyconnector.v1_17_1.world.OreTargets1171";

    /** Defines OreTargets1171 and its nested classes anew, and has no {@code Blocks} to give them: as before the blocks are there. */
    private static final class NoBlocksYet extends ClassLoader {
        NoBlocksYet() {
            super(OreTargetsBuiltLate1171Test.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.equals("net.minecraft.world.level.block.Blocks")) throw new ClassNotFoundException(name);
            if (!name.equals(NAME) && !name.startsWith(NAME + "$")) return super.loadClass(name, resolve);
            Class<?> known = findLoadedClass(name);
            if (known != null) return known;
            try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (in == null) throw new ClassNotFoundException(name);
                byte[] bytes = in.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }

    @Test
    void lookingTheClassUpReadsNoBlocks() throws Exception {
        Class<?> targets = Class.forName(NAME, true, new NoBlocksYet());
        // the guard holds: asking for a list does need the blocks
        var list = targets.getMethod("list", String.class);
        var failed = assertThrows(InvocationTargetException.class, () -> list.invoke(null, "ORE_IRON_TARGET_LIST"));
        assertInstanceOf(NoClassDefFoundError.class, failed.getCause());
    }
}
