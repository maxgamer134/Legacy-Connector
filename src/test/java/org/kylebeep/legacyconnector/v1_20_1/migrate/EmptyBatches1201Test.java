package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 1.20.1 ended a render type whose batch got no vertex too: a type that draws its own vertex buffer there was invisible. */
class EmptyBatches1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    private Object otherRenderThread;

    @BeforeEach
    void thisIsTheRenderThread() throws ReflectiveOperationException {
        otherRenderThread = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
    }

    @AfterEach
    void theOtherRenderThreadAgain() throws ReflectiveOperationException {
        renderThread().set(null, otherRenderThread);
    }

    static class NativeType extends RenderType {
        NativeType() {
            super("test", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 256, false, false, () -> { }, () -> { });
        }
    }

    /** What the loader makes of a 1.20.1 type that overrides {@code end(BufferBuilder, VertexSorting)}. */
    static class OwnBufferType extends NativeType {
        int drawn;

        public void end(CompatBufferBuilder builder, VertexSorting sorting) {
            assertTrue(builder.isBuilding());
            assertSame(DefaultVertexFormat.POSITION_COLOR, builder.format);
            assertSame(VertexFormat.Mode.TRIANGLES, builder.mode);
            assertNull(builder.end());
            assertFalse(builder.isBuilding());
            assertEquals(0, MixinTargetCompat.meshDrawState(null).vertexCount());
            drawn++;
        }
    }

    static class Wrapped extends OwnBufferType {
    }

    static class Failing extends NativeType {
        public void end(CompatBufferBuilder builder, VertexSorting sorting) {
            throw new IllegalArgumentException("the mod's");
        }
    }

    @Test
    void theModsEndRunsForAnEmptyBatch() {
        for (OwnBufferType type : new OwnBufferType[] {new OwnBufferType(), new Wrapped()}) {
            EmptyBatches1201.ended(type);
            assertEquals(1, type.drawn);
        }
    }

    @Test
    void aTypeWithTheGamesEndIsLeftAlone() {
        EmptyBatches1201.ended(new NativeType());
    }

    @Test
    void theModsExceptionComesOutAsItIs() {
        assertThrows(IllegalArgumentException.class, () -> EmptyBatches1201.ended(new Failing()));
    }

    @Test
    void anEmptyBatchCanBeDiscarded() {
        CompatBufferBuilder builder = CompatBufferBuilder.ofEmptyBatch(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        assertNull(builder.endOrDiscardIfEmpty());
        assertFalse(builder.isBuilding());
    }
}
