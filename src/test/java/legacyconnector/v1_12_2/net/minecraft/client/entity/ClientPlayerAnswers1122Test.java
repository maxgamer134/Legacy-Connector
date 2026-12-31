package legacyconnector.v1_12_2.net.minecraft.client.entity;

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
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's client player, seen over the game's own. */
class ClientPlayerAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static EntityPlayerSP over(net.minecraft.world.entity.player.Player modern) throws ReflectiveOperationException {
        var legacy = Allocated.of(EntityPlayerSP.class);
        Allocated.set(legacy, Entity.class, "mcc$entity", modern);
        return legacy;
    }

    /** Made without its constructor: only what is sent is looked at. */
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

    /** 1.12.2 looks the tab list entry up until it finds one, then keeps that one, also after the server removed it from the list. */
    @Test
    void theTabListEntryIsKeptOnceFound() throws Exception {
        try (var game = new RunningGame()) {
            var local = Allocated.of(LocalPlayer.class);
            var id = new UUID(1, 2);
            Allocated.set(local, net.minecraft.world.entity.Entity.class, "uuid", id);
            var connection = Allocated.of(ClientPacketListener.class);
            var list = new HashMap<UUID, PlayerInfo>();
            Allocated.set(connection, ClientPacketListener.class, "playerInfoMap", list);
            Allocated.set(local, LocalPlayer.class, "connection", connection);
            game.minecraft.player = local;
            var player = over(local);
            assertNull(player.getPlayerInfo());
            list.put(id, Allocated.of(PlayerInfo.class));
            var found = player.getPlayerInfo();
            assertNotNull(found);
            list.clear();
            assertSame(found, player.getPlayerInfo());
        }
    }

    /** The elytra angles of the model are the client player's own, both ways. */
    @Test
    void theElytraAnglesAreTheModelsOwn() throws Exception {
        var local = Allocated.of(LocalPlayer.class);
        var player = over(local);
        local.elytraRotX = 0.5F;
        local.elytraRotY = -0.25F;
        local.elytraRotZ = 1.5F;
        assertEquals(0.5F, AbstractClientPlayer.mcc$get$rotateElytraX(player));
        assertEquals(-0.25F, AbstractClientPlayer.mcc$get$rotateElytraY(player));
        assertEquals(1.5F, AbstractClientPlayer.mcc$get$rotateElytraZ(player));
        AbstractClientPlayer.mcc$set$rotateElytraX(player, 2.0F);
        AbstractClientPlayer.mcc$set$rotateElytraY(player, 3.0F);
        AbstractClientPlayer.mcc$set$rotateElytraZ(player, 4.0F);
        assertEquals(2.0F, local.elytraRotX);
        assertEquals(3.0F, local.elytraRotY);
        assertEquals(4.0F, local.elytraRotZ);
    }

    private static final class Closing extends LocalPlayer {
        int closed;

        private Closing() {
            super(null, null, null, null, null, false, false);
        }

        @Override
        public void clientSideCloseContainer() {
            closed++;
        }
    }

    /** 1.12.2: the cursor's stack is emptied, then the screen is closed on the client. */
    @Test
    void closingDropsWhatTheCursorHeld() throws Exception {
        var local = Allocated.of(Closing.class);
        local.containerMenu = Allocated.of(InventoryMenu.class);
        local.containerMenu.setCarried(new ItemStack(Items.DIAMOND));
        over(local).closeScreenAndDropStack();
        assertTrue(local.containerMenu.getCarried().isEmpty());
        assertEquals(1, local.closed);
    }

    /** 1.12.2 returns the charge of the mount's jump bar. */
    @Test
    void theJumpBarsChargeIsTheClientPlayers() throws Exception {
        var local = Allocated.of(LocalPlayer.class);
        var scale = LocalPlayer.class.getDeclaredField("jumpRidingScale");
        scale.setAccessible(true);
        scale.setFloat(local, 0.75F);
        assertEquals(0.75F, over(local).getHorseJumpPower());
    }

    /** 1.12.2: a vector of the pitch, then the yaw. */
    @Test
    void pitchComesBeforeYaw() throws Exception {
        var local = Allocated.of(LocalPlayer.class);
        local.setXRot(12.5F);
        local.setYRot(-40.0F);
        var turned = over(local).getPitchYaw();
        assertEquals(12.5F, turned.x);
        assertEquals(-40.0F, turned.y);
    }

    /** 1.12.2: whether the camera follows this very entity. */
    @Test
    void theCameraFollowsThisPlayerOrNot() throws Exception {
        try (var game = new RunningGame()) {
            var local = Allocated.of(LocalPlayer.class);
            var player = over(local);
            assertFalse(player.isCurrentViewEntity());
            game.minecraft.cameraEntity = local;
            assertTrue(player.isCurrentViewEntity());
            game.minecraft.cameraEntity = Allocated.of(LocalPlayer.class);
            assertFalse(player.isCurrentViewEntity());
        }
    }

    /** 1.12.2 sends the entity action OPEN_INVENTORY. */
    @Test
    void theHorsesInventoryIsAskedFor() throws Exception {
        var local = Allocated.of(LocalPlayer.class);
        var connection = Allocated.of(Sent.class);
        connection.packets = new ArrayList<>();
        Allocated.set(local, LocalPlayer.class, "connection", connection);
        over(local).sendHorseInventory();
        assertEquals(1, connection.packets.size());
        var sent = assertInstanceOf(ServerboundPlayerCommandPacket.class, connection.packets.get(0));
        assertEquals(ServerboundPlayerCommandPacket.Action.OPEN_INVENTORY, sent.getAction());
    }

    /** 1.12.2 stores the level in a field of the player, whatever made the player. */
    @Test
    void theOperatorLevelIsKept() throws Exception {
        var local = over(Allocated.of(LocalPlayer.class));
        local.setPermissionLevel(3);
        assertEquals(3, local.getPermissionLevel());
        var made = over(AServerPlayer.source(BlocksLevel.of(Map.of())));
        Allocated.set(made, EntityPlayerSP.class, "mcc$ownValues", new HashMap<String, Object>());
        made.setPermissionLevel(2);
        assertEquals(2, made.getPermissionLevel());
    }

    /** 1.12.2 counts a tick up in every living update and starts again when sprinting is set. */
    @Test
    void sprintTicksStartAgainWhenSprintingIsSet() throws Exception {
        var modern = AServerPlayer.source(BlocksLevel.of(Map.of()));
        var player = over(modern);
        modern.tickCount = 100;
        player.setSprinting(true);
        assertTrue(modern.isSprinting());
        assertEquals(0, EntityPlayerSP.mcc$get$sprintingTicksLeft(player));
        modern.tickCount = 107;
        assertEquals(7, EntityPlayerSP.mcc$get$sprintingTicksLeft(player));
        player.setSprinting(false);
        assertEquals(0, EntityPlayerSP.mcc$get$sprintingTicksLeft(player));
    }
}
