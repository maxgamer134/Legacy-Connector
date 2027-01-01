package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** 1.8.9's three {@code playSound(name, volume, pitch)}: {@code Entity}'s, {@code EntityPlayer}'s and {@code EntityPlayerSP}'s. */
class OwnSounds189Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
    }

    private static final class Noted extends WorldClient {
        final List<String> calls = new ArrayList<>();

        Noted() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override
        public void playSound(double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch, boolean distanceDelay) {
            calls.add("here " + volume);
        }

        @Override
        public void playSoundToNearExcept(EntityPlayer player, String name, float volume, float pitch) {
            calls.add("all but the player " + volume);
        }

        @Override
        public void mcc$playSound(Entity of, EntityPlayer player, double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch) {
            calls.add((player == null ? "all " : "all but one ") + volume);
        }
    }

    @Test
    void eachPlaysItsOwnWay() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        var player = EntityBridge1122.wrap(AServerPlayer.of(level, net.minecraft.world.level.GameType.SURVIVAL));
        var cow = new Cow(EntityType.COW, level);
        var world = new Noted();
        Redirects189.playSound(world, player, true, "random.click", 0.25F, 1.0F);
        Redirects189.playSound(world, player, false, "random.click", 0.5F, 1.0F);
        Redirects189.playSound(world, EntityBridge1122.wrap(cow), false, "random.click", 0.75F, 1.0F);
        cow.setSilent(true);
        Redirects189.playSound(world, EntityBridge1122.wrap(cow), false, "random.click", 1.0F, 1.0F);
        assertEquals(List.of("here 0.25", "all but the player 0.5", "all 0.75"), world.calls);
    }
}
