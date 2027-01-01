package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.LightUtil;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.VertexBufferConsumer;

/**
 * Writes a block model's quads into a buffer builder the way 1.12.2 meshed blocks (light from the world, corner by corner or per side, the shade of
 * each side, tints from the block colours), for code that draws blocks itself; and draws a model with one brightness through the Tessellator.
 */
public class BlockModelRenderer {
    private final BlockColors blockColors;

    public BlockModelRenderer(BlockColors blockColorsIn) {
        blockColors = blockColorsIn;
    }

    private static long positionRandom(BlockPos pos) {
        long i = (long) (pos.getX() * 3129871) ^ (long) pos.getZ() * 116129781L ^ (long) pos.getY();
        i = i * i * 42317861L + i * 11L;
        return i;
    }

    public boolean renderModel(IBlockAccess worldIn, IBakedModel modelIn, IBlockState stateIn, BlockPos posIn, BufferBuilder buffer, boolean checkSides) {
        return renderModel(worldIn, modelIn, stateIn, posIn, buffer, checkSides, positionRandom(posIn));
    }

    public boolean renderModel(IBlockAccess worldIn, IBakedModel modelIn, IBlockState stateIn, BlockPos posIn, BufferBuilder buffer, boolean checkSides, long rand) {
        try {
            boolean smooth = worldIn != null && legacyconnector.v1_12_2.net.minecraft.client.Minecraft.isAmbientOcclusionEnabled()
                    && stateIn.getLightValue(worldIn, posIn) == 0 && modelIn.isAmbientOcclusion(stateIn);
            return smooth ? renderModelSmooth(worldIn, modelIn, stateIn, posIn, buffer, checkSides, rand)
                    : renderModelFlat(worldIn, modelIn, stateIn, posIn, buffer, checkSides, rand);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("meshing a block model into a legacy buffer", e);
            return false;
        }
    }

    public boolean renderModelSmooth(IBlockAccess worldIn, IBakedModel modelIn, IBlockState stateIn, BlockPos posIn, BufferBuilder buffer, boolean checkSides, long rand) {
        boolean drawn = false;
        float[] quadBounds = new float[EnumFacing.values().length * 2];
        java.util.BitSet bitSet = new java.util.BitSet(3);
        AmbientOcclusionFace aoFace = new AmbientOcclusionFace();
        for (EnumFacing side : EnumFacing.values()) {
            List<BakedQuad> quads = modelIn.getQuads(stateIn, side, rand);
            if (quads.isEmpty() || checkSides && !stateIn.shouldSideBeRendered(worldIn, posIn, side)) continue;
            renderQuadsSmooth(worldIn, stateIn, posIn, buffer, quads, quadBounds, bitSet, aoFace);
            drawn = true;
        }
        List<BakedQuad> general = modelIn.getQuads(stateIn, null, rand);
        if (!general.isEmpty()) {
            renderQuadsSmooth(worldIn, stateIn, posIn, buffer, general, quadBounds, bitSet, aoFace);
            drawn = true;
        }
        return drawn;
    }

    public boolean renderModelFlat(IBlockAccess worldIn, IBakedModel modelIn, IBlockState stateIn, BlockPos posIn, BufferBuilder buffer, boolean checkSides, long rand) {
        boolean drawn = false;
        java.util.BitSet bitSet = new java.util.BitSet(3);
        for (EnumFacing side : EnumFacing.values()) {
            List<BakedQuad> quads = modelIn.getQuads(stateIn, side, rand);
            if (quads.isEmpty() || checkSides && !stateIn.shouldSideBeRendered(worldIn, posIn, side)) continue;
            renderQuadsFlat(worldIn, stateIn, posIn, light(worldIn, stateIn, posIn.offset(side)), false, buffer, quads, bitSet);
            drawn = true;
        }
        List<BakedQuad> general = modelIn.getQuads(stateIn, null, rand);
        if (!general.isEmpty()) {
            renderQuadsFlat(worldIn, stateIn, posIn, -1, true, buffer, general, bitSet);
            drawn = true;
        }
        return drawn;
    }

    /** The block's light at a place, full for code that draws without a world. */
    private static int light(IBlockAccess world, IBlockState state, BlockPos pos) {
        return world == null ? 0xF000F0 : state.getPackedLightmapCoords(world, pos);
    }

