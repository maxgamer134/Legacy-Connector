package legacyconnector.v1_12_2.net.minecraftforge.client.event.sound;

/** A sound manager was made: mods register their codecs here. */
public class SoundSetupEvent extends SoundEvent {
    public SoundSetupEvent(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager manager) {
        super(manager);
    }
}
