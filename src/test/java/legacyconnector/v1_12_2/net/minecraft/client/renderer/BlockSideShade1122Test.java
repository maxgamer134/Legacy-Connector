package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.SimpleBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The colours Forge 1.12.2's BlockModelRenderer writes for a block's sides (renderQuadsFlat). */
class BlockSideShade1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The red, green and blue of the first corner of a white quad drawn on a side. */
    private static List<Integer> drawn(EnumFacing side, int tint, boolean diffuse, int blockColour) {
        int[] data = new int[28];
        for (int i = 0; i < 4; i++) data[i * 7 + 3] = -1;
        var quad = new BakedQuad(data, tint, side, null, diffuse, DefaultVertexFormats.BLOCK);
        var model = new SimpleBakedModel(List.of(quad), Map.of(), true, true, null, null, null);
        var block = new Block(Material.ROCK);
        var colours = new BlockColors();
        colours.registerBlockColorHandler((state, world, pos, index) -> blockColour, block);
        var buffer = new BufferBuilder(256);
        buffer.begin(7, DefaultVertexFormats.BLOCK);
        new BlockModelRenderer(colours).renderModelFlat(null, model, block.getDefaultState(), BlockPos.ORIGIN, buffer, false, 0);
        buffer.finishDrawing();
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < 3; i++) out.add(buffer.getByteBuffer().get(12 + i) & 255);
        return out;
    }

    @Test
    void eachSideHasItsShade() {
        assertEquals(List.of(255, 255, 255), drawn(EnumFacing.UP, -1, true, -1));
        assertEquals(List.of(204, 204, 204), drawn(EnumFacing.NORTH, -1, true, -1));
        assertEquals(List.of(204, 204, 204), drawn(EnumFacing.SOUTH, -1, true, -1));
        assertEquals(List.of(153, 153, 153), drawn(EnumFacing.EAST, -1, true, -1));
        assertEquals(List.of(153, 153, 153), drawn(EnumFacing.WEST, -1, true, -1));
        assertEquals(List.of(127, 127, 127), drawn(EnumFacing.DOWN, -1, true, -1));
    }

    @Test
    void aQuadThatAsksForNoneHasNone() {
        assertEquals(List.of(255, 255, 255), drawn(EnumFacing.DOWN, -1, false, -1));
    }

    @Test
    void theShadeGoesWithTheBlocksColour() {
        assertEquals(List.of(127, 0, 127), drawn(EnumFacing.DOWN, 0, true, 0xFF00FF));
        assertEquals(List.of(255, 0, 255), drawn(EnumFacing.DOWN, 0, false, 0xFF00FF));
    }
}
