package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RecordingPlayer;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** An old mod reads and writes the name of the parrot on a player's shoulder as plain text. */
class ShoulderName1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theNameHasNoQuotes() throws ReflectiveOperationException {
        var player = RecordingPlayer.in(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.phys.Vec3.ZERO);
        player.left.putString("id", "minecraft:parrot");
        player.left.putString("CustomName", "\"Polly\"");
        var old = (EntityPlayer) EntityBridge1122.wrap(player);
        var tag = old.getLeftShoulderEntity();
        assertEquals("Polly", tag.getString("CustomName"));
        tag.setString("CustomName", "Jack");
        old.setLeftShoulderEntity(tag);
        assertEquals("\"Jack\"", player.left.getString("CustomName"));
    }
}
