package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.junit.jupiter.api.Test;

/** Forge 36's sound event for a sound without an entity (#659: a voice line played at a position): posted and returned, as Forge 36 did, not a crash. */
class PlaySoundAtEntity1165Test {
    @Test
    void aSoundWithoutAnEntity() {
        SoundEvent sound = SoundEvent.createVariableRangeEvent(Identifier.parse("m:voice"));
        PlaySoundAtEntity1165 event = Events1165.onPlaySoundAtEntity(null, sound, SoundSource.VOICE, 0.5F, 1.25F);
        assertNull(event.getEntity());
        assertSame(sound, event.getSound());
        assertEquals(SoundSource.VOICE, event.getCategory());
        assertEquals(0.5F, event.getVolume());
        assertEquals(1.25F, event.getPitch());
        assertFalse(event.isCanceled());
    }
}
