package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.kylebeep.legacyconnector.compat.nei.TransferAreas;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;

/**
 * Hosts a legacy {@link GuiContainer}. Modern code draws slots and items and handles clicking/dragging; the
 * legacy screen draws its background (usually one textured rect), foreground text and buttons.
 */
public class LegacyContainerScreen extends AbstractContainerScreen<LegacyMenu> {
    private final GuiContainer legacy;
    private final boolean customKeys;
    /** The legacy GUI overrides handleMouseClick: every slot click goes through it (it may send its own packet or rewrite the click). */
    private final boolean customSlotClick;
    /** The legacy GUI overrides the slot drawing (drawSlotInventory / func_146977_a; not a method that is merely named drawSlot): slots are drawn through it. */
    private final boolean customSlotDraw;
    /** The legacy GUI overrides the tooltip methods NEI added to GuiContainer. */
    private final boolean customTooltip, customItemTooltip;
    /** The GUI overrides {@code renderToolTip}: 1.7.10's drawScreen drew the hovered slot's tooltip through it. */
    private final boolean customRenderToolTip;

    public LegacyContainerScreen(LegacyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.legacy = (GuiContainer) menu.clientGui();
        this.customSlotClick = legacy != null && ClientGui.overrides(legacy, "handleMouseClick",
                legacyconnector.v1_7_10.net.minecraft.inventory.Slot.class, int.class, int.class, int.class);
        Class<?> slotType = legacyconnector.v1_7_10.net.minecraft.inventory.Slot.class;
        this.customSlotDraw = legacy != null && (ClientGui.overrides(legacy, "drawSlotInventory", slotType)
                || ClientGui.overrides(legacy, "func_146977_a", slotType));
        this.customTooltip = legacy != null && ClientGui.overrides(legacy, "handleTooltip", int.class, int.class, java.util.List.class);
        this.customItemTooltip = legacy != null && ClientGui.overrides(legacy, "handleItemTooltip",
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class, int.class, java.util.List.class);
        this.customRenderToolTip = legacy != null && (ClientGui.overrides(legacy, "renderToolTip",
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class, int.class)
                || ClientGui.overrides(legacy, "func_146285_a", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class, int.class));
        this.customKeys = legacy != null && ClientGui.readsKeys(legacy.getClass());
    }

    /** What recipe viewers draw as a tooltip in the middle of this screen, drawn when the legacy GUI is done. */
    private final org.kylebeep.legacyconnector.core.client.TooltipOnTop.Later laterTooltips = new org.kylebeep.legacyconnector.core.client.TooltipOnTop.Later();
    private boolean failed;

    public GuiContainer legacy() {
        return legacy;
    }

    /** Whether the GUI has a say in what the mouse is over; found out at the first question. */
    private Boolean ownRegion;

    /** The old screen asked itself whether the mouse is over a slot: one that covers slots or moves them answers for them. */
    @Override
    protected boolean isHovering(int x, int y, int w, int h, double mouseX, double mouseY) {
        boolean plain = super.isHovering(x, y, w, h, mouseX, mouseY);
        if (legacy == null || failed) return plain;
        if (ownRegion == null) ownRegion = ClientGui.overrides(legacy, "isPointInRegion", int.class, int.class, int.class, int.class, int.class, int.class)
                || ClientGui.overrides(legacy, "func_146978_c", int.class, int.class, int.class, int.class, int.class, int.class);
        if (!ownRegion) return plain;
        boolean[] over = {plain};
        ask(() -> over[0] = legacy.mcc$pointInRegion(x, y, w, h, (int) mouseX, (int) mouseY));
        return over[0];
    }

    /** Alone in its world, the game stands still while a screen that says so is open. */
    @Override
    public boolean isPauseScreen() {
        boolean[] pauses = {super.isPauseScreen()};
        if (legacy != null && !failed) ask(() -> pauses[0] = legacy.doesGuiPauseGame());
        return pauses[0];
    }

    private void ask(Runnable question) {
        if (!ScreenGuard.run(this, question)) failed = true;
    }