    /** A quad's data as it is, or converted when the buffer has another vertex format. */
    private static void add(BufferBuilder buffer, BakedQuad quad) {
        if (quad.getFormat().equals(buffer.getVertexFormat())) buffer.addVertexData(quad.getVertexData());
        else quad.pipe(new VertexBufferConsumer(buffer));
    }

    /**
     * 1.12.2's private method for a face's quads lit corner by corner; mods that mesh their own quads find it by its parameters and call it.
     *
     * @param quadBounds room for twelve numbers, filled per quad
     * @param bitSet room for three flags, filled per quad
     */
    @SuppressWarnings("unused")
    private void renderQuadsSmooth(IBlockAccess blockAccessIn, IBlockState stateIn, BlockPos posIn, BufferBuilder buffer, List<BakedQuad> list, float[] quadBounds,
            java.util.BitSet bitSet, AmbientOcclusionFace aoFace) {
        var offset = stateIn.getOffset(blockAccessIn, posIn);
        double x = posIn.getX() + offset.x, y = posIn.getY() + offset.y, z = posIn.getZ() + offset.z;
        for (BakedQuad quad : list) {
            fillQuadBounds(stateIn, quad.getVertexData(), quad.getFace(), quadBounds, bitSet);
            aoFace.updateVertexBrightness(blockAccessIn, stateIn, posIn, quad.getFace(), quadBounds, bitSet);
            buffer.addVertexData(quad.getVertexData());
            int[] light = aoFace.vertexBrightness;
            buffer.putBrightness4(light[0], light[1], light[2], light[3]);
            float[] shade = aoFace.vertexColorMultiplier;
            if (quad.shouldApplyDiffuseLighting()) {
                float diffuse = LightUtil.diffuseLight(quad.getFace());
                for (int i = 0; i < 4; i++) shade[i] *= diffuse;
            }
            float r = 1.0F, g = 1.0F, b = 1.0F;
            if (quad.hasTintIndex()) {
                int color = blockColors.colorMultiplier(stateIn, blockAccessIn, posIn, quad.getTintIndex());
                r = (color >> 16 & 255) / 255.0F;
                g = (color >> 8 & 255) / 255.0F;
                b = (color & 255) / 255.0F;
            }
            for (int i = 0; i < 4; i++) buffer.putColorMultiplier(shade[i] * r, shade[i] * g, shade[i] * b, 4 - i);
            buffer.putPosition(x, y, z);
        }
    }

