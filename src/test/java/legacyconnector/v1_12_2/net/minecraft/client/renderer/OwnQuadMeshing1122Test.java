package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.BitSet;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.ForgeBlockModelRenderer;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.VertexBufferConsumer;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.VertexLighterFlat;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Mods that mesh their own quads use the private parts of 1.12.2's block renderer: Forge's lighters and buffer writers of the thread, and the two methods that
 * write a face's quads. All of them are found by name and parameter types, and each thread had a writer from the start.
 */
class OwnQuadMeshing1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final BlockColors COLORS = new BlockColors();

    @Test
    void everyThreadHasItsBufferWriters() throws Exception {
        var renderer = new ForgeBlockModelRenderer(COLORS);
        for (String name : new String[] {"consumerFlat", "consumerSmooth"}) {
            var field = ReflectionHelper.findField(ForgeBlockModelRenderer.class, name);
            ThreadLocal<?> writers = (ThreadLocal<?>) field.get(renderer);
            Object mine = writers.get();
            assertNotNull(mine, name + ": Forge made one for each thread");
            assertSame(mine, writers.get());
            Object[] other = new Object[1];
            Thread t = new Thread(() -> other[0] = writers.get());
            t.start();
            t.join();
            assertNotNull(other[0]);
            assertNotSame(mine, other[0]);
            // as a mod does with it
            var buffer = begun();
            ((VertexBufferConsumer) mine).setBuffer(buffer);
            ((VertexBufferConsumer) mine).setOffset(new BlockPos(1, 2, 3));
            new VertexLighterFlat(COLORS).setParent((VertexBufferConsumer) mine);
            top(0.5F, false, -1).pipe((VertexBufferConsumer) mine);
            assertEquals(4, buffer.getVertexCount(), name);
        }
    }

    private static BufferBuilder begun() {
        var buffer = new BufferBuilder(4096);
        buffer.begin(7, DefaultVertexFormats.BLOCK);
        return buffer;
    }

    /** The whole upper side of a block at this height, white. */
    private static BakedQuad top(float y, boolean shaded, int tint) {
        return quad(new float[][] {{0, y, 0}, {0, y, 1}, {1, y, 1}, {1, y, 0}}, EnumFacing.UP, shaded, tint);
    }

    private static BakedQuad quad(float[][] at, EnumFacing side, boolean shaded, int tint) {
        int[] v = new int[28];
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) v[i * 7 + a] = Float.floatToRawIntBits(at[i][a]);
            v[i * 7 + 3] = -1;
        }
        return new BakedQuad(v, tint, side, null, shaded, DefaultVertexFormats.BLOCK);
    }

    private static Method method(String name, Class<?>... types) {
        Method m = ReflectionHelper.findMethod(BlockModelRenderer.class, name, name, types);
        assertEquals(name, m.getName(), "the renderer has the method");
        return m;
    }

    private static float at(BufferBuilder buffer, int vertex, int part) {
        return buffer.getByteBuffer().getFloat(vertex * 28 + part * 4);
    }

    private static int red(BufferBuilder buffer, int vertex) {
        return buffer.getByteBuffer().get(vertex * 28 + 12) & 255;
    }

    @Test
    void aFacesQuadsInOneLight() throws Exception {
        Method flat = method("renderQuadsFlat", IBlockAccess.class, IBlockState.class, BlockPos.class, int.class, boolean.class, BufferBuilder.class, List.class, BitSet.class);
        var buffer = begun();
        var down = quad(new float[][] {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}}, EnumFacing.DOWN, true, -1);
        flat.invoke(new BlockModelRenderer(COLORS), null, Blocks.STONE.getDefaultState(), new BlockPos(5, 6, 7), 0x00A00050, false, buffer,
                List.of(top(0.5F, false, -1), down), new BitSet(3));
        assertEquals(8, buffer.getVertexCount());
        assertEquals(5.0F, at(buffer, 0, 0));
        assertEquals(6.5F, at(buffer, 0, 1));
        assertEquals(8.0F, at(buffer, 1, 2));
        assertEquals(0x00A00050, buffer.getByteBuffer().getInt(24), "the light given");
        assertEquals(255, red(buffer, 0), "this one is not shaded");
        assertEquals(127, red(buffer, 4), "a side facing down is half as bright");
    }

    @Test
    void aQuadsReachInItsBlock() throws Exception {
        Method bounds = method("fillQuadBounds", IBlockState.class, int[].class, EnumFacing.class, float[].class, BitSet.class);
        var renderer = new BlockModelRenderer(COLORS);
        float[] reach = new float[12];
        BitSet flags = new BitSet(3);
        IBlockState slab = Blocks.STONE_SLAB.getDefaultState();
        assertFalse(slab.isFullCube());
        bounds.invoke(renderer, slab, top(1.0F, true, -1).getVertexData(), EnumFacing.UP, reach, flags);
        assertTrue(flags.get(0), "against the upper side");
        // 1.12.2's own rule: a side counts as partial where one corner is inside or the far one does not pass 0.9999
        assertFalse(flags.get(1), "all of it");
        bounds.invoke(renderer, slab, top(0.5F, true, -1).getVertexData(), EnumFacing.UP, reach, flags);
        assertFalse(flags.get(0), "half way up");
        assertEquals(0.5F, reach[EnumFacing.UP.getIndex()]);
        assertEquals(0.5F, reach[EnumFacing.UP.getIndex() + 6]);
        assertEquals(1.0F, reach[EnumFacing.EAST.getIndex()]);
        assertEquals(0.0F, reach[EnumFacing.EAST.getIndex() + 6]);
        bounds.invoke(renderer, slab, quad(new float[][] {{0, 1, 0}, {0, 1, 1}, {0.5F, 1, 1}, {0.5F, 1, 0}}, EnumFacing.UP, true, -1).getVertexData(), EnumFacing.UP, null, flags);
        assertTrue(flags.get(1), "half of the side");
        bounds.invoke(renderer, Blocks.STONE.getDefaultState(), top(0.5F, true, -1).getVertexData(), EnumFacing.UP, null, flags);
        assertTrue(flags.get(0), "a full cube's faces take the neighbour's light wherever they are");
    }

    @Test
    void theCornerByCornerMethodIsThere() {
        method("renderQuadsSmooth", IBlockAccess.class, IBlockState.class, BlockPos.class, BufferBuilder.class, List.class, float[].class, BitSet.class,
                BlockModelRenderer.AmbientOcclusionFace.class);
    }

    /** Air all around, sky light 15 above the ground. */
    private static final IBlockAccess OPEN = (IBlockAccess) java.lang.reflect.Proxy.newProxyInstance(OwnQuadMeshing1122Test.class.getClassLoader(), new Class<?>[] {IBlockAccess.class},
            (proxy, m, args) -> switch (m.getName()) {
                case "getBlockState" -> Blocks.AIR.getDefaultState();
                case "getCombinedLight" -> 0x00F00000;
                case "isAirBlock" -> true;
                case "getStrongPower" -> 0;
                case "isSideSolid" -> false;
                default -> m.isDefault() ? java.lang.reflect.InvocationHandler.invokeDefault(proxy, m, args) : null;
            });

    /** A model of these quads, each at the side it faces ({@code culled}) or in the list without a side. */
    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel model(boolean culled, BakedQuad... quads) {
        return (legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel) java.lang.reflect.Proxy.newProxyInstance(OwnQuadMeshing1122Test.class.getClassLoader(),
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel.class}, (proxy, m, args) -> {
                    if (m.getName().equals("getQuads") && args.length == 3) {
                        return java.util.Arrays.stream(quads).filter(q -> args[1] == (culled ? q.getFace() : null)).toList();
                    }
                    if (m.getName().equals("isAmbientOcclusion")) return true;
                    return m.isDefault() ? java.lang.reflect.InvocationHandler.invokeDefault(proxy, m, args) : m.getReturnType() == boolean.class ? false : null;
                });
    }

    /** One quad on each side of the block, in the order of the sides. */
    private static BakedQuad[] sides(boolean shaded) {
        return new BakedQuad[] {
                quad(new float[][] {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}}, EnumFacing.DOWN, shaded, -1),
                quad(new float[][] {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}}, EnumFacing.UP, shaded, -1),
                quad(new float[][] {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}}, EnumFacing.NORTH, shaded, -1),
                quad(new float[][] {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}}, EnumFacing.SOUTH, shaded, -1),
                quad(new float[][] {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}}, EnumFacing.WEST, shaded, -1),
                quad(new float[][] {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}, EnumFacing.EAST, shaded, -1)};
    }

    private static List<Integer> reds(BlockModelRenderer renderer, boolean smooth, boolean culled, BakedQuad... quads) {
        var buffer = begun();
        var stone = Blocks.STONE.getDefaultState();
        assertTrue(smooth ? renderer.renderModelSmooth(OPEN, model(culled, quads), stone, new BlockPos(1, 2, 3), buffer, false, 0L)
                : renderer.renderModelFlat(OPEN, model(culled, quads), stone, new BlockPos(1, 2, 3), buffer, false, 0L));
        assertEquals(quads.length * 4, buffer.getVertexCount());
        assertEquals(1.0F, at(buffer, 0, 0) - quadX(quads[0]));
        List<Integer> out = new java.util.ArrayList<>();
        for (int v = 0; v < buffer.getVertexCount(); v += 4) out.add(red(buffer, v));
        return out;
    }

    private static float quadX(BakedQuad quad) {
        return Float.intBitsToFloat(quad.getVertexData()[0]);
    }

    /** 1.12.2 shaded each side of a model it wrote into a buffer: down 0.5, up 1, north and south 0.8, west and east 0.6, unless the quad says not to. */
    @Test
    void aModelsSidesAreShaded() {
        boolean before = legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer.forgeLightPipelineEnabled;
        try {
            for (boolean pipeline : new boolean[] {true, false}) {
                legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer.forgeLightPipelineEnabled = pipeline;
                for (boolean smooth : new boolean[] {false, true}) {
                    for (boolean culled : new boolean[] {true, false}) {
                        String which = "pipeline " + pipeline + ", smooth " + smooth + ", culled " + culled;
                        List<Integer> shaded = reds(new ForgeBlockModelRenderer(COLORS), smooth, culled, sides(true));
                        int[] want = {127, 255, 204, 204, 153, 153};
                        for (int i = 0; i < 6; i++) assertEquals(want[i], shaded.get(i), 1, which + ", " + EnumFacing.values()[i]);
                        for (int red : reds(new ForgeBlockModelRenderer(COLORS), smooth, culled, sides(false))) assertEquals(255, red, 1, which + ", not shaded");
                    }
                }
            }
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer.forgeLightPipelineEnabled = before;
        }
    }

    /** A slanted quad: Forge's pipeline shades by where it really faces, Minecraft's own method by the side it is listed for. */
    @Test
    void aSlantIsShadedByItsNormal() {
        var slant = quad(new float[][] {{0, 0, 0}, {0, 0, 1}, {1, 1, 1}, {1, 1, 0}}, EnumFacing.UP, true, -1);
        // the normal is (-0.707, 0.707, 0): 0.5 * 0.6 + 0.5 * (3 + 0.707) / 4
        assertEquals(255 * 0.7634F, reds(new ForgeBlockModelRenderer(COLORS), false, false, slant).get(0), 1.5F);
        assertEquals(255, reds(new BlockModelRenderer(COLORS), false, false, slant).get(0), 1);
    }
}
