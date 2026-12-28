package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** 1.16 shapes of the level and item renderer members the layer answers (round 10, the level part). */
class LevelRender1165Test {
    @Test
    void anOverrideKeepsItsPropertiesInOrder() {
        Map<Identifier, Float> predicates = new LinkedHashMap<>();
        predicates.put(Identifier.parse("m:pull"), 0.65F);
        predicates.put(Identifier.parse("m:pulling"), 1.0F);
        ItemOverride override = new ItemOverride(Identifier.parse("m:item/bow_2"), LevelRender1165.overridePredicates(predicates));
        assertEquals(predicates, LevelRender1165.overrideMap(override));
        assertEquals(List.of("m:pull", "m:pulling"), override.getPredicates().map(p -> p.getProperty().toString()).toList());
    }

    @Test
    void theFrustumPlanesAre16sNormalizedAxisRows() {
        // view and projection the identity: 1.16's planes are the axis vectors with w = 1, normalized as 4-vectors
        Vector4f[] planes = LevelRender1165.frustumData(new Frustum(new Matrix4f(), new Matrix4f()));
        assertEquals(6, planes.length);
        float h = (float) (1.0 / Math.sqrt(2.0));
        Vector4f[] expected = {new Vector4f(-h, 0, 0, h), new Vector4f(h, 0, 0, h), new Vector4f(0, -h, 0, h), new Vector4f(0, h, 0, h),
                new Vector4f(0, 0, -h, h), new Vector4f(0, 0, h, h)};
        for (int i = 0; i < 6; i++) {
            assertEquals(expected[i].x, planes[i].x, 1.0E-5F, "plane " + i + " x");
            assertEquals(expected[i].y, planes[i].y, 1.0E-5F, "plane " + i + " y");
            assertEquals(expected[i].z, planes[i].z, 1.0E-5F, "plane " + i + " z");
            assertEquals(expected[i].w, planes[i].w, 1.0E-5F, "plane " + i + " w");
        }
    }

    @Test
    void theFrustumPlanesFollowTheProjection() {
        // a projection scaling x by 2: the left plane is (-2, 0, 0, 1) normalized
        Matrix4f projection = new Matrix4f().scale(2.0F, 1.0F, 1.0F);
        Vector4f left = LevelRender1165.frustumData(new Frustum(new Matrix4f(), projection))[0];
        float n = (float) Math.sqrt(5.0);
        assertEquals(-2.0F / n, left.x, 1.0E-5F);
        assertEquals(1.0F / n, left.w, 1.0E-5F);
    }
}