    /**
     * 1.12.2's private method for a face's quads in one light; mods that mesh their own quads find it by its parameters and call it.
     *
     * @param ownBrightness each quad takes the light of its own place (the block's, or the neighbour's its side lies against) instead of {@code brightnessIn}
     */
    @SuppressWarnings("unused")
    private void renderQuadsFlat(IBlockAccess blockAccessIn, IBlockState stateIn, BlockPos posIn, int brightnessIn, boolean ownBrightness, BufferBuilder buffer,
            List<BakedQuad> list, java.util.BitSet bitSet) {
        double x = posIn.getX(), y = posIn.getY(), z = posIn.getZ();
        if (blockAccessIn != null) {
            var offset = stateIn.getOffset(blockAccessIn, posIn);
            x += offset.x;
            y += offset.y;
            z += offset.z;
        }
        boolean lightmap = buffer.getVertexFormat().hasUvOffset(1), colored = buffer.getVertexFormat().hasColor();
        for (BakedQuad quad : list) {
            if (ownBrightness) {
                fillQuadBounds(stateIn, quad.getVertexData(), quad.getFace(), null, bitSet);
                brightnessIn = light(blockAccessIn, stateIn, bitSet.get(0) ? posIn.offset(quad.getFace()) : posIn);
            }
            add(buffer, quad);
            if (lightmap) buffer.putBrightness4(brightnessIn, brightnessIn, brightnessIn, brightnessIn);
            float r = 1.0F, g = 1.0F, b = 1.0F;
            if (quad.hasTintIndex()) {
                int color = blockColors.colorMultiplier(stateIn, blockAccessIn, posIn, quad.getTintIndex());
                r = (color >> 16 & 255) / 255.0F;
                g = (color >> 8 & 255) / 255.0F;
                b = (color & 255) / 255.0F;
            }
            boolean shaded = quad.shouldApplyDiffuseLighting();
            float diffuse = shaded ? LightUtil.diffuseLight(quad.getFace()) : 1.0F;
            if (colored && (shaded || quad.hasTintIndex())) for (int i = 4; i >= 1; i--) buffer.putColorMultiplier(r * diffuse, g * diffuse, b * diffuse, i);
            buffer.putPosition(x, y, z);
            var quadSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.QUAD_FLAT; // coremod hook site (no-op unless listed)
            if (quadSite.listed()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.fire(quadSite, blockAccessIn, stateIn, posIn, buffer, quad, brightnessIn);
        }
    }

    /**
     * How far a quad reaches in its block: the least and greatest corner per side, then one minus each ({@code quadBounds}, unless null); flag 0: the quad
     * lies against that side of the block, flag 1: it does not cover the whole side.
     */
    private void fillQuadBounds(IBlockState stateIn, int[] vertexData, EnumFacing face, float[] quadBounds, java.util.BitSet boundsFlags) {
        float west = 32.0F, down = 32.0F, north = 32.0F, east = -32.0F, up = -32.0F, south = -32.0F;
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(vertexData[i * 7]), y = Float.intBitsToFloat(vertexData[i * 7 + 1]), z = Float.intBitsToFloat(vertexData[i * 7 + 2]);
            west = Math.min(west, x);
            down = Math.min(down, y);
            north = Math.min(north, z);
            east = Math.max(east, x);
            up = Math.max(up, y);
            south = Math.max(south, z);
        }
        if (quadBounds != null) {
            quadBounds[EnumFacing.WEST.getIndex()] = west;
            quadBounds[EnumFacing.EAST.getIndex()] = east;
            quadBounds[EnumFacing.DOWN.getIndex()] = down;
            quadBounds[EnumFacing.UP.getIndex()] = up;
            quadBounds[EnumFacing.NORTH.getIndex()] = north;
            quadBounds[EnumFacing.SOUTH.getIndex()] = south;
            for (int i = 0; i < 6; i++) quadBounds[6 + i] = 1.0F - quadBounds[i];
        }
        boolean x = west >= 1.0E-4F || east <= 0.9999F, y = down >= 1.0E-4F || up <= 0.9999F, z = north >= 1.0E-4F || south <= 0.9999F;
        switch (face) {
            case DOWN -> {
                boundsFlags.set(1, x || z);
                boundsFlags.set(0, (down < 1.0E-4F || stateIn.isFullCube()) && down == up);
            }
            case UP -> {
                boundsFlags.set(1, x || z);
                boundsFlags.set(0, (up > 0.9999F || stateIn.isFullCube()) && down == up);
            }
            case NORTH -> {
                boundsFlags.set(1, x || y);
                boundsFlags.set(0, (north < 1.0E-4F || stateIn.isFullCube()) && north == south);
            }
            case SOUTH -> {
                boundsFlags.set(1, x || y);
                boundsFlags.set(0, (south > 0.9999F || stateIn.isFullCube()) && north == south);
            }
            case WEST -> {
                boundsFlags.set(1, y || z);
                boundsFlags.set(0, (west < 1.0E-4F || stateIn.isFullCube()) && west == east);
            }
            case EAST -> {
                boundsFlags.set(1, y || z);
                boundsFlags.set(0, (east > 0.9999F || stateIn.isFullCube()) && west == east);
            }
        }
    }

    public void renderModelBrightnessColor(IBakedModel bakedModel, float brightness, float red, float green, float blue) {
        renderModelBrightnessColor(null, bakedModel, brightness, red, green, blue);
    }

    public void renderModelBrightnessColor(IBlockState state, IBakedModel modelIn, float brightness, float red, float green, float blue) {
        for (EnumFacing side : EnumFacing.values()) renderModelBrightnessColorQuads(brightness, red, green, blue, modelIn.getQuads(state, side, 0L));
        renderModelBrightnessColorQuads(brightness, red, green, blue, modelIn.getQuads(state, null, 0L));
    }

