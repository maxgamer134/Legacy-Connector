package legacyconnector.v1_12_2.net.minecraft.client.audio;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;

/**
 * 1.12's background music ({@code Minecraft.getMusicTicker()}). The game's music manager plays the normal music; {@link #playMusic} plays
 * a piece through the sound handler instead (stopping the game's music), and a mod that installs its own ticker gets it updated every
 * client tick while the game's music is held back (see {@code LegacyMusic1122}).
 */
public class MusicTicker implements legacyconnector.v1_12_2.net.minecraft.util.ITickable {
    private final Random rand = new Random();
    private final Minecraft mc;
    private ISound currentMusic;
    private int timeUntilNextMusic = 100;

    public MusicTicker(Minecraft mc) {
        this.mc = mc;
    }

    /** 1.12's music loop: keeps the music of {@code mc.getAmbientMusicType()} playing with its pauses in between. */
    public void update() {
        MusicType type = mc.getAmbientMusicType();
        if (currentMusic != null) {
            if (!type.getMusicLocation().getSoundName().equals(currentMusic.getSoundLocation())) {
                mc.getSoundHandler().stopSound(currentMusic);
                timeUntilNextMusic = range(0, type.getMinDelay() / 2);
            }
            if (!mc.getSoundHandler().isSoundPlaying(currentMusic)) {
                currentMusic = null;
                timeUntilNextMusic = Math.min(range(type.getMinDelay(), type.getMaxDelay()), timeUntilNextMusic);
            }
        }
        timeUntilNextMusic = Math.min(timeUntilNextMusic, type.getMaxDelay());
        if (currentMusic == null && timeUntilNextMusic-- <= 0) playMusic(type);
    }

    private int range(int min, int max) {
        return min >= max ? min : min + rand.nextInt(max - min + 1);
    }

    private boolean leftToGame;

    /**
     * Whether a mod's ticker last asked for the music 1.12.2 itself played in one of the game's dimensions. The game chooses that by biome now, so its own
     * music manager plays there and the ticker is only heard where it wants something else.
     */
    public final boolean mcc$leavesToGame() {
        return leftToGame && currentMusic == null;
    }

    /** Notes what a mod's ticker asks for; true when the game plays it. */
    final boolean mcc$leave(MusicType wanted, MusicType stock, boolean gamesDimension) {
        leftToGame = gamesDimension && wanted == stock;
        if (leftToGame) timeUntilNextMusic = 0;
        return leftToGame;
    }

    /** Plays the type's music now (the game's own music stops). */
    public void playMusic(MusicType type) {
        if (getClass() != MusicTicker.class && mc.mcc$replacedMusicTicker() == this
                && mcc$leave(type, mc.getAmbientMusicType(), org.kylebeep.legacyconnector.v1_12_2.client.Minecraft1122.inGamesDimension())) return;
        try {
            net.minecraft.client.Minecraft.getInstance().getMusicManager().stopPlaying();
        } catch (RuntimeException | LinkageError e) {
            // no music manager yet
        }
        currentMusic = PositionedSoundRecord.getMusicRecord(type.getMusicLocation());
        mc.getSoundHandler().playSound(currentMusic);
        timeUntilNextMusic = Integer.MAX_VALUE;
    }

    public void stopMusic() {
        if (currentMusic != null) {
            mc.getSoundHandler().stopSound(currentMusic);
            currentMusic = null;
            timeUntilNextMusic = 0;
        }
    }

    /** Music situations; {@code EnumHelperClient.addMusicType} adds some. */
    public enum MusicType {
        MENU(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.MUSIC_MENU, 20, 600),
        GAME(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.MUSIC_GAME, 12000, 24000),
        CREATIVE(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.MUSIC_CREATIVE, 1200, 3600),
        CREDITS(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.MUSIC_CREDITS,
                0, 0),
        NETHER(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.MUSIC_NETHER, 1200, 3600),
        END_BOSS(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.MUSIC_DRAGON, 0, 0),
        END(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.MUSIC_END, 6000, 24000);

        private final SoundEvent musicLocation;
        private final int minDelay;
        private final int maxDelay;

        MusicType(SoundEvent musicLocation, int minDelay, int maxDelay) {
            this.musicLocation = musicLocation;
            this.minDelay = minDelay;
            this.maxDelay = maxDelay;
        }

        public SoundEvent getMusicLocation() {
            return musicLocation;
        }

        public int getMinDelay() {
            return minDelay;
        }

        public int getMaxDelay() {
            return maxDelay;
        }
    }
}
