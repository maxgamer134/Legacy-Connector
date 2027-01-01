package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * Every helper of the migrate package that the stage 3 (client) rows of {@code forward/1.19.2} name exists, static, with the descriptor the loader will
 * call (helper columns of mc-calls.tsv, {@code Class.method@...} tokens of {@code =args} rows and of mc-bridges.tsv, {@code none} rows of mc-fields.tsv).
 * The loader writes those calls without seeing the runtime classes, so a wrong descriptor only shows as a NoSuchMethodError in a game.
 */
class Client1192HelpersTest {
    private static final Path TABLES = Path.of("loader/src/main/resources/legacyconnector/forward/1.19.2");
    private static final String MIG = "org/kylebeep/legacyconnector/v1_19_2/migrate/";

    /** Rows of the stage 3 section of a table. */
    private static List<String[]> stage3(String file) throws Exception {
        List<String[]> out = new ArrayList<>();
        boolean in = false;
        for (String l : Files.readAllLines(TABLES.resolve(file))) {
            if (l.startsWith("# stage 3:")) in = true;
            else if (l.startsWith("# stage 4:")) in = false;
            else if (in && !l.isBlank() && !l.startsWith("#")) out.add(l.split("\t", -1));
        }
        return out;
    }

    @Test
    void callRowHelpersExist() throws Exception {
        int checked = 0;
        for (String[] f : stage3("mc-calls.tsv")) {
            String rowDesc = f[2].replace("@special", "").replace("@default", "").replace("@virtual", "");
            if (f[3].startsWith("=args")) {
                Type[] old = Type.getArgumentTypes(rowDesc);
                Type[] now = Type.getArgumentTypes(f[5]);
                String[] tokens = f[4].split(",");
                assertEquals(now.length, tokens.length, "token count of " + f[0] + "." + f[1] + f[2]);
                for (int j = 0; j < tokens.length; j++) {
                    int at = tokens[j].indexOf('@');
                    if (at < 0) continue;
                    StringBuilder d = new StringBuilder("(");
                    // "Class.method@" with nothing after the @: a helper without arguments (as Mc1201Migration reads =args)
                    String from = tokens[j].substring(at + 1);
                    for (String a : from.isEmpty() ? new String[0] : from.split("\\+")) d.append(old[Integer.parseInt(a)].getDescriptor());
                    d.append(')').append(now[j].getDescriptor());
                    check(tokens[j].substring(0, at), d.toString(), f);
                    checked++;
                }
            } else if (!f[3].startsWith("=")) {
                assertTrue(f[3].startsWith(MIG), "stage 3 helpers live in the v1_19_2 migrate package: " + String.join(" ", f));
                assertTrue(f.length > 5 && !f[5].isEmpty(), "stage 3 rows give the helper descriptor: " + String.join(" ", f));
                check(f[3] + "." + f[4], f[5], f);
                checked++;
            }
        }
        assertTrue(checked > 400, "helpers checked: " + checked);
    }

    @Test
    void bridgeTokenHelpersExist() throws Exception {
        int checked = 0;
        for (String[] f : stage3("mc-bridges.tsv")) {
            if (f[5].equals("-")) continue;
            Type[] old = Type.getArgumentTypes(f[2]);
            Type[] now = Type.getArgumentTypes(f[4]);
            String[] tokens = f[5].split(",");
            assertEquals(old.length, tokens.length, "one token per old parameter: " + f[0] + "." + f[1]);
            for (int p = 0; p < tokens.length; p++) {
                int at = tokens[p].indexOf('@');
                if (at < 0) continue;
                String arg = tokens[p].substring(at + 1);
                String param = arg.equals("this") ? "Ljava/lang/Object;" : now[Integer.parseInt(arg)].getDescriptor();
                check(tokens[p].substring(0, at), "(" + param + ")" + old[p].getDescriptor(), f);
                checked++;
            }
        }
        assertTrue(checked >= 10, "helpers checked: " + checked);
    }

    @Test
    void fieldRowHelpersExist() throws Exception {
        int checked = 0;
        for (String[] f : stage3("mc-fields.tsv")) {
            if (!f[4].equals("none")) continue;
            check(f[5], "()" + f[2], f);
            checked++;
        }
        assertTrue(checked > 40, "helpers checked: " + checked);
    }

    /** Every {@code none} row of the whole field table (any stage): its helper exists with the field's type as return type. */
    @Test
    void everyFieldRowHelperOfTheTableExists() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(TABLES.resolve("mc-fields.tsv"))) {
            if (l.isBlank() || l.startsWith("#")) continue;
            String[] f = l.split("\t", -1);
            if (f.length < 6 || !f[4].equals("none")) continue;
            // a helper without a package is a stage D helper (Mc1201Tables.HELPER_PACKAGE)
            String helper = f[5].contains("/") ? f[5] : "org/kylebeep/legacyconnector/v1_20_1/migrate/" + f[5];
            check(helper, "()" + f[2], f, false);
            checked++;
        }
        assertTrue(checked > 40, "helpers checked: " + checked);
    }

    private static void check(String helper, String desc, String[] row) throws Exception {
        check(helper, desc, row, true);
    }

    private static void check(String helper, String desc, String[] row, boolean stageCPackage) throws Exception {
        int dot = helper.lastIndexOf('.');
        assertTrue(!stageCPackage || helper.startsWith(MIG), "full helper class name: " + helper);
        assertTrue(helper.startsWith("org/kylebeep/legacyconnector/"), "full helper class name: " + helper);
        // loaded, not initialized: a helper class whose static fields need the game bootstrapped (the creative tab stand-in) would fail the
        // registries of every later test in this JVM
        Class<?> owner = Class.forName(helper.substring(0, dot).replace('/', '.'), false, Client1192HelpersTest.class.getClassLoader());
        String name = helper.substring(dot + 1);
        for (var m : owner.getDeclaredMethods()) {
            if (m.getName().equals(name) && Type.getMethodDescriptor(m).equals(desc)) {
                assertTrue(Modifier.isStatic(m.getModifiers()) && Modifier.isPublic(m.getModifiers()), name + desc + " is public static");
                return;
            }
        }
        throw new AssertionError("missing helper " + helper + desc + " (row " + String.join(" ", row) + ")");
    }

    @Test
    void nativeImageColourHelpersReadAbgr() {
        int abgr = Render1192.combine(0x11, 0x22, 0x33, 0x44);
        assertEquals(0x11223344, abgr);
        assertEquals(0x11, Render1192.getA(abgr));
        assertEquals(0x22, Render1192.getB(abgr));
        assertEquals(0x33, Render1192.getG(abgr));
        assertEquals(0x44, Render1192.getR(abgr));
    }

    @Test
    void noTooltipIsAConstantThatDoesNothing() {
        assertNotNull(Gui1192Widgets.noTooltip());
        Gui1192Widgets.noTooltip().onTooltip(null, null, 0, 0);
    }
}
