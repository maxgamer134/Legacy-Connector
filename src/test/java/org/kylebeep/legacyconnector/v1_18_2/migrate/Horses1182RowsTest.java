package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * 1.18.2's horse stat rolls ({@code generateRandomJumpStrength()} and the others, called by mod entities that extend a horse) each name a static
 * {@link Horses1182} helper taking the horse first and answering the row's type (the loader calls it without seeing it).
 */
class Horses1182RowsTest {
    @Test
    void everyHorseStatRowHasItsHelper() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.18.2/mc-calls.tsv"))) {
            String[] f = l.strip().split("\t", -1);
            if (f.length < 6 || !f[3].endsWith("/Horses1182")) continue;
            // "-": the helper takes the owner itself; else the row names the descriptor, for a helper that takes a super class of the owner
            String wanted = f[5].equals("-") ? "(L" + f[0] + ";" + f[2].substring(1) : f[5];
            Method m = Arrays.stream(Horses1182.class.getMethods())
                    .filter(x -> x.getName().equals(f[4]) && Type.getMethodDescriptor(x).equals(wanted))
                    .findFirst().orElseThrow(() -> new AssertionError("no helper " + f[4] + wanted));
            assertTrue(Modifier.isStatic(m.getModifiers()), f[4]);
            Class<?> owner = Class.forName(f[0].replace('/', '.'), false, Horses1182.class.getClassLoader());
            assertTrue(m.getParameterTypes()[0].isAssignableFrom(owner), l);
            assertEquals(f[2].substring(1), Type.getMethodDescriptor(m).substring(1 + Type.getDescriptor(m.getParameterTypes()[0]).length()), l);
            checked++;
        }
        assertEquals(9, checked); // three rolls, and randomizeAttributes() for the base class and five horses
    }

    /** 1.19-1.20.1's forms (a RandomSource argument), rows of forward/1.20.1: each names its helper by the full descriptor. */
    @Test
    void theRandomSourceFormsHaveTheirHelpers() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mc-calls.tsv"))) {
            String[] f = l.strip().split("\t", -1);
            if (f.length < 6 || !f[3].endsWith("/Horses1182")) continue;
            assertEquals("(L" + f[0] + ";" + f[2].substring(1), f[5], l);
            Method m = Arrays.stream(Horses1182.class.getMethods())
                    .filter(x -> x.getName().equals(f[4]) && Type.getMethodDescriptor(x).equals(f[5]))
                    .findFirst().orElseThrow(() -> new AssertionError("no helper " + f[4] + f[5]));
            assertTrue(Modifier.isStatic(m.getModifiers()), f[4]);
            checked++;
        }
        assertEquals(3, checked);
    }

    /** A mod's horse with its own rolls, as 1.19.2 and 1.18.2 wrote them. */
    abstract static class Striped extends AbstractHorse {
        Striped() {
            super(null, null);
        }

        protected double generateRandomJumpStrength(RandomSource random) {
            return 0.5;
        }

        protected float generateRandomMaxHealth() {
            return 40;
        }
    }

    /** A foal inherits through the rolls of the mod's own class; one the class does not declare is the game's old roll. */
    @Test
    void aFoalInheritsThroughTheModsOwnRolls() {
        assertEquals(2, Horses1182.ownRollMethod(Striped.class, "generateRandomJumpStrength", double.class).type().parameterCount());
        assertEquals(1, Horses1182.ownRollMethod(Striped.class, "generateRandomMaxHealth", float.class).type().parameterCount());
        assertNull(Horses1182.ownRollMethod(Striped.class, "generateRandomSpeed", double.class));
        assertEquals(25.0, Horses1182.mean(20, 15, 40));
    }
}
