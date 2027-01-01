package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.ref.WeakReference;
import java.lang.reflect.Proxy;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.resources.model.BakedModel;
import org.junit.jupiter.api.Test;

/** A resource reload bakes new models: the wrappers of the old ones must go, since each holds the model it is kept under. */
class ModelWrappers1122Test {
    @Test
    void aReloadDropsTheWrappers() {
        BakedModel model = (BakedModel) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BakedModel.class},
                (p, m, a) -> m.getName().equals("hashCode") ? System.identityHashCode(p) : m.getName().equals("equals") ? p == a[0] : null);
        var first = Models1122.legacy(model);
        assertSame(first, Models1122.legacy(model));
        Models1122.reloaded();
        assertNotSame(first, Models1122.legacy(model));
    }

    @Test
    void aModelNobodyHoldsGoesWithItsViewWithoutOverrides() throws InterruptedException {
        IBakedModel stays = model();
        IBakedModel view = Models1122.withoutOverrides(stays);
        WeakReference<IBakedModel> gone = used();
        for (int i = 0; i < 50 && gone.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
            Models1122.withoutOverrides(stays); // the map sweeps on use
        }
        assertNull(gone.get());
        assertSame(view, Models1122.withoutOverrides(stays));
    }

    private static WeakReference<IBakedModel> used() {
        IBakedModel model = model();
        Models1122.withoutOverrides(model);
        return new WeakReference<>(model);
    }

    private static IBakedModel model() {
        return (IBakedModel) Proxy.newProxyInstance(ModelWrappers1122Test.class.getClassLoader(), new Class<?>[] {IBakedModel.class},
                (p, m, a) -> m.getName().equals("hashCode") ? System.identityHashCode(p) : m.getName().equals("equals") ? p == a[0] : null);
    }
}
