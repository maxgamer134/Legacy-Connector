package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.junit.jupiter.api.Test;

/**
 * {@code event::register} in a 1.20.1 mod reaches ApiCompatClient, a direct call the Forge tail: both side-load {@code ns:item/path} for a legacy
 * {@code ns:path#inventory} (Botania's lexicon) and register a plain location as a standalone model.
 */
class RegisterAdditionalRef1201Test {
    private static ModelEvent.RegisterAdditional event(Set<ModelResourceLocation> models) throws Exception {
        for (Constructor<?> c : ModelEvent.RegisterAdditional.class.getDeclaredConstructors()) {
            if (c.getParameterCount() == 1 && Set.class.isAssignableFrom(c.getParameterTypes()[0])) {
                c.setAccessible(true);
                return (ModelEvent.RegisterAdditional) c.newInstance(models);
            }
        }
        throw new AssertionError("no RegisterAdditional(Set) constructor");
    }

    @Test
    void inventoryLocationThroughAMethodReferenceSideLoadsTheItemModel() throws Exception {
        Set<ModelResourceLocation> models = new HashSet<>();
        ApiCompatClient.registerAdditionalModel(event(models), new LegacyModelResourceLocation("mod", "book", "inventory"));
        assertEquals(Set.of(ModelResourceLocation.standalone(Identifier.fromNamespaceAndPath("mod", "item/book"))), models);
    }

    @Test
    void plainLocationIsAStandaloneModel() throws Exception {
        Set<ModelResourceLocation> models = new HashSet<>();
        ApiCompatClient.registerAdditionalModel(event(models), Identifier.fromNamespaceAndPath("mod", "block/extra"));
        assertEquals(Set.of(ModelResourceLocation.standalone(Identifier.fromNamespaceAndPath("mod", "block/extra"))), models);
    }
}
