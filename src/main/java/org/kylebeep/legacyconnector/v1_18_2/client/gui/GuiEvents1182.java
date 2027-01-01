package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.client.HudParts;
import org.kylebeep.legacyconnector.core.client.HudShown;
import org.kylebeep.legacyconnector.core.client.LegacyHudIcons;

/**
 * Posts Forge 1.18.2's HUD events ({@link RenderGameOverlay1182}) from NeoForge's: the whole HUD ({@code ALL}) around {@code RenderGuiEvent}, the
 * vanilla elements' layer events and {@code PLAYER_LIST}/{@code DEBUG} around the matching GUI layers, {@code TEXT}, {@code CHAT} and
 * {@code BOSSINFO} from the customize events. A cancelled 1.18.2 pre event cancels NeoForge's. The element types of Forge 36 and 37 (1.16, 1.17:
 * {@code HOTBAR}, {@code HEALTH}, {@code CROSSHAIRS}, ...) are posted around their GUI layers too: the pre event at the first layer of the element,
 * the post event after its last; a cancelled pre event cancels all its layers. The parts of the camera
 * overlays layer (vignette, spyglass, helmet, frost, portal) get theirs one by one from {@link CameraEvents1182}.
 */
public final class GuiEvents1182 {
    private GuiEvents1182() {}

