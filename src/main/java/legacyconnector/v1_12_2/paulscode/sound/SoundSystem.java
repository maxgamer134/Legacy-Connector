package legacyconnector.v1_12_2.paulscode.sound;

import java.net.URL;

/**
 * 1.12's paulscode sound system as mods drive it by source name: the type of {@code SoundManager.sndSystem} (its
 * {@code SoundSystemStarterThread} extends this, as in 1.12), which mods take by reflection and cast to this class. Every call goes to
 * {@link #soundLibrary}, the library whose source table mods also reach by reflection; its sources play on the game's engine. Commands run at
 * once (paulscode queued them for its command thread).
 */
public class SoundSystem {
    /** paulscode's generator; mods test it for null to see whether the sound system is still alive. */
    public java.util.Random randomNumberGenerator = new java.util.Random();
    protected SoundSystemLogger logger = SoundSystemConfig.getLogger();
    /** The library (an OpenAL library, as in 1.12); mods read it by reflection or an accessor mixin. */
    protected Library soundLibrary = newLibrary();
    protected java.util.List<CommandObject> commandQueue = new java.util.ArrayList<>();
    protected String className = "SoundSystem";
    private static int quickPlayCount;
    private boolean initialized = true;

    public SoundSystem() {
        installBackend();
    }

    public SoundSystem(Class libraryClass) {
        this();
    }

