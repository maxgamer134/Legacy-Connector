package org.kylebeep.legacyconnector.v1_12_2.client;

import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution;
import legacyconnector.v1_12_2.net.minecraftforge.client.GuiIngameForge;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.DrawBlockHighlightEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.EntityViewRenderEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.InputUpdateEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderBlockOverlayEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderGameOverlayEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderHandEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderLivingEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderPlayerEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderSpecificHandEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderTooltipEvent;
import legacyconnector.v1_12_2.net.minecraft.client.particle.Particle;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderWorldLastEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.ScreenshotEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog;
import org.kylebeep.legacyconnector.core.client.CameraOverlays;
import org.kylebeep.legacyconnector.core.client.HudParts;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Forge's client events for 1.12.2 mods that are not about screens: the HUD (RenderGameOverlayEvent around the game's GUI layers, HUD text,
 * chat position, boss bars, GuiIngameForge's switches), world rendering (RenderWorldLastEvent, block highlight, living entities and players,
 * hands, block overlays), the view (fog density/colour/setup, camera angles, field of view), tooltips, movement input and screenshots.
 * Legacy handlers draw through the emulated GL state of the render context, relative to the camera where 1.12 drew in world space.
 */
public final class ClientEvents1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/ClientEvents");
    private static final Map<String, Integer> FAILURES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final float LEGACY_OVERLAY_Z = 400.0F;
    private static final Map<ResourceLocation, ElementType> LAYERS = Map.ofEntries(
            Map.entry(VanillaGuiLayers.CROSSHAIR, ElementType.CROSSHAIRS),
            Map.entry(VanillaGuiLayers.HOTBAR, ElementType.HOTBAR),
            Map.entry(VanillaGuiLayers.PLAYER_HEALTH, ElementType.HEALTH),
            Map.entry(VanillaGuiLayers.ARMOR_LEVEL, ElementType.ARMOR),
            Map.entry(VanillaGuiLayers.FOOD_LEVEL, ElementType.FOOD),
            Map.entry(VanillaGuiLayers.AIR_LEVEL, ElementType.AIR),
            Map.entry(VanillaGuiLayers.EXPERIENCE_BAR, ElementType.EXPERIENCE),
            Map.entry(VanillaGuiLayers.VEHICLE_HEALTH, ElementType.HEALTHMOUNT),
            Map.entry(VanillaGuiLayers.JUMP_METER, ElementType.JUMPBAR),
            Map.entry(VanillaGuiLayers.BOSS_OVERLAY, ElementType.BOSSHEALTH),
            Map.entry(VanillaGuiLayers.CHAT, ElementType.CHAT),
            Map.entry(VanillaGuiLayers.TAB_LIST, ElementType.PLAYER_LIST),
            Map.entry(VanillaGuiLayers.DEBUG_OVERLAY, ElementType.DEBUG),
            Map.entry(VanillaGuiLayers.EFFECTS, ElementType.POTION_ICONS),
            Map.entry(VanillaGuiLayers.SUBTITLE_OVERLAY, ElementType.SUBTITLES));

    private ClientEvents1122() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        org.kylebeep.legacyconnector.client.WorldLastDepth.listens(() -> wants(RenderWorldLastEvent.class));
        HudParts.register(bus);
        CameraOverlays.add(bus, new Camera());
        bus.addListener(ClientEvents1122::onHudPre);
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, net.neoforged.neoforge.client.event.RenderGuiEvent.Pre.class, ClientEvents1122::onHudLeftOut);
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ClientEvents1122::onHudPost);
        bus.addListener(ClientEvents1122::onLayerPre);
        bus.addListener(ClientEvents1122::onLayerPost);
        bus.addListener(ClientEvents1122::onDebugText);
        bus.addListener(ClientEvents1122::onChatPosition);
        Chat1122.listen();
        bus.addListener(ClientEvents1122::onBossBar);
        org.kylebeep.legacyconnector.core.client.LegacyVillagerHat.register(bus);
        org.kylebeep.legacyconnector.core.client.BossStatusBar.register(bus, new org.kylebeep.legacyconnector.core.client.BossStatusBar.Fields() {
            @Override
            public String name() {
                return legacyconnector.v1_12_2.net.minecraft.entity.boss.BossStatus.bossName;
            }

            @Override
            public float health() {
                return legacyconnector.v1_12_2.net.minecraft.entity.boss.BossStatus.healthScale;
            }

            @Override
            public int time() {
                return legacyconnector.v1_12_2.net.minecraft.entity.boss.BossStatus.statusBarTime;
            }

            @Override
            public boolean darkens() {
                return legacyconnector.v1_12_2.net.minecraft.entity.boss.BossStatus.hasColorModifier;
            }

            @Override
            public void set(String name, float health, int time) {
                legacyconnector.v1_12_2.net.minecraft.entity.boss.BossStatus.bossName = name;
                legacyconnector.v1_12_2.net.minecraft.entity.boss.BossStatus.healthScale = health;
                legacyconnector.v1_12_2.net.minecraft.entity.boss.BossStatus.statusBarTime = time;
            }
        });
        bus.addListener(ClientEvents1122::onStage);
        bus.addListener(ClientEvents1122::onHighlight);
        // after the legacy highlight event: a handler that drew its own outline has canceled it
        bus.addListener(ClientEvents1122::onSelectedBox);
        org.kylebeep.legacyconnector.v1_7_10.client.HostedOutline.register(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase.class::isInstance);
        bus.addListener(ClientEvents1122::onLivingPre);
        bus.addListener(ClientEvents1122::onNameTag);
        bus.addListener(ClientEvents1122::onLivingPost);
        bus.addListener(ClientEvents1122::onPlayerPre);
        bus.addListener(ClientEvents1122::onPlayerPost);
        bus.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> {
            frame++;
            org.kylebeep.legacyconnector.core.client.ReplacedInput.drain(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().mcc$replacedTasks());
        });
        bus.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> Minecraft1122.recordFrame());
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            specialsOpen = null;
            org.kylebeep.legacyconnector.core.client.ReplacedInput.discard(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().mcc$replacedTasks());
        });
        bus.addListener(ClientEvents1122::onHand);
        bus.addListener(ClientEvents1122::onBlockOverlay);
        bus.addListener(ClientEvents1122::onItemInFrame);
        bus.addListener(ClientEvents1122::onFog);
        bus.addListener(ClientEvents1122::onFogColor);
        bus.addListener(ClientEvents1122::onCamera);
        bus.addListener(ClientEvents1122::onFov);
        bus.addListener(ClientEvents1122::onTooltip);
        bus.addListener(ClientEvents1122::onTooltipColor);
        // Forge's post events, which NeoForge lacks: drawn over a finished tooltip (food bars, aspect icons)
        org.kylebeep.legacyconnector.v1_16_5.client.Tooltips1165.activate();
        bus.addListener((org.kylebeep.legacyconnector.v1_16_5.client.TooltipPostBackground1165 e) -> onTooltipDrawn(e, true));
        bus.addListener((org.kylebeep.legacyconnector.v1_16_5.client.TooltipPostText1165 e) -> onTooltipDrawn(e, false));
        bus.addListener(ClientEvents1122::onInput);
        bus.addListener(ClientEvents1122::onScreenshot);
        bus.addListener(ClientEvents1122::onSoundSource);
        bus.addListener(ClientEvents1122::onStreamingSource);
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) -> ReplacedKeys1122.tick());
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tickMusic());
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> postPushOut());
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal.mcc$tick());
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tickRenderer());
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> MeshReplaced1122.look());
        bus.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient.clearRenderCache();
        });
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog::keepFogColor);
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> ClientGui1122.tickManual());
        bus.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Opening e) -> ClientGui1122.leaveAssigned(e.getNewScreen()));
        bus.addListener((net.neoforged.neoforge.client.event.SelectMusicEvent e) -> {
            var ticker = replacedMusic();
            if (ticker != null) {
                if (!ticker.mcc$leavesToGame() || !Minecraft1122.inGamesDimension()) e.setMusic(null);
                return;
            }
            try {
                var music = Minecraft1122.providerMusic();
                if (music != null) e.setMusic(music);
            } catch (RuntimeException | LinkageError ex) {
                if (!providerMusicFailed) LOG.warn("The music of the dimension's provider was not read: {}", ex.toString());
                providerMusicFailed = true;
            }
        });
    }

    /**
     * The local player's per-tick legacy hooks, which the modern client does not have. 1.12's {@code EntityPlayerSP.onLivingUpdate} posts
     * {@code PlayerSPPushOutOfBlocksEvent} ({@code PushOut1122} does before the push; here for a tick without one, e.g. in spectator mode),
     * and {@code Entity.move} asks {@code World.getCollisionBoxes} for the movement box, which posts
     * {@code GetCollisionBoxesEvent} (mods add custom collision boxes and measure the player's surroundings there; The Betweenlands recomputes
     * its view-obstruction distance in that event: never asked, the distance stayed 0 and its full-screen black overlay covered the game).
     * A moving player posts the latter from its movement ({@code CollisionBoxes1122}); a player that does not move (spectators, riders) here.
     */
    private static void postPushOut() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        boolean pushOut = wants(legacyconnector.v1_12_2.net.minecraftforge.client.event.PlayerSPPushOutOfBlocksEvent.class);
        boolean boxes = wants(legacyconnector.v1_12_2.net.minecraftforge.event.world.GetCollisionBoxesEvent.class);
        if (!pushOut && !boxes) return;
        if (!(EntityBridge1122.wrap(mc.player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        var box = mc.player.getBoundingBox();
        if (pushOut) PushOut1122.ask(mc.player);
        if (boxes && (mc.player.noPhysics || mc.player.isPassenger())) {
            var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(mc.level);
            if (world != null) {
                world.getCollisionBoxes(player, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.mcc$of(
                        box.expandTowards(mc.player.getDeltaMovement())));
            }
        }
    }

    static boolean wants(Class<? extends Event> type) {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(type);
    }

    /** Posts and reports a failing handler once per kind of failure; returns whether the event was cancelled. */

    /**
     * A handler of a mod with a shifted deep-layer generator that draws what that pass computed (legacy y, the floor at 0): moved down by the
     * dimension's floor so it lines up with the blocks the pass placed. Only mods {@link RenderShift1122#shiftsWorldLast} names (none in the
     * generic layer): other mods with shifted generators draw live positions there (Embers' particles were 64 blocks under the ground).
     * Returns whether a matrix was pushed, to be undone by {@link #exitOwner}.
     */
    public static boolean enterOwner(Object container) {
        if (!RenderShift1122.worldLast || !(container instanceof org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122 c)) return false;
        var level = Minecraft.getInstance().level;
        if (level == null || level.getMinBuildHeight() >= 0 || !RenderShift1122.shiftsWorldLast(c.getModId(),
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldGenBridge1122.hasShiftedGenerator(c.getModId()))) return false;
        RenderContext.push();
        RenderContext.translate(0, level.getMinBuildHeight(), 0);
        return true;
    }

    public static void exitOwner(boolean pushed) {
        if (pushed) RenderContext.pop();
    }

    static boolean post(Event event, String what) {
        try {
            // a HUD event is posted inside its frame: handlers find the GL state GuiIngameForge posted it in
            if (event instanceof RenderGameOverlayEvent hudEvent && hudEvent.getType() != null) {
                org.kylebeep.legacyconnector.v1_7_10.client.HudGlState.apply(org.kylebeep.legacyconnector.v1_7_10.client.HudGlState.of1122(
                        hudEvent.getType().name(), event instanceof RenderGameOverlayEvent.Post,
                        () -> Minecraft.getInstance().options.getCameraType().isFirstPerson(), textRows,
                        () -> Minecraft.getInstance().player != null && !Minecraft.getInstance().player.getActiveEffects().isEmpty()));
            }
            return MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError ex) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 client event " + what + " handler", null, ex);
            if (FAILURES.merge(what + ex, 1, Integer::sum) == 1) LOG.warn("A legacy {} handler failed (reported once): {}", what, ex.toString());
            return false;
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.Minecraft legacyMc() {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
    }

    private static void setOrigin(net.minecraft.world.phys.Vec3 origin) {
        WorldFrame1122.tell(legacyMc().getRenderManager(), origin);
    }

    // ---------------------------------------------------------------- HUD

    /** 1.12's renderGameOverlay (and its events) was skipped while the HUD is hidden (F1). */
    private static boolean hudShown() {
        return org.kylebeep.legacyconnector.core.client.HudShown.now();
    }

    /** Whether a mod listens to this phase of the HUD's events: most listen to one, and each of the game's layers asks for both. */
    static boolean wantsHud(Class<? extends RenderGameOverlayEvent> phase) {
        return hudShown() && wants(phase);
    }

    private static RenderGameOverlayEvent root(float partial) {
        return new RenderGameOverlayEvent(partial, new ScaledResolution(legacyMc()));
    }

    /** GuiIngameForge.renderHelmet for an item of the layer: drawn with blending on, not while the HUD is hidden. */
    static void helmetOverlay(net.minecraft.world.item.ItemStack worn, GuiGraphics graphics, float partial) {
        if (!hudShown()) return;
        var stack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(worn);
        if (stack == null || stack.isEmpty()) return;
        RenderContext.beginGui(graphics);
        try {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableBlend();
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.blendFunc(770, 771);
            stack.getItem().renderHelmetOverlay(stack, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$player(legacyMc()),
                    new ScaledResolution(legacyMc()), partial);
        } catch (RuntimeException | LinkageError ex) {
            RenderContext.failed();
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 helmet overlay", null, ex);
            if (FAILURES.merge("helmet " + ex, 1, Integer::sum) == 1) {
                LOG.warn("The helmet overlay of {} failed (reported once): {}", stack.getItem().getClass().getName(), ex.toString());
            }
        } finally {
            RenderContext.end();
        }
    }

    /** What Forge drew in this frame. */
    private static HudParts.State hud = new HudParts.State(true, false, false, false, false, true, false);

    private static void onHudPre(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre e) {
        hud = HudParts.state();
        GuiIngameForge.left_height = 39;
        GuiIngameForge.right_height = 39;
        if (Hud1122.inUse()) return; // 1.12.2's event came from the game's HUD: only when the mod's draws that ({@link Hud1122#drawAll})
        if (hudStart(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false))) e.setCanceled(true);
    }

    /** What GuiIngameForge.renderGameOverlay began with; true when a handler leaves the HUD out. */
    static boolean hudStart(GuiGraphics graphics, float partial) {
        GuiIngameForge.left_height = 39;
        GuiIngameForge.right_height = 39;
        // set each frame before the first event: a handler of that one switches them off, and none turned off before stays off
        hud = HudParts.state();
        GuiIngameForge.renderHealthMount = hud.mount();
        GuiIngameForge.renderFood = !hud.mount();
        GuiIngameForge.renderJumpBar = hud.jump();
        if (!wantsHud(RenderGameOverlayEvent.Pre.class)) return false;
        RenderContext.beginGui(graphics);
        try {
            return withRows(ElementType.ALL, new RenderGameOverlayEvent.Pre(root(partial), ElementType.ALL));
        } finally {
            RenderContext.end();
        }
    }

    /** 1.12.2 ended the render tick whether or not a handler left the HUD out; without the HUD nothing else posts it. */
    private static void onHudLeftOut(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre e) {
        if (e.isCanceled()) endFrame(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    /** The end of the render tick; with a screen open it comes in that screen's drawing instead (ScreenEvents1122). */
    private static void endFrame(GuiGraphics graphics, float partial) {
        if (Minecraft.getInstance().screen != null) return;
        RenderContext.beginGui(graphics);
        try {
            org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.renderTickEnd(partial);
        } finally {
            RenderContext.end();
        }
    }

    private static void onHudPost(net.neoforged.neoforge.client.event.RenderGuiEvent.Post e) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (!Hud1122.wasOwn()) hudEnd(e.getGuiGraphics(), partial);
        raised(e.getGuiGraphics(), () -> endFrame(e.getGuiGraphics(), partial));
    }

    private static void raised(GuiGraphics graphics, Runnable drawing) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(0, 0, LEGACY_OVERLAY_Z);
        try {
            drawing.run();
        } finally {
            pose.popPose();
        }
    }

    /** Whether the HUD text of this frame has lines ({@link org.kylebeep.legacyconnector.v1_7_10.client.HudGlState#of1122}). */
    private static boolean textRows;

    /** What GuiIngameForge.renderGameOverlay ended with: the HUD text and its events. */
    static void hudEnd(GuiGraphics graphics, float partial) {
        raised(graphics, () -> {
            textRows = Minecraft.getInstance().getDebugOverlay().showDebugScreen();
            // 1.12 posted the HUD text every frame and drew what handlers added (on top of the debug screen's lines when it was open)
            if (wantsHud(RenderGameOverlayEvent.Text.class) && !Minecraft.getInstance().getDebugOverlay().showDebugScreen()) {
                ArrayList<String> left = new ArrayList<>();
                ArrayList<String> right = new ArrayList<>();
                RenderContext.beginGui(graphics);
                boolean cancelled;
                try {
                    cancelled = post(new RenderGameOverlayEvent.Text(root(partial), left, right), "HUD text");
                } finally {
                    RenderContext.end();
                }
                if (!cancelled) HudParts.drawText(graphics, Minecraft.getInstance().font, left, right);
                textRows = !cancelled && !(left.isEmpty() && right.isEmpty());
            }
            if (!wantsHud(RenderGameOverlayEvent.Post.class)) return;
            RenderContext.beginGui(graphics);
            try {
                // GuiIngameForge.renderHUDText ended with post(TEXT) after the text lines; HUD overlays that draw below the hotbar
                // (the spell name under a wand) listen for exactly that element
                post(new RenderGameOverlayEvent.Post(root(partial), ElementType.TEXT), "HUD");
                post(new RenderGameOverlayEvent.Post(root(partial), ElementType.ALL), "HUD");
            } finally {
                RenderContext.end();
            }
        });
    }

    /** GuiIngameForge's switches: an element turned off is not drawn. */
    private static boolean switchedOff(ElementType type) {
        return switch (type) {
            case CROSSHAIRS -> !GuiIngameForge.renderCrosshairs;
            case HOTBAR -> !GuiIngameForge.renderHotbar;
            case HEALTH -> !GuiIngameForge.renderHealth;
            case ARMOR -> !GuiIngameForge.renderArmor;
            case FOOD -> !GuiIngameForge.renderFood && !hud.mount();
            case AIR -> !GuiIngameForge.renderAir;
            case EXPERIENCE -> !GuiIngameForge.renderExperiance;
            case HEALTHMOUNT -> !GuiIngameForge.renderHealthMount && hud.mount();
            case JUMPBAR -> !GuiIngameForge.renderJumpBar && hud.jump();
            case BOSSHEALTH -> !GuiIngameForge.renderBossHealth;
            case VIGNETTE -> !GuiIngameForge.renderVignette;
            case HELMET -> !GuiIngameForge.renderHelmet;
            case PORTAL -> !GuiIngameForge.renderPortal;
            default -> false;
        };
    }

    /** Handlers that replace an element draw from the icon sheet without binding it (LegacyHudIcons); bound through 1.12.2's own texture manager. */
    private static void bindIcons(ResourceLocation layer) {
        if (!org.kylebeep.legacyconnector.core.client.LegacyHudIcons.drawnFromIcons(layer)) return;
        try {
            legacyMc().getTextureManager().bindTexture(GuiIngameForge.ICONS);
        } catch (RuntimeException | LinkageError ex) {
            // no sheet: the handler draws from what is bound
        }
    }

    private static void onLayerPre(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) {
        if (Hud1122.leavesOut(e.getName())) return;
        // the sidebar had a switch and no event
        if (VanillaGuiLayers.SCOREBOARD_SIDEBAR.equals(e.getName()) && !GuiIngameForge.renderObjective) {
            e.setCanceled(true);
            return;
        }
        ElementType type = LAYERS.get(e.getName());
        // an element a mod's HUD draws itself, with its events
        if ((type == null || !switchedOff(type)) && HudElements1122.replaces(legacyMc().ingameGUI, e.getName(), e.getGuiGraphics(), hudShown() && (type == null || hud.draws(type.name())))) {
            e.setCanceled(true);
            return;
        }
        if (type == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (switchedOff(type) || cancelled(e.getName(), e.getGuiGraphics(), partial, type)) {
            e.setCanceled(true);
            if (type == ElementType.EXPERIENCE) HudParts.hideLevel();
            return;
        }
        if (type == ElementType.CROSSHAIRS && hudShown() && HudElements1122.hidesCrosshair(legacyMc().ingameGUI)) {
            e.setCanceled(true);
            after(e.getName(), e.getGuiGraphics(), partial, type); // the element's events come with or without a crosshair
        }
    }

    /** Posts an element's first event when Forge drew the element; whether a handler cancelled it. */
    private static boolean cancelled(ResourceLocation layer, GuiGraphics graphics, float partial, ElementType type) {
        // the chat's own event stands for its first one, and says where the chat goes
        if (!wantsHud(type == ElementType.CHAT ? RenderGameOverlayEvent.Chat.class : RenderGameOverlayEvent.Pre.class) || !hud.draws(type.name())) return false;
        RenderContext.beginGui(graphics);
        try {
            bindIcons(layer);
            if (type != ElementType.CHAT) return withRows(type, new RenderGameOverlayEvent.Pre(root(partial), type));
            // 1.12.2 names the place 48 above the bottom edge, from which its chat goes 8 down; the modern event names the lower edge of the lines
            int y = graphics.guiHeight() - 48;
            var chat = new RenderGameOverlayEvent.Chat(root(partial), 0, y);
            boolean cancelled = post(chat, "chat position");
            chatX = chat.getPosX();
            chatY = chat.getPosY() - y;
            return cancelled;
        } finally {
            RenderContext.end();
        }
    }

    /** What handlers add to the rows' heights moves the game's rows too. */
    private static boolean withRows(ElementType type, RenderGameOverlayEvent event) {
        return org.kylebeep.legacyconnector.core.client.ModRows.post(type.name(), () -> GuiIngameForge.left_height, () -> GuiIngameForge.right_height, () -> post(event, "HUD"));
    }

    /** How far handlers moved the chat in this frame. */
    private static int chatX, chatY;

    private static void onLayerPost(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post e) {
        if (Hud1122.leavesOut(e.getName())) return;
        ElementType type = LAYERS.get(e.getName());
        if (type == null) return;
        countRow(type);
        after(e.getName(), e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false), type);
    }

    private static void after(ResourceLocation layer, GuiGraphics graphics, float partial, ElementType type) {
        if (!wantsHud(RenderGameOverlayEvent.Post.class) || !hud.draws(type.name())) return;
        RenderContext.beginGui(graphics);
        try {
            if (type != ElementType.EXPERIENCE) bindIcons(layer); // the level number left the font bound
            withRows(type, new RenderGameOverlayEvent.Post(root(partial), type));
        } finally {
            RenderContext.end();
        }
    }

    /** The elements that are parts of one layer now. */
    private static final class Camera implements CameraOverlays.Events {
        private static ElementType type(CameraOverlays.Part part) {
            return switch (part) {
                case VIGNETTE -> ElementType.VIGNETTE;
                case HELMET -> ElementType.HELMET;
                case PORTAL -> ElementType.PORTAL;
                case SPYGLASS, FROSTBITE -> null;
            };
        }

        @Override
        public boolean pre(CameraOverlays.Part part, GuiGraphics graphics, net.minecraft.client.DeltaTracker delta, net.minecraft.client.gui.LayeredDraw.Layer layer) {
            ElementType type = type(part);
            if (type == null || Hud1122.leavesOut(VanillaGuiLayers.CAMERA_OVERLAYS)) return false;
            return switchedOff(type) || cancelled(VanillaGuiLayers.CAMERA_OVERLAYS, graphics, delta.getGameTimeDeltaPartialTick(false), type);
        }

        @Override
        public void post(CameraOverlays.Part part, GuiGraphics graphics, net.minecraft.client.DeltaTracker delta, net.minecraft.client.gui.LayeredDraw.Layer layer) {
            ElementType type = type(part);
            if (type != null && !Hud1122.leavesOut(VanillaGuiLayers.CAMERA_OVERLAYS)) after(VanillaGuiLayers.CAMERA_OVERLAYS, graphics, delta.getGameTimeDeltaPartialTick(false), type);
        }
    }

    /** GuiIngameForge added the room of each status row to {@code left_height}/{@code right_height} before the row's Post event; the modern layers do not. */
    static void countRow(ElementType type) {
        var player = Minecraft.getInstance().player;
        var gameMode = Minecraft.getInstance().gameMode;
        if (player == null || gameMode == null || !gameMode.canHurtPlayer()) return;
        switch (type) {
            case HEALTH -> GuiIngameForge.left_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.health(player);
            case ARMOR -> GuiIngameForge.left_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.ARMOR;
            case FOOD -> GuiIngameForge.right_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.food(player);
            case HEALTHMOUNT -> GuiIngameForge.right_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.mountHealth(player);
            case AIR -> GuiIngameForge.right_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.air(player);
            default -> {
            }
        }
    }

    /** With the debug screen open the HUD text is its lines: handlers add to or change them. */
    private static void onDebugText(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.DebugText e) {
        if (!wants(RenderGameOverlayEvent.Text.class)) return;
        ArrayList<String> left = new ArrayList<>(e.getLeft());
        ArrayList<String> right = new ArrayList<>(e.getRight());
        RenderContext.beginGui(e.getGuiGraphics());
        try {
            if (post(new RenderGameOverlayEvent.Text(root(e.getPartialTick().getGameTimeDeltaPartialTick(false)), left, right), "HUD text")) {
                left.clear();
                right.clear();
            }
        } finally {
            RenderContext.end();
        }
        e.getLeft().clear();
        e.getLeft().addAll(left);
        e.getRight().clear();
        e.getRight().addAll(right);
    }

    private static void onChatPosition(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.Chat e) {
        e.setPosX(e.getPosX() + chatX);
        e.setPosY(e.getPosY() + chatY);
        chatX = chatY = 0;
    }

    private static void onBossBar(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress e) {
        if (!wants(RenderGameOverlayEvent.BossInfo.class)) return;
        var legacy = new RenderGameOverlayEvent.BossInfo(root(e.getPartialTick().getGameTimeDeltaPartialTick(false)), ElementType.BOSSINFO,
                legacyconnector.v1_12_2.net.minecraft.client.gui.BossInfoClient.mcc$of(e.getBossEvent()), e.getX(), e.getY(),
                e.getIncrement());
        RenderContext.beginGui(e.getGuiGraphics());
        try {
            if (post(legacy, "boss bar")) e.setCanceled(true);
        } finally {
            RenderContext.end();
        }
        e.setIncrement(legacy.getIncrement());
    }

    // ---------------------------------------------------------------- world rendering

    private static void onStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent e) {
        if (e.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) {
            prepareTiles(e.getPartialTick().getGameTimeDeltaPartialTick(false));
            // 1.12 cached the view here for the whole frame: a RenderLivingEvent handler on a vanilla entity turns its name tag by it
            LegacyEntityRenderer1122.updateView(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$instance(),
                    e.getPartialTick().getGameTimeDeltaPartialTick(false));
            var origin = WorldFrame1122.origin(e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
            setOrigin(origin);
            var view = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.stagePose(e.getModelViewMatrix());
            WorldFrame1122.toOrigin(view, origin, e.getCamera().getPosition());
            legacyconnector.v1_12_2.net.minecraft.client.renderer.ActiveRenderInfo.mcc$matrices(view.last().pose(), e.getProjectionMatrix());
            LegacyDimensionEffects1122.lowerSky(e);
            CoremodSitesRender1122b.skyDrawn();
            return;
        }
        WorldPasses1122.onStage(e);
        if (e.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL || !wants(RenderWorldLastEvent.class)) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        worldFrame(e, partial, (origin, finish) -> {
            RenderContext.disableLightmap(); // as 1.12 had it here (EntityRenderer.disableLightmap after the particles, lighting off after the last entities)
            RenderContext.setFog(false); // GlStateManager.disableFog after the translucent blocks
            org.kylebeep.legacyconnector.client.WorldLastDepth.draw(() -> {
                try {
                    RenderShift1122.worldLast = true;
                    post(new RenderWorldLastEvent(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$renderGlobal(legacyMc()), partial), "RenderWorldLastEvent");
                } finally {
                    RenderShift1122.worldLast = false;
                }
            }, finish);
        });
    }

    /**
     * What tile entity renderers read of the frame ({@code rendererDispatcher.world}, the viewer), set at its start as 1.12's
     * {@code RenderGlobal.renderEntities} did: an item drawn with a tile entity's renderer before any legacy tile entity was in view found no world.
     */
    private static void prepareTiles(float partial) {
        var tiles = legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance;
        if (tiles.renderEngine == null) tiles.renderEngine = legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager.mcc$instance();
        tiles.prepare(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$world(legacyMc()), tiles.renderEngine, null, legacyMc().getRenderViewEntity(), null, partial);
    }

    /** Legacy drawing of a world stage: runs {@code draw} in the frame of {@link #worldFrame} and draws what it queued. */
    static void inWorldFrame(net.neoforged.neoforge.client.event.RenderLevelStageEvent e, float partial, java.util.function.Consumer<net.minecraft.world.phys.Vec3> draw) {
        worldFrame(e, partial, (origin, finish) -> {
            try {
                draw.accept(origin);
            } finally {
                finish.run();
            }
        });
    }

    /**
     * A legacy frame at a world stage. 1.12 drew the world relative to the view entity's interpolated feet (the camera transform held the eye
     * height and the third-person distance), and handlers subtract that position themselves (Techguns' particles take lastTickPos +
     * (pos - lastTickPos) * partial): relative to the eye, everything they drew was an eye height too high. {@code draw} gets that origin and what
     * ends the frame, which it must run.
     */
    private static void worldFrame(net.neoforged.neoforge.client.event.RenderLevelStageEvent e, float partial,
            java.util.function.BiConsumer<net.minecraft.world.phys.Vec3, Runnable> draw) {
        var cam = e.getCamera().getPosition();
        var origin = WorldFrame1122.origin(e.getCamera(), partial); // the same for the whole frame, so nothing is put back afterwards
        setOrigin(origin);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // turned to the camera (only the event's model-view holds the camera rotation at this stage), from the legacy origin
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.stagePose(e.getModelViewMatrix());
        WorldFrame1122.toOrigin(pose, origin, cam);
        RenderContext.beginWorld(pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        RenderContext.setCull(true); // renderWorldPass had GL_CULL_FACE on around its passes and dispatchRenderLast (see RenderEvents1710.worldLast)
        draw.accept(origin, () -> {
            RenderContext.end();
            buffers.endBatch();
        });
    }

    private static void onHighlight(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block e) {
        Minecraft mc = Minecraft.getInstance();
        if (!wants(DrawBlockHighlightEvent.class) || mc.player == null) return;
        if (!(EntityBridge1122.wrap(mc.player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        var legacy = new DrawBlockHighlightEvent(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$renderGlobal(legacyMc()), player,
                Minecraft1122.hit(e.getTarget()), 0, e.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        // the pose is at the camera; 1.12 handlers draw relative to the player's feet (player.lastTickPosY + ..., drawSelectionBox's own offset) in a
        // frame whose camera sits an eye height above that origin, so the pose moves to the feet (the outline floated one eye height too high)
        float partial = e.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var before = WorldFrame1122.origin(e.getCamera(), partial);
        var feet = WorldFrame1122.place(mc.player, partial);
        var cam = e.getCamera().getPosition();
        var pose = e.getPoseStack();
        pose.pushPose();
        WorldFrame1122.toOrigin(pose, feet, cam);
        // The last block entity's batch is usually still pending here. A handler changes the real GL state first (Thermal Dynamics' cover and
        // servo previews switch the depth mask off) and its first draw then flushed that batch under it: strongboxes turned see-through (#311)
        if (e.getMultiBufferSource() instanceof net.minecraft.client.renderer.MultiBufferSource.BufferSource pending) pending.endLastBatch();
        // a handler that reads the render position (staticPlayerX/Y/Z, viewerPos) is in that frame too
        setOrigin(feet);
        RenderContext.beginWorld(pose, e.getMultiBufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        RenderContext.startHighlightEvent(); // 1.12 switched these off right before the outline
        try {
            if (post(legacy, "block highlight")) e.setCanceled(true);
        } finally {
            RenderContext.end();
            pose.popPose();
            setOrigin(before);
        }
    }

    /** A block whose mod overrides {@code getSelectedBoundingBox}: the outline is that box, as 1.12 drew it (the modern one is the shape). */
    private static void onSelectedBox(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var pos = e.getTarget().getBlockPos();
        var state = mc.level.getBlockState(pos);
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase host)) return;
        var box = host.mcc$core().mcc$selectedBox(state, mc.level, pos);
        if (box == null) return;
        var cam = e.getCamera().getPosition();
        net.minecraft.client.renderer.LevelRenderer.renderLineBox(e.getPoseStack(),
                e.getMultiBufferSource().getBuffer(org.kylebeep.legacyconnector.v1_7_10.client.HostedOutline.type(state)), box.move(-cam.x, -cam.y, -cam.z), 0.0F, 0.0F, 0.0F, 0.4F);
        e.setCanceled(true);
    }

    /**
     * The frame of an entity render event: the legacy origin with the camera statics on it, the entity's position {@code at} relative to
     * it and a pose there. Closing puts the statics back. {@code sunk} is how far the game drew the entity below that position.
     */
    private record EntityFrame(double[] at, double sunk, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.world.phys.Vec3 before)
            implements AutoCloseable {
        /** @param moved how far the game moved {@code pose} off the entity before the event */
        static EntityFrame open(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.world.entity.Entity entity, float partial,
                net.minecraft.world.phys.Vec3 moved) {
            var origin = WorldFrame1122.origin(partial);
            double[] at = {net.minecraft.util.Mth.lerp(partial, entity.xOld, entity.getX()) - origin.x,
                    net.minecraft.util.Mth.lerp(partial, entity.yOld, entity.getY()) - origin.y,
                    net.minecraft.util.Mth.lerp(partial, entity.zOld, entity.getZ()) - origin.z};
            var before = new net.minecraft.world.phys.Vec3(
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerX,
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerY,
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.staticPlayerZ);
            setOrigin(origin);
            double[] posed = {at[0] + moved.x, at[1] + moved.y, at[2] + moved.z};
            return new EntityFrame(at, moved.y, atCamera(pose, posed), before);
        }

        /** The pose a frame opened for this event would have. */
        static com.mojang.blaze3d.vertex.PoseStack poseAtCamera(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e, float partial, double[] at) {
            var moved = moved(e.getRenderer(), e.getEntity(), partial);
            return ClientEvents1122.atCamera(e.getPoseStack(), new double[] {at[0] + moved.x, at[1] + moved.y, at[2] + moved.z});
        }

        /**
         * The y of a RenderLivingEvent: 1.12's RenderPlayer took 2/16 off a sneaking player before RenderLivingBase posted it, after its own
         * RenderPlayerEvent, which has {@code at}.
         */
        double livingY() {
            return at[1] + sunk;
        }

        @Override
        public void close() {
            setOrigin(before);
        }
    }

    /**
     * How far the dispatcher moved the pose off the entity: a crouching player is 2/16 lower. Players only: an enderman's shake is random
     * at every call.
     */
    private static net.minecraft.world.phys.Vec3 moved(net.minecraft.client.renderer.entity.EntityRenderer<?> renderer,
            net.minecraft.world.entity.Entity entity, float partial) {
        return renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer players
                && entity instanceof net.minecraft.client.player.AbstractClientPlayer player
                ? players.getRenderOffset(player, partial) : net.minecraft.world.phys.Vec3.ZERO;
    }

    /** A pose at the legacy origin (the modern pose is moved from there to {@code at}; legacy handlers translate by x/y/z themselves). */
    private static com.mojang.blaze3d.vertex.PoseStack atCamera(com.mojang.blaze3d.vertex.PoseStack pose, double[] at) {
        var out = new com.mojang.blaze3d.vertex.PoseStack();
        out.last().pose().set(pose.last().pose());
        out.last().normal().set(pose.last().normal());
        out.translate(-at[0], -at[1], -at[2]);
        return out;
    }

    private static void onLivingPre(net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?, ?> e) {
        if (!wants(RenderLivingEvent.Pre.class)) return;
        if (!(EntityBridge1122.wrap(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living)) return;
        float partial = e.getPartialTick();
        var renderer = livingRenderer(e.getEntity(), living);
        // 1.12 posted this after RenderPlayer.setModelVisibilities had set the arm poses for the held items, and drew the model with what handlers
        // left there (Techguns raises both arms for its two-handed guns); the modern model draws the same poses
        var biped = renderer != null && renderer.getMainModel() instanceof legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped b ? b : null;
        var humanoid = e.getRenderer().getModel() instanceof net.minecraft.client.model.HumanoidModel<?> h ? h : null;
        if (biped != null && humanoid != null) {
            biped.leftArmPose = legacyPose(humanoid.leftArmPose);
            biped.rightArmPose = legacyPose(humanoid.rightArmPose);
        }
        var frame = EntityFrame.open(e.getPoseStack(), e.getEntity(), partial, moved(e.getRenderer(), e.getEntity(), partial));
        double[] at = frame.at();
        var cam = frame.pose();
        var before = org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame.of(cam);
        org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame left;
        if (renderer != null) org.kylebeep.legacyconnector.core.client.LegacyShadows.remember(renderer, renderer.mcc$shadowSize());
        RenderContext.beginWorld(cam, e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        RenderContext.setCull(true); // 1.12 posted the living and player events outside the glDisable(GL_CULL_FACE) around the model
        try (frame) {
            boolean canceled = post(new RenderLivingEvent.Pre<>(living, renderer, partial, at[0], frame.livingY(), at[2]), "living render");
            // also for a canceled render: the shadow is drawn apart from the model, as 1.12 drew it
            if (renderer != null) org.kylebeep.legacyconnector.core.client.LegacyShadows.forward(e.getRenderer(), renderer, renderer.mcc$shadowSize());
            if (canceled) {
                e.setCanceled(true);
                return;
            }
            // what the Pre handlers left, read before RenderContext.end(), which pops every matrix a handler left pushed
            left = org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame.of(cam);
        } finally {
            RenderContext.end();
        }
        // Forward any matrix transform a RenderLivingEvent.Pre handler left on the stack (e.g. GlStateManager.pushMatrix + scale/translate
        // for entity resizing) onto the modern PoseStack, until onLivingPost or the end of a draw that a later listener cancels.
        org.kylebeep.legacyconnector.core.client.CarriedPoses.carry(e.getPoseStack(), before, left);
        if (biped != null && humanoid != null) {
            if (biped.leftArmPose != legacyPose(humanoid.leftArmPose)) humanoid.leftArmPose = modernPose(biped.leftArmPose);
            if (biped.rightArmPose != legacyPose(humanoid.rightArmPose)) humanoid.rightArmPose = modernPose(biped.rightArmPose);
        }
    }

    /**
     * The legacy renderer handed to RenderLivingEvent: a player's skin renderer, a legacy entity's own renderer, or null for a modern entity
     * the legacy side has no renderer of (handlers read {@code event.getRenderer().getMainModel()}; null made Techguns' handler throw).
     */
    static legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase<legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase> livingRenderer(
            net.minecraft.world.entity.LivingEntity entity, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) {
        Object found;
        if (entity instanceof net.minecraft.world.entity.player.Player player) {
            found = playerRenderer(player);
        } else {
            var manager = legacyMc().getRenderManager();
            if (manager == null) return null;
            try {
                found = manager.getEntityRenderObject(living);
                // a vanilla mob (drawn by its modern renderer): the shim's vanilla legacy renderer, as 1.12 handed it (Techguns' bio and laser
                // deaths cancel the event and draw the mob's main model themselves; without a renderer the dying mob vanished)
                if (!(found instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase<?>)) {
                    Object vanilla = manager.getEntityClassRenderObject(living.getClass());
                    if (vanilla instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase<?>) found = vanilla;
                }
            } catch (RuntimeException | LinkageError ex) {
                return null;
            }
        }
        @SuppressWarnings("unchecked")
        var r = found instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase<?> l
                ? (legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase<legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase>) l : null;
        return r;
    }

    /** A modern arm pose as 1.12 knew it (the poses 1.12 did not have hold an item). */
    static legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.ArmPose legacyPose(net.minecraft.client.model.HumanoidModel.ArmPose pose) {
        if (pose == null) return legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.ArmPose.EMPTY;
        return switch (pose.name()) {
            case "EMPTY" -> legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.ArmPose.EMPTY;
            case "BLOCK" -> legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.ArmPose.BLOCK;
            case "BOW_AND_ARROW" -> legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.ArmPose.BOW_AND_ARROW;
            default -> legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.ArmPose.ITEM;
        };
    }

    static net.minecraft.client.model.HumanoidModel.ArmPose modernPose(legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped.ArmPose pose) {
        if (pose == null) return net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
        return switch (pose.name()) { // by name: a pose a mod added is none of these
            case "ITEM" -> net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
            case "BLOCK" -> net.minecraft.client.model.HumanoidModel.ArmPose.BLOCK;
            case "BOW_AND_ARROW" -> net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW;
            default -> net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
        };
    }

    /** The entity whose RenderLivingEvent.Specials.Pre was posted and not cancelled, until its Post (render thread only). */
    private static net.minecraft.world.entity.LivingEntity specialsOpen;

    /**
     * RenderLivingEvent.Specials.Pre, which 1.12's renderName posted after the model for every living entity, whether or not it had a tag to show: a
     * handler that cancels it hides the name tag. Post follows in {@link #onLivingPost}. The legacy renderer of a mod's own entity posts both itself.
     */
    private static void onNameTag(net.neoforged.neoforge.client.event.RenderNameTagEvent e) {
        specialsOpen = null;
        if (!(e.getEntity() instanceof net.minecraft.world.entity.LivingEntity entity)
                || !(e.getEntityRenderer() instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?>)) return;
        boolean pre = wants(RenderLivingEvent.Specials.Pre.class);
        if (!pre && !wants(RenderLivingEvent.Specials.Post.class)) return;
        boolean hidden = false;
        if (pre && EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) {
            var frame = EntityFrame.open(e.getPoseStack(), entity, e.getPartialTick(), moved(e.getEntityRenderer(), entity, e.getPartialTick()));
            double[] at = frame.at();
            RenderContext.beginWorld(frame.pose(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
            RenderContext.setCull(true);
            try (frame) {
                hidden = post(new RenderLivingEvent.Specials.Pre<>(living, livingRenderer(entity, living), at[0], frame.livingY(), at[2]), "living specials");
            } finally {
                RenderContext.end();
            }
        }
        if (hidden) e.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
        else specialsOpen = entity;
    }

    private static void onLivingPost(net.neoforged.neoforge.client.event.RenderLivingEvent.Post<?, ?> e) {
        boolean specials = specialsOpen == e.getEntity() && wants(RenderLivingEvent.Specials.Post.class);
        specialsOpen = null;
        org.kylebeep.legacyconnector.core.client.CarriedPoses.drop(e.getPoseStack());
        if (!specials && !wants(RenderLivingEvent.Post.class)) return;
        if (!(EntityBridge1122.wrap(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living)) return;
        float partial = e.getPartialTick();
        var frame = EntityFrame.open(e.getPoseStack(), e.getEntity(), partial, moved(e.getRenderer(), e.getEntity(), partial));
        double[] at = frame.at();
        RenderContext.beginWorld(frame.pose(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        RenderContext.setCull(true);
        try (frame) {
            var renderer = livingRenderer(e.getEntity(), living);
            if (specials) post(new RenderLivingEvent.Specials.Post<>(living, renderer, at[0], frame.livingY(), at[2]), "living specials");
            post(new RenderLivingEvent.Post<>(living, renderer, partial, at[0], frame.livingY(), at[2]), "living render");
        } finally {
            RenderContext.end();
        }
    }

    /** The legacy renderer of a player's skin model ("default" or "slim"). */
    static legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer playerRenderer(net.minecraft.world.entity.player.Player player) {
        var manager = legacyMc().getRenderManager();
        if (manager == null) return null;
        String type = player instanceof net.minecraft.client.player.AbstractClientPlayer p
                && p.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM ? "slim" : "default";
        try {
            return manager.getSkinMap().get(type);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Whether 1.12.2's own code draws this player: a mod put its renderer into {@code skinMap}, or another model into the renderer there. Until then the
     * modern renderer draws it, with the mods' layers and what their event handlers leave.
     */
    static boolean drawnByMod(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager manager,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer renderer) {
        return manager != null && renderer != null && (!manager.mcc$ownPlayerRenderer(renderer) || renderer.mcc$modelReplaced());
    }

    /**
     * A player whose renderer a mod replaced: its {@code doRender} runs as 1.12.2 called it, and posts the events itself.
     *
     * @return false when it failed; the modern renderer goes on then
     */
    private static boolean drawByMod(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager manager,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer renderer, boolean preDone, double[] at) {
        if (!(EntityBridge1122.wrap(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer player)) return false;
        float partial = e.getPartialTick();
        LegacyEntityRenderer1122.updateView(manager, partial);
        float yaw = net.minecraft.util.Mth.lerp(partial, e.getEntity().yRotO, e.getEntity().getYRot());
        try {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderPass(0);
            if (preDone) renderer.mcc$drawAfterPre(player, at[0], at[1], at[2], yaw, partial);
            else renderer.doRender(player, at[0], at[1], at[2], yaw, partial);
            if (e.getMultiBufferSource() instanceof net.minecraft.client.renderer.OutlineBufferSource outline) {
                // glowing: once more for the outline, from the matrix this frame began with
                var place = EntityFrame.poseAtCamera(e, partial, at);
                OutlinePass1122.draw(outline, e.getEntity().getTeamColor(), manager, renderer, shape -> {
                    RenderContext.beginWorld(place, shape, e.getPackedLight(), OverlayTexture.NO_OVERLAY);
                    RenderContext.setFog(false);
                    try {
                        renderer.doRender(player, at[0], at[1], at[2], yaw, partial);
                    } finally {
                        RenderContext.end();
                    }
                });
            }
            return true;
        } catch (RuntimeException | LinkageError ex) {
            RenderErrors1122.report("running the player renderer " + renderer.getClass().getName(), ex);
            return false;
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderPass(-1);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
        }
    }

    /** A replaced renderer has the whole player, before any legacy handler is asked. */
    private static boolean drawnWhole(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e) {
        var manager = legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$made();
        if (manager == null) return false; // no mod has seen it
        var renderer = playerRenderer(e.getEntity());
        if (renderer == null || manager.mcc$ownPlayerRenderer(renderer)) {
            // the model was replaced and no handler has to be asked first
            if (!drawnByMod(manager, renderer) || wants(RenderPlayerEvent.Pre.class) || wants(RenderPlayerEvent.Specials.Pre.class)) return false;
        }
        float partial = e.getPartialTick();
        var frame = EntityFrame.open(e.getPoseStack(), e.getEntity(), partial, moved(e.getRenderer(), e.getEntity(), partial));
        RenderContext.beginWorld(frame.pose(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        RenderContext.setCull(true);
        try (frame) {
            boolean drawn = drawByMod(e, manager, renderer, false, frame.at());
            if (drawn) {
                org.kylebeep.legacyconnector.core.client.LegacyShadows.forward(e.getRenderer(), renderer, renderer.mcc$shadowSize());
                e.setCanceled(true);
            }
            return drawn;
        } finally {
            RenderContext.end();
        }
    }

    private static void onPlayerPre(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e) {
        if (drawnWhole(e)) return;
        if (!wants(RenderPlayerEvent.Pre.class) && !wants(RenderPlayerEvent.Specials.Pre.class)) {
            // the legacy model keeps what a Post handler hid for the next player drawn (a mask that covers the head)
            if ((wants(RenderPlayerEvent.Post.class) || wants(RenderPlayerEvent.Specials.Post.class)) && playerRenderer(e.getEntity()) instanceof
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer kept && kept.getMainModel() instanceof legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped biped) {
                hideParts(biped, e.getRenderer().getModel());
            }
            return;
        }
        if (!(EntityBridge1122.wrap(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        float partial = e.getPartialTick();
        var renderer = playerRenderer(e.getEntity());
        if (renderer != null) org.kylebeep.legacyconnector.core.client.LegacyShadows.remember(renderer, renderer.mcc$shadowSize());
        var frame = EntityFrame.open(e.getPoseStack(), e.getEntity(), partial, moved(e.getRenderer(), e.getEntity(), partial));
        double[] at = frame.at();
        var before = org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame.of(frame.pose());
        org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame left;
        RenderContext.beginWorld(frame.pose(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        RenderContext.setCull(true);
        try (frame) {
            boolean canceled = post(new RenderPlayerEvent.Pre(player, renderer, partial, at[0], at[1], at[2]), "player render");
            if (renderer != null) org.kylebeep.legacyconnector.core.client.LegacyShadows.forward(e.getRenderer(), renderer, renderer.mcc$shadowSize());
            if (canceled) {
                e.setCanceled(true);
                return;
            }
            // 1.12.2 drew the model the renderer had after this event: a handler that puts its own there sees it drawn
            if (drawnByMod(legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$made(), renderer)
                    && drawByMod(e, legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$made(), renderer, true, at)) {
                e.setCanceled(true);
                return;
            }
            if (renderer != null && renderer.getMainModel() instanceof legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped biped) {
                hideParts(biped, e.getRenderer().getModel());
            }
            left = org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame.of(frame.pose()); // what the handlers left, before the frame ends and pops it
            RenderContext.setCull(false); // the specials were drawn with the model, culling off
            if (wants(RenderPlayerEvent.Specials.Pre.class)) post(new RenderPlayerEvent.Specials.Pre(player, renderer, partial), "player specials");
        } finally {
            RenderContext.end();
        }
        // a player scaled or turned between the two events: for the game's model too, until onPlayerPost
        org.kylebeep.legacyconnector.core.client.CarriedPoses.carry(e.getPoseStack(), before, left);
    }

    /**
     * Parts a {@code RenderPlayerEvent.Pre} handler hid with {@code isHidden} or by an offset out of sight. ({@code showModel} does not count: 1.12.2's
     * RenderPlayer set it for every part after the event.)
     */
    private static void hideParts(legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped legacy, net.minecraft.client.model.PlayerModel<?> model) {
        if (gone(legacy.bipedHead)) model.head.visible = false;
        if (gone(legacy.bipedHeadwear)) model.hat.visible = false;
        if (gone(legacy.bipedBody)) model.body.visible = model.jacket.visible = false;
        if (gone(legacy.bipedRightArm)) model.rightArm.visible = model.rightSleeve.visible = false;
        if (gone(legacy.bipedLeftArm)) model.leftArm.visible = model.leftSleeve.visible = false;
        if (gone(legacy.bipedRightLeg)) model.rightLeg.visible = model.rightPants.visible = false;
        if (gone(legacy.bipedLeftLeg)) model.leftLeg.visible = model.leftPants.visible = false;
    }

    private static boolean gone(legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer part) {
        return part != null && (part.isHidden || org.kylebeep.legacyconnector.client.LegacyArmorPose.outOfSight(part.offsetX, part.offsetY, part.offsetZ));
    }

    private static void onPlayerPost(net.neoforged.neoforge.client.event.RenderPlayerEvent.Post e) {
        org.kylebeep.legacyconnector.core.client.CarriedPoses.drop(e.getPoseStack());
        if (!wants(RenderPlayerEvent.Post.class) && !wants(RenderPlayerEvent.Specials.Post.class)) return;
        if (!(EntityBridge1122.wrap(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        float partial = e.getPartialTick();
        var renderer = playerRenderer(e.getEntity());
        var frame = EntityFrame.open(e.getPoseStack(), e.getEntity(), partial, moved(e.getRenderer(), e.getEntity(), partial));
        double[] at = frame.at();
        RenderContext.beginWorld(frame.pose(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        try (frame) {
            if (wants(RenderPlayerEvent.Specials.Post.class)) post(new RenderPlayerEvent.Specials.Post(player, renderer, partial), "player specials");
            RenderContext.setCull(true);
            post(new RenderPlayerEvent.Post(player, renderer, partial, at[0], at[1], at[2]), "player render");
        } finally {
            RenderContext.end();
        }
    }

    private static long frame;
    private static long handFrame = -1;
    private static boolean handCanceled;

    /** RenderHandEvent once per frame (its answer holds for both hands), then RenderSpecificHandEvent for each hand. */
    private static void onHand(net.neoforged.neoforge.client.event.RenderHandEvent e) {
        if (handFrame != frame) {
            handFrame = frame;
            handCanceled = false;
            if (wants(RenderHandEvent.class)) {
                RenderContext.beginWorld(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
                RenderContext.startHandEvent();
                try {
                    handCanceled = post(new RenderHandEvent(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$renderGlobal(legacyMc()),
                            e.getPartialTick(), 2), "hand");
                } finally {
                    RenderContext.end();
                }
            }
        }
        if (handCanceled) {
            e.setCanceled(true);
            return;
        }
        if (!wants(RenderSpecificHandEvent.class)) return;
        RenderContext.beginWorld(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        // 1.12's hand pass ran with GL_CULL_FACE on (EntityRenderer.renderWorldPass enabled it before renderHand). A mod's zero-thickness model boxes
        // (ModelBook's covers: Botania's Lexica in hand) have a front and a back face in one plane, the cover texture and the page texture: drawn from
        // both sides they fought for the pixels, the flicker of #470.
        RenderContext.setCull(true);
        try {
            if (post(new RenderSpecificHandEvent(legacyconnector.v1_12_2.net.minecraft.util.EnumHand.mcc$of(e.getHand()), e.getPartialTick(),
                    e.getInterpolatedPitch(), e.getSwingProgress(), e.getEquipProgress(), Stacks1122.view(e.getItemStack())), "specific hand")) {
                e.setCanceled(true);
            }
        } finally {
            RenderContext.end();
        }
    }

    /**
     * The old ItemRenderer.renderOverlays posted RenderBlockOverlayEvent with GL lighting, the lightmap, fog and the alpha test off and face culling
     * on: a handler that draws its own screen quad was not shaded by the direction the player looked in, and its faint parts showed.
     */
    static void beginBlockOverlay(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers) {
        RenderContext.beginWorld(pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        RenderContext.startHighlightEvent(); // the same state as there, but for the fog
        RenderContext.setFog(false);
    }

    private static void onBlockOverlay(net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent e) {
        if (!wants(RenderBlockOverlayEvent.class)) return;
        if (!(EntityBridge1122.wrap(e.getPlayer()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        RenderBlockOverlayEvent.OverlayType type = switch (e.getOverlayType()) {
            case FIRE -> RenderBlockOverlayEvent.OverlayType.FIRE;
            case WATER -> RenderBlockOverlayEvent.OverlayType.WATER;
            default -> RenderBlockOverlayEvent.OverlayType.BLOCK;
        };
        var pos = e.getBlockPos();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        beginBlockOverlay(e.getPoseStack(), buffers);
        try {
            if (post(new RenderBlockOverlayEvent(player, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false), type,
                    StatesBridge1122.toLegacy(e.getBlockState()), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ())),
                    "block overlay")) {
                e.setCanceled(true);
            }
        } finally {
            RenderContext.end();
            buffers.endBatch();
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderItemFrame itemFrameRenderer;

    private static void onItemInFrame(net.neoforged.neoforge.client.event.RenderItemInFrameEvent e) {
        boolean map = MapDrawing1122.turnFrame(e);
        postItemInFrame(e);
        if (map && !e.isCanceled()) MapDrawing1122.inFrame(e);
    }

    private static void postItemInFrame(net.neoforged.neoforge.client.event.RenderItemInFrameEvent e) {
        if (!wants(legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderItemInFrameEvent.class)) return;
        if (!(EntityBridge1122.wrap(e.getItemFrameEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame frame)) return;
        if (itemFrameRenderer == null) itemFrameRenderer = new legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderItemFrame(legacyMc().getRenderManager(),
                legacyMc().getRenderItem());
        org.kylebeep.legacyconnector.client.ItemFrames.drawFrame(e.getMultiBufferSource());
        beginItemFrame(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
        try {
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderItemInFrameEvent(frame, itemFrameRenderer), "item frame")) e.setCanceled(true);
        } finally {
            RenderContext.end();
        }
    }

    /** The context of {@code RenderItemInFrameEvent}: 1.12's RenderItemFrame had bound the block atlas and switched lighting off before it. */
    static void beginItemFrame(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        RenderContext.setLighting(false);
        RenderContext.bindTexture(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
    }

    // ---------------------------------------------------------------- view

    private static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState stateAt(net.minecraft.client.Camera camera) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        try {
            var modern = level.getBlockState(camera.getBlockPosition());
            var fluid = modern.getFluidState();
            // above the surface 1.12.2 took the block over it (getBlockStateAtEntityViewpoint)
            if (!fluid.isEmpty() && camera.getPosition().y >= camera.getBlockPosition().getY() + fluid.getHeight(level, camera.getBlockPosition())) {
                modern = level.getBlockState(camera.getBlockPosition().above());
            }
            var legacy = StatesBridge1122.toLegacy(modern);
            if (legacy != null) return legacy;
            // the block at the camera is a vanilla one the legacy states do not cover: handlers read getState().getBlock() (EnderCore's fluid fog)
            if (modern.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) return legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER.getDefaultState();
            if (modern.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) return legacyconnector.v1_12_2.net.minecraft.init.Blocks.LAVA.getDefaultState();
            return legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The fog colour the block at the camera answers ({@code Block.getFogColor}, which fluid blocks answer with their fluid's), or null. */
    static float[] fluidFogColor(net.minecraft.client.Camera camera, float partialTick, float red, float green, float blue) {
        try {
            var entity = EntityBridge1122.wrap(camera.getEntity());
            var state = stateAt(camera);
            if (entity == null || state == null) return null;
            var at = camera.getBlockPosition();
            var color = state.getBlock().getFogColor(entity.getEntityWorld(), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ()),
                    state, entity, new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(red, green, blue), partialTick);
            if (color == null) return null;
            float[] own = {(float) color.x, (float) color.y, (float) color.z};
            if (own[0] == red && own[1] == green && own[2] == blue) return own; // the game's own, which has been through all that
            return org.kylebeep.legacyconnector.client.OldFogColor.of(own, camera, partialTick, 32, legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(entity.getEntityWorld()).getVoidFogYFactor(), false);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer entityRenderer() {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$entityRenderer(legacyMc());
    }

    /** Inside a liquid, a mod's own included, 1.12.2 set the liquid's fog and posted no RenderFogEvent. */
    static boolean inLiquid(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        if (state == null) return false;
        var material = state.getMaterial();
        return material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER
                || material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.LAVA;
    }

    /**
     * 1.12's setupFog: FogDensity first (cancelled, the density makes exponential fog), then
     * RenderFogEvent, whose handlers set the fog with GL fog calls (captured by {@link LegacyFog}).
     */
    private static void onFog(net.neoforged.neoforge.client.event.ViewportEvent.RenderFog e) {
        boolean density = wants(EntityViewRenderEvent.FogDensity.class);
        boolean render = wants(EntityViewRenderEvent.RenderFogEvent.class);
        var placed = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWeather1122.FOG_SET;
        boolean set = placed.listed() && placed.active();
        if (!density && !render && !set) return;
        var entity = EntityBridge1122.wrap(e.getCamera().getEntity());
        if (entity == null) return;
        var state = stateAt(e.getCamera());
        LegacyFog.begin();
        try {
            if (density) {
                var event = new EntityViewRenderEvent.FogDensity(entityRenderer(), entity, state, e.getPartialTick(), 0.1F);
                if (post(event, "fog density")) {
                    LegacyFog.setExpDensity(e, event.getDensity());
                    e.setCanceled(true);
                    if (!set) return;
                    render = false; // 1.12.2 posts RenderFogEvent only where no density was given
                }
            }
            if (render && (!LegacyFog.ofDistance(e.getType(), e.getCamera().getEntity()) || inLiquid(state))) render = false;
            if (!render && !set) return;
            int mode = e.getMode() == net.minecraft.client.renderer.FogRenderer.FogMode.FOG_SKY ? -1 : 0;
            if (render) post(new EntityViewRenderEvent.RenderFogEvent(entityRenderer(), entity, state, e.getPartialTick(), mode,
                    Minecraft.getInstance().gameRenderer.getRenderDistance()), "fog");
            if (set) placed.fire(mode, (float) e.getPartialTick()); // setupFog's end
            boolean changed = false;
            if (!Float.isNaN(LegacyFog.start)) {
                e.setNearPlaneDistance(LegacyFog.start);
                changed = true;
            }
            if (!Float.isNaN(LegacyFog.end)) {
                e.setFarPlaneDistance(LegacyFog.end);
                changed = true;
            } else if (!Float.isNaN(LegacyFog.density) && (LegacyFog.mode == LegacyFog.GL_EXP || LegacyFog.mode == LegacyFog.GL_EXP2)) {
                LegacyFog.setExp(e, LegacyFog.density);
                changed = true;
            }
            if (changed) e.setCanceled(true);
        } finally {
            LegacyFog.end();
        }
    }

    private static void onFogColor(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor e) {
        if (CoremodSites1122.FOG_COLOR.listed()) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level != null) {
                var own = new net.minecraft.world.phys.Vec3(e.getRed(), e.getGreen(), e.getBlue());
                var changed = CoremodSites1122.viewColor(CoremodSites1122.FOG_COLOR, level, own);
                if (changed != own) {
                    e.setRed((float) changed.x);
                    e.setGreen((float) changed.y);
                    e.setBlue((float) changed.z);
                }
            }
        }
        if (!wants(EntityViewRenderEvent.FogColors.class)) return;
        var entity = EntityBridge1122.wrap(e.getCamera().getEntity());
        if (entity == null) return;
        var legacy = new EntityViewRenderEvent.FogColors(entityRenderer(), entity, stateAt(e.getCamera()), e.getPartialTick(), e.getRed(), e.getGreen(), e.getBlue());
        post(legacy, "fog colour");
        e.setRed(legacy.getRed());
        e.setGreen(legacy.getGreen());
        e.setBlue(legacy.getBlue());
    }

    /** Forge 1.12.2 gave the angle the world is turned by, half a turn from the viewer's own. */
    static float oldYaw(float yaw) {
        return yaw + 180.0F;
    }

    /** {@code EntityRenderer.updateRenderer}, which ran each tick a world was there and the game not paused. */
    private static void tickRenderer() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!Client1122.present() || mc.level == null || mc.isPaused() || mc.getCameraEntity() == null) return;
        var eyes = net.minecraft.core.BlockPos.containing(mc.getCameraEntity().getEyePosition());
        var renderer = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.mcc$instance();
        renderer.mcc$tick(mc.level.getLightLevelDependentMagicValue(eyes), mc.options.renderDistance().get(), mc.gameRenderer);
        renderer.mcc$smooth(mc.options.smoothCamera, mc.options.sensitivity().get().floatValue());
    }

    private static void onCamera(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles e) {
        if (!wants(EntityViewRenderEvent.CameraSetup.class)) return;
        var entity = EntityBridge1122.wrap(e.getCamera().getEntity());
        if (entity == null) return;
        var legacy = new EntityViewRenderEvent.CameraSetup(entityRenderer(), entity, stateAt(e.getCamera()), e.getPartialTick(), oldYaw(e.getYaw()), e.getPitch(),
                e.getRoll());
        post(legacy, "camera setup");
        // an angle that is no number would turn the whole picture black and never let the frustum search end (client/CameraWatch)
        if (Float.isFinite(legacy.getYaw()) && legacy.getYaw() != oldYaw(e.getYaw())) e.setYaw(legacy.getYaw() - 180.0F);
        if (Float.isFinite(legacy.getPitch())) e.setPitch(legacy.getPitch());
        if (Float.isFinite(legacy.getRoll())) e.setRoll(legacy.getRoll());
    }

    private static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov e) {
        if (!wants(EntityViewRenderEvent.FOVModifier.class)) return;
        var entity = EntityBridge1122.wrap(e.getCamera().getEntity());
        if (entity == null) return;
        var legacy = new EntityViewRenderEvent.FOVModifier(entityRenderer(), entity, stateAt(e.getCamera()), e.getPartialTick(), (float) e.getFOV());
        post(legacy, "field of view");
        if (Float.isFinite(legacy.getFOV())) e.setFOV(legacy.getFOV());
    }

    // ---------------------------------------------------------------- tooltips, input, screenshots

    /** The tooltip's lines as 1.12 formatted strings. */
    private static List<String> tooltipLines(net.minecraft.world.item.ItemStack stack) {
        List<String> out = new ArrayList<>();
        try {
            out.addAll(ClientGui1122.tooltipLines(stack));
        } catch (RuntimeException | LinkageError e) {
            // a tooltip that fails to build has no lines here
        }
        return out;
    }

    /** The lines a mod gave with its own box ({@code GuiUtils.drawHoveringText}), while that box is drawn; else null. */
    private static List<String> given;

    /** Draws a mod's own box: the events get the item and the lines the mod named. */
    public static void drawing(GuiGraphics gui, net.minecraft.world.item.ItemStack stack, legacyconnector.v1_12_2.net.minecraft.item.ItemStack held, int width,
            List<String> lines, Runnable box) {
        var outerLines = given;
        var outerHeld = givenStack;
        int outerWidth = givenWidth;
        var outerStack = gui.tooltipStack;
        givenStack = held;
        givenWidth = width;
        given = lines;
        gui.tooltipStack = stack;
        try {
            box.run();
        } finally {
            given = outerLines;
            givenStack = outerHeld;
            givenWidth = outerWidth;
            gui.tooltipStack = outerStack;
        }
    }

    /** The stack and the width a mod's own call to draw a box named; the events hand on that very stack. */
    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack givenStack;
    private static int givenWidth = -1;

    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack boxStack(net.minecraft.world.item.ItemStack stack) {
        return givenStack != null ? givenStack : Stacks1122.view(stack);
    }

    /** A box of a mod's while nothing is being drawn: it shows nowhere, its first event is posted as always. */
    public static void announce(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, List<String> lines, int x, int y, int screenWidth, int screenHeight, int width,
            legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer font) {
        if (wants(RenderTooltipEvent.Pre.class)) post(new RenderTooltipEvent.Pre(stack, lines, x, y, screenWidth, screenHeight, width, font), "tooltip");
    }

    /** The lines of the box being drawn: a box about no item (a button's, a mod's own) was announced too, with an empty stack. */
    static List<String> boxLines(net.minecraft.world.item.ItemStack stack, List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> parts) {
        if (given != null) return given;
        if (!stack.isEmpty()) return tooltipLines(stack);
        List<String> lines = new ArrayList<>();
        for (var part : parts) {
            if (part instanceof net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip line) {
                lines.add(org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText.formatted(line.text));
            }
        }
        return lines;
    }

    private static void onTooltip(net.neoforged.neoforge.client.event.RenderTooltipEvent.Pre e) {
        if (!wants(RenderTooltipEvent.Pre.class)) return;
        var font = e.getFont() instanceof LegacyFont1122 own ? own.legacy() : legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.mcc$INSTANCE;
        var legacy = new RenderTooltipEvent.Pre(boxStack(e.getItemStack()), boxLines(e.getItemStack(), e.getComponents()), e.getX(), e.getY(), e.getScreenWidth(),
                e.getScreenHeight(), givenWidth, font);
        RenderContext.beginGui(e.getGraphics());
        try {
            if (post(legacy, "tooltip")) {
                e.setCanceled(true);
                return;
            }
        } finally {
            RenderContext.end();
        }
        e.setX(legacy.getX());
        e.setY(legacy.getY());
        if (legacy.getFontRenderer() != null && legacy.getFontRenderer() != font) {
            var chosen = LegacyFont1122.of(legacy.getFontRenderer());
            e.setFont(chosen != null ? chosen : net.minecraft.client.Minecraft.getInstance().font);
        }
    }

    private static void onTooltipColor(net.neoforged.neoforge.client.event.RenderTooltipEvent.Color e) {
        if (!wants(RenderTooltipEvent.Color.class)) return;
        var legacy = new RenderTooltipEvent.Color(boxStack(e.getItemStack()), boxLines(e.getItemStack(), e.getComponents()), e.getX(), e.getY(),
                legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.mcc$INSTANCE, e.getBackgroundStart(), e.getBorderStart(), e.getBorderEnd());
        post(legacy, "tooltip colour");
        if (legacy.getBackground() != legacy.getOriginalBackground()) e.setBackground(legacy.getBackground());
        e.setBorderStart(legacy.getBorderStart());
        e.setBorderEnd(legacy.getBorderEnd());
    }

    /** How many {@code PostText} events went to a listener: read by the client scenario {@code appleskin1122-tooltip}. */
    public static volatile int tooltipTexts;

    /** {@code RenderTooltipEvent.PostBackground} / {@code PostText}: x, y, width and height are those of the tooltip's text, as Forge 1.12.2 gave them. */
    private static void onTooltipDrawn(org.kylebeep.legacyconnector.v1_16_5.client.TooltipPost1165 e, boolean background) {
        var type = background ? RenderTooltipEvent.PostBackground.class : RenderTooltipEvent.PostText.class;
        if (e.getGraphics() == null || !wants(type)) return;
        var font = e.getFont() instanceof LegacyFont1122 own ? own.legacy() : legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.mcc$INSTANCE;
        var stack = boxStack(e.getItemStack());
        var lines = boxLines(e.getItemStack(), e.getComponents());
        RenderContext.beginGui(e.getGraphics());
        try {
            post(background ? new RenderTooltipEvent.PostBackground(stack, lines, e.getX(), e.getY(), font, e.getWidth(), e.getHeight())
                    : new RenderTooltipEvent.PostText(stack, lines, e.getX(), e.getY(), font, e.getWidth(), e.getHeight()), "tooltip drawing");
            if (!background) tooltipTexts++;
        } finally {
            RenderContext.end();
        }
    }

    private static void onInput(net.neoforged.neoforge.client.event.MovementInputUpdateEvent e) {
        if (!(EntityBridge1122.wrap(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
        var own = player instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP self ? self.mcc$steered() : null;
        if (own != null) {
            try {
                own.updatePlayerMoveState();
            } catch (RuntimeException | LinkageError ex) {
                RenderErrors1122.report("a legacy movement input", ex);
                own = null;
            }
        }
        if (wants(InputUpdateEvent.class)) {
            var games = player instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP self ? self.mcc$gamesInput(e.getInput())
                    : legacyconnector.v1_12_2.net.minecraft.util.MovementInput.mcc$of(e.getInput());
            post(new InputUpdateEvent(player, own != null ? own : games), "input update");
        }
        if (own != null) {
            boolean slow = e.getEntity() instanceof net.minecraft.client.player.LocalPlayer local && local.isMovingSlowly();
            own.mcc$steer(e.getInput(), slow, (float) e.getEntity().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SNEAKING_SPEED));
        }
    }

    private static void onScreenshot(net.neoforged.neoforge.client.event.ScreenshotEvent e) {
        if (!wants(ScreenshotEvent.class)) return;
        var image = e.getImage();
        java.awt.image.BufferedImage copy = new java.awt.image.BufferedImage(image.getWidth(), image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int abgr = image.getPixelRGBA(x, y);
                copy.setRGB(x, y, (abgr & 0xFF00FF00) | (abgr & 0xFF) << 16 | (abgr >> 16) & 0xFF);
            }
        }
        var legacy = new ScreenshotEvent(copy, e.getScreenshotFile());
        boolean cancelled = post(legacy, "screenshot");
        e.setScreenshotFile(legacy.getScreenshotFile());
        // the handlers had the picture itself: what they drew on it is saved
        if (!cancelled) {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int argb = copy.getRGB(x, y), abgr = (argb & 0xFF00FF00) | (argb & 0xFF) << 16 | (argb >> 16) & 0xFF;
                    if (abgr != image.getPixelRGBA(x, y)) image.setPixelRGBA(x, y, abgr);
                }
            }
        }
        if (legacy.getResultMessage() != null) e.setResultMessage(legacy.getResultMessage().mcc$modern());
        if (cancelled) e.setCanceled(true);
    }

    // ---------------------------------------------------------------- sound engine

    private static void onSoundSource(net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent e) {
        SoundSources1122.started(e.getSound(), e.getChannel(), false);
        if (!wants(legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.PlaySoundSourceEvent.class)) return;
        post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.PlaySoundSourceEvent(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager.mcc$INSTANCE,
                LegacySounds1122.legacy(e.getSound()), Integer.toHexString(System.identityHashCode(e.getChannel()))), "sound source");
    }

    private static void onStreamingSource(net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent e) {
        SoundSources1122.started(e.getSound(), e.getChannel(), true);
        if (!wants(legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.PlayStreamingSourceEvent.class)) return;
        post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.PlayStreamingSourceEvent(
                legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager.mcc$INSTANCE, LegacySounds1122.legacy(e.getSound()),
                Integer.toHexString(System.identityHashCode(e.getChannel()))), "streaming sound source");
    }

    /** On the mod bus (SoundEngineLoadEvent is a mod-bus event; the game bus refuses it). */
    static void onSoundEngineLoad(net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent e) {
        legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager.mcc$INSTANCE.mcc$setUp();
        if (!wants(legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.SoundLoadEvent.class)) return;
        post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.SoundLoadEvent(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager.mcc$INSTANCE),
                "sound load");
    }

    // ---------------------------------------------------------------- music

    private static boolean musicFailed;

    private static boolean providerMusicFailed;

    private static legacyconnector.v1_12_2.net.minecraft.client.audio.MusicTicker replacedMusic() {
        return musicFailed || !Client1122.present() ? null : legacyMc().mcc$replacedMusicTicker();
    }

    /** A mod's own music ticker (installed by reflection) is updated every tick and owns the music meanwhile. */
    private static void tickMusic() {
        var ticker = replacedMusic();
        if (ticker == null) return;
        try {
            ticker.update();
        } catch (RuntimeException | LinkageError e) {
            musicFailed = true;
            LOG.warn("The legacy music ticker {} failed; vanilla music plays again: {}", ticker.getClass().getName(), e.toString());
        }
    }
}
