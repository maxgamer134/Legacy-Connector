package org.kylebeep.legacyconnector.v1_18_2.client;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.client.MinecraftForgeClient;
import legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_18_2.Buses1182;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Forge 1.18.2 client events and registries that Forge 41 removed, on NeoForge 1.21.1's (forward stage B): key bindings, tooltip factories,
 * {@code ModelRegistryEvent} with special models, {@code TextureStitchEvent.Pre} sprites, {@code RenderLevelLastEvent}.
 */
public final class Client1182 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");
    private static final java.util.List<java.util.function.BiConsumer<TextureAtlas, java.util.function.Consumer<ResourceLocation>>> EXTRA_PRE_STITCH =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Registers an extra pre-stitch callback (e.g. Architectury 1.19.2's ClientTextureStitchEvent.PRE) without coupling Client1182 to optional libraries. */
    public static void registerPreStitch(java.util.function.BiConsumer<TextureAtlas, java.util.function.Consumer<ResourceLocation>> hook) {
        if (hook != null) EXTRA_PRE_STITCH.add(hook);
    }

    /** The atlases Forge 1.18.2 posted the stitch event for, with the 1.19.3+ atlas definition ({@code assets/<ns>/atlases/<path>.json}) of each. */
    private static Map<ResourceLocation, ResourceLocation> atlases;

    /**
     * Built lazily on first client resource reload rather than in {@code <clinit>}: {@link #install} runs during mod construction, when touching
     * {@link Sheets} triggers NeoForge's {@code Sheets loaded too early} guard.
     */
    static Map<ResourceLocation, ResourceLocation> atlases() {
        if (atlases != null) return atlases;
        Map<ResourceLocation, ResourceLocation> map = new LinkedHashMap<>();
        map.put(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.withDefaultNamespace("blocks"));
        map.put(Sheets.BANNER_SHEET, ResourceLocation.withDefaultNamespace("banner_patterns"));
        map.put(Sheets.BED_SHEET, ResourceLocation.withDefaultNamespace("beds"));
        map.put(Sheets.CHEST_SHEET, ResourceLocation.withDefaultNamespace("chests"));
        map.put(Sheets.SHIELD_SHEET, ResourceLocation.withDefaultNamespace("shield_patterns"));
        map.put(Sheets.SIGN_SHEET, ResourceLocation.withDefaultNamespace("signs"));
        map.put(Sheets.SHULKER_SHEET, ResourceLocation.withDefaultNamespace("shulker_boxes"));
        map.put(ResourceLocation.withDefaultNamespace("textures/atlas/particles.png"), ResourceLocation.withDefaultNamespace("particles"));
        map.put(ResourceLocation.withDefaultNamespace("textures/atlas/paintings.png"), ResourceLocation.withDefaultNamespace("paintings"));
        map.put(ResourceLocation.withDefaultNamespace("textures/atlas/mob_effects.png"), ResourceLocation.withDefaultNamespace("mob_effects"));
        atlases = map;
        return map;
    }

    private Client1182() {}

    /** {@code modIds}: the mods hosted through the 1.20.1 chain (the events reach the 1.18.2 ones among them). */
    /** The legacy mods this client hosts, for events a mod's own code has Forge post ({@link #postStitchPre}). */
    private static volatile Collection<String> hostedMods = java.util.List.of();

    /**
     * Forge 40 to 43's {@code ForgeHooksClient.onTextureStitchedPre(atlas, sprites)}: a mod that stitches an atlas of its own posts the stitch event for
     * it, and the mods' handlers add to its sprites.
     */
    public static void postStitchPre(TextureAtlas atlas, Set<ResourceLocation> sprites) {
        Buses1182.postEach(hostedMods, () -> new TextureStitchPre1182(atlas, sprites), "TextureStitchEvent.Pre");
    }

    public static void install(IEventBus layerBus, Collection<String> modIds) {
        hostedMods = java.util.List.copyOf(modIds);
        layerBus.addListener((RegisterKeyMappingsEvent e) -> {
            for (var key : ClientRegistry.drain()) e.register(key);
        });
        layerBus.addListener(Client1182::onTooltipFactories);
        layerBus.addListener(org.kylebeep.legacyconnector.v1_13_2.migrate.ClientMenus1132::onRegisterScreens);
        // stacks mods added to the creative search trees (1.16-1.18 handed out trees that took them): search-only entries of the tabs
        layerBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySearchRegistry::addSearchEntries);
        layerBus.addListener(org.kylebeep.legacyconnector.v1_18_2.fluids.FluidClient1182::registerExtensions);
        // HUD overlays and RenderGameOverlayEvent
        org.kylebeep.legacyconnector.v1_18_2.client.gui.GuiEvents1182.install(layerBus);
        // Forge 1.18.2 posted ModelRegistryEvent before models were read: mods register model loaders and special models in it. NeoForge's first event of a
        // model reload is RegisterGeometryLoaders (its loader table is built from it); special models are handed over in RegisterAdditional.
        layerBus.addListener((ModelEvent.RegisterGeometryLoaders e) -> {
            // not from the early registration before the legacy stitch event (geometryLoadersReady): that runs while the mods load, before client
            // setup, and handlers wait for their own client setup there (Patchouli's book models: the client hung); the model manager's reload posts it
            if (!EARLY_LOADERS.get()) {
                Buses1182.postEach(ModelRegistry1182.due(modIds), ModelRegistry1182::new, "ModelRegistryEvent");
                org.kylebeep.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182.freeze();
            }
            org.kylebeep.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182.register(e);
        });
        layerBus.addListener(org.kylebeep.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182::registerListeners);
        layerBus.addListener((ModelEvent.RegisterAdditional e) -> ForgeModelBakery.during(e, () -> {}));
        NeoForge.EVENT_BUS.addListener(Client1182::onRenderLevelStage);
        org.kylebeep.legacyconnector.client.WorldLastDepth.listens(org.kylebeep.legacyconnector.v1_14_4.client.RenderWorldLast1144::heard);
        org.kylebeep.legacyconnector.client.WorldLastDepth.listens(org.kylebeep.legacyconnector.v1_13_2.client.RenderWorldLast1132::heard);
        // the stitch event runs when an atlas reads its definition (after the model reload registered the geometry loaders and posted
        // ModelRegistryEvent, and after client setup), not while the generated pack is built
        GeneratedPack.addLateAtlasSprites(ATLAS_DEFINITIONS, definition -> lateStitch(modIds, definition));
    }

    /** The definitions of the atlases Forge posted the stitch event for (the values of {@link #atlases()}, named without touching {@code Sheets}). */
    private static final java.util.List<ResourceLocation> ATLAS_DEFINITIONS = java.util.stream.Stream.of("blocks", "banner_patterns", "beds", "chests",
            "shield_patterns", "signs", "shulker_boxes", "particles", "paintings", "mob_effects").map(ResourceLocation::withDefaultNamespace).toList();

    /** Counted down once every mod's client setup has run ({@code CommonModLoader.load}, before its registration task; {@code ClientSetupDone1182Mixin}). */
    private static final java.util.concurrent.CountDownLatch SIDED_SETUP = new java.util.concurrent.CountDownLatch(1);

    /** Every mod's client setup has run. */
    public static void sidedSetupDone() {
        SIDED_SETUP.countDown();
    }

    private static final Object STITCH_LOCK = new Object();

    /**
     * Waits for the mods' client setup on a resource reload worker (only the atlas loader's own read of a definition gets here). The wait is a
     * managed block: the reload's worker pool starts a compensating thread, so the setup work and the rest of the reload, which run on the same
     * pool, keep going while atlases wait (several atlases load at once, each would hold a worker).
     */
    private static void awaitSidedSetup(ResourceLocation definition) {
        long start = System.nanoTime();
        long deadline = start + java.util.concurrent.TimeUnit.SECONDS.toNanos(120);
        try {
            java.util.concurrent.ForkJoinPool.managedBlock(new java.util.concurrent.ForkJoinPool.ManagedBlocker() {
                @Override
                public boolean block() throws InterruptedException {
                    SetupWait1182.await(SIDED_SETUP, deadline, Client1182::loadingFailed);
                    return true;
                }

                @Override
                public boolean isReleasable() {
                    return SetupWait1182.over(SIDED_SETUP, deadline, Client1182::loadingFailed);
                }
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        if (loadingFailed()) return;
        if (SIDED_SETUP.getCount() > 0) {
            LOG.warn("Client setup had not finished after {} s; the legacy stitch event for {} runs without it", ms / 1000, definition);
        } else if (ms >= 1000) {
            LOG.info("The legacy stitch event for {} waited {} ms for the mods' client setup", definition, ms);
        }
    }

    /** The mod loader holds an error: no client setup will come, and the error screen is what the reload is for. */
    private static boolean loadingFailed() {
        try {
            return net.neoforged.fml.ModLoader.hasErrors();
        } catch (RuntimeException e) {
            return false; // the list is being written
        }
    }

    /**
     * Forge 36 to 40's {@code TextureStitchEvent.Pre} for the atlas of {@code definition}, posted where Forge posted it: by the model loader, after the
     * mods' client setup and after {@code ModelRegistryEvent} (the model loaders a mod registers there are known: IE parses its dynamic models with
     * them in its stitch handler). In 1.21.1 that is the moment the atlas reads its definition: the model reload has registered the geometry loaders
     * (with the legacy {@code ModelRegistryEvent}) before it schedules the atlases. On the first load the mods' client setup runs at the same time, so
     * this waits for it. The sprites the mods add join the definition. One atlas at a time and in the old order, as Forge stitched them
     * ({@link StitchOrder1182}).
     */
    static java.util.Collection<ResourceLocation> lateStitch(Collection<String> modIds, ResourceLocation definition) {
        if (SIDED_SETUP.getCount() > 0 && !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) awaitSidedSetup(definition);
        if (loadingFailed()) return java.util.List.of(); // the mods are not set up, and NeoForge sends them no events any more
        synchronized (STITCH_LOCK) {
            geometryLoadersReady();
            return STITCH_ORDER.sprites(definition, atlas -> stitch(modIds, atlas));
        }
    }

    private static final StitchOrder1182 STITCH_ORDER = new StitchOrder1182();

    /** Posts the stitch event for the atlas of {@code definition}: the sprites the mods add. */
    private static java.util.Collection<ResourceLocation> stitch(Collection<String> modIds, ResourceLocation definition) {
        ResourceLocation location = null;
        for (var atlas : atlases().entrySet()) if (atlas.getValue().equals(definition)) location = atlas.getKey();
        TextureAtlas texture = location == null ? null : atlas(location);
        if (texture == null) return java.util.List.of();
        Set<ResourceLocation> sprites = new LinkedHashSet<>();
        // Forge 40 stitched every fluid's textures into the block atlas
        if (location.equals(TextureAtlas.LOCATION_BLOCKS)) org.kylebeep.legacyconnector.v1_18_2.fluids.FluidClient1182.addTextures(sprites);
        org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201.duringEarlyClientEvent(() ->
                Buses1182.postEach(modIds, () -> new TextureStitchPre1182(texture, sprites), "TextureStitchEvent.Pre"));
        for (var hook : EXTRA_PRE_STITCH) {
            try {
                hook.accept(texture, sprites::add);
            } catch (RuntimeException e) {
                LOG.warn("Extra pre-stitch callback threw for {}: {}", definition, e.toString());
            }
        }
        try {
            sprites.addAll(org.kylebeep.legacyconnector.v1_20_1.migrate.AtlasStitch1201.added(texture, sprites, Minecraft.getInstance().getResourceManager()));
        } catch (RuntimeException e) {
            LOG.warn("A mod's hook on the stitching of {} threw", definition, e);
        }
        return sprites;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onTooltipFactories(RegisterClientTooltipComponentFactoriesEvent e) {
        for (var entry : MinecraftForgeClient.drainTooltips().entrySet()) {
            e.register((Class) entry.getKey(), (java.util.function.Function) entry.getValue());
        }
    }

    private static void onRenderLevelStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        float partialTick = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (org.kylebeep.legacyconnector.v1_20_1.ZombieAid1201.Listeners.any(NeoForge.EVENT_BUS, RenderLevelLast1182.class)) {
            // a handler that leaves the depth test off would leave it so for whatever is drawn next without a render type of its own
            boolean depth = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
            org.kylebeep.legacyconnector.client.WorldLastCount.during(() -> NeoForge.EVENT_BUS.post(new RenderLevelLast1182(e.getLevelRenderer(),
                    legacyconnector.v1_20_1.ForgeApiTailClient1201.levelStagePose(e), partialTick, e.getProjectionMatrix(), System.nanoTime())));
            if (depth) com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        }
        org.kylebeep.legacyconnector.v1_14_4.client.RenderWorldLast1144.post(e, partialTick);
        org.kylebeep.legacyconnector.v1_13_2.client.RenderWorldLast1132.post(e, partialTick);
    }

    /**
     * Forge 36-43 posted the stitch event from the model bakery, after the model loaders were registered, so a handler could read model files with
     * Forge's model deserializer (IE parses its revolver models there). 1.21.1 registers the geometry loaders when the model manager reloads, before
     * it schedules its atlases; an atlas read before that (none of vanilla's: the model manager's reload is registered before the other atlas
     * holders) has them registered here first, without the legacy ModelRegistryEvent (the model manager registers them again, from a new map).
     */
    private static void geometryLoadersReady() {
        if (net.neoforged.neoforge.client.model.geometry.GeometryLoaderManager.getLoaderList() != null) return;
        EARLY_LOADERS.set(true);
        try {
            net.neoforged.neoforge.client.model.geometry.GeometryLoaderManager.init();
        } catch (RuntimeException e) {
            LOG.warn("Registering the geometry loaders before the legacy stitch event failed: {}", e.toString());
        } finally {
            EARLY_LOADERS.set(false);
        }
    }

    /** True while the geometry loaders are registered early, for the legacy stitch event (not a model reload: no ModelRegistryEvent then). */
    private static final ThreadLocal<Boolean> EARLY_LOADERS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** The atlas texture, without registering a texture of that name when there is none yet (TextureManager.getTexture would). */
    private static TextureAtlas atlas(ResourceLocation location) {
        try {
            AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(location, null);
            return texture instanceof TextureAtlas atlas ? atlas : null;
        } catch (RuntimeException e) {
            LOG.debug("no atlas {} yet: {}", location, e.toString());
            return null;
        }
    }

}
