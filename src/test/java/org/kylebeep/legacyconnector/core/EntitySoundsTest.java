package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

class EntitySoundsTest {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @AfterEach
    void none() {
        EntitySounds.clear();
    }

    private static PlayLevelSoundEvent.AtPosition sound() {
        return new PlayLevelSoundEvent.AtPosition(null, Vec3.ZERO, Holder.direct(SoundEvents.COW_AMBIENT), SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    @Test
    void theEntityIsNamedForItsOwnSoundOnly() throws ReflectiveOperationException {
        Entity cow = EntityType.COW.create(BlocksLevel.of(java.util.Map.of()).withWorldData());
        List<Entity> heard = new ArrayList<>();
        EntitySounds.add((from, except, event) -> {
            heard.add(from);
            if (from != null) EntitySounds.ask(sound(), null); // a handler that plays another sound
        });
        EntitySounds.from(cow, () -> EntitySounds.ask(sound(), null));
        EntitySounds.ask(sound(), null);
        assertEquals(java.util.Arrays.asList(cow, null, null), heard);
    }

    @Test
    void modsThatWereAskedAreNotAskedAgain() {
        List<String> heard = new ArrayList<>();
        EntitySounds.Lane first = (from, except, event) -> heard.add("first");
        EntitySounds.add(first);
        EntitySounds.add(first);
        EntitySounds.add((from, except, event) -> heard.add("second"));
        EntitySounds.told(first, () -> EntitySounds.ask(sound(), null));
        assertEquals(List.of("second"), heard);
        EntitySounds.ask(sound(), null);
        assertEquals(List.of("second", "first", "second"), heard);
    }

    @Test
    void aSoundOneVersionRefusesIsNotOfferedToTheNext() {
        List<String> heard = new ArrayList<>();
        EntitySounds.add((from, except, event) -> event.setCanceled(true));
        EntitySounds.add((from, except, event) -> heard.add("second"));
        EntitySounds.ask(sound(), null);
        assertEquals(List.of(), heard);
    }
}
