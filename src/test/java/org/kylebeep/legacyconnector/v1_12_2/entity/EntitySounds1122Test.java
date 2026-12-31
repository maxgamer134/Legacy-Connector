package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2, {@code World.playSound(player, x, y, z, ...)}: an event for every sound at a place, its entity the player who is left out. */
class EntitySounds1122Test {
    public static class Ears {
        final List<String> heard = new ArrayList<>();
        boolean refuse;

        @SubscribeEvent
        public void hear(PlaySoundAtEntityEvent event) {
            heard.add((event.getEntity() == null ? "nobody" : "somebody") + " " + event.getSound().getSoundName() + " " + event.getCategory());
            event.setVolume(0.25F);
            event.setCategory(SoundCategory.WEATHER);
            if (refuse) event.setSound(null);
        }
    }

    private final Ears ears = new Ears();

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @BeforeEach
    void listen() {
        MinecraftForge.EVENT_BUS.register(ears);
    }

    @AfterEach
    void stop() {
        MinecraftForge.EVENT_BUS.unregister(ears);
    }

    private static PlayLevelSoundEvent.AtPosition played() {
        return new PlayLevelSoundEvent.AtPosition(null, Vec3.ZERO, Holder.direct(SoundEvents.STONE_PLACE), SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    @Test
    void everySoundAtAPlaceIsAskedAndTheAnswersCount() {
        var sound = played();
        EntitySounds1122.LANE.ask(null, null, sound);
        assertEquals(List.of("nobody minecraft:block.stone.place BLOCKS"), ears.heard);
        assertEquals(0.25F, sound.getNewVolume());
        assertEquals(SoundSource.WEATHER, sound.getSource());
        assertEquals(SoundEvents.STONE_PLACE, sound.getSound().value());
    }

    /** 1.12.2's {@code WorldClient.playSound(player, ...)} posts nothing and tells nobody. */
    @Test
    void aClientAsksAndTellsNobody() throws Exception {
        var level = org.kylebeep.legacyconnector.AClientLevel.of();
        EntitySounds1122.LANE.ask(null, null, new PlayLevelSoundEvent.AtPosition(level, Vec3.ZERO, Holder.direct(SoundEvents.STONE_PLACE), SoundSource.BLOCKS, 1.0F, 1.0F));
        var world = new legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient((net.minecraft.world.level.Level) null);
        var told = new ArrayList<String>();
        world.addEventListener((legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener.class}, (p, m, a) -> {
                    if (m.getName().equals("equals")) return p == a[0];
                    if (m.getName().equals("hashCode")) return 1;
                    told.add(m.getName());
                    return null;
                }));
        world.playSound(null, 1.0D, 2.0D, 3.0D, Sounds1122.legacy(SoundEvents.STONE_PLACE), SoundCategory.BLOCKS, 1.0F, 1.0F);
        assertEquals(List.of(), ears.heard);
        assertEquals(List.of(), told);
        assertTrue(EntitySounds1122.quiet(level));
        org.junit.jupiter.api.Assertions.assertFalse(EntitySounds1122.quiet(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withServer()), "the server's");
    }

    @Test
    void noSoundLeftIsSilence() {
        ears.refuse = true;
        var sound = played();
        EntitySounds1122.LANE.ask(null, null, sound);
        assertTrue(sound.isCanceled());
    }
}
