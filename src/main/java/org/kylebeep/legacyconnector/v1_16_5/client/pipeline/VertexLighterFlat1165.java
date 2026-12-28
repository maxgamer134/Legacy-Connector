package org.kylebeep.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.List;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.lighting.FlatQuadLighter;
import net.neoforged.neoforge.client.model.lighting.SmoothQuadLighter;

/**
 * Forge 36's {@code VertexLighterFlat}: lights the quads piped through it for the block in {@link #blockInfo} (tint colour, light, diffuse shading) and
 * passes them on to the parent consumer. The light comes from NeoForge 21.1's quad lighters, the successors of Forge 36's: {@code FlatQuadLighter} here
 * (the light of the block the face looks into, the block's own inside it), {@code SmoothQuadLighter} in {@link VertexLighterSmoothAo1165} (smooth light
 * and ambient occlusion). Forge 36's steps and override points are kept: per vertex {@link #updateLightmap} (light levels 0..1, Forge 36's scale; the
 * quad's own light wins where it is brighter), {@link #updateColor} (the tint), then the diffuse shade of the normal: the level's, as 1.21.1 shades
 * blocks (Forge 36's {@code diffuseLight} outside dimensions with constant ambient light). The lightmap leaves in the pipeline's own scale (that of
 * {@link LightUtil1165#unpack}), so the parent packs the light 1.21.1 draws. 1.21.1 has no element pipeline that would pipe a world's quads through a
 * lighter; mods drive it themselves.
 */
public class VertexLighterFlat1165 extends QuadGatheringTransformer1165 {
    /** The quad lightmap's scale (a packed coordinate over 32767, as {@code unpack} reads a short) times this is Forge 36's 0..1 light level. */
    private static final float LIGHTMAP_RESCALE = Math.nextAfter(32767.0F / 240.0F, 0.0);

    protected final BlockInfo1165 blockInfo;
    private final Light light;
    private int tint = -1;
    private boolean diffuse = true;
    protected int posIndex = -1;
    protected int normalIndex = -1;
    protected int colorIndex = -1;
    protected int lightmapIndex = -1;
    protected VertexFormat baseFormat;
    /** Forge 36's {@code setTransform}: positions and normals leave through this pose (null: as they came). */
    protected com.mojang.blaze3d.vertex.PoseStack.Pose pose;
    /** Whether {@link #light} is set up for the block in {@link #blockInfo} (false without a level and position). */
    private boolean lit;

    public VertexLighterFlat1165(BlockColors colors) {
        this(colors, new Flat(colors));
    }

    VertexLighterFlat1165(BlockColors colors, Light light) {
        this.blockInfo = new BlockInfo1165(colors);
        this.light = light;
    }

    /** NeoForge's lighter as the steps of Forge 36's: set up for a block, then the light and the brightness at a point of it. */
    interface Light {
        void setup(BlockAndTintGetter level, BlockPos pos, BlockState state);

        void reset();

        /** The brightness at a point ({@code x, y, z} relative to the block's centre): ambient occlusion for the smooth lighter, 1 for the flat one. */
        float brightness(float[] position);

        /** The packed lightmap at a point, for a face with that normal (each axis -127..127). */
        int lightmap(float[] position, byte[] normal);
    }

    static final class Flat extends FlatQuadLighter implements Light {
        Flat(BlockColors colors) {
            super(colors);
        }

        @Override
        public float brightness(float[] position) {
            return calculateBrightness(position);
        }

        @Override
        public int lightmap(float[] position, byte[] normal) {
            return calculateLightmap(position, normal);
        }
    }

    static final class Smooth extends SmoothQuadLighter implements Light {
        Smooth(BlockColors colors) {
            super(colors);
        }

        @Override
        public float brightness(float[] position) {
            return calculateBrightness(position);
        }

        @Override
        public int lightmap(float[] position, byte[] normal) {
            return calculateLightmap(position, normal);
        }

        float interpolate(float[][][][] lightMatrix, float x, float y, float z) {
            return calcLightmap(lightMatrix, x, y, z);
        }
    }

    Light light() {
        return light;
    }

    @Override
    public void setParent(IVertexConsumer1165 parent) {
        super.setParent(parent);
        setVertexFormat(parent.getVertexFormat());
    }

