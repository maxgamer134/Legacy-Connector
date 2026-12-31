package org.kylebeep.legacyconnector.v1_14_4.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * Every row of forward stage Z0 ({@code forward/1.14.4/mc-calls.tsv}) that names a helper of this package names a public static method of exactly the
 * descriptor the loader will call: the row's helper descriptor, or the one derived at the call site (the receiver first for an instance call, the
 * object returned for a constructor). {@code =args} tokens of this package are checked the same way (the token's arguments, the new parameter's type).
 */
class Rows1144Test {
    private static final String PKG = "org/kylebeep/legacyconnector/v1_14_4/migrate/";

    @Test
    void everyHelperExists() throws Exception {
        int checked = 0;
        List<String> lines = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.14.4/mc-calls.tsv"));
        for (String l : lines) {
            if (l.isBlank() || l.startsWith("#")) continue;
            String[] f = l.split("\t", -1);
            String desc = f[2].replace("@special", "").replace("@default", "").replace("@virtual", "");
            if (f[3].equals("=args") || f[3].startsWith("=args:")) {
                Type[] now = Type.getArgumentTypes(f[5]);
                Type[] old = Type.getArgumentTypes(desc);
                int semi = f[4].indexOf(';');
                String spec = semi < 0 ? f[4] : f[4].substring(0, semi);
                if (semi >= 0 && f[1].equals("<init>")) {
                    // ";Class.method@a+b" after a constructor: the new object and the old arguments a, b, all as Object
                    String post = f[4].substring(semi + 1).strip();
                    int args = post.substring(post.indexOf('@') + 1).split("\\+").length;
                    String h = post.substring(0, post.indexOf('@'));
                    find(h.substring(0, h.lastIndexOf('.')), h.substring(h.lastIndexOf('.') + 1), "(" + "Ljava/lang/Object;".repeat(args + 1) + ")V", l);
                    checked++;
                }
                String[] tokens = spec.isBlank() ? new String[0] : spec.split(",");
                assertTrue(tokens.length == now.length, "token count: " + l);
                for (int j = 0; j < tokens.length; j++) {
                    String tok = tokens[j].strip();
                    int at = tok.indexOf('@');
                    if (at < 0 || !tok.startsWith(PKG)) continue;
                    StringBuilder d = new StringBuilder("(");
                    String after = tok.substring(at + 1);
                    // "Class.method@this[:Type][+a+b]": the receiver (typed as the call's owner or the given type), then old arguments a, b
                    if (!after.isEmpty()) for (String a : after.split("\\+")) {
                        if (a.startsWith("this")) d.append("L").append(a.contains(":") ? a.substring(a.indexOf(':') + 1) : f[0]).append(";");
                        else d.append(old[Integer.parseInt(a)].getDescriptor());
                    }
                    d.append(')').append(now[j].getDescriptor());
                    String h = tok.substring(0, at);
                    find(h.substring(0, h.lastIndexOf('.')), h.substring(h.lastIndexOf('.') + 1), d.toString(), l);
                    checked++;
                }
                continue;
            }
            if (f[3].startsWith("=post:")) {
                // "=post:Class.method": the new result (the row's descriptor) to the old one (a primitive) or to Object (cast after the call)
                String h = f[3].substring("=post:".length());
                String c = h.substring(0, h.lastIndexOf('.'));
                Type oldReturn = Type.getReturnType(desc);
                boolean primitive = oldReturn.getSort() != Type.OBJECT && oldReturn.getSort() != Type.ARRAY;
                find(c.contains("/") ? c : PKG + c, h.substring(h.lastIndexOf('.') + 1),
                        "(" + Type.getReturnType(f[5]).getDescriptor() + ")" + (primitive ? oldReturn.getDescriptor() : "Ljava/lang/Object;"), l);
                checked++;
                continue;
            }
            if (f[3].startsWith("=")) continue;
            String cls = f[3].contains("/") ? f[3] : PKG + f[3];
            if (!cls.startsWith(PKG)) continue;
            String hd = f.length > 5 && !f[5].equals("-") ? f[5] : null;
            if (hd == null) {
                if (f[1].equals("<init>")) hd = desc.substring(0, desc.length() - 1) + "L" + f[0] + ";";
                else if (f[1].startsWith("$put$")) hd = desc;
                else if (f[1].startsWith("$get$") || f[1].startsWith("$set$")) hd = "(L" + f[0] + ";" + desc.substring(1);
                else hd = exists(cls, f[4], desc) ? desc : "(L" + f[0] + ";" + desc.substring(1); // a static call keeps its descriptor
            }
            find(cls, f[4], hd, l);
            checked++;
        }
        assertTrue(checked >= 60, "rows checked: " + checked);
    }

    private static boolean exists(String cls, String name, String desc) throws ClassNotFoundException {
        return Arrays.stream(Class.forName(cls.replace('/', '.'), false, Rows1144Test.class.getClassLoader()).getMethods())
                .anyMatch(x -> x.getName().equals(name) && Type.getMethodDescriptor(x).equals(desc));
    }

    private static void find(String cls, String name, String desc, String row) throws ClassNotFoundException {
        Class<?> c = Class.forName(cls.replace('/', '.'), false, Rows1144Test.class.getClassLoader());
        Method m = Arrays.stream(c.getMethods()).filter(x -> x.getName().equals(name) && Type.getMethodDescriptor(x).equals(desc)).findFirst()
                .orElseThrow(() -> new AssertionError("no helper " + cls + "." + name + desc + " for " + row));
        assertTrue(Modifier.isStatic(m.getModifiers()), row);
    }
}
