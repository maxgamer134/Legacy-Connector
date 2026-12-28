package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's {@code MultiBufferSource.immediateWithBuffers}: the types of its map have buffers of their own, the others share one. */
class ImmediateWithBuffers1201Test {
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

    private static void rectangle(VertexConsumer c) {
        for (int i = 0; i < 4; i++) c.addVertex(i, 0, 0).setColor(255, 0, 0, 255);
    }

    @Test
    void aBackgroundsConsumerStaysItsOwnWhileTextIsDrawnBetween() {
        RenderType background = RenderType.gui();
        RenderType text = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
        Map<RenderType, CompatBufferBuilder> layers = new LinkedHashMap<>();
        layers.put(background, new CompatBufferBuilder(256));
        MultiBufferSource.BufferSource source = ClientCompat.immediateWithBuffers(layers, new CompatBufferBuilder(256));

        VertexConsumer held = SharedBufferCompat.getBuffer(source, background);
        assertFalse(SharedBufferCompat.isShared(held));
        rectangle(held);
        VertexConsumer letters = SharedBufferCompat.getBuffer(source, text);
        assertTrue(SharedBufferCompat.isShared(letters));
        for (int i = 0; i < 4; i++) letters.addVertex(i, 0, 0, 0xFFFFFFFF, 0, 0, 0, 0xF000F0, 0, 1, 0);
        rectangle(held); // "Missing elements in vertex: UV0, UV2" when both types shared one buffer
        assertSame(held, SharedBufferCompat.getBuffer(source, background));
    }

    @Test
    void theMapsOrderAndTheBuildersMemoryAreKept() throws ReflectiveOperationException {
        Map<RenderType, CompatBufferBuilder> layers = new LinkedHashMap<>();
        CompatBufferBuilder first = new CompatBufferBuilder(256), second = new CompatBufferBuilder(256), fallback = new CompatBufferBuilder(256);
        layers.put(net.minecraft.client.renderer.rendertype.RenderTypes.lines(), first);
        layers.put(RenderType.gui(), second);
        MultiBufferSource.BufferSource source = ClientCompat.immediateWithBuffers(layers, fallback);
        var field = MultiBufferSource.BufferSource.class.getDeclaredField("fixedBuffers");
        field.setAccessible(true);
        Map<?, ?> fixed = (Map<?, ?>) field.get(source);
        assertEquals(List.of(net.minecraft.client.renderer.rendertype.RenderTypes.lines(), RenderType.gui()), List.copyOf(fixed.keySet()));
        assertSame(first.memory(), fixed.get(net.minecraft.client.renderer.rendertype.RenderTypes.lines()));
        assertSame(second.memory(), fixed.get(RenderType.gui()));
        assertSame(fallback.memory(), source.sharedBuffer);
    }
}
