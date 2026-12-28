package org.kylebeep.legacyconnector.v1_16_5.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_16_5.client.TooltipStyle1165;
import org.joml.Matrix4f;

/**
 * Forge 36's {@code GuiUtils} drawing helpers (Forge 41 moved what was left to {@code ScreenUtils} with a {@code GuiGraphicsExtractor}): textured rectangles of
 * the texture last bound (a 256 x 256 texture, as Forge assumed), the bordered box and the hovering text. Rows: {@code forward/1.16.5/mc-calls.tsv}.
 */
public final class Gui1165 {
    private Gui1165() {}

    /** {@code drawTexturedModalRect(x, y, u, v, width, height, z)} at the current model-view matrix. */
    public static void drawTexturedModalRect(int x, int y, int u, int v, int width, int height, float zLevel) {
        drawTexturedModalRect(new PoseStack(), x, y, u, v, width, height, zLevel);
    }

    public static void drawTexturedModalRect(PoseStack pose, int x, int y, int u, int v, int width, int height, float zLevel) {
        if (width <= 0 || height <= 0) return;
        final float scale = 1.0F / 256.0F;
        Matrix4f m = pose.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(m, x, y + height, zLevel).setUv(u * scale, (v + height) * scale);
        b.addVertex(m, x + width, y + height, zLevel).setUv((u + width) * scale, (v + height) * scale);
        b.addVertex(m, x + width, y, zLevel).setUv((u + width) * scale, v * scale);
        b.addVertex(m, x, y, zLevel).setUv(u * scale, v * scale);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** {@code drawContinuousTexturedBox(texture, x, y, u, v, width, height, textureWidth, textureHeight, top, bottom, left, right, z)}. */
    public static void drawContinuousTexturedBox(Identifier res, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight,
            int topBorder, int bottomBorder, int leftBorder, int rightBorder, float zLevel) {
        drawContinuousTexturedBox(new PoseStack(), res, x, y, u, v, width, height, textureWidth, textureHeight, topBorder, bottomBorder, leftBorder, rightBorder,
                zLevel);
    }

    public static void drawContinuousTexturedBox(PoseStack pose, Identifier res, int x, int y, int u, int v, int width, int height, int textureWidth,
            int textureHeight, int topBorder, int bottomBorder, int leftBorder, int rightBorder, float zLevel) {
        RenderSystem.setShaderTexture(0, res);
        drawContinuousTexturedBox(pose, x, y, u, v, width, height, textureWidth, textureHeight, topBorder, bottomBorder, leftBorder, rightBorder, zLevel);
    }

    public static void drawContinuousTexturedBox(int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight, int topBorder,
            int bottomBorder, int leftBorder, int rightBorder, float zLevel) {
        drawContinuousTexturedBox(new PoseStack(), x, y, u, v, width, height, textureWidth, textureHeight, topBorder, bottomBorder, leftBorder, rightBorder, zLevel);
    }

    /** The forms with one width for all four borders. */
    public static void drawContinuousTexturedBox(Identifier res, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight,
            int border, float zLevel) {
        drawContinuousTexturedBox(res, x, y, u, v, width, height, textureWidth, textureHeight, border, border, border, border, zLevel);
    }

    public static void drawContinuousTexturedBox(int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight,
            int border, float zLevel) {
        drawContinuousTexturedBox(x, y, u, v, width, height, textureWidth, textureHeight, border, border, border, border, zLevel);
    }

    public static void drawContinuousTexturedBox(PoseStack pose, Identifier res, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight,
            int border, float zLevel) {
        drawContinuousTexturedBox(pose, res, x, y, u, v, width, height, textureWidth, textureHeight, border, border, border, border, zLevel);
    }

    public static void drawContinuousTexturedBox(PoseStack pose, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight,
            int border, float zLevel) {
        drawContinuousTexturedBox(pose, x, y, u, v, width, height, textureWidth, textureHeight, border, border, border, border, zLevel);
    }

    /**
     * 1.16's protected {@code Screen.addButton(widget)} for a mod's {@code @Invoker} of it (a button on the inventory): as that method did, into the lists
     * of what is drawn and of what is clicked. {@code addRenderableWidget} is protected and cannot be called from here.
     */
    @SuppressWarnings("unchecked")
    public static net.minecraft.client.gui.components.AbstractWidget addButton(net.minecraft.client.gui.screens.Screen screen,
            net.minecraft.client.gui.components.AbstractWidget widget) {
        screen.renderables.add(widget);
        ((List<net.minecraft.client.gui.components.events.GuiEventListener>) screen.children()).add(widget);
        return widget;
    }

    /**
     * 1.16's {@code Screen.addWidget(listener)} took any listener (a group of radio buttons, a panel), which then got the clicks and keys. 1.17 bounded the
     * type by {@code NarratableEntry} and casts to it, so the same call failed with a ClassCastException as the screen opened: a listener with nothing to
     * narrate goes into the list of listeners alone.
     */
    @SuppressWarnings("unchecked")
    public static net.minecraft.client.gui.components.events.GuiEventListener addWidget(net.minecraft.client.gui.screens.Screen screen,
            net.minecraft.client.gui.components.events.GuiEventListener listener) {
        ((List<net.minecraft.client.gui.components.events.GuiEventListener>) screen.children()).add(listener);
        if (listener instanceof net.minecraft.client.gui.narration.NarratableEntry narratable) screen.narratables.add(narratable);
        return listener;
    }

    /** Forge's bordered box: the four corners, the borders and the filler repeated over the inside, from the texture last bound. */
    public static void drawContinuousTexturedBox(PoseStack pose, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight,
            int topBorder, int bottomBorder, int leftBorder, int rightBorder, float zLevel) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int fillerWidth = textureWidth - leftBorder - rightBorder;
        int fillerHeight = textureHeight - topBorder - bottomBorder;
        int canvasWidth = width - leftBorder - rightBorder;
        int canvasHeight = height - topBorder - bottomBorder;
        if (fillerWidth <= 0 || fillerHeight <= 0) return;
        int xPasses = canvasWidth / fillerWidth;
        int remainderWidth = canvasWidth % fillerWidth;
        int yPasses = canvasHeight / fillerHeight;
        int remainderHeight = canvasHeight % fillerHeight;
        drawTexturedModalRect(pose, x, y, u, v, leftBorder, topBorder, zLevel);
        drawTexturedModalRect(pose, x + leftBorder + canvasWidth, y, u + leftBorder + fillerWidth, v, rightBorder, topBorder, zLevel);
        drawTexturedModalRect(pose, x, y + topBorder + canvasHeight, u, v + topBorder + fillerHeight, leftBorder, bottomBorder, zLevel);
        drawTexturedModalRect(pose, x + leftBorder + canvasWidth, y + topBorder + canvasHeight, u + leftBorder + fillerWidth, v + topBorder + fillerHeight,
                rightBorder, bottomBorder, zLevel);
        for (int i = 0; i < xPasses + (remainderWidth > 0 ? 1 : 0); i++) {
            int w = i == xPasses ? remainderWidth : fillerWidth;
            drawTexturedModalRect(pose, x + leftBorder + i * fillerWidth, y, u + leftBorder, v, w, topBorder, zLevel);
            drawTexturedModalRect(pose, x + leftBorder + i * fillerWidth, y + topBorder + canvasHeight, u + leftBorder, v + topBorder + fillerHeight, w,
                    bottomBorder, zLevel);
            for (int j = 0; j < yPasses + (remainderHeight > 0 ? 1 : 0); j++) {
                drawTexturedModalRect(pose, x + leftBorder + i * fillerWidth, y + topBorder + j * fillerHeight, u + leftBorder, v + topBorder, w,
                        j == yPasses ? remainderHeight : fillerHeight, zLevel);
            }
        }
        for (int j = 0; j < yPasses + (remainderHeight > 0 ? 1 : 0); j++) {
            int h = j == yPasses ? remainderHeight : fillerHeight;
            drawTexturedModalRect(pose, x, y + topBorder + j * fillerHeight, u, v + topBorder, leftBorder, h, zLevel);
            drawTexturedModalRect(pose, x + leftBorder + canvasWidth, y + topBorder + j * fillerHeight, u + leftBorder + fillerWidth, v + topBorder, rightBorder, h,
                    zLevel);
        }
    }