    @Override
    public void setVertexFormat(VertexFormat format) {
        super.setVertexFormat(format);
        baseFormat = format;
        posIndex = normalIndex = colorIndex = lightmapIndex = -1;
        List<VertexFormatElement> elements = format.getElements();
        for (int i = 0; i < elements.size(); i++) {
            VertexFormatElement e = elements.get(i);
            switch (e.usage()) {
                case POSITION -> posIndex = i;
                case NORMAL -> normalIndex = i;
                case COLOR -> colorIndex = i;
                case UV -> {
                    if (e.index() == 2) lightmapIndex = i;
                }
                default -> {
                }
            }
        }
    }

    @Override
    protected void processQuad() {
        float[][] position = quadData[posIndex];
        float[][] normal = normalIndex >= 0 && dataLength[normalIndex] >= 3 && !zero(quadData[normalIndex][0]) ? quadData[normalIndex] : faceNormal(position);
        float[][] color = colorIndex >= 0 ? quadData[colorIndex] : new float[][] {{1, 1, 1, 1}, {1, 1, 1, 1}, {1, 1, 1, 1}, {1, 1, 1, 1}};
        float[][] lightmap = lightmapIndex >= 0 ? quadData[lightmapIndex] : new float[4][4];
        boolean ownLight = lightmapIndex >= 0 && dataLength[lightmapIndex] > 1;
        int multiplier = tint != -1 ? blockInfo.getColorMultiplier(tint) : -1;
        prepareLight();
        List<VertexFormatElement> elements = parent.getVertexFormat().getElements();
        for (int v = 0; v < 4; v++) {
            position[v][0] += blockInfo.getShx();
            position[v][1] += blockInfo.getShy();
            position[v][2] += blockInfo.getShz();
            float x = position[v][0] - .5f + normal[v][0] * .5f;
            float y = position[v][1] - .5f + normal[v][1] * .5f;
            float z = position[v][2] - .5f + normal[v][2] * .5f;
            float blockLight = lightmap[v][0] * LIGHTMAP_RESCALE;
            float skyLight = lightmap[v][1] * LIGHTMAP_RESCALE;
            updateLightmap(normal[v], lightmap[v], x, y, z);
            if (ownLight) {
                if (blockLight > lightmap[v][0]) lightmap[v][0] = blockLight;
                if (skyLight > lightmap[v][1]) lightmap[v][1] = skyLight;
            }
            updateColor(normal[v], color[v], x, y, z, tint, multiplier);
            if (diffuse) {
                float d = shade(normal[v]);
                for (int i = 0; i < 3; i++) color[v][i] *= d;
            }
            if (pose != null) {
                org.joml.Vector4f p = pose.pose().transform(new org.joml.Vector4f(position[v][0], position[v][1], position[v][2], 1));
                position[v][0] = p.x();
                position[v][1] = p.y();
                position[v][2] = p.z();
                org.joml.Vector3f n = pose.normal().transform(new org.joml.Vector3f(normal[v][0], normal[v][1], normal[v][2]));
                normal[v][0] = n.x();
                normal[v][1] = n.y();
                normal[v][2] = n.z();
            }
            float[] lightOut = {lightmap[v][0] / LIGHTMAP_RESCALE, lightmap[v][1] / LIGHTMAP_RESCALE, 0, 0};
            for (int e = 0; e < elements.size(); e++) {
                VertexFormatElement element = elements.get(e);
                switch (element.usage()) {
                    case POSITION -> parent.put(e, position[v]);
                    case NORMAL -> parent.put(e, normal[v]);
                    case COLOR -> parent.put(e, color[v]);
                    case UV -> parent.put(e, element.index() == 2 ? lightOut : quadData[e][v]);
                    default -> parent.put(e, quadData[e][v]);
                }
            }
        }
        tint = -1;
    }

    /** Sets the lighter up for the block in {@link #blockInfo}; without a level and position nothing is lit (the quad keeps its own light). */
    private void prepareLight() {
        BlockAndTintGetter level = blockInfo.getWorld();
        BlockPos pos = blockInfo.getBlockPos();
        lit = level != null && pos != null;
        if (lit) light.setup(level, pos, blockInfo.getState() != null ? blockInfo.getState() : level.getBlockState(pos));
    }

