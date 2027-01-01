package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;

/**
 * 1.12.2 RegionRenderCacheBuilder: one {@link BufferBuilder} per block layer, the buffers a chunk compile task draws into. 1.21 compiles sections into its
 * own buffers; this class exists for legacy code that builds or reads one (and for the coremod hook places of the chunk compile, which hand legacy code a
 * task with such a cache, see {@code CoremodSitesR8B1122}).
 */
public class RegionRenderCacheBuilder {
    private final BufferBuilder[] mcc$worldRenderers = new BufferBuilder[BlockRenderLayer.values().length];

    public RegionRenderCacheBuilder() {
        this(2097152, 131072, 131072, 262144);
    }

    private RegionRenderCacheBuilder(int solid, int cutoutMipped, int cutout, int translucent) {
        mcc$worldRenderers[BlockRenderLayer.SOLID.ordinal()] = new BufferBuilder(solid);
        mcc$worldRenderers[BlockRenderLayer.CUTOUT_MIPPED.ordinal()] = new BufferBuilder(cutoutMipped);
        mcc$worldRenderers[BlockRenderLayer.CUTOUT.ordinal()] = new BufferBuilder(cutout);
        mcc$worldRenderers[BlockRenderLayer.TRANSLUCENT.ordinal()] = new BufferBuilder(translucent);
    }

    /** A cache with small starting buffers (they grow on demand): for the layer's own per-thread caches, not 1.12's 10 MB per worker. */
    public static RegionRenderCacheBuilder mcc$small() {
        return new RegionRenderCacheBuilder(2048, 2048, 2048, 2048);
    }

    public BufferBuilder getWorldRendererByLayer(BlockRenderLayer layer) {
        return mcc$worldRenderers[layer.ordinal()];
    }

    public BufferBuilder getWorldRendererByLayerId(int id) {
        BufferBuilder buffer = mcc$worldRenderers[id];
        org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesChunk1122.handedOut(buffer); // coremod hook site (no-op unless listed)
        return buffer;
    }
}
