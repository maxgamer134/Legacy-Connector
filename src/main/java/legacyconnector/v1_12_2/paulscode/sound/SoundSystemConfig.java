package legacyconnector.v1_12_2.paulscode.sound;

/**
 * paulscode's global sound settings for 1.12.2 mods: the 1.7.10 shim's (libraries, codecs, channel counts, doppler), with the 1.12 types
 * where they differ (codecs decode into 1.12 sound buffers; the logger is a 1.12 logger).
 */
public class SoundSystemConfig extends legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig {
    private static SoundSystemLogger logger1122;

    public static synchronized void setLogger(SoundSystemLogger sink) {
        logger1122 = sink;
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setLogger(sink);
    }

    public static synchronized SoundSystemLogger getLogger() {
        if (logger1122 == null) logger1122 = new SoundSystemLogger();
        return logger1122;
    }

    /** Registers the codec class for files with this extension; what is no codec class is refused with a {@link SoundSystemException}. */
    public static synchronized void setCodec(String extension, Class iCodecClass) {
        if (extension == null) mcc$refuse("Parameter 'extension' null in method 'setCodec'.", SoundSystemException.NULL_PARAMETER);
        if (iCodecClass == null) mcc$refuse("Parameter 'iCodecClass' null in method 'setCodec'.", SoundSystemException.NULL_PARAMETER);
        if (!legacyconnector.v1_7_10.paulscode.sound.ICodec.class.isAssignableFrom(iCodecClass)) {
            mcc$refuse("The specified class does not implement interface 'ICodec' in method 'setCodec'", SoundSystemException.CLASS_TYPE_MISMATCH);
        }
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setCodec(extension, iCodecClass);
    }

    private static void mcc$refuse(String message, int type) {
        SoundSystemConfig.<RuntimeException>mcc$raise(new SoundSystemException(message, type));
    }

    /** The original declares the checked exception; the method hidden here does not, so it is thrown undeclared. */
    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void mcc$raise(Throwable t) throws T {
        throw (T) t;
    }

    /** A new codec for the file (1.12 type); a codec class written against another paulscode build is adapted. */
    public static synchronized ICodec getCodec(String filename) {
        legacyconnector.v1_7_10.paulscode.sound.ICodec codec = legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getCodec(filename);
        if (codec == null || codec instanceof ICodec) return (ICodec) codec;
        return new ICodec() {
            private SoundBuffer wrap(legacyconnector.v1_7_10.paulscode.sound.SoundBuffer b) {
                return b == null ? null : b instanceof SoundBuffer s ? s : new SoundBuffer(b.audioData, b.audioFormat);
            }

            @Override public void reverseByteOrder(boolean b) { codec.reverseByteOrder(b); }
            @Override public boolean initialize(java.net.URL url) { return codec.initialize(url); }
            @Override public boolean initialized() { return codec.initialized(); }
            @Override public SoundBuffer read() { return wrap(codec.read()); }
            @Override public SoundBuffer readAll() { return wrap(codec.readAll()); }
            @Override public boolean endOfStream() { return codec.endOfStream(); }
            @Override public void cleanup() { codec.cleanup(); }
            @Override public javax.sound.sampled.AudioFormat getAudioFormat() { return codec.getAudioFormat(); }
        };
    }

    // the settings both versions share, declared here as the library's class declares them: a coremod changes the methods of this class

    public static synchronized void setNumberStreamingBuffers(int number) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setNumberStreamingBuffers(number);
    }

    public static synchronized int getNumberStreamingBuffers() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getNumberStreamingBuffers();
    }

    public static synchronized void setStreamingBufferSize(int size) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setStreamingBufferSize(size);
    }

    public static synchronized int getStreamingBufferSize() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getStreamingBufferSize();
    }

    public static synchronized void setMaxFileSize(int size) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setMaxFileSize(size);
    }

    public static synchronized int getMaxFileSize() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getMaxFileSize();
    }

    public static synchronized void setFileChunkSize(int size) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setFileChunkSize(size);
    }

    public static synchronized int getFileChunkSize() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getFileChunkSize();
    }

    public static synchronized void addLibrary(Class libraryClass) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.addLibrary(libraryClass);
    }

    public static synchronized void removeLibrary(Class libraryClass) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.removeLibrary(libraryClass);
    }

    public static synchronized java.util.LinkedList<Class> getLibraries() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getLibraries();
    }

    public static boolean libraryCompatible(Class libraryClass) {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.libraryCompatible(libraryClass);
    }

    public static String getLibraryTitle(Class libraryClass) {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getLibraryTitle(libraryClass);
    }

    public static String getLibraryDescription(Class libraryClass) {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getLibraryDescription(libraryClass);
    }

    public static boolean reverseByteOrder(Class libraryClass) {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.reverseByteOrder(libraryClass);
    }

    public static boolean midiCodec() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.midiCodec();
    }

    public static synchronized void setDefaultAttenuation(int model) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setDefaultAttenuation(model);
    }

    public static synchronized int getDefaultAttenuation() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getDefaultAttenuation();
    }

    public static synchronized float getDopplerFactor() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getDopplerFactor();
    }

    public static synchronized void setDopplerFactor(float factor) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setDopplerFactor(factor);
    }

    public static synchronized float getDopplerVelocity() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getDopplerVelocity();
    }

    public static synchronized void setDopplerVelocity(float factor) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setDopplerVelocity(factor);
    }

    public static synchronized void setSoundFilesPackage(String location) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setSoundFilesPackage(location);
    }

    public static synchronized String getSoundFilesPackage() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getSoundFilesPackage();
    }

    public static synchronized void setStreamQueueFormatsMatch(boolean match) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setStreamQueueFormatsMatch(match);
    }

    public static synchronized boolean getStreamQueueFormatsMatch() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getStreamQueueFormatsMatch();
    }

    public static synchronized String getOverrideMIDISynthesizer() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getOverrideMIDISynthesizer();
    }

    public static synchronized void setOverrideMIDISynthesizer(String name) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setOverrideMIDISynthesizer(name);
    }

    public static synchronized void setNumberNormalChannels(int number) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setNumberNormalChannels(number);
    }

    public static synchronized int getNumberNormalChannels() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getNumberNormalChannels();
    }

    public static synchronized void setNumberStreamingChannels(int number) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setNumberStreamingChannels(number);
    }

    public static synchronized int getNumberStreamingChannels() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getNumberStreamingChannels();
    }

    public static synchronized void setDefaultRolloff(float rolloff) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setDefaultRolloff(rolloff);
    }

    public static synchronized float getDefaultRolloff() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getDefaultRolloff();
    }

    public static synchronized void setDefaultFadeDistance(float distance) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setDefaultFadeDistance(distance);
    }

    public static synchronized float getDefaultFadeDistance() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getDefaultFadeDistance();
    }

    public static synchronized void setMasterGain(float gain) {
        legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.setMasterGain(gain);
    }

    public static synchronized float getMasterGain() {
        return legacyconnector.v1_7_10.paulscode.sound.SoundSystemConfig.getMasterGain();
    }
}
