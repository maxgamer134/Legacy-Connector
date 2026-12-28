package legacyconnector.v1_21_1.net.minecraft.client.renderer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** Which layer a block or fluid draws in, as in Minecraft 1.21.1. Newer versions read it from the texture of each face. */
public class ItemBlockRenderTypes {
    public static final Map<Fluid, RenderType> TYPE_BY_FLUID = new ConcurrentHashMap<>();
    /** Only what mods registered; every other block answers through {@link RenderTypeHelper#layersOf}. */
    public static final Map<Block, ChunkRenderTypeSet> BLOCK_RENDER_TYPES = new ConcurrentHashMap<>();

    public static RenderType getChunkRenderType(BlockState state) {
        ChunkRenderTypeSet set = RenderTypeHelper.layersOf(state);
        return set.contains(RenderTypeHelper.translucent()) ? RenderTypeHelper.translucent()
                : set.contains(RenderTypeHelper.cutout()) ? RenderTypeHelper.cutout() : RenderTypeHelper.solid();
    }

    public static RenderType getMovingBlockRenderType(BlockState state) {
        return getChunkRenderType(state);
    }

    public static RenderType getRenderType(BlockState state, boolean cull) {
        return RenderTypeHelper.getEntityRenderType(getChunkRenderType(state), cull);
    }

    public static RenderType getRenderType(ItemStack stack, boolean cull) {
        return stack.getItem() instanceof BlockItem item ? getRenderType(item.getBlock().defaultBlockState(), cull) : Sheets.translucentBlockSheet();
    }

    public static RenderType getRenderLayer(FluidState state) {
        RenderType set = TYPE_BY_FLUID.get(state.getType());
        return set != null ? set
                : RenderTypeHelper.ofLayer(Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state).layer());
    }

    public static ChunkRenderTypeSet getRenderLayers(BlockState state) {
        return RenderTypeHelper.layersOf(state);
    }

    public static void setRenderLayer(Block block, RenderType type) {
        setRenderLayer(block, ChunkRenderTypeSet.of(type));
    }

    public static void setRenderLayer(Block block, Predicate<RenderType> types) {
        setRenderLayer(block, ChunkRenderTypeSet.of(RenderTypeHelper.LAYERS.stream().filter(types).toList()));
    }

    public static void setRenderLayer(Block block, ChunkRenderTypeSet types) {
        BLOCK_RENDER_TYPES.put(block, types);
    }

    public static void setRenderLayer(Fluid fluid, RenderType type) {
        TYPE_BY_FLUID.put(fluid, type);
    }
}
