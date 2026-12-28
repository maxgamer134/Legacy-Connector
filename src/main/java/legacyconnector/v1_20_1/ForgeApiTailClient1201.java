package legacyconnector.v1_20_1;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.player.PlayerSkin;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.neoforged.fml.ModLoadingContext;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterNamedRenderTypesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Client-only part of {@link ForgeApiTail1201} (separate so a dedicated server never loads the client event classes); reached with a {@code TailClient.} prefix. */
public final class ForgeApiTailClient1201 {
    private ForgeApiTailClient1201() {}


    // ---- client events

    private static float partial(DeltaTracker tracker) {
        return tracker.getGameTimeDeltaPartialTick(false);
    }

    /**
     * {@code RegisterRenderers.registerEntityRenderer} of 1.20.1 code: Minecraft builds every entity renderer in one resource reload listener, and one
     * that throws (a renderer needing a 1.20.1 class 1.21.1 lacks) fails the whole reload, which Minecraft then rolls back and repeats. The provider is
     * guarded: a failure is logged once per entity type and the entity gets an empty renderer.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerEntityRenderer(EntityRenderersEvent.RegisterRenderers event, EntityType type,
            net.minecraft.client.renderer.entity.EntityRendererProvider provider) {
        if (copyFactory(provider, "entity renderer")) return;
        event.registerEntityRenderer(type, guardedEntityRenderer(type, provider));
    }

    // --- ATM8 client gaps
    /**
     * {@code EntityRenderers.register(type, provider)}, vanilla's static registration: guarded like the event's. Unguarded, a renderer that cannot be built
     * failed vanilla's entity renderer reload listener and the whole client resource reload (pack client run 25).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerEntityRendererStatic(EntityType type, net.minecraft.client.renderer.entity.EntityRendererProvider provider) {
        if (copyFactory(provider, "entity renderer")) return;
        registerEntityProvider(type, guardedEntityRenderer(type, provider));
    }

    /**
     * Vanilla's static {@code EntityRenderers.register}, one caller at a time. Legacy mods call it from their client setup handlers, which run in parallel;
     * 1.21.1's provider map is a fastutil map, which fails when two threads grow it at once (Forge 1.19.2's was a plain HashMap). Every static
     * registration the layer makes goes through here.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerEntityProvider(EntityType type, net.minecraft.client.renderer.entity.EntityRendererProvider provider) {
        synchronized (net.minecraft.client.renderer.entity.EntityRenderers.class) {
            net.minecraft.client.renderer.entity.EntityRenderers.register(type, provider);
        }
    }

    /** Vanilla's static {@code BlockEntityRenderers.register}, one caller at a time (as {@link #registerEntityProvider}). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerBlockEntityProvider(net.minecraft.world.level.block.entity.BlockEntityType type,
            net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider provider) {
        synchronized (net.minecraft.client.renderer.blockentity.BlockEntityRenderers.class) {
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(type, provider);
        }
    }
    // --- END ATM8 client gaps

    /** The provider, building a renderer that draws nothing when the legacy one cannot be built. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static net.minecraft.client.renderer.entity.EntityRendererProvider guardedEntityRenderer(EntityType type,
            net.minecraft.client.renderer.entity.EntityRendererProvider provider) {
        return context -> {
            try {
                return provider.create(context);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Renderer of legacy entity {} could not be built, it renders nothing: {}",
                        EntityType.getKey(type), e.toString());
                return new net.minecraft.client.renderer.entity.NoopRenderer<>(context);
            }
        };
    }

    private static final java.util.Set<String> COPY_FACTORIES_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A client factory (renderer, particle provider, menu screen) registered by a side-by-side copy whose native build is installed. The copy registers none
     * of its own content: its registry holders resolve to the native build's entries, so its factory would replace the native build's for the same type, and
     * the native build's objects would then reach the copy's code, which casts them to its own classes (a native particle's options cast to the copy's
     * relocated options class). Such registrations are left out; the native build's factories stay.
     */
    public static boolean copyFactory(Object factory, String what) {
        if (factory == null) return false;
        String unit = ForgeApi1201.copyBesideNative(factory.getClass());
        if (unit == null) return false;
        if (COPY_FACTORIES_LOGGED.add(unit + "/" + what)) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SideBySide").info("Client {} registrations of {} left out: the native build's stay", what, unit);
        }
        return true;
    }

    /** {@code RegisterParticleProvidersEvent.registerSpriteSet}: left out for a side-by-side copy ({@link #copyFactory}). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerSpriteSet(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event, net.minecraft.core.particles.ParticleType type,
            net.minecraft.client.particle.ParticleEngine.SpriteParticleRegistration registration) {
        if (copyFactory(registration, "particle provider")) return;
        event.registerSpriteSet(type, registration);
    }

    /** {@code RegisterParticleProvidersEvent.registerSprite}: left out for a side-by-side copy. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerSprite(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event, net.minecraft.core.particles.ParticleType type,
            net.minecraft.client.particle.ParticleProvider.Sprite sprite) {
        if (copyFactory(sprite, "particle provider")) return;
        event.registerSprite(type, sprite);
    }

    /** {@code RegisterParticleProvidersEvent.registerSpecial}: left out for a side-by-side copy. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerSpecial(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event, net.minecraft.core.particles.ParticleType type,
            net.minecraft.client.particle.ParticleProvider provider) {
        if (copyFactory(provider, "particle provider")) return;
        event.registerSpecial(type, provider);
    }

    /** {@code RegisterRenderers.registerBlockEntityRenderer} of 1.20.1 code, guarded the same way (a failed renderer draws nothing). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerBlockEntityRenderer(EntityRenderersEvent.RegisterRenderers event, net.minecraft.world.level.block.entity.BlockEntityType type,
            net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider provider) {
        if (copyFactory(provider, "block entity renderer")) return;
        event.registerBlockEntityRenderer(type, guardedBlockEntityRenderer(type, provider));
    }

    // --- ATM8 client gaps
    /**
     * {@code BlockEntityRenderers.register(type, provider)}, vanilla's static registration (a multi-loader library's Forge side calls it): guarded like the
     * event's. Unguarded, a renderer that cannot be built (a model part the mod makes in a form 1.21.1 lacks) failed vanilla's block entity renderer reload
     * listener and with it the whole client resource reload (pack client run 24).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerBlockEntityRendererStatic(net.minecraft.world.level.block.entity.BlockEntityType type,
            net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider provider) {
        if (copyFactory(provider, "block entity renderer")) return;
        registerBlockEntityProvider(type, guardedBlockEntityRenderer(type, provider));
    }
    // --- END ATM8 client gaps

    /** The provider, building a renderer that draws nothing when the legacy one cannot be built. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider guardedBlockEntityRenderer(
            net.minecraft.world.level.block.entity.BlockEntityType type, net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider provider) {
        return context -> {
            try {
                return provider.create(context);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Renderer of legacy block entity {} could not be built, it renders nothing: {}",
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), e.toString());
                return (be, partialTick, poseStack, buffers, light, overlay) -> { };
            }
        };
    }

    public static float guiPartialTick(RenderGuiEvent event) {
        return partial(event.getPartialTick());
    }

    public static float highlightPartialTick(RenderHighlightEvent event) {
        return partial(event.getDeltaTracker());
    }

    public static com.mojang.blaze3d.platform.Window guiWindow(RenderGuiEvent event) {
        return Minecraft.getInstance().getWindow();
    }


    // ---- RenderGuiOverlayEvent members on the native RenderGuiLayerEvent (the class the curated alias maps to)

    /**
     * Forge's {@code getOverlay()}: the {@code NamedGuiOverlay} of the vanilla overlay drawn by the layer, or the one a legacy mod registered under the layer's
     * id (both what {@code GuiOverlayManager.findOverlay} answers); a layer of a 1.21.1 mod gets a no-op wrapper carrying its id.
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay layerOverlay(RenderGuiLayerEvent event) {
        var overlay = legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.mcc$byEvent(event.getName());
        if (overlay != null) return overlay.type();
        var registered = legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.GuiOverlayManager.mcc$registered(event.getName());
        return registered != null ? registered
                : new legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay(event.getName(), (gui, graphics, partialTick, width, height) -> {
                });
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay layerOverlay(RenderGuiLayerEvent.Pre event) {
        return layerOverlay((RenderGuiLayerEvent) event);
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay layerOverlay(RenderGuiLayerEvent.Post event) {
        return layerOverlay((RenderGuiLayerEvent) event);
    }

    /**
     * Forge 47's {@code new RenderGuiOverlayEvent.Pre/Post(window, graphics, partialTick, overlay)}: a mod that draws an overlay in place of the
     * vanilla one (cancels its Pre) posts these itself so other mods' hooks around that overlay still run. NeoForge's event takes the frame's
     * delta tracker and the layer's name (what listeners match on; a legacy listener's getOverlay() answers the overlay by that name); the
     * layer itself draws nothing, as the poster has drawn the overlay already.
     */
    public static RenderGuiLayerEvent.Pre layerPre(com.mojang.blaze3d.platform.Window window, net.minecraft.client.gui.GuiGraphicsExtractor graphics, float partialTick,
            legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay overlay) {
        return new RenderGuiLayerEvent.Pre(graphics, Minecraft.getInstance().getDeltaTracker(), eventName(overlay), layerOf(overlay));
    }

    /** {@link #layerPre}'s Post. */
    public static RenderGuiLayerEvent.Post layerPost(com.mojang.blaze3d.platform.Window window, net.minecraft.client.gui.GuiGraphicsExtractor graphics, float partialTick,
            legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay overlay) {
        return new RenderGuiLayerEvent.Post(graphics, Minecraft.getInstance().getDeltaTracker(), eventName(overlay), layerOf(overlay));
    }

    private static net.minecraft.resources.Identifier eventName(legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay overlay) {
        var vanilla = legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.mcc$byId(overlay.id());
        return vanilla != null ? vanilla.mcc$eventName() : overlay.id();
    }

    private static net.minecraft.client.gui.LayeredDraw.Layer layerOf(legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.NamedGuiOverlay overlay) {
        return (graphics, delta) -> {
        };
    }

    public static float layerPartialTick(RenderGuiLayerEvent event) {
        return partial(event.getPartialTick());
    }

    public static float layerPartialTick(RenderGuiLayerEvent.Pre event) {
        return partial(event.getPartialTick());
    }

    public static float layerPartialTick(RenderGuiLayerEvent.Post event) {
        return partial(event.getPartialTick());
    }

    public static com.mojang.blaze3d.platform.Window layerWindow(RenderGuiLayerEvent event) {
        return Minecraft.getInstance().getWindow();
    }

    public static com.mojang.blaze3d.platform.Window layerWindow(RenderGuiLayerEvent.Pre event) {
        return Minecraft.getInstance().getWindow();
    }

    public static com.mojang.blaze3d.platform.Window layerWindow(RenderGuiLayerEvent.Post event) {
        return Minecraft.getInstance().getWindow();
    }

    public static double scrollDelta(ScreenEvent.MouseScrolled event) {
        return event.getScrollDeltaY();
    }

    /** The debug screen lists are ArrayLists in practice; a different list type is copied (and edits to the copy are lost). */
    public static ArrayList<String> debugLeft(CustomizeGuiOverlayEvent.DebugText event) {
        List<String> l = event.getLeft();
        return l instanceof ArrayList<String> a ? a : new ArrayList<>(l);
    }

    public static ArrayList<String> debugRight(CustomizeGuiOverlayEvent.DebugText event) {
        List<String> l = event.getRight();
        return l instanceof ArrayList<String> a ? a : new ArrayList<>(l);
    }

    // ---- audit of the client events (docs/wiki/Legacy-1.20.1-Client-Events.md): float -> DeltaTracker, String -> Identifier, renamed getters

    public static float customizePartialTick(CustomizeGuiOverlayEvent event) {
        return partial(event.getPartialTick());
    }

    public static float customizePartialTick(CustomizeGuiOverlayEvent.BossEventProgress e) { return customizePartialTick((CustomizeGuiOverlayEvent) e); }

    public static float customizePartialTick(CustomizeGuiOverlayEvent.Chat e) { return customizePartialTick((CustomizeGuiOverlayEvent) e); }

    public static float customizePartialTick(CustomizeGuiOverlayEvent.DebugText e) { return customizePartialTick((CustomizeGuiOverlayEvent) e); }

    public static float highlightPartialTick(RenderHighlightEvent.Entity e) { return highlightPartialTick((RenderHighlightEvent) e); }

    public static float levelStagePartialTick(RenderLevelStageEvent event) {
        return partial(event.getPartialTick());
    }

    /** The pose each event's listeners get (render thread only). */
    private static final java.util.Map<RenderLevelStageEvent, com.mojang.blaze3d.vertex.PoseStack> STAGE_POSES = new java.util.WeakHashMap<>();

    /**
     * {@code RenderLevelStageEvent.getPoseStack()}: up to 1.20.1 the pose of every stage held the camera's rotation. 1.21.1 hands out an empty pose, and has the
     * rotation in RenderSystem's model view only from the entities to the weather: at {@code AFTER_SKY}, the solid and cut-out block layers and
     * {@code AFTER_LEVEL} it is in neither, and what a mod drew there stood still in front of north, whatever way the player looked. Which stages those are is
     * not asked by name (a mod may add stages, a renderer may post them elsewhere): the pose is the event's model view without what RenderSystem holds. All
     * listeners of an event get the same one.
     */
    public static com.mojang.blaze3d.vertex.PoseStack levelStagePose(RenderLevelStageEvent event) {
        return STAGE_POSES.computeIfAbsent(event, e -> stagePose(e.getPoseStack(), e.getModelViewMatrix(), com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()));
    }

    static com.mojang.blaze3d.vertex.PoseStack stagePose(com.mojang.blaze3d.vertex.PoseStack own, org.joml.Matrix4f eventView, org.joml.Matrix4f systemView) {
        // a mod may post the event itself, with a pose that holds the rotation already
        if (eventView == null || !isIdentity(own.last().pose(), 1.0E-6F) || Math.abs(systemView.determinant()) < 1.0E-6F) return own;
        org.joml.Matrix4f missing = new org.joml.Matrix4f(systemView).invert().mul(eventView);
        if (isIdentity(missing, 1.0E-4F)) return own;
        com.mojang.blaze3d.vertex.PoseStack pose = new com.mojang.blaze3d.vertex.PoseStack();
        pose.mulPose(missing);
        return pose;
    }

    private static boolean isIdentity(org.joml.Matrix4f m, float delta) {
        return m.equals(new org.joml.Matrix4f(), delta);
    }

    /** 1.20.1 had one scroll value (the vertical one); 1.21.1 has an axis each. */
    public static double inputScrollDelta(InputEvent.MouseScrollingEvent event) {
        return event.getScrollDeltaY();
    }

    public static boolean pressedHandled(ScreenEvent.MouseButtonPressed.Post event) {
        return event.wasClickHandled();
    }

    public static boolean releasedHandled(ScreenEvent.MouseButtonReleased.Post event) {
        return event.wasReleaseHandled();
    }

    // the entity renderer lookups of EntityRenderersEvent.AddLayers: 1.20.1 returned LivingEntityRenderer from the living ones and named the player skins by String

    @SuppressWarnings("rawtypes")
    public static EntityRenderer addLayersEntityRenderer(EntityRenderersEvent.AddLayers event, EntityType type) {
        return event.getRenderer(type);
    }

    /** The living renderer of the type, null when its renderer is not one (as 1.20.1's cast-free lookup returned null for those). */
    @SuppressWarnings("rawtypes")
    public static LivingEntityRenderer addLayersLivingRenderer(EntityRenderersEvent.AddLayers event, EntityType type) {
        return event.getRenderer(type) instanceof LivingEntityRenderer<?, ?> living ? living : null;
    }

    @SuppressWarnings("rawtypes")
    public static EntityRenderer addLayersPlayerSkin(EntityRenderersEvent.AddLayers event, String skin) {
        return event.getSkin(PlayerSkin.Model.byName(skin));
    }

    @SuppressWarnings("rawtypes")
    public static LivingEntityRenderer addLayersLivingSkin(EntityRenderersEvent.AddLayers event, String skin) {
        return event.getSkin(PlayerSkin.Model.byName(skin)) instanceof LivingEntityRenderer<?, ?> living ? living : null;
    }

    // the registrations that took a bare name in 1.20.1 and a Identifier now: the name lives in the namespace of the mod being loaded, its content
    // namespace (a mod hosted under a reserved id as <id>_legacy keeps <id>: its model files name "<id>:turtle")

    private static Identifier activeName(String name) {
        return name.indexOf(':') >= 0 ? Identifier.parse(name) : Identifier.fromNamespaceAndPath(legacyconnector.v1_20_1.ForgeApiTail1201.activeNamespace(net.neoforged.fml.ModLoadingContext.get()), name);
    }

    /** {@code ModelEvent.RegisterAdditional.register(Identifier)}: the model is a standalone one in 1.21.1. */
    public static void registerAdditionalModel(ModelEvent.RegisterAdditional event, Identifier model) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat.registerAdditional(event, model);
    }

    public static void registerGeometryLoader(ModelEvent.RegisterGeometryLoaders event, String name, IGeometryLoader<?> loader) {
        event.register(activeName(name), loader);
    }

    public static void registerNamedRenderType(RegisterNamedRenderTypesEvent event, String name, RenderType block, RenderType entity) {
        event.register(activeName(name), block, entity);
    }

    public static void registerNamedRenderType(RegisterNamedRenderTypesEvent event, String name, RenderType block, RenderType entity, RenderType fabulous) {
        event.register(activeName(name), block, entity, fabulous);
    }

    // ---- exact-owner overloads (the rewritten call passes the receiver typed as the class the mod called it on)

    public static float guiPartialTick(RenderGuiEvent.Post e) { return guiPartialTick((RenderGuiEvent) e); }

    public static float guiPartialTick(RenderGuiEvent.Pre e) { return guiPartialTick((RenderGuiEvent) e); }

    public static com.mojang.blaze3d.platform.Window guiWindow(RenderGuiEvent.Post e) { return guiWindow((RenderGuiEvent) e); }

    public static com.mojang.blaze3d.platform.Window guiWindow(RenderGuiEvent.Pre e) { return guiWindow((RenderGuiEvent) e); }

    public static float highlightPartialTick(RenderHighlightEvent.Block e) { return highlightPartialTick((RenderHighlightEvent) e); }

    public static double scrollDelta(ScreenEvent.MouseScrolled.Pre e) { return scrollDelta((ScreenEvent.MouseScrolled) e); }

    public static double scrollDelta(ScreenEvent.MouseScrolled.Post e) { return scrollDelta((ScreenEvent.MouseScrolled) e); }}
