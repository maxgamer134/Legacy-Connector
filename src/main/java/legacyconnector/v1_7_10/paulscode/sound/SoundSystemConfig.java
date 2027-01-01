package legacyconnector.v1_7_10.paulscode.sound;

/**
 * paulscode's global sound settings. Channel counts are kept for mods that read them back; the modern engine sizes its
 * own channel pools from the audio device, and legacy sources take their channels from it.
 */
public class SoundSystemConfig {
    public static final int ATTENUATION_NONE = 0;
    public static final int ATTENUATION_ROLLOFF = 1;
    public static final int ATTENUATION_LINEAR = 2;
    private static int numberNormalChannels = 28;
    private static int numberStreamingChannels = 4;
    private static float defaultRolloff = 0.03F;
    private static float defaultFadeDistance = 1000.0F;
    private static float masterGain = 1.0F;
    private static int numberStreamingBuffers = 3;
    private static int streamingBufferSize = 131072;
    private static int maxFileSize = 268435456;
    private static int fileChunkSize = 1048576;
    private static SoundSystemLogger logger;

    /** The lock paulscode's threads (and mods touching the library from their own) synchronise on. */
    public static final Object THREAD_SYNC = new Object();

    public static synchronized void setNumberStreamingBuffers(int number) {
        numberStreamingBuffers = number;
    }

    public static synchronized int getNumberStreamingBuffers() {
        return numberStreamingBuffers;
    }

    /** Bytes of audio per streaming buffer (default 128 KiB). */
    public static synchronized void setStreamingBufferSize(int size) {
        streamingBufferSize = size;
    }

    public static synchronized int getStreamingBufferSize() {
        return streamingBufferSize;
    }

    /** The largest file the library loads whole (default 256 MiB). */
    public static synchronized void setMaxFileSize(int size) {
        maxFileSize = size;
    }

    public static synchronized int getMaxFileSize() {
        return maxFileSize;
    }

    /** How many bytes the library reads from a file at a time (default 1 MiB). */
    public static synchronized void setFileChunkSize(int size) {
        fileChunkSize = size;
    }

    public static synchronized int getFileChunkSize() {
        return fileChunkSize;
    }

    /** The library's log sink (mods replace it to capture or silence the lines). */
    public static synchronized void setLogger(SoundSystemLogger sink) {
        logger = sink;
    }

    public static synchronized SoundSystemLogger getLogger() {
        if (logger == null) logger = new SoundSystemLogger();
        return logger;
    }

    public static final int TYPE_NORMAL = 0;
    public static final int TYPE_STREAMING = 1;
    public static String EXTENSION_MIDI = ".*[mM][iI][dD][iI]?$";
    public static String PREFIX_URL = "^[hH][tT][tT][pP]://.*";
    private static final java.util.LinkedList<Class> LIBRARIES = new java.util.LinkedList<>();
    /** Codec classes by lower-case file extension; the built-in ones are named, loaded when first used. */
    private static final java.util.Map<String, Object> CODECS = new java.util.LinkedHashMap<>();
    private static float dopplerFactor = 0.0F;
    private static float dopplerVelocity = 1.0F;
    private static int defaultAttenuation = ATTENUATION_ROLLOFF;
    private static String soundFilesPackage = "Sounds/";
    private static boolean streamQueueFormatsMatch;
    private static String overrideMidiSynthesizer = "";

    static {
        CODECS.put("ogg", "org.kylebeep.legacyconnector.core.client.LegacyCodecs$Ogg");
        CODECS.put("wav", "org.kylebeep.legacyconnector.core.client.LegacyCodecs$Wav");
    }

    // The libraries a mod lists: kept for mods that read them back; every source plays on the game's engine whatever is listed.
    public static synchronized void addLibrary(Class libraryClass) {
        if (libraryClass != null && !LIBRARIES.contains(libraryClass)) LIBRARIES.add(libraryClass);
    }

    public static synchronized void removeLibrary(Class libraryClass) {
        LIBRARIES.remove(libraryClass);
    }

    public static synchronized java.util.LinkedList<Class> getLibraries() {
        return LIBRARIES;
    }

