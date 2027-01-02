package org.kylebeep.legacyconnector.v1_15_2.client;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.Test;

/** Forge 31's {@code SubmodelModelData}, filled after it was made. */
class Submodels1152Test {
    @Test
    void aPartPutLaterIsInTheData() {
        CompositeModel.Data data = Submodels1152.create();
        ModelData part = ModelData.builder().build();
        String name = "handle";
        Submodels1152.put(data, name, part);
        assertSame(part, data.get(name));
    }
}
