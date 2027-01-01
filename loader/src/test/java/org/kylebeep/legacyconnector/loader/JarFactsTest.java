package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.Collection;
import org.junit.jupiter.api.Test;

/** What the set decides about a jar is part of what its kept translation is compared by, for every field there is. */
class JarFactsTest {
    private static LegacyJar jar() {
        LegacyJar jar = new LegacyJar(Path.of("mod.jar"));
        jar.version = LegacyVersion.V1_7_10;
        LegacyModDecl decl = new LegacyModDecl();
        decl.legacyId = "Mod";
        jar.mods.add(decl);
        return jar;
    }

    @SuppressWarnings("unchecked")
    private static void change(Object of, Field f) throws Exception {
        f.setAccessible(true);
        Object now = f.get(of);
        if (now instanceof Collection<?> all) {
            Object more = f.getName().equals("mods") ? new LegacyModDecl() : f.getGenericType().getTypeName().contains("String[]") ? new String[] {"a", "b"} : "more";
            ((Collection<Object>) all).add(more);
        } else if (f.getType() == String.class) f.set(of, "changed");
        else if (f.getType() == boolean.class) f.setBoolean(of, !f.getBoolean(of));
        else if (f.getType() == int.class) f.setInt(of, f.getInt(of) + 1);
        else if (f.getType() == char.class) f.setChar(of, 's');
        else if (f.getType() == LegacyVersion.class) f.set(of, LegacyVersion.V1_12_2);
        else if (f.getType() == LegacyModDecl.class) f.set(of, new LegacyModDecl());
        else fail("the test does not know how to change " + f);
    }

    @Test
    void everyFieldCounts() throws Exception {
        String before = JarFacts.of(jar());
        assertEquals(before, JarFacts.of(jar()), "the same facts give the same text");
        for (Field f : LegacyJar.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic() || JarFacts.LEFT_OUT.contains(f.getName())) continue;
            LegacyJar jar = jar();
            change(jar, f);
            assertNotEquals(before, JarFacts.of(jar), f.getName());
        }
        for (Field f : LegacyModDecl.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) continue;
            LegacyJar jar = jar();
            change(jar.mods.get(0), f);
            assertNotEquals(before, JarFacts.of(jar), "mod: " + f.getName());
        }
    }

    @Test
    void whereTheJarLiesDoesNot() {
        LegacyJar moved = jar();
        moved.path = Path.of("elsewhere", "mod.jar");
        moved.notes.add("a line of the report");
        assertEquals(JarFacts.of(jar()), JarFacts.of(moved));
    }

    @Test
    void twoModsBesideEachOtherEnd() {
        LegacyJar jar = jar();
        LegacyModDecl other = new LegacyModDecl();
        other.beside = jar.mods.get(0);
        jar.mods.get(0).beside = other;
        assertTrue(JarFacts.of(jar).contains("beside"));
    }
}