    private static Library newLibrary() {
        try {
            return new legacyconnector.v1_12_2.paulscode.sound.libraries.LibraryLWJGLOpenAL();
        } catch (SoundSystemException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The client plays sources on the game's engine; a server has no engine and stays silent. */
    private static void installBackend() {
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return;
        try {
            Class.forName("org.kylebeep.legacyconnector.v1_12_2.client.LegacySoundSystem1122", true, SoundSystem.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            SoundSystemConfig.getLogger().errorMessage("SoundSystem", "No sound engine for legacy sources: " + e, 0);
        }
    }

    private static URL resource(String filename) {
        return filename == null ? null : new FilenameURL(filename).getURL();
    }

    protected void linkDefaultLibrariesAndCodecs() {
    }

    protected void init(Class libraryClass) {
    }

    public void cleanup() {
        soundLibrary.cleanup();
    }

    public void interruptCommandThread() {
    }

    public void loadSound(String filename) {
        soundLibrary.loadSound(new FilenameURL(filename));
    }

    public void loadSound(URL url, String identifier) {
        soundLibrary.loadSound(new FilenameURL(url, identifier));
    }

    public void loadSound(byte[] data, javax.sound.sampled.AudioFormat format, String identifier) {
        soundLibrary.loadSound(new SoundBuffer(data, format), identifier);
    }

    public void unloadSound(String filename) {
        soundLibrary.unloadSound(filename);
    }

    public void queueSound(String sourcename, String filename) {
        soundLibrary.queueSound(sourcename, new FilenameURL(filename));
    }

    public void queueSound(String sourcename, URL url, String identifier) {
        soundLibrary.queueSound(sourcename, new FilenameURL(url, identifier));
    }

    public void dequeueSound(String sourcename, String filename) {
        soundLibrary.dequeueSound(sourcename, filename);
    }

    public void fadeOut(String sourcename, String filename, long milis) {
        soundLibrary.fadeOut(sourcename, filename == null ? null : new FilenameURL(filename), milis);
    }

    public void fadeOut(String sourcename, URL url, String identifier, long milis) {
        soundLibrary.fadeOut(sourcename, url == null ? null : new FilenameURL(url, identifier), milis);
    }

    public void fadeOutIn(String sourcename, String filename, long milisOut, long milisIn) {
        soundLibrary.fadeOutIn(sourcename, new FilenameURL(filename), milisOut, milisIn);
    }

    public void fadeOutIn(String sourcename, URL url, String identifier, long milisOut, long milisIn) {
        soundLibrary.fadeOutIn(sourcename, new FilenameURL(url, identifier), milisOut, milisIn);
    }

    public void checkFadeVolumes() {
    }

    public void backgroundMusic(String sourcename, String filename, boolean toLoop) {
        backgroundMusic(sourcename, resource(filename), filename, toLoop);
    }

    public void backgroundMusic(String sourcename, URL url, String identifier, boolean toLoop) {
        soundLibrary.newSource(true, true, toLoop, sourcename, new FilenameURL(url, identifier), 0, 0, 0, SoundSystemConfig.ATTENUATION_NONE, 0);
        soundLibrary.setTemporary(sourcename, false);
        soundLibrary.play(sourcename);
    }

    public void newSource(boolean priority, String sourcename, URL url, String identifier, boolean toLoop, float x, float y, float z, int attModel,
            float distOrRoll) {
        soundLibrary.newSource(priority, false, toLoop, sourcename, new FilenameURL(url, identifier), x, y, z, attModel, distOrRoll);
    }

    public void newSource(boolean priority, String sourcename, String filename, boolean toLoop, float x, float y, float z, int attModel, float distOrRoll) {
        newSource(priority, sourcename, resource(filename), filename, toLoop, x, y, z, attModel, distOrRoll);
    }

    public void newStreamingSource(boolean priority, String sourcename, URL url, String identifier, boolean toLoop, float x, float y, float z,
            int attModel, float distOrRoll) {
        soundLibrary.newSource(priority, true, toLoop, sourcename, new FilenameURL(url, identifier), x, y, z, attModel, distOrRoll);
    }

    public void newStreamingSource(boolean priority, String sourcename, String filename, boolean toLoop, float x, float y, float z, int attModel,
            float distOrRoll) {
        newStreamingSource(priority, sourcename, resource(filename), filename, toLoop, x, y, z, attModel, distOrRoll);
    }

    public void rawDataStream(javax.sound.sampled.AudioFormat format, boolean priority, String sourcename, float x, float y, float z, int attModel,
            float distOrRoll) {
        soundLibrary.rawDataStream(format, priority, sourcename, x, y, z, attModel, distOrRoll);
    }

    /** Plays a file on a temporary source; its name, so it can be changed while it plays. */
    public String quickPlay(boolean priority, URL url, String identifier, boolean toLoop, float x, float y, float z, int attModel, float distOrRoll) {
        return quick(priority, false, url, identifier, toLoop, x, y, z, attModel, distOrRoll);
    }

    public String quickPlay(boolean priority, String filename, boolean toLoop, float x, float y, float z, int attModel, float distOrRoll) {
        return quickPlay(priority, resource(filename), filename, toLoop, x, y, z, attModel, distOrRoll);
    }

    public String quickStream(boolean priority, URL url, String identifier, boolean toLoop, float x, float y, float z, int attModel, float distOrRoll) {
        return quick(priority, true, url, identifier, toLoop, x, y, z, attModel, distOrRoll);
    }

    public String quickStream(boolean priority, String filename, boolean toLoop, float x, float y, float z, int attModel, float distOrRoll) {
        return quickStream(priority, resource(filename), filename, toLoop, x, y, z, attModel, distOrRoll);
    }

    private String quick(boolean priority, boolean stream, URL url, String identifier, boolean toLoop, float x, float y, float z, int attModel,
            float distOrRoll) {
        if (url == null) return null;
        soundLibrary.removeTemporarySources();
        String name;
        synchronized (SoundSystem.class) {
            name = "Source_" + quickPlayCount++;
        }
        soundLibrary.quickPlay(priority, stream, toLoop, name, new FilenameURL(url, identifier), x, y, z, attModel, distOrRoll, true);
        return name;
    }

    public void setPosition(String sourcename, float x, float y, float z) {
        soundLibrary.setPosition(sourcename, x, y, z);
    }

    public void setVolume(String sourcename, float value) {
        soundLibrary.setVolume(sourcename, value);
    }

    public float getVolume(String sourcename) {
        return soundLibrary.getVolume(sourcename);
    }

    public void setPitch(String sourcename, float value) {
        soundLibrary.setPitch(sourcename, value);
    }

    public float getPitch(String sourcename) {
        return soundLibrary.getPitch(sourcename);
    }

    public void setPriority(String sourcename, boolean pri) {
        soundLibrary.setPriority(sourcename, pri);
    }

    public void setLooping(String sourcename, boolean lp) {
        soundLibrary.setLooping(sourcename, lp);
    }

    public void setAttenuation(String sourcename, int model) {
        soundLibrary.setAttenuation(sourcename, model);
    }

    public void setDistOrRoll(String sourcename, float dr) {
        soundLibrary.setDistOrRoll(sourcename, dr);
    }

    public void changeDopplerFactor(float dopplerFactor) {
        SoundSystemConfig.setDopplerFactor(dopplerFactor);
    }

    public void changeDopplerVelocity(float dopplerVelocity) {
        SoundSystemConfig.setDopplerVelocity(dopplerVelocity);
    }

    public void setVelocity(String sourcename, float x, float y, float z) {
        soundLibrary.setVelocity(sourcename, x, y, z);
    }

    public void setListenerVelocity(float x, float y, float z) {
        soundLibrary.setListenerVelocity(x, y, z);
    }

    public float millisecondsPlayed(String sourcename) {
        return soundLibrary.millisecondsPlayed(sourcename);
    }

    public void feedRawAudioData(String sourcename, byte[] buffer) {
        soundLibrary.feedRawAudioData(sourcename, buffer);
    }

    public void play(String sourcename) {
        soundLibrary.play(sourcename);
    }

    public void pause(String sourcename) {
        soundLibrary.pause(sourcename);
    }

    public void stop(String sourcename) {
        soundLibrary.stop(sourcename);
    }

    public void rewind(String sourcename) {
        soundLibrary.rewind(sourcename);
    }

    public void flush(String sourcename) {
        soundLibrary.flush(sourcename);
    }

    public void cull(String sourcename) {
        soundLibrary.cull(sourcename);
    }

    public void activate(String sourcename) {
        soundLibrary.activate(sourcename);
    }

    public void setTemporary(String sourcename, boolean temporary) {
        soundLibrary.setTemporary(sourcename, temporary);
    }

    public void removeSource(String sourcename) {
        soundLibrary.removeSource(sourcename);
    }

    public void moveListener(float x, float y, float z) {
        soundLibrary.moveListener(x, y, z);
    }

    public void setListenerPosition(float x, float y, float z) {
        soundLibrary.setListenerPosition(x, y, z);
    }

    public void turnListener(float angle) {
        soundLibrary.turnListener(angle);
    }

    public void setListenerAngle(float angle) {
        soundLibrary.setListenerAngle(angle);
    }

    public void setListenerOrientation(float lookX, float lookY, float lookZ, float upX, float upY, float upZ) {
        soundLibrary.setListenerOrientation(lookX, lookY, lookZ, upX, upY, upZ);
    }

    public void setMasterVolume(float value) {
        soundLibrary.setMasterVolume(value);
    }

    public float getMasterVolume() {
        return SoundSystemConfig.getMasterGain();
    }

    public ListenerData getListenerData() {
        return soundLibrary.getListenerData();
    }

    public boolean switchLibrary(Class libraryClass) {
        return true;
    }

    public boolean newLibrary(Class libraryClass) {
        return true;
    }

    public static Class currentLibrary() {
        return legacyconnector.v1_12_2.paulscode.sound.libraries.LibraryLWJGLOpenAL.class;
    }

    public static boolean initialized() {
        return true;
    }

    public static SoundSystemException getLastException() {
        return null;
    }

    public static void setException(SoundSystemException e) {
    }

    public void removeTemporarySources() {
        soundLibrary.removeTemporarySources();
    }

    public boolean playing(String sourcename) {
        Source s = soundLibrary.getSource(sourcename);
        return s != null && s.playing();
    }

    public boolean playing() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            for (Source s : soundLibrary.getSources().values()) if (s.playing()) return true;
        }
        return false;
    }

    protected void ManageSources() {
    }

    /** Runs a command at once (paulscode's command thread ran the queue); true when it was understood. */
    public boolean CommandQueue(CommandObject c) {
        if (c == null) return false;
        try {
            return run(c);
        } catch (RuntimeException e) {
            logger.printStackTrace(e, 1);
            return false;
        }
    }

    private static String s(CommandObject c, int i) {
        return c.stringArgs != null && c.stringArgs.length > i ? c.stringArgs[i] : null;
    }

    private static float f(CommandObject c, int i) {
        return c.floatArgs != null && c.floatArgs.length > i ? c.floatArgs[i] : 0.0F;
    }

    private static boolean b(CommandObject c, int i) {
        return c.boolArgs != null && c.boolArgs.length > i && c.boolArgs[i];
    }

    private static int n(CommandObject c, int i) {
        return c.intArgs != null && c.intArgs.length > i ? c.intArgs[i] : 0;
    }

    private static long l(CommandObject c, int i) {
        return c.longArgs != null && c.longArgs.length > i ? c.longArgs[i] : 0L;
    }

    private static Object o(CommandObject c, int i) {
        return c.objectArgs != null && c.objectArgs.length > i ? c.objectArgs[i] : null;
    }

    private boolean run(CommandObject c) {
        Library lib = soundLibrary;
        switch (c.Command) {
            case CommandObject.INITIALIZE, CommandObject.NEW_LIBRARY, CommandObject.CHECK_FADE_VOLUMES, CommandObject.CHANGE_DOPPLER_FACTOR,
                    CommandObject.CHANGE_DOPPLER_VELOCITY -> {
                if (c.Command == CommandObject.CHANGE_DOPPLER_FACTOR) SoundSystemConfig.setDopplerFactor(f(c, 0));
                if (c.Command == CommandObject.CHANGE_DOPPLER_VELOCITY) SoundSystemConfig.setDopplerVelocity(f(c, 0));
            }
            case CommandObject.LOAD_SOUND -> {
                if (o(c, 0) instanceof FilenameURL file) lib.loadSound(file);
            }
            case CommandObject.LOAD_DATA -> {
                if (o(c, 0) instanceof SoundBuffer buffer) lib.loadSound(buffer, s(c, 0));
            }
            case CommandObject.UNLOAD_SOUND -> lib.unloadSound(s(c, 0));
            case CommandObject.QUEUE_SOUND -> {
                if (o(c, 0) instanceof FilenameURL file) lib.queueSound(s(c, 0), file);
            }
            case CommandObject.DEQUEUE_SOUND -> lib.dequeueSound(s(c, 0), s(c, 1));
            case CommandObject.FADE_OUT -> lib.fadeOut(s(c, 0), o(c, 0) instanceof FilenameURL file ? file : null, l(c, 0));
            case CommandObject.FADE_OUT_IN -> lib.fadeOutIn(s(c, 0), o(c, 0) instanceof FilenameURL file ? file : null, l(c, 0), l(c, 1));
            case CommandObject.NEW_SOURCE -> lib.newSource(b(c, 0), b(c, 1), b(c, 2), s(c, 0), (FilenameURL) o(c, 0), f(c, 0), f(c, 1), f(c, 2),
                    n(c, 0), f(c, 3));
            case CommandObject.RAW_DATA_STREAM -> lib.rawDataStream((javax.sound.sampled.AudioFormat) o(c, 0), b(c, 0), s(c, 0), f(c, 0), f(c, 1),
                    f(c, 2), n(c, 0), f(c, 3));
            case CommandObject.QUICK_PLAY -> lib.quickPlay(b(c, 0), b(c, 1), b(c, 2), s(c, 0), (FilenameURL) o(c, 0), f(c, 0), f(c, 1), f(c, 2),
                    n(c, 0), f(c, 3), b(c, 3));
            case CommandObject.SET_POSITION -> lib.setPosition(s(c, 0), f(c, 0), f(c, 1), f(c, 2));
            case CommandObject.SET_VOLUME -> lib.setVolume(s(c, 0), f(c, 0));
            case CommandObject.SET_PITCH -> lib.setPitch(s(c, 0), f(c, 0));
            case CommandObject.SET_PRIORITY -> lib.setPriority(s(c, 0), b(c, 0));
            case CommandObject.SET_LOOPING -> lib.setLooping(s(c, 0), b(c, 0));
            case CommandObject.SET_ATTENUATION -> lib.setAttenuation(s(c, 0), n(c, 0));
            case CommandObject.SET_DIST_OR_ROLL -> lib.setDistOrRoll(s(c, 0), f(c, 0));
            case CommandObject.SET_VELOCITY -> lib.setVelocity(s(c, 0), f(c, 0), f(c, 1), f(c, 2));
            case CommandObject.SET_LISTENER_VELOCITY -> lib.setListenerVelocity(f(c, 0), f(c, 1), f(c, 2));
            case CommandObject.PLAY -> lib.play(s(c, 0));
            case CommandObject.FEED_RAW_AUDIO_DATA -> lib.feedRawAudioData(s(c, 0), c.buffer);
            case CommandObject.PAUSE -> lib.pause(s(c, 0));
            case CommandObject.STOP -> lib.stop(s(c, 0));
            case CommandObject.REWIND -> lib.rewind(s(c, 0));
            case CommandObject.FLUSH -> lib.flush(s(c, 0));
            case CommandObject.CULL -> lib.cull(s(c, 0));
            case CommandObject.ACTIVATE -> lib.activate(s(c, 0));
            case CommandObject.SET_TEMPORARY -> lib.setTemporary(s(c, 0), b(c, 0));
            case CommandObject.REMOVE_SOURCE -> lib.removeSource(s(c, 0));
            case CommandObject.MOVE_LISTENER -> lib.moveListener(f(c, 0), f(c, 1), f(c, 2));
            case CommandObject.SET_LISTENER_POSITION -> lib.setListenerPosition(f(c, 0), f(c, 1), f(c, 2));
            case CommandObject.TURN_LISTENER -> lib.turnListener(f(c, 0));
            case CommandObject.SET_LISTENER_ANGLE -> lib.setListenerAngle(f(c, 0));
            case CommandObject.SET_LISTENER_ORIENTATION -> lib.setListenerOrientation(f(c, 0), f(c, 1), f(c, 2), f(c, 3), f(c, 4), f(c, 5));
            case CommandObject.SET_MASTER_VOLUME -> lib.setMasterVolume(f(c, 0));
            default -> {
                return false;
            }
        }
        return true;
    }

    protected static void snooze(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    protected void message(String message, int indent) {
        logger.message(message, indent);
    }

    protected void importantMessage(String message, int indent) {
        logger.importantMessage(message, indent);
    }

    protected boolean errorCheck(boolean error, String classname, String message, int indent) {
        return logger.errorCheck(error, classname, message, indent);
    }

    protected void errorMessage(String message, int indent) {
        logger.errorMessage(className, message, indent);
    }
}
