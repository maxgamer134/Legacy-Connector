package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Forge 1.18.2's {@code ForgeIngameGui} (Forge 43: {@code ForgeGui}): the instance overlays receive, built on the 1.20.1 layer's {@code ForgeGui}.
 * Its {@code left_height}/{@code right_height} are renamed to that class's fields by the loader; they are taken from the game's GUI before the
 * overlays of a slot run and written back after, so a mod's bars stack with the vanilla ones. The vanilla element constants stand for NeoForge's
 * vanilla GUI layers: overlays registered above or below one run next to that layer, and the layer events name them.
 */
public class ForgeIngameGui1182 extends legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay.ForgeGui {
    private static final Map<ResourceLocation, IIngameOverlay1182> BY_LAYER = new HashMap<>();
    private static final Map<IIngameOverlay1182, ResourceLocation> LAYERS = new HashMap<>();

    public static double rayTraceDistance = 20.0D;

    public static final IIngameOverlay1182 VIGNETTE_ELEMENT = vanilla("Vignette", VanillaGuiLayers.CAMERA_OVERLAYS, false);
    public static final IIngameOverlay1182 SPYGLASS_ELEMENT = vanilla("Spyglass", VanillaGuiLayers.CAMERA_OVERLAYS, false);
    public static final IIngameOverlay1182 HELMET_ELEMENT = vanilla("Helmet", VanillaGuiLayers.CAMERA_OVERLAYS, false);
    public static final IIngameOverlay1182 FROSTBITE_ELEMENT = vanilla("Frostbite", VanillaGuiLayers.CAMERA_OVERLAYS, false);
    public static final IIngameOverlay1182 PORTAL_ELEMENT = vanilla("Portal", VanillaGuiLayers.CAMERA_OVERLAYS, false);
    public static final IIngameOverlay1182 HOTBAR_ELEMENT = vanilla("Hotbar", VanillaGuiLayers.HOTBAR, true);
    public static final IIngameOverlay1182 CROSSHAIR_ELEMENT = vanilla("Crosshair", VanillaGuiLayers.CROSSHAIR, true);
    public static final IIngameOverlay1182 BOSS_HEALTH_ELEMENT = vanilla("Boss Health", VanillaGuiLayers.BOSS_OVERLAY, true);
    public static final IIngameOverlay1182 PLAYER_HEALTH_ELEMENT = vanilla("Player Health", VanillaGuiLayers.PLAYER_HEALTH, true);
    public static final IIngameOverlay1182 ARMOR_LEVEL_ELEMENT = vanilla("Armor Level", VanillaGuiLayers.ARMOR_LEVEL, true);
    public static final IIngameOverlay1182 FOOD_LEVEL_ELEMENT = vanilla("Food Level", VanillaGuiLayers.FOOD_LEVEL, true);
    public static final IIngameOverlay1182 MOUNT_HEALTH_ELEMENT = vanilla("Mount Health", VanillaGuiLayers.VEHICLE_HEALTH, true);
    public static final IIngameOverlay1182 AIR_LEVEL_ELEMENT = vanilla("Air Level", VanillaGuiLayers.AIR_LEVEL, true);
    public static final IIngameOverlay1182 JUMP_BAR_ELEMENT = vanilla("Jump Bar", VanillaGuiLayers.JUMP_METER, true);
    public static final IIngameOverlay1182 EXPERIENCE_BAR_ELEMENT = vanilla("Experience Bar", VanillaGuiLayers.EXPERIENCE_BAR, true);
    public static final IIngameOverlay1182 ITEM_NAME_ELEMENT = vanilla("Item Name", VanillaGuiLayers.SELECTED_ITEM_NAME, true);
    public static final IIngameOverlay1182 SLEEP_FADE_ELEMENT = vanilla("Sleep Fade", VanillaGuiLayers.SLEEP_OVERLAY, true);
    public static final IIngameOverlay1182 HUD_TEXT_ELEMENT = vanilla("Text Columns", VanillaGuiLayers.DEBUG_OVERLAY, true);
    public static final IIngameOverlay1182 FPS_GRAPH_ELEMENT = vanilla("FPS Graph", VanillaGuiLayers.DEBUG_OVERLAY, false);
    public static final IIngameOverlay1182 POTION_ICONS_ELEMENT = vanilla("Potion Icons", VanillaGuiLayers.EFFECTS, true);
    public static final IIngameOverlay1182 RECORD_OVERLAY_ELEMENT = vanilla("Record", VanillaGuiLayers.OVERLAY_MESSAGE, true);
    public static final IIngameOverlay1182 SUBTITLES_ELEMENT = vanilla("Subtitles", VanillaGuiLayers.SUBTITLE_OVERLAY, true);
    public static final IIngameOverlay1182 TITLE_TEXT_ELEMENT = vanilla("Title Text", VanillaGuiLayers.TITLE, true);
    public static final IIngameOverlay1182 SCOREBOARD_ELEMENT = vanilla("Scoreboard", VanillaGuiLayers.SCOREBOARD_SIDEBAR, true);
    public static final IIngameOverlay1182 CHAT_PANEL_ELEMENT = vanilla("Chat History", VanillaGuiLayers.CHAT, true);
    public static final IIngameOverlay1182 PLAYER_LIST_ELEMENT = vanilla("Player List", VanillaGuiLayers.TAB_LIST, true);

