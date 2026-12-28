package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngame;
import legacyconnector.v1_12_2.net.minecraft.client.gui.ScaledResolution;
import legacyconnector.v1_12_2.net.minecraftforge.client.GuiIngameForge;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderGameOverlayEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * The elements of {@link GuiIngameForge} that mods override in a HUD of their own: such a HUD in {@code Minecraft.ingameGUI} is asked in place of the
 * modern layer that draws the element, and the methods' own bodies draw the modern element.
 */
public final class HudElements1122 {
    /** An element with the methods that draw it. */
    public enum Element {
        BOSS_HEALTH("renderBossHealth"),
        HEALTH("renderHealth", int.class, int.class),
        ARMOR("renderArmor", int.class, int.class),
        FOOD("renderFood", int.class, int.class),
        EXPERIENCE("renderExperience", int.class, int.class),
        TOOL_HIGHLIGHT("renderToolHighlight", ScaledResolution.class);

        private final String method;
        private final Class<?>[] parameters;

        Element(String method, Class<?>... parameters) {
            this.method = method;
            this.parameters = parameters;
        }

        private boolean in(Class<?> type) {
            return OwnMethods.declares(type, method, parameters) || this == TOOL_HIGHLIGHT && OwnMethods.declares(type, "renderToolHightlight", parameters);
        }
    }

    /** The layer in whose place the element is drawn. */
    private static final Map<Identifier, Element> LAYERS = Map.of(VanillaGuiLayers.BOSS_OVERLAY, Element.BOSS_HEALTH, VanillaGuiLayers.PLAYER_HEALTH,
            Element.HEALTH, VanillaGuiLayers.ARMOR_LEVEL, Element.ARMOR, VanillaGuiLayers.FOOD_LEVEL, Element.FOOD, VanillaGuiLayers.EXPERIENCE_BAR,
            Element.EXPERIENCE, VanillaGuiLayers.SELECTED_ITEM_NAME, Element.TOOL_HIGHLIGHT);
    /** The layers that are part of an element drawn already. */
    private static final Map<Identifier, Element> PARTS = Map.of(VanillaGuiLayers.EXPERIENCE_LEVEL, Element.EXPERIENCE, VanillaGuiLayers.SPECTATOR_TOOLTIP,
            Element.TOOL_HIGHLIGHT);
    private static final ClassValue<Set<Element>> OWN = new ClassValue<>() {
        @Override
        protected Set<Element> computeValue(Class<?> type) {
            Set<Element> out = EnumSet.noneOf(Element.class);
            for (Class<?> c = type; c != null && c != GuiIngameForge.class; c = c.getSuperclass()) {
                for (Element element : Element.values()) if (element.in(c)) out.add(element);
            }
            return out;
        }
    };
    /** HUDs that threw while drawing: the game draws its own elements again. */
    private static final Set<GuiIngame> FAILED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private HudElements1122() {
    }

    /** The elements a HUD class has methods of its own for. */
    static Set<Element> own(Class<?> hud) {
        return OWN.get(hud);
    }

    /** Draws a layer's element with the mod's HUD, if that has its own; whether it did, and the layer is to be left out. */
    static boolean replaces(GuiIngame hud, Identifier layer, GuiGraphicsExtractor graphics, boolean shown) {
        if (hud == GuiIngame.mcc$INSTANCE || !(hud instanceof GuiIngameForge forge)) return false;
        Element element = LAYERS.get(layer), part = PARTS.get(layer);
        if (element == null && part == null) return false;
        if (!own(hud.getClass()).contains(element != null ? element : part) || FAILED.contains(hud)) return false;
        if (element == null || !shown || !hasElement(element)) return true;
        Gui gui = Minecraft.getInstance().gui;
        int left = gui.leftHeight, right = gui.rightHeight, legacyLeft = GuiIngameForge.left_height, legacyRight = GuiIngameForge.right_height;
        RenderContext.beginGui(graphics);
        try {
            forge.mcc$draw(element, new ScaledResolution(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft()));
        } catch (RuntimeException | LinkageError e) {
            FAILED.add(hud);
            RenderErrors1122.report("drawing the HUD " + hud.getClass().getName() + " (the game's elements are shown instead from now on)", e);
        } finally {
            RenderContext.end();
            // the game's rows go on above the mod's, by the room those took (the two counts differ: an empty armour row has room only in the legacy one)
            gui.leftHeight = left + GuiIngameForge.left_height - legacyLeft;
            gui.rightHeight = right + GuiIngameForge.right_height - legacyRight;
        }
        return true;
    }

    /**
     * The status rows are those of a player looked through. Forge had no food row in any vehicle; the modern game shows it in a boat, so there a
     * mod's is asked too.
     */
    private static boolean hasElement(Element element) {
        Minecraft mc = Minecraft.getInstance();
        return switch (element) {
            case HEALTH, ARMOR -> mc.getCameraEntity() instanceof Player;
            case FOOD -> mc.getCameraEntity() instanceof Player && mc.player != null && !(mc.player.getVehicle() instanceof LivingEntity);
            default -> true;
        };
    }

