package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * 1.14's block and fluid render layers (1.15 replaced {@code Block.getRenderLayer()} with {@code RenderTypeLookup.setRenderLayer}, NeoForge 1.21.1 with the
 * block's chunk render types). A 1.14.4 class that overrides one of the methods below is marked with the matching interface ({@code mark:} rows of
 * forward/1.14.4/mc-bridges.tsv); {@link LayersClient1144} asks the interface once at client setup and sets the render type. Calls of the methods that
 * reach Minecraft's own implementation come here (forward/1.14.4/mc-calls.tsv). Server-safe: no client class is named.
 */
public final class Layers1144 {
    private Layers1144() {}

    /** A block class that overrides 1.14's {@code Block.getRenderLayer()}. */
    public interface BlockSource {
        BlockLayer1144 getRenderLayer();
    }

    /** A block class that overrides Forge 28's {@code Block.canRenderInLayer(state, layer)}. */
    public interface BlockLayerTest {
        boolean canRenderInLayer(BlockState state, BlockLayer1144 layer);
    }

    /** A fluid class that overrides 1.14's {@code Fluid.getRenderLayer()}. */
    public interface FluidSource {
        BlockLayer1144 getRenderLayer();
    }

    /** {@code block.getRenderLayer()} on any block: the mod's answer when its class overrides it, else 1.14's default, solid. */
    public static BlockLayer1144 blockLayer(Block block) {
        if (block instanceof BlockSource s) {
            BlockLayer1144 l = s.getRenderLayer();
            return l != null ? l : BlockLayer1144.SOLID;
        }
        return BlockLayer1144.SOLID;
    }

    /** {@code super.getRenderLayer()} in a block: Minecraft's {@code Block} answered solid (calling the mod's override again would recurse). */
    public static BlockLayer1144 superBlockLayer(Object block) {
        return BlockLayer1144.SOLID;
    }

    /** Forge 28's {@code block.canRenderInLayer(state, layer)}: the block's own test, else whether the layer is the block's render layer. */
    public static boolean canRenderInLayer(Block block, BlockState state, BlockLayer1144 layer) {
        if (block instanceof BlockLayerTest t) return t.canRenderInLayer(state, layer);
        return blockLayer(block) == layer;
    }

    /** Forge 28's {@code state.canRenderInLayer(layer)}: a 1.14 block's own answer; on a client another block's render types, solid elsewhere. */
    public static boolean canRenderInLayer(BlockState state, BlockLayer1144 layer) {
        Block block = state.getBlock();
        if (!(block instanceof BlockLayerTest) && !(block instanceof BlockSource) && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            return LayersClient1144.isDrawnIn(state, layer);
        }
        return canRenderInLayer(block, state, layer);
    }

    /** {@code super.canRenderInLayer(state, layer)}: Forge 28's default, {@code getRenderLayer() == layer} (dispatched: the mod's layer method counts). */
    public static boolean superCanRenderInLayer(Object block, BlockState state, BlockLayer1144 layer) {
        return block instanceof Block b ? blockLayer(b) == layer : layer == BlockLayer1144.SOLID;
    }

    /** {@code fluid.getRenderLayer()}: the mod's answer when its class overrides it; water is translucent, every other fluid solid (1.14's values). */
    public static BlockLayer1144 fluidLayer(Fluid fluid) {
        if (fluid instanceof FluidSource s) {
            BlockLayer1144 l = s.getRenderLayer();
            if (l != null) return l;
        }
        return defaultFluidLayer(fluid);
    }

    /** {@code super.getRenderLayer()} in a fluid. */
    public static BlockLayer1144 superFluidLayer(Object fluid) {
        return fluid instanceof Fluid f ? defaultFluidLayer(f) : BlockLayer1144.SOLID;
    }

    private static BlockLayer1144 defaultFluidLayer(Fluid fluid) {
        return fluid.isSame(Fluids.WATER) ? BlockLayer1144.TRANSLUCENT : BlockLayer1144.SOLID;
    }
}
