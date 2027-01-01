package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.EntityRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's Render.renderShadow draws the shadow with the renderer's {@code shadowSize} and {@code shadowOpaque}; mods set both. */
class ShadowStrength1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theShadowIsAsDarkAsTheLegacyRendererSays() throws ReflectiveOperationException {
        var host = bare(LegacyEntityRenderer1122.class); // the constructors want a running client
        var legacy = bare(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderEntityItem.class);
        set(Render.class, legacy, "shadowSize", 0.15F);
        set(Render.class, legacy, "shadowOpaque", 0.75F);
        host.takeShadow(legacy, null);
        assertEquals(0.15F, get(host, "shadowRadius"), 1e-6F);
        assertEquals(0.75F, get(host, "shadowStrength"), 1e-6F);
    }

    @SuppressWarnings("unchecked")
    private static <T> T bare(Class<T> type) throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (T) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type);
    }

    private static void set(Class<?> owner, Object target, String name, float value) throws ReflectiveOperationException {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.setFloat(target, value);
    }

    private static float get(Object host, String name) throws ReflectiveOperationException {
        var field = EntityRenderer.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getFloat(host);
    }
}
