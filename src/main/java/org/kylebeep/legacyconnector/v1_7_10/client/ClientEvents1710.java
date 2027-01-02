package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.ClientChatReceivedEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.EntityViewRenderEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderBlockOverlayEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderHandEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderItemInFrameEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.bus.api.IEventBus;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge client events of 1.7.10 fired from their NeoForge counterparts: fog ({@code FogDensity}, {@code RenderFogEvent}),
 * the block overlay on the screen, the first-person hand, the item in an item frame, received chat, and the armor of a
 * player ({@code RenderPlayerEvent.SetArmorModel}, from the legacy armor layer). Handlers that draw get a render context
 * over the event's pose stack.
 */
public final class ClientEvents1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ClientEvents");
    private static int failures;

    private ClientEvents1710() {}

    private static boolean wants(Class<? extends legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event> type) {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(type);
    }

    private static void failed(String what, Throwable e) {
        if (failures++ < 5) LOG.warn("A legacy {} handler failed: {}", what, e.toString());
    }

    public static void register(IEventBus bus) {
        org.kylebeep.legacyconnector.core.client.BossStatusBar.register(bus, new org.kylebeep.legacyconnector.core.client.BossStatusBar.Fields() {
            @Override
            public String name() {
                return legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.bossName;
            }

            @Override
            public float health() {
                return legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.healthScale;
            }

            @Override
            public int time() {
                return legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.statusBarTime;
            }

            @Override
            public boolean darkens() {
                return legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.hasColorModifier;
            }

            @Override
            public void set(String name, float health, int time) {
                legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.bossName = name;
                legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.healthScale = health;
                legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus.statusBarTime = time;
            }
        });
        SectionEvents1710.register(bus);
        bus.addListener(ClientEvents1710::onFog);
        bus.addListener(VoidFog1710::tick);
        org.kylebeep.legacyconnector.client.OldFogColor.register(bus);
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, net.neoforged.neoforge.client.event.ViewportEvent.RenderFog.class, LegacyFog::settled);
        org.kylebeep.legacyconnector.client.OldMobView.register(bus);
        org.kylebeep.legacyconnector.core.client.RidersSneak.register(bus);
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, LegacyFog::keepFogColor);
        bus.addListener((net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) -> org.kylebeep.legacyconnector.compat.nei.NeiBridge.nameTooltip(e.getItemStack(), e.getToolTip()));
        bus.addListener((net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) -> org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.hideNoCooldownLine(e));
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGH, (net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) -> org.kylebeep.legacyconnector.v1_7_10.adapter.ItemCallbacks.durabilityLine(e.getItemStack(), e.getToolTip(), e.getFlags().isAdvanced()));
        bus.addListener(ClientEvents1710::onFov);
        bus.addListener(ClientEvents1710::onCameraAngles);
        bus.addListener(ClientEvents1710::onBlockOverlay);
        bus.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> frame++);
        org.kylebeep.legacyconnector.core.client.MouseMotion.register(bus);
        bus.addListener(ClientEvents1710::onHand);
        bus.addListener(ClientEvents1710::onArm);
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGH, (net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) -> {
            if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10")) return;
            org.kylebeep.legacyconnector.core.client.ReplacedInput.drain(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().mcc$replacedTasks());
            if (net.minecraft.client.Minecraft.getInstance().player != null) tickEquipped();
            org.kylebeep.legacyconnector.compat.nei.NeiBridge.followHandlers();
        });
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> tickRenderer());
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
            if (!net.minecraft.client.Minecraft.getInstance().isPaused()) legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.tick();
        });
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> CameraCheck.tick());
        // updateRenderer ran after the tick's start handlers and before its end handlers
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) -> keepDistance());
        bus.addListener(ClientEvents1710::onItemInFrame);
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
            org.kylebeep.legacyconnector.core.client.ReplacedInput.discard(mc.mcc$replacedTasks());
            if (mc.entityRenderer != null && mc.entityRenderer.itemRenderer != null) mc.entityRenderer.itemRenderer.mcc$clearEquipped();
        });
        bus.addListener(ClientEvents1710::onChat);
        bus.addListener(org.kylebeep.legacyconnector.v1_7_10.compat.am2.Am2Camera::onMovementInput);
    }

    // ---------------------------------------------------------------- fog and camera

    private static void keepDistance() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10") || mc.level == null || mc.isPaused()) return;
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        if (renderer != null) renderer.thirdPersonDistanceTemp = renderer.thirdPersonDistance;
    }

    /** {@code EntityRenderer.updateRenderer}, which ran each tick a world was there and the game not paused. */
    private static void tickRenderer() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10") || mc.level == null || mc.isPaused() || mc.getCameraEntity() == null) return;
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        if (renderer == null) return;
        renderer.mcc$tick(mc.gameRenderer);
    }

    /**
     * Applies 1.7.10 {@code EntityPlayerSP.getFOVMultiplier()} on a custom camera entity and
     * {@code EntityRenderer.cameraZoom} (set via reflection by scopes/vehicles) to the modern FOV.
     */
    private static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov e) {
        double fov = e.getFOV();
        var modernMc = Minecraft.getInstance();
        var cam = modernMc.getCameraEntity();
        if (cam != null && cam != modernMc.player
                && EntityBridge.wrap(cam) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP sp) {
            fov = applyCameraEntityFov(fov, sp.getFOVMultiplier());
        }
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        var er = mc == null ? null : mc.entityRenderer;
        if (er != null) {
            fov = zoomedFov(fov, er.cameraZoom);
        }
        if (fov != e.getFOV()) e.setFOV(fov);
    }

    /** Scales {@code fovDegrees} by a custom camera entity's 1.7.10 {@code getFOVMultiplier()}. */
    static double applyCameraEntityFov(double fovDegrees, float multiplier) {
        if (!Float.isFinite(multiplier) || multiplier <= 0.01F || multiplier >= 10.0F || multiplier == 1.0F
                || !Double.isFinite(fovDegrees)) {
            return fovDegrees;
        }
        double scaled = fovDegrees * multiplier;
        return Double.isFinite(scaled) ? Math.clamp(scaled, 0.5D, 179.0D) : fovDegrees;
    }

    /** 1.7.10 scaled the projection matrix by {@code cameraZoom}: {@code tan(fov'/2) = tan(fov/2) / cameraZoom}. */
    static double zoomedFov(double fovDegrees, double cameraZoom) {
        if (cameraZoom == 1.0D || cameraZoom <= 0.01D || !Double.isFinite(cameraZoom) || !Double.isFinite(fovDegrees)) return fovDegrees;
        double zoomed = Math.toDegrees(2.0D * Math.atan(Math.tan(Math.toRadians(fovDegrees * 0.5D)) / cameraZoom));
        return Double.isFinite(zoomed) && zoomed > 0.5D && zoomed < 179.0D ? zoomed : fovDegrees;
    }

    /** Applies 1.7.10 {@code EntityRenderer.camRoll} / {@code prevCamRoll} to the modern camera roll. */
    private static void onCameraAngles(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles e) {
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        var er = mc == null ? null : mc.entityRenderer;
        if (er == null) return;
        float roll = er.prevCamRoll + (er.camRoll - er.prevCamRoll) * (float) e.getPartialTick();
        // the first turn of orientCamera, before the half turn of the view from the front, which 1.21.1 answers with the opposite roll
        if (roll != 0.0F && Float.isFinite(roll)) e.setRoll(e.getRoll() + (CoremodClientSites.seenFromTheFront() ? -roll : roll));
    }

    /**
     * 1.7.10's setupFog: FogDensity first (cancelled, the handler's density makes exponential fog), then, for the plain fog outside fluids and blindness, RenderFogEvent, whose handlers set the fog
     * with glFogf (captured by {@link LegacyFog}).
     */
    private static void onFog(net.neoforged.neoforge.client.event.ViewportEvent.RenderFog e) {
        VoidFog1710.fog(e);
        boolean density = wants(EntityViewRenderEvent.FogDensity.class);
        boolean render = wants(EntityViewRenderEvent.RenderFogEvent.class);
        if (!density && !render && (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10") || FluidFog1710.at(e.getCamera()) == null)) return;
        if (!(EntityBridge.wrap(e.getCamera().getEntity()) instanceof EntityLivingBase living)) return;
        if (!density && !render) {
            fluidFog(e, living);
            return;
        }
        LegacyFog.begin();
        try {
            if (density) {
                var event = new EntityViewRenderEvent.FogDensity(living, e.getPartialTick(), 0.1F);
                if (MinecraftForge.EVENT_BUS.post(event)) {
                    LegacyFog.setExpDensity(e, event.density);
                    e.setCanceled(true);
                    return;
                }
            }
            if (fluidFog(e, living)) return;
            if (!render || !LegacyFog.ofDistance(e.getType(), e.getCamera().getEntity())) return;
            int mode = e.getMode() == net.minecraft.client.renderer.FogRenderer.FogMode.FOG_SKY ? -1 : 0;
            float far = Minecraft.getInstance().gameRenderer.getRenderDistance();
            MinecraftForge.EVENT_BUS.post(new EntityViewRenderEvent.RenderFogEvent(living, e.getPartialTick(), mode, far));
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
        } catch (RuntimeException | LinkageError ex) {
            failed("fog", ex);
        } finally {
            LegacyFog.end();
        }
    }

    private static boolean fluidFog(net.neoforged.neoforge.client.event.ViewportEvent.RenderFog e, EntityLivingBase living) {
        try {
            return FluidFog1710.fog(e, living);
        } catch (RuntimeException | LinkageError ex) {
            failed("fluid fog", ex);
            return false;
        }
    }

    /** The fog colour inside a mod's fluid, before FogColors. */
    public static void fluidFogColor(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor e) {
        if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10") || FluidFog1710.at(e.getCamera()) == null || !(EntityBridge.wrap(e.getCamera().getEntity()) instanceof EntityLivingBase living)) return;
        try {
            FluidFog1710.color(e, living);
        } catch (RuntimeException | LinkageError ex) {
            failed("fluid fog colour", ex);
        }
    }

    // ---------------------------------------------------------------- block overlay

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
        if (!(EntityBridge.wrap(e.getPlayer()) instanceof EntityPlayer player)) return;
        RenderBlockOverlayEvent.OverlayType type = switch (e.getOverlayType()) {
            case FIRE -> RenderBlockOverlayEvent.OverlayType.FIRE;
            case WATER -> RenderBlockOverlayEvent.OverlayType.WATER;
            default -> RenderBlockOverlayEvent.OverlayType.BLOCK;
        };
        var block = BlockBridge.legacyBlock(e.getBlockState());
        if (block == null) block = legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        var pos = e.getBlockPos();
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        beginBlockOverlay(e.getPoseStack(), buffers);
        try {
            if (MinecraftForge.EVENT_BUS.post(new RenderBlockOverlayEvent(player, partial, type, block, pos.getX(), pos.getY(), pos.getZ()))) e.setCanceled(true);
        } catch (RuntimeException | LinkageError ex) {
            failed("block overlay", ex);
        } finally {
            RenderContext.end();
            buffers.endBatch();
        }
    }

    // ---------------------------------------------------------------- hand

    private static long frame;
    private static long handFrame = -1;
    private static boolean handCanceled;

    /** Current render frame counter (incremented at {@code RenderFrameEvent.Pre}). */
    public static long currentFrame() {
        return frame;
    }

    /** 1.7.10's ItemRenderer.updateEquippedItem, run every client tick: the equipped stack follows the held item (#236). */
    private static void syncEquipped() {
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        if (renderer != null && renderer.itemRenderer != null) renderer.itemRenderer.mcc$syncEquipped();
    }

    /** The call of 1.7.10's EntityRenderer.updateRenderer each tick, which a mod's own item renderer answers. */
    private static void tickEquipped() {
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        if (renderer == null || renderer.itemRenderer == null) return;
        try {
            renderer.itemRenderer.updateEquippedItem();
        } catch (RuntimeException | LinkageError ex) {
            failed("item renderer tick", ex);
        }
    }

    /** 1.7.10 drew one hand: the legacy event fires with the first hand of each frame, and its answer holds for both. */
    private static void onHand(net.neoforged.neoforge.client.event.RenderHandEvent e) {
        if (handFrame != frame) {
            handFrame = frame;
            handCanceled = false;
            var er = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
            var ir = er == null ? null : er.itemRenderer;
            boolean overridden = ir != null && ir.mcc$isItemToRenderOverridden();
            if (wants(RenderHandEvent.class)) {
                // 1.7.10 replaced ItemRenderer.itemToRender with the held item every tick before the hand was drawn; handlers decide by it (#236)
                if (!overridden) syncEquipped();
                RenderContext.beginWorld(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
                handPose = new com.mojang.blaze3d.vertex.PoseStack();
                handPose.last().pose().set(e.getPoseStack().last().pose());
                handPose.last().normal().set(e.getPoseStack().last().normal());
                RenderContext.startHandEvent();
                try {
                    handCanceled = MinecraftForge.EVENT_BUS.post(new RenderHandEvent(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().renderGlobal,
                            e.getPartialTick(), 2));
                } catch (RuntimeException | LinkageError ex) {
                    failed("hand", ex);
                } finally {
                    handPose = null;
                    RenderContext.end();
                }
            }
        }
        if (handCanceled || e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && drawOwnHand(e)) e.setCanceled(true);
    }

    /** Whether a class replaces the drawing of the first person hand. */
    private static final ClassValue<Boolean> OWN_HAND = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return org.kylebeep.legacyconnector.util.Declared.publicOwner(type, "renderItemInFirstPerson", float.class)
                        != legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer.class;
            } catch (NoSuchMethodException | RuntimeException | LinkageError ex) {
                return false;
            }
        }
    };

    static boolean ownHand(Class<?> itemRenderer) {
        return OWN_HAND.get(itemRenderer);
    }

    /**
     * 1.7.10 drew the hand by calling {@code EntityRenderer.itemRenderer}: one of a mod's own, put into that field, draws it in place of the game's main hand
     * (what it leaves to {@code super} is the game's again). The off hand, which 1.7.10 did not have, stays the game's. False when nothing was replaced or
     * the mod's drawing failed.
     */
    private static boolean drawOwnHand(net.neoforged.neoforge.client.event.RenderHandEvent e) {
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        if (renderer == null || renderer.itemRenderer == null || !ownHand(renderer.itemRenderer.getClass())) return false;
        RenderContext.beginWorld(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        RenderContext.startHandEvent();
        try {
            renderHand(e.getPartialTick());
            return true;
        } catch (RuntimeException | LinkageError ex) {
            failed("item renderer", ex);
            return false;
        } finally {
            RenderContext.end();
        }
    }

    /** The matrix the hand is drawn from, bobbing and hurt shake in it, while {@code RenderHandEvent} is posted; null at other times. */
    private static com.mojang.blaze3d.vertex.PoseStack handPose;

    /**
     * 1.7.10's EntityRenderer.renderHand: the hand of a player in first person who is awake and has the screen display on. It set its own matrix whatever
     * the caller had, so a RenderHandEvent handler that calls it (to draw the hand through a player renderer of its own, once or several times) gets the
     * matrix the event began with. Elsewhere the current one is used.
     */
    public static void renderHand(float partialTicks) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        if (RenderContext.pose() == null || mc.player == null || renderer == null || renderer.debugViewDirection > 0 || !mc.options.getCameraType().isFirstPerson()
                || mc.player.isSleeping() || mc.options.hideGui) return;
        RenderContext.push();
        try {
            if (handPose != null) startAgain(RenderContext.pose(), handPose);
            renderer.enableLightmap(partialTicks);
            renderer.itemRenderer.renderItemInFirstPerson(partialTicks);
        } finally {
            renderer.disableLightmap(partialTicks);
            RenderContext.pop();
        }
    }

    static void startAgain(com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.PoseStack from) {
        pose.last().pose().set(from.last().pose());
        pose.last().normal().set(from.last().normal());
    }

    private static boolean drawingArm;

    /**
     * 1.7.10 drew the bare arm through the renderer registered for the player's class ({@code RenderPlayer.renderFirstPersonArm}): a mod's renderer with an
     * arm of its own draws it. What such a renderer leaves to {@code super} is the game's arm, whose drawing posts this event again.
     */
    private static void onArm(net.neoforged.neoforge.client.event.RenderArmEvent e) {
        var player = e.getPlayer();
        if (drawingArm || legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$drawingGameArm
                || player != net.minecraft.client.Minecraft.getInstance().player || e.getArm() != net.minecraft.world.entity.HumanoidArm.RIGHT) return;
        if (!(LegacyPlayerRendererOverride.registered(player) instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer renderer) || !ownArm(renderer)
                || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return;
        RenderContext.beginWorld(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        RenderContext.bindModernSkin(player.getSkin().texture()); // renderItemInFirstPerson bound the skin before the arm
        drawingArm = true;
        try {
            renderer.renderFirstPersonArm(legacy);
            e.setCanceled(true);
        } catch (RuntimeException | LinkageError ex) {
            failed("arm", ex);
        } finally {
            drawingArm = false;
            RenderContext.endModernSkin();
            RenderContext.end();
        }
    }

    /** Whether a mod's player renderer has an arm of its own. */
    static boolean ownArm(legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer renderer) {
        return ClientGui.overrides(renderer, "renderFirstPersonArm", legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class);
    }

    // ---------------------------------------------------------------- item frames

    private static void onItemInFrame(net.neoforged.neoforge.client.event.RenderItemInFrameEvent e) {
        if (!wants(RenderItemInFrameEvent.class)) return;
        if (!(EntityBridge.wrap(e.getItemFrameEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame frameEntity)) return;
        org.kylebeep.legacyconnector.client.ItemFrames.drawFrame(e.getMultiBufferSource());
        RenderContext.beginWorld(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), OverlayTexture.NO_OVERLAY);
        RenderContext.bindTexture(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS); // RenderItemFrame bound the blocks atlas before posting
        try {
            if (MinecraftForge.EVENT_BUS.post(new RenderItemInFrameEvent(frameEntity,
                    legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderItemFrame.INSTANCE))) e.setCanceled(true);
        } catch (RuntimeException | LinkageError ex) {
            failed("item frame", ex);
        } finally {
            RenderContext.end();
        }
    }

    // ---------------------------------------------------------------- chat

    private static void onChat(net.neoforged.neoforge.client.event.ClientChatReceivedEvent e) {
        if (!wants(ClientChatReceivedEvent.class)) return;
        try {
            var original = legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(
                    org.kylebeep.legacyconnector.core.ChatLines.received(e.getBoundChatType(), e.getMessage()));
            var before = original.mcc$toModern();
            var event = new ClientChatReceivedEvent(original);
            if (MinecraftForge.EVENT_BUS.post(event) || event.message == null) {
                e.setCanceled(true);
            } else {
                // another message, or the same one changed in place (appendText, a new style)
                var after = event.message.mcc$toModern();
                if (event.message != original || !after.equals(before)) e.setMessage(after);
            }
        } catch (RuntimeException | LinkageError ex) {
            failed("chat", ex);
        }
    }

    // ---------------------------------------------------------------- armor

    /** Whether a mod listens to SetArmorModel (see {@link ArmorPasses1710}). */
    static boolean wantsArmorPasses() {
        return wants(RenderPlayerEvent.SetArmorModel.class);
    }

    /**
     * SetArmorModel for an armour pass of the player ({@code slot}: 3 helmet .. 0 boots): the handler's answer is the result of the pass,
     * -1 when nobody answered.
     */
    public static int armorPass(EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer renderer, int slot, float partial,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (!wants(RenderPlayerEvent.SetArmorModel.class)) return -1;
        try {
            var event = new RenderPlayerEvent.SetArmorModel(player, renderer, slot, partial, stack);
            MinecraftForge.EVENT_BUS.post(event);
            return event.result;
        } catch (RuntimeException | LinkageError ex) {
            failed("armor model", ex);
            return -1;
        }
    }
}
