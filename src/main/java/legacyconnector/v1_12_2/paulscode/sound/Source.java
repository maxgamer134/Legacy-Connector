package legacyconnector.v1_12_2.paulscode.sound;

import java.util.LinkedList;
import javax.sound.sampled.AudioFormat;

/**
 * A named sound source, as paulscode kept it: the game's engine plays this very object, reading its fields every tick, so a mod that writes
 * {@code position}, {@code sourceVolume}, {@code toLoop} or {@code distOrRoll} directly is heard on the next tick. Playing, stopping and the
 * play state go through the engine ({@link Library}'s backend).
 */
public class Source {
    protected Class<?> libraryType = Library.class;
    public boolean rawDataStream;
    public AudioFormat rawDataFormat;
    public boolean temporary;
    public boolean priority;
    public boolean toStream;
    public boolean toLoop;
    public boolean toPlay;
    public String sourcename;
    public FilenameURL filenameURL;
    public Vector3D position;
    public int attModel;
    public float distOrRoll;
    public Vector3D velocity;
    public float gain = 1.0F;
    public float sourceVolume = 1.0F;
    protected float pitch = 1.0F;
    public float distanceFromListener;
    public Channel channel;
    public SoundBuffer soundBuffer;
    protected ICodec codec;
    protected ICodec nextCodec;
    protected LinkedList<SoundBuffer> nextBuffers;
    protected LinkedList<FilenameURL> soundSequenceQueue;
    protected final Object soundSequenceLock = new Object();
    public boolean preLoad;
    protected float fadeOutGain = -1.0F;
    protected float fadeInGain = 1.0F;
    protected long fadeOutMilis;
    protected long fadeInMilis;
    protected long lastFadeCheck;
    private volatile boolean active = true;
    private volatile boolean stopped = true;
    private volatile boolean paused;
    /** When the source last started (System.currentTimeMillis), for millisecondsPlayed. */
    private volatile long mcc$startedAt;
    /** The engine's sound instance playing this source (client only; typed Object so the class loads on a server). */
    public volatile transient Object mcc$playing;

    public Source(boolean priority, boolean toStream, boolean toLoop, String sourcename, FilenameURL filenameURL, SoundBuffer soundBuffer, float x,
            float y, float z, int attModel, float distOrRoll, boolean temporary) {
        this.priority = priority;
        this.toStream = toStream;
        this.toLoop = toLoop;
        this.sourcename = sourcename;
        this.filenameURL = filenameURL;
        this.soundBuffer = soundBuffer;
        this.position = new Vector3D(x, y, z);
        this.attModel = attModel;
        this.distOrRoll = distOrRoll;
        this.velocity = new Vector3D();
        this.temporary = temporary;
    }

    public Source(Source old, SoundBuffer soundBuffer) {
        this(old.priority, old.toStream, old.toLoop, old.sourcename, old.filenameURL, soundBuffer, old.position.x, old.position.y, old.position.z,
                old.attModel, old.distOrRoll, old.temporary);
        this.sourceVolume = old.sourceVolume;
        this.pitch = old.pitch;
        this.velocity = old.velocity.clone();
    }

    public Source(AudioFormat audioFormat, boolean priority, String sourcename, float x, float y, float z, int attModel, float distOrRoll) {
        this(priority, true, false, sourcename, null, null, x, y, z, attModel, distOrRoll, false);
        this.rawDataStream = true;
        this.rawDataFormat = audioFormat;
    }

    public void cleanup() {
        stop();
        channel = null;
    }

    public void queueSound(FilenameURL filenameURL) {
        synchronized (soundSequenceLock) {
            if (soundSequenceQueue == null) soundSequenceQueue = new LinkedList<>();
            soundSequenceQueue.add(filenameURL);
        }
    }

    public void dequeueSound(String filename) {
        synchronized (soundSequenceLock) {
            if (soundSequenceQueue != null) soundSequenceQueue.removeIf(f -> f.getFilename() != null && f.getFilename().equals(filename));
        }
    }

    /** Fading: the source stops; with a file it then plays that file (the modern engine fades no single sound). */
    public void fadeOut(FilenameURL filenameURL, long milis) {
        fadeOutIn(filenameURL, milis, 0L);
    }

    public void fadeOutIn(FilenameURL filenameURL, long milisOut, long milisIn) {
        stop();
        if (filenameURL != null) {
            this.filenameURL = filenameURL;
            play(channel);
        }
    }

    public boolean checkFadeOut() {
        return false;
    }