    private static boolean zero(float[] n) {
        return n[0] == 0 && n[1] == 0 && n[2] == 0;
    }

    private static float[][] faceNormal(float[][] p) {
        float ax = p[2][0] - p[0][0], ay = p[2][1] - p[0][1], az = p[2][2] - p[0][2];
        float bx = p[3][0] - p[1][0], by = p[3][1] - p[1][1], bz = p[3][2] - p[1][2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 0) {
            nx /= len;
            ny /= len;
            nz /= len;
        }
        float[][] n = new float[4][4];
        for (int v = 0; v < 4; v++) {
            n[v][0] = nx;
            n[v][1] = ny;
            n[v][2] = nz;
        }
        return n;
    }

    /** The diffuse shade of a face with this normal: the level's (1.21.1's shading of blocks), Forge 36's {@code diffuseLight} without a level. */
    private float shade(float[] normal) {
        BlockAndTintGetter level = blockInfo.getWorld();
        return level != null ? level.getShade(normal[0], normal[1], normal[2], true) : LightUtil1165.diffuseLight(normal[0], normal[1], normal[2]);
    }

    /** The normal as the lighter reads it: each axis -127..127. */
    static byte[] normalBytes(float[] normal) {
        return new byte[] {(byte) Math.round(normal[0] * 127), (byte) Math.round(normal[1] * 127), (byte) Math.round(normal[2] * 127)};
    }

    /**
     * Forge 36's light step: the vertex's block and sky light (levels over 15, 0..1) at {@code x, y, z} (the vertex moved half a block along its normal,
     * relative to the block's centre), from the lighter. Without a level both are 0, so the quad's own light stays.
     */
    protected void updateLightmap(float[] normal, float[] lightmap, float x, float y, float z) {
        if (!lit) {
            lightmap[0] = 0;
            lightmap[1] = 0;
            return;
        }
        int packed = light.lightmap(new float[] {x, y, z}, normalBytes(normal));
        lightmap[0] = (packed & 0xFFFF) / 240.0F;
        lightmap[1] = ((packed >>> 16) & 0xFFFF) / 240.0F;
    }

    /** The tint colour multiplied in (multiplier: the block colour of the quad's tint index, -1 for none). */
    protected void updateColor(float[] normal, float[] color, float x, float y, float z, float tint, int multiplier) {
        if (tint != -1) {
            color[0] *= (float) (multiplier >> 16 & 0xFF) / 0xFF;
            color[1] *= (float) (multiplier >> 8 & 0xFF) / 0xFF;
            color[2] *= (float) (multiplier & 0xFF) / 0xFF;
        }
    }

    /** The lighter's brightness at a point of the block (see {@link Light#brightness}); 1 without a level. */
    protected float brightness(float x, float y, float z) {
        return lit ? light.brightness(new float[] {x, y, z}) : 1.0F;
    }

    @Override
    public void setQuadTint(int tint) {
        this.tint = tint;
    }

    @Override
    public void setQuadOrientation(Direction orientation) {
    }

    /** Forge 36's {@code setQuadCulled()}: nothing to do (Forge 36's lighter ignored it too). */
    public void setQuadCulled() {
    }

    @Override
    public void setApplyDiffuseLighting(boolean diffuse) {
        this.diffuse = diffuse;
    }

    @Override
    public void setTexture(TextureAtlasSprite texture) {
    }

    public void setTransform(com.mojang.blaze3d.vertex.PoseStack.Pose pose) {
        this.pose = pose;
    }

    public void setWorld(BlockAndTintGetter world) {
        blockInfo.setWorld(world);
    }

    public void setState(BlockState state) {
        blockInfo.setState(state);
    }

    public void setBlockPos(BlockPos blockPos) {
        blockInfo.setBlockPos(blockPos);
    }

    public void resetBlockInfo() {
        blockInfo.reset();
        light.reset();
    }

    /** Forge 36: the block's offset and flat light for the block now in {@link #blockInfo}; the lighter computes again for it. */
    public void updateBlockInfo() {
        blockInfo.updateShift();
        blockInfo.updateFlatLighting();
        light.reset();
    }
}