    public static void install(IEventBus layerBus) {
        installed = true;
        layerBus.addListener(OverlayRegistry1182::registerLayers);
        org.kylebeep.legacyconnector.core.client.CameraOverlays.add(NeoForge.EVENT_BUS, new CameraEvents1182(NeoForge.EVENT_BUS));
        HudParts.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(GuiEvents1182::onGuiPre);
        NeoForge.EVENT_BUS.addListener(GuiEvents1182::onGuiPost);
        NeoForge.EVENT_BUS.addListener(GuiEvents1182::onLayerPre);
        NeoForge.EVENT_BUS.addListener(GuiEvents1182::onLayerPost);
        NeoForge.EVENT_BUS.addListener(GuiEvents1182::onDebugText);
        NeoForge.EVENT_BUS.addListener(GuiEvents1182::onChat);
        NeoForge.EVENT_BUS.addListener(GuiEvents1182::onBoss);
        // Forge 40's PotionSizeEvent is NeoForge's RenderInventoryMobEffects (forge-classes.tsv): its @HasResult answer becomes the compact flag
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, GuiEvents1182::onPotionSize);
    }

    /** The 1.16/1.17 element types whose pre event is posted at a layer, whose post event follows it, and that span it. */
    private static final Map<ResourceLocation, List<RenderGameOverlay1182.ElementType>> FIRST = new HashMap<>();
    private static final Map<ResourceLocation, List<RenderGameOverlay1182.ElementType>> LAST = new HashMap<>();
    private static final Map<ResourceLocation, List<RenderGameOverlay1182.ElementType>> SPAN = new HashMap<>();
    private static final EnumSet<RenderGameOverlay1182.ElementType> CANCELLED = EnumSet.noneOf(RenderGameOverlay1182.ElementType.class);

    private static void element(RenderGameOverlay1182.ElementType type, ResourceLocation... layers) {
        FIRST.computeIfAbsent(layers[0], k -> new ArrayList<>()).add(type);
        LAST.computeIfAbsent(layers[layers.length - 1], k -> new ArrayList<>()).add(type);
        for (ResourceLocation layer : layers) SPAN.computeIfAbsent(layer, k -> new ArrayList<>()).add(type);
    }

    static {
        // in the order Forge 36 drew them
        element(RenderGameOverlay1182.ElementType.CROSSHAIRS, VanillaGuiLayers.CROSSHAIR);
        element(RenderGameOverlay1182.ElementType.HOTBAR, VanillaGuiLayers.HOTBAR);
        element(RenderGameOverlay1182.ElementType.JUMPBAR, VanillaGuiLayers.JUMP_METER);
        element(RenderGameOverlay1182.ElementType.EXPERIENCE, VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL);
        element(RenderGameOverlay1182.ElementType.HEALTH, VanillaGuiLayers.PLAYER_HEALTH);
        element(RenderGameOverlay1182.ElementType.ARMOR, VanillaGuiLayers.ARMOR_LEVEL);
        element(RenderGameOverlay1182.ElementType.FOOD, VanillaGuiLayers.FOOD_LEVEL);
        element(RenderGameOverlay1182.ElementType.HEALTHMOUNT, VanillaGuiLayers.VEHICLE_HEALTH);
        element(RenderGameOverlay1182.ElementType.AIR, VanillaGuiLayers.AIR_LEVEL);
        element(RenderGameOverlay1182.ElementType.POTION_ICONS, VanillaGuiLayers.EFFECTS);
        element(RenderGameOverlay1182.ElementType.BOSSHEALTH, VanillaGuiLayers.BOSS_OVERLAY);
        element(RenderGameOverlay1182.ElementType.SUBTITLES, VanillaGuiLayers.SUBTITLE_OVERLAY);
    }

    private static float partial(net.minecraft.client.DeltaTracker delta) {
        return delta.getGameTimeDeltaPartialTick(false);
    }

    private static void onGuiPre(RenderGuiEvent.Pre e) {
        CANCELLED.clear();
        chatCancelled = null;
        hud = HudParts.state();
        if (!HudShown.now()) return;
        var pre = new RenderGameOverlay1182.Pre(e.getGuiGraphics().pose(), partial(e.getPartialTick()), Minecraft.getInstance().getWindow(), RenderGameOverlay1182.ElementType.ALL);
        if (NeoForge.EVENT_BUS.post(pre).isCanceled()) e.setCanceled(true);
    }

    private static void onGuiPost(RenderGuiEvent.Post e) {
        if (!HudShown.now()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = partial(e.getPartialTick());
        // Forge 40 posted the text event on every frame and drew what mods added; with the debug screen open NeoForge's own event carries the lists
        if (!mc.getDebugOverlay().showDebugScreen()) {
            var text = new RenderGameOverlay1182.Text(e.getGuiGraphics().pose(), partial, mc.getWindow(), new ArrayList<>(), new ArrayList<>());
            if (!NeoForge.EVENT_BUS.post(text).isCanceled()) HudParts.drawText(e.getGuiGraphics(), mc.font, text.getLeft(), text.getRight());
        }
        // Forge 40 posted it also when the text was cancelled
        NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Post(e.getGuiGraphics().pose(), partial, mc.getWindow(), RenderGameOverlay1182.ElementType.TEXT));
        NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Post(e.getGuiGraphics().pose(), partial, mc.getWindow(), RenderGameOverlay1182.ElementType.ALL));
    }

    private static RenderGameOverlay1182.ElementType typeOf(ResourceLocation layer) {
        if (layer.equals(VanillaGuiLayers.TAB_LIST)) return RenderGameOverlay1182.ElementType.PLAYER_LIST;
        if (layer.equals(VanillaGuiLayers.DEBUG_OVERLAY)) return RenderGameOverlay1182.ElementType.DEBUG;
        return null;
    }

    /** What Forge drew in this frame: only that had events, the modern layers run always and skip their drawing themselves. */
    private static HudParts.State hud = new HudParts.State(true, false, false, false, false, true, false);

    /** A cancelled element is gone with all it drew: the level number was part of the experience bar's. */
    private static void cancel(RenderGuiLayerEvent.Pre e) {
        e.setCanceled(true);
        if (e.getName().equals(VanillaGuiLayers.EXPERIENCE_BAR)) HudParts.hideLevel();
    }

    private static void onLayerPre(RenderGuiLayerEvent.Pre e) {
        ResourceLocation layer = e.getName();
        if (OverlayRegistry1182.disabled(layer)) {
            cancel(e);
            return;
        }
        if (!HudShown.now()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = partial(e.getPartialTick());
        IIngameOverlay1182 element = ForgeIngameGui1182.elementOf(layer);
        LegacyHudIcons.bind(layer);
        if (element != null && NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.PreLayer(e.getGuiGraphics().pose(), partial, mc.getWindow(), element)).isCanceled()) {
            cancel(e);
            return;
        }
        RenderGameOverlay1182.ElementType type = typeOf(layer);
        if (type != null && hud.draws(type.name()) && NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Pre(e.getGuiGraphics().pose(), partial, mc.getWindow(), type)).isCanceled()) {
            cancel(e);
            return;
        }
        for (RenderGameOverlay1182.ElementType legacy : FIRST.getOrDefault(layer, List.of())) {
            if (!hud.draws(legacy.name())) continue;
            LegacyHudIcons.bind(layer);
            if (NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Pre(e.getGuiGraphics().pose(), partial, mc.getWindow(), legacy)).isCanceled()) CANCELLED.add(legacy);
        }
        for (RenderGameOverlay1182.ElementType legacy : SPAN.getOrDefault(layer, List.of())) {
            if (CANCELLED.contains(legacy)) {
                cancel(e);
                return;
            }
        }
    }

    private static void onLayerPost(RenderGuiLayerEvent.Post e) {
        if (!HudShown.now()) return;
        ResourceLocation layer = e.getName();
        Minecraft mc = Minecraft.getInstance();
        float partial = partial(e.getPartialTick());
        for (RenderGameOverlay1182.ElementType legacy : LAST.getOrDefault(layer, List.of())) {
            if (!hud.draws(legacy.name())) continue;
            LegacyHudIcons.bind(layer);
            NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Post(e.getGuiGraphics().pose(), partial, mc.getWindow(), legacy));
        }
        RenderGameOverlay1182.ElementType type = typeOf(layer);
        if (type != null && hud.draws(type.name())) NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Post(e.getGuiGraphics().pose(), partial, mc.getWindow(), type));
        IIngameOverlay1182 element = ForgeIngameGui1182.elementOf(layer);
        LegacyHudIcons.bind(layer);
        if (element != null) NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.PostLayer(e.getGuiGraphics().pose(), partial, mc.getWindow(), element));
    }

    private static void onDebugText(CustomizeGuiOverlayEvent.DebugText e) {
        ArrayList<String> left = new ArrayList<>(e.getLeft());
        ArrayList<String> right = new ArrayList<>(e.getRight());
        var text = new RenderGameOverlay1182.Text(e.getGuiGraphics().pose(), partial(e.getPartialTick()), e.getWindow(), left, right);
        NeoForge.EVENT_BUS.post(text);
        e.getLeft().clear();
        e.getRight().clear();
        if (!text.isCanceled()) {
            e.getLeft().addAll(left);
            e.getRight().addAll(right);
        }
    }

    /** Up to 1.18.2 the chat was posted 48 pixels above the bottom edge; now it is 40, and the chat's own lines are drawn for that. */
    private static final int CHAT_HIGHER = 8;

    private static boolean installed;

    /** What the mods said about the chat the HUD draws next: null before they were asked. */
    private static Boolean chatCancelled;

    static void onChat(CustomizeGuiOverlayEvent.Chat e) {
        chatCancelled = chatPlace(e, NeoForge.EVENT_BUS::post);
    }

    /**
     * The chat as the HUD draws it. Forge 28 to 40 drew none when a mod cancelled the chat's event, and posted the post event of {@code CHAT} after it;
     * NeoForge's event, which {@link #onChat} hands on, cannot be cancelled and has none.
     */
    public static void hudChat(net.minecraft.client.gui.GuiGraphics graphics, Runnable draw) {
        Boolean cancelled = chatCancelled;
        chatCancelled = null;
        if (cancelled != null && cancelled) return;
        draw.run();
        if (cancelled != null) postChat(graphics);
    }

    /**
     * The chat under the open chat screen. The HUD drew it there too up to 1.18.2, with the same events and at the place mods gave it; 1.21.1's chat screen
     * draws it by itself and asks nobody.
     */
    public static void openChat(net.minecraft.client.gui.GuiGraphics graphics, Runnable draw) {
        if (installed) openChat(graphics, graphics.guiHeight(), draw);
        else draw.run();
    }

    static void openChat(net.minecraft.client.gui.GuiGraphics graphics, int height, Runnable draw) {
        Minecraft mc = Minecraft.getInstance();
        int y = height - 40 - CHAT_HIGHER;
        var chat = new RenderGameOverlay1182.Chat(graphics.pose(), partial(mc), mc == null ? null : mc.getWindow(), 0, y);
        if (NeoForge.EVENT_BUS.post(chat).isCanceled()) return;
        graphics.pose().pushPose();
        graphics.pose().translate(chat.getPosX(), chat.getPosY() - y, 0);
        draw.run();
        graphics.pose().popPose();
        postChat(graphics);
    }

    private static float partial(Minecraft mc) {
        return mc == null ? 1 : partial(mc.getTimer());
    }

    private static void postChat(net.minecraft.client.gui.GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Post(graphics.pose(), partial(mc), mc == null ? null : mc.getWindow(), RenderGameOverlay1182.ElementType.CHAT));
    }

    /** Whether a mod cancelled it. */
    static boolean chatPlace(CustomizeGuiOverlayEvent.Chat e, java.util.function.Consumer<RenderGameOverlay1182.Chat> post) {
        var chat = new RenderGameOverlay1182.Chat(e.getGuiGraphics().pose(), partial(e.getPartialTick()), e.getWindow(), e.getPosX(), e.getPosY() - CHAT_HIGHER);
        post.accept(chat);
        e.setPosX(chat.getPosX());
        e.setPosY(chat.getPosY() + CHAT_HIGHER);
        return chat.isCanceled();
    }

    private static void onBoss(CustomizeGuiOverlayEvent.BossEventProgress e) {
        var boss = new RenderGameOverlay1182.BossInfo(e.getGuiGraphics().pose(), partial(e.getPartialTick()), e.getWindow(), e.getBossEvent(), e.getX(), e.getY(), e.getIncrement());
        if (NeoForge.EVENT_BUS.post(boss).isCanceled()) e.setCanceled(true);
        e.setIncrement(boss.getIncrement());
    }

    /**
     * Forge 40's {@code ScreenEvent.PotionSizeEvent}: a handler's {@code setResult(ALLOW)} drew the inventory's effect list compact, {@code DENY} full,
     * {@code DEFAULT} as vanilla decides (compact when the space beside the inventory is too narrow). JEI asks for compact while its item list is shown.
     */
    private static void onPotionSize(net.neoforged.neoforge.client.event.ScreenEvent.RenderInventoryMobEffects e) {
        var r = legacyconnector.v1_20_1.ForgeApi1201.storedResult(e);
        if (r == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW) e.setCompact(true);
        else if (r == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY) e.setCompact(false);
    }
}
