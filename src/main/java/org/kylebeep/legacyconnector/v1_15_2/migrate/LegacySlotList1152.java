package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.Tesselator;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.util.Mth;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyListDirt1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MenuDirt1192;

/**
 * The scrolled list of numbered rows of 1.13.2 to 1.15.2 ({@code GuiSlot}, {@code SlotGui}; gone in 1.16): a mod says how many rows there are and draws and
 * selects a row by its number. Members have the 1.14 and 1.15 names; {@code forward/1.13.2/member-names-hand.tsv} gives the 1.13 ids those. Client only.
 */
public abstract class LegacySlotList1152 extends AbstractContainerEventHandler implements Renderable, NarratableEntry {
    protected static final int NO_DRAG = -1;
    protected static final int DRAG_OUTSIDE = -2;

    public final Minecraft minecraft;
    public int width;
    public int height;
    public int y0;
    public int y1;
    public int x1;
    public int x0;
    public final int itemHeight;
    public boolean centerListVertically = true;
    public int yDrag = DRAG_OUTSIDE;
    public double yo;
    public boolean renderSelection = true;
    public boolean renderHeader;
    public int headerHeight;
    public boolean scrolling;
    public boolean visible = true;
    /** 1.13's selected row, which 1.14 left to the mods. */
    public int field_148168_r = -1;

    public LegacySlotList1152(Minecraft minecraft, int width, int height, int y0, int y1, int itemHeight) {
        this.minecraft = minecraft;
        this.width = width;
        this.height = height;
        this.y0 = y0;
        this.y1 = y1;
        this.itemHeight = itemHeight;
        this.x0 = 0;
        this.x1 = width;
    }

    // ------------------------------------------------------------------ what a mod says of its rows

    public abstract int getItemCount();

    public abstract boolean isSelectedItem(int index);

    public abstract void renderBackground();

    public abstract void renderItem(int index, int x, int y, int rowHeight, int mouseX, int mouseY, float partialTick);

    public boolean selectItem(int index, int button, double mouseX, double mouseY) {
        return true;
    }

    public void updateItemPosition(int index, int x, int y, float partialTick) {}

    public void renderHeader(int x, int y, Tesselator tesselator) {}

    public void clickedHeader(int x, int y) {}

    public void renderDecorations(int mouseX, int mouseY) {}

    public void moveSelection(int by) {}

    // ------------------------------------------------------------------ size and scrolling

    public void updateSize(int width, int height, int y0, int y1) {
        this.width = width;
        this.height = height;
        this.y0 = y0;
        this.y1 = y1;
        this.x0 = 0;
        this.x1 = width;
    }

    public void setLeftPos(int left) {
        this.x0 = left;
        this.x1 = left + this.width;
    }

    public void setRenderSelection(boolean render) {
        this.renderSelection = render;
    }

