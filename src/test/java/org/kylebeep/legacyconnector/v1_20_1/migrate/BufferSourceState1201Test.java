package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Optional;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A 1.20.1 {@code BufferSource} subclass that keeps its batches (guideme's scene exporter) ends one so: the builder for the type ({@code builder} for a shared
 * type), {@code lastState} against the type, {@code startedBuffers.remove(builder)} (was it open), then {@code builder.end()}. Over 1.21.1's state the
 * removal takes the started builder, and the end answers its vertices.
 */
class BufferSourceState1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theOpenSharedBatchIsTakenOnceAndItsBuilderEndsWithItsVertices() {
        try (ByteBufferBuilder shared = new ByteBufferBuilder(1024)) {
            MultiBufferSource.BufferSource source = MultiBufferSource.immediate(shared);
            RenderType solid = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
            VertexConsumer vc = source.getBuffer(solid);
            for (int i = 0; i < 4; i++) vc.addVertex(i, 0, 0, 0xFFFFFFFF, 0, 0, 0, 0xF000F0, 0, 1, 0);

            assertEquals(Optional.of(solid), BufferSourceState1201.lastState(source));
            CompatBufferBuilder builder = Round11ClientCompat.bufferSourceBuilder(source);
            assertSame(builder, Round11ClientCompat.bufferSourceBuilder(source), "one shared builder, as in 1.20.1");
            var started = BufferSourceState1201.startedBuffers(source);
            assertTrue(started.contains(builder));
            assertEquals(1, started.size());

            assertTrue(started.remove(builder), "the batch was open");
            assertFalse(started.remove(builder), "and is taken once");
            assertEquals(Optional.empty(), BufferSourceState1201.lastState(source));
            MeshData mesh = builder.end();
            assertNotNull(mesh);
            try {
                assertEquals(4, mesh.drawState().vertexCount());
            } finally {
                mesh.close();
            }
        }
    }

    @Test
    void writingLastStateSetsOrClearsTheOpenSharedType() {
        try (ByteBufferBuilder shared = new ByteBufferBuilder(256)) {
            MultiBufferSource.BufferSource source = MultiBufferSource.immediate(shared);
            BufferSourceState1201.setLastState(source, Optional.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()));
            assertEquals(Optional.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()), BufferSourceState1201.lastState(source));
            BufferSourceState1201.setLastState(source, Optional.empty());
            assertEquals(Optional.empty(), BufferSourceState1201.lastState(source));
        }
    }

    /** Ripples of the Past: a source of its own from the game's entries, under render types that wrap the game's. */
    @Test
    void theFixedBuffersAreReadAsBuildersOverTheGamesMemory() {
        try (ByteBufferBuilder shared = new ByteBufferBuilder(256); ByteBufferBuilder own = new ByteBufferBuilder(256)) {
            var fixed = new java.util.LinkedHashMap<RenderType, ByteBufferBuilder>();
            fixed.put(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid(), own);
            MultiBufferSource.BufferSource source = MultiBufferSource.immediateWithBuffers(fixed, shared);
            var read = Round15ClientCompat.bufferSourceFixed(source);
            assertEquals(1, read.size());
            assertEquals(java.util.List.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()), read.keySet().stream().toList());
            var remapped = read.entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> (RenderType) legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout(), e -> (CompatBufferBuilder) e.getValue()));
            assertSame(own, remapped.get(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout()).memory());
            assertSame(own, ((CompatBufferBuilder) read.get(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid())).memory());
            assertEquals(null, read.get(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout()));
        }
    }

    @Test
    void aBuilderOfNoOpenBatchIsNotInTheSet() {
        try (ByteBufferBuilder shared = new ByteBufferBuilder(256)) {
            MultiBufferSource.BufferSource source = MultiBufferSource.immediate(shared);
            var started = BufferSourceState1201.startedBuffers(source);
            assertFalse(started.remove(Round11ClientCompat.bufferSourceBuilder(source)));
            assertFalse(started.remove(new CompatBufferBuilder(256)));
            assertEquals(Optional.empty(), BufferSourceState1201.lastState(source));
        }
    }
}
