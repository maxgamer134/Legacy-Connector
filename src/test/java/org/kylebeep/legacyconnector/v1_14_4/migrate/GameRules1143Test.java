package org.kylebeep.legacyconnector.v1_14_4.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.gamerules.GameRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Game rules by name, as mods of 1.13.2 to 1.14.3 ask for them. */
class GameRules1143Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theGamesRulesByName() {
        GameRules rules = new GameRules();
        assertTrue(GameRules1143.gameRule(rules, "doMobSpawning"));
        assertEquals(3, GameRules1143.number(rules, "randomTickSpeed"));
        assertFalse(GameRules1143.gameRule(rules, "randomTickSpeed"), "a number is no flag");
        GameRules1143.set(rules, "doMobSpawning", "false", null);
        assertFalse(rules.getBoolean(GameRules.RULE_DOMOBSPAWNING));
        assertNull(GameRules1143.value(rules, "noSuchRule"));
    }

    @Test
    void aNameNoRuleHasKeepsItsTextForThatWorld() {
        GameRules rules = new GameRules();
        assertFalse(GameRules1143.gameRule(rules, "examplemodFlag"));
        GameRules1143.set(rules, "examplemodFlag", "true", null);
        GameRules1143.set(rules, "examplemodNumber", "7", null);
        assertTrue(GameRules1143.gameRule(rules, "examplemodFlag"));
        assertEquals(7, GameRules1143.number(rules, "examplemodNumber"));
        assertFalse(GameRules1143.gameRule(new GameRules(), "examplemodFlag"));
    }

    @Test
    void aDefinitionPutIntoTheMapIsARuleOfTheNextWorld() {
        GameRules before = new GameRules();
        var definitions = GameRules1143.definitions();
        assertTrue(definitions.containsKey("doMobSpawning"));
        definitions.put("examplemodDecay", new GameRules1143.Definition("true", GameRules1143.ValueType.BOOLEAN_VALUE));
        assertTrue(GameRules1143.gameRule(new GameRules(), "examplemodDecay"));
        assertFalse(GameRules1143.gameRule(before, "examplemodDecay"));
    }
}
