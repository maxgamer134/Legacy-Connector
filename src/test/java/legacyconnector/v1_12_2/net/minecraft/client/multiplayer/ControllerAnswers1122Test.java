package legacyconnector.v1_12_2.net.minecraft.client.multiplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.advancements.Advancement;
import legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.world.GameType;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's PlayerControllerMP and client advancements over the game's own. */
class ControllerAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Sent extends ClientPacketListener {
        List<Packet<?>> packets;

        private Sent() {
            super(null, null, null);
        }

        @Override
        public void send(Packet<?> packet) {
            packets.add(packet);
        }
    }

    private static final class Using extends LocalPlayer {
        int released;

        private Using() {
            super(null, null, null, null, null, false, false);
        }

        @Override
        public void releaseUsingItem() {
            released++;
        }
    }

    private static MultiPlayerGameMode mode(RunningGame game) throws ReflectiveOperationException {
        var mode = Allocated.of(MultiPlayerGameMode.class);
        Allocated.set(mode, MultiPlayerGameMode.class, "minecraft", game.minecraft);
        Allocated.set(mode, MultiPlayerGameMode.class, "localPlayerMode", net.minecraft.world.level.GameType.SURVIVAL);
        game.minecraft.gameMode = mode;
        return mode;
    }

    private static Sent connection(MultiPlayerGameMode mode) throws ReflectiveOperationException {
        var sent = Allocated.of(Sent.class);
        sent.packets = new ArrayList<>();
        Allocated.set(mode, MultiPlayerGameMode.class, "connection", sent);
        return sent;
    }

    private static <T extends LocalPlayer> T player(RunningGame game, Class<T> type) throws ReflectiveOperationException {
        var player = Allocated.of(type);
        Allocated.set(player, net.minecraft.world.entity.player.Player.class, "inventory", new Inventory(player));
        Allocated.set(player, net.minecraft.world.entity.player.Player.class, "abilities", new Abilities());
        game.minecraft.player = player;
        return player;
    }

    private static int intField(MultiPlayerGameMode mode, String name) throws ReflectiveOperationException {
        var f = MultiPlayerGameMode.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.getInt(mode);
    }

    /** The layer's controller is a view: one a mod constructs answers from the running game. */
    /** The layer's own choice: every controller is a view of the running game (1.12.2 started a new one in survival mode at slot 0). */
    @Test
    void aConstructedControllerAnswersFromTheGame() throws Exception {
        try (var game = new RunningGame()) {
            var mode = mode(game);
            Allocated.set(mode, MultiPlayerGameMode.class, "localPlayerMode", net.minecraft.world.level.GameType.CREATIVE);
            Allocated.set(mode, MultiPlayerGameMode.class, "carriedIndex", 4);
            var made = new PlayerControllerMP(null, null);
            assertEquals(GameType.CREATIVE, made.getCurrentGameType());
            assertEquals(4, PlayerControllerMP.mcc$get$currentPlayerItem(made));
        }
    }

    /** The private delay and hotbar slot, which mods read and write by reflection. */
    @Test
    void theDelayAndTheCarriedSlotAreTheGames() throws Exception {
        try (var game = new RunningGame()) {
            var mode = mode(game);
            var controller = PlayerControllerMP.mcc$INSTANCE;
            Allocated.set(mode, MultiPlayerGameMode.class, "destroyDelay", 5);
            assertEquals(5, PlayerControllerMP.mcc$get$blockHitDelay(controller));
            PlayerControllerMP.mcc$set$blockHitDelay(controller, 0);
            assertEquals(0, intField(mode, "destroyDelay"));
            Allocated.set(mode, MultiPlayerGameMode.class, "carriedIndex", 6);
            assertEquals(6, PlayerControllerMP.mcc$get$currentPlayerItem(controller));
            PlayerControllerMP.mcc$set$currentPlayerItem(controller, -1);
            assertEquals(-1, intField(mode, "carriedIndex"));
        }
    }

    /** 1.12.2 keeps the client's connection in the controller. */
    @Test
    void theConnectionIsTheClientsOwn() throws Exception {
        try (var game = new RunningGame()) {
            var controller = PlayerControllerMP.mcc$INSTANCE;
            assertNull(PlayerControllerMP.mcc$get$connection(controller));
            var player = player(game, LocalPlayer.class);
            Allocated.set(player, LocalPlayer.class, "connection", Allocated.of(ClientPacketListener.class));
            assertNotNull(PlayerControllerMP.mcc$get$connection(controller));
            assertSame(NetHandlerPlayClient.mcc$INSTANCE, PlayerControllerMP.mcc$get$connection(controller));
        }
    }

    /** 1.12.2: the current game type is SPECTATOR. */
    @Test
    void spectatorModeIsTheGameType() throws Exception {
        try (var game = new RunningGame()) {
            var mode = mode(game);
            assertFalse(PlayerControllerMP.mcc$INSTANCE.isSpectatorMode());
            Allocated.set(mode, MultiPlayerGameMode.class, "localPlayerMode", net.minecraft.world.level.GameType.SPECTATOR);
            assertTrue(PlayerControllerMP.mcc$INSTANCE.isSpectatorMode());
        }
    }

    /** 1.12.2 stores the type and gives the player what it allows. */
    @Test
    void aSetGameTypeChangesWhatThePlayerMayDo() throws Exception {
        try (var game = new RunningGame()) {
            mode(game);
            var player = player(game, LocalPlayer.class);
            PlayerControllerMP.mcc$INSTANCE.setGameType(GameType.CREATIVE);
            assertEquals(GameType.CREATIVE, PlayerControllerMP.mcc$INSTANCE.getCurrentGameType());
            assertTrue(player.getAbilities().instabuild);
            assertTrue(player.getAbilities().mayfly);
            PlayerControllerMP.mcc$INSTANCE.setGameType(GameType.SURVIVAL);
            assertFalse(player.getAbilities().instabuild);
            assertFalse(player.getAbilities().mayfly);
        }
    }

    /** 1.12.2: the held slot is synced, RELEASE_USE_ITEM at the origin facing down is sent, and the player stops using. */
    @Test
    void stoppingAnItemTellsTheServer() throws Exception {
        try (var game = new RunningGame()) {
            var mode = mode(game);
            var sent = connection(mode);
            var local = player(game, Using.class);
            var user = player(game, Using.class);
            game.minecraft.player = local;
            local.getInventory().selected = 3;
            var legacy = Allocated.of(legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP.class);
            Allocated.set(legacy, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", user);
            PlayerControllerMP.mcc$INSTANCE.onStoppedUsingItem(legacy);
            assertEquals(1, user.released, "the player it was asked about");
            assertEquals(0, local.released);
            assertEquals(2, sent.packets.size());
            assertEquals(3, assertInstanceOf(ServerboundSetCarriedItemPacket.class, sent.packets.get(0)).getSlot(), "the held slot goes first");
            var packet = assertInstanceOf(ServerboundPlayerActionPacket.class, sent.packets.get(1));
            assertEquals(ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM, packet.getAction());
            assertEquals(BlockPos.ZERO, packet.getPos());
            assertEquals(Direction.DOWN, packet.getDirection());
        }
    }

    /** 1.12.2's private syncCurrentPlayItem sends the held slot only when it changed. */
    @Test
    void aChangedSlotIsSentOnce() throws Exception {
        try (var game = new RunningGame()) {
            var sent = connection(mode(game));
            var player = player(game, LocalPlayer.class);
            player.getInventory().selected = 3;
            var sync = PlayerControllerMP.class.getDeclaredMethod("syncCurrentPlayItem");
            sync.setAccessible(true);
            sync.invoke(PlayerControllerMP.mcc$INSTANCE);
            sync.invoke(PlayerControllerMP.mcc$INSTANCE);
            assertEquals(1, sent.packets.size());
            assertEquals(3, assertInstanceOf(ServerboundSetCarriedItemPacket.class, sent.packets.get(0)).getSlot());
        }
    }

    /** 1.12.2's map of each advancement to the client's progress on it. */
    @Test
    void theProgressOfEachAdvancementIsListed() throws Exception {
        try (var game = new RunningGame()) {
            var player = player(game, LocalPlayer.class);
            var connection = Allocated.of(ClientPacketListener.class);
            var advancements = Allocated.of(ClientAdvancements.class);
            var holder = new AdvancementHolder(ResourceLocation.parse("test:one"), null);
            var progress = new net.minecraft.advancements.AdvancementProgress();
            Allocated.set(advancements, ClientAdvancements.class, "progress", new HashMap<>(Map.of(holder, progress)));
            Allocated.set(connection, ClientPacketListener.class, "advancements", advancements);
            Allocated.set(player, LocalPlayer.class, "connection", connection);
            var listed = ClientAdvancementManager.mcc$get$advancementToProgress(new ClientAdvancementManager(null));
            assertEquals(1, listed.size());
            assertSame(progress, listed.get(Advancement.mcc$of(holder)).mcc$modern());
        }
    }
}
