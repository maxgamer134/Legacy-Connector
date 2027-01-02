package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * 1.12.2's EntityPlayerSP.respawnPlayer sends PERFORM_RESPAWN. Mods that skip or replace the death screen (Corail Tombstone's skipRespawnScreen,
 * a mod's own screen) call it as their only way back to life.
 */
class RespawnPlayer1122Test {
    static final List<Packet<?>> SENT = new ArrayList<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Made without its constructor: only {@code send} is used. */
    static class Connection extends ClientPacketListener {
        Connection() {
            super(null, null, null);
        }

        @Override
        public void send(Packet<?> packet) {
            SENT.add(packet);
        }
    }

    @Test
    void theLocalPlayerAsksTheServerForARespawn() throws ReflectiveOperationException {
        var local = Allocated.of(LocalPlayer.class);
        Allocated.set(local, LocalPlayer.class, "connection", Allocated.of(Connection.class));
        EntityPlayer legacy = Allocated.of(EntityPlayerSP.class);
        Allocated.set(legacy, Entity.class, "mcc$entity", local);
        SENT.clear();
        legacy.respawnPlayer();
        assertEquals(1, SENT.size(), "packets sent");
        assertEquals(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN, assertInstanceOf(ServerboundClientCommandPacket.class, SENT.get(0)).getAction());
    }
}
