package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.TreeMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** 1.12.2 kept every game rule as a value in one map, and a mod may put a value of its own there. */
class OwnGameRule1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @SuppressWarnings("unchecked")
    private static TreeMap<String, GameRules.Value> map(GameRules rules) throws ReflectiveOperationException {
        var field = ReflectionCompat.getDeclaredField(GameRules.class, "rules");
        ReflectionCompat.setAccessible(field, true);
        return (TreeMap<String, GameRules.Value>) ReflectionCompat.get(field, rules);
    }

    private static boolean griefing(net.minecraft.world.level.GameRules modern) {
        return modern.getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).get();
    }

    private static void command(net.minecraft.world.level.GameRules modern, boolean value) {
        modern.getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(value, null);
    }

    @Test
    void theVanillaRulesAreInTheMapAndAreTheLevels() throws ReflectiveOperationException {
        var modern = new net.minecraft.world.level.GameRules();
        var rules = GameRules.mcc$of(modern, null);
        GameRules.Value value = map(rules).get("mobGriefing");
        assertTrue(value.getBoolean());
        assertEquals("true", value.getString());
        assertEquals(1, value.getInt());
        assertEquals(GameRules.ValueType.BOOLEAN_VALUE, value.getType());
        command(modern, false);
        assertFalse(value.getBoolean());
        assertFalse(rules.getBoolean("mobGriefing"));
        assertEquals(0, rules.getInt("mobGriefing"));
        value.setValue("true");
        assertTrue(griefing(modern));
        assertEquals(3, map(rules).get("randomTickSpeed").getInt());
    }

    @Test
    void theModsValueDecides() throws ReflectiveOperationException {
        var modern = new net.minecraft.world.level.GameRules();
        var rules = GameRules.mcc$of(modern, null);
        boolean[] near = {false};
        map(rules).put("mobGriefing", new GameRules.Value("true", GameRules.ValueType.BOOLEAN_VALUE) {
            @Override
            public boolean getBoolean() {
                return super.getBoolean() && !near[0];
            }
        });
        assertTrue(rules.getBoolean("mobGriefing"));
        near[0] = true;
        assertFalse(rules.getBoolean("mobGriefing"));
        near[0] = false;
        command(modern, false);
        assertFalse(rules.getBoolean("mobGriefing"));
        command(modern, true);
        assertTrue(rules.getBoolean("mobGriefing"));
        rules.setOrCreateGameRule("mobGriefing", "false");
        assertFalse(griefing(modern));
        assertFalse(rules.getBoolean("mobGriefing"));
        assertEquals("false", rules.writeToNBT().getString("mobGriefing"));
    }

    @Test
    void rulesWithNoLevelBehindThem() throws ReflectiveOperationException {
        var rules = new GameRules();
        map(rules).put("mobGriefing", new GameRules.Value("false", GameRules.ValueType.BOOLEAN_VALUE));
        assertFalse(rules.getBoolean("mobGriefing"));
        rules.setOrCreateGameRule("mobGriefing", "true");
        assertTrue(map(rules).get("mobGriefing").getBoolean());
    }
}