    @Override
    protected void init() {
        if (legacy != null) {
            imageWidth = legacy.mcc$xSize();
            imageHeight = legacy.mcc$ySize();
            legacy.mcc$hovered = () -> hoveredSlot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls ? ls.legacy() : null;
        }
        super.init();
        if (legacy != null) {
            failed = !ScreenGuard.run(this, () -> {
                legacy.setWorldAndResolution(Minecraft.getMinecraft(), width, height);
                // A GUI whose initGui does not call super.initGui keeps guiLeft/guiTop at 0 in the legacy game, and the foreground layer is drawn
                // translated by them: such a GUI (a slotless paper/book screen) places its text with absolute coordinates, so the origin must not be
                // centred for it (MoreFireworks' recipe paper drew its design list a whole half screen to the right). Slots need the centred origin.
                if (legacy.mcc$originUnset() && menu.slots.isEmpty()) {
                    leftPos = 0;
                    topPos = 0;
                } else {
                    if (legacy.mcc$originUnset()) legacy.mcc$setOrigin((width - legacy.mcc$xSize()) / 2, (height - legacy.mcc$ySize()) / 2);
                    followOrigin();
                }
            });
        }
    }

    /**
     * The slots, the pointer and the panels beside the GUI go by where the legacy GUI is and how large: 1.7.10 read guiLeft, guiTop, xSize and ySize whenever
     * it used them. initGui centres it, and a GUI may move or widen itself there or later (Tinkers' crafting station makes room for the chest beside it,
     * Mystcraft's writing desk is wider than its constructor said).
     */
    private void followOrigin() {
        leftPos = legacy.mcc$guiLeft();
        topPos = legacy.mcc$guiTop();
        imageWidth = legacy.mcc$xSize();
        imageHeight = legacy.mcc$ySize();
    }

    /** The kind of split a held button starts: 0 even shares, 1 one each. */
    private int dragKind;

    /** Legacy GUIs move their slots at run time (CoFH's tabs slide the augment slots in and out): the modern slot only copied the position at creation. */
    private void syncSlotPositions() {
        for (var slot : menu.slots) {
            if (slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls) {
                var l = ls.legacy();
                if (l instanceof org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldGuis.MirrorSlot m) m.follow();
                if (ls.x != l.xDisplayPosition) ls.x = l.xDisplayPosition;
                if (ls.y != l.yDisplayPosition) ls.y = l.yDisplayPosition;
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (legacy != null) {
            if (!failed && !(legacy.mcc$originUnset() && menu.slots.isEmpty())) followOrigin();
            syncSlotPositions();
            java.util.List<legacyconnector.v1_7_10.net.minecraft.inventory.Slot> dragged = new java.util.ArrayList<>();
            for (var slot : quickCraftSlots) {
                if (slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls) dragged.add(ls.legacy());
            }
            legacy.mcc$setDragSplitting(isQuickCrafting, dragged, dragKind);
        }
        sidePanels.begin(leftPos, imageWidth, width);
        // The slot tooltip waits until the legacy screen has drawn: its drawScreen draws on top of the slots (ProjectE's menus showed none).
        deferTooltip = legacy != null && !failed;
        try {
            super.render(graphics, mouseX, mouseY, partialTick);
        } finally {
            deferTooltip = false;
            laterTooltips.end();
        }
        if (legacy == null || failed) {
            sidePanels.end();
            laterTooltips.draw(graphics);
            return;
        }
        legacy.mcc$pointAt(legacy.mcc$hovered == null ? null : legacy.mcc$hovered.get());
        legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen.mcc$beginFrame();
        // Items and slot decorations sit at z 150-200 in the modern GUI, legacy GUIs had no depth: what the mod draws now goes in front.
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, FOREGROUND_Z);
        RenderContext.beginGui(graphics);
        try {
            // Runs the mod's own drawScreen override (CoFH draws its tooltips and gauge hovers there); the base draws the buttons.
            failed = !ScreenGuard.run(this, () -> legacy.drawScreen(mouseX, mouseY, partialTick));
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
            sidePanels.end();
        }
        if (failed || !modTooltip(graphics, mouseX, mouseY) && !screenTooltip(graphics, mouseX, mouseY)) renderTooltip(graphics, mouseX, mouseY);
        laterTooltips.draw(graphics);
    }

    private final SidePanels sidePanels = new SidePanels();

    /** What the legacy GUI drew beside its window in the last frame, as {x, y, width, height}. */
    public java.util.List<int[]> sidePanelAreas() {
        return sidePanels.areas();
    }

    private boolean tooltipFailed;

    /** The hovered slot's tooltip through the GUI's own {@code renderToolTip}. True when the GUI has one and there is a stack to show. */
    private boolean screenTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (tooltipFailed || !customRenderToolTip || !menu.getCarried().isEmpty() || hoveredSlot == null || !hoveredSlot.hasItem()) return false;
        var stack = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(hoveredSlot.getItem());
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, FOREGROUND_Z);
        RenderContext.beginGui(graphics);
        try {
            tooltipFailed = !ScreenGuard.run(this, () -> legacy.mcc$renderToolTip(stack, mouseX, mouseY));
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
        return !tooltipFailed;
    }

