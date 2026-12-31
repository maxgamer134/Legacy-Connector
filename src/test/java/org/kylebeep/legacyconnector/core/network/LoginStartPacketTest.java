package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.GameProfileCompat;
import org.kylebeep.legacyconnector.compat.jdk.LibraryCompat;

/** The first login packet carries the name only: both versions read it, though today's profile must have an id. */
class LoginStartPacketTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void of1710() throws Exception {
        var data = new legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer(Unpooled.buffer());
        data.writeStringToBuffer("Ann");
        var packet = new legacyconnector.v1_7_10.net.minecraft.network.login.client.C00PacketLoginStart();
        packet.readPacketData(data);
        assertEquals("Ann", packet.getProfile().getName());
        assertNull(GameProfileCompat.getId(packet.getProfile()), "what a mod's getId() is answered");
        assertFalse(LibraryCompat.isComplete(packet.getProfile()));
        var again = new legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer(Unpooled.buffer());
        packet.writePacketData(again);
        assertEquals("Ann", again.readStringFromBuffer(16));
    }

    @Test
    void of1122() throws Exception {
        var data = new legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer(Unpooled.buffer());
        data.writeString("Ann");
        var packet = new legacyconnector.v1_12_2.net.minecraft.network.login.client.CPacketLoginStart();
        packet.readPacketData(data);
        assertEquals("Ann", packet.getProfile().getName());
        assertNull(GameProfileCompat.getId(packet.getProfile()), "what a mod's getId() is answered");
        assertFalse(LibraryCompat.isComplete(packet.getProfile()));
    }

    /** 1.5.2's head with an owner's name. */
    @Test
    void aHeadsOwnerByName() {
        var skull = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull();
        legacyconnector.v1_6_4.forward.Forward152Calls.setSkullType(skull, 3, "Ann");
        assertEquals("Ann", skull.func_152108_a().getName());
        assertNull(GameProfileCompat.getId(skull.func_152108_a()));
    }

    @Test
    void anIdOfZerosIsAnId() {
        UUID zeros = new UUID(0, 0);
        var profile = new GameProfile(zeros, "Ann");
        assertEquals(zeros, GameProfileCompat.getId(profile));
        assertTrue(LibraryCompat.isComplete(profile));
    }
}