    /**
     * {@code drawHoveringText(pose, lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, background, borderStart, borderEnd, font)}: the
     * vanilla tooltip, with the call's maximum width and colours as the starting values of NeoForge's tooltip events ({@link TooltipStyle1165}), which
     * listeners may still change as Forge 36's could.
     */
    @SuppressWarnings("rawtypes")
    public static void drawHoveringText(PoseStack pose, List lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth,
            int backgroundColor, int borderColorStart, int borderColorEnd, Font font) {
        drawHoveringText(ItemStack.EMPTY, pose, lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, backgroundColor, borderColorStart,
                borderColorEnd, font);
    }

    /** {@code drawHoveringText(stack, pose, lines, ...)}: as above, for the stack (tooltip events see it). */
    @SuppressWarnings("rawtypes")
    public static void drawHoveringText(ItemStack stack, PoseStack pose, List lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth,
            int backgroundColor, int borderColorStart, int borderColorEnd, Font font) {
        TooltipStyle1165.drawing(new TooltipStyle1165.Drawing(maxTextWidth, true, backgroundColor, borderColorStart, borderColorEnd),
                () -> draw(stack, pose, lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, font));
    }

    /** {@code drawHoveringText(stack, pose, lines, ..., maxTextWidth, font)}: the call's maximum width; the colours are the event's (Forge 36's defaults were vanilla's). */
    @SuppressWarnings("rawtypes")
    public static void drawHoveringText(ItemStack stack, PoseStack pose, List lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth,
            Font font) {
        TooltipStyle1165.drawing(new TooltipStyle1165.Drawing(maxTextWidth, false, 0, 0, 0), () -> draw(stack, pose, lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, font));
    }

    /** The vanilla tooltip at the pose the caller drew with (it wraps and keeps itself on screen); inside the size the caller names when that is not the window's. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void draw(ItemStack stack, PoseStack pose, List lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth, Font font) {
        if (lines == null || lines.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(mc, mc.renderBuffers().bufferSource());
        g.pose().last().pose().mul(pose.last().pose());
        if (org.kylebeep.legacyconnector.client.HoveringBox.ownSize(g, screenWidth, screenHeight)) {
            org.kylebeep.legacyconnector.client.HoveringBox.draw(g, font, (List<? extends FormattedText>) lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth);
        } else g.renderComponentTooltip(font, (List<? extends FormattedText>) lines, mouseX, mouseY, stack == null ? ItemStack.EMPTY : stack);
        g.flush();
    }
}
