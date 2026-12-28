package legacyconnector.v1_20_1.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/** The bakery shim keeps its static shape (jars link against it); a 1.18.2 jar's instance call of getSpecialModels goes to ClientHooks1182. */
class ForgeModelBakeryShapeTest {
    @Test
    void theShimsMembersStayStaticAndTheInstanceFormHasAHelper() throws Exception {
        assertTrue(Modifier.isStatic(ForgeModelBakery.class.getMethod("getSpecialModels").getModifiers()));
        assertTrue(Modifier.isStatic(org.kylebeep.legacyconnector.v1_18_2.client.ClientHooks1182.class.getMethod("specialModels", ForgeModelBakery.class).getModifiers()));
        assertTrue(Modifier.isStatic(ForgeModelBakery.class.getMethod("addSpecialModel", net.minecraft.resources.Identifier.class).getModifiers()));
        assertTrue(Modifier.isStatic(ForgeModelBakery.class.getMethod("specialModels").getModifiers()));
    }

    /** Forge 37-40's set was the bakery's own: a mod adds its sub-models to it while its geometry is read (Integrated Dynamics' variable model). */
    @Test
    void addingToTheSpecialModelsAsksForTheModel() {
        net.minecraft.resources.Identifier model = net.minecraft.resources.Identifier.fromNamespaceAndPath("lctest", "block/special_view_" + System.nanoTime());
        assertTrue(ForgeModelBakery.getSpecialModels().add(model));
        assertFalse(ForgeModelBakery.getSpecialModels().add(model));
        assertTrue(ForgeModelBakery.specialModels().contains(model));
        assertTrue(org.kylebeep.legacyconnector.v1_18_2.client.ClientHooks1182.specialModels(null).contains(model));
    }
}