    /** Whether the mod's HUD hides a crosshair the game shows. */
    static boolean hidesCrosshair(GuiIngame hud) {
        if (hud == null || hud == GuiIngame.mcc$INSTANCE || FAILED.contains(hud)) return false;
        try {
            return hud.mcc$hidesCrosshair();
        } catch (RuntimeException | LinkageError e) {
            FAILED.add(hud);
            RenderErrors1122.report("asking the HUD " + hud.getClass().getName() + " for the crosshair (the game's elements are shown instead from now on)", e);
            return false;
        }
    }

    // ------------------------------------------------------------------ the bodies of GuiIngameForge's methods

    private interface Drawing {
        void draw(Gui hud, GuiGraphicsExtractor graphics);
    }

    /** Draws a modern element at the rows' height as the mods left it, between the element's two events ({@code type} null: it has none). */
    private static void draw(ElementType type, Drawing drawing) {
        GuiGraphicsExtractor graphics = RenderContext.gui();
        Minecraft mc = Minecraft.getInstance();
        if (graphics == null || mc.gui == null || mc.player == null || mc.level == null || mc.gameMode == null) return;
        RenderGameOverlayEvent parent = new RenderGameOverlayEvent(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false),
                new ScaledResolution(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft()));
        if (type != null) {
            // handlers draw from the icon sheet without binding it, as Forge had done
            if (type != ElementType.BOSSHEALTH) bindIcons();
            if (ClientEvents1122.post(new RenderGameOverlayEvent.Pre(parent, type), "HUD")) return;
        }
        int left = mc.gui.leftHeight, right = mc.gui.rightHeight;
        mc.gui.leftHeight = GuiIngameForge.left_height;
        mc.gui.rightHeight = GuiIngameForge.right_height;
        try {
            drawing.draw(mc.gui, graphics);
        } finally {
            mc.gui.leftHeight = left;
            mc.gui.rightHeight = right;
        }
        if (type == null) return;
        ClientEvents1122.countRow(type);
        if (type != ElementType.BOSSHEALTH && type != ElementType.EXPERIENCE) bindIcons(); // the level number left the font bound
        ClientEvents1122.post(new RenderGameOverlayEvent.Post(parent, type), "HUD");
    }

    private static void bindIcons() {
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(legacyconnector.v1_12_2.net.minecraft.client.gui.Gui.ICONS);
    }

    private static final Map<String, java.lang.reflect.Method> METHODS = new java.util.concurrent.ConcurrentHashMap<>();

    /** One of the modern HUD's private methods. */
    private static void call(Gui hud, String method, Class<?>[] parameters, Object... args) {
        try {
            var m = METHODS.get(method);
            if (m == null) {
                m = Gui.class.getDeclaredMethod(method, parameters);
                m.setAccessible(true);
                METHODS.put(method, m);
            }
            m.invoke(hud, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The HUD has no " + method, e);
        }
    }

    private static final Class<?>[] GRAPHICS = {GuiGraphicsExtractor.class};

    public static void bossHealth() {
        draw(ElementType.BOSSHEALTH, (hud, graphics) -> hud.getBossOverlay().extractRenderState(graphics));
    }

    public static void health() {
        draw(ElementType.HEALTH, (hud, graphics) -> call(hud, "renderHealthLevel", GRAPHICS, graphics));
    }

    public static void armor() {
        draw(ElementType.ARMOR, (hud, graphics) -> call(hud, "renderArmorLevel", GRAPHICS, graphics));
    }

    public static void food() {
        draw(ElementType.FOOD, (hud, graphics) -> call(hud, "renderFoodLevel", GRAPHICS, graphics));
    }

    public static void experience() {
        draw(ElementType.EXPERIENCE, (hud, graphics) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!mc.gameMode.hasExperience()) return;
            call(hud, "renderExperienceBar", new Class<?>[] {GuiGraphicsExtractor.class, int.class}, graphics, graphics.guiWidth() / 2 - 91);
            call(hud, "renderExperienceLevel", new Class<?>[] {GuiGraphicsExtractor.class, net.minecraft.client.DeltaTracker.class}, graphics, mc.getDeltaTracker());
        });
    }

    /** The name of the chosen item, or what a spectator's menu says. */
    public static void toolHighlight() {
        draw(null, (hud, graphics) -> {
            if (Minecraft.getInstance().player.isSpectator()) hud.getSpectatorGui().extractAction(graphics);
            else hud.extractSelectedItemName(graphics, Math.max(hud.leftHeight, hud.rightHeight)); // above the rows, as the game's layer
        });
    }
}
