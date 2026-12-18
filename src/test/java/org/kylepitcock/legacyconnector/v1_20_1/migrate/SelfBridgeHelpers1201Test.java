package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * Every {@code self:Helper.method:Interface} row of the bridge tables names a public static helper with the descriptor the loader writes the call with
 * (Mc1201Migration.viaInterface): the receiver as Object, then the 1.21.1 parameters, where a type of a library (not the game or the JDK) is passed as Object.
 * The loader writes that call without seeing the runtime classes, so a wrong descriptor shows only as a NoSuchMethodError in a game.
 */
class SelfBridgeHelpers1201Test {
    private static final Path FORWARD = Path.of("loader/src/main/resources/legacyconnector/forward");
    private static final String MIG = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";

    @Test
    void selfRowHelpersExistWithTheGeneratedDescriptor() throws Exception {
        int checked = 0;
        for (String dir : new String[] {"1.18.2", "1.19.2", "1.20.1"}) {
            for (String file : new String[] {"mc-bridges.tsv", "lib-bridges.tsv"}) {
                Path p = FORWARD.resolve(dir).resolve(file);
                if (!Files.exists(p)) continue;
                for (String line : Files.readAllLines(p)) {
                    if (line.startsWith("#") || line.isBlank()) continue;
                    String[] f = line.split("\t", -1);
                    if (f.length < 7 || !f[6].startsWith("self:")) continue;
                    String helper = f[6].split(":")[1];
                    StringBuilder desc = new StringBuilder("(Ljava/lang/Object;");
                    for (Type a : Type.getArgumentTypes(f[4])) {
                        boolean known = a.getSort() != Type.OBJECT || a.getInternalName().startsWith("net/minecraft/")
                                || a.getInternalName().startsWith("com/mojang/") || a.getInternalName().startsWith("java/");
                        desc.append(known ? a.getDescriptor() : "Ljava/lang/Object;");
                    }
                    desc.append(')').append(Type.getReturnType(f[4]).getDescriptor());
                    check(helper, desc.toString(), dir + "/" + file + ": " + line);
                    checked++;
                }
            }
        }
        assertTrue(checked >= 10, "helpers checked: " + checked);
    }

    private static void check(String helper, String desc, String row) throws Exception {
        int dot = helper.lastIndexOf('.');
        String owner = helper.substring(0, dot);
        if (!owner.contains("/")) owner = MIG + owner;
        // loaded, not initialized (helper classes with static state need the game bootstrapped)
        Class<?> k = Class.forName(owner.replace('/', '.'), false, SelfBridgeHelpers1201Test.class.getClassLoader());
        String name = helper.substring(dot + 1);
        for (var m : k.getDeclaredMethods()) {
            if (m.getName().equals(name) && Type.getMethodDescriptor(m).equals(desc)) {
                assertTrue(Modifier.isStatic(m.getModifiers()) && Modifier.isPublic(m.getModifiers()), helper + desc + " is public static");
                return;
            }
        }
        throw new AssertionError("missing helper " + owner + "." + name + desc + " (" + row + ")");
    }
}
