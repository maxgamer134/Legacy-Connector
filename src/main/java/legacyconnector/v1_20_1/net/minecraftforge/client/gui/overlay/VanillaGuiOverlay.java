package legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Forge 1.20.1's vanilla HUD overlays, with Forge's own ids ({@code minecraft:helmet}). NeoForge 1.21.1 has its own (differently cut) list of layers: each
 * constant knows the layer that draws it ({@link #mcc$layer}). Forge posted its events for each overlay, every frame; the five that are one layer now get
 * theirs from {@code OverlayEvents1201}, and one of them can be cancelled without the others.
 */
public enum VanillaGuiOverlay {
    VIGNETTE("vignette", vanilla()),
    SPYGLASS("spyglass", vanilla()),
    HELMET("helmet", vanilla()),
    FROSTBITE("frostbite", vanilla()),
    PORTAL("portal", vanilla()),
    HOTBAR("hotbar", vanilla()),
    CROSSHAIR("crosshair", vanilla()),
    BOSS_EVENT_PROGRESS("boss_event_progress", vanilla()),
    PLAYER_HEALTH("player_health", vanilla()),
    ARMOR_LEVEL("armor_level", vanilla()),
    FOOD_LEVEL("food_level", vanilla()),
    MOUNT_HEALTH("mount_health", vanilla()),
    AIR_LEVEL("air_level", vanilla()),
    JUMP_BAR("jump_bar", vanilla()),
    EXPERIENCE_BAR("experience_bar", vanilla()),
    ITEM_NAME("item_name", vanilla()),
    DEBUG_TEXT("debug_text", vanilla()),
    FPS_GRAPH("fps_graph", vanilla()),
    POTION_ICONS("potion_icons", vanilla()),
    SUBTITLES("subtitles", vanilla()),
    TITLE_TEXT("title_text", vanilla()),
    SCOREBOARD("scoreboard", vanilla()),
    CHAT_PANEL("chat_panel", vanilla()),
    PLAYER_LIST("player_list", vanilla()),
    RECORD_OVERLAY("record_overlay", vanilla()),
    SLEEP_FADE("sleep_fade", vanilla());

    /** NeoForge 20.2 and 20.4 named the F3 overlay this (Forge: {@code debug_text}): the same overlay, so that their mods' comparisons hold. */
    public static final VanillaGuiOverlay DEBUG_SCREEN = DEBUG_TEXT;

    private final ResourceLocation id;
    private final ResourceLocation layer;
    private final NamedGuiOverlay type;
    /** Forge 1.20.1's renderer of this overlay; mods' mixins replace it (GlitchCore wraps FOOD_LEVEL to post its own events around it). */
    private IGuiOverlay overlay;
    /** What the constructor was given: while {@link #overlay} is still this, the NeoForge layer draws unwrapped. */
    private final IGuiOverlay original;

    /** Forge 1.20.1's constructor (mods' mixins inject into it): {@code id} was the overlay's name, the renderer is the vanilla one. */
    VanillaGuiOverlay(String id, IGuiOverlay overlay) {
        this.id = ResourceLocation.withDefaultNamespace(id);
        this.layer = layerOf(name());
        this.overlay = overlay;
        this.original = overlay;
        this.type = new NamedGuiOverlay(this.id, overlay);
    }

    private static ResourceLocation layerOf(String constant) {
        return switch (constant) {
            case "VIGNETTE" -> VanillaGuiLayers.CAMERA_OVERLAYS;
            case "SPYGLASS" -> VanillaGuiLayers.CAMERA_OVERLAYS;
            case "HELMET" -> VanillaGuiLayers.CAMERA_OVERLAYS;
            case "FROSTBITE" -> VanillaGuiLayers.CAMERA_OVERLAYS;
            case "PORTAL" -> VanillaGuiLayers.CAMERA_OVERLAYS;
            case "HOTBAR" -> VanillaGuiLayers.HOTBAR;
            case "CROSSHAIR" -> VanillaGuiLayers.CROSSHAIR;
            case "BOSS_EVENT_PROGRESS" -> VanillaGuiLayers.BOSS_OVERLAY;
            case "PLAYER_HEALTH" -> VanillaGuiLayers.PLAYER_HEALTH;
            case "ARMOR_LEVEL" -> VanillaGuiLayers.ARMOR_LEVEL;
            case "FOOD_LEVEL" -> VanillaGuiLayers.FOOD_LEVEL;
            case "MOUNT_HEALTH" -> VanillaGuiLayers.VEHICLE_HEALTH;
            case "AIR_LEVEL" -> VanillaGuiLayers.AIR_LEVEL;
            case "JUMP_BAR" -> VanillaGuiLayers.JUMP_METER;
            case "EXPERIENCE_BAR" -> VanillaGuiLayers.EXPERIENCE_BAR;
            case "ITEM_NAME" -> VanillaGuiLayers.SELECTED_ITEM_NAME;
            case "DEBUG_TEXT" -> VanillaGuiLayers.DEBUG_OVERLAY;
            case "FPS_GRAPH" -> VanillaGuiLayers.DEBUG_OVERLAY;
            case "POTION_ICONS" -> VanillaGuiLayers.EFFECTS;
            case "SUBTITLES" -> VanillaGuiLayers.SUBTITLE_OVERLAY;
            case "TITLE_TEXT" -> VanillaGuiLayers.TITLE;
            case "SCOREBOARD" -> VanillaGuiLayers.SCOREBOARD_SIDEBAR;
            case "CHAT_PANEL" -> VanillaGuiLayers.CHAT;
            case "PLAYER_LIST" -> VanillaGuiLayers.TAB_LIST;
            case "RECORD_OVERLAY" -> VanillaGuiLayers.OVERLAY_MESSAGE;
            case "SLEEP_FADE" -> VanillaGuiLayers.SLEEP_OVERLAY;
            default -> throw new IllegalArgumentException(constant);
        };
    }

    /*
     * The vanilla renderer of a Forge overlay is the NeoForge layer it maps to. A mod that replaced an overlay's renderer gets that layer wrapped: the layer
     * draws through the mod's renderer, and the renderer it wrapped draws the layer itself. Several Forge overlays share one NeoForge layer (FROSTBITE is
     * part of CAMERA_OVERLAYS with the vignette, spyglass, helmet and portal): a replaced renderer of one of them wraps that whole layer.
     */
    private static LayeredDraw.Layer currentLayer;
    private static DeltaTracker currentDelta;

    /** One object per overlay, as in Forge: mods compare them ({@code event.getOverlay().overlay() == VanillaGuiOverlay.FROSTBITE.type().overlay()}). */
    private static IGuiOverlay vanilla() {
        return new IGuiOverlay() {
            @Override
            public void render(ForgeGui gui, net.minecraft.client.gui.GuiGraphics graphics, float partialTick, int width, int height) {
                LayeredDraw.Layer layer = currentLayer;
                if (layer != null) layer.render(graphics, currentDelta);
            }
        };
    }

    /** Wraps the NeoForge layer of every overlay whose renderer a mod replaced (from {@code RegisterGuiLayersEvent}, after the mods registered theirs). */
    public static void mcc$wrapReplaced(RegisterGuiLayersEvent event) {
        for (VanillaGuiOverlay o : values()) {
            if (o.overlay == o.original || o.overlay == null) continue;
            IGuiOverlay replaced = o.overlay;
            org.kylebeep.legacyconnector.v1_20_1.client.GuiLayerWrap.wrap(event, o.layer, inner -> (graphics, delta) -> {
                if (!org.kylebeep.legacyconnector.core.client.HudShown.now()) {
                    inner.render(graphics, delta);
                    return;
                }
                LayeredDraw.Layer outerLayer = currentLayer;
                DeltaTracker outerDelta = currentDelta;
                currentLayer = inner;
                currentDelta = delta;
                try {
                    Minecraft mc = Minecraft.getInstance();
                    replaced.render(ForgeGui.mcc$instance(), graphics, delta.getGameTimeDeltaPartialTick(false), mc.getWindow().getGuiScaledWidth(),
                            mc.getWindow().getGuiScaledHeight());
                } finally {
                    ForgeGui.mcc$flush();
                    currentLayer = outerLayer;
                    currentDelta = outerDelta;
                }
            });
        }
    }

    public ResourceLocation id() {
        return id;
    }

    public NamedGuiOverlay type() {
        return type;
    }

    /** The NeoForge layer that draws this overlay. */
    public ResourceLocation mcc$layer() {
        return layer;
    }

    /** The overlay a NeoForge layer id stands for (the first constant mapped to it), or null for a layer of a mod. */
    public static VanillaGuiOverlay byLayer(ResourceLocation layer) {
        for (VanillaGuiOverlay o : values()) if (o.layer.equals(layer)) return o;
        return null;
    }

    /** The overlay with Forge's id, or null. */
    public static VanillaGuiOverlay mcc$byId(ResourceLocation id) {
        for (VanillaGuiOverlay o : values()) if (o.id.equals(id)) return o;
        return null;
    }

    /**
     * The overlay an event named {@code name} is about: a layer's own event, or the event of one overlay of the camera layer, which carries Forge's id
     * ({@code OverlayEvents1201}). The camera layer's own event is about none of its five; null too for a layer of a mod.
     */
    public static VanillaGuiOverlay mcc$byEvent(ResourceLocation name) {
        VanillaGuiOverlay part = mcc$byId(name);
        if (part != null) return part;
        return name.equals(VanillaGuiLayers.CAMERA_OVERLAYS) ? null : byLayer(name);
    }

    /** The name of the event about this overlay: its layer's, or its own where it shares the camera layer. */
    public ResourceLocation mcc$eventName() {
        return layer.equals(VanillaGuiLayers.CAMERA_OVERLAYS) ? id : layer;
    }
}
