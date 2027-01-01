package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code WorldServer.areAllPlayersAsleep}: a world of spectators is not asleep (Mystcraft moved an age to its sunrise each tick then). */
class AllAsleep1122Test {
    @BeforeAll
    static void registries() {
        GameForTests.living();
    }

    @Test
    void someoneHasToSleep() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        var spectator = AServerPlayer.of(level, GameType.SPECTATOR);
        var awake = AServerPlayer.of(level, GameType.SURVIVAL);
        assertFalse(WorldServer.mcc$allAsleep(List.of()));
        assertFalse(WorldServer.mcc$allAsleep(List.of(spectator)));
        assertFalse(WorldServer.mcc$allAsleep(List.of(spectator, awake)));
        var sleeper = Allocated.of(Sleeper.class);
        assertTrue(WorldServer.mcc$allAsleep(List.of(spectator, sleeper)));
        assertFalse(WorldServer.mcc$allAsleep(List.of(sleeper, awake)));
    }

    /** Long enough in bed; made without its constructor. */
    private static final class Sleeper extends Player {
        private Sleeper() {
            super(null, null, 0, null);
        }

        @Override
        public boolean isSleepingLongEnough() {
            return true;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }
}
