package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.level.gamerules.GameRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class LaterNames1201Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    @Test
    void aRuleTheGameHasNowIsTheGames() {
        assertSame(GameRules.RULE_DO_WARDEN_SPAWNING, LaterNames1201.gameRule("doWardenSpawning", GameRules.Category.SPAWNING, GameRules.BooleanValue.create(true)));
    }

    @Test
    void anotherNameIsTheModsOwn() {
        var key = LaterNames1201.gameRule("lcTestRule", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
        assertTrue(new GameRules().getBoolean(key));
        assertThrows(IllegalStateException.class, () -> LaterNames1201.gameRule("lcTestRule", GameRules.Category.MISC, GameRules.BooleanValue.create(true)), "a mod's name, twice");
    }

    @Test
    void anotherKindOfValueIsRefused() {
        assertThrows(IllegalStateException.class, () -> LaterNames1201.gameRule("doWardenSpawning", GameRules.Category.SPAWNING, GameRules.IntegerValue.create(1)));
    }
}
