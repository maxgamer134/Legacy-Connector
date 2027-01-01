package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.ArrayList;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.gui.ScaledResolution;
import legacyconnector.v1_7_10.net.minecraftforge.client.GuiIngameForge;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderGameOverlayEvent;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.client.CameraOverlays;
import org.kylebeep.legacyconnector.core.client.HudParts;
import org.kylebeep.legacyconnector.core.client.HudShown;

/**
 * The 1.7.10 HUD events: {@code ElementType.ALL} around the whole HUD and the per-element types around their vanilla GUI
 * layers; legacy overlays draw in the Post events through the emulated GL state.
 */
public final class HudEvents1710 {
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
            Map.entry(VanillaGuiLayers.DEBUG_OVERLAY, ElementType.DEBUG));

    /** What Forge drew in this frame. */
    private static HudParts.State hud = new HudParts.State(true, false, false, false, false, true, false);

    private HudEvents1710() {}

    private static final Map<String, Integer> HUD_FAILURES = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean renderTickEndPosted;

    public static void register() {
        ReplacedHud1710.enable();
        HudParts.register(NeoForge.EVENT_BUS);
        registerLayers(NeoForge.EVENT_BUS);
        CameraOverlays.add(NeoForge.EVENT_BUS, new Camera());
        registerText();
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, (net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> {
            renderTickEndPosted = false;
            org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.renderTickStart(
                    e.getPartialTick().getGameTimeDeltaPartialTick(false));
        });
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Pre e) -> {
            // GuiIngameForge started every frame with the rows above the hotbar at 39; handlers that draw their own rows add to them.
            GuiIngameForge.left_height = 39;
            GuiIngameForge.right_height = 39;
            // set each frame before the first event: a handler of that one switches them off
            hud = HudParts.state();
            GuiIngameForge.renderHealthMount = hud.mount();
            GuiIngameForge.renderFood = !hud.mount();
            GuiIngameForge.renderJumpBar = hud.jump();
            debugCancelled = false;
            // a mod's HUD posts its own events
            if (!ReplacedHud1710.inUse() && preAll(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false))) e.setCanceled(true);
        });
        // 1.7.10 posted RenderTickEvent END and the ALL overlay after the whole HUD: lowest priority and a raised depth keep legacy
        // overlays (ChromatiCraft's progress cards, Thaumcraft's warp text) above the HUD of modern mods (minimaps draw at a raised z).
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (RenderGuiEvent.Post e) -> {
            e.getGuiGraphics().pose().pushPose();
            e.getGuiGraphics().pose().translate(0, 0, LEGACY_OVERLAY_Z);
            try {
                end(e);
            } finally {
                e.getGuiGraphics().pose().popPose();
            }
        });
        // FML ended the render tick after the open screen was drawn: what a mod draws from it lies over the screen (Thaumcraft shows the aspects of the item
        // under the mouse this way, and they were behind the inventory, #721)
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.client.event.ScreenEvent.Render.Post e) -> {
            if (!renderTickEndPosted && e.getScreen() == net.minecraft.client.Minecraft.getInstance().screen) postTickEnd(e.getGuiGraphics(), e.getPartialTick());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> {
            if (!renderTickEndPosted) {
                renderTickEndPosted = true;
                org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.renderTickEndNoGui(
                        e.getPartialTick().getGameTimeDeltaPartialTick(false));
            }
        });
    }

    /** The event before the whole HUD; whether a handler cancelled it. */
    static boolean preAll(GuiGraphics graphics, float partial) {
        if (!wants(RenderGameOverlayEvent.Pre.class)) return false;
        var held = heldName();
        var name = HeldNames1710.before(held);
        boolean cancelled = post(graphics, partial, ElementType.ALL, false);
        HeldNames1710.after(held, name);
        return cancelled;
    }

    /** The stack whose name is above the hotbar, or null. */
    private static net.minecraft.world.item.ItemStack heldName() {
        var held = legacyconnector.v1_7_10.net.minecraft.client.gui.GuiIngame.mcc$get$highlightingItemStack(null);
        return held == null ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(held);
    }

    /** Depth of the legacy end-of-HUD overlays: above modern HUD layers (minimaps translate to 100-300), below screens (which clear depth). */
    private static final float LEGACY_OVERLAY_Z = 400.0F;

    /** The end of the render tick, as part of the frame's last drawing (the HUD, or the open screen). */
    private static void postTickEnd(GuiGraphics graphics, float partial) {
        renderTickEndPosted = true;
        org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.renderTick(legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.TickEvent.Phase.END, partial, graphics);
    }

    /** A handler cancelled the DEBUG element: 1.7.10 still posted the text, with empty lists, and Post(TEXT). */
    private static boolean debugCancelled;

    /** An event posted from within a mod's HUD: in the GL state that HUD is in. Whether it was cancelled. */
    public static boolean fireDirect(RenderGameOverlayEvent event) {
        try {
            return MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError ex) {
            failed(ex);
            return false;
        }
    }

    /** After the HUD. A mod's own HUD has posted its text and its end itself: the tick's end alone is left. */
    private static void end(RenderGuiEvent.Post e) {
        if (!ReplacedHud1710.endedItself()) postEnd(e);
        else if (net.minecraft.client.Minecraft.getInstance().screen == null) postTickEnd(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    private static void postEnd(RenderGuiEvent.Post e) {
        {
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            // with the debug screen open the text is its lines (registerText)
            if (wants(RenderGameOverlayEvent.Text.class) && (debugCancelled || !Minecraft.getInstance().getDebugOverlay().showDebugScreen())) {
                var text = new RenderGameOverlayEvent.Text(root(partial), new ArrayList<>(), new ArrayList<>());
                if (!post(e.getGuiGraphics(), text)) HudParts.drawText1710(e.getGuiGraphics(), Minecraft.getInstance().font, text.left, text.right);
            }
            if (wants(RenderGameOverlayEvent.Post.class)) {
                post(e.getGuiGraphics(), partial, ElementType.TEXT, true); // renderHUDText ended with it
                post(e.getGuiGraphics(), partial, ElementType.ALL, true);
            }
            // FML ended the render tick when the whole HUD was drawn, the text and the last events included; with a screen open it comes after that screen
            if (net.minecraft.client.Minecraft.getInstance().screen == null) postTickEnd(e.getGuiGraphics(), partial);
        }
    }

    /**
     * A Pre listener may leave the GL matrix pushed and moved until its Post call: the element is drawn through it (Advanced Lightsabers raises
     * the experience bar by 6 to put its force bar under it). The legacy matrix ends with the event here, so the move is carried over to the
     * modern layer's pose and taken back when the layer is done.
     */
    private static org.joml.Matrix4f preTransform;
    /** The move of the experience element, also for the level number (a layer of its own now). */
    private static org.joml.Matrix4f experienceTransform;
    private static ResourceLocation transformed;

    static void registerLayers(net.neoforged.bus.api.IEventBus bus) {
        // lowest priority: a layer another listener cancels gets no Post, which would leave the pose pushed
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (RenderGuiLayerEvent.Pre e) -> {
            if (ReplacedHud1710.active()) return;
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            boolean heard = wants(RenderGameOverlayEvent.Pre.class);
            ElementType type = LAYERS.get(e.getName());
            // the sidebar had a switch and no event
            if (type != null && switchedOff(type) || VanillaGuiLayers.SCOREBOARD_SIDEBAR.equals(e.getName()) && !GuiIngameForge.renderObjective) {
                cancel(e, type);
                return;
            }
            if (type == ElementType.CHAT) {
                if (chat(e.getGuiGraphics(), partial)) e.setCanceled(true);
                return;
            }
            org.joml.Matrix4f move = null;
            if (type != null && heard && hud.draws(type.name())) {
                preTransform = null;
                if (postWithRows(e.getGuiGraphics(), partial, type, false)) {
                    if (type == ElementType.DEBUG) debugCancelled = true;
                    cancel(e, type);
                    return;
                }
                move = preTransform;
                if (type == ElementType.EXPERIENCE) experienceTransform = move;
            } else if (VanillaGuiLayers.EXPERIENCE_LEVEL.equals(e.getName())) {
                move = experienceTransform;
            }
            if (move != null) {
                e.getGuiGraphics().pose().pushPose();
                e.getGuiGraphics().pose().mulPose(move);
                transformed = e.getName();
            }
        });
        bus.addListener((RenderGuiLayerEvent.Post e) -> {
            if (ReplacedHud1710.active()) return;
            if (e.getName().equals(transformed)) {
                e.getGuiGraphics().pose().popPose();
                transformed = null;
            }
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            boolean heard = wants(RenderGameOverlayEvent.Post.class);
            ElementType type = LAYERS.get(e.getName());
            if (type == null || !hud.draws(type.name())) return;
            advanceStack(type);
            if (heard) postWithRows(e.getGuiGraphics(), partial, type, true);
        });
    }

    /** Elements that are parts of one layer now (with the vignette, which had no event in 1.7.10). */
    private static final class Camera implements CameraOverlays.Events {
        private static ElementType type(CameraOverlays.Part part) {
            return part == CameraOverlays.Part.HELMET ? ElementType.HELMET : part == CameraOverlays.Part.PORTAL ? ElementType.PORTAL : null;
        }

        @Override
        public boolean pre(CameraOverlays.Part part, GuiGraphics graphics, net.minecraft.client.DeltaTracker delta, net.minecraft.client.gui.LayeredDraw.Layer layer) {
            ElementType type = type(part);
            if (ReplacedHud1710.leavesOut(part)) return true;
            if (type == null || ReplacedHud1710.active()) return false;
            return switchedOff(type) || wants(RenderGameOverlayEvent.Pre.class) && hud.draws(type.name())
                    && HudEvents1710.post(graphics, delta.getGameTimeDeltaPartialTick(false), type, false);
        }

        @Override
        public void post(CameraOverlays.Part part, GuiGraphics graphics, net.minecraft.client.DeltaTracker delta, net.minecraft.client.gui.LayeredDraw.Layer layer) {
            ElementType type = type(part);
            if (type != null && !ReplacedHud1710.active() && wants(RenderGameOverlayEvent.Post.class) && hud.draws(type.name())) {
                HudEvents1710.post(graphics, delta.getGameTimeDeltaPartialTick(false), type, true);
            }
        }
    }

    private static void cancel(RenderGuiLayerEvent.Pre e, ElementType type) {
        e.setCanceled(true);
        if (type == ElementType.EXPERIENCE) HudParts.hideLevel(); // drawn with the bar then, a layer of its own now
    }

    /** GuiIngameForge's switches: an element a mod turned off is not drawn and has no events. */
    private static boolean switchedOff(ElementType type) {
        return switch (type) {
            case HELMET -> !GuiIngameForge.renderHelmet;
            case PORTAL -> !GuiIngameForge.renderPortal;
            case HOTBAR -> !GuiIngameForge.renderHotbar;
            case CROSSHAIRS -> !GuiIngameForge.renderCrosshairs;
            case BOSSHEALTH -> !GuiIngameForge.renderBossHealth;
            case HEALTH -> !GuiIngameForge.renderHealth;
            case ARMOR -> !GuiIngameForge.renderArmor;
            case FOOD -> !GuiIngameForge.renderFood && !hud.mount();
            case HEALTHMOUNT -> !GuiIngameForge.renderHealthMount && hud.mount();
            case AIR -> !GuiIngameForge.renderAir;
            case EXPERIENCE -> !GuiIngameForge.renderExperiance;
            case JUMPBAR -> !GuiIngameForge.renderJumpBar && hud.jump();
            default -> false;
        };
    }

    /** How far handlers moved the chat in this frame. */
    private static int chatX, chatY;

    /** The chat's own event stands for its first one, and says where the chat goes; whether a handler cancelled it. */
    private static boolean chat(GuiGraphics graphics, float partial) {
        chatX = chatY = 0;
        if (!wants(RenderGameOverlayEvent.Chat.class)) return false;
        int y = graphics.guiHeight() - 48;
        var chat = new RenderGameOverlayEvent.Chat(root(partial), 0, y);
        boolean cancelled = post(graphics, chat);
        chatX = chat.posX;
        chatY = chat.posY - y;
        return cancelled;
    }

    private static void registerText() {
        NeoForge.EVENT_BUS.addListener((CustomizeGuiOverlayEvent.Chat e) -> {
            e.setPosX(e.getPosX() + chatX);
            e.setPosY(e.getPosY() + chatY);
            chatX = chatY = 0;
        });
        // with the debug screen open the HUD text is its lines: handlers add to them or change them
        NeoForge.EVENT_BUS.addListener((CustomizeGuiOverlayEvent.DebugText e) -> {
            if (!wants(RenderGameOverlayEvent.Text.class)) return;
            var text = new RenderGameOverlayEvent.Text(root(e.getPartialTick().getGameTimeDeltaPartialTick(false)), new ArrayList<>(e.getLeft()), new ArrayList<>(e.getRight()));
            boolean cancelled = post(e.getGuiGraphics(), text);
            e.getLeft().clear();
            e.getRight().clear();
            if (cancelled) return;
            for (String line : text.left) e.getLeft().add(line == null ? "" : line);
            for (String line : text.right) e.getRight().add(line == null ? "" : line);
        });
    }

    /**
     * 1.7.10's GuiIngameForge drew the status rows (health, armour, food, air) BEFORE the hotbar, so a handler of the HOTBAR event saw
     * {@code left_height}/{@code right_height} already raised by them; the modern hotbar layer comes first. a hero mod's charge bars sit
     * {@code height - left_height} above the hotbar and landed on the experience bar and the slots. The rows are counted in for the HOTBAR event and
     * taken out again, the modern layers count them as they draw.
     */
    private static boolean postWithRows(GuiGraphics graphics, float partial, ElementType type, boolean after) {
        if (type != ElementType.HOTBAR) return post(graphics, partial, type, after);
        int left = GuiIngameForge.left_height;
        int right = GuiIngameForge.right_height;
        try {
            for (ElementType row : new ElementType[] {ElementType.HEALTH, ElementType.ARMOR, ElementType.FOOD, ElementType.HEALTHMOUNT, ElementType.AIR}) {
                if (hud.draws(row.name()) && !switchedOff(row)) advanceStack(row);
            }
            return post(graphics, partial, type, after);
        } finally {
            GuiIngameForge.left_height = left;
            GuiIngameForge.right_height = right;
        }
    }

    /**
     * GuiIngameForge raised {@code left_height}/{@code right_height} by the room each status row took before it posted that
     * row's Post event, and overlays stacked their own rows above the vanilla ones from them (Fisk's Heroes' armour protection
     * bar, Tinkers' Construct's hearts). The modern layers do not track it, so the rows are counted here.
     */
    private static void advanceStack(ElementType type) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        switch (type) {
            case HEALTH -> GuiIngameForge.left_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.health(player);
            case ARMOR -> GuiIngameForge.left_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.ARMOR; // also without armour on, as renderArmor
            case FOOD -> GuiIngameForge.right_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.food(player);
            case HEALTHMOUNT -> GuiIngameForge.right_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.mountHealth(player);
            case AIR -> GuiIngameForge.right_height += org.kylebeep.legacyconnector.core.client.LegacyHudRows.air(player);
            default -> {
            }
        }
    }

    /**
     * Whether a legacy listener receives events of this kind (the bus counts listeners of superclasses, RenderGameOverlayEvent
     * itself, too): an overlay kind nobody listens to is neither built nor posted, each frame and HUD element. None while the HUD is hidden.
     */
    static boolean wants(Class<? extends RenderGameOverlayEvent> kind) {
        return HudShown.now() && MinecraftForge.EVENT_BUS.mcc$hasListeners(kind);
    }

    /**
     * GuiIngameForge bound {@code textures/gui/icons.png} before it posted the Pre event of each element it drew from that sheet, and
     * handlers that replace an element draw from whatever is bound: Tinkers' Construct's hearts drew from the last texture of the frame
     * (white and blue hearts) because nothing had bound the sheet.
     */
    private static boolean fromIcons(ElementType type) {
        return switch (type) {
            case HEALTH, ARMOR, FOOD, AIR, EXPERIENCE, CROSSHAIRS, HEALTHMOUNT, JUMPBAR, BOSSHEALTH -> true;
            default -> false;
        };
    }

    private static void bindIcons() {
        try {
            legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.icons);
        } catch (RuntimeException | LinkageError e) {
            // no sheet: the handler draws from what is bound, as before
        }
    }

    /** GuiIngameForge.renderHelmet for an item of the layer: drawn with blending on, not while the HUD is hidden. */
    static void helmetOverlay(net.minecraft.world.item.ItemStack worn, GuiGraphics graphics, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!HudShown.now()) return;
        var stack = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(worn);
        if (stack == null || stack.getItem() == null) return;
        var legacy = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        var window = mc.getWindow();
        int mouseX = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth()));
        int mouseY = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight()));
        RenderContext.beginGui(graphics);
        try {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(770, 771);
            stack.getItem().renderHelmetOverlay(stack, legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(legacy),
                    new ScaledResolution(legacy, window.getWidth(), window.getHeight()), partial, mc.screen != null, mouseX, mouseY);
        } catch (RuntimeException | LinkageError ex) {
            RenderContext.failed();
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 helmet overlay", null, ex);
            if (HUD_FAILURES.merge("helmet " + ex, 1, Integer::sum) == 1) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Hud").warn("The helmet overlay of {} failed (reported once per kind of failure): {}",
                        stack.getItem().getClass().getName(), ex.toString());
            }
        } finally {
            RenderContext.end();
        }
    }

    /** Posts an event with a type of its own (the text, the chat); whether it was cancelled. */
    private static boolean post(GuiGraphics graphics, RenderGameOverlayEvent event) {
        RenderContext.beginGui(graphics);
        try {
            return fire(event);
        } catch (RuntimeException | LinkageError ex) {
            RenderContext.failed();
            failed(ex);
            return false;
        } finally {
            RenderContext.end();
        }
    }

    /** Inside the event's frame: handlers find the GL state GuiIngameForge posted it in. */
    private static boolean fire(RenderGameOverlayEvent event) {
        HudGlState.apply(HudGlState.of1710(event.type.name(), event instanceof RenderGameOverlayEvent.Post));
        return MinecraftForge.EVENT_BUS.post(event);
    }

    private static void failed(Throwable ex) {
        org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 HUD overlay handler", null, ex);
        if (HUD_FAILURES.merge(ex.toString(), 1, Integer::sum) == 1) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Hud").warn("A HUD overlay handler failed (reported once per kind of failure): {}", ex.toString());
        }
    }

    private static RenderGameOverlayEvent root(float partial) {
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        int mouseX = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth()));
        int mouseY = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight()));
        return new RenderGameOverlayEvent(partial, new ScaledResolution(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft(),
                window.getWidth(), window.getHeight()), mouseX, mouseY);
    }

    /** The client player's sleep timer, asked by the HUD: an override draws in the state GuiIngameForge asked in, after the experience bar. */
    public static int sleepTimer(Object graphics, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        RenderContext.beginGui((GuiGraphics) graphics);
        try {
            HudGlState.apply(HudGlState.State.BLEND);
            return player.getSleepTimer();
        } catch (RuntimeException | LinkageError ex) {
            RenderContext.failed();
            throw ex;
        } finally {
            RenderContext.end();
        }
    }

    /** Posts one element's event; whether a Pre listener cancelled it. */
    private static boolean post(GuiGraphics graphics, float partial, ElementType type, boolean after) {
        return org.kylebeep.legacyconnector.core.client.ModRows.post(type.name(), () -> GuiIngameForge.left_height, () -> GuiIngameForge.right_height,
                () -> send(graphics, partial, type, after));
    }

    private static boolean send(GuiGraphics graphics, float partial, ElementType type, boolean after) {
        RenderGameOverlayEvent root = root(partial);
        RenderContext.beginGui(graphics);
        try {
            if (after) {
                // GuiIngameForge drew these elements from icons.png and posted Post with it still bound (the experience bar's level text left the font)
                if (fromIcons(type) && type != ElementType.EXPERIENCE) bindIcons();
                fire(new RenderGameOverlayEvent.Post(root, type));
                return false;
            }
            org.joml.Matrix4f start = new org.joml.Matrix4f(graphics.pose().last().pose());
            if (fromIcons(type)) bindIcons();
            boolean canceled = fire(new RenderGameOverlayEvent.Pre(root, type));
            // a handler that set a projection of its own (a minimap's framebuffer pass) still has it here: its depth is no move of the element
            org.joml.Matrix4f now = RenderContext.modernPose();
            if (!canceled && type != ElementType.ALL && !start.equals(now, 1.0e-4f)) preTransform = start.invert().mul(now);
            return canceled;
        } catch (RuntimeException | LinkageError ex) {
            RenderContext.failed();
            failed(ex);
            return false;
        } finally {
            RenderContext.end();
        }
    }
}
