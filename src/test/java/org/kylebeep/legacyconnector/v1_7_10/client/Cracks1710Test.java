package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The cracks over a block a mod draws: its renderer is asked once more, with the picture of the cracks set. */
class Cracks1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final IIcon CRACK = (IIcon) Proxy.newProxyInstance(Cracks1710Test.class.getClassLoader(), new Class<?>[] {IIcon.class},
            (p, m, a) -> m.getReturnType() == float.class ? 0.5F : m.getReturnType() == int.class ? 16 : "crack");

    private static final class Shape extends Block {
        Shape() {
            super(Material.rock);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    }

    /** Draws one face, and two while there are cracks. */
    private static final class Handler implements ISimpleBlockRenderingHandler {
        final List<String> asked = new ArrayList<>();
        boolean throwing, nothing;

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            boolean cracks = renderer.hasOverrideBlockTexture();
            asked.add((cracks ? renderer.overrideBlockTexture == CRACK ? "cracks" : "another picture" : "block") + " " + ForgeHooksClient.getWorldRenderPass());
            if (cracks && throwing) throw new NullPointerException("no cracks for me");
            if (cracks && nothing) return false;
            for (int face = 0; face < (cracks ? 2 : 1); face++) {
                var t = Tessellator.instance;
                t.addVertexWithUV(x, y + 1, z + face, 0, 0);
                t.addVertexWithUV(x, y, z + face, 0, 1);
                t.addVertexWithUV(x + 1, y, z + face, 1, 1);
                t.addVertexWithUV(x + 1, y + 1, z + face, 1, 0);
            }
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
    }

    private final Handler handler = new Handler();
    private final net.minecraft.world.level.block.state.BlockState state = Blocks.STONE.defaultBlockState();
    private final BlockPos pos = new BlockPos(3, 64, 5);
    private final IsbrhBlockModel model = IsbrhBlockModel.create((BakedModel) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[] {BakedModel.class}, (p, m, a) -> null), new Shape(), 0, handler);

    private ModelData data() {
        var level = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BlockAndTintGetter.class},
                (p, m, a) -> m.getName().equals("getBlockState") ? state : m.getReturnType() == int.class ? 0 : null);
        return model.getModelData(level, pos, state, ModelData.EMPTY);
    }

    private int faces(ModelData data) {
        return model.getQuads(state, null, RandomSource.create(0), data, null).size();
    }

    @Test
    void theRendererSeesThatCracksAreDrawn() {
        assertEquals(1, faces(data()));
        assertEquals(2, faces(Cracks1710.with(() -> CRACK, this::data)), "what it draws for the cracks");
        assertEquals(1, faces(data()), "the block again");
        assertEquals(List.of("block 0", "cracks -1", "block 0"), handler.asked, "the cracks lie outside the world's passes");
    }

    @Test
    void aRendererThatDrawsNothingThenHasNoCracks() {
        handler.nothing = true;
        assertEquals(0, faces(Cracks1710.with(() -> CRACK, this::data)));
    }

    @Test
    void aRendererThatFailsThenHasTheCracksOfItsOwnLook() {
        handler.throwing = true;
        for (int i = 0; i < 40; i++) assertEquals(1, faces(Cracks1710.with(() -> CRACK, this::data)));
        assertEquals(1, faces(data()), "and keeps drawing its block");
    }

    @Test
    void nobodyBreaksIt() {
        assertEquals(1, faces(Cracks1710.with(() -> null, this::data)));
        assertEquals(List.of("block 0"), handler.asked);
    }

    /** A game without a 1.7.10 mod breaks blocks too: looking the picture up sets up the old game's classes. */
    @Test
    void thePictureIsLookedUpOnlyWhenAModelAsks() {
        int[] lookedUp = {0};
        assertEquals("another model", Cracks1710.with(() -> { lookedUp[0]++; return CRACK; }, () -> "another model"));
        assertEquals(0, lookedUp[0]);
        Cracks1710.with(() -> { lookedUp[0]++; return CRACK; }, this::data);
        assertEquals(1, lookedUp[0]);
    }
}
