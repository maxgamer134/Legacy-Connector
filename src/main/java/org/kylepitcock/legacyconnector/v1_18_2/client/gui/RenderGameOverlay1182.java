package org.kylepitcock.legacyconnector.v1_18_2.client.gui;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Forge 1.18.2's {@code RenderGameOverlayEvent} family (Forge 43 split it into {@code RenderGuiEvent}, {@code RenderGuiOverlayEvent} and
 * {@code CustomizeGuiOverlayEvent}): the loader renames the classes to these, and {@link GuiEvents1182} posts them on the game bus from NeoForge's
 * GUI events.
 */
public class RenderGameOverlay1182 extends Event {
    public enum ElementType {
        ALL, LAYER, BOSSINFO, TEXT, CHAT, PLAYER_LIST, DEBUG,
        // Forge 36 and 37 (1.16, 1.17): one event pair per vanilla HUD element, posted around the matching GUI layers (GuiEvents1182)
        HELMET, PORTAL, CROSSHAIRS, BOSSHEALTH, ARMOR, HEALTH, FOOD, AIR, HOTBAR, EXPERIENCE, HEALTHMOUNT, JUMPBAR, POTION_ICONS, SUBTITLES, FPS_GRAPH,
        VIGNETTE
    }

    private final PoseStack poseStack;
    private final float partialTicks;
    private final Window window;
    private final ElementType type;

    public RenderGameOverlay1182(PoseStack poseStack, float partialTicks, Window window) {
        this(poseStack, partialTicks, window, null);
    }

    protected RenderGameOverlay1182(PoseStack poseStack, float partialTicks, Window window, ElementType type) {
        this.poseStack = poseStack;
        this.partialTicks = partialTicks;
        this.window = window;
        this.type = type;
    }

    public PoseStack getMatrixStack() {
        return poseStack;
    }

    public float getPartialTicks() {
        return partialTicks;
    }

    public Window getWindow() {
        return window;
    }

    public ElementType getType() {
        return type;
    }

    public boolean isCancelable() {
        return this instanceof ICancellableEvent;
    }

    // Forge's Event had isCanceled/setCanceled itself, so mods call them on the base class and on Post (rendering and client, session mc1165-render,
    // round 3). A non-cancellable event is never cancelled, and cancelling it throws as Forge's Event did; Pre keeps NeoForge's flag.

    public boolean isCanceled() {
        return false;
    }

    public void setCanceled(boolean cancel) {
        throw new UnsupportedOperationException("Attempted to call Event#setCanceled() on a non-cancelable event of type: " + getClass().getName());
    }

    public static class Pre extends RenderGameOverlay1182 implements ICancellableEvent {
        public Pre(PoseStack poseStack, float partialTicks, Window window, ElementType type) {
            super(poseStack, partialTicks, window, type);
        }

        /** Forge 36's {@code Pre(matrixStack, parent, type)}: the partial ticks and window of the parent event. */
        public Pre(PoseStack poseStack, RenderGameOverlay1182 parent, ElementType type) {
            this(poseStack, parent.getPartialTicks(), parent.getWindow(), type);
        }

        @Override
        public boolean isCanceled() {
            return ICancellableEvent.super.isCanceled();
        }

        @Override
        public void setCanceled(boolean cancel) {
            ICancellableEvent.super.setCanceled(cancel);
        }
    }

    public static class Post extends RenderGameOverlay1182 {
        public Post(PoseStack poseStack, float partialTicks, Window window, ElementType type) {
            super(poseStack, partialTicks, window, type);
        }

        /** Forge 36's {@code Post(matrixStack, parent, type)}: the partial ticks and window of the parent event. */
        public Post(PoseStack poseStack, RenderGameOverlay1182 parent, ElementType type) {
            this(poseStack, parent.getPartialTicks(), parent.getWindow(), type);
        }
    }

    public static class PreLayer extends Pre {
        private final IIngameOverlay1182 overlay;

        public PreLayer(PoseStack poseStack, float partialTicks, Window window, IIngameOverlay1182 overlay) {
            super(poseStack, partialTicks, window, ElementType.LAYER);
            this.overlay = overlay;
        }

        public IIngameOverlay1182 getOverlay() {
            return overlay;
        }
    }

    public static class PostLayer extends Post {
        private final IIngameOverlay1182 overlay;

        public PostLayer(PoseStack poseStack, float partialTicks, Window window, IIngameOverlay1182 overlay) {
            super(poseStack, partialTicks, window, ElementType.LAYER);
            this.overlay = overlay;
        }

        public IIngameOverlay1182 getOverlay() {
            return overlay;
        }
    }

    /** The HUD text lists (the debug screen's when it is open, otherwise lines mods add, which the layer draws as Forge 40 did). */
    public static class Text extends Pre {
        private final ArrayList<String> left;
        private final ArrayList<String> right;

        public Text(PoseStack poseStack, float partialTicks, Window window, ArrayList<String> left, ArrayList<String> right) {
            super(poseStack, partialTicks, window, ElementType.TEXT);
            this.left = left;
            this.right = right;
        }

        public ArrayList<String> getLeft() {
            return left;
        }

        public ArrayList<String> getRight() {
            return right;
        }
    }

    public static class Chat extends Pre {
        private int posX;
        private int posY;

        public Chat(PoseStack poseStack, float partialTicks, Window window, int posX, int posY) {
            super(poseStack, partialTicks, window, ElementType.CHAT);
            this.posX = posX;
            this.posY = posY;
        }

        public int getPosX() {
            return posX;
        }

        public void setPosX(int posX) {
            this.posX = posX;
        }

        public int getPosY() {
            return posY;
        }

        public void setPosY(int posY) {
            this.posY = posY;
        }
    }

    public static class BossInfo extends Pre {
        private final LerpingBossEvent bossInfo;
        private final int x;
        private final int y;
        private int increment;

        public BossInfo(PoseStack poseStack, float partialTicks, Window window, LerpingBossEvent bossInfo, int x, int y, int increment) {
            super(poseStack, partialTicks, window, ElementType.BOSSINFO);
            this.bossInfo = bossInfo;
            this.x = x;
            this.y = y;
            this.increment = increment;
        }

        public LerpingBossEvent getBossEvent() {
            return bossInfo;
        }

        /** Forge 36's name of {@link #getBossEvent()}. */
        public LerpingBossEvent getBossInfo() {
            return bossInfo;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getIncrement() {
            return increment;
        }

        public void setIncrement(int increment) {
            this.increment = increment;
        }
    }
}