    private static final class VanillaElement implements IIngameOverlay1182 {
        private final ResourceLocation layer;

        VanillaElement(ResourceLocation layer) {
            this.layer = layer;
        }

        @Override
        public void render(ForgeIngameGui1182 gui, com.mojang.blaze3d.vertex.PoseStack pose, float partialTicks, int width, int height) {}

        @Override
        public String toString() {
            return "vanilla element " + layer;
        }
    }

    private static ForgeIngameGui1182 instance;

    public ForgeIngameGui1182(Minecraft mc) {
        super(mc);
    }

    /** A vanilla element: drawn by the game itself (its own render does nothing). {@code primary}: the element the layer's events name. */
    private static IIngameOverlay1182 vanilla(String displayName, ResourceLocation layer, boolean primary) {
        // one object per element: mods compare them (event.getOverlay() == HOTBAR_ELEMENT) and LAYERS is keyed by them; a lambda that captures
        // nothing is one shared object however often it is evaluated
        IIngameOverlay1182 element = new VanillaElement(layer);
        LAYERS.put(element, layer);
        OverlayRegistry1182.addVanilla(displayName, element);
        if (primary) BY_LAYER.put(layer, element);
        return element;
    }

    /** The NeoForge layer a vanilla element stands for, or null for a mod's overlay. */
    static ResourceLocation layerOf(IIngameOverlay1182 element) {
        return LAYERS.get(element);
    }

    /** The vanilla element of a NeoForge layer, or null; also null for the camera layer, which five of them share ({@link CameraEvents1182}). */
    static IIngameOverlay1182 elementOf(ResourceLocation layer) {
        return BY_LAYER.get(layer);
    }

    /** All NeoForge layers vanilla elements stand for. */
    static java.util.Collection<ResourceLocation> vanillaLayers() {
        return new java.util.LinkedHashSet<>(LAYERS.values());
    }

    /** The shared instance, its size and bar heights taken from the game. */
    public static synchronized ForgeIngameGui1182 instance() {
        Minecraft mc = Minecraft.getInstance();
        if (instance == null) instance = new ForgeIngameGui1182(mc);
        if (mc.getWindow() != null) {
            instance.screenWidth = mc.getWindow().getGuiScaledWidth();
            instance.screenHeight = mc.getWindow().getGuiScaledHeight();
        }
        if (mc.gui != null) {
            instance.leftHeight = mc.gui.leftHeight + org.kylebeep.legacyconnector.core.client.BareArmorRow.missing();
            instance.rightHeight = mc.gui.rightHeight;
        }
        return instance;
    }

    /**
     * Forge 40 {@code setupOverlayRenderState(blend, depthTest, texture)}: blending and depth test as asked, the texture bound (Forge 40 turned
     * texturing off for null; 1.17+ shaders have no switch, so nothing is bound then), white shader colour, the position-texture shader.
     */
    public void setupOverlayRenderState(boolean blend, boolean depthTest, ResourceLocation texture) {
        setupOverlayRenderState(blend, depthTest);
        if (texture != null) com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, texture);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
    }

    /** Hands the bar heights the overlays moved back to the game's GUI. */
    static void writeBack(ForgeIngameGui1182 gui) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui != null) {
            mc.gui.leftHeight = gui.leftHeight - org.kylebeep.legacyconnector.core.client.BareArmorRow.missing();
            mc.gui.rightHeight = gui.rightHeight;
        }
    }
}
