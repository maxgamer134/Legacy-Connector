package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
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
}
