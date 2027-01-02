package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Resources1182;
import org.objectweb.asm.Type;

/** The lib-lambdas.tsv rows of game interfaces against the running game: a lambda made for a method the interface does not leave open fails on its first call. */
class LambdaRowsTest {
    private static final String[] STAGES = {"1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"};

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name.replace('/', '.'), false, LambdaRowsTest.class.getClassLoader());
    }

    private static List<String> open(Class<?> type) {
        List<String> out = new ArrayList<>();
        for (Method m : type.getMethods()) if (Modifier.isAbstract(m.getModifiers())) out.add(m.getName() + Type.getMethodDescriptor(m));
        return out;
    }

    @Test
    void everyRowEndsAtTheInterfacesOwnMethod() throws Exception {
        int seen = 0;
        List<String> wrong = new ArrayList<>();
        for (String stage : STAGES) {
            var in = LambdaRowsTest.class.getClassLoader().getResourceAsStream("legacyconnector/forward/" + stage + "/lib-lambdas.tsv");
            if (in == null) continue;
            try (var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    String[] f = l.split("\t");
                    if (l.startsWith("#") || f.length < 4 || !f[0].startsWith("net/minecraft/") && !f[0].startsWith("net/neoforged/") && !f[0].startsWith("org/kylebeep/")) continue;
                    seen++;
                    if (f[3].startsWith("interface:")) {
                        String made = f[3].substring("interface:".length());
                        int wrap = made.indexOf('>');
                        Class<?> old = type(wrap < 0 ? made : made.substring(0, wrap));
                        if (!open(old).equals(List.of(f[1] + f[2]))) wrong.add(stage + " " + old.getName() + " leaves open " + open(old));
                        if (wrap < 0) {
                            if (!type(f[0]).isAssignableFrom(old)) wrong.add(stage + " " + old.getName() + " is no " + f[0]);
                        } else {
                            String helper = made.substring(wrap + 1);
                            int dot = helper.lastIndexOf('.');
                            assertEquals(type(f[0]), type(helper.substring(0, dot)).getMethod(helper.substring(dot + 1), old).getReturnType());
                        }
                        continue;
                    }
                    String method = f[3].startsWith("(") ? f[1] + f[3] : f[3];
                    if (!open(type(f[0])).equals(List.of(method))) wrong.add(stage + " " + f[0] + " leaves open " + open(type(f[0])) + ", the row makes " + method);
                }
            }
        }
        assertEquals("", String.join("\n", wrong));
        assertTrue(seen >= 15, "rows read: " + seen);
    }

    /**
     * Interfaces that need no row. The registry types' codec() and IContainerFactory are adapted by Mc1201Migration itself (codecLambda, viaRegistryBuf);
     * the others no lambda can implement, or none does: ParticleRenderType had two methods, IUnbakedGeometry names itself in its type, ArmedModel is a model.
     */
    private static boolean handledWithoutARow(Class<?> type, String method) {
        return method.equals("codec") && type.getSimpleName().endsWith("Type")
                || Set.of("IContainerFactory", "ParticleRenderType", "IUnbakedGeometry", "ArmedModel").contains(type.getSimpleName());
    }

    /**
     * The other direction: a bridge gives the classes that implement a single-method interface the method's new shape, and a lambda or method reference of the
     * same interface needs the same from a lib-lambdas.tsv row of its stage or a later one, or its first call ends in an AbstractMethodError.
     */
    @Test
    void everyBridgedSingleMethodInterfaceHasALambdaRow() throws Exception {
        List<String> stages = new ArrayList<>(List.of(STAGES));
        stages.addAll(List.of("fabric-1.16.5", "fabric-1.18.2", "fabric-1.19.2", "fabric-1.20.1"));
        Set<String> rows = new HashSet<>();
        List<String> missing = new ArrayList<>();
        int seen = 0;
        for (int i = stages.size() - 1; i >= 0; i--) {   // last stage first: a stage's lambdas pass through the ones after it
            for (String[] f : table(stages.get(i), "lib-lambdas.tsv", 4)) rows.add(f[0] + " " + f[1] + f[2]);
            for (String[] f : table(stages.get(i), "mc-bridges.tsv", 6)) {
                if (f[3].equals("-") || f[5].startsWith("mark:") || f[5].startsWith("own:") || f[5].startsWith("self:")) continue;
                if ((f[1] + f[2]).equals(f[3] + f[4])) continue;
                Class<?> type;
                try {
                    type = type(f[0]);
                    if (!type.isInterface() || !open(type).equals(List.of(f[3] + f[4])) || handledWithoutARow(type, f[3])) continue;
                } catch (ClassNotFoundException | LinkageError gone) {
                    continue;
                }
                seen++;
                // a lambda of a generic interface (a Supplier of sprite contents) names the erased result
                String erased = f[2].substring(0, f[2].indexOf(')') + 1) + "Ljava/lang/Object;";
                if (!rows.contains(f[0] + " " + f[1] + f[2]) && !rows.contains(f[0] + " " + f[1] + erased)) missing.add(stages.get(i) + " " + f[0] + " " + f[1] + f[2] + " -> " + f[3] + f[4] + " [" + f[5] + "]");
            }
        }
        assertEquals("", String.join("\n", missing));
        assertTrue(seen >= 5, "rows checked: " + seen);
    }

    private static List<String[]> table(String stage, String name, int columns) throws Exception {
        List<String[]> out = new ArrayList<>();
        var in = LambdaRowsTest.class.getClassLoader().getResourceAsStream("legacyconnector/forward/" + stage + "/" + name);
        if (in == null) return out;
        try (var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String l = r.readLine(); l != null; l = r.readLine()) {
                String[] f = l.split("\t");
                if (!l.startsWith("#") && f.length >= columns) out.add(f);
            }
        }
        return out;
    }

    @Test
    void aResourceAnOldProviderDoesNotHaveIsEmpty() {
        assertNull(Resources1182.provider(null));
        var missing = Resources1182.provider(location -> {
            throw new FileNotFoundException(location.toString());
        });
        assertTrue(missing.getResource(ResourceLocation.parse("a:b")).isEmpty());
        assertTrue(Resources1182.provider(location -> null).getResource(ResourceLocation.parse("a:b")).isEmpty());
    }
}
