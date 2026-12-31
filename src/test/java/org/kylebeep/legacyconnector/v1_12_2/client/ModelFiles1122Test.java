package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.compat.corelib.client.CoreLibModels1122;

/** Model files a library put into 1.12's model loader by name, which its mods ask for as {@code name#} without a blockstate file. */
class ModelFiles1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void none() {
        Models1122.setNamedFiles(Set.of());
    }

    /** The shape of the library's registration. */
    public static final class Handler {
        public static void registerAllSpecialModels(Consumer<ResourceLocation> models) {
            models.accept(new ResourceLocation("examplemod", "block/ring"));
            models.accept(new ResourceLocation("examplemod", "block/ring_on"));
        }
    }

    private static net.minecraft.resources.ResourceLocation id(String path) {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("examplemod", path);
    }

    @Test
    void theLibrarysModelsAreListed() throws ReflectiveOperationException {
        assertEquals(List.of(id("block/ring"), id("block/ring_on")), CoreLibModels1122.of(Handler.class));
    }

    @Test
    void aNamedFileIsFoundWithoutAVariant() {
        var name = new ModelResourceLocation(new ResourceLocation("examplemod", "block/ring"), "");
        var file = net.minecraft.client.resources.model.ModelResourceLocation.standalone(id("block/ring"));
        assertEquals(List.of(new net.minecraft.client.resources.model.ModelResourceLocation(id("block/ring"), "")), Models1122.modernLocations(name), "a name nobody put in");
        Models1122.setNamedFiles(Set.of(id("block/ring")));
        assertEquals(List.of(file), Models1122.modernLocations(name));
        var other = new ModelResourceLocation(new ResourceLocation("examplemod", "block/ring"), "inventory");
        assertEquals(List.of(new net.minecraft.client.resources.model.ModelResourceLocation(id("block/ring"), "inventory")), Models1122.modernLocations(other), "only the empty variant");
    }
}
