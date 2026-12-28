package org.kylebeep.legacyconnector.core.client;

import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;

/**
 * Names the textures that drawing asks for and that are not there, for the drawing survey: a sprite an atlas answers with its missing sprite, a texture
 * the texture manager answers with the missing texture, and the missing sprite in a block's baked quads. The two lookups are heard by
 * {@code TextureAtlasMissingSurveyMixin} and {@code TextureManagerMissingSurveyMixin}, and only while {@link #watching} is set.
 */
public final class MissingTextures {
    /** Whether the lookups are written down; false in every normal game. */
    public static volatile boolean watching;

    private static final Set<String> ASKED = new TreeSet<>();

    private MissingTextures() {}

    /** Hears lookups from now on, with nothing written down yet. */
    public static void watch() {
        take();
        watching = true;
    }

    public static void stop() {
        watching = false;
        take();
    }

    /** What was asked for in vain since the last call. */
    public static Set<String> take() {
        synchronized (ASKED) {
            Set<String> asked = new TreeSet<>(ASKED);
            ASKED.clear();
            return asked;
        }
    }

    /** An atlas answered its missing sprite for {@code name}. */
    public static void sprite(Identifier atlas, Identifier name) {
        if (name == null || !name.equals(MissingTextureAtlasSprite.getLocation())) add(name + " in " + atlas);
    }

    /** The texture manager answered {@code texture} for {@code name}. */
    public static void texture(Identifier name, AbstractTexture texture) {
        if (texture == MissingTextureAtlasSprite.getTexture() && !MissingTextureAtlasSprite.getLocation().equals(name)) add(String.valueOf(name));
    }

    static void add(String name) {
        synchronized (ASKED) {
            ASKED.add(name);
        }
    }

    /** The first state of {@code block} whose model shows the missing sprite on a face, or null. States beyond {@code most} are not looked at. */
    public static BlockState inModel(Block block, int most) {
        var shaper = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
        RandomSource random = RandomSource.create(0);
        int n = 0;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            if (n++ >= most) break;
            // what is never drawn from its model may name anything there
            if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) continue;
            BakedModel model = shaper.getBlockModel(state);
            if (shows(model, state, null, random)) return state;
            for (Direction side : Direction.values()) if (shows(model, state, side, random)) return state;
        }
        return null;
    }

    private static boolean shows(BakedModel model, BlockState state, Direction side, RandomSource random) {
        random.setSeed(42);
        for (BakedQuad quad : model.getQuads(state, side, random, ModelData.EMPTY, null)) {
            TextureAtlasSprite sprite = quad.materialInfo().sprite();
            if (sprite != null && MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name()) && !flat(quad)) return true;
        }
        return false;
    }

    /**
     * A quad without area (the edge faces of a zero-thickness plane, which modelling tools often give the {@code #missing} texture): it draws nothing,
     * so the missing texture on it is never seen.
     */
    public static boolean flat(BakedQuad quad) {
        int[] v = quad.getVertices();
        int stride = v.length / 4;
        if (stride < 3) return false;
        float[][] p = new float[4][3];
        for (int i = 0; i < 4; i++) for (int c = 0; c < 3; c++) p[i][c] = Float.intBitsToFloat(v[i * stride + c]);
        // twice the area: the cross product of the two diagonals
        float ax = p[2][0] - p[0][0], ay = p[2][1] - p[0][1], az = p[2][2] - p[0][2];
        float bx = p[3][0] - p[1][0], by = p[3][1] - p[1][1], bz = p[3][2] - p[1][2];
        float cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
        return cx * cx + cy * cy + cz * cz < 1.0e-10f;
    }
}
