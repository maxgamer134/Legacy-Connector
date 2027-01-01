package org.kylebeep.legacyconnector.v1_20_1;

import legacyconnector.v1_20_1.compat.PalladiumFlightDebugCompat;
import legacyconnector.v1_20_1.net.minecraftforge.client.ConfigScreenHandler$ConfigScreenFactory;
import legacyconnector.v1_20_1.net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import legacyconnector.v1_20_1.net.minecraftforge.client.event.RenderGuiOverlayEvent;
import legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import legacyconnector.v1_20_1.net.minecraftforge.event.TickEvent;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client-only part of {@link Forge1201Runtime} (kept apart so the server never loads client classes). */
final class Forge1201Client {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");

    private Forge1201Client() {
    }

    /** The Forge result of a name tag event's current value; null for any other event. */
    static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result readResult(Object event) {
        if (!(event instanceof net.neoforged.neoforge.client.event.RenderNameTagEvent e)) return null;
        return switch (e.canRender()) {
            case TRUE -> legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW;
            case FALSE -> legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY;
            default -> legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT;
        };
    }

    /** After the mods' handlers: the result one stored decides, as in Forge's renderer (not DENY, and ALLOW or the game's own rule). */
    static void onNameTag(net.neoforged.neoforge.client.event.RenderNameTagEvent e) {
        var result = legacyconnector.v1_20_1.ForgeApi1201.storedResult(e);
        if (result == null || result == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT) return;
        e.setCanRender(result == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW
                ? net.neoforged.neoforge.common.util.TriState.TRUE : net.neoforged.neoforge.common.util.TriState.FALSE);
    }

    static void init(IEventBus modBus) {
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMapDecorationRenderers::register);
        // the client's tags arrive before login since 1.20.2; legacy mods waiting for login plus tags (JEI) get them again after it
        org.kylebeep.legacyconnector.v1_20_1.migrate.ClientTagsAfterLogin1201.install();
        boolean flightDiagnosticsEnabled = PalladiumFlightDebugCompat.isEnabled();
        if (flightDiagnosticsEnabled) {
            // This observer is owned by Legacy Connector, not by PalladiumCore's translated nested jar.
            // It proves whether the NeoForge client event bus itself receives the relevant key input.
            NeoForge.EVENT_BUS.addListener(Forge1201Client::onKeyInput);
        }
        PalladiumFlightDebugCompat.logClientBootstrap(flightDiagnosticsEnabled);

