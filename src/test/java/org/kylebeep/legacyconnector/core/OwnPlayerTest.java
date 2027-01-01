package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The player behind an EntityPlayerMP a mod constructs: it opens windows (Forge's fake player does not) and its onUpdateEntity is the whole tick. */
class OwnPlayerTest {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static <T extends ServerPlayer> T player(Class<T> type) throws ReflectiveOperationException {
        var player = Allocated.of(type);
        var mode = Allocated.of(ServerPlayerGameMode.class);
        Allocated.set(mode, ServerPlayerGameMode.class, "gameModeForPlayer", GameType.SURVIVAL);
        Allocated.set(player, ServerPlayer.class, "gameMode", mode);
        return player;
    }

    @Test
    void aWindowIsMadeForIt() throws ReflectiveOperationException {
        List<Object> asked = new ArrayList<>();
        var window = new SimpleMenuProvider((id, inventory, who) -> {
            asked.add(who);
            return null; // none to show: the player's connection is not needed
        }, Component.literal("a window"));
        var own = player(LegacyFakePlayers.Own.class);
        assertTrue(own.openMenu(window, data -> {}).isEmpty());
        assertEquals(List.of(own), asked);
    }

    @Test
    void anUpdateIsItsWholeTick() throws ReflectiveOperationException {
        var modern = AServerPlayer.of(BlocksLevel.of(Map.of()).withServer().withWorldData(), GameType.SURVIVAL);
        var player = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
        player.onUpdateEntity();
        assertEquals(1, modern.ticked);
    }
}
