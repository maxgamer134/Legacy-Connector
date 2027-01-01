package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IReloadableResourceManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Minecraft.refreshResources} had told every listener when it returned. */
class AskedRefresh1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static java.lang.reflect.Field field(Class<?> of, String name) throws Exception {
        var field = of.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test
    @SuppressWarnings("unchecked")
    void eachListenerIsToldOnceInTheirOrder() throws Exception {
        var thread = field(RenderSystem.class, "renderThread");
        var split = field(LegacySprites.ModResources.class, "beforeFirstStitch");
        var listeners = (List<IResourceManagerReloadListener>) field(LegacySprites.ModResources.class, "LISTENERS").get(null);
        Object before = thread.get(null), stitched = split.get(null);
        var told = new ArrayList<String>();
        IResourceManagerReloadListener early = m -> told.add("early"), late = m -> told.add("late");
        thread.set(null, Thread.currentThread());
        try {
            var manager = (IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager();
            manager.registerReloadListener(early);
            split.set(null, listeners.size()); // the first stitch runs between the two
            manager.registerReloadListener(late);
            assertEquals(List.of("early", "late"), told, "when they register");
            LegacySprites.ModResources.mcc$asked();
            assertEquals(List.of("early", "late", "early", "late"), told);
        } finally {
            listeners.remove(early);
            listeners.remove(late);
            split.set(null, stitched);
            thread.set(null, before);
        }
    }
}
