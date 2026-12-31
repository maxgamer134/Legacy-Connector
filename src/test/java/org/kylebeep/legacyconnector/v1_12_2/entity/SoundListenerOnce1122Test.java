package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The listener itself: a sound at an entity that the 1.12.2 handlers were already told of is not told again by the modern event. */
class SoundListenerOnce1122Test {
    public static class Ears {
        final List<String> heard = new ArrayList<>();

        @SubscribeEvent
        public void hear(PlaySoundAtEntityEvent event) {
            heard.add(event.getSound().getSoundName().toString());
        }
    }

    @Test
    void aSoundToldBeforeIsNotToldAgain() throws ReflectiveOperationException {
        GameForTests.living();
        IEventBus game = BusBuilder.builder().build();
        var listeners = ForgeEvents1122.class.getDeclaredMethod("registerEntityEvents", IEventBus.class);
        listeners.setAccessible(true);
        listeners.invoke(null, game);
        var cow = EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData());
        var sound = SoundEvents.STONE_PLACE;
        var ears = new Ears();
        MinecraftForge.EVENT_BUS.register(ears);
        try {
            game.post(played(cow, sound));
            assertEquals(List.of("minecraft:block.stone.place"), ears.heard, "a sound of the game is told");
            ForgeEvents1122.mcc$soundTold(cow, sound, () -> game.post(played(cow, sound)));
            assertEquals(1, ears.heard.size(), "the sound handed over was told already");
            game.post(played(cow, sound));
            assertEquals(2, ears.heard.size(), "the next one is told");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(ears);
        }
    }

    private static PlayLevelSoundEvent.AtEntity played(net.minecraft.world.entity.Entity at, net.minecraft.sounds.SoundEvent sound) {
        return new PlayLevelSoundEvent.AtEntity(at, Holder.direct(sound), SoundSource.BLOCKS, 1.0F, 1.0F);
    }
}
