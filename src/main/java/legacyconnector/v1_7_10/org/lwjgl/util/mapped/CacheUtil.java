package legacyconnector.v1_7_10.org.lwjgl.util.mapped;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.CharBuffer;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.ShortBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryUtil;

/** LWJGL 2.9.4's buffers that begin at a cache line: direct, in native byte order, {@code size} elements long. */
public class CacheUtil {
    /** LWJGL 2 measured it, or read it from a system property; 64 is the size of every processor the game runs on but a few. */
    private static final int CACHE_LINE_SIZE = 64;

    public static int getCacheLineSize() {
        return CACHE_LINE_SIZE;
    }

    public static ByteBuffer createByteBuffer(int size) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(size + CACHE_LINE_SIZE);
        int over = (int) (MemoryUtil.memAddress(buffer) & (CACHE_LINE_SIZE - 1));
        if (over != 0) buffer.position(CACHE_LINE_SIZE - over);
        buffer.limit(buffer.position() + size);
        return buffer.slice().order(ByteOrder.nativeOrder());
    }

    public static ShortBuffer createShortBuffer(int size) {
        return createByteBuffer(size << 1).asShortBuffer();
    }

    public static CharBuffer createCharBuffer(int size) {
        return createByteBuffer(size << 1).asCharBuffer();
    }

    public static IntBuffer createIntBuffer(int size) {
        return createByteBuffer(size << 2).asIntBuffer();
    }

    public static LongBuffer createLongBuffer(int size) {
        return createByteBuffer(size << 3).asLongBuffer();
    }

    public static FloatBuffer createFloatBuffer(int size) {
        return createByteBuffer(size << 2).asFloatBuffer();
    }

    public static DoubleBuffer createDoubleBuffer(int size) {
        return createByteBuffer(size << 3).asDoubleBuffer();
    }

    public static PointerBuffer createPointerBuffer(int size) {
        return PointerBuffer.create(createByteBuffer(size * org.lwjgl.system.Pointer.POINTER_SIZE));
    }
}
