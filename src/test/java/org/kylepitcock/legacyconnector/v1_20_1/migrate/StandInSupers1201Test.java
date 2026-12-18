package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.transform.Mc1201Hierarchy;
import org.objectweb.asm.ClassReader;

/**
 * The translator types the frames of mod methods from its own picture of the class hierarchy; the layer's stand-in classes (the targets of the 1.20.1
 * class renames) are in it only through {@code Mc1201Hierarchy}'s stand-in table. A stand-in missing there made the merge of two of them Object (a tree
 * grower and a mega tree grower: VerifyError). Every rename target whose super class is not Object or Enum must have its entry, and every entry must
 * name a real ancestor (a wrong one would type a frame the JVM rejects).
 */
class StandInSupers1201Test {
    private static final String MIG = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";

    private static List<String> targets() throws IOException {
        TreeSet<String> out = new TreeSet<>();
        for (String table : List.of("mc-classes.tsv", "lib-classes.tsv")) {
            try (InputStream in = StandInSupers1201Test.class.getResourceAsStream("/legacyconnector/forward/1.20.1/" + table)) {
                assertTrue(in != null, table + " is on the test class path");
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    String[] p = line.split("\t");
                    if (p.length >= 2 && p[1].startsWith(MIG)) out.add(p[1]);
                }
            }
        }
        return new ArrayList<>(out);
    }

    private static String superOf(String name) throws IOException {
        try (InputStream in = StandInSupers1201Test.class.getResourceAsStream("/" + name + ".class")) {
            if (in == null) return null;
            ClassReader cr = new ClassReader(in);
            return (cr.getAccess() & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 ? null : cr.getSuperName();
        }
    }

    @Test
    void everyStandInWithASuperClassIsInTheTable() throws IOException {
        List<String> missing = new ArrayList<>();
        List<String> all = targets();
        assertFalse(all.isEmpty());
        for (String name : all) {
            String sup = superOf(name);
            if (sup == null || sup.equals("java/lang/Object") || sup.equals("java/lang/Enum") || sup.equals("java/lang/Record")) continue;
            if (Mc1201Hierarchy.standInSuper(name) == null) missing.add(name.substring(MIG.length()) + " extends " + sup);
        }
        assertTrue(missing.isEmpty(), "add to Mc1201Hierarchy.STAND_IN_SUPERS: " + missing);
    }

    @Test
    void everyTableEntryIsARealAncestor() throws Exception {
        List<String> wrong = new ArrayList<>();
        ClassLoader cl = StandInSupers1201Test.class.getClassLoader();
        for (String name : targets()) {
            String claimed = Mc1201Hierarchy.standInSuper(name);
            if (claimed == null) continue;
            Class<?> self = Class.forName(name.replace('/', '.'), false, cl);
            Class<?> up = Class.forName(claimed.replace('/', '.'), false, cl);
            if (self == up || !up.isAssignableFrom(self)) wrong.add(name.substring(MIG.length()) + " is not a " + claimed);
        }
        assertTrue(wrong.isEmpty(), String.valueOf(wrong));
    }
}
