package org.kylebeep.legacyconnector.v1_18_2.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Forge 1.18.2 kept its model loaders in a map: the second one under an id is the one that reads. */
class ModelLoaderReplaced1182Test {
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static IModelLoader1182<?> named(String name) {
        return (IModelLoader1182) new IModelLoader1182() {
            @Override
            public IModelGeometry1182 read(JsonDeserializationContext context, JsonObject json) {
                throw new IllegalStateException(name);
            }
        };
    }

    @Test
    void theSecondLoaderTakesThePlaceOfTheFirst() {
        Identifier id = Identifier.parse("testmod:loader_twice");
        ModelLoaderRegistry1182.registerLoader(id, named("first"));
        ModelLoaderRegistry1182.registerLoader(id, named("second"));
        assertEquals("second", assertThrows(IllegalStateException.class, () -> ModelLoaderRegistry1182.getModel(id, null, new JsonObject())).getMessage());
    }
}