        NeoForge.EVENT_BUS.addListener(Forge1201Client::onClientTickPre);
        NativeResults1201.clientRead = Forge1201Client::readResult;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Forge1201Client::onNameTag);
        NeoForge.EVENT_BUS.addListener(Forge1201Client::onClientTickPost);
        // Forge's per-frame RenderTickEvent (START before the frame is drawn, END after) is NeoForge's RenderFrameEvent.Pre/Post
        NeoForge.EVENT_BUS.addListener(Forge1201Client::onRenderFramePre);
        NeoForge.EVENT_BUS.addListener(Forge1201Client::onRenderFramePost);
        modBus.addListener(Forge1201Client::onRegisterLayers);
        // Forge 1.20.1's custom sprite loaders are registered where Forge did it, early in client start (NeoForge registers sprite source types there)
        modBus.addListener(Forge1201Client::onRegisterSpriteSourceTypes);
        modBus.addListener(Forge1201Client::onClientSetup);
        // Forge 1.20.1 model loader names in models made at runtime (forge:empty, forge:fluid_container...)
        modBus.addListener(ForgeModelLoaders1201::register);
        // 1.20.1's position_tex_color_normal core program (GameRenderer.getPositionTexColorNormalShader), with its blending
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.PositionTexColorNormalShaderClient1201::register);
        // 1.17-1.19.4's block and new_entity core programs (GameRenderer.getBlockShader / getNewEntityShader), with their blending
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.RemovedCoreShadersClient1201::register);
        // 1.20.1's position_color_tex core program, loaded with the layer's POSITION_COLOR_TEX format (1.20.1's element order)
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.PositionColorTexClient1201::register);
        // 1.20.1's blit_screen program (position, uv, colour; matrices, colour modulator, alpha blending) for mods that read GameRenderer.blitShader
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.BlitScreenClient1201::register);
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.PositionTexLightmapColorClient1201::register);
        // 1.20.1's tab button sheet, which 1.21.1 ships only as sprites, rebuilt from them on every resource reload
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.TabButtonSheetClient1201::register);
        // the search trees mods registered up to 1.18.2 are refreshed on every resource reload
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySearchRegistry::registerListener);
        // Forge 1.18.2 client events and registries (forward stage B): key bindings, tooltip factories, model registry, stitch, level-last
        org.kylebeep.legacyconnector.v1_18_2.client.Client1182.install(modBus, Forge1201Runtime.modIds());
        // Forge 1.16.5 item renderers given with the item properties (forward stage A1)
        org.kylebeep.legacyconnector.v1_16_5.migrate.Client1165.install(modBus);
        // Forge 28's event before a living entity's name (forward stage Z0)
        org.kylebeep.legacyconnector.v1_14_4.migrate.Specials1144.install();
        // from a mod's window straight back to the inventory, up to 1.18.2; last, when no handler puts another screen in its place
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_18_2.client.InventoryReturn1182::onOpening);
        // before every handler: 1.18.2 and 1.19.2 mods draw their own hearts from the sheet Forge left bound
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Pre e) -> org.kylebeep.legacyconnector.core.client.LegacyHudIcons.bind(e.getName()));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Post e) -> org.kylebeep.legacyconnector.core.client.LegacyHudIcons.bind(e.getName()));
        org.kylebeep.legacyconnector.core.client.HudParts.register(NeoForge.EVENT_BUS);
        org.kylebeep.legacyconnector.core.client.BareArmorRow.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Client::onLayerPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Forge1201Client::onLayerPost);
        org.kylebeep.legacyconnector.v1_20_1.client.OverlayEvents1201.register(NeoForge.EVENT_BUS);
    }

    private static void onKeyInput(InputEvent.Key event) {
        PalladiumFlightDebugCompat.logKeyEvent("LegacyConnector NeoForge.EVENT_BUS", event);
    }

    private static void onClientTickPre(ClientTickEvent.Pre e) {
        // entities of a Forge custom client factory whose add packet came without extra spawn data
        org.kylebeep.legacyconnector.v1_20_1.client.ClientSpawn1201.flush();
        NeoForge.EVENT_BUS.post(new TickEvent.ClientTickEvent(TickEvent.Phase.START));
    }

    private static void onClientTickPost(ClientTickEvent.Post e) {
        NeoForge.EVENT_BUS.post(new TickEvent.ClientTickEvent(TickEvent.Phase.END));
    }

    private static void onRenderFramePre(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) {
        org.kylebeep.legacyconnector.v1_16_5.client.AlphaTest1165.frameStart(); // the 1.16 alpha test's frame-start state
        postRenderTick(new TickEvent.RenderTickEvent(TickEvent.Phase.START, e.getPartialTick().getGameTimeDeltaPartialTick(false)));
    }

    private static void onRenderFramePost(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        postRenderTick(new TickEvent.RenderTickEvent(TickEvent.Phase.END, e.getPartialTick().getGameTimeDeltaPartialTick(false)));
    }

    /** The event with the screen that 1.14 to 1.20.1 showed in that frame; a screen a listener opens stays. */
    private static void postRenderTick(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.gui.screens.Screen shown = mc.screen;
        net.minecraft.client.gui.screens.Screen then = screenThen(shown, mc.level != null);
        mc.screen = then;
        try {
            NeoForge.EVENT_BUS.post(event);
        } finally {
            if (mc.screen == then) mc.screen = shown;
        }
    }

    /**
     * {@code Minecraft.setLevel} draws one frame before the level is set. Until 1.20.1 that frame showed a {@code ProgressScreen}, and "loading terrain" was
     * opened once there was a level; 1.21.1 shows "loading terrain" in it already. Mods that see that screen use the level.
     */
    static net.minecraft.client.gui.screens.Screen screenThen(net.minecraft.client.gui.screens.Screen shown, boolean level) {
        return !level && shown instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen ? new net.minecraft.client.gui.screens.ProgressScreen(true) : shown;
    }

    /** Forge's overlay registration event goes to the mods that listen to it, on their own mod buses. */
    private static void onRegisterLayers(RegisterGuiLayersEvent event) {
        for (String id : Forge1201Runtime.modIds()) {
            ModList.get().getModContainerById(id).ifPresent(c -> {
                if (c.getEventBus() == null) return; // a data-only mod has no event bus
                try {
                    c.getEventBus().post(new RegisterGuiOverlaysEvent(event, id));
                } catch (RuntimeException ex) {
                    LOG.warn("{} failed in its overlay registration: {}", id, ex.toString());
                }
            });
        }
        // vanilla overlays whose renderer a mod's mixin replaced wrap their NeoForge layer
        legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.mcc$wrapReplaced(event);
    }

    /** Forge's sprite loader registration event goes to the mods that listen to it, on their own mod buses. */
    private static void onRegisterSpriteSourceTypes(net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent event) {
        for (String id : Forge1201Runtime.modIds()) {
            ModList.get().getModContainerById(id).ifPresent(c -> {
                if (c.getEventBus() == null) return; // a data-only mod has no event bus
                try {
                    c.getEventBus().post(new legacyconnector.v1_20_1.net.minecraftforge.client.event.RegisterTextureAtlasSpriteLoadersEvent(id));
                } catch (RuntimeException ex) {
                    LOG.warn("{} failed in its sprite loader registration: {}", id, ex.toString());
                }
            });
        }
    }

    /** {@code ConfigScreenFactory} extension points become NeoForge's {@code IConfigScreenFactory}. */
    private static void onClientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        // sign materials of wood types a mod added before the registries were loaded (Sheets1201)
        event.enqueueWork(org.kylebeep.legacyconnector.v1_20_1.migrate.Sheets1201::flush);
        // 1.14.4 blocks and fluids that answer their render layer from getRenderLayer() (Layers1144 marks)
        event.enqueueWork(org.kylebeep.legacyconnector.v1_14_4.migrate.LayersClient1144::apply);
        for (String id : Forge1201Runtime.modIds()) {
            ModList.get().getModContainerById(id).ifPresent(c -> c.getCustomExtension(ConfigScreenHandler$ConfigScreenFactory.class).ifPresent(f ->
                    c.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> f.screenFunction().apply(Minecraft.getInstance(), parent))));
        }
    }

    private static void onLayerPre(RenderGuiLayerEvent.Pre e) {
        VanillaGuiOverlay overlay = VanillaGuiOverlay.mcc$byEvent(e.getName());
        if (overlay == null || !org.kylebeep.legacyconnector.core.client.HudShown.now()) return;
        var window = Minecraft.getInstance().getWindow();
        var old = new RenderGuiOverlayEvent.Pre(window, e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false), overlay.type());
        if (NeoForge.EVENT_BUS.post(old).isCanceled()) {
            e.setCanceled(true);
            // Forge's experience bar overlay drew the level number too, a layer of its own now
            if (overlay == VanillaGuiOverlay.EXPERIENCE_BAR) org.kylebeep.legacyconnector.core.client.HudParts.hideLevel();
        }
        // a handler that moved the bars ((ForgeGui) mc.gui).leftHeight) moves them before the layer draws
        legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.ForgeGui.mcc$flush();
        restoreBlendFunc();
    }

    private static void onLayerPost(RenderGuiLayerEvent.Post e) {
        VanillaGuiOverlay overlay = VanillaGuiOverlay.mcc$byEvent(e.getName());
        if (overlay == null || !org.kylebeep.legacyconnector.core.client.HudShown.now()) return;
        NeoForge.EVENT_BUS.post(new RenderGuiOverlayEvent.Post(Minecraft.getInstance().getWindow(), e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false), overlay.type()));
        legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.ForgeGui.mcc$flush();
        restoreBlendFunc();
    }

    /** Forge 1.20.1 drew each overlay from the default blend function, so legacy overlay handlers (often ones that cancel a layer and draw their own)
     *  leave whatever function they set. NeoForge 1.21.1 layers inherit it instead, and the next layer (the hotbar after a custom crosshair) draws
     *  with it: put the default back after the legacy handlers ran, as vanilla's own layers do. */
    private static void restoreBlendFunc() {
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
    }
}
