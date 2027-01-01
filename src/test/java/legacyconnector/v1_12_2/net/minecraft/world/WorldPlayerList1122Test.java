package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;

/** {@code World.playerEntities} is one list: a mod that keeps it sees players come and go, and what it takes out is gone for the reads that follow. */
class WorldPlayerList1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Of extends World {
        Of(net.minecraft.world.level.LevelAccessor level) {
            super(level);
        }
    }

    @Test
    void aKeptListGrowsAndARemovalStays() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var players = new ArrayList<net.minecraft.server.level.ServerPlayer>();
        level.here = players;
        World world = new Of(level);
        List<?> kept = World.mcc$get$playerEntities(world);
        assertEquals(0, kept.size());
        var player = Allocated.of(AServerPlayer.class);
        var field = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.class.getDeclaredField("ENTITIES");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var views = (Map<Object, Object>) field.get(null);
        views.put(player, Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class));
        players.add(player);
        assertEquals(1, kept.size());
        World.mcc$get$playerEntities(world).remove(0);
        assertEquals(0, World.mcc$get$playerEntities(world).size());
    }
}
