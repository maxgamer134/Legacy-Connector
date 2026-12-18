package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * 1.16's {@code com.mojang.blaze3d.platform.MemoryTracker} (gone from 1.21.1; the loader renames the class to this one): direct buffers in the platform's
 * byte order for vertex and matrix data. 1.16 allocated them with {@code ByteBuffer.allocateDirect} and mods never freed them, so these are garbage
 * collected buffers too ({@code create} is 1.17's name of {@code createByteBuffer}; the 1.16 to 1.17 member table may have renamed a call to it).
 */
public final class MemoryTracker1165 {
    private MemoryTracker1165() {}

    public static ByteBuffer createByteBuffer(int size) {
        return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
    }

    public static IntBuffer createIntBuffer(int size) {
        return createByteBuffer(size << 2).asIntBuffer();
    }

    public static FloatBuffer createFloatBuffer(int size) {
        return createByteBuffer(size << 2).asFloatBuffer();
    }

    public static ByteBuffer create(int size) {
        return createByteBuffer(size);
    }

    /** 1.17's {@code resize(buffer, size)}: a bigger buffer holding the old contents. */
    public static ByteBuffer resize(ByteBuffer buffer, int size) {
        ByteBuffer out = createByteBuffer(size);
        ByteBuffer old = buffer.duplicate();
        old.clear();
        if (old.remaining() > size) old.limit(size);
        out.put(old);
        out.position(Math.min(buffer.position(), size));
        return out;
    }
}
