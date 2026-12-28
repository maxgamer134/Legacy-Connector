package legacyconnector.v1_7_10.cpw.mods.fml.client.registry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;

/** Legacy renderer registration: entity renderers (drawn by the entity bridge) and block render handlers. */
public class RenderingRegistry {
    private static final Map<Integer, ISimpleBlockRenderingHandler> BLOCK_HANDLERS = new ConcurrentHashMap<>();
    /** The registered handler objects: a renderer that is block handler and tile renderer at once (one MalisisRenderer for both) is one object. */
    private static final java.util.Set<Object> HANDLER_OBJECTS = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    private static final RenderingRegistry INSTANCE = new RenderingRegistry();

    /** Forge's private field of this name, read reflectively (JABBA). */
    private final Map<Integer, ISimpleBlockRenderingHandler> blockRenderers = BLOCK_HANDLERS;
    private static int nextRenderId = 42;
    /** FML's private list of the entity renderers mods registered, in order (mods read it by reflection to find every mod renderer: Morph). */
    private final java.util.List<EntityRendererInfo> entityRenderers = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** FML's private record of one {@link #registerEntityRenderingHandler} call; its field names are FML's. */
    private static final class EntityRendererInfo {
        private final Class<?> target;
        private final Render renderer;

        private EntityRendererInfo(Class<?> target, Render renderer) {
            this.target = target;
            this.renderer = renderer;
        }
    }

    public static RenderingRegistry instance() {
        return INSTANCE;
    }

    public static void registerEntityRenderingHandler(Class<?> entityClass, Render renderer) {
        if (entityClass == null || renderer == null || !net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return; // a dedicated server has no renderers (mods register them unguarded)
        renderer.setRenderManager(RenderManager.instance);
        RenderManager.instance.entityRenderMap.put(entityClass, renderer);
        INSTANCE.entityRenderers.add(new EntityRendererInfo(entityClass, renderer));
    }

    public static synchronized int getNextAvailableRenderId() {
        return nextRenderId++;
    }

    public static void registerBlockHandler(ISimpleBlockRenderingHandler handler) {
        if (handler != null) {
            BLOCK_HANDLERS.put(handler.getRenderId(), handler);
            HANDLER_OBJECTS.add(handler);
        }
    }

    public static void registerBlockHandler(int renderId, ISimpleBlockRenderingHandler handler) {
        if (handler != null) {
            BLOCK_HANDLERS.put(renderId, handler);
            HANDLER_OBJECTS.add(handler);
        }
    }

    /** Whether {@code renderer} is also a registered block handler: chunk meshing threads then call into the same object (see LegacyBlockEntityRenderer). */
    public static boolean mcc$isBlockHandler(Object renderer) {
        return renderer != null && HANDLER_OBJECTS.contains(renderer);
    }

    public static ISimpleBlockRenderingHandler mcc$blockHandler(int renderId) {
        return BLOCK_HANDLERS.get(renderId);
    }

    /** Draws a block with the handler registered for a render type in the world (mods call it to reuse another mod's renderer). */
    public boolean renderWorldBlock(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer,
            legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block,
            int modelId) {
        ISimpleBlockRenderingHandler handler = BLOCK_HANDLERS.get(modelId);
        return handler != null && mcc$renderWorld(handler, renderer, world, x, y, z, block, modelId);
    }

    /**
     * A mod's handler draws while no chunk thread draws: 1.7.10 had one thread for all of it, and handlers keep what they are about to draw in
     * fields that the block, tile entity, item and entity drawing of the mod share. One mod's block covers even write the tiles of the next block
     * into the row they last pointed at, so a second thread left dirt on every cobblestone cover until the game was restarted (#310).
     */
    public static boolean mcc$renderWorld(ISimpleBlockRenderingHandler handler, legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer,
            legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block,
            int modelId) {
        boolean held = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.holdItemLock();
        try {
            return handler.renderWorldBlock(world, x, y, z, block, modelId, renderer);
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.releaseItemLock(held);
        }
    }

    /** {@link #mcc$renderWorld} for the item form. */
    public static void mcc$renderInventory(ISimpleBlockRenderingHandler handler, legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer,
            legacyconnector.v1_7_10.net.minecraft.block.Block block, int metadata, int modelId) {
        boolean held = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.holdItemLock();
        try {
            handler.renderInventoryBlock(block, metadata, modelId, renderer);
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.releaseItemLock(held);
        }
    }

    /** Draws a block's item form with the handler registered for a render type. */
    public void renderInventoryBlock(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer,
            legacyconnector.v1_7_10.net.minecraft.block.Block block, int metadata, int modelId) {
        ISimpleBlockRenderingHandler handler = BLOCK_HANDLERS.get(modelId);
        if (handler != null) mcc$renderInventory(handler, renderer, block, metadata, modelId);
    }

    public boolean renderItemAsFull3DBlock(int modelId) {
        ISimpleBlockRenderingHandler handler = BLOCK_HANDLERS.get(modelId);
        return handler != null && handler.shouldRender3DInInventory(modelId);
    }

    /**
     * FML 1.5.2 {@code addTextureOverride(fileToOverride, fileToAdd)}: deprecated in that FML, which answered -1 and did nothing (textures came from the
     * sprite sheets by then); the same here. 1.4.7's override of sheet tiles is not carried over.
     */
    public static int addTextureOverride(String fileToOverride, String fileToAdd) {
        return -1;
    }

    /** FML 1.5.2 {@code addTextureOverride(path, overlayPath, index)}: the body of that FML was commented out; nothing to do. */
    public static void addTextureOverride(String path, String overlayPath, int index) {
    }

    /** The five tiers' prefixes are 0 to 4; the ones mods add follow. */
    private static final java.util.List<String> ARMOUR = new java.util.ArrayList<>(java.util.List.of("leather", "chainmail", "iron", "diamond", "gold"));

    public static synchronized int addNewArmourRendererPrefix(String prefix) {
        int index = ARMOUR.indexOf(prefix);
        if (index < 0) {
            index = ARMOUR.size();
            ARMOUR.add(prefix);
            // FML appended the name to that public array, and mods look their own up in it; the class exists on a client only
            if (net.neoforged.fml.loading.FMLEnvironment.getDist() == net.neoforged.api.distmarker.Dist.CLIENT) legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderBiped.bipedArmorFilenamePrefix = ARMOUR.toArray(String[]::new);
        }
        return index;
    }

    /** The armour texture prefix of an {@code ItemArmor.renderIndex}; iron for an index nobody registered. */
    public static synchronized String mcc$armourPrefix(int index) {
        return index >= 0 && index < ARMOUR.size() ? ARMOUR.get(index) : "iron";
    }
}
