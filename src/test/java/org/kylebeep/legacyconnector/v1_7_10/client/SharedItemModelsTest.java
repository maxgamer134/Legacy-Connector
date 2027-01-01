package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Items with one generated model file share its model; a file from the player's pack is that item's alone. */
class SharedItemModelsTest {
    private static ResourceLocation item(String name) {
        return ResourceLocation.fromNamespaceAndPath("oldmod", name);
    }

    @Test
    void anItemOfThePlayersPackKeepsItsModelAndGivesItToNobody() {
        // whichever of them comes first
        for (var order : List.of(List.of("pack", "one", "two", "other"), List.of("one", "two", "pack", "other"))) {
            Map<ResourceLocation, String> files = new LinkedHashMap<>();
            Map<ModelResourceLocation, String> models = new LinkedHashMap<>();
            for (String name : order) {
                files.put(item(name), name.equals("other") ? "another file" : "egg");
                models.put(ModelResourceLocation.inventory(item(name)), "model of " + name);
            }
            assertEquals(1, SharedItemModels.share(files, models, id -> !id.equals(item("pack")), model -> true));
            assertEquals("model of pack", models.get(ModelResourceLocation.inventory(item("pack"))));
            assertEquals("model of one", models.get(ModelResourceLocation.inventory(item("one"))));
            assertEquals("model of one", models.get(ModelResourceLocation.inventory(item("two"))));
            assertEquals("model of other", models.get(ModelResourceLocation.inventory(item("other"))));
        }
    }

    @Test
    void onlyAMapThatMakesModelsWhenAskedIsLeftAlone() {
        assertFalse(SharedItemModels.madeWhenAsked(Map.of()));
        assertFalse(SharedItemModels.madeWhenAsked(Map.of("a", "b")));
        assertTrue(SharedItemModels.madeWhenAsked(new java.util.AbstractMap<String, String>() {
            @Override
            public java.util.Set<Map.Entry<String, String>> entrySet() {
                return java.util.Set.of();
            }

            @Override
            public boolean isEmpty() {
                return false;
            }
        }));
    }
}
