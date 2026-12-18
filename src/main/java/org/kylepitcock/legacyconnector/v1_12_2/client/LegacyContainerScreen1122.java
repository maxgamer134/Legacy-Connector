package org.kylepitcock.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.kylepitcock.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import org.kylepitcock.legacyconnector.v1_12_2.gui.LegacySlot1122;
import org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext;
import org.kylepitcock.legacyconnector.v1_7_10.client.ScreenGuard;

/**
 * Hosts a 1.12.2 {@link GuiContainer}. The legacy {@code drawScreen} runs first and its base calls back into the modern container
 * rendering ({@link #mcc$renderContainer}), which draws the legacy background (and buttons), the slots and items, the legacy foreground and
 * the carried stack. Clicking and dragging slots is modern; screens that handle keys themselves get every key through their keyTyped.
 */
public class LegacyContainerScreen1122 extends AbstractContainerScreen<LegacyMenu1122> implements GuiContainer.Host {
    private final GuiContainer legacy;
    private final boolean customKeys;
    private final KeyRouter1122 keys = new KeyRouter1122();
    private boolean failed;
    private GuiGraphics graphics;
    /** The GUI overrides drawSlot: slots are drawn through it, as 1.12's drawScreen drew them. */
    private final boolean customSlotDraw;
    private boolean slotDrawFailed;
    private GuiGraphics slotGraphics;
    private net.minecraft.world.inventory.Slot drawingSlot;

    public LegacyContainerScreen1122(LegacyMenu1122 menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.legacy = menu.clientGui() instanceof GuiContainer gc ? gc : null;
        this.customKeys = legacy != null && (LegacyMenu1122.overrides(legacy, "keyTyped", char.class, int.class)
                || LegacyMenu1122.overrides(legacy, "handleKeyboardInput"));
        this.customSlotDraw = legacy != null && LegacyMenu1122.overrides(legacy, "drawSlot", legacyconnector.v1_12_2.net.minecraft.inventory.Slot.class);
        if (legacy != null) legacy.mcc$attach(this);
    }

    public GuiContainer legacy() {
        return legacy;
    }

    private void guard(Runnable code) {
        if (!failed) failed = !ScreenGuard.run(this, code);
    }

    @Override
    protected void init() {
        if (legacy != null) {
            imageWidth = legacy.mcc$xSize();
            imageHeight = legacy.mcc$ySize();
        }
        super.init();
        if (legacy != null) {
            failed = false;
            guard(() -> {
                legacy.setWorldAndResolution(Minecraft.getMinecraft(), width, height);
                // a mod's initGui may change the size: follow it
                imageWidth = legacy.mcc$xSize();
                imageHeight = legacy.mcc$ySize();
                leftPos = (width - imageWidth) / 2;
                topPos = (height - imageHeight) / 2;
                legacy.mcc$setOrigin(leftPos, topPos);
            });
        }
    }

    private void syncSlots() {
        for (var slot : menu.slots) if (slot instanceof LegacySlot1122 ls) ls.syncPosition();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        syncSlots();
        if (legacy == null || failed) {
            super.render(graphics, mouseX, mouseY, partialTick);
            return;
        }
        java.util.List<legacyconnector.v1_12_2.net.minecraft.inventory.Slot> dragged = new java.util.ArrayList<>();
        for (var slot : quickCraftSlots) if (slot instanceof LegacySlot1122 ls) dragged.add(ls.legacy());
        legacy.mcc$setDragSplitting(isQuickCrafting, dragged);
        this.graphics = graphics;
        RenderContext.beginGui(graphics);
        try {
            guard(() -> {
                if (ScreenEvents1122.drawPre(legacy, mouseX, mouseY, partialTick)) {
                    legacy.drawScreen(mouseX, mouseY, partialTick);
                    ScreenEvents1122.drawPost(legacy, mouseX, mouseY, partialTick);
                }
            });
        } finally {
            RenderContext.end();
            this.graphics = null;
        }
    }

    @Override
    public void mcc$renderContainer(int mouseX, int mouseY, float partialTicks) {
        if (graphics != null) super.render(graphics, mouseX, mouseY, partialTicks);
    }

