package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_13_2.migrate.ClientWorld1132;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Resources1182;
import org.kylebeep.legacyconnector.v1_19_2.client.OptionTooltips1192;
import org.objectweb.asm.Type;

/** The lib-lambdas.tsv rows of game interfaces against the running game: a lambda made for a method the interface does not leave open fails on its first call. */
class LambdaRowsTest {
    private static final String[] STAGES = {"1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.19.2", "1.20.1"};

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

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
        assertTrue(seen >= 20, "rows read: " + seen);
    }

    @Test
    void anOldTooltipAnswersItsLines() {
        assertNull(OptionTooltips1192.tooltip(null));
        assertNull(OptionTooltips1192.tooltip(List.of()), "no lines were no tooltip");
        var made = net.minecraft.client.gui.components.Tooltip.create(Component.literal("a"));
        assertSame(made, OptionTooltips1192.tooltip(made));
        assertNotNull(OptionTooltips1192.tooltip(List.of(Component.literal("a").getVisualOrderText())));
    }

    @Test
    void anOldColourIsAskedWithALevelReader() throws Exception {
        assertNull(ClientWorld1132.reader(null), "an item's colour has no place");
        var level = BlocksLevel.of(java.util.Map.of());
        assertSame(level, ClientWorld1132.reader(level));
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
