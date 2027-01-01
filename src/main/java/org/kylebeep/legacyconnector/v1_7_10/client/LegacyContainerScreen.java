package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.kylebeep.legacyconnector.compat.nei.TransferAreas;
import org.kylebeep.legacyconnector.util.MergedHandlers;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesInput;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;

/**
 * Hosts a legacy {@link GuiContainer}. Modern code draws slots and items and handles clicking/dragging; the
 * legacy screen draws its background (usually one textured rect), foreground text and buttons.
 */
public class LegacyContainerScreen extends AbstractContainerScreen<LegacyMenu> {
    private final GuiContainer legacy;
    private final boolean customKeys;
    /** The legacy {@code drawScreen} draws the window where it calls its super method (see {@link GuiContainer#drawScreen}). */
    private final boolean windowInDrawScreen;
    /** The legacy GUI overrides handleMouseClick: every slot click goes through it (it may send its own packet or rewrite the click). */
    private final boolean customSlotClick;
    /** The legacy GUI overrides the slot drawing (drawSlotInventory / func_146977_a; not a method that is merely named drawSlot): slots are drawn through it. */
    private final boolean customSlotDraw;
    /** The legacy GUI overrides the tooltip methods NEI added to GuiContainer. */
    private final boolean customTooltip, customItemTooltip;
    /** The GUI overrides {@code renderToolTip}, or a method that calls: 1.7.10's drawScreen drew the hovered slot's tooltip through it. */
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
                || ClientGui.overrides(legacy, "func_146285_a", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class, int.class)
                // what the old renderToolTip called: a GUI that draws its tooltips in its own way
                || ClientGui.overrides(legacy, "drawHoveringText", java.util.List.class, int.class, int.class,
                        legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer.class)
                || ClientGui.overrides(legacy, "drawGradientRect", int.class, int.class, int.class, int.class, int.class, int.class));
        this.customKeys = legacy != null && ClientGui.readsKeys(legacy.getClass());
        // an override that never calls its super method showed no window in 1.7.10; its mods are left as they were here (the window, then their drawing)
        this.windowInDrawScreen = legacy != null && SuperCalls.made(legacy.getClass(), "drawScreen", "(IIF)V") && !LegacyMenu.buttonsOnTop(legacy.getClass());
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
        if (chosen != null && w == 16 && h == 16) return x == chosen.x && y == chosen.y;
        boolean plain = super.isHovering(x, y, w, h, mouseX, mouseY);
        if (legacy == null || failed) return plain;
        if (ownRegion == null) ownRegion = ClientGui.overrides(legacy, "isPointInRegion", int.class, int.class, int.class, int.class, int.class, int.class)
                || ClientGui.overrides(legacy, "func_146978_c", int.class, int.class, int.class, int.class, int.class, int.class);
        if (!ownRegion) return plain;
        boolean[] over = {plain};
        ask(() -> over[0] = legacy.mcc$pointInRegion(x, y, w, h, (int) mouseX, (int) mouseY));
        return over[0];
    }

    /** The slot the press or release under way is for, when the window named another than the first under the pointer ({@link GuiContainer#mcc$chosen}). */
    private net.minecraft.world.inventory.Slot chosen;

    /** The host's own click, on the slot the window named. */
    private boolean onChosen(java.util.function.BooleanSupplier click) {
        if (legacy != null && !failed && legacy.mcc$chosen != null) {
            for (var slot : menu.slots) {
                if (slot.isActive() && slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot own && own.legacy() == legacy.mcc$chosen) chosen = slot;
            }
        }
        try {
            return click.getAsBoolean();
        } finally {
            chosen = null;
            if (legacy != null) legacy.mcc$chosen = null;
        }
    }

    /** Whether the GUI has gradients or a background of its own; found out at the first question. */
    private Boolean ownGradient, ownBackground;

    private boolean ownGradient() {
        if (ownGradient == null) ownGradient = ClientGui.overrides(legacy, "drawGradientRect", int.class, int.class, int.class, int.class, int.class, int.class);
        return ownGradient;
    }

    private boolean ownBackground() {
        if (ownBackground == null) ownBackground = ClientGui.overrides(legacy, "drawDefaultBackground") || ClientGui.overrides(legacy, "drawWorldBackground", int.class)
                || ownGradient();
        return ownBackground;
    }

    /** 1.7.10's drawScreen began with {@code drawDefaultBackground}: a GUI that wants no dark world behind it, or another one, says so there. */
    @Override
    public void renderTransparentBackground(GuiGraphics graphics) {
        if (legacy == null || failed || !ownBackground()) {
            super.renderTransparentBackground(graphics);
            return;
        }
        RenderContext.beginGui(graphics);
        try {
            ask(legacy::drawDefaultBackground);
        } finally {
            RenderContext.end();
        }
    }

    /** The slot under the pointer that can be hovered, of those drawn so far in this frame. */
    private net.minecraft.world.inventory.Slot pointed;

    /** The game asks for the light over a slot when it has made it the hovered one; in 1.7.10 a slot that cannot be hovered never was. */
    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot, int mouseX, int mouseY, float partialTick) {
        if (!slot.isHighlightable()) {
            hoveredSlot = pointed;
            return;
        }
        pointed = slot;
        if (legacy == null || failed || !ownGradient() || !(slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot own)) {
            super.renderSlotHighlight(graphics, slot, mouseX, mouseY, partialTick);
            return;
        }
        RenderContext.beginGui(graphics);
        boolean depth = !RenderContext.mcc$guiDepthOff();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(2929); // over the slot's stack
        try {
            ask(() -> legacy.mcc$highlight(own.legacy()));
        } finally {
            if (depth) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(2929);
            RenderContext.end();
            com.mojang.blaze3d.systems.RenderSystem.disableDepthTest(); // as the game draws its slots
        }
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
            oldPlaces(true);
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
        tooltipAsked = false;
        // The slot tooltip waits until the legacy screen has drawn: its drawScreen draws on top of the slots (ProjectE's menus showed none).
        deferTooltip = legacy != null && !failed;
        boolean inside = windowInDrawScreen && !failed;
        if (!inside) {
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
        }
        legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen.mcc$beginFrame();
        boolean[] drawn = {!inside};
        int[] pointer = {mouseX, mouseY}; // the tooltip hangs at the pointer the window was drawn with
        graphics.pose().pushPose();
        // Items and slot decorations sit at z 150-200 in the modern GUI, legacy GUIs had no depth: what the mod draws over the window goes in front.
        if (!inside) graphics.pose().translate(0.0F, 0.0F, FOREGROUND_Z);
        RenderContext.beginGui(graphics);
        try {
            if (inside) legacy.mcc$window = (x, y, partial) -> {
                drawn[0] = true;
                pointer[0] = x;
                pointer[1] = y;
                drawWindow(graphics, x, y, partial);
                graphics.pose().translate(0.0F, 0.0F, FOREGROUND_Z); // for what follows the super call
            };
            // Runs the mod's own drawScreen override (CoFH draws its tooltips and gauge hovers there).
            if (!ScreenGuard.run(this, () -> legacy.drawScreen(mouseX, mouseY, LegacyScreen.partialTicks(partialTick)))) failed = true;
        } finally {
            legacy.mcc$window = null;
            RenderContext.end();
            graphics.pose().popPose();
            sidePanels.end();
            deferTooltip = false;
            laterTooltips.end();
        }
        if (!drawn[0]) hoveredSlot = null; // the GUI showed no window this frame
        else if (inside && !failed && !(legacy.mcc$originUnset() && menu.slots.isEmpty())) followOrigin(); // a GUI may move itself for its super call only
        if (!tooltipAsked) tooltipDrawn = !failed && ownTooltip(graphics, pointer[0], pointer[1]);
        if (failed || !tooltipDrawn) renderTooltip(graphics, pointer[0], pointer[1]);
        laterTooltips.draw(graphics);
    }

    /** The window, drawn from inside the legacy {@code drawScreen}: what the GUI drew before lies under it. */
    private void drawWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        RenderContext.flushPending();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        if (!(legacy.mcc$originUnset() && menu.slots.isEmpty())) followOrigin();
        try {
            super.render(graphics, mouseX, mouseY, partialTick);
        } finally {
            laterTooltips.end();
        }
        legacy.mcc$pointAt(legacy.mcc$hovered == null ? null : legacy.mcc$hovered.get());
        tooltipInWindow(graphics, mouseX, mouseY);
    }

    /** A GUI with a {@code renderToolTip} of its own. */
    void tooltipInWindow(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!customRenderToolTip || failed) return;
        // the last thing of 1.7.10's drawScreen: a GUI draws its tooltip before its super call comes back
        tooltipAsked = true;
        tooltipDrawn = ownTooltip(graphics, mouseX, mouseY);
    }

    /** Whether the GUI was asked for its tooltip inside its window in this frame, and whether it drew one. */
    private boolean tooltipAsked, tooltipDrawn;

    private boolean ownTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        return modTooltip(graphics, mouseX, mouseY) || screenTooltip(graphics, mouseX, mouseY);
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
            drawPlain(graphics, slot);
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
        if (target != null && drawingGraphics != null) drawPlain(drawingGraphics, target);
    }

    /** Whether the GUI has its own way to draw a picture; found out at the first question. */
    private Boolean ownPicture;

    /** The game's drawing of a slot; the picture of an empty one goes through a GUI that draws pictures itself. */
    private void drawPlain(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (legacy == null || failed || !(slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot own) || !asksForPicture(own)) {
            org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot.showing(() -> super.renderSlot(graphics, slot));
            return;
        }
        RenderContext.beginGui(graphics);
        try {
            ask(() -> legacy.mcc$emptySlot(own.legacy()));
        } finally {
            RenderContext.end();
            com.mojang.blaze3d.systems.RenderSystem.disableDepthTest(); // as the game draws its slots
        }
    }

    /** An empty slot the carried stack is not being spread over, in a GUI with its own {@code drawTexturedModelRectFromIcon}. */
    boolean asksForPicture(org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot slot) {
        if (ownPicture == null) ownPicture = ClientGui.overrides(legacy, "drawTexturedModelRectFromIcon", int.class, int.class,
                legacyconnector.v1_7_10.net.minecraft.util.IIcon.class, int.class, int.class);
        return ownPicture && slot.legacy().getStack() == null && !(isQuickCrafting && quickCraftSlots.contains(slot));
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        if (!deferTooltip) org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot.showing(() -> super.renderTooltip(graphics, x, y));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        pointed = null;
        if (legacy == null || failed) return;
        RenderContext.beginGui(graphics);
        try {
            failed = !ScreenGuard.run(this, () -> legacy.mcc$drawBackground(LegacyScreen.partialTicks(partialTick), mouseX, mouseY));
        } finally {
            RenderContext.end();
        }
        syncSlotPositions(); // 1.7.10 read the slots' places after the background layer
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
            boolean hostClicks = legacy.mcc$clicks.pressed(failed || HostSlotClicks.claimed()); // told of a failed window too: its press is over
            if (legacy.mcc$takeAreaClick() || onButton[0]) return true;
            if (!hostClicks) {
                org.kylebeep.legacyconnector.core.client.WindowClicks.pressOthers(this, x, y, button);
                return true;
            }
        }
        return onChosen(() -> super.mouseClicked(x, y, button));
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
        return onChosen(() -> super.mouseReleased(x, y, button));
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

    /** The GUI handles keys itself, or a mod changed what 1.7.10 did with the keys of every screen: both get them as 1.7.10 gave them. */
    private boolean legacyKeys() {
        return !failed && legacy != null && (customKeys || patchedKeys());
    }

    /** A mod's hook or mixin in the base classes, which 1.7.10 ran for every screen's keys. */
    private static boolean patchedKeys() {
        return CoremodSitesInput.KEY.active() || MergedHandlers.in(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen.class) || MergedHandlers.in(GuiContainer.class);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (legacyKeys()) {
            int legacyKey = LegacyKeys.toLegacy(key);
            if (legacyKey != 0 && patchedKeys()) {
                // the whole key is the old screen's, Escape too: the mod closes a part of its window with it, or lets GuiContainer.keyTyped close the window
                if (!keyPairing.press(key, legacyKey, modifiers, this::sendKey)) sendKey(org.kylebeep.legacyconnector.core.input.KeyCharacters.control(key), legacyKey);
                if (!failed) return true;
            }
            // held until its character arrives, so the GUI's own text elements see 'e' before the inventory key check does
            if (keyPairing.press(key, legacyKey, modifiers, this::sendKey)) return true;
            if (legacyKey != 0 && legacyKey != 1) {
                boolean[] textInput = {false};
                failed = !ScreenGuard.run(this, () -> textInput[0] = legacy.mcc$keyPressed(org.kylebeep.legacyconnector.core.input.KeyCharacters.control(key), legacyKey));
                if (textInput[0]) return true;
                // the legacy GuiContainer.keyTyped decides whether the inventory key closes (a text field of the GUI's own keeps it)
                if (!failed && this.minecraft != null && this.minecraft.options.keyInventory.matches(key, scanCode)) return true;
            }
        }
        // a GUI with keys of its own gets them through GuiContainer.keyTyped, which asks the transfer areas itself
        if (!legacyKeys() && legacy != null && !failed && TransferAreas.key(legacy, LegacyKeys.toLegacy(key))) return true;
        return super.keyPressed(key, scanCode, modifiers);
    }

    /**
     * 1.7.10's {@code handleKeyboardInput} ran for releases too: a GUI that polls the modifier keys there (buttons that change while Shift is
     * held) otherwise stays in its pressed form until it is reopened. {@code LegacyScreen} and {@code LegacyHostedScreen} forward releases the same way.
     */
    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (legacyKeys()) {
            keyPairing.flush(this::sendKey); // a press that waits for its character comes before the release
            int legacyKey = LegacyKeys.toLegacy(key);
            if (legacyKey != 0) failed = !ScreenGuard.run(this, () -> legacy.mcc$keyReleased(legacyKey));
        }
        return super.keyReleased(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (legacyKeys()) {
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
        oldPlaces(false);
        super.removed();
    }

    /** Over a window of the game (a mod's own trading screen): its slots lie where the old window had them as long as this screen is open. */
    private void oldPlaces(boolean open) {
        if (legacy == null || !(legacy.inventorySlots instanceof org.kylebeep.legacyconnector.v1_7_10.gui.ModernMenuView1710 view)) return;
        view.mcc$oldScreen(open);
        syncSlotPositions();
    }
}
