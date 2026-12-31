package legacyconnector.v1_7_10.net.minecraft.scoreboard;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's Scoreboard keeps its objectives in maps: every way of asking for one gives the same object. */
class ScoreObjectiveViews1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void anObjectiveIsOneObjectUntilItIsRemoved() {
        Scoreboard board = new Scoreboard();
        ScoreObjective made = board.addScoreObjective("points", IScoreObjectiveCriteria.DUMMY);
        assertSame(made, board.getObjective("points"));
        assertSame(made, board.getScoreObjectives().iterator().next());
        board.setObjectiveInDisplaySlot(1, made);
        assertSame(made, board.getObjectiveInDisplaySlot(1));
        board.func_96519_k(made);
        assertNull(board.getObjective("points"));
    }
}