    public void setRenderHeader(boolean render, int height) {
        this.renderHeader = render;
        this.headerHeight = render ? height : 0;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public boolean isVisible() {
        return this.visible;
    }

    @Override
    public List<? extends GuiEventListener> children() {
        return Collections.emptyList();
    }

    public int getRowWidth() {
        return 220;
    }

    public int getScrollbarPosition() {
        return this.width / 2 + 124;
    }

    public int getItemHeight() {
        return this.itemHeight;
    }

    public int getMaxPosition() {
        return this.getItemCount() * this.itemHeight + this.headerHeight;
    }

    public int getMaxScroll() {
        return Math.max(0, this.getMaxPosition() - (this.y1 - this.y0 - 4));
    }

    public void centerScrollOn(int index) {
        this.yo = index * this.itemHeight + this.itemHeight / 2 - (this.y1 - this.y0) / 2;
        this.capYPosition();
    }

    public int getScroll() {
        return (int) this.yo;
    }

    public int getScrollBottom() {
        return (int) this.yo - this.height - this.headerHeight;
    }

    public void scroll(int by) {
        this.yo += by;
        this.capYPosition();
        this.yDrag = DRAG_OUTSIDE;
    }

    public void capYPosition() {
        this.yo = Mth.clamp(this.yo, 0.0, this.getMaxScroll());
    }

    public boolean isMouseInList(double mouseX, double mouseY) {
        return mouseY >= this.y0 && mouseY <= this.y1 && mouseX >= this.x0 && mouseX <= this.x1;
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return this.isMouseInList(mouseX, mouseY);
    }

    public int getItemAtPosition(double mouseX, double mouseY) {
        int left = this.x0 + this.width / 2 - this.getRowWidth() / 2;
        int right = left + this.getRowWidth();
        int at = Mth.floor(mouseY - this.y0) - this.headerHeight + (int) this.yo - 4;
        int index = at / this.itemHeight;
        return mouseX < this.getScrollbarPosition() && mouseX >= left && mouseX <= right && index >= 0 && at >= 0 && index < this.getItemCount() ? index : -1;
    }

    // ------------------------------------------------------------------ input

    public void updateScrollingState(double mouseX, double mouseY, int button) {
        this.scrolling = button == 0 && mouseX >= this.getScrollbarPosition() && mouseX < this.getScrollbarPosition() + 6;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.updateScrollingState(mouseX, mouseY, button);
        if (!this.isVisible() || !this.isMouseInList(mouseX, mouseY)) return false;
        int index = this.getItemAtPosition(mouseX, mouseY);
        if (index == -1 && button == 0) {
            this.clickedHeader((int) (mouseX - (this.x0 + this.width / 2 - this.getRowWidth() / 2)), (int) (mouseY - this.y0) + (int) this.yo - 4);
            return true;
        }
        if (index != -1 && this.selectItem(index, button, mouseX, mouseY)) {
            if (this.children().size() > index) this.setFocused(this.children().get(index));
            this.setDragging(true);
            this.field_148168_r = index;
            return true;
        }
        return this.scrolling;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.getFocused() != null) this.getFocused().mouseReleased(mouseX, mouseY, button);
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (super.mouseDragged(mouseX, mouseY, button, dragX, dragY)) return true;
        if (!this.isVisible() || button != 0 || !this.scrolling) return false;
        if (mouseY < this.y0) {
            this.yo = 0.0;
        } else if (mouseY > this.y1) {
            this.yo = this.getMaxScroll();
        } else {
            double perPixel = this.getMaxScroll();
            if (perPixel < 1.0) perPixel = 1.0;
            perPixel /= this.y1 - this.y0 - this.barHeight();
            this.yo += dragY * Math.max(1.0, perPixel);
            this.capYPosition();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!this.isVisible()) return false;
        this.yo -= scrollY * this.itemHeight / 2.0;
        this.capYPosition();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (!this.isVisible()) return false;
        if (super.keyPressed(key, scan, modifiers)) return true;
        if (key == 264 || key == 265) { // down, up
            this.moveSelection(key == 264 ? 1 : -1);
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char typed, int modifiers) {
        return this.isVisible() && super.charTyped(typed, modifiers);
    }

    // ------------------------------------------------------------------ drawing

    private int barHeight() {
        int shown = this.y1 - this.y0;
        return Mth.clamp(shown * shown / Math.max(1, this.getMaxPosition()), 32, Math.max(32, shown - 8));
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.render(mouseX, mouseY, partialTick);
    }

    public void render(int mouseX, int mouseY, float partialTick) {
        if (!this.visible) return;
        GuiGraphicsExtractor g = Gui1152.graphics();
        if (g == null) return;
        this.renderBackground();
        int bar = this.getScrollbarPosition();
        this.capYPosition();
        LegacyListDirt1201.drawBehind(g, LegacyListDirt1201.HOLES, LegacyListDirt1201.behind(LegacyListDirt1201.HOLES, this.x0, this.y0, this.x1, this.y1, (int) this.yo),
                MenuDirt1192.GAME);
        int x = this.x0 + this.width / 2 - this.getRowWidth() / 2 + 2;
        int y = this.y0 + 4 - (int) this.yo;
        if (this.renderHeader) this.renderHeader(x, y, Tesselator.getInstance());
        this.renderList(x, y, mouseX, mouseY, partialTick);
        g.flush();
        RenderSystem.disableDepthTest();
        this.renderHoleBackground(0, this.y0, 255, 255);
        this.renderHoleBackground(this.y1, this.height, 255, 255);
        LegacyListDirt1201.drawShades(g, this.x0, this.y0, this.x1, this.y1);
        int max = this.getMaxScroll();
        if (max > 0) {
            int size = this.barHeight();
            int top = Math.max(this.y0, (int) this.yo * (this.y1 - this.y0 - size) / max + this.y0);
            g.fill(bar, this.y0, bar + 6, this.y1, 0xFF000000);
            g.fill(bar, top, bar + 6, top + size, 0xFF808080);
            g.fill(bar, top, bar + 5, top + size - 1, 0xFFC0C0C0);
        }
        this.renderDecorations(mouseX, mouseY);
        g.flush();
    }

    public void renderList(int x, int y, int mouseX, int mouseY, float partialTick) {
        GuiGraphicsExtractor g = Gui1152.graphics();
        for (int i = 0; i < this.getItemCount(); i++) {
            int rowY = y + i * this.itemHeight + this.headerHeight;
            int inner = this.itemHeight - 4;
            if (rowY > this.y1 || rowY + inner < this.y0) this.updateItemPosition(i, x, rowY, partialTick);
            if (g != null && this.renderSelection && this.isSelectedItem(i)) {
                int left = this.x0 + this.width / 2 - this.getRowWidth() / 2;
                int right = this.x0 + this.width / 2 + this.getRowWidth() / 2;
                g.fill(left, rowY - 2, right, rowY + inner + 2, this.isFocused() ? 0xFFFFFFFF : 0xFF808080);
                g.fill(left + 1, rowY - 1, right - 1, rowY + inner + 1, 0xFF000000);
                g.flush();
            }
            this.renderItem(i, x, rowY, inner, mouseX, mouseY, partialTick);
        }
    }

    public void renderHoleBackground(int from, int to, int alphaFrom, int alphaTo) {
        GuiGraphicsExtractor g = Gui1152.graphics();
        if (g != null) LegacyListDirt1201.drawHole(g, this.x0, this.width, from, to, alphaFrom, alphaTo);
    }

    @Override
    public NarrationPriority narrationPriority() {
        return NarrationPriority.NONE;
    }

    @Override
    public void updateNarration(NarrationElementOutput output) {}
}
