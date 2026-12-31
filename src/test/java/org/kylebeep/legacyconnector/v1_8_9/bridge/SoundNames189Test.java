package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** 1.8 sound event names to 1.9-1.12's (SoundNames189 and the generated sounds-189.tsv). */
class SoundNames189Test {
    @Test void theFuseSoundOfTntIsTheModernOne() {
        // TooMuchTNT (#712): world.playSoundAtEntity(entity, "game.tnt.primed", 1, 1) when a TNT is lit
        assertEquals("entity.tnt.primed", SoundNames189.modern("game.tnt.primed"));
        assertEquals("entity.tnt.primed", SoundNames189.modern("minecraft:game.tnt.primed"));
        assertEquals("entity.creeper.primed", SoundNames189.modern("creeper.primed"));
    }

    @Test void theGeneratedTableCoversTheOneOneEightSoundsJson() {
        assertTrue(SoundNames189.table().size() >= 230, "rows: " + SoundNames189.table().size());
        assertEquals("entity.player.hurt", SoundNames189.modern("game.player.hurt"));
        assertEquals("entity.hostile.death", SoundNames189.modern("game.hostile.die"));
        assertEquals("block.stone.break", SoundNames189.modern("dig.stone"));
        assertEquals("entity.zombie.break_door_wood", SoundNames189.modern("mob.zombie.woodbreak"));
    }

    @Test void handWrittenNamesWin() {
        assertEquals("entity.generic.explode", SoundNames189.modern("random.explode"));
        assertEquals("entity.bobber.splash", SoundNames189.modern("random.splash")); // the recording 1.8 played, random/splash
    }

    @Test void otherNamesAreUsedAsGiven() {
        assertEquals("mymod:boom", SoundNames189.modern("mymod:boom"));
        assertEquals("entity.tnt.primed", SoundNames189.modern("entity.tnt.primed"));
    }
}
