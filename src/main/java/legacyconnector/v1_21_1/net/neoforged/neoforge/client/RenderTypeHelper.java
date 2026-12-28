package legacyconnector.v1_21_1.net.neoforged.neoforge.client;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;

/** The block layers of Minecraft 1.21.1 as render types, and NeoForge's helpers around them. */
public final class RenderTypeHelper {
    /** The three layers left of the old five: "cutout mipped" became one with cutout, and tripwire with translucent. */
    public static final List<RenderType> LAYERS = List.of(RenderTypes.solidMovingBlock(), RenderTypes.cutoutMovingBlock(),
            RenderTypes.translucentMovingBlock());
    private static final ThreadLocal<Boolean> ASKING = ThreadLocal.withInitial(() -> false);

    private RenderTypeHelper() {
    }

    public static RenderType solid() {
        return LAYERS.get(0);
    }

    public static RenderType cutout() {
        return LAYERS.get(1);
    }

    public static RenderType cutoutMipped() {
        return cutout();
    }

    public static RenderType translucent() {
        return LAYERS.get(2);
    }

    public static RenderType tripwire() {
        return translucent();
    }

    public static List<RenderType> chunkBufferLayers() {
        return LAYERS;
    }

    public static RenderType ofLayer(ChunkSectionLayer layer) {
        return LAYERS.get(layer.ordinal());
    }

    /** The layer of the world a render type stands for; solid for any other render type. */
    public static ChunkSectionLayer layerOf(RenderType type) {
        int index = LAYERS.indexOf(type);
        return ChunkSectionLayer.values()[Math.max(index, 0)];
    }

    /** The layers a block draws in: what a mod registered for it, else what the faces of its own model say. */
    public static ChunkRenderTypeSet layersOf(BlockState state) {
        ChunkRenderTypeSet set = ItemBlockRenderTypes.BLOCK_RENDER_TYPES.get(state.getBlock());
        if (set != null) return set;
        if (ASKING.get()) return ChunkRenderTypeSet.of(solid());
        ASKING.set(true);
        try {
            List<BlockStateModelPart> parts = new ArrayList<>();
            Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(42L), parts);
            List<RenderType> found = new ArrayList<>();
            for (BlockStateModelPart part : parts) {
                for (BakedQuad quad : part.getQuads(null)) found.add(ofLayer(quad.materialInfo().layer()));
                for (Direction side : Direction.values()) {
                    for (BakedQuad quad : part.getQuads(side)) found.add(ofLayer(quad.materialInfo().layer()));
                }
            }
            return found.isEmpty() ? ChunkRenderTypeSet.of(solid()) : ChunkRenderTypeSet.of(found);
        } finally {
            ASKING.set(false);
        }
    }

    public static RenderType getEntityRenderType(RenderType chunkType, boolean cull) {
        return chunkType == translucent() ? Sheets.translucentBlockSheet() : Sheets.cutoutBlockSheet();
    }

    public static RenderType getMovingBlockRenderType(RenderType type) {
        return type;
    }

    public static RenderType getFallbackItemRenderType(ItemStack stack, BakedModel model, boolean cull) {
        if (stack.getItem() instanceof BlockItem item) {
            ChunkRenderTypeSet types = model.getRenderTypes(item.getBlock().defaultBlockState(), RandomSource.create(42L), ModelData.EMPTY);
            return getEntityRenderType(types.contains(translucent()) ? translucent() : solid(), cull);
        }
        return Sheets.translucentBlockSheet();
    }

    /** The groups NeoForge names for the "render_type" entry of a model file. */
    public static RenderTypeGroup byName(Identifier name) {
        if (!name.getNamespace().equals("minecraft")) return RenderTypeGroup.EMPTY;
        return switch (name.getPath()) {
            case "solid" -> new RenderTypeGroup(solid(), RenderTypes.entitySolid(TextureAtlas.LOCATION_BLOCKS));
            case "cutout", "cutout_mipped", "cutout_mipped_all" -> new RenderTypeGroup(cutout(), RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS));
            case "translucent", "tripwire" -> new RenderTypeGroup(translucent(), Sheets.translucentBlockSheet());
            default -> RenderTypeGroup.EMPTY;
        };
    }
}