    public static boolean libraryCompatible(Class libraryClass) {
        return true;
    }

    public static String getLibraryTitle(Class libraryClass) {
        return libraryClass == null ? "No Sound" : libraryClass.getSimpleName();
    }

    public static String getLibraryDescription(Class libraryClass) {
        return libraryClass == null ? "Silent Mode" : "Played by the game's sound engine";
    }

    public static boolean reverseByteOrder(Class libraryClass) {
        return false;
    }

    /** Registers the codec class that decodes files with this extension (it replaces the built-in one). */
    public static synchronized void setCodec(String extension, Class codecClass) {
        if (extension == null || codecClass == null) return;
        CODECS.put(extension.toLowerCase(java.util.Locale.ROOT).replaceFirst("^\\.", ""), codecClass);
    }

    /** A new codec for the file, chosen by its extension; null when none decodes it. */
    public static synchronized ICodec getCodec(String filename) {
        Object c = mcc$codecClass(filename);
        try {
            Class<?> cls = c instanceof Class<?> k ? k : c instanceof String n ? Class.forName(n, true, SoundSystemConfig.class.getClassLoader()) : null;
            Object codec = cls == null ? null : cls.getDeclaredConstructor().newInstance();
            return codec instanceof ICodec ic ? ic : null;
        } catch (ReflectiveOperationException | LinkageError e) {
            getLogger().errorMessage("SoundSystemConfig", "No codec for " + filename + ": " + e, 0);
            return null;
        }
    }

    /** The registered codec (a class, or the name of a built-in one) for the file's extension. */
    protected static synchronized Object mcc$codecClass(String filename) {
        if (filename == null) return null;
        int dot = filename.lastIndexOf('.');
        String ext = dot < 0 ? filename : filename.substring(dot + 1);
        return CODECS.get(ext.toLowerCase(java.util.Locale.ROOT));
    }

    public static boolean midiCodec() {
        return false;
    }

    public static synchronized void setDefaultAttenuation(int model) {
        defaultAttenuation = model;
    }

    public static synchronized int getDefaultAttenuation() {
        return defaultAttenuation;
    }

    public static synchronized float getDopplerFactor() {
        return dopplerFactor;
    }

    public static synchronized void setDopplerFactor(float factor) {
        dopplerFactor = factor;
    }

    public static synchronized float getDopplerVelocity() {
        return dopplerVelocity;
    }

    public static synchronized void setDopplerVelocity(float factor) {
        dopplerVelocity = factor;
    }

    public static synchronized void setSoundFilesPackage(String location) {
        if (location != null) soundFilesPackage = location.endsWith("/") ? location : location + "/";
    }

    public static synchronized String getSoundFilesPackage() {
        return soundFilesPackage;
    }

    public static synchronized void setStreamQueueFormatsMatch(boolean match) {
        streamQueueFormatsMatch = match;
    }

    public static synchronized boolean getStreamQueueFormatsMatch() {
        return streamQueueFormatsMatch;
    }

    public static synchronized String getOverrideMIDISynthesizer() {
        return overrideMidiSynthesizer;
    }

    public static synchronized void setOverrideMIDISynthesizer(String name) {
        overrideMidiSynthesizer = name == null ? "" : name;
    }

    public static synchronized void setNumberNormalChannels(int number) {
        numberNormalChannels = number;
    }

    public static synchronized int getNumberNormalChannels() {
        return numberNormalChannels;
    }

    public static synchronized void setNumberStreamingChannels(int number) {
        numberStreamingChannels = number;
    }

    public static synchronized int getNumberStreamingChannels() {
        return numberStreamingChannels;
    }

    public static synchronized void setDefaultRolloff(float rolloff) {
        defaultRolloff = rolloff;
    }

    public static synchronized float getDefaultRolloff() {
        return defaultRolloff;
    }

    public static synchronized void setDefaultFadeDistance(float distance) {
        defaultFadeDistance = distance;
    }

    public static synchronized float getDefaultFadeDistance() {
        return defaultFadeDistance;
    }

    public static synchronized void setMasterGain(float gain) {
        masterGain = gain;
    }

    public static synchronized float getMasterGain() {
        return masterGain;
    }
}
