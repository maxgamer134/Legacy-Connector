package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import it.unimi.dsi.fastutil.ints.IntList;
import org.junit.jupiter.api.Test;

/**
 * {@code VertexFormat.offsets} of 1.20.1 is indexed in element order: mods copy Forge's quad transformer, which looks an element up
 * with {@code getElements().indexOf(element)} and reads that index of the list. Handing out 1.21.1's array indexed by element id
 * made the lightmap offset of the block format -1 (overlay, absent there), so an emissive transform wrote the light over each
 * vertex's x and baked quads collapsed onto one plane.
 */
class VertexFormatOffsets1201Test {

    private static int legacyOffsetInInts(IntList offsets, VertexFormat format, VertexFormatElement element) {
        int index = format.getElements().indexOf(element);
        return index < 0 ? -1 : offsets.getInt(index) / 4;
    }

    @Test
    void mixinAccessorAnswersOffsetsInElementOrder() {
        VertexFormat block = DefaultVertexFormat.BLOCK;
        for (IntList offsets : new IntList[] {Round6Compat.vertexFormatOffsets(block), Round15ClientCompat.vertexFormatOffsets(block)}) {
            assertEquals(block.getElements().size(), offsets.size());
            assertEquals(0, legacyOffsetInInts(offsets, block, VertexFormatElement.POSITION));
            assertEquals(3, legacyOffsetInInts(offsets, block, VertexFormatElement.COLOR));
            assertEquals(4, legacyOffsetInInts(offsets, block, VertexFormatElement.UV0));
            assertEquals(6, legacyOffsetInInts(offsets, block, VertexFormatElement.UV2), "the lightmap must not alias the position");
            assertEquals(7, legacyOffsetInInts(offsets, block, VertexFormatElement.NORMAL));
        }
    }
}
