package org.kylebeep.legacyconnector.client.gl;

import java.util.List;

/** What OpenGL has set when something is drawn, as far as {@link GlRules} asks about it. Read by {@link GlState}; numbers of objects are the driver's. */
record GlDraw(int program, boolean linked, int vertexArray, List<Input> inputs, List<Texture> textures, int framebuffer, boolean framebufferComplete,
        List<Attached> attached, List<Integer> unwritten, Range range, List<String> caches) {

    /** One input of the vertex shader. {@code whole}: the shader declares whole numbers; {@code arrayWhole}: the array hands them on as such. */
    record Input(String name, boolean whole, boolean on, boolean arrayWhole, Memory memory, long offset, int stride, int bytes, int divisor) {}

    /** A buffer. {@code size} -1: not known. {@code mapped}: a mod holds its memory, and not in the way that allows drawing meanwhile. */
    record Memory(int buffer, long size, boolean mapped) {}

    /** A texture the program reads. {@code kind}: the sampler's type without the picture's numbers, such as sampler2D or isampler2D. */
    record Texture(String sampler, String kind, int unit, int texture, boolean picture, String missing) {}

    /** A texture that is drawn into; only when what is drawn is also written there. */
    record Attached(String place, int texture) {}

    /** What is read from the arrays: vertices first to last (last -1: not known), and the index buffer's part, or null without indices. */
    record Range(long first, long last, int instances, Memory indices, long indexStart, long indexBytes) {}
}
