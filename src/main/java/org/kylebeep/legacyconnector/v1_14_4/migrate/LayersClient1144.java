package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client half of {@link Layers1144}: at client setup every registered block or fluid whose class is marked as overriding 1.14's render layer methods gets
 * the matching chunk render type, as a 1.15 mod would set it with {@code RenderTypeLookup.setRenderLayer} (the setters of the 1.16.5 lane, which accept
 * the call at any time). A 1.14.4 block whose class does not override the method inherited its layer from the vanilla class it extends (a door, a bush,
 * a pane answered cutout from {@code DoorBlock.getRenderLayer()}); 1.21.1 keeps render types per block instance, so such a block gets the render types of
 * a vanilla block of that same class. Other blocks are untouched.
 */
public final class LayersClient1144 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.14.4");

    private LayersClient1144() {}

    static RenderType type(BlockLayer1144 layer) {
        if (layer == null) return legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
        return switch (layer) {
            case SOLID -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid();
            case CUTOUT_MIPPED -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped();
            case CUTOUT -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout();
            case TRANSLUCENT -> legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent();
        };
    }

    static boolean isDrawnIn(net.minecraft.world.level.block.state.BlockState state, BlockLayer1144 layer) {
        return legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderLayers(state).contains(type(layer));
    }

    static BlockLayer1144 layer(RenderType type) {
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutoutMipped()) return BlockLayer1144.CUTOUT_MIPPED;
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.cutout()) return BlockLayer1144.CUTOUT;
        if (type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent()) return BlockLayer1144.TRANSLUCENT;
        return type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid() ? BlockLayer1144.SOLID : null;
    }

    /** Sets the render types of the marked blocks and fluids; a mod method that throws costs only its own block. */
    public static void apply() {
        int blocks = 0, fluids = 0, inherited = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            try {
                if (block instanceof Layers1144.BlockLayerTest test) {
                    ClientCalls1165.setBlockRenderLayer(block, rt -> {
                        BlockLayer1144 l = layer(rt);
                        return l != null && test.canRenderInLayer(block.defaultBlockState(), l);
                    });
                    blocks++;
                } else if (block instanceof Layers1144.BlockSource source) {
                    ClientCalls1165.setBlockRenderLayer(block, type(source.getRenderLayer()));
                    blocks++;
                } else if (inheritVanilla(block)) {
                    inherited++;
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("1.14.4 render layer of block {} failed: {}", BuiltInRegistries.BLOCK.getKey(block), e.toString());
            }
        }
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            try {
                if (fluid instanceof Layers1144.FluidSource source) {
                    ClientCalls1165.setFluidRenderLayer(fluid, type(source.getRenderLayer()));
                    fluids++;
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("1.14.4 render layer of fluid {} failed: {}", BuiltInRegistries.FLUID.getKey(fluid), e.toString());
            }
        }
        if (blocks + fluids + inherited > 0) LOG.info("1.14.4 render layers: {} block(s), {} fluid(s), {} from the vanilla class", blocks, fluids, inherited);
        vanillaByClass = null;
    }

    private static java.util.Map<Class<?>, Block> vanillaByClass;

    /** A 1.14.4 block of a vanilla class's subclass takes the render types of a vanilla block of that class when they are not just solid. */
    private static boolean inheritVanilla(Block block) {
        if (!Occlusion1144.oldBlock(block.getClass())) return false;
        Class<?> vanilla = block.getClass();
        while (vanilla != null && !vanilla.getName().startsWith("net.minecraft.")) vanilla = vanilla.getSuperclass();
        if (vanilla == null || vanilla == Block.class) return false;
        if (vanillaByClass == null) {
            java.util.Map<Class<?>, Block> m = new java.util.HashMap<>();
            for (Block b : BuiltInRegistries.BLOCK) {
                if (BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("minecraft")) m.putIfAbsent(b.getClass(), b);
            }
            vanillaByClass = m;
        }
        Block model = vanillaByClass.get(vanilla);
        if (model == null) return false;
        legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet set = legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderLayers(model.defaultBlockState());
        if (set.isEmpty() || set.asList().equals(java.util.List.of(legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.solid()))) return false;
        synchronized (legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.class) {
            legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.BLOCK_RENDER_TYPES.putIfAbsent(block, set);
        }
        return true;
    }
}
