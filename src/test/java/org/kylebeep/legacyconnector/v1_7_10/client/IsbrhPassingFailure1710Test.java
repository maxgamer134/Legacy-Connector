package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.model.data.ModelData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A chunk section full of blocks whose renderer throws once: they are the renderer's again at the next drawing, not cubes for the rest of the session. */
class IsbrhPassingFailure1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Shape extends Block {
        Shape() {
            super(Material.rock);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    }

    private static final class Handler implements ISimpleBlockRenderingHandler {
        boolean throwing = true;

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {}

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            if (throwing) throw new NullPointerException("nothing to ask yet");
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

    @Test
    void aSectionOfPassingFailuresKeepsItsRenderer() {
        var handler = new Handler();
        var state = Blocks.STONE.defaultBlockState();
        var original = (BakedModel) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BakedModel.class}, (p, m, a) -> null);
        var level = (BlockAndTintGetter) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BlockAndTintGetter.class},
                (p, m, a) -> m.getName().equals("getBlockState") ? state : m.getReturnType() == int.class ? 0 : null);
        var model = IsbrhBlockModel.create(original, new Shape(), 0, handler);
        var base = ModelData.EMPTY;
        for (int x = 0; x < 40; x++) assertSame(base, model.getModelData(level, new BlockPos(x, 64, 0), state, base), "the generated model stands in");
        handler.throwing = false;
        for (int x = 0; x < 40; x++) assertNotSame(base, model.getModelData(level, new BlockPos(x, 64, 0), state, base), "drawn by its renderer at " + x);
    }
}
