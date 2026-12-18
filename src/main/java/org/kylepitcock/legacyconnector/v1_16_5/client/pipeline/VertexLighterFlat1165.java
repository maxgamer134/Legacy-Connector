package org.kylepitcock.legacyconnector.v1_16_5.client.pipeline;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.List;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Forge 36's {@code VertexLighterFlat}: lights the quads piped through it for the block in {@link #blockInfo} (tint colour, the block's light, diffuse
 * shading) and passes them on to the parent consumer. 1.21.1 has no element pipeline that would pipe a world's quads through it; mods drive it
 * themselves. Lighting is flat: every vertex gets the block's own light (Forge 36 sampled the light beside the face).
 */
public class VertexLighterFlat1165 extends QuadGatheringTransformer1165 {
    protected final BlockInfo1165 blockInfo;
    private int tint = -1;
    private boolean diffuse = true;
    protected int posIndex = -1;
    protected int normalIndex = -1;
    protected int colorIndex = -1;
    protected int lightmapIndex = -1;
    protected VertexFormat baseFormat;
    /** Forge 36's {@code setTransform}: positions and normals leave through this pose (null: as they came). */
    protected com.mojang.blaze3d.vertex.PoseStack.Pose pose;

    public VertexLighterFlat1165(BlockColors colors) {
        this.blockInfo = new BlockInfo1165(colors);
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
        float[][] normal = normalIndex >= 0 ? quadData[normalIndex] : faceNormal(position);
        float[][] color = colorIndex >= 0 ? quadData[colorIndex] : new float[][] {{1, 1, 1, 1}, {1, 1, 1, 1}, {1, 1, 1, 1}, {1, 1, 1, 1}};
        float[][] lightmap = lightmapIndex >= 0 ? quadData[lightmapIndex] : new float[4][4];
        int multiplier = tint != -1 ? blockInfo.getColorMultiplier(tint) : -1;
        List<VertexFormatElement> elements = parent.getVertexFormat().getElements();
        for (int v = 0; v < 4; v++) {
            position[v][0] += blockInfo.getShx();
            position[v][1] += blockInfo.getShy();
            position[v][2] += blockInfo.getShz();
            float x = position[v][0] - .5f + normal[v][0] * .5f;
            float y = position[v][1] - .5f + normal[v][1] * .5f;
            float z = position[v][2] - .5f + normal[v][2] * .5f;
            updateLightmap(normal[v], lightmap[v], x, y, z);
            updateColor(normal[v], color[v], x, y, z, tint, multiplier);
            if (diffuse) {
                float d = LightUtil1165.diffuseLight(normal[v][0], normal[v][1], normal[v][2]);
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
            for (int e = 0; e < elements.size(); e++) {
                VertexFormatElement element = elements.get(e);
                switch (element.usage()) {
                    case POSITION -> parent.put(e, position[v]);
                    case NORMAL -> parent.put(e, normal[v]);
                    case COLOR -> parent.put(e, color[v]);
                    case UV -> parent.put(e, element.index() == 2 ? lightmap[v] : quadData[e][v]);
                    default -> parent.put(e, quadData[e][v]);
                }
            }
        }
        tint = -1;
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

    /** The block's light as the vertex's lightmap coordinates (0..1, as Forge 36's float pipeline had them). */
    protected void updateLightmap(float[] normal, float[] lightmap, float x, float y, float z) {
        int packed = blockInfo.getPackedLight();
        lightmap[0] = ((packed & 0xFFFF) / (float) 0xFFFF) * 2;
        lightmap[1] = (((packed >>> 16) & 0xFFFF) / (float) 0xFFFF) * 2;
    }

    /** The tint colour multiplied in (multiplier: the block colour of the quad's tint index, -1 for none). */
    protected void updateColor(float[] normal, float[] color, float x, float y, float z, float tint, int multiplier) {
        if (tint != -1) {
            color[0] *= (float) (multiplier >> 16 & 0xFF) / 0xFF;
            color[1] *= (float) (multiplier >> 8 & 0xFF) / 0xFF;
            color[2] *= (float) (multiplier & 0xFF) / 0xFF;
        }
    }

    @Override
    public void setQuadTint(int tint) {
        this.tint = tint;
    }

    @Override
    public void setQuadOrientation(Direction orientation) {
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
    }

    public void updateBlockInfo() {
        blockInfo.updateShift();
        blockInfo.updateFlatLighting();
    }
}
