package legacyconnector.v1_12_2.paulscode.sound;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;

/**
 * paulscode's sound library, the one behind {@code SoundSystem.soundLibrary}. Its tables are the real ones: {@link #sourceMap} holds every
 * named source the sound system has (mods iterate it under {@link SoundSystemConfig#THREAD_SYNC}, change a source's fields, or put and remove
 * sources), and the channel lists list the channels of the sources playing now. The sources play on the game's engine through a backend the
 * client installs ({@link #mcc$setBackend}); on a server nothing plays.
 */
public class Library {
    /** Plays sources on an engine. */
    public interface Backend {
        void play(Source source);

        void stop(Source source);

        boolean playing(Source source);

        /** The listener (the camera) now, or null. */
        ListenerData listener();
    }

    private static final Backend SILENT = new Backend() {
        @Override public void play(Source source) {}
        @Override public void stop(Source source) {}
        @Override public boolean playing(Source source) { return false; }
        @Override public ListenerData listener() { return null; }
    };
    private static volatile Backend backend = SILENT;

    /** Every named source, shared by the sound system and its library (paulscode's sourceMap). */
    static final HashMap<String, Source> SOURCES = new HashMap<>();
    /** Loaded sound data by file name (paulscode's bufferMap). */
    static final HashMap<String, SoundBuffer> BUFFERS = new HashMap<>();

    public static void mcc$setBackend(Backend b) {
        backend = b == null ? SILENT : b;
    }

    public static Backend mcc$backend() {
        return backend;
    }

    /** The source table (the client backend reads it). */
    public static HashMap<String, Source> mcc$sources() {
        return SOURCES;
    }

    protected ListenerData listener = new ListenerData();
    protected HashMap<String, SoundBuffer> bufferMap = BUFFERS;
    protected HashMap<String, Source> sourceMap = SOURCES;
    /** Phantom: the streaming channels in use (the channels of streamed sources playing now). */
    @Deprecated protected List<Channel> streamingChannels;
    /** Phantom: the normal channels in use (the channels of the other sources playing now). */
    @Deprecated protected List<Channel> normalChannels;
    protected boolean reverseByteOrder;
    private float masterVolume = 1.0F;

    public static List<Channel> mcc$get$streamingChannels(Library l) {
        return channels(true);
    }

    public static List<Channel> mcc$get$normalChannels(Library l) {
        return channels(false);
    }

    /** The channels of the sources playing now, read live on every call. */
    private static List<Channel> channels(boolean streaming) {
        return new java.util.AbstractList<>() {
            private List<Channel> now() {
                List<Channel> out = new java.util.ArrayList<>();
                synchronized (SoundSystemConfig.THREAD_SYNC) {
                    for (Source s : SOURCES.values()) {
                        Channel c = s.channel;
                        if (c != null && (c.channelType == SoundSystemConfig.TYPE_STREAMING) == streaming && s.playing()) out.add(c);
                    }
                }
                return out;
            }

            @Override public Channel get(int i) { return now().get(i); }
            @Override public int size() { return now().size(); }
            @Override public java.util.Iterator<Channel> iterator() { return now().iterator(); }
        };
    }

    public Library() throws SoundSystemException {
    }

