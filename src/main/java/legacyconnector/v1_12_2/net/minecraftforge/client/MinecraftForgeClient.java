package legacyconnector.v1_12_2.net.minecraftforge.client;

import java.util.Locale;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;

/** Forge's client render state: the block render layer being drawn (models give layer-specific quads) and the render pass. */
public class MinecraftForgeClient {
    static final ThreadLocal<BlockRenderLayer> RENDER_LAYER = new ThreadLocal<>();
    static final ThreadLocal<Integer> RENDER_PASS = ThreadLocal.withInitial(() -> -1);
    private static int stencilBits = 0xFF;

    public static BlockRenderLayer getRenderLayer() {
        return RENDER_LAYER.get();
    }

    public static int getRenderPass() {
        return RENDER_PASS.get();
    }

    public static Locale getLocale() {
        try {
            String code = net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
            String[] parts = code.split("_", 2);
            return parts.length == 2 ? new Locale(parts[0], parts[1].toUpperCase(Locale.ROOT)) : new Locale(code);
        } catch (RuntimeException | LinkageError e) {
            return Locale.getDefault();
        }
    }

    /** A free stencil bit (the main target has an 8-bit stencil buffer when one is enabled), or -1. */
    public static synchronized int reserveStencilBit() {
        for (int bit = 0; bit < 8; bit++) {
            if ((stencilBits & (1 << bit)) != 0) {
                stencilBits &= ~(1 << bit);
                return bit;
            }
        }
        return -1;
    }

    public static synchronized void releaseStencilBit(int bit) {
        if (bit >= 0 && bit < 8) stencilBits |= 1 << bit;
    }

    /** Forge's: one cache for a world and a cube of 16 blocks, kept for a second, or until the cube is built anew. */
    private static final com.google.common.cache.Cache<org.apache.commons.lang3.tuple.Pair<legacyconnector.v1_12_2.net.minecraft.world.World, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos>,
            legacyconnector.v1_12_2.net.minecraft.world.ChunkCache> regionCache = com.google.common.cache.CacheBuilder.newBuilder().maximumSize(500).concurrencyLevel(5)
            .expireAfterAccess(1, java.util.concurrent.TimeUnit.SECONDS).build();

    public static void onRebuildChunk(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos position,
            legacyconnector.v1_12_2.net.minecraft.world.ChunkCache cache) {
        regionCache.put(org.apache.commons.lang3.tuple.Pair.of(world, position), cache);
    }

    public static void clearRenderCache() {
        regionCache.invalidateAll();
        regionCache.cleanUp();
    }

    /** The blocks around a position as a chunk cache (what 1.12 handed block renderers: the render chunk with a one-block border). */
    public static legacyconnector.v1_12_2.net.minecraft.world.ChunkCache getRegionRenderCache(legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        int x = pos.getX() & ~15, y = pos.getY() & ~15, z = pos.getZ() & ~15;
        var key = org.apache.commons.lang3.tuple.Pair.of(world, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z));
        var kept = regionCache.getIfPresent(key);
        if (kept != null) return kept;
        var made = new legacyconnector.v1_12_2.net.minecraft.world.ChunkCache(world, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x - 1, y - 1, z - 1),
                new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x + 16, y + 16, z + 16), 1);
        regionCache.put(key, made);
        return made;
    }

    private static final java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, java.util.function.Supplier<java.awt.image.BufferedImage>>
            bufferedImageSuppliers = new java.util.HashMap<>();

    /** A mod makes the picture of a pattern layer (banners, shields) itself instead of shipping a file. */
    public static void registerImageLayerSupplier(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation resourceLocation,
            java.util.function.Supplier<java.awt.image.BufferedImage> supplier) {
        bufferedImageSuppliers.put(resourceLocation, supplier);
    }

    /** The picture of a pattern layer: the mod's own, else the file. */
    public static java.awt.image.BufferedImage getImageLayer(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation resourceLocation,
            legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManager) throws java.io.IOException {
        var supplier = bufferedImageSuppliers.get(resourceLocation);
        if (supplier != null) return supplier.get();
        try (java.io.InputStream in = legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureUtil.open(resourceLocation)) {
            return legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureUtil.readBufferedImage(in);
        }
    }
}
