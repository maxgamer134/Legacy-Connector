package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** 1.20.1's baker read {@code ns:path#inventory} from {@code models/item/path.json} and a block state variant from the blockstate; so does the helper. */
class ModelBakerCalls1201Test {
    private final List<Object> asked = new ArrayList<>();
    private final UnbakedModel variantModel = proxy(UnbakedModel.class);
    private final UnbakedModel fileModel = proxy(UnbakedModel.class);
    private final ModelBaker baker = (ModelBaker) Proxy.newProxyInstance(ModelBaker.class.getClassLoader(), new Class<?>[] {ModelBaker.class}, (p, m, a) -> {
        switch (m.getName()) {
            case "getModel" -> {
                asked.add(a[0]);
                return fileModel;
            }
            case "getTopLevelModel" -> {
                asked.add(a[0]);
                return ((ModelResourceLocation) a[0]).variant().equals("facing=north") ? variantModel : null;
            }
            case "hashCode" -> {
                return 0;
            }
            default -> {
                return null;
            }
        }
    });

    private static <T> T proxy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> m.getName().equals("hashCode") ? 0 : null));
    }

    @Test
    void inventoryVariantReadsTheItemModelFile() {
        assertSame(fileModel, ModelBakerCalls1201.getModel(baker, new LegacyModelResourceLocation("mod", "lens", "inventory")));
        assertEquals(List.of(Identifier.fromNamespaceAndPath("mod", "item/lens")), asked);
    }

    @Test
    void blockStateVariantIsTheTopLevelModel() {
        assertSame(variantModel, ModelBakerCalls1201.getModel(baker, new LegacyModelResourceLocation("mod", "block", "facing=north")));
        assertEquals(List.of(new ModelResourceLocation(Identifier.fromNamespaceAndPath("mod", "block"), "facing=north")), asked);
    }

    @Test
    void unknownVariantFallsBackToThePlainFile() {
        assertSame(fileModel, ModelBakerCalls1201.getModel(baker, new LegacyModelResourceLocation("mod", "block", "lit=true")));
        assertEquals(Identifier.fromNamespaceAndPath("mod", "block"), asked.get(asked.size() - 1));
        assertEquals(Identifier.class, asked.get(asked.size() - 1).getClass());
    }

    @Test
    void plainLocationsPassThrough() {
        Identifier plain = Identifier.fromNamespaceAndPath("mod", "block/thing");
        assertSame(fileModel, ModelBakerCalls1201.getModel(baker, plain));
        assertEquals(List.of(plain), asked);
    }
}
