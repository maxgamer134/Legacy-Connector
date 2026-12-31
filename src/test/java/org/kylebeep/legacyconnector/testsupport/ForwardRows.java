package org.kylebeep.legacyconnector.testsupport;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

/** Runs the helper a table row names, so a test proves the row and the helper together: what a translated mod's call or field read arrives at. */
public final class ForwardRows {
    private ForwardRows() {}

    /** The value a mod reads from {@code owner.name} (a {@code none} row of mc-fields.tsv). */
    public static Object field(String version, String owner, String name) throws Exception {
        String[] row = row(version, "mc-fields.tsv", owner, name, null);
        int dot = row[5].lastIndexOf('.');
        return invoke(row[5].substring(0, dot), row[5].substring(dot + 1));
    }

    /** What a mod's call of {@code owner.name desc} answers (a row of mc-calls.tsv; the receiver of an instance call first). */
    public static Object call(String version, String owner, String name, String desc, Object... args) throws Exception {
        String[] row = row(version, "mc-calls.tsv", owner, name, desc);
        return invoke(row[3], row[4], args);
    }

    private static String[] row(String version, String table, String owner, String name, String desc) throws Exception {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                ForwardRows.class.getResourceAsStream("/legacyconnector/forward/" + version + "/" + table), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] f = line.split("\t");
                if (f.length > 4 && f[0].equals(owner) && f[1].equals(name) && (desc == null || f[2].equals(desc))) return f;
            }
        }
        throw new AssertionError(version + "/" + table + " has no row for " + owner + "." + name + (desc == null ? "" : desc));
    }

    private static Object invoke(String helper, String method, Object... args) throws Exception {
        String type = helper.indexOf('/') < 0 ? "org.kylebeep.legacyconnector.v1_20_1.migrate." + helper : helper.replace('/', '.');
        next:
        for (Method m : Class.forName(type).getMethods()) {
            if (!m.getName().equals(method) || m.getParameterCount() != args.length) continue;
            for (int i = 0; i < args.length; i++) {
                if (args[i] != null && !m.getParameterTypes()[i].isPrimitive() && !m.getParameterTypes()[i].isInstance(args[i])) continue next;
            }
            try {
                return m.invoke(null, args);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof Exception cause) throw cause;
                throw e;
            }
        }
        throw new AssertionError("no helper " + helper + "." + method);
    }
}
