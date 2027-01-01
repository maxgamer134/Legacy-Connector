package legacyconnector.v1_7_10.net.minecraft.client.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The old client player and controller: what they answer and what they send. */
class ClientPlayerCalls1710Test {
    private static final class Shown extends net.minecraft.client.Minecraft {
        int screens;

        Shown() {
            super(null);
        }

        @Override
        public boolean isSameThread() {
            return true;
        }

        @Override
        public void setScreen(Screen next) {
            screens++;
            screen = next;
        }
    }

    private static final class Wire extends ClientPacketListener {
        List<Packet<?>> sent;

        Wire() {
            super(null, null, null);
        }

        @Override
        public void send(Packet<?> packet) {
            if (sent == null) sent = new ArrayList<>();
            sent.add(packet);
        }
    }

    private static final class Held extends InventoryPlayer {
        int calls;
        ItemStack last;

        Held() {
            super(null);
        }

        @Override
        public void setItemStack(ItemStack stack) {
            calls++;
            last = stack;
        }
    }

    private Shown game;
    private net.minecraft.client.Minecraft before;
    private LocalPlayer local;
    private EntityClientPlayerMP player;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws Exception {
        before = net.minecraft.client.Minecraft.getInstance();
        game = Allocated.of(Shown.class);
        put(game);
        local = Allocated.of(LocalPlayer.class);
        player = Allocated.of(EntityClientPlayerMP.class);
        Allocated.set(player, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, "mcc$entity", local);
    }

    @AfterEach
    void stop() throws Exception {
        put(before);
    }

    private static void put(net.minecraft.client.Minecraft value) throws Exception {
        var f = net.minecraft.client.Minecraft.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, value);
    }

    @Test
    void theHorseJumpPowerAndTheSleepTimerAreThePlayers() throws Exception {
        Allocated.set(local, LocalPlayer.class, "jumpRidingScale", 0.5F);
        Allocated.set(local, Player.class, "sleepCounter", 42);
        assertEquals(0.5F, player.getHorseJumpPower());
        assertEquals(42, player.getSleepTimer());
    }

    @Test
    void closingWithoutAPacketDropsTheCursorStackAndTheScreen() throws Exception {
        Held held = Allocated.of(Held.class);
        Allocated.set(player, EntityPlayer.class, "inventory", held);
        Allocated.set(local, LocalPlayer.class, "minecraft", game);
        Wire wire = Allocated.of(Wire.class);
        Allocated.set(local, LocalPlayer.class, "connection", wire);
        player.closeScreenNoPacket();
        assertEquals(1, held.calls);
        assertNull(held.last);
        assertEquals(1, game.screens);
        assertNull(wire.sent, "nothing goes to the server");
    }

    /** The old packet was "entity action 7", open the horse's inventory. */
    @Test
    void theHorseInventoryIsAskedFor() throws Exception {
        Wire wire = Allocated.of(Wire.class);
        Allocated.set(local, LocalPlayer.class, "connection", wire);
        player.sendHorseInteraction();
        assertEquals(1, wire.sent.size());
        assertEquals(ServerboundPlayerCommandPacket.Action.OPEN_INVENTORY, ((ServerboundPlayerCommandPacket) wire.sent.get(0)).getAction());
    }

    @Test
    void survivalAndAdventureAreToldFromCreative() throws Exception {
        MultiPlayerGameMode mode = Allocated.of(MultiPlayerGameMode.class);
        game.gameMode = mode;
        var controller = new PlayerControllerMP();
        for (GameType type : new GameType[] {GameType.SURVIVAL, GameType.ADVENTURE}) {
            Allocated.set(mode, MultiPlayerGameMode.class, "localPlayerMode", type);
            assertTrue(controller.gameIsSurvivalOrAdventure(), type.getName());
        }
        Allocated.set(mode, MultiPlayerGameMode.class, "localPlayerMode", GameType.CREATIVE);
        assertFalse(controller.gameIsSurvivalOrAdventure());
    }

    /** syncCurrentPlayItem sends the slot only when it changed. */
    @Test
    void aChangedHotbarSlotIsSentOnce() throws Exception {
        MultiPlayerGameMode mode = Allocated.of(MultiPlayerGameMode.class);
        Wire wire = Allocated.of(Wire.class);
        Inventory inventory = Allocated.of(Inventory.class);
        inventory.selected = 3;
        Allocated.set(local, Player.class, "inventory", inventory);
        Allocated.set(mode, MultiPlayerGameMode.class, "minecraft", game);
        Allocated.set(mode, MultiPlayerGameMode.class, "connection", wire);
        game.gameMode = mode;
        game.player = local;
        var controller = new PlayerControllerMP();
        controller.syncCurrentPlayItem();
        controller.syncCurrentPlayItem();
        assertEquals(1, wire.sent.size());
        assertEquals(3, ((ServerboundSetCarriedItemPacket) wire.sent.get(0)).getSlot());
    }
}