    public void cleanup() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            for (Source s : new java.util.ArrayList<>(SOURCES.values())) s.cleanup();
            SOURCES.clear();
            BUFFERS.clear();
        }
    }

    public void init() throws SoundSystemException {
    }

    public static boolean libraryCompatible() {
        return true;
    }

    protected Channel createChannel(int type) {
        return new Channel(type);
    }

    /** A source of this library's kind (the OpenAL library makes OpenAL sources). */
    protected Source mcc$newSource(boolean priority, boolean toStream, boolean toLoop, String name, FilenameURL file, float x, float y, float z,
            int attModel, float distOrRoll, boolean temporary) {
        return new Source(priority, toStream, toLoop, name, file, null, x, y, z, attModel, distOrRoll, temporary);
    }

    public boolean loadSound(FilenameURL filenameURL) {
        if (filenameURL == null || filenameURL.getFilename() == null) return false;
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            if (BUFFERS.containsKey(filenameURL.getFilename())) return true;
        }
        ICodec codec = SoundSystemConfig.getCodec(filenameURL.getFilename());
        if (codec == null || filenameURL.getURL() == null) return false;
        try {
            if (!codec.initialize(filenameURL.getURL())) return false;
            SoundBuffer buffer = codec.readAll();
            if (buffer == null) return false;
            synchronized (SoundSystemConfig.THREAD_SYNC) {
                BUFFERS.put(filenameURL.getFilename(), buffer);
            }
            return true;
        } finally {
            codec.cleanup();
        }
    }

    public boolean loadSound(SoundBuffer buffer, String identifier) {
        if (buffer == null || identifier == null) return false;
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            BUFFERS.put(identifier, buffer);
        }
        return true;
    }

    public LinkedList<String> getAllLoadedFilenames() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            return new LinkedList<>(BUFFERS.keySet());
        }
    }

    public LinkedList<String> getAllSourcenames() {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            return new LinkedList<>(SOURCES.keySet());
        }
    }

    public void unloadSound(String filename) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            BUFFERS.remove(filename);
        }
    }

    public void rawDataStream(javax.sound.sampled.AudioFormat format, boolean priority, String name, float x, float y, float z, int attModel,
            float distOrRoll) {
        Source s = new Source(format, priority, name, x, y, z, attModel, distOrRoll);
        put(name, s);
    }

    public void newSource(boolean priority, boolean toStream, boolean toLoop, String name, FilenameURL file, float x, float y, float z, int attModel,
            float distOrRoll) {
        put(name, mcc$newSource(priority, toStream, toLoop, name, file, x, y, z, attModel, distOrRoll, false));
    }

    public void quickPlay(boolean priority, boolean toStream, boolean toLoop, String name, FilenameURL file, float x, float y, float z, int attModel,
            float distOrRoll, boolean temporary) {
        Source s = mcc$newSource(priority, toStream, toLoop, name, file, x, y, z, attModel, distOrRoll, temporary);
        put(name, s);
        s.play(s.channel);
    }

    private static void put(String name, Source s) {
        if (name == null) return;
        Source old;
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            old = SOURCES.put(name, s);
        }
        if (old != null && old != s) old.cleanup();
    }

    private static Source source(String name) {
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            return name == null ? null : SOURCES.get(name);
        }
    }

    public void setTemporary(String name, boolean temporary) {
        Source s = source(name);
        if (s != null) s.setTemporary(temporary);
    }

    public void setPosition(String name, float x, float y, float z) {
        Source s = source(name);
        if (s != null) s.setPosition(x, y, z);
    }

    public void setPriority(String name, boolean priority) {
        Source s = source(name);
        if (s != null) s.setPriority(priority);
    }

    public void setLooping(String name, boolean loop) {
        Source s = source(name);
        if (s != null) s.setLooping(loop);
    }

    public void setAttenuation(String name, int model) {
        Source s = source(name);
        if (s != null) s.setAttenuation(model);
    }

    public void setDistOrRoll(String name, float distOrRoll) {
        Source s = source(name);
        if (s != null) s.setDistOrRoll(distOrRoll);
    }

    public void setVelocity(String name, float x, float y, float z) {
        Source s = source(name);
        if (s != null) s.setVelocity(x, y, z);
    }

    public void setListenerVelocity(float x, float y, float z) {
        listener.setVelocity(x, y, z);
    }

    public void dopplerChanged() {
    }

    public float millisecondsPlayed(String name) {
        Source s = source(name);
        return s == null ? -1.0F : s.millisecondsPlayed();
    }

    public int feedRawAudioData(String name, byte[] buffer) {
        return -1;
    }

    public int feedRawAudioData(Source source, byte[] buffer) {
        return -1;
    }

    public void play(String name) {
        Source s = source(name);
        if (s != null) play(s);
    }

    public void play(Source source) {
        if (source == null) return;
        if (source.active()) source.play(source.channel);
    }

    public void stop(String name) {
        Source s = source(name);
        if (s != null) s.stop();
    }

    public void pause(String name) {
        Source s = source(name);
        if (s != null) s.pause();
    }

    public void rewind(String name) {
        Source s = source(name);
        if (s != null) s.rewind();
    }

    public void flush(String name) {
        Source s = source(name);
        if (s != null) s.flush();
    }

    public void cull(String name) {
        Source s = source(name);
        if (s != null) s.cull();
    }

    public void activate(String name) {
        Source s = source(name);
        if (s == null) return;
        s.activate();
        if (s.toPlay) play(s);
    }

    /** The library's own volume, applied on top of each source's volume. */
    public void setMasterVolume(float value) {
        masterVolume = Math.max(0.0F, Math.min(1.0F, value));
        SoundSystemConfig.setMasterGain(masterVolume);
    }

    public void setVolume(String name, float value) {
        Source s = source(name);
        if (s != null) s.sourceVolume = Math.max(0.0F, Math.min(1.0F, value));
    }

    public float getVolume(String name) {
        Source s = source(name);
        return s == null ? 0.0F : s.sourceVolume;
    }

    public void setPitch(String name, float value) {
        Source s = source(name);
        if (s != null) s.setPitch(value);
    }

    public float getPitch(String name) {
        Source s = source(name);
        return s == null ? 1.0F : s.getPitch();
    }

    // The listener follows the camera: the game sets it every frame, as Minecraft did with paulscode's listener. Mods' own moves are kept
    // in the listener data they read back until the next frame.
    public void moveListener(float x, float y, float z) {
        setListenerPosition(listener.position.x + x, listener.position.y + y, listener.position.z + z);
    }

    public void setListenerPosition(float x, float y, float z) {
        listener.setPosition(x, y, z);
    }

    public void turnListener(float angle) {
        setListenerAngle(listener.angle + angle);
    }

    public void setListenerAngle(float angle) {
        listener.setAngle(angle);
    }

    public void setListenerOrientation(float lookX, float lookY, float lookZ, float upX, float upY, float upZ) {
        listener.setOrientation(lookX, lookY, lookZ, upX, upY, upZ);
    }

    public void setListenerData(ListenerData l) {
        listener.setData(l);
    }

    public void copySources(HashMap<String, Source> srcMap) {
        if (srcMap == null) return;
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            SOURCES.putAll(srcMap);
        }
    }

    public void removeSource(String name) {
        Source s;
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            s = SOURCES.remove(name);
        }
        if (s != null) s.cleanup();
    }

    /** Removes the temporary sources that finished playing. */
    public void removeTemporarySources() {
        List<Source> done = new java.util.ArrayList<>();
        synchronized (SoundSystemConfig.THREAD_SYNC) {
            SOURCES.values().removeIf(s -> {
                boolean finished = s.temporary && !s.playing();
                if (finished) done.add(s);
                return finished;
            });
        }
        for (Source s : done) s.cleanup();
    }

    public void replaySources() {
    }

    public void queueSound(String name, FilenameURL file) {
        Source s = source(name);
        if (s != null) s.queueSound(file);
    }

    public void dequeueSound(String name, String filename) {
        Source s = source(name);
        if (s != null) s.dequeueSound(filename);
    }

    public void fadeOut(String name, FilenameURL file, long milis) {
        Source s = source(name);
        if (s != null) s.fadeOut(file, milis);
    }

    public void fadeOutIn(String name, FilenameURL file, long milisOut, long milisIn) {
        Source s = source(name);
        if (s != null) s.fadeOutIn(file, milisOut, milisIn);
    }

    public void checkFadeVolumes() {
    }

    public Source getSource(String name) {
        return source(name);
    }

    public void listenerMoved() {
    }

    /** The source table itself (changes to it are changes to the sound system's sources). */
    public HashMap<String, Source> getSources() {
        return SOURCES;
    }

    /** The listener: the camera as the game last heard from it. */
    public ListenerData getListenerData() {
        ListenerData now = backend.listener();
        if (now != null) listener.setData(now);
        return listener;
    }

    public boolean reverseByteOrder() {
        return reverseByteOrder;
    }

    public static String getTitle() {
        return "Legacy Connector (game sound engine)";
    }

    public static String getDescription() {
        return "Plays paulscode sources on the game's sound engine";
    }

    public String getClassName() {
        return "Library";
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
