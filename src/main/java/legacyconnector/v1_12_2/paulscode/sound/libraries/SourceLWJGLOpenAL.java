package legacyconnector.v1_12_2.paulscode.sound.libraries;

import java.nio.FloatBuffer;
import legacyconnector.v1_12_2.paulscode.sound.Channel;
import legacyconnector.v1_12_2.paulscode.sound.FilenameURL;
import legacyconnector.v1_12_2.paulscode.sound.SoundBuffer;
import legacyconnector.v1_12_2.paulscode.sound.SoundSystemConfig;
import legacyconnector.v1_12_2.paulscode.sound.Source;

/**
 * An OpenAL source: it is given its OpenAL channel when it plays ({@code channel}, a {@link ChannelLWJGLOpenAL}).
 *
 * <p>The game's engine plays it. Once it has, {@link #play} runs again on the sound thread as the library's did there, with the OpenAL source in
 * {@link #channelOpenAL} and the pitch set after that: coremods put their code in front of that (reverb for a dimension).
 */
public class SourceLWJGLOpenAL extends Source {
    private ChannelLWJGLOpenAL channelOpenAL;
    /** The thread the engine has just started this source on, while {@link #play} runs for it. */
    private volatile Thread mcc$starting;
    /** The pitch the engine gave the OpenAL source. */
    private float mcc$given;

    public SourceLWJGLOpenAL(FloatBuffer listenerPosition, java.nio.IntBuffer myBuffer, boolean priority, boolean toStream, boolean toLoop,
            String sourcename, FilenameURL filenameURL, SoundBuffer soundBuffer, float x, float y, float z, int attModel, float distOrRoll,
            boolean temporary) {
        super(priority, toStream, toLoop, sourcename, filenameURL, soundBuffer, x, y, z, attModel, distOrRoll, temporary);
    }

    public SourceLWJGLOpenAL(FloatBuffer listenerPosition, java.nio.IntBuffer myBuffer, Source old, SoundBuffer soundBuffer) {
        super(old, soundBuffer);
    }

    @Override
    public void play(Channel c) {
        if (mcc$starting != Thread.currentThread()) {
            mcc$ask(c);
            return;
        }
        channel = c;
        channelOpenAL = (ChannelLWJGLOpenAL) c;
        checkPitch();
    }

    private void mcc$ask(Channel c) {
        super.play(c);
    }

    private void checkPitch() {
        if (channel == null || channel.attachedSource != this || channelOpenAL == null || channelOpenAL.ALSource == null || pitch == mcc$given) return;
        org.lwjgl.openal.AL10.alSourcef(channelOpenAL.ALSource.get(0), org.lwjgl.openal.AL10.AL_PITCH, pitch);
    }

    /** The engine plays this source on the OpenAL source {@code id}, at this pitch. On the sound thread. */
    public void mcc$started(int id, float given) {
        ChannelLWJGLOpenAL c = new ChannelLWJGLOpenAL(toStream ? SoundSystemConfig.TYPE_STREAMING : SoundSystemConfig.TYPE_NORMAL, null);
        c.ALSource.put(0, id);
        c.attachedSource = this;
        mcc$given = given;
        mcc$starting = Thread.currentThread();
        try {
            play(c);
        } finally {
            mcc$starting = null;
        }
    }

    @Override
    public String getClassName() {
        return "SourceLWJGLOpenAL";
    }
}
