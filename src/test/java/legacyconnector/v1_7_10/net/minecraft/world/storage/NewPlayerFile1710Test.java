package legacyconnector.v1_7_10.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** SaveHandler.readPlayerData told the mods of every player it was asked for, also one with no file yet. */
class NewPlayerFile1710Test {
    public static final class Listener {
        final List<String> seen = new ArrayList<>();

        @SubscribeEvent
        public void on(PlayerEvent.LoadFromFile e) {
            seen.add(e.playerUUID);
        }
    }

    @Test
    void aPlayerWithoutAFile(@TempDir Path folder) throws Exception {
        GameForTests.boot();
        var id = new UUID(5, 6);
        var modern = Allocated.of(net.neoforged.neoforge.common.util.FakePlayer.class);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "level", BlocksLevel.of(Map.of()));
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "uuid", id);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "stringUUID", id.toString());
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(modern));
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "foodData", new net.minecraft.world.food.FoodData());
        var player = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(modern);
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            assertNull(new SaveHandler(folder.toFile(), "world").readPlayerData(player));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(id.toString()), listener.seen);
    }
}
