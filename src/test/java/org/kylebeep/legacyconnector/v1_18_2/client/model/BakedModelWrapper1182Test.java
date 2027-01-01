package org.kylebeep.legacyconnector.v1_18_2.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.client.resources.model.BakedModel;
import org.junit.jupiter.api.Test;

/** An item draws the quads of a wrapper a mod of Forge 36 to 40 made, whatever the wrapped model is made of. */
class BakedModelWrapper1182Test {
    static class Painted extends BakedModelWrapper1182<BakedModel> {
        Painted(BakedModel original) { super(original); }
    }

    @Test
    void theWrapperIsItsOwnPass() {
        BakedModel[] wrapped = new BakedModel[1];
        wrapped[0] = (BakedModel) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BakedModel.class},
                (proxy, method, args) -> method.getName().equals("getRenderPasses") ? List.of(proxy, proxy) : null);
        Painted model = new Painted(wrapped[0]);
        assertEquals(1, model.getRenderPasses(null, true).size());
        assertEquals(true, model.getRenderPasses(null, true).get(0) == model);
    }
}
