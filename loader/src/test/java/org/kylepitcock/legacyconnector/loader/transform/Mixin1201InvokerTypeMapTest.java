package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * ATM8 client run 15: a 1.19.2 mixin invoker of the protected {@code ElementsModel.addQuads(context, builder, ModelBakery, sprites, state, location)}.
 * 1.21.1's method takes a ModelBaker and no location; the invoker is re-declared for it, the old parameters of the same type carried by position, the
 * baker supplied by the layer (the baker of the bake in progress), the bakery and the location dropped.
 */
class Mixin1201InvokerTypeMapTest {
    private static final String OLD = "(Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Lnet/neoforged/neoforge/client/model/IModelBuilder;"
            + "Lnet/minecraft/client/resources/model/ModelBakery;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;"
            + "Lnet/minecraft/resources/ResourceLocation;)V";
    private static final String NEW = "(Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Lnet/neoforged/neoforge/client/model/IModelBuilder;"
            + "Lnet/minecraft/client/resources/model/ModelBaker;Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;)V";

    @Test
    void addQuadsOfTheForge43ShapeGetsTheBakerSupplied() {
        String[] supply = new String[5];
        int[] from = Mixin1201.typeMap(Type.getArgumentTypes(OLD), Type.getArgumentTypes(NEW), supply);
        assertArrayEquals(new int[] {0, 1, -1, 3, 4}, from);
        assertEquals("org/kylepitcock/legacyconnector/v1_19_2/client/model/Bakery1192.baker", supply[2]);
    }

    @Test
    void aNewParameterWithoutSupplierIsNoMatch() {
        String[] supply = new String[2];
        assertNull(Mixin1201.typeMap(Type.getArgumentTypes("(I)V"), Type.getArgumentTypes("(ILnet/minecraft/core/BlockPos;)V"), supply));
    }
}
