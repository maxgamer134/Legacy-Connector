package org.kylebeep.legacyconnector.core.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's own commands as 1.7.10 and 1.12.2 mods find them: their classes, and the manager's map with their names. */
class VanillaCommandClassesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static boolean has(Class<?> c, String method) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) for (var m : k.getDeclaredMethods()) if (m.getName().equals(method)) return true;
        return false;
    }

    private static List<String> missing(String version, String shim) throws Exception {
        List<String> out = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/legacy/" + version + "/methods.txt"))) {
            String[] m = line.split(" ");
            if (!m[0].matches("net/minecraft/command/(server/)?(Command[A-Z]\\w*|RecipeCommand|AdvancementCommand)") || m[0].matches(".*/Command(Base|Handler|SenderWrapper|ResultStats|BlockLogic|Scoreboard|BanIp)")
                    || m[1].startsWith("<") || (Integer.parseInt(m[3]) & 0x1002) != 0) continue;
            try {
                if (!has(Class.forName("legacyconnector." + shim + "." + m[0].replace('/', '.'), false, VanillaCommandClassesTest.class.getClassLoader()), m[1])) out.add(m[0] + "." + m[1]);
            } catch (ClassNotFoundException e) {
                out.add(m[0]);
            }
        }
        return out;
    }

    @Test
    void everyCommandClassIsThere() throws Exception {
        assertEquals(List.of(), missing("1.12.2", "v1_12_2"));
        assertEquals(List.of(), missing("1.7.10", "v1_7_10"));
    }

    @Test
    void theManagerOf1122KnowsThemByNameWithoutRegisteringThem() {
        var manager = new legacyconnector.v1_12_2.net.minecraft.command.ServerCommandManager();
        Map<String, legacyconnector.v1_12_2.net.minecraft.command.ICommand> map = manager.getCommands();
        assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.command.CommandGive.class, map.get("give"));
        assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.command.CommandTime.class, map.get("time"));
        assertSame(map.get("tell"), map.get("w"));
        for (var e : map.entrySet()) assertTrue(e.getKey().equals(e.getValue().getName()) || e.getValue().getAliases().contains(e.getKey()), e.getKey());
        assertTrue(map.size() > 65, map.keySet().toString());
        assertTrue(manager.mcc$commands().isEmpty());
        // a mod rebuilds the map
        var give = map.get("give");
        map.clear();
        manager.registerCommand(give);
        assertSame(give, map.get("give"));
        assertTrue(manager.mcc$commands().isEmpty());
    }

    @Test
    void theManagerOf1710KnowsThemByName() {
        var map = new legacyconnector.v1_7_10.net.minecraft.command.ServerCommandManager().getCommands();
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.command.CommandGive.class, map.get("give"));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.command.CommandTime.class, map.get("time"));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.command.CommandWeather.class, map.get("weather"));
        assertSame(map.get("tell"), map.get("msg"));
        assertFalse(map.containsKey("kick1"));
    }

    @Test
    void everyArgumentIsInTheLine() {
        assertEquals("give Bob wool 1 14 {a:1}", new legacyconnector.v1_12_2.net.minecraft.command.CommandGive().mcc$line(new String[] {"Bob", "wool", "1", "14", "{a:1}"}));
        assertEquals("give Bob wool 1 14", new legacyconnector.v1_7_10.net.minecraft.command.CommandGive().mcc$line(new String[] {"Bob", "wool", "1", "14"}));
        assertEquals("gamemode creative Bob", new legacyconnector.v1_7_10.net.minecraft.command.CommandGameMode().mcc$line(new String[] {"1", "Bob"}));
        assertEquals("kill", new legacyconnector.v1_7_10.net.minecraft.command.CommandKill().mcc$line(new String[] {"@a"}));
        assertEquals("toggledownfall", new legacyconnector.v1_12_2.net.minecraft.command.CommandToggleDownfall().mcc$line(new String[0]));
    }
}
