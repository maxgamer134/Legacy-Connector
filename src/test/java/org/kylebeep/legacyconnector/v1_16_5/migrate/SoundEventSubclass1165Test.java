package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import org.junit.jupiter.api.Test;

/**
 * A mod's own SoundEvent subclass (Astral Sorcery 1.16's {@code CategorizedSoundEvent}): its translated super call is the constructor the vanilla
 * factories use, which the layer's access transformer opens (this class compiles against the transformed game only when it is open). The object is a
 * SoundEvent with the range of the factory it stands for.
 */
class SoundEventSubclass1165Test {
    static final class Categorized extends SoundEvent {
        final String category;

        Categorized(Identifier location, String category) {
            super(location, 16.0F, false);   // what the forward/1.19.2 row makes of super(location)
            this.category = category;
        }
    }

    @Test
    void aSubclassIsAVariableRangeSoundEvent() {
        Identifier id = Identifier.fromNamespaceAndPath("astralsorcery", "attunement");
        Categorized e = new Categorized(id, "blocks");
        SoundEvent plain = SoundEvent.createVariableRangeEvent(id);
        assertEquals(id, e.getLocation());
        assertEquals(plain.getRange(1.0F), e.getRange(1.0F));
        assertEquals(plain.getRange(2.0F), e.getRange(2.0F));
        assertEquals("blocks", e.category);
    }
}
