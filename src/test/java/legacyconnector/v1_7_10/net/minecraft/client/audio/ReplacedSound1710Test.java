package legacyconnector.v1_7_10.net.minecraft.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A PlaySoundEvent17 handler that answers with its own sound of the name it heard means the sound it heard, not another of that old name. */
class ReplacedSound1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aWrappedIronDoorStaysAnIronDoor() {
        SoundInstance told = new SimpleSoundInstance(net.minecraft.resources.ResourceLocation.parse("block.iron_door.close"), SoundSource.BLOCKS, 1.0F, 1.0F,
                RandomSource.create(1L), false, 0, SoundInstance.Attenuation.LINEAR, 1.5D, 64.0D, -2.5D, false);
        ISound heard = SoundHandler.INSTANCE.mcc$legacy(told);
        assertEquals("random.door_close", heard.getPositionedSoundLocation().getResourcePath());
        var quieter = new PositionedSoundRecord(heard.getPositionedSoundLocation(), 0.2F, 1.0F, 1.5F, 64.0F, -2.5F);
        assertEquals("minecraft:block.iron_door.close", String.valueOf(SoundHandler.mcc$meant(quieter, heard, told)));
        var other = new PositionedSoundRecord(new ResourceLocation("mob.pig.say"), 0.2F, 1.0F, 1.5F, 64.0F, -2.5F);
        assertNull(SoundHandler.mcc$meant(other, heard, told));
        assertNull(SoundHandler.mcc$meant(quieter, other, told), "a mod's own sound was told of");
    }

    /** 1.7.10's sound answers with what it was asked to play at, its recording's own volume and pitch come on top once (SoundManager.playSound). */
    @Test
    void theRecordingsOwnVolumeAndPitchAreNotToldOf() {
        var place = net.minecraft.resources.ResourceLocation.parse("block.grass.step");
        SoundInstance told = new SimpleSoundInstance(place, SoundSource.BLOCKS, 0.6F, 1.2F, RandomSource.create(1L), false, 0,
                SoundInstance.Attenuation.LINEAR, 1.5D, 64.0D, -2.5D, false) {
            {
                sound = new net.minecraft.client.resources.sounds.Sound(place, net.minecraft.util.valueproviders.ConstantFloat.of(0.5F),
                        net.minecraft.util.valueproviders.ConstantFloat.of(0.8F), 1, net.minecraft.client.resources.sounds.Sound.Type.FILE, false, false, 16);
            }
        };
        assertEquals(0.96F, told.getPitch(), 1.0E-6F, "today's sound answers with both");
        ISound heard = SoundHandler.INSTANCE.mcc$legacy(told);
        assertEquals(0.6F, heard.getVolume(), 1.0E-6F);
        assertEquals(1.2F, heard.getPitch(), 1.0E-6F);
    }
}
