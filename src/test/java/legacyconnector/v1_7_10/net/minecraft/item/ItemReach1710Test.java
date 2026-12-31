package legacyconnector.v1_7_10.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's {@code Item.getMovingObjectPositionFromPlayer}: 5.0 blocks far in every game mode, and on the server as far as the player's manager says. */
class ItemReach1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    /** Notes how far it is asked to look. */
    public static class Line extends World {
        double length;

        public Line() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public MovingObjectPosition rayTraceBlocks(Vec3 start, Vec3 end, boolean liquids, boolean ignoreWithoutBox, boolean lastMiss) {
            length = start.distanceTo(end);
            return null;
        }
    }

    public static class Manager extends ItemInWorldManager {
        public Manager() {
            super(null, null);
        }

        @Override
        public double getBlockReachDistance() {
            return 8.5;
        }
    }

    private static double length(EntityPlayer player) throws ReflectiveOperationException {
        Line world = Allocated.of(Line.class);
        Allocated.of(Item.class).getMovingObjectPositionFromPlayer(world, player, false);
        return world.length;
    }

    @Test
    void theServerAsksThePlayersReach() throws ReflectiveOperationException {
        var player = Allocated.of(EntityPlayerMP.class);
        player.mcc$entity = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        Allocated.set(player, EntityPlayerMP.class, "mcc$manager", Allocated.of(Manager.class));
        assertEquals(8.5, length(player), 1.0E-3);
    }

    @Test
    void theClientLooksFiveBlocksFarInEveryMode() throws ReflectiveOperationException {
        for (GameType mode : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
            var player = Allocated.of(EntityOtherPlayerMP.class);
            player.mcc$entity = AServerPlayer.of(BlocksLevel.of(Map.of()), mode);
            assertEquals(5.0, length(player), 1.0E-3, mode.getName());
        }
    }
}
