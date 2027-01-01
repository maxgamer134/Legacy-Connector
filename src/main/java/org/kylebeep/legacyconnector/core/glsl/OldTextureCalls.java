package org.kylebeep.legacyconnector.core.glsl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.kylebeep.legacyconnector.v1_7_10.client.PixelTransfer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;

/** {@link OldTextures}' calls. An upload's pixels come from the memory given, row behind row, whatever the game or a mod left set for its own. */
final class OldTextureCalls implements OldTextures.Gl {
    private static final int[] STORE = {GL11C.GL_UNPACK_ALIGNMENT, GL11C.GL_UNPACK_ROW_LENGTH, GL11C.GL_UNPACK_SKIP_ROWS, GL11C.GL_UNPACK_SKIP_PIXELS,
        GL11C.GL_UNPACK_SWAP_BYTES, GL12C.GL_UNPACK_SKIP_IMAGES, GL12C.GL_UNPACK_IMAGE_HEIGHT};

    private static final int[] PACK = {GL11C.GL_PACK_ALIGNMENT, GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS, GL11C.GL_PACK_SWAP_BYTES,
        GL12C.GL_PACK_SKIP_IMAGES, GL12C.GL_PACK_IMAGE_HEIGHT};

    @Override
    public int bound(int binding) {
        return GL11C.glGetInteger(binding);
    }

    @Override
    public void bind(int target, int texture) {
        GL11C.glBindTexture(target, texture);
    }

    @Override
    public void swizzle(int target, int[] rgba) {
        GL11C.glTexParameteriv(target, GL33C.GL_TEXTURE_SWIZZLE_RGBA, rgba);
    }

    @Override
    public void mipmaps(int target) {
        GL30C.glGenerateMipmap(target);
    }

    @Override
    public PixelTransfer.Store store() {
        return new PixelTransfer.Store(GL11C.glGetInteger(GL11C.GL_UNPACK_ALIGNMENT), GL11C.glGetInteger(GL11C.GL_UNPACK_ROW_LENGTH), GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_ROWS),
                GL11C.glGetInteger(GL11C.GL_UNPACK_SKIP_PIXELS), GL11C.glGetBoolean(GL11C.GL_UNPACK_SWAP_BYTES), false);
    }

    @Override
    public ByteBuffer pixels(long address, long length) {
        if (length <= 0 || length > Integer.MAX_VALUE) return null;
        if (GL11C.glGetInteger(0x88EF) == 0) return address == 0 ? null : MemoryUtil.memByteBuffer(address, (int) length);
        long rest = GL15C.glGetBufferParameteri(0x88EC, GL15C.GL_BUFFER_SIZE) - address;
        if (address < 0 || rest <= 0) return null;
        ByteBuffer out = ByteBuffer.allocateDirect((int) length).order(ByteOrder.nativeOrder());
        GL15C.glGetBufferSubData(0x88EC, address, out.slice(0, (int) Math.min(rest, length)));
        return out;
    }

    @Override
    public void image(int dimensions, int target, int level, int internal, int width, int height, int depth, int format, int type, ByteBuffer pixels) {
        tight(() -> {
            switch (dimensions) {
                case 1 -> GL11C.glTexImage1D(target, level, internal, width, 0, format, type, pixels);
                case 2 -> GL11C.glTexImage2D(target, level, internal, width, height, 0, format, type, pixels);
                default -> GL12C.glTexImage3D(target, level, internal, width, height, depth, 0, format, type, pixels);
            }
        });
    }

    @Override
    public void part(int dimensions, int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, ByteBuffer pixels) {
        tight(() -> {
            switch (dimensions) {
                case 1 -> GL11C.glTexSubImage1D(target, level, x, width, format, type, pixels);
                case 2 -> GL11C.glTexSubImage2D(target, level, x, y, width, height, format, type, pixels);
                default -> GL12C.glTexSubImage3D(target, level, x, y, z, width, height, depth, format, type, pixels);
            }
        });
    }

    @Override
    public ByteBuffer frame(int x, int y, int width, int height) {
        ByteBuffer out = ByteBuffer.allocateDirect(width * height * 16).order(ByteOrder.nativeOrder());
        packed(() -> GL11C.glReadPixels(x, y, width, height, GL11C.GL_RGBA, GL11C.GL_FLOAT, out));
        return out;
    }

    @Override
    public int level(int target, int level, int name) {
        return GL11C.glGetTexLevelParameteri(target, level, name);
    }

    @Override
    public ByteBuffer whole(int target, int level, int pixels) {
        ByteBuffer out = ByteBuffer.allocateDirect(pixels * 16).order(ByteOrder.nativeOrder());
        packed(() -> GL11C.glGetTexImage(target, level, GL11C.GL_RGBA, GL11C.GL_FLOAT, out));
        return out;
    }

    @Override
    public void temporary(int target, int width, int height, int depth, ByteBuffer pixels, Runnable read) {
        int was = GL11C.glGetInteger(target == GL12C.GL_TEXTURE_3D ? GL12C.GL_TEXTURE_BINDING_3D : GL11C.GL_TEXTURE_BINDING_2D), texture = GL11C.glGenTextures();
        GL11C.glBindTexture(target, texture);
        try {
            image(target == GL12C.GL_TEXTURE_3D ? 3 : 2, target, 0, GL30C.GL_RGBA32F, width, height, depth, GL11C.GL_RGBA, GL11C.GL_FLOAT, pixels);
            read.run();
        } finally {
            GL11C.glBindTexture(target, was);
            GL11C.glDeleteTextures(texture);
        }
    }

    /** Runs a read into memory whose rows lie one after another. */
    private static void packed(Runnable read) {
        int buffer = GL11C.glGetInteger(0x88ED); // GL_PIXEL_PACK_BUFFER_BINDING
        if (buffer != 0) GL15C.glBindBuffer(0x88EB, 0);
        int[] was = new int[PACK.length];
        for (int i = 0; i < was.length; i++) {
            was[i] = GL11C.glGetInteger(PACK[i]);
            GL11C.glPixelStorei(PACK[i], i == 0 ? 1 : 0);
        }
        try {
            read.run();
        } finally {
            for (int i = 0; i < was.length; i++) GL11C.glPixelStorei(PACK[i], was[i]);
            if (buffer != 0) GL15C.glBindBuffer(0x88EB, buffer);
        }
    }

    private static void tight(Runnable upload) {
        int buffer = GL11C.glGetInteger(0x88EF); // GL_PIXEL_UNPACK_BUFFER_BINDING
        if (buffer != 0) GL15C.glBindBuffer(0x88EC, 0);
        int[] was = new int[STORE.length];
        for (int i = 0; i < was.length; i++) {
            was[i] = GL11C.glGetInteger(STORE[i]);
            GL11C.glPixelStorei(STORE[i], i == 0 ? 1 : 0);
        }
        try {
            upload.run();
        } finally {
            for (int i = 0; i < was.length; i++) GL11C.glPixelStorei(STORE[i], was[i]);
            if (buffer != 0) GL15C.glBindBuffer(0x88EC, buffer);
        }
    }
}
