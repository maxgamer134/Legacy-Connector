package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.pipeline.RenderCall;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.client.PatientDynamicTexture;

/**
 * DynamicTexture.updateDynamicTexture left its texture bound (TextureUtil.uploadTexture), so a glTexParameteri after it set that texture's filter, for good.
 * There is no GL here: the numbers are given by hand and stand as bound already.
 */
class BoundDynamicTexture1710Test {
    private static final class Shown extends PatientDynamicTexture {
        Shown() {
            super(new NativeImage(1, 1, true));
            drawFrom(new int[1]);
        }

        @Override
        public void upload() {}
    }

    private Object thread;
    private int byNumber;
    private int binding;
    private List<RenderCall> waiting;

    private static java.lang.reflect.Field open(Class<?> owner, String name) throws ReflectiveOperationException {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private static ConcurrentLinkedQueue<RenderCall> queue() throws ReflectiveOperationException {
        return (ConcurrentLinkedQueue<RenderCall>) open(RenderSystem.class, "recordingQueue").get(null);
    }

    @BeforeEach
    void before() throws ReflectiveOperationException {
        thread = open(RenderSystem.class, "renderThread").get(null);
        byNumber = RenderContext.mcc$boundById();
        binding = GlStateManager.TEXTURES[GlStateManager._getActiveTexture() - 0x84C0].binding;
        waiting = new ArrayList<>(queue());
    }

    @AfterEach
    void after() throws ReflectiveOperationException {
        open(RenderSystem.class, "renderThread").set(null, thread);
        RenderContext.mcc$boundById(byNumber);
        GlStateManager.TEXTURES[GlStateManager._getActiveTexture() - 0x84C0].binding = binding;
        queue().clear();
        queue().addAll(waiting);
    }

    private static void number(AbstractTexture texture, int number) throws ReflectiveOperationException {
        open(AbstractTexture.class, "id").set(texture, number);
    }

    private static AbstractTexture bound(int number) {
        RenderContext.mcc$boundById(number);
        GlStateManager.TEXTURES[GlStateManager._getActiveTexture() - 0x84C0].binding = number;
        return RenderContext.bindCurrentTextureToGl();
    }

    @Test
    void aFilterAfterAnUpdateBelongsToTheTexture() throws ReflectiveOperationException {
        var first = new Shown();
        var second = new Shown(); // both made off the render thread: their set-up waits in the queue and needs a window
        open(RenderSystem.class, "renderThread").set(null, Thread.currentThread());
        number(first, 900001);
        number(second, 900002);
        first.show();
        second.show();
        assertSame(second, bound(900002));
        assertSame(first, bound(900001), "bound again by its number, as glPopAttrib does");

        LegacyTextureFilters.record(bound(900001), 0x2801, 0x2601);
        LegacyTextureFilters.record(bound(900001), 0x2800, 0x2601);
        assertArrayEquals(new int[] {0x2601, 0x2601}, LegacyTextureFilters.of(first));
        assertNull(LegacyTextureFilters.of(second));

        LegacyTextureFilters.forget(first); // the next update sets it to nearest
        assertNull(LegacyTextureFilters.of(first));

        assertNull(bound(900003), "a texture the mod made itself");
        number(first, -1); // deleted
        assertNull(bound(900001), "its number went to another texture");
        number(second, 900001);
        second.show();
        assertSame(second, bound(900001));
        assertNull(bound(900002));
    }

    @Test
    void anUpdateTakesTheLinearFilterAway() throws ReflectiveOperationException {
        var texture = org.kylebeep.legacyconnector.Allocated.of(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture.Modern.class);
        texture.mcc$linear = true;
        LegacyTextureFilters.forget(texture);
        org.junit.jupiter.api.Assertions.assertFalse(texture.mcc$linear);
    }
}
