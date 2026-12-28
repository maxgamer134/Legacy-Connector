package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Minecraft 1.6.4 and older drew the see-through layer of the world twice with fancy graphics: once for the depth only, then in colour, so that of
 * several see-through faces behind each other only the nearest was seen. Since 1.7 the layer is sorted and every face in it is seen. A mod that draws
 * the faces between two of its glass blocks, with an edge on each, had one frame around a whole wall then; now every block in it shows its own (#721).
 * From outside, the face between two full blocks is always behind the outer face of one of them: it is left out of the mesh.
 */
public final class FrontmostLayer {
    private static final Direction[] SIDES = Direction.values();
    /** What a renderer lifts an edge off its face, so that both are seen. */
    private static final float LIFT = 0.02F;

    private FrontmostLayer() {}

    /** The sides (bit = {@link Direction#get3DDataValue}) on which the very same block follows. */
    public static int sameAround(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        int sides = 0;
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (Direction d : SIDES) if (level.getBlockState(next.setWithOffset(pos, d)) == state) sides |= 1 << d.get3DDataValue();
        return sides;
    }

    /**
     * {@code quads} (positions within the block) without what lies on the {@code sides} the same block follows on. A side stays unless one quad fills
     * it: a pane or a pipe does not hide what is behind it.
     */
    public static List<BakedQuad> seen(List<BakedQuad> quads, int sides) {
        if (sides == 0 || quads.isEmpty()) return quads;
        int hidden = 0;
        for (Direction d : SIDES) {
            if ((sides & 1 << d.get3DDataValue()) == 0) continue;
            for (BakedQuad quad : quads) {
                if (liesOn(quad, d) && fills(quad, d)) {
                    hidden |= 1 << d.get3DDataValue();
                    break;
                }
            }
        }
        if (hidden == 0) return quads;
        List<BakedQuad> out = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            boolean kept = true;
            for (Direction d : SIDES) if ((hidden & 1 << d.get3DDataValue()) != 0 && liesOn(quad, d)) kept = false;
            if (kept) out.add(quad);
        }
        return out;
    }

    private static boolean liesOn(BakedQuad quad, Direction d) {
        float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
        for (int corner = 0; corner < 4; corner++) if (Math.abs(at(quad, corner, d.getAxis().ordinal()) - plane) > LIFT) return false;
        return true;
    }

    private static boolean fills(BakedQuad quad, Direction d) {
        for (int axis = 0; axis < 3; axis++) {
            if (axis == d.getAxis().ordinal()) continue;
            float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
            for (int corner = 0; corner < 4; corner++) {
                min = Math.min(min, at(quad, corner, axis));
                max = Math.max(max, at(quad, corner, axis));
            }
            if (min > LIFT || max < 1.0F - LIFT) return false;
        }
        return true;
    }

    private static float at(BakedQuad quad, int corner, int axis) {
        int[] data = quad.getVertices();
        return Float.intBitsToFloat(data[corner * (data.length / 4) + axis]);
    }
}
