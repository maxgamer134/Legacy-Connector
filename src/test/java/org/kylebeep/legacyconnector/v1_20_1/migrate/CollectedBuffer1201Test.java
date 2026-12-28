package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.ByteBuffer;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Vertex1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182;

/** The memory of the buffer sources and builders legacy mods make again and again is given back. */
class CollectedBuffer1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        ImmediateWithBuffers1201Test.boot();
    }

    @Test
    void aBufferNothingRefersToFreesItsMemoryOnce() {
        CollectedBuffer buffer = new CollectedBuffer(256);
        buffer.reserve(1000);
        buffer.finalize();
        assertThrows(IllegalStateException.class, buffer::build);
        assertDoesNotThrow(buffer::finalize);
        assertDoesNotThrow(buffer::close);
    }

    private static CompatBufferBuilder quad() {
        CompatBufferBuilder builder = new CompatBufferBuilder(256);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int i = 0; i < 4; i++) builder.vertex(i + 1, 0, 0);
        return builder;
    }

    /** What the garbage collector does to the memory of a builder and mesh nothing refers to. */
    private static void collect(CompatBufferBuilder builder) {
        ((CollectedBuffer) builder.memory()).finalize();
    }

    private static void assertFreed(CompatBufferBuilder builder) {
        assertThrows(IllegalStateException.class, () -> builder.memory().build());
    }

    @Test
    void theVerticesAModKeepsOutliveTheMeshAndItsBuilder() {
        CompatBufferBuilder builder = quad();
        ByteBuffer kept = MixinTargetCompat.meshVertexBuffer(builder.end());
        collect(builder);
        assertDoesNotThrow(() -> builder.memory().build());
        assertEquals(4.0F, kept.getFloat(3 * DefaultVertexFormat.POSITION.getVertexSize()));
        builder.memory().close(); // its owner may still free it
        assertFreed(builder);
    }

    @Test
    void theIndicesAModKeepsOutliveTheMeshAndItsBuilder() {
        CompatBufferBuilder builder = quad();
        MeshData mesh = builder.end();
        assertEquals(0, MixinTargetCompat.meshIndexBuffer(mesh).remaining()); // no slice of the memory: nothing is lent yet
        CollectedBuffer indices = new CollectedBuffer(256);
        mesh.sortQuads(indices, VertexSorting.byDistance(0, 0, 0));
        assertEquals(12, MixinTargetCompat.meshIndexBuffer(mesh).remaining());
        indices.finalize();
        assertDoesNotThrow(indices::build);
        indices.close();
        builder.memory().close();
    }

    @Test
    void theBufferFieldOf1165KeepsItsMemory() {
        CompatBufferBuilder builder = quad();
        Render1182.end(builder);
        ByteBuffer kept = Vertex1165.buffer(builder);
        collect(builder);
        assertDoesNotThrow(() -> builder.memory().build());
        assertEquals(4.0F, kept.getFloat(3 * DefaultVertexFormat.POSITION.getVertexSize()));
        builder.memory().close();
    }

    @Test
    void withoutASliceTheMemoryIsFreed() {
        CompatBufferBuilder drawn = quad();
        MeshData mesh = drawn.end();
        assertEquals(0, MixinTargetCompat.meshIndexBuffer(mesh).remaining());
        mesh.close();
        collect(drawn);
        assertFreed(drawn);
        CompatBufferBuilder popped = quad();
        Render1182.end(popped);
        assertEquals(48, Vertex1165.popNextBuffer(popped).getSecond().remaining()); // a copy
        collect(popped);
        assertFreed(popped);
    }

    @Test
    void everySourceAndBuilderOfAModUsesSuchMemory() {
        CompatBufferBuilder noMemory = new CompatBufferBuilder(256);
        noMemory.freeMemory();
        assertInstanceOf(CollectedBuffer.class, new CompatBufferBuilder(256).memory());
        assertInstanceOf(CollectedBuffer.class, ClientCompat.immediate(noMemory).sharedBuffer);
        assertInstanceOf(CollectedBuffer.class, ClientCompat.immediateWithBuffers(Map.of(), noMemory).sharedBuffer);
        assertInstanceOf(CollectedBuffer.class, Round8ClientCompat.fallbackBuffer(noMemory));
        assertInstanceOf(CollectedBuffer.class, Round8ClientCompat.layerBuffers(Map.of(RenderType.gui(), noMemory)).get(RenderType.gui()));
    }
}
