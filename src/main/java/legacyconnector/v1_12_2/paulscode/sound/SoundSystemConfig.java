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
}