    /** Moves to the next file queued with queueSound: whether there was one. */
    public boolean incrementSoundSequence() {
        synchronized (soundSequenceLock) {
            if (soundSequenceQueue == null || soundSequenceQueue.isEmpty()) return false;
            filenameURL = soundSequenceQueue.remove(0);
            return true;
        }
    }

    public boolean readBuffersFromNextSoundInSequence() {
        return incrementSoundSequence();
    }

    public int getSoundSequenceQueueSize() {
        synchronized (soundSequenceLock) {
            return soundSequenceQueue == null ? 0 : soundSequenceQueue.size();
        }
    }

    public void setTemporary(boolean temporary) {
        this.temporary = temporary;
    }

    public void listenerMoved() {
    }

    public void setPosition(float x, float y, float z) {
        position.x = x;
        position.y = y;
        position.z = z;
    }

    public void positionChanged() {
    }

    public void setPriority(boolean priority) {
        this.priority = priority;
    }

    public void setLooping(boolean toLoop) {
        this.toLoop = toLoop;
    }

    public void setAttenuation(int model) {
        this.attModel = model;
    }

    public void setDistOrRoll(float distOrRoll) {
        this.distOrRoll = distOrRoll;
    }

    public void setVelocity(float x, float y, float z) {
        velocity.x = x;
        velocity.y = y;
        velocity.z = z;
    }

    public float getDistanceFromListener() {
        return distanceFromListener;
    }

    public void setPitch(float value) {
        pitch = Math.max(0.5F, Math.min(2.0F, value));
    }

    public float getPitch() {
        return pitch;
    }

    public boolean reverseByteOrder() {
        return SoundSystemConfig.reverseByteOrder(libraryType);
    }

    public void changeSource(boolean priority, boolean toStream, boolean toLoop, String sourcename, FilenameURL filenameURL, SoundBuffer soundBuffer,
            float x, float y, float z, int attModel, float distOrRoll, boolean temporary) {
        stop();
        this.priority = priority;
        this.toStream = toStream;
        this.toLoop = toLoop;
        this.sourcename = sourcename;
        this.filenameURL = filenameURL;
        this.soundBuffer = soundBuffer;
        setPosition(x, y, z);
        this.attModel = attModel;
        this.distOrRoll = distOrRoll;
        this.temporary = temporary;
    }

    public int feedRawAudioData(Channel c, byte[] buffer) {
        return -1;
    }

    /** Plays the source on the game's engine (the channel argument is the one it gets; the engine picks the real channel). */
    public void play(Channel c) {
        stopped = false;
        paused = false;
        mcc$startedAt = System.currentTimeMillis();
        Library.mcc$backend().play(this);
    }

    public boolean stream() {
        return false;
    }

    public boolean preLoad() {
        return true;
    }

    /** Pausing stops the sound; playing it again starts it over (the modern engine resumes no single sound). */
    public void pause() {
        toPlay = false;
        paused = true;
        Library.mcc$backend().stop(this);
    }

    public void stop() {
        toPlay = false;
        stopped = true;
        paused = false;
        Library.mcc$backend().stop(this);
    }

    public void rewind() {
        if (playing()) {
            Library.mcc$backend().stop(this);
            play(channel);
        }
    }

    public void flush() {
    }

    /** Culling frees the source's channel; activate makes it playable again. */
    public void cull() {
        if (!active) return;
        boolean again = toPlay || playing() && toLoop || rawDataStream;
        active = false;
        stop();
        if (again) toPlay = true;
    }

    public void activate() {
        active = true;
    }

    public boolean active() {
        return active;
    }

    public boolean playing() {
        return Library.mcc$backend().playing(this);
    }

    public boolean stopped() {
        return stopped || !playing() && !paused;
    }

    public boolean paused() {
        return paused;
    }

    public float millisecondsPlayed() {
        return playing() ? System.currentTimeMillis() - mcc$startedAt : -1.0F;
    }

    public String getClassName() {
        return "Source";
    }

    protected void message(String message) {
        SoundSystemConfig.getLogger().message(message, 0);
    }

    protected void importantMessage(String message) {
        SoundSystemConfig.getLogger().importantMessage(message, 0);
    }

    protected boolean errorCheck(boolean error, String message) {
        return SoundSystemConfig.getLogger().errorCheck(error, getClassName(), message, 0);
    }

    protected void errorMessage(String message) {
        SoundSystemConfig.getLogger().errorMessage(getClassName(), message, 0);
    }

    protected void printStackTrace(Exception e) {
        SoundSystemConfig.getLogger().printStackTrace(e, 1);
    }
}