    /** NEI's tooltip order: the screen's own lines for the pointer, else the stack's tooltip as the screen changes it. True when drawn. */
    private boolean modTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (tooltipFailed || !(customTooltip || customItemTooltip || TransferAreas.has(legacy))) return false;
        try {
            java.util.List<?> lines = customTooltip ? legacy.handleTooltip(mouseX, mouseY, new java.util.ArrayList<>()) : null;
            if (lines == null || lines.isEmpty()) lines = TransferAreas.tooltip(legacy, mouseX, mouseY);
            if ((lines == null || lines.isEmpty()) && customItemTooltip && menu.getCarried().isEmpty() && hoveredSlot != null && hoveredSlot.hasItem()) {
                var stack = hoveredSlot.getItem();
                java.util.List<String> plain = getTooltipFromContainerItem(stack).stream().map(Component::getString).toList();
                java.util.List<?> changed = legacy.handleItemTooltip(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack),
                        mouseX, mouseY, new java.util.ArrayList<>(plain));
                // unchanged lines keep the modern tooltip, with its colours and images
                if (changed != null && !changed.equals(plain)) lines = changed;
            }
            if (lines == null || lines.isEmpty()) return false;
            graphics.renderComponentTooltip(font, lines.stream().<Component>map(line -> Component.literal(String.valueOf(line))).toList(), mouseX, mouseY);
            return true;
        } catch (RuntimeException | LinkageError e) {
            tooltipFailed = true;
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("The tooltip of the legacy GUI {} failed", legacy.getClass().getName(), e);
            return false;
        }
    }

    private boolean deferTooltip;
    private static final float FOREGROUND_Z = 250.0F;

    /** A slot drawing of the legacy GUI failed: the slots are drawn the modern way from then on (the screen stays open). */
    private boolean slotDrawFailed;
    /** The modern slot being drawn through the legacy GUI (its base drawing hands a plain stack back to {@link #renderModernSlot}). */
    private net.minecraft.world.inventory.Slot drawingSlot;
    private GuiGraphics drawingGraphics;

    /**
     * 1.7.10 drew every slot through GuiContainer's slot drawing, which GUIs override to tint slots or swap the item renderer for one with
     * its own overlay (Applied Energistics: craftable terminal entries are stacks of size 0, drawn with "Craft"; a modern slot reads a
     * size-0 stack as empty and drew nothing, #359). Such a GUI gets its override called; the rest keep the modern drawing.
     */
    @Override
    protected void renderSlot(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (legacy != null) org.kylebeep.legacyconnector.compat.nei.GhostRecipes.draw(graphics, legacy, slot);
        if (!customSlotDraw || slotDrawFailed || failed || !(slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls)) {
            org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot.showing(() -> super.renderSlot(graphics, slot));
            return;
        }
        drawingSlot = slot;
        drawingGraphics = graphics;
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
            drawingGraphics = null;
        }
    }

    /** The modern drawing of a legacy slot (the base slot drawing of a GUI that overrides it, for stacks modern code can show). */
    private void renderModernSlot(legacyconnector.v1_7_10.net.minecraft.inventory.Slot legacySlot) {
        net.minecraft.world.inventory.Slot target = drawingSlot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls && ls.legacy() == legacySlot ? drawingSlot : null;
        if (target == null) {
            for (var s : menu.slots) {
                if (s instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls && ls.legacy() == legacySlot) target = s;
            }
        }
        if (target != null && drawingGraphics != null) super.renderSlot(drawingGraphics, target);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        if (!deferTooltip) org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot.showing(() -> super.renderTooltip(graphics, x, y));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        if (legacy == null || failed) return;
        RenderContext.beginGui(graphics);
        try {
            failed = !ScreenGuard.run(this, () -> legacy.mcc$drawBackground(partialTick, mouseX, mouseY));
        } finally {
            RenderContext.end();
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (legacy == null || failed) return;
        // The foreground layer (text, tooltips such as Forestry's) was drawn over the slots; modern items would hide it at z 0.
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, FOREGROUND_Z);
        RenderContext.beginGui(graphics);
        try {
            failed = !ScreenGuard.run(this, () -> legacy.mcc$drawForeground(mouseX, mouseY));
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
        laterTooltips.begin();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (!isQuickCrafting) dragKind = button == 0 ? 0 : 1;
        if (legacy != null) syncSlotPositions();
        if (legacy != null && !failed) {
            boolean[] onButton = {false};
            failed = !ScreenGuard.run(this, () -> {
                // a plain hit test, never mousePressed: the legacy mouseClicked below calls that itself, and buttons may act in it
                // (asked twice per click, a toggle that sends a packet there toggled back at once)
                for (Object o : legacy.mcc$buttons()) {
                    GuiButton b = (GuiButton) o;
                    if (b.enabled && b.visible && x >= b.xPosition && y >= b.yPosition && x < b.xPosition + b.width && y < b.yPosition + b.height) onButton[0] = true;
                }
                legacy.mcc$clicks.begin();
                // on a button the host never clicks a slot (see below)
                HostSlotClicks.during(menu.containerId, onButton[0] ? HostSlotClicks.none() : clickedSlot(x, y, button),
                        () -> legacy.mcc$mouseClicked((int) x, (int) y, button));
            });
            boolean hostClicks = failed || legacy.mcc$clicks.pressed(HostSlotClicks.claimed());
            if (legacy.mcc$takeAreaClick() || onButton[0]) return true;
            if (!hostClicks) {
                org.kylebeep.legacyconnector.core.client.WindowClicks.pressOthers(this, x, y, button);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    /** The slot id the host's own click at this position has: a slot's, -999 outside the window, else none. */
    private int clickedSlot(double x, double y, int button) {
        for (var slot : menu.slots) {
            if (slot.isActive() && isHovering(slot.x, slot.y, 16, 16, x, y)) return slot.index;
        }
        return hasClickedOutside(x, y, leftPos, topPos, button) ? -999 : HostSlotClicks.none();
    }

    /**
     * Modern slot clicks never reached a legacy GUI's handleMouseClick override, so a GUI that turns a click into its own packet (Applied Energistics'
     * terminals: taking an item out of the network) only ever got the plain container click (#359). Plain clicks (not drags) go through the override.
     */
    @Override
    protected void slotClicked(net.minecraft.world.inventory.Slot slot, int slotId, int button, net.minecraft.world.inventory.ClickType type) {
        // NEI's slot click handlers see the click before the GUI does; the last of them hands it to the GUI's own handleMouseClick
        boolean hooked = legacy != null && legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager.mcc$hasSlotClickHandlers();
        if ((customSlotClick || hooked) && !failed && type.ordinal() <= net.minecraft.world.inventory.ClickType.THROW.ordinal()) {
            var legacySlot = slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls ? ls.legacy() : null;
            failed = !ScreenGuard.run(this, () -> {
                if (hooked) legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager.getManager(legacy).handleMouseClick(legacySlot, slotId, button, type.ordinal());
                else legacy.mcc$handleMouseClick(legacySlot, slotId, button, type.ordinal());
            });
            if (!failed) return;
        }
        super.slotClicked(slot, slotId, button, type);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (legacy != null && !failed) {
            legacy.mcc$clicks.begin();
            failed = !ScreenGuard.run(this, () -> HostSlotClicks.during(menu.containerId,
                    legacy.mcc$clicks.kept() ? HostSlotClicks.none() : clickedSlot(x, y, button), () -> legacy.mcc$mouseReleased((int) x, (int) y, button)));
            if (!legacy.mcc$clicks.released() && !failed) {
                org.kylebeep.legacyconnector.core.client.WindowClicks.releaseOthers(this, x, y, button);
                return true;
            }
        }
        return super.mouseReleased(x, y, button);
    }

    /** Every movement, with a button held or without: the game calls this once for each, and {@link #mouseDragged} after it for the same one. */
    @Override
    public void mouseMoved(double x, double y) {
        if (legacy != null && !failed) failed = !ScreenGuard.run(this, () -> legacy.mcc$mouseMoved((int) x, (int) y));
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (legacy != null && !failed) failed = !ScreenGuard.run(this, () -> legacy.mcc$mouseScrolled((int) x, (int) y, scrollY));
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    /** One legacy key event: the key and the character it typed together, as 1.7.10 delivered them (see {@link LegacyKeyPairing}). */
    private final LegacyKeyPairing keyPairing = new LegacyKeyPairing();

    private void sendKey(char c, int legacyKey) {
        if (!failed) failed = !ScreenGuard.run(this, () -> legacy.mcc$keyTyped(c, legacyKey));
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (customKeys && !failed) {
            int legacyKey = LegacyKeys.toLegacy(key);
            // held until its character arrives, so the GUI's own text elements see 'e' before the inventory key check does
            if (keyPairing.press(key, legacyKey, modifiers, this::sendKey)) return true;
            if (legacyKey != 0 && legacyKey != 1) {
                boolean[] textInput = {false};
                failed = !ScreenGuard.run(this, () -> textInput[0] = legacy.mcc$keyPressed(legacyKey));
                if (textInput[0]) return true;
                // the legacy GuiContainer.keyTyped decides whether the inventory key closes (a text field of the GUI's own keeps it)
                if (!failed && this.minecraft != null && this.minecraft.options.keyInventory.matches(key, scanCode)) return true;
            }
        }
        // a GUI with keys of its own gets them through GuiContainer.keyTyped, which asks the transfer areas itself
        if (!customKeys && legacy != null && !failed && TransferAreas.key(legacy, LegacyKeys.toLegacy(key))) return true;
        return super.keyPressed(key, scanCode, modifiers);
    }

    /**
     * 1.7.10's {@code handleKeyboardInput} ran for releases too: a GUI that polls the modifier keys there (buttons that change while Shift is
     * held) otherwise stays in its pressed form until it is reopened. {@code LegacyScreen} and {@code LegacyHostedScreen} forward releases the same way.
     */
    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (customKeys && !failed) {
            int legacyKey = LegacyKeys.toLegacy(key);
            if (legacyKey != 0) failed = !ScreenGuard.run(this, () -> legacy.mcc$keyReleased(legacyKey));
        }
        return super.keyReleased(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (customKeys && !failed) {
            keyPairing.character(c, this::sendKey);
            return true;
        }
        return super.charTyped(c, modifiers);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (legacy != null) keyPairing.flush(this::sendKey);
        if (legacy != null && !failed) failed = !ScreenGuard.run(this, () -> legacy.mcc$tick(ClientGui::open));
    }

    @Override
    public void removed() {
        if (legacy != null && !failed) failed = !ScreenGuard.runQuiet(this, legacy::onGuiClosed);
        super.removed();
    }
}
