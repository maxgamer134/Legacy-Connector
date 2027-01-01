package legacyconnector.v1_12_2.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that saves or loads a player goes through the server's own storage, which tells the mods of it as 1.12.2's save handler did. */
class PlayerFiles1122Test {
    static final class Noting extends PlayerDataStorage {
        List<String> asked;
        CompoundTag data;

        private Noting() {
            super(null, null);
        }

        @Override
        public void save(Player player) {
            asked.add("save");
        }

        @Override
        public Optional<CompoundTag> load(Player player) {
            asked.add("load");
            return Optional.ofNullable(data);
        }
    }

    private static final class Someone extends EntityPlayer {
        Someone(Player modern) {
            super(modern);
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

    @Test
    void theServersStorageDoesIt() throws Exception {
        GameForTests.boot();
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var storage = Allocated.of(Noting.class);
        storage.asked = new ArrayList<>();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "playerDataStorage", storage);
        var player = new Someone(Allocated.of(net.neoforged.neoforge.common.util.FakePlayer.class));
        try (var game = new GameEvents().running(level.getServer())) {
            SaveHandler.mcc$write(player);
            assertNull(SaveHandler.mcc$read(player), "nothing saved, but asked for");
            storage.data = new CompoundTag();
            storage.data.putInt("Score", 12);
            assertEquals(12, SaveHandler.mcc$read(player).getInteger("Score"));
        }
        assertEquals(List.of("save", "load", "load"), storage.asked);
    }
}
