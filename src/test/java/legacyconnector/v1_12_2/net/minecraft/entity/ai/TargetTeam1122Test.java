package legacyconnector.v1_12_2.net.minecraft.entity.ai;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.Team;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** EntityAITarget.shouldContinueExecuting of 1.12.2 ends for the owner's own team object only; isOnSameTeam is not asked. */
class TargetTeam1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
    }

    private static final class Creature extends EntityCreature {
        Team team;

        Creature() {
            super((net.minecraft.world.entity.LivingEntity) null);
        }

        @Override
        public Team getTeam() {
            return team;
        }

        @Override
        public boolean isOnSameTeam(Entity other) {
            return true;
        }
    }

    private static boolean continues(Team owner, Team other) {
        Creature mob = new Creature(), prey = new Creature();
        mob.team = owner;
        prey.team = other;
        EntityAITarget task = new EntityAITarget(mob, false) {
            {
                target = prey;
            }

            @Override
            public boolean shouldExecute() {
                return false;
            }

            @Override
            public double getTargetDistance() {
                return 16.0D;
            }
        };
        return task.shouldContinueExecuting();
    }

    @Test
    void theTeamsDecide() {
        var board = new Scoreboard();
        Team red = new ScorePlayerTeam(board, "red"), blue = new ScorePlayerTeam(board, "blue");
        assertFalse(continues(red, red));
        assertTrue(continues(red, blue));
        assertTrue(continues(null, null));
    }
}
