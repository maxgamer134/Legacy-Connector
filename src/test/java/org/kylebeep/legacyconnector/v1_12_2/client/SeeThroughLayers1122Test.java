package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 model written in code that draws a frame a little larger than the pane under it, in one plane: 1.12.2's see-through layer wrote no depth. */
class SeeThroughLayers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BakedQuad north(float min, float max) {
        float[][] corners = {{max, max}, {max, min}, {min, min}, {min, max}};
        int[] data = new int[28];
        for (int i = 0; i < 4; i++) {
            data[i * 7] = Float.floatToRawIntBits(corners[i][0]);
            data[i * 7 + 1] = Float.floatToRawIntBits(corners[i][1]);
            data[i * 7 + 3] = 0x80FFFFFF;
        }
        return new BakedQuad(data, -1, EnumFacing.NORTH, null);
    }

    private static List<Float> planes(RenderType type) {
        List<BakedQuad> drawn = List.of(north(0, 1), north(-0.003F, 1.003F));
        var model = (IBakedModel) Proxy.newProxyInstance(IBakedModel.class.getClassLoader(), new Class<?>[] {IBakedModel.class},
                (self, method, args) -> method.getReturnType() == List.class ? drawn : method.getReturnType() == boolean.class ? (Object) false : null);
        return new Models1122.ModernView(model).getQuads(null, Direction.NORTH, RandomSource.create(0), ModelData.EMPTY, type).stream()
                .map(q -> Float.intBitsToFloat(q.getVertices()[2])).toList();
    }

    @Test
    void theFrameIsLiftedOffThePane() {
        assertEquals(List.of(0.0F, -0.003F), planes(RenderType.translucent()));
    }

    /** The solid and cut-out layers wrote depth in 1.12.2 as well: what flickered there is the mod's own. */
    @Test
    void theOtherLayersStay() {
        assertEquals(List.of(0.0F, 0.0F), planes(RenderType.cutout()));
        assertEquals(List.of(0.0F, 0.0F), planes(RenderType.solid()));
    }
}
