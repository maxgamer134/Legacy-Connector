package legacyconnector.v1_20_1.net.minecraftforge.client;

import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182;

/**
 * Forge 1.18.2's {@code MinecraftForgeClient} (removed in Forge 41: the layer goes to {@code getQuads}, tooltip factories to an event, the partial
 * tick to the timer).
 */
public final class MinecraftForgeClient {
    private static final Map<Class<?>, Function<TooltipComponent, ClientTooltipComponent>> TOOLTIPS = new java.util.LinkedHashMap<>();
    private static boolean tooltipsBuilt;

    private MinecraftForgeClient() {}

    /**
     * Forge 36's registration of a custom sprite loader, named by a texture's {@code .mcmeta} ({@code "forge": {"loader": "modid:name"}}); Forge 37 moved
     * it to an event. A second loader for the same name is refused as Forge refused it.
     */
    public static void registerTextureAtlasSpriteLoader(net.minecraft.resources.Identifier name,
            legacyconnector.v1_20_1.net.minecraftforge.client.textures.ITextureAtlasSpriteLoader loader) {
        if (!legacyconnector.v1_20_1.net.minecraftforge.client.textures.TextureAtlasSpriteLoaderManager.mcc$register(name, loader))
            throw new IllegalStateException("TextureAtlasSpriteLoader " + name + " already registered");
    }

    /** Forge 36's lookup of a registered sprite loader, null when none has the name. */
    public static legacyconnector.v1_20_1.net.minecraftforge.client.textures.ITextureAtlasSpriteLoader getTextureAtlasSpriteLoader(
            net.minecraft.resources.Identifier name) {
        return legacyconnector.v1_20_1.net.minecraftforge.client.textures.TextureAtlasSpriteLoaderManager.get(name);
    }

    private static final Map<net.minecraft.resources.Identifier, java.util.function.Supplier<com.mojang.blaze3d.platform.NativeImage>> IMAGE_LAYERS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Forge 28 and 31: an image made in code for a layer of a layered texture. */
    public static void registerImageLayerSupplier(net.minecraft.resources.Identifier name,
            java.util.function.Supplier<com.mojang.blaze3d.platform.NativeImage> supplier) {
        IMAGE_LAYERS.put(name, supplier);
    }

    /** Forge 28 and 31: the registered image of that name, else the texture file. */
    public static com.mojang.blaze3d.platform.NativeImage getImageLayer(net.minecraft.resources.Identifier name,
            net.minecraft.server.packs.resources.ResourceManager resources) throws java.io.IOException {
        var supplier = IMAGE_LAYERS.get(name);
        if (supplier != null) return supplier.get();
        try (java.io.InputStream in = resources.open(name)) {
            return com.mojang.blaze3d.platform.NativeImage.read(in);
        }
    }

    /** The chunk layer the current thread meshes (set by the bridge of a 1.18.2 model's {@code getQuads}), or null. */
    public static RenderType getRenderType() {
        return Render1182.currentLayer();
    }

    /** Regions handed out by {@link #getRegionRenderCache}, keyed by section; read and filled on the render thread only. */
    private static final java.util.LinkedHashMap<Long, Object[]> REGIONS = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Object[]> eldest) {
            return size() > 64;
        }
    };

    /** The level the cached regions belong to (weakly: a left world is not kept); another level empties the cache. */
    private static java.lang.ref.WeakReference<net.minecraft.world.level.Level> regionLevel = new java.lang.ref.WeakReference<>(null);

    /** Client ticks a region is reused before it is copied again from the level. */
    private static final int REGION_TICKS = 20;

    /**
     * Forge 36's {@code getRegionRenderCache(level, pos)}: the block view of the chunk-render region around {@code pos}, which Forge kept from the
     * chunk's last rebuild (a mod's renderer draws a block model with it, and draws nothing when it is null). NeoForge keeps none, so the region is
     * copied from the level ({@code RenderRegionCache.createRegion}) and reused for a second, like Forge's last rebuild; null off the render thread,
     * for another level than the client's or for an empty section.
     */
    public static net.minecraft.client.renderer.chunk.RenderSectionRegion getRegionRenderCache(net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (level == null || pos == null || level != mc.level || !mc.isSameThread()) return null;
        net.minecraft.core.SectionPos section = net.minecraft.core.SectionPos.of(pos);
        if (regionLevel.get() != level) {
            REGIONS.clear();
            regionLevel = new java.lang.ref.WeakReference<>(level);
        }
        long now = level.getGameTime();
        Object[] cached = REGIONS.get(section.asLong());
        if (cached != null && now - (Long) cached[0] < REGION_TICKS && now >= (Long) cached[0]) {
            return (net.minecraft.client.renderer.chunk.RenderSectionRegion) cached[1];
        }
        net.minecraft.client.renderer.chunk.RenderSectionRegion region = new net.minecraft.client.renderer.chunk.RenderRegionCache().createRegion(level, section, false);
        REGIONS.put(section.asLong(), new Object[] {now, region});
        return region;
    }

    public static float getPartialTick() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getDeltaTracker().getGameTimeDeltaPartialTick(!mc.isPaused());
    }

    public static Locale getLocale() {
        String code = Minecraft.getInstance().getLanguageManager().getSelected();
        return Locale.forLanguageTag(code.replace('_', '-'));
    }

    /**
     * Mods register in client setup, which NeoForge runs after it built the tooltip factory table: a factory that comes late is added to the built
     * table (a private field of NeoForge's); one that comes first waits for the event ({@link #drainTooltips}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized <T extends TooltipComponent> void registerTooltipComponentFactory(Class<T> type,
            Function<? super T, ? extends ClientTooltipComponent> factory) {
        Function<TooltipComponent, ClientTooltipComponent> f = (Function) factory;
        if (!tooltipsBuilt) {
            TOOLTIPS.put(type, f);
            return;
        }
        try {
            java.lang.reflect.Field table = net.neoforged.neoforge.client.gui.ClientTooltipComponentManager.class.getDeclaredField("FACTORIES");
            table.setAccessible(true);
            Map<Class<? extends TooltipComponent>, Function<TooltipComponent, ClientTooltipComponent>> built = (Map) table.get(null);
            var copy = new java.util.HashMap<Class<? extends TooltipComponent>, Function<TooltipComponent, ClientTooltipComponent>>(built == null ? Map.of() : built);
            copy.put(type, f);
            table.set(null, com.google.common.collect.ImmutableMap.copyOf(copy));
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2").warn("Could not add the tooltip factory of {}: {}", type.getName(), e.toString());
        }
    }

    /** The factories registered before NeoForge's event, for it; later ones go straight to the table. */
    public static synchronized Map<Class<?>, Function<TooltipComponent, ClientTooltipComponent>> drainTooltips() {
        tooltipsBuilt = true;
        Map<Class<?>, Function<TooltipComponent, ClientTooltipComponent>> out = new java.util.LinkedHashMap<>(TOOLTIPS);
        TOOLTIPS.clear();
        return out;
    }
}
