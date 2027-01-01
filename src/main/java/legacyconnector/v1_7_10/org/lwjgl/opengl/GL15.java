package legacyconnector.v1_7_10.org.lwjgl.opengl;

import java.nio.ByteBuffer;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays;

/**
 * Legacy {@code org.lwjgl.opengl.GL15}: buffer objects. Legacy code uses them with fixed-function vertex arrays
 * (see {@link ClientArrays}), so they are kept in memory under ids that never reach the driver; calls on real
 * buffer ids pass through to LWJGL 3. Every kind of buffer LWJGL 2 took needs its form here: one that is missing resolves to LWJGL's own method,
 * and the data goes to whatever buffer the driver has bound instead of into the copy.
 */
public class GL15 extends org.lwjgl.opengl.GL15 {
    private static final int GL_BUFFER_SIZE = 0x8764, GL_BUFFER_USAGE = 0x8765, GL_BUFFER_ACCESS = 0x88BB, GL_BUFFER_MAPPED = 0x88BC;
    private static final int GL_STATIC_DRAW = 0x88E4, GL_READ_WRITE = 0x88BA;

    protected GL15() {
    }

    public static int glGenBuffers() {
        return ClientArrays.genBuffer();
    }

    public static void glGenBuffers(IntBuffer buffers) {
        int p = buffers.position();
        for (int i = buffers.position(); i < buffers.limit(); i++) buffers.put(i, ClientArrays.genBuffer());
        buffers.position(p);
    }

    public static void glDeleteBuffers(int buffer) {
        if (ClientArrays.isEmulated(buffer)) ClientArrays.deleteBuffer(buffer);
        else if (RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glDeleteBuffers(buffer);
    }

    public static void glDeleteBuffers(IntBuffer buffers) {
        for (int i = buffers.position(); i < buffers.limit(); i++) glDeleteBuffers(buffers.get(i));
    }

    public static void glBindBuffer(int target, int buffer) {
        if (!ClientArrays.emulatedTarget(target)) {
            // pixel pack/unpack and the other targets the GPU reads itself: a real buffer (an emulated id gets one on its first bind there),
            // and 0 really unbinds (a pixel unpack buffer left bound would feed every later texture upload)
            if (RenderSystem.isOnRenderThread()) {
                org.lwjgl.opengl.GL15.glBindBuffer(target, ClientArrays.isEmulated(buffer) ? ClientArrays.realBuffer(buffer) : buffer);
            }
            return;
        }
        ClientArrays.bind(target, buffer);
        if (buffer != 0 && !ClientArrays.isEmulated(buffer) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBindBuffer(target, buffer);
    }

    public static void glBufferData(int target, FloatBuffer data, int usage) {
        if (!ClientArrays.data(target, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferData(target, data, usage);
    }

    public static void glBufferData(int target, IntBuffer data, int usage) {
        if (!ClientArrays.data(target, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferData(target, data, usage);
    }

    public static void glBufferData(int target, ByteBuffer data, int usage) {
        if (!ClientArrays.data(target, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferData(target, data, usage);
    }

    public static void glBufferData(int target, ShortBuffer data, int usage) {
        if (!ClientArrays.data(target, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferData(target, data, usage);
    }

    public static void glBufferData(int target, DoubleBuffer data, int usage) {
        if (!ClientArrays.data(target, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferData(target, data, usage);
    }

    public static void glBufferData(int target, long size, int usage) {
        if (!ClientArrays.dataSize(target, size) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferData(target, size, usage);
    }

    public static ByteBuffer glMapBuffer(int target, int access, ByteBuffer oldBuffer) {
        ByteBuffer data = ClientArrays.boundData(target);
        if (data != null) return data.duplicate().clear().order(java.nio.ByteOrder.nativeOrder());
        return org.lwjgl.opengl.GL15.glMapBuffer(target, access, oldBuffer);
    }

    public static ByteBuffer glMapBuffer(int target, int access, long length, ByteBuffer oldBuffer) {
        ByteBuffer data = ClientArrays.boundData(target);
        if (data != null) {
            ByteBuffer view = data.duplicate().clear();
            view.limit((int) Math.min(view.capacity(), length));
            return view.slice().order(java.nio.ByteOrder.nativeOrder());
        }
        return org.lwjgl.opengl.GL15.glMapBuffer(target, access, length, oldBuffer);
    }

    public static boolean glUnmapBuffer(int target) {
        if (ClientArrays.boundData(target) != null) return true; // the mapped view wrote straight into the copy
        return org.lwjgl.opengl.GL15.glUnmapBuffer(target);
    }

    public static void glBufferSubData(int target, long offset, ByteBuffer data) {
        if (!ClientArrays.write(target, offset, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferSubData(target, offset, data);
    }

    public static void glBufferSubData(int target, long offset, ShortBuffer data) {
        if (!ClientArrays.write(target, offset, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferSubData(target, offset, data);
    }

    public static void glBufferSubData(int target, long offset, IntBuffer data) {
        if (!ClientArrays.write(target, offset, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferSubData(target, offset, data);
    }

    public static void glBufferSubData(int target, long offset, FloatBuffer data) {
        if (!ClientArrays.write(target, offset, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferSubData(target, offset, data);
    }

    public static void glBufferSubData(int target, long offset, DoubleBuffer data) {
        if (!ClientArrays.write(target, offset, data) && RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glBufferSubData(target, offset, data);
    }

    public static void glGetBufferSubData(int target, long offset, ByteBuffer data) {
        if (!ClientArrays.read(target, offset, data)) org.lwjgl.opengl.GL15.glGetBufferSubData(target, offset, data);
    }

    public static void glGetBufferSubData(int target, long offset, ShortBuffer data) {
        if (!ClientArrays.read(target, offset, data)) org.lwjgl.opengl.GL15.glGetBufferSubData(target, offset, data);
    }

    public static void glGetBufferSubData(int target, long offset, IntBuffer data) {
        if (!ClientArrays.read(target, offset, data)) org.lwjgl.opengl.GL15.glGetBufferSubData(target, offset, data);
    }

    public static void glGetBufferSubData(int target, long offset, FloatBuffer data) {
        if (!ClientArrays.read(target, offset, data)) org.lwjgl.opengl.GL15.glGetBufferSubData(target, offset, data);
    }

    public static void glGetBufferSubData(int target, long offset, DoubleBuffer data) {
        if (!ClientArrays.read(target, offset, data)) org.lwjgl.opengl.GL15.glGetBufferSubData(target, offset, data);
    }

    public static int glGetBufferParameteri(int target, int pname) {
        ByteBuffer data = ClientArrays.dataToRead(target);
        if (data == null) return org.lwjgl.opengl.GL15.glGetBufferParameteri(target, pname);
        return switch (pname) {
            case GL_BUFFER_SIZE -> data.capacity();
            case GL_BUFFER_USAGE -> GL_STATIC_DRAW;
            case GL_BUFFER_ACCESS -> GL_READ_WRITE;
            case GL_BUFFER_MAPPED -> 0;
            default -> 0;
        };
    }

    public static boolean glIsBuffer(int buffer) {
        if (ClientArrays.isEmulated(buffer)) return ClientArrays.exists(buffer);
        return org.lwjgl.opengl.GL15.glIsBuffer(buffer);
    }
}
