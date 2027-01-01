package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookAt;

/**
 * What a coremod draws last in 1.7.10's block dispatcher (covers, parts beside the block's own) is seen with the block: one drawn by its mod's renderer, and one
 * its generated model shows. A block the hook does not care about stays as it is.
 */
class DrawnBeside1710Test {
    interface Parts {}

    static class Plain extends Block {
        Plain() {
            super(Material.rock);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    }

    static final class WithParts extends Plain implements Parts {}

    static int parts, asked;

    public static class Hooks {
        public static boolean more(RenderBlocks renderer, Block block, int x, int y, int z) {
            if (!(block instanceof Parts)) return false;
            asked++;
            if (ForgeHooksClient.getWorldRenderPass() != 0) return false;
            for (int i = 0; i < parts; i++) face(x, y + 0.25D * i, z);
            return parts > 0;
        }
    }

    private static void face(double x, double y, double z) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.addVertexWithUV(x, y, z + 1, 0, 0);
        t.addVertexWithUV(x + 1, y, z + 1, 0, 0);
        t.addVertexWithUV(x + 1, y, z, 0, 0);
        t.addVertexWithUV(x, y, z, 0, 0);
    }

    /** The mod's own renderer: one face. */
    private static final ISimpleBlockRenderingHandler OWN = new ISimpleBlockRenderingHandler() {
        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            face(x, y + 1, z);
            return true;
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return 0;
        }
    };

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlockState state() {
        return Blocks.STONE.defaultBlockState(); // not in a field: the game is not there yet when the class is read
    }

    private static final BlockPos AT = new BlockPos(5, 64, 9);
    private static final BakedQuad MODEL_FACE = new BakedQuad(new int[32], -1, Direction.UP, null, true);

    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return type.cast(Proxy.newProxyInstance(DrawnBeside1710Test.class.getClassLoader(), new Class<?>[] {type}, h));
    }

    /** A generated model of one face in the solid layer. */
    private static BakedModel generated() {
        return proxy(BakedModel.class, (p, m, a) -> switch (m.getName()) {
            case "getQuads" -> a[1] == null ? List.of(MODEL_FACE) : List.of();
            case "getRenderTypes" -> ChunkRenderTypeSet.of(RenderType.solid());
            case "getModelData" -> a[3];
            default -> null;
        });
    }

    private static BlockAndTintGetter level() {
        return proxy(BlockAndTintGetter.class, (p, m, a) -> m.getName().equals("getBlockState") ? state() : m.getReturnType() == int.class ? 0 : null);
    }

    private static final String DESC = "(Lnet/minecraft/client/renderer/RenderBlocks;Lnet/minecraft/block/Block;III)Z";

    private static void hooked(int drawn, HookAt.Body run) throws Exception {
        parts = drawn;
        asked = 0;
        HookAt.with(CoremodSitesBlockRender.BLOCK_DRAWN_LAST, Hooks.class, "more", DESC, "ior", run);
    }

    private static int faces(BakedModel model, RenderType layer) {
        ModelData data = model.getModelData(level(), AT, state(), ModelData.EMPTY);
        return model.getQuads(state(), null, RandomSource.create(1), data, layer).size();
    }

    @Test
    void thePartsAreSeenWithABlockItsModDraws() throws Exception {
        hooked(2, () -> {
            assertEquals(3, faces(new IsbrhBlockModel(generated(), new WithParts(), 0, OWN), RenderType.cutout()), "its own face and two parts");
            assertEquals(1, asked);
            assertEquals(1, faces(new IsbrhBlockModel(generated(), new Plain(), 0, OWN), RenderType.cutout()), "a block without parts");
            assertEquals(1, asked, "is not even asked about");
        });
        assertEquals(1, faces(new IsbrhBlockModel(generated(), new WithParts(), 0, OWN), RenderType.cutout()), "no such coremod");
    }

    @Test
    void thePartsAreSeenWithAGeneratedModel() throws Exception {
        hooked(2, () -> {
            Block block = new WithParts();
            assertSame(VanillaBlockRenderers.DISPATCH, VanillaBlockRenderers.inFront(block, 0));
            assertNull(VanillaBlockRenderers.inFront(new Plain(), 0), "a block the hook leaves alone keeps its model");
            var model = new DispatchedBlockModel(generated(), block, 0, VanillaBlockRenderers.DISPATCH);
            ModelData data = model.getModelData(level(), AT, state(), ModelData.EMPTY);
            var layers = model.getRenderTypes(state(), RandomSource.create(1), data);
            assertTrue(layers.contains(RenderType.solid()) && layers.contains(RenderType.cutout()));
            assertEquals(1, faces(model, RenderType.solid()), "the model's own face in its layer");
            assertEquals(2, faces(model, RenderType.cutout()), "the parts in theirs");
            assertEquals(3, faces(model, null));
        });
    }

    @Test
    void aPlaceWithoutPartsIsTheGeneratedModelAlone() throws Exception {
        hooked(0, () -> {
            var model = new DispatchedBlockModel(generated(), new WithParts(), 0, VanillaBlockRenderers.DISPATCH);
            assertSame(ModelData.EMPTY, model.getModelData(level(), AT, state(), ModelData.EMPTY));
            assertEquals(1, faces(model, RenderType.solid()));
            assertEquals(2, asked);
        });
    }
}
