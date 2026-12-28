package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.Test;

/** Forge 36's current render layer (loss row 17): a per-thread value that the per-layer draws set and put back. */
class RenderLayer1165Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        // RenderType's constants reach the registries: run alone, the game needs its bootstrap (as SmithingAsIn1192Test sets it up)
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void layerIsPerThreadAndPutBackAfterADraw() throws Exception {
        RenderType solid = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
        RenderType cutout = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
        assertNull(Render1165.getRenderLayer(), "null outside a per-layer draw");
        RenderType before = Render1165.enterRenderLayer(solid);
        assertNull(before);
        assertSame(solid, Render1165.getRenderLayer());
        // a draw inside a draw (an item drawn from a block's draw code) puts the outer layer back
        RenderType inner = Render1165.enterRenderLayer(cutout);
        assertSame(cutout, Render1165.getRenderLayer());
        Render1165.setRenderLayer(inner);
        assertSame(solid, Render1165.getRenderLayer());
        AtomicReference<RenderType> other = new AtomicReference<>(cutout);
        Thread t = new Thread(() -> other.set(Render1165.getRenderLayer()));
        t.start();
        t.join();
        assertNull(other.get(), "another thread (a section compile worker) has its own");
        Render1165.setRenderLayer(before);
        assertNull(Render1165.getRenderLayer());
    }

    /**
     * Loss row 49: Sodium (like the game's section compile) asks a block model's 1.21.1 {@code getQuads} once per render type; a hosted model's
     * bridged call of its 1.16 {@code getQuads} sees that render type as {@code getRenderLayer()}, only while it runs.
     */
    @Test
    void aBridgedGetQuadsSeesTheRenderTypeItIsAskedFor() {
        RenderType cutout = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
        AtomicReference<RenderType> seen = new AtomicReference<>();
        org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyQuads1182 model = (state, side, random, data) -> {
            seen.set(Render1165.getRenderLayer());
            return java.util.List.of();
        };
        assertNull(Render1165.getRenderLayer());
        org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.getQuads(model, null, null, net.minecraft.util.RandomSource.create(1), null, cutout);
        assertSame(cutout, seen.get());
        assertNull(Render1165.getRenderLayer(), "put back after the call");
        // the layer a per-layer draw set (an item's layer) is what an item draw's getQuads (render type null) sees
        RenderType solid = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
        RenderType before = Render1165.enterRenderLayer(solid);
        org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.getQuads(model, null, null, net.minecraft.util.RandomSource.create(1), null, null);
        assertSame(solid, seen.get());
        Render1165.setRenderLayer(before);
    }
}
