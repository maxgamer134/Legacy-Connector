package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192Widgets;

/** 1.13's widgets (numbered buttons and text fields, pressed by overriding {@code onClick}), list entries, mouse wheel and GUI drawing. Client only. */
public final class Gui1132 {
    private static final Map<Object, Integer> IDS = Collections.synchronizedMap(new WeakHashMap<>());

    private Gui1132() {}

    // ------------------------------------------------------------------ buttons and text fields

    /** A 1.13 button did nothing by itself: mods override its {@code onClick}. */
    public static Button.OnPress noPress() {
        return button -> {};
    }

    public static Button.CreateNarration narration(String text) {
        return Gui1192Widgets.narration(Gui1152.literal(text));
    }

    /** The width and height of a button made without a size. */
    public static int defaultWidth() {
        return 200;
    }

    /** The width of an option's button or slider that was given none. */
    public static int defaultOptionWidth() {
        return 150;
    }

    public static int defaultHeight() {
        return 20;
    }

    public static int id(Object widget) {
        return IDS.getOrDefault(widget, 0);
    }

    public static void setId(Object widget, int id) {
        IDS.put(widget, id);
    }

    /** {@code textField.setTextAcceptHandler((id, text) -> ...)}. */
    public static void setResponder(EditBox box, BiConsumer<Integer, String> responder) {
        box.setResponder(text -> responder.accept(id(box), text));
    }

    // ------------------------------------------------------------------ container screens

    /** 1.13 container screens read the player's inventory from their container; 1.14 takes it (for the title only). */
    public static Inventory inventory() {
        return Minecraft.getInstance().player.getInventory();
    }

    // ------------------------------------------------------------------ list entries: drawEntry(width, height, mouseX, mouseY, hovered, partialTicks)

    private static final Map<Object, int[]> ENTRY_AT = Collections.synchronizedMap(new WeakHashMap<>());

    /** Remembers where the entry is drawn (1.13 entries asked {@code getX()}/{@code getY()}), answers its width. */
    public static int entryWidth(Object entry, int width, int left, int top) {
        ENTRY_AT.put(entry, new int[] {left, top});
        return width;
    }

    public static int entryX(Object entry) {
        int[] at = ENTRY_AT.get(entry);
        return at == null ? 0 : at[0];
    }

    public static int entryY(Object entry) {
        int[] at = ENTRY_AT.get(entry);
        return at == null ? 0 : at[1];
    }

    /** {@code gui.drawTexturedModalRect(x, y, u, v, width, height)} at a fractional place (func_175174_a): drawn at the whole pixel. */
    public static void blitAt(Object gui, float x, float y, int u, int v, int width, int height) {
        org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152.blit(gui, (int) x, (int) y, u, v, width, height);
    }

    // ------------------------------------------------------------------ input

    public static double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
    }

    public static double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
    }

    public static double noScroll() {
        return 0.0;
    }

    public static long window() {
        return Minecraft.getInstance().getWindow().getWindow();
    }

    // ------------------------------------------------------------------ drawing

    public static float zLevel(Object gui) {
        return Gui1192.getBlitOffset(gui);
    }

    public static void setZLevel(Object gui, float z) {
        Gui1192.setBlitOffset(gui, (int) z);
    }

    /** {@code drawModalRectWithCustomSizedTexture(x, y, u, v, width, height, textureWidth, textureHeight)}. */
    public static void blit(int x, int y, float u, float v, int width, int height, float textureWidth, float textureHeight) {
        Gui1192.blit(Gui1152.pose(), x, y, u, v, width, height, (int) textureWidth, (int) textureHeight);
    }

    /** {@code drawScaledCustomSizeModalRect(x, y, u, v, uWidth, vHeight, width, height, textureWidth, textureHeight)}. */
    public static void blitScaled(int x, int y, float u, float v, int uWidth, int vHeight, int width, int height, float textureWidth, float textureHeight) {
        Gui1192.blit(Gui1152.pose(), x, y, width, height, u, v, uWidth, vHeight, (int) textureWidth, (int) textureHeight);
    }

    public static Component noTitle() {
        return Component.empty();
    }
}
