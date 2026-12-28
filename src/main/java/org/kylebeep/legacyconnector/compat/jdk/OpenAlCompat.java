package org.kylebeep.legacyconnector.compat.jdk;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC10;

/**
 * OpenAL for a mod that calls it while mods load. The old game had its sound system running by then, or the mod opened one ({@code AL.create()}); now the
 * sound engine starts after the mods. LWJGL 3 fails on a call without a context and stays broken for the whole session, the game's own sound engine
 * included, so the loader puts {@link #ready} before every OpenAL call of a legacy mod: until the engine starts it opens a context of its own on the
 * real device, and the mod gets the device's true answers (how many sources there are). That context ends with the mod's {@code AL.destroy()} or when the
 * engine starts; sources and buffers a mod made in it end with it.
 */
public final class OpenAlCompat {
    private static volatile boolean engineStarted;
    private static boolean noDevice;
    private static long device, context;

    private OpenAlCompat() {}

    /** Called before every OpenAL call of a legacy mod. Without any sound device it throws, as LWJGL 2 did without a context. */
    public static void ready() {
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return; // a server has no OpenAL: the call itself says so
        if (present()) return;
        open();
        if (!present()) throw new IllegalStateException("No OpenAL context: there is no sound device, or the sound engine is off");
    }

    /** Whether there is a context, without touching the part of LWJGL that breaks when there is none. */
    public static boolean present() {
        try {
            return AL.getCapabilities() != null;
        } catch (IllegalStateException | LinkageError e) {
            return false;
        }
    }

    /** {@code AL.create()}: nothing when a context is there or the game's engine had its turn. */
    public static synchronized void open() {
        if (engineStarted || noDevice || present()) return;
        long d = ALC10.alcOpenDevice((ByteBuffer) null);
        if (d == 0L) {
            noDevice = true;
            return;
        }
        long c = ALC10.alcCreateContext(d, (IntBuffer) null);
        if (c == 0L || !ALC10.alcMakeContextCurrent(c)) {
            if (c != 0L) ALC10.alcDestroyContext(c);
            ALC10.alcCloseDevice(d);
            noDevice = true;
            return;
        }
        device = d;
        context = c;
        AL.createCapabilities(ALC.createCapabilities(d));
    }

    /** {@code AL.destroy()}: ends the context made here, never the game's. */
    public static synchronized void close() {
        if (context == 0L) return;
        if (ALC10.alcGetCurrentContext() == context) {
            ALC10.alcMakeContextCurrent(0L);
            AL.setCurrentProcess(null);
        }
        ALC10.alcDestroyContext(context);
        ALC10.alcCloseDevice(device);
        context = device = 0L;
    }

    /** The game's sound engine opens its device now. */
    public static synchronized void engineStarts() {
        engineStarted = true;
        close();
    }
}
