package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The bundled argo is the release the old games came with (2.25 in Minecraft 1.6.4). */
class ArgoLibraryTest {
    /** The 2.x API the mods were compiled against; argo 3.x has other names for these. */
    @Test
    void theLibraryHasTheGamesMethods() throws Exception {
        Class<?> factories = Class.forName("argo.jdom.JsonNodeFactories");
        Class<?> string = (Class<?>) factories.getMethod("aJsonString", String.class).getReturnType();
        assertEquals("argo.jdom.JsonStringNode", string.getName());
        assertNotNull(factories.getMethod("aJsonNumber", String.class));
        assertNotNull(factories.getMethod("aJsonObject", Map.class));
    }

    /** Up to 1.5.2 a mod called the game's copy by its letters: each method the table names is one of the library, with the same parameters and result. */
    @Test
    void theLettersOfOldGamesLeadToMethodsOfTheLibrary() throws Exception {
        for (String version : new String[] {"1.4.7", "1.5.2"}) {
            Map<String, String> classes = new HashMap<>();
            List<String[]> methods = new ArrayList<>();
            try (var in = getClass().getClassLoader().getResourceAsStream("legacyconnector/legacy/" + version + "/notch.txt")) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    String[] p = line.split(" ");
                    if (p[0].equals("C")) classes.put(p[1], p[2]);
                    else if (p[0].equals("M")) methods.add(p);
                }
            }
            int found = 0;
            Set<String> missing = new TreeSet<>();
            for (String[] m : methods) {
                String owner = classes.get(m[1]);
                if (owner == null || !owner.startsWith("argo/")) continue;
                assertFalse(m[4].startsWith("func_"), version + " " + owner + "." + m[4]);
                Class<?> type;
                try {
                    type = Class.forName(owner.replace('/', '.'), false, getClass().getClassLoader());
                } catch (ClassNotFoundException e) {
                    continue; // inner classes, which the library numbers in another way
                }
                String desc = Pattern.compile("L([^;]+);").matcher(m[3]).replaceAll(r -> "L" + classes.getOrDefault(r.group(1), r.group(1)) + ";");
                if (has(type, m[4], desc)) found++;
                else missing.add(owner.substring(owner.lastIndexOf('/') + 1) + "." + m[4]);
            }
            assertTrue(found > 150, version + ": " + found);
            // two that only argo calls; and a builder whose result type, JsonStringNodeBuilder, the library has not got
            assertEquals(Set.of("JsonArray.asList", "JsonFieldBuilder.withKey", "JsonNodeBuilders.aStringBuilder"), missing, version);
        }
    }

    private static boolean has(Class<?> type, String name, String desc) {
        if (type == null) return false;
        for (Method m : type.getDeclaredMethods()) {
            if (m.getName().equals(name) && MethodType.methodType(m.getReturnType(), m.getParameterTypes()).descriptorString().equals(desc)) return true;
        }
        for (Class<?> i : type.getInterfaces()) if (has(i, name, desc)) return true;
        return has(type.getSuperclass(), name, desc) || type.isInterface() && has(Object.class, name, desc);
    }
}
