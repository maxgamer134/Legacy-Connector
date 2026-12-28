package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.lighting.QuadLighter;
import net.neoforged.neoforge.client.model.lighting.SmoothQuadLighter;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/**
 * Forge drew block models with its own light pipeline by default up to 1.14.4 ({@code forgeLightPipelineEnabled}; from 1.15 on it is off): every corner
 * of a face is lit and shaded by its own place and normal. The game's way, made for faces of a cube, gives a slanted face one shade and the light of the side
 * it leans to, and it hands the light of the four corners out by their order in the face, which only a baked box keeps: the triangles of a barrel's side had
 * dark diagonals. Lists with a face that differs are drawn by NeoForge's version of that pipeline, for the blocks of those mods only; a rectangle on the side
 * of the cube with its corners in the game's order looks the same either way, and lists of such faces stay with the game.
 */
public final class CornerLight1122 {
    private static final ThreadLocal<QuadLighter> SMOOTH = ThreadLocal.withInitial(() -> new SmoothQuadLighter(colors()));
    private static final ThreadLocal<QuadLighter> FLAT = ThreadLocal.withInitial(() -> new FlatLight1122(colors()));
    private static final int INTS = 8, NORMAL = 7;
    /** 127 is exactly along the axis; a packed normal may have lost a little. */
    private static final int STRAIGHT = 125;
    private static final float SAME_PLACE = 1.0E-4F;

    private static final Set<String> IN_PLACE = inPlace(Flags.FORGE1201_SOURCES.get(""));
    private static final Map<Block, Boolean> KNOWN = new ConcurrentHashMap<>();

    private CornerLight1122() {}

    private static BlockColors colors() {
        Minecraft game = Minecraft.getInstance();
        return game != null ? game.getBlockColors() : new BlockColors(); // no game: a unit test
    }

    /** The ids of the mods made for 1.13.2 and 1.14.4 in the loader's list ({@code id=version,...}). */
    static Set<String> inPlace(String sources) {
        Set<String> ids = new HashSet<>();
        for (String entry : sources.split(",")) {
            int eq = entry.indexOf('=');
            if (eq > 0 && (entry.endsWith("=1.13.2") || entry.endsWith("=1.14.4"))) ids.add(entry.substring(0, eq));
        }
        return Set.copyOf(ids);
    }

    static boolean applies(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof Legacy1122Block) return true;
        return !IN_PLACE.isEmpty() && KNOWN.computeIfAbsent(block, b -> IN_PLACE.contains(BuiltInRegistries.BLOCK.getKey(b).getNamespace()));
    }

    /**
     * Draws the whole list corner by corner when one of its faces needs it, and leaves nothing for the game; else the game draws all of it. Never some here
     * and some there: faces in one plane show in the order they are written, so an overlay would end up under its base.
     */
    public static List<BakedQuad> draw(List<BakedQuad> quads, boolean smooth, BlockAndTintGetter level, BlockState state, BlockPos pos, PoseStack pose,
            VertexConsumer out, int overlay) {
        if (quads.isEmpty() || !applies(state) || !needed(quads, smooth)) return quads;
        QuadLighter even = null, flat = null;
        try {
            for (int i = 0; i < quads.size(); i++) {
                BakedQuad quad = quads.get(i);
                QuadLighter lighter;
                if (smooth && quad.materialInfo().ambientOcclusion()) {
                    if (even == null) (even = SMOOTH.get()).setup(level, pos, state);
                    lighter = even;
                } else {
                    if (flat == null) (flat = FLAT.get()).setup(level, pos, state);
                    lighter = flat;
                }
                lighter.process(out, pose.last(), quad, overlay);
            }
        } finally {
            if (even != null) even.reset();
            if (flat != null) flat.reset();
        }
        return List.of();
    }

    /** Whether a face of the list looks different the game's way. By {@code get} only: a model of several parts gives a list of NeoForge's that throws on {@code subList}. */
    static boolean needed(List<BakedQuad> quads, boolean smooth) {
        for (int i = 0; i < quads.size(); i++) {
            if (differs(quads.get(i), smooth)) return true;
        }
        return false;
    }

    private static boolean differs(BakedQuad quad, boolean smooth) {
        return slanted(quad) || smooth && quad.materialInfo().ambientOcclusion() && (setBack(quad) || !cornersInOrder(quad));
    }

    /** Whether a straight face lies inside the cube (the sides of a pipe): Forge took its light between the two places it lies between, the game takes one. */
    static boolean setBack(BakedQuad quad) {
        int[] v = quad.getVertices();
        if (v.length < INTS * 4) return false;
        Direction side = quad.direction();
        return Math.abs(at(v, 0, side.getAxis().ordinal()) - (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0)) > SAME_PLACE;
    }

    /** Whether the corners are those of a rectangle in the order the game bakes them in ({@link FaceInfo}); a triangle or a face of a mod's own model is not. */
    static boolean cornersInOrder(BakedQuad quad) {
        int[] v = quad.getVertices();
        if (v.length < INTS * 4) return true;
        FaceInfo order = FaceInfo.fromFacing(quad.direction());
        for (int axis = 0; axis < 3; axis++) {
            float a = at(v, 0, axis), b = at(v, 1, axis), c = at(v, 2, axis), d = at(v, 3, axis);
            float min = Math.min(Math.min(a, b), Math.min(c, d)), max = Math.max(Math.max(a, b), Math.max(c, d));
            for (int i = 0; i < 4; i++) {
                FaceInfo.VertexInfo corner = order.getVertexInfo(i);
                int side = axis == 0 ? corner.xFace : axis == 1 ? corner.yFace : corner.zFace;
                boolean high = Direction.from3DDataValue(side).getAxisDirection() == Direction.AxisDirection.POSITIVE;
                if (Math.abs(at(v, i, axis) - (high ? max : min)) > SAME_PLACE) return false;
            }
        }
        return true;
    }

    /** Whether a corner's normal (the face's own where the model gives none) points anywhere but straight out of the side the face is said to be on. */
    static boolean slanted(BakedQuad quad) {
        int[] v = quad.getVertices();
        if (v.length < INTS * 4) return false;
        Direction side = quad.direction();
        int shift = side.getAxis().ordinal() * 8, sign = side.getAxisDirection().getStep();
        if ((v[NORMAL] & 0xFFFFFF) == 0) return slantedPlane(v, side);
        for (int i = 0; i < 4; i++) {
            int normal = v[i * INTS + NORMAL];
            if ((normal & 0xFFFFFF) != 0 && (byte) (normal >> shift) * sign < STRAIGHT) return true;
        }
        return false;
    }

    private static boolean slantedPlane(int[] v, Direction side) {
        float ax = at(v, 1, 0) - at(v, 0, 0), ay = at(v, 1, 1) - at(v, 0, 1), az = at(v, 1, 2) - at(v, 0, 2);
        float bx = at(v, 2, 0) - at(v, 0, 0), by = at(v, 2, 1) - at(v, 0, 1), bz = at(v, 2, 2) - at(v, 0, 2);
        float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (!(length > 1.0E-9F)) return false; // no area: nothing to see
        return (x * side.getStepX() + y * side.getStepY() + z * side.getStepZ()) / length * 127 < STRAIGHT;
    }

    private static float at(int[] v, int corner, int axis) {
        return Float.intBitsToFloat(v[corner * INTS + axis]);
    }
}