    @Override
    public void mcc$renderTooltip(int mouseX, int mouseY) {
        if (graphics != null) renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.inventory.Slot mcc$hoveredSlot() {
        return hoveredSlot instanceof LegacySlot1122 ls ? ls.legacy() : null;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // legacy drawScreen draws its own darkening (drawDefaultBackground); only the container background layer is drawn here
        if (legacy == null) super.renderBackground(graphics, mouseX, mouseY, partialTick);
        else renderBg(graphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        if (legacy == null || failed) return;
        RenderContext.beginGui(graphics);
        try {
            guard(() -> legacy.mcc$drawBackground(partialTick, mouseX, mouseY));
        } finally {
            RenderContext.end();
        }
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (!customSlotDraw || slotDrawFailed || failed || drawingSlot != null || !(slot instanceof LegacySlot1122 ls)) {
            super.renderSlot(graphics, slot);
            return;
        }
        drawingSlot = slot;
        slotGraphics = graphics;
        legacy.mcc$modernSlotDrawer = this::renderModernSlot;
        RenderContext.beginGui(graphics);
        try {
            legacy.mcc$drawSlot(ls.legacy());
        } catch (RuntimeException | LinkageError e) {
            slotDrawFailed = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("Slot drawing of the legacy GUI {} failed; drawing slots the modern way", legacy.getClass().getName(), e);
        } finally {
            RenderContext.end();
            legacy.mcc$modernSlotDrawer = null;
            drawingSlot = null;
            slotGraphics = null;
            ls.syncPosition();
        }
    }

    /** The base drawSlot, called from a GUI's override: the modern drawing of that slot (or of another slot the GUI passes). */
    private void renderModernSlot(legacyconnector.v1_12_2.net.minecraft.inventory.Slot legacySlot) {
        net.minecraft.world.inventory.Slot target = drawingSlot;
        if (target == null || !(target instanceof LegacySlot1122 ls && ls.legacy() == legacySlot)) {
            target = null;
            for (var s : menu.slots) if (s instanceof LegacySlot1122 ls && ls.legacy() == legacySlot) { target = s; break; }
        }
        if (target == null || slotGraphics == null) return;
        var saved = drawingSlot;
        // a GUI may move the slot for this one draw (drawn scaled about its own corner, at 0,0): draw it where the slot is now
        if (target instanceof LegacySlot1122 ls) ls.syncPosition();
        try {
            super.renderSlot(slotGraphics, target);
        } finally {
            drawingSlot = saved;
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (legacy == null || failed) return;
        RenderContext.beginGui(graphics);
        try {
            guard(() -> legacy.mcc$drawForeground(mouseX, mouseY));
        } finally {
            RenderContext.end();
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        syncSlots();
        if (legacy != null && !failed) {
            keys.flush(legacy);
            boolean[] onButton = {false};
            guard(() -> {
                // a plain hit test, never mousePressed: the legacy mouseClicked below calls that itself, and buttons act in it (Techguns'
                // inventory toggles send their packet from mousePressed; asked twice per click, safe mode and the rest toggled back at once)
                for (GuiButton b : legacy.mcc$buttons()) {
                    if (b.enabled && b.visible && x >= b.x && y >= b.y && x < b.x + b.width && y < b.y + b.height) onButton[0] = true;
                }
                legacy.mcc$mouseClicked((int) x, (int) y, button);
            });
            if (onButton[0]) return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        syncSlots();
        if (legacy != null) guard(() -> legacy.mcc$mouseReleased((int) x, (int) y, button));
        return super.mouseReleased(x, y, button);
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (legacy != null) guard(() -> legacy.mcc$mouseMoved((int) x, (int) y));
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        syncSlots();
        if (legacy != null) guard(() -> legacy.mcc$mouseDragged((int) x, (int) y));
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (legacy != null) guard(() -> legacy.mcc$mouseScrolled((int) x, (int) y, scrollY));
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    /** Screens with their own key handling see every key (their base keyTyped closes on Escape or the inventory key, as 1.12's did). */
    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (customKeys && !failed) {
            guard(() -> keys.keyPressed(legacy, key, modifiers));
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (customKeys && !failed) guard(() -> keys.keyReleased(legacy, key));
        return super.keyReleased(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (customKeys && !failed) {
            guard(() -> keys.charTyped(legacy, c));
            return true;
        }
        return super.charTyped(c, modifiers);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (legacy != null) guard(() -> {
            keys.flush(legacy);
            legacy.updateScreen();
        });
    }

    @Override
    public void removed() {
        if (legacy != null && !failed) ScreenGuard.runQuiet(this, legacy::onGuiClosed);
        super.removed();
    }
}
