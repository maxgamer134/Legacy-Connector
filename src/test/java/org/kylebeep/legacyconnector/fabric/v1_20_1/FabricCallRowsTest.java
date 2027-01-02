package org.kylebeep.legacyconnector.fabric.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Every helper a row of the Fabric call tables names exists with exactly the descriptor the loader writes into the mod: a helper that takes a parent
 * type needs its descriptor in the row, otherwise the call ends in a NoSuchMethodError in the game.
 */
class FabricCallRowsTest {
    @Test
    void helpersHaveTheDescriptorOfTheirRow() throws Exception {
        int now = helpersHaveTheDescriptorOfTheirRow("1.20.1"), older = helpersHaveTheDescriptorOfTheirRow("1.19.2"),
                old = helpersHaveTheDescriptorOfTheirRow("1.18.2"), oldest = helpersHaveTheDescriptorOfTheirRow("1.16.5");
        assertTrue(now > 50 && older > 15 && old > 15 && oldest > 10, "rows read: " + now + ", " + older + ", " + old + ", " + oldest);
    }

    /** A method the loader adds to a mod's class (mc-defaults.tsv) calls its helper with the receiver as Object. */
    @Test
    void helpersOfTheAddedMethodsExist() throws Exception {
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/fabric-1.16.5/mc-defaults.tsv"))) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] f = line.split("\t");
            int dot = f[3].lastIndexOf('.');
            boolean found = false;
            for (Method m : Class.forName(f[3].substring(0, dot).replace('/', '.'), false, FabricCallRowsTest.class.getClassLoader()).getDeclaredMethods()) {
                found |= Modifier.isStatic(m.getModifiers()) && m.getName().equals(f[3].substring(dot + 1))
                        && MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString().equals("(Ljava/lang/Object;" + f[2].substring(1));
            }
            if (!found) wrong.add(line);
            checked++;
        }
        assertEquals(List.of(), wrong);
        assertEquals(5, checked);
    }

    /** The added getDestroySpeed asks for the method a mod's dynamic tool has: the interface's, with 1.16's tag interface in place of the layer's. */
    @Test
    void theDynamicToolRowNamesTheInterfacesMethod() throws Exception {
        Method speed = null;
        for (Method m : org.kylebeep.legacyconnector.fabric.v1_16_5.LegacyDynamicAttributeTool.class.getDeclaredMethods()) {
            if (m.getName().equals("getMiningSpeedMultiplier")) speed = m;
        }
        String written = speed.getName() + MethodType.methodType(speed.getReturnType(), speed.getParameterTypes()).toMethodDescriptorString()
                .replace("org/kylebeep/legacyconnector/v1_17_1/migrate/Tag1171", "net/minecraft/tags/Tag");
        assertTrue(Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/fabric-1.16.5/mc-defaults.tsv")).stream()
                .anyMatch(line -> line.endsWith("\t" + written)), written);
    }

    /** A 1.18.1 Fabric jar reads the tag constants as objects, as a Forge one does: the vanilla rows of stage 1.18.1 are in the Fabric table too. */
    @Test
    void theTagConstantsOf1181AreTheForgeStagesRows() throws Exception {
        String forward = "loader/src/main/resources/legacyconnector/forward/";
        java.util.function.Predicate<String> constant = line -> line.startsWith("net/minecraft/tags/") && line.contains("Tags1171.") && line.endsWith("Field");
        List<String> forge = Files.readAllLines(Path.of(forward + "1.18.1/mc-fields.tsv")).stream().filter(constant).toList();
        assertTrue(forge.size() > 150, "rows: " + forge.size());
        assertEquals(forge, Files.readAllLines(Path.of(forward + "fabric-1.18.2/mc-fields.tsv")).stream().filter(constant).toList());
    }

    /**
     * Fabric API's block settings accessor keeps its name: its 1.21.1 getters are reached by the rows keyed on it. Renamed to the settings class itself,
     * the calls named methods the settings do not have.
     */
    @Test
    void theBlockSettingsAccessorKeepsItsName() throws Exception {
        for (String version : List.of("1.16.5", "1.18.2", "1.19.2", "1.20.1")) {
            Path classes = Path.of("loader/src/main/resources/legacyconnector/forward/fabric-" + version + "/mc-classes.tsv");
            assertTrue(Files.readAllLines(classes).stream().noneMatch(l -> l.startsWith("net/fabricmc/fabric/mixin/object/builder/AbstractBlockSettingsAccessor\t")), version);
        }
    }

    private static int helpersHaveTheDescriptorOfTheirRow(String version) throws Exception {
        Path table = Path.of("loader/src/main/resources/legacyconnector/forward/fabric-" + version + "/mc-calls.tsv");
        String helpers = "org/kylebeep/legacyconnector/fabric/v" + version.replace('.', '_') + "/";
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (String line : Files.readAllLines(table)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] f = line.split("\t");
            if (f[3].startsWith("=")) continue;
            f[2] = f[2].replace("@virtual", "");
            Set<String> accepted = new HashSet<>();
            if (f.length > 5 && !f[5].equals("-")) accepted.add(f[5]);
            else if (f[1].equals("<init>")) accepted.add(f[2].substring(0, f[2].length() - 1) + "L" + f[0] + ";");
            else { // a static method keeps its descriptor, an instance method gets its owner in front
                accepted.add(f[2]);
                accepted.add("(L" + f[0] + ";" + f[2].substring(1));
            }
            Class<?> helper = Class.forName((f[3].contains("/") ? f[3] : helpers + f[3]).replace('/', '.'), false, FabricCallRowsTest.class.getClassLoader());
            boolean found = false;
            for (Method m : helper.getDeclaredMethods()) {
                found |= Modifier.isStatic(m.getModifiers()) && m.getName().equals(f[4])
                    && accepted.contains(MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString());
            }
            if (!found) wrong.add(f[0] + "." + f[1] + f[2] + " -> " + f[3] + "." + f[4]);
            checked++;
        }
        assertEquals(List.of(), wrong);
        return checked;
    }
}
