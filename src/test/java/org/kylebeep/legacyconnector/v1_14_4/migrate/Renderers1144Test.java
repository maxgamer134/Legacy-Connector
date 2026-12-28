package org.kylebeep.legacyconnector.v1_14_4.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Either;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** The parts of the 1.14 render members that need no window: atlas folders, texture names of JSON models, the frustum's planes. */
class Renderers1144Test {
    @Test
    void onlyTheBlocksAtlasIsTheTexturesFolder() {
        assertEquals("textures", Textures1144.basePath("textures/atlas/blocks.png"));
        assertEquals("textures/particle", Textures1144.basePath("textures/atlas/particles.png"));
        assertEquals("textures/painting", Textures1144.basePath("textures/atlas/paintings.png"));
        assertEquals("textures/mob_effect", Textures1144.basePath("textures/atlas/mob_effects.png"));
        assertEquals("textures/chest", Textures1144.basePath("textures/atlas/chest.png"));
    }

    @Test
    void textureNamesWriteThroughToTheModel() {
        Map<String, Either<Material, String>> model = new HashMap<>();
        Map<String, String> names = new TextureNames1144(model);
        names.put("all", "examplemod:block/stone");
        names.put("particle", "#all");
        assertEquals("examplemod:block/stone", model.get("all").left().orElseThrow().texture().toString());
        assertEquals("all", model.get("particle").right().orElseThrow());
        assertEquals("#all", names.get("particle"));
        assertEquals(Map.of("all", "examplemod:block/stone", "particle", "#all"), names);
        names.entrySet().forEach(e -> { if (e.getKey().equals("particle")) e.setValue("minecraft:block/dirt"); });
        assertEquals("minecraft:block/dirt", names.get("particle"));
        names.remove("all");
        assertEquals(1, model.size());
    }

    @Test
    void texturesOfAModelBuiltInCode() {
        var out = Textures1144.textures(Map.of("layer0", "examplemod:item/a", "layer1", "#layer0"));
        assertTrue(out.get("layer0").left().isPresent());
        assertEquals("layer0", out.get("layer1").right().orElseThrow());
    }

    @Test
    void aWhiteFlashIsTheOverlaysWhite() {
        assertEquals(0.0F, Renderers1144.whiteOverlay(0));
        assertEquals(0.0F, Renderers1144.whiteOverlay(0x00FFFFFF));
        assertEquals(8 / 15.0F, Renderers1144.whiteOverlay(0x66FFFFFF)); // four tenths of white
        assertEquals(1.0F, Renderers1144.whiteOverlay(0xFFFFFFFF));
        assertEquals(0.0F, Renderers1144.whiteOverlay(0x80FF0000));
    }

    @Test
    void frustumPlanes() {
        // 90 degrees both ways, looking along -z, from 1 to 100
        FrustumData1144 data = new FrustumData1144();
        Matrix4f projection = new Matrix4f().perspective((float) Math.PI / 2, 1.0F, 1.0F, 100.0F);
        data.set(projection, new Matrix4f());
        assertTrue(data.pointInFrustum(0, 0, -10));
        assertFalse(data.pointInFrustum(0, 0, 10));
        assertFalse(data.pointInFrustum(20, 0, -10));
        assertTrue(data.sphereInFrustum(12, 0, -10, 3));
        assertTrue(data.cubeInFrustum(-1, -1, -11, 1, 1, -10));
        assertTrue(data.cubeFullyInFrustum(-1, -1, -11, 1, 1, -10));
        assertTrue(data.cubeInFrustum(-1, -1, -2, 1, 1, 5));
        assertFalse(data.cubeFullyInFrustum(-1, -1, -2, 1, 1, 5));
        assertFalse(data.isVisible(new AABB(50, 0, -10, 51, 1, -9)));
        // 1.14's order: right, left, bottom, top, far, near; a point 10 ahead is inside all, one far right only outside the first
        for (float[] p : data.frustumData) assertTrue(p[2] * -10 + p[3] > 0);
        assertTrue(data.frustumData[0][0] * 50 + data.frustumData[0][2] * -10 + data.frustumData[0][3] < 0);
        assertTrue(data.frustumData[1][0] * 50 + data.frustumData[1][2] * -10 + data.frustumData[1][3] > 0);
        assertTrue(data.frustumData[4][2] * -200 + data.frustumData[4][3] < 0);
        assertTrue(data.frustumData[5][2] * -0.5F + data.frustumData[5][3] < 0);
        assertArrayEquals(projection.get(new float[16]), data.projectionMatrix);
    }
}
