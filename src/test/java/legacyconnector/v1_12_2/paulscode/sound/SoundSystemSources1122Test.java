package legacyconnector.v1_12_2.paulscode.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What paulscode's sound system does to its named sources; the engine is stood in for by one that only takes notes. */
class SoundSystemSources1122Test {
    private static final String NAME = "answers-source";

    /** Notes every play and stop; a source plays from one until the other. */
    private static final class Engine implements Library.Backend {
        final List<Source> plays = new ArrayList<>();
        final List<Source> stops = new ArrayList<>();
        final List<Source> running = new ArrayList<>();

        @Override public void play(Source source) {
            plays.add(source);
            running.add(source);
        }

        @Override public void stop(Source source) {
            stops.add(source);
            running.remove(source);
        }

        @Override public boolean playing(Source source) {
            return running.contains(source);
        }

        @Override public ListenerData listener() {
            return null;
        }
    }

    private SoundSystem system;
    private Engine engine;
    private Library.Backend before;
    private URL url;

    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    @BeforeEach
    void open() throws Exception {
        system = new SoundSystem();
        before = Library.mcc$backend();
        engine = new Engine();
        Library.mcc$setBackend(engine);
        url = new URL("file:/no/such/sound.ogg");
    }

    @AfterEach
    void close() {
        system.removeSource(NAME);
        Library.mcc$setBackend(before);
    }

    private Source source() {
        Source source = system.soundLibrary.getSource(NAME);
        assertNotNull(source);
        return source;
    }

    @Test
    void newSourceAddsANormalSourceWithItsValues() {
        system.newSource(true, NAME, url, "sound.ogg", true, 1.0F, 2.0F, 3.0F, 2, 24.0F);
        Source s = source();
        assertTrue(s.priority);
        assertFalse(s.toStream);
        assertTrue(s.toLoop);
        assertEquals("sound.ogg", s.filenameURL.getFilename());
        assertEquals(1.0F, s.position.x);
        assertEquals(2.0F, s.position.y);
        assertEquals(3.0F, s.position.z);
        assertEquals(2, s.attModel);
        assertEquals(24.0F, s.distOrRoll);
        assertTrue(engine.plays.isEmpty(), "a new source does not play by itself");
    }

    @Test
    void newStreamingSourceAddsAStreamedSource() {
        system.newStreamingSource(false, NAME, url, "music.ogg", false, 4.0F, 5.0F, 6.0F, 1, 0.5F);
        Source s = source();
        assertFalse(s.priority);
        assertTrue(s.toStream);
        assertFalse(s.toLoop);
        assertEquals("music.ogg", s.filenameURL.getFilename());
        assertEquals(6.0F, s.position.z);
        assertEquals(1, s.attModel);
        assertEquals(0.5F, s.distOrRoll);
    }

    /** The source's own volume, and 0 for a name there is no source of. */
    @Test
    void getVolumeAnswersTheSourcesVolume() {
        system.newSource(false, NAME, url, "sound.ogg", false, 0, 0, 0, 0, 0);
        assertEquals(1.0F, system.getVolume(NAME));
        system.setVolume(NAME, 0.25F);
        assertEquals(0.25F, system.getVolume(NAME));
        assertEquals(0.0F, system.getVolume("answers-no-such-source"));
    }

    /** paulscode holds the pitch between 0.5 and 2. */
    @Test
    void setPitchIsHeldInRange() {
        system.newSource(false, NAME, url, "sound.ogg", false, 0, 0, 0, 0, 0);
        system.setPitch(NAME, 1.5F);
        assertEquals(1.5F, source().getPitch());
        system.setPitch(NAME, 9.0F);
        assertEquals(2.0F, source().getPitch());
        system.setPitch(NAME, 0.1F);
        assertEquals(0.5F, source().getPitch());
    }

    @Test
    void pauseMarksTheSourcePausedAndSilencesIt() {
        system.newSource(false, NAME, url, "sound.ogg", true, 0, 0, 0, 0, 0);
        system.play(NAME);
        assertTrue(engine.playing(source()));
        system.pause(NAME);
        assertTrue(source().paused());
        assertFalse(engine.playing(source()));
    }

    /** A culled source is inactive and silent: playing it does nothing until it is activated. */
    @Test
    void cullSilencesAndStopsFurtherPlays() {
        system.newSource(false, NAME, url, "sound.ogg", false, 0, 0, 0, 0, 0);
        system.play(NAME);
        system.cull(NAME);
        assertFalse(source().active());
        assertFalse(engine.playing(source()));
        system.play(NAME);
        assertFalse(engine.playing(source()));
    }

    @Test
    void activateMakesACulledSourcePlayable() {
        system.newSource(false, NAME, url, "sound.ogg", false, 0, 0, 0, 0, 0);
        system.cull(NAME);
        system.activate(NAME);
        assertTrue(source().active());
        system.play(NAME);
        assertTrue(engine.playing(source()));
    }

    /** paulscode's Source.cull marks a looping source that was playing as "to play", and Library.activate plays it again. */
    @Test
    void aLoopThatWasCulledWhilePlayingIsMarkedToPlay() {
        system.newSource(false, NAME, url, "sound.ogg", true, 0, 0, 0, 0, 0);
        system.play(NAME);
        system.cull(NAME);
        assertTrue(source().toPlay);
    }

    @Test
    void activatingACulledLoopPlaysItAgain() {
        system.newSource(false, NAME, url, "sound.ogg", true, 0, 0, 0, 0, 0);
        system.play(NAME);
        system.cull(NAME);
        system.activate(NAME);
        assertTrue(engine.playing(source()), "the loop resumes without another play call");
    }

    /** paulscode's Source.stop and Source.pause take the mark back. */
    @Test
    void aCulledLoopThatWasStoppedOrPausedStaysSilent() {
        for (boolean pause : new boolean[] {false, true}) {
            system.newSource(false, NAME, url, "sound.ogg", true, 0, 0, 0, 0, 0);
            system.play(NAME);
            system.cull(NAME);
            assertTrue(source().toPlay);
            if (pause) source().pause();
            else source().stop();
            assertFalse(source().toPlay);
            system.activate(NAME);
            assertFalse(engine.playing(source()), pause ? "paused" : "stopped");
            system.removeSource(NAME);
        }
    }

    /** Library.play does nothing at all with a source that is not active: the loop is not started later either. */
    @Test
    void aLoopPlayedWhileCulledStaysSilent() {
        system.newSource(false, NAME, url, "sound.ogg", true, 0, 0, 0, 0, 0);
        system.cull(NAME);
        system.play(NAME);
        assertFalse(source().toPlay);
        system.activate(NAME);
        assertFalse(engine.playing(source()));
    }
}
