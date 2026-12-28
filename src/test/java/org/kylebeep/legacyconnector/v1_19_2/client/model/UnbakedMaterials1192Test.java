package org.kylebeep.legacyconnector.v1_19_2.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** 1.19.2's {@code getMaterials} on a plain block model: the textures of its slots and its parents' (mods scan them for their own metadata). */
class UnbakedMaterials1192Test {
    @Test
    void aBlockModelAnswersTheTexturesOfItsSlotsAndParents() {
        BlockModel parent = BlockModel.fromString("{\"textures\": {\"particle\": \"#all\", \"side\": \"m:block/side\"}}");
        BlockModel child = BlockModel.fromString("{\"parent\": \"m:block/parent\", \"textures\": {\"all\": \"m:block/frame\"}}");
        Map<Identifier, UnbakedModel> models = Map.of(Identifier.parse("m:block/parent"), parent);
        var materials = UnbakedModels1192.callGetMaterials(child, models::get, new HashSet<>());
        assertEquals(List.of("m:block/frame", "m:block/side"),
                materials.stream().map(SpriteId::texture).map(Identifier::toString).sorted().distinct().collect(Collectors.toList()));
    }
}
