package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Materials a 1.19.2 mod adds to ModelBakery.UNREFERENCED_TEXTURES (chest renderers) are recorded for their atlas. */
class UnreferencedTextures1192Test {
    @Test
    void addedMaterialsAreRecordedPerAtlas() {
        ResourceLocation chests = ResourceLocation.withDefaultNamespace("textures/atlas/chest.png");
        ResourceLocation blocks = ResourceLocation.withDefaultNamespace("textures/atlas/blocks.png");
        var set = UnreferencedTextures1192.materials();
        set.addAll(List.of(new Material(chests, ResourceLocation.fromNamespaceAndPath("m", "entity/chest/oak")),
                new Material(blocks, ResourceLocation.fromNamespaceAndPath("m", "block/frame"))));
        assertEquals(List.of(ResourceLocation.fromNamespaceAndPath("m", "entity/chest/oak")), UnreferencedTextures1192.texturesFor(chests));
        assertEquals(List.of(ResourceLocation.fromNamespaceAndPath("m", "block/frame")), UnreferencedTextures1192.texturesFor(blocks));
    }
}