    public void renderModelBrightness(IBakedModel model, IBlockState state, float brightness, boolean glDefaults) {
        GlStateManager.rotate(90.0F, 0.0F, 1.0F, 0.0F);
        int i = blockColors.colorMultiplier(state, null, null, 0);
        float r = (i >> 16 & 255) / 255.0F, g = (i >> 8 & 255) / 255.0F, b = (i & 255) / 255.0F;
        if (!glDefaults) GlStateManager.color(brightness, brightness, brightness, 1.0F);
        renderModelBrightnessColor(state, model, brightness, r, g, b);
    }

    private void renderModelBrightnessColorQuads(float brightness, float red, float green, float blue, List<BakedQuad> listQuads) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        for (BakedQuad quad : listQuads) {
            buffer.begin(7, DefaultVertexFormats.ITEM);
            if (quad.getFormat().equals(DefaultVertexFormats.ITEM)) buffer.addVertexData(quad.getVertexData());
            else quad.pipe(new VertexBufferConsumer(buffer));
            if (quad.hasTintIndex()) buffer.putColorRGB_F4(red * brightness, green * brightness, blue * brightness);
            else buffer.putColorRGB_F4(brightness, brightness, brightness);
            var d = (quad.getFace() == null ? EnumFacing.UP : quad.getFace()).getDirectionVec();
            buffer.putNormal(d.getX(), d.getY(), d.getZ());
            tessellator.draw();
        }
    }

    /**
     * 1.12's smooth lighting of one quad face: the light and shade of its four corners from the neighbouring blocks. Computed by the
     * modern block renderer's own ambient occlusion over the legacy block access. The shade of the side itself is left to the caller, as in 1.12.2.
     */
    public class AmbientOcclusionFace {
        public final float[] vertexColorMultiplier = new float[4];
        public final int[] vertexBrightness = new int[4];

        public AmbientOcclusionFace() {
        }

        public void updateVertexBrightness(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess worldIn, IBlockState state, BlockPos centerPos, EnumFacing direction,
                float[] faceShape, java.util.BitSet shapeState) {
            var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
            if (modern == null || direction == null) return;
            try {
                Object face = mcc$aoFace();
                if (face == null) return;
                mcc$calculate.invoke(face, new org.kylebeep.legacyconnector.v1_12_2.client.LegacyBlockGetter1122(worldIn), modern,
                        new net.minecraft.core.BlockPos(centerPos.getX(), centerPos.getY(), centerPos.getZ()), direction.mcc$modern(), faceShape, shapeState, false);
                System.arraycopy((float[]) mcc$brightness.get(face), 0, vertexColorMultiplier, 0, 4);
                System.arraycopy((int[]) mcc$lightmap.get(face), 0, vertexBrightness, 0, 4);
            } catch (ReflectiveOperationException | RuntimeException e) {
                org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("computing smooth lighting", e);
            }
        }
    }

    private static java.lang.reflect.Constructor<?> mcc$aoCtor;
    private static java.lang.reflect.Method mcc$calculate;
    private static java.lang.reflect.Field mcc$brightness, mcc$lightmap;
    private static boolean mcc$aoReflected;

    /** A fresh modern ambient occlusion face (the class is package-private), or null when it cannot be reached. */
    private static synchronized Object mcc$aoFace() throws ReflectiveOperationException {
        if (!mcc$aoReflected) {
            mcc$aoReflected = true;
            try {
                Class<?> c = Class.forName("net.minecraft.client.renderer.block.ModelBlockRenderer$AmbientOcclusionFace");
                mcc$aoCtor = c.getDeclaredConstructor();
                mcc$aoCtor.setAccessible(true);
                mcc$calculate = c.getDeclaredMethod("calculate", net.minecraft.world.level.BlockAndTintGetter.class, net.minecraft.world.level.block.state.BlockState.class,
                        net.minecraft.core.BlockPos.class, net.minecraft.core.Direction.class, float[].class, java.util.BitSet.class, boolean.class);
                mcc$calculate.setAccessible(true);
                mcc$brightness = c.getDeclaredField("brightness");
                mcc$brightness.setAccessible(true);
                mcc$lightmap = c.getDeclaredField("lightmap");
                mcc$lightmap.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                mcc$aoCtor = null;
            }
        }
        return mcc$aoCtor == null ? null : mcc$aoCtor.newInstance();
    }
}
