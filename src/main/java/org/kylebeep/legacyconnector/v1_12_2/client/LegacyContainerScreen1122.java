package org.kylebeep.legacyconnector.v1_12_2.client;

import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesInput1122;
import org.kylebeep.legacyconnector.util.MergedHandlers;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacySlot1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard;

/**
 * Hosts a 1.12.2 {@link GuiContainer}. The legacy {@code drawScreen} runs first and its base calls back into the modern container
 * rendering ({@link #mcc$renderContainer}), which draws the legacy background (and buttons), the slots and items, the legacy foreground and
 * the carried stack. Clicking and dragging slots is modern; screens that handle keys themselves get every key through their keyTyped.
 */
public class LegacyContainerScreen1122 extends AbstractContainerScreen<LegacyMenu1122> implements GuiContainer.Host, org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard.Host {
    private final GuiContainer legacy;
    private final boolean customKeys;
    private final KeyRouter1122 keys = new KeyRouter1122();
    private boolean failed;
    private GuiGraphics graphics;
    /** The GUI overrides drawSlot: slots are drawn through it, as 1.12's drawScreen drew them. */
    private final boolean customSlotDraw;
    private boolean slotDrawFailed;
    /** The GUI overrides handleMouseClick: 1.12 sent every slot click through it, so it may send a packet of its own or change the click. */
    private final boolean customSlotClick;
    /** The GUI (or a mixin into GuiContainer) says itself which slot is under the mouse. */
    private final boolean customSlotHover;
    private GuiGraphics slotGraphics;
    private net.minecraft.world.inventory.Slot drawingSlot;

    public LegacyContainerScreen1122(LegacyMenu1122 menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.legacy = menu.clientGui() instanceof GuiContainer gc ? gc : null;
        this.customKeys = legacy != null && readsKeys(legacy.getClass());
        this.customSlotHover = legacy != null && (LegacyMenu1122.overrides(legacy, "isMouseOverSlot",
                legacyconnector.v1_12_2.net.minecraft.inventory.Slot.class, int.class, int.class) || MergedHandlers.in(GuiContainer.class));
        this.customSlotDraw = legacy != null && LegacyMenu1122.overrides(legacy, "drawSlot", legacyconnector.v1_12_2.net.minecraft.inventory.Slot.class);
        this.customSlotClick = legacy != null && LegacyMenu1122.overrides(legacy, "handleMouseClick", legacyconnector.v1_12_2.net.minecraft.inventory.Slot.class,
                int.class, int.class, legacyconnector.v1_12_2.net.minecraft.inventory.ClickType.class);
        if (legacy != null) legacy.mcc$attach(this);
    }

    /**
     * True if a container screen reads the keys itself: a mod's own, or one of the game's own that does (GuiRepair with its name field, which a mod extends
     * for its own anvil without touching the keys). Every other one leaves them to the modern screen.
     */
    static boolean readsKeys(Class<?> screen) {
        for (Class<?> c = screen; c != null && c != GuiContainer.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "keyTyped", char.class, int.class)
                    || org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "handleKeyboardInput")) return true;
        }
        return false;
    }

    @Override
    public Object mcc$hosted() {
        return legacy;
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
        if (legacy != null && !initGuard.running()) {
            failed = false;
            oldPlaces(true);
            initGuard.run(() -> guard(() -> {
                if (resizing) legacy.onResize(Minecraft.getMinecraft(), width, height);
                else legacy.setWorldAndResolution(Minecraft.getMinecraft(), width, height);
                // a mod's initGui may change the size: follow it
                imageWidth = legacy.mcc$xSize();
                imageHeight = legacy.mcc$ySize();
                // and where it put the container: initGui sets guiLeft/guiTop (centred by default; a screen with side panels shifts the main part,
                // Tinkers' tool tables), the slots and the background are laid out from them
                leftPos = legacy.getGuiLeft();
                topPos = legacy.getGuiTop();
            }));
        }
    }

    /** The window changed its size: 1.12 called {@code onResize} then, whose base sets the screen up again. */
    private boolean resizing;

    @Override
    public void resize(net.minecraft.client.Minecraft minecraft, int width, int height) {
        resizing = true;
        try {
            super.resize(minecraft, width, height);
        } finally {
            resizing = false;
        }
    }

    /** initGui is not entered again from inside itself (a resize the init caused rebuilds the screen, #470). */
    private final ReentryGuard initGuard = new ReentryGuard();

    /** The kind of drag split a held button starts: 0 even shares, 1 one each, 2 full stacks (creative). */
    private int dragKind;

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
        legacy.mcc$setDragSplitting(isQuickCrafting, dragged, dragKind);
        this.graphics = graphics;
        RenderContext.beginGui(graphics);
        try {
            guard(() -> {
                if (ScreenEvents1122.drawPre(legacy, mouseX, mouseY, partialTick)) legacy.drawScreen(mouseX, mouseY, partialTick);
                ScreenEvents1122.drawPost(legacy, mouseX, mouseY, partialTick); // also when a handler drew the screen itself
            });
        } finally {
            RenderContext.end();
            this.graphics = null;
        }
        laterTooltips.draw(graphics);
    }

    /** What recipe viewers draw as a tooltip in the middle of this screen, drawn when the legacy GUI is done. */
    private final org.kylebeep.legacyconnector.core.client.TooltipOnTop.Later laterTooltips = new org.kylebeep.legacyconnector.core.client.TooltipOnTop.Later();

    @Override
    public void mcc$renderContainer(int mouseX, int mouseY, float partialTicks) {
        if (graphics == null) return;
        // legacy drawScreen calls this where 1.12's GuiContainer.drawScreen drew the container: a screen with side panels (Tinkers' tool tables) sets
        // guiLeft/xSize to its main part only around that call and restores the full width afterwards, so the origin is read here, every frame
        leftPos = legacy.getGuiLeft();
        topPos = legacy.getGuiTop();
        imageWidth = legacy.mcc$xSize();
        imageHeight = legacy.mcc$ySize();
        syncSlots();
        try {
            super.render(graphics, mouseX, mouseY, partialTicks);
        } finally {
            laterTooltips.end();
        }
    }

    @Override
    public void mcc$renderTooltip(int mouseX, int mouseY) {
        if (graphics != null) renderTooltip(graphics, mouseX, mouseY);
    }

    /** Whether the GUI has gradients of its own; found out at the first question. */
    private Boolean ownGradient;

    private boolean ownGradient() {
        if (ownGradient == null) ownGradient = LegacyMenu1122.overrides(legacy, "drawGradientRect", int.class, int.class, int.class, int.class, int.class, int.class);
        return ownGradient;
    }

    /** 1.12's drawScreen drew the light over the slot under the pointer with its own {@code drawGradientRect}. */
    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot, int mouseX, int mouseY, float partialTick) {
        if (legacy == null || failed || !ownGradient() || !(slot instanceof LegacySlot1122 own)) {
            super.renderSlotHighlight(graphics, slot, mouseX, mouseY, partialTick);
            return;
        }
        RenderContext.beginGui(graphics);
        boolean depth = !RenderContext.mcc$guiDepthOff();
        RenderContext.setDepthTest(false); // over the slot's stack
        try {
            guard(() -> legacy.mcc$highlight(own.legacy()));
        } finally {
            if (depth) RenderContext.setDepthTest(true);
            RenderContext.end();
        }
    }

    /** The legacy screen's answer whether the mouse is over the slot; null when it has no say and the game's 16x16 test applies. */
    public Boolean mcc$overSlot(net.minecraft.world.inventory.Slot slot, double x, double y) {
        if (!customSlotHover || failed || !(slot instanceof LegacySlot1122 ls)) return null;
        boolean[] over = {false};
        guard(() -> over[0] = legacy.mcc$overSlot(ls.legacy(), (int) x, (int) y));
        return failed ? null : over[0];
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
            renderWithBackground(graphics, slot);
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

    /**
     * The game's drawing of a slot, and before it what Forge's drawSlot drew into an empty one: the slot's background sprite with the slot's own texture
     * bound. The game does the same for its blocks atlas ({@code getNoItemIcon}).
     */
    private void renderWithBackground(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (legacy != null && slot instanceof LegacySlot1122 ls && slot.isActive() && slot.getItem().isEmpty() && !quickCraftSlots.contains(slot)) {
            var sheet = ls.mcc$ownSheet();
            var sprite = sheet == null ? null : ls.legacy().getBackgroundSprite();
            if (sprite != null) {
                graphics.pose().pushPose();
                graphics.pose().translate(0.0F, 0.0F, 100.0F);
                RenderContext.beginGui(graphics);
                try {
                    legacy.mc.getTextureManager().bindTexture(sheet);
                    legacy.drawTexturedModalRect(slot.x, slot.y, sprite, 16, 16);
                } finally {
                    RenderContext.end();
                    graphics.pose().popPose();
                }
            }
        }
        super.renderSlot(graphics, slot);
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
            renderWithBackground(slotGraphics, target);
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
        laterTooltips.begin();
    }

    @Override
    public AbstractContainerScreen<?> mcc$containerScreen() {
        return this;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (!isQuickCrafting) dragKind = button == 0 ? 0 : button == 1 ? 1 : 2;
        syncSlots();
        if (legacy != null && !failed) {
            keys.flush(legacy);
            boolean[] onButton = {false};
            legacy.mcc$clicks.begin();
            guard(() -> {
                // a plain hit test, never mousePressed: the legacy mouseClicked below calls that itself, and buttons act in it (Techguns'
                // inventory toggles send their packet from mousePressed; asked twice per click, safe mode and the rest toggled back at once)
                for (GuiButton b : legacy.mcc$buttons()) {
                    if (b.enabled && b.visible && x >= b.x && y >= b.y && x < b.x + b.width && y < b.y + b.height) onButton[0] = true;
                }
                legacy.mcc$mouseClicked((int) x, (int) y, button);
            });
            boolean hostClicks = legacy.mcc$clicks.pressed(failed);
            if (!onButton[0] && !hostClicks) org.kylebeep.legacyconnector.core.client.WindowClicks.pressOthers(this, x, y, button);
            if (onButton[0] || !hostClicks) return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        syncSlots();
        if (legacy != null) {
            legacy.mcc$clicks.begin();
            guard(() -> legacy.mcc$mouseReleased((int) x, (int) y, button));
            if (!legacy.mcc$clicks.released() && !failed) {
                org.kylebeep.legacyconnector.core.client.WindowClicks.releaseOthers(this, x, y, button);
                return true;
            }
        }
        return super.mouseReleased(x, y, button);
    }

    @Override
    protected void slotClicked(net.minecraft.world.inventory.Slot slot, int slotId, int button, net.minecraft.world.inventory.ClickType type) {
        if (customSlotClick && !failed) {
            var legacySlot = slot instanceof org.kylebeep.legacyconnector.v1_12_2.gui.LegacySlot1122 s ? s.legacy() : null;
            guard(() -> legacy.mcc$handleMouseClick(legacySlot, slotId, button, legacyconnector.v1_12_2.net.minecraft.inventory.ClickType.mcc$of(type)));
            if (!failed) return;
        }
        super.slotClicked(slot, slotId, button, type);
    }

    /** Whether the GUI has a say in what the mouse is over; found out at the first question. */
    private Boolean ownRegion;

    /** The old screen asked itself whether the mouse is over a slot: one that covers slots or moves them answers for them. */
    @Override
    protected boolean isHovering(int x, int y, int w, int h, double mouseX, double mouseY) {
        boolean plain = super.isHovering(x, y, w, h, mouseX, mouseY);
        if (legacy == null || failed) return plain;
        if (ownRegion == null) ownRegion = LegacyMenu1122.overrides(legacy, "isPointInRegion", int.class, int.class, int.class, int.class, int.class, int.class);
        if (!ownRegion) return plain;
        boolean[] over = {plain};
        guard(() -> over[0] = legacy.mcc$pointInRegion(x, y, w, h, (int) mouseX, (int) mouseY));
        return over[0];
    }

    /** Alone in its world, the game stands still while a screen that says so is open. */
    @Override
    public boolean isPauseScreen() {
        boolean[] pauses = {super.isPauseScreen()};
        if (legacy != null && !failed) guard(() -> pauses[0] = legacy.doesGuiPauseGame());
        return pauses[0];
    }

    /** 1.12.2's GuiContainer asked itself: a screen with side panels says a click on them is not outside, so the carried stack is not thrown. */
    @Override
    protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        boolean[] outside = {super.hasClickedOutside(x, y, left, top, button)};
        if (legacy != null && !failed) guard(() -> outside[0] = legacy.mcc$clickedOutside((int) x, (int) y));
        return outside[0];
    }

    /** Every movement, with a button held or without: the game calls this once for each, and {@link #mouseDragged} after it for the same one. */
    @Override
    public void mouseMoved(double x, double y) {
        if (legacy != null) guard(() -> legacy.mcc$mouseMoved((int) x, (int) y));
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        syncSlots();
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (legacy != null) guard(() -> legacy.mcc$mouseScrolled((int) x, (int) y, scrollY));
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    /**
     * The GUI handles keys itself, or a mod changed or watches what 1.12.2 did with the keys of every screen (a mixin or coremod in the base classes, a listener
     * of Forge's keyboard events): both get them as 1.12.2 gave them.
     */
    private boolean legacyKeys() {
        return legacy != null && !failed && (customKeys || CoremodSitesInput1122.KEY.active() || MergedHandlers.in(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen.class)
                || MergedHandlers.in(GuiContainer.class)
                || ScreenEvents1122.wants(legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent.KeyboardInputEvent.Pre.class)
                || ScreenEvents1122.wants(legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent.KeyboardInputEvent.Post.class));
    }

    /** Screens with their own key handling see every key (their base keyTyped closes on Escape or the inventory key, as 1.12's did). */
    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (legacyKeys()) {
            guard(() -> keys.keyPressed(legacy, key, modifiers));
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (legacyKeys()) guard(() -> keys.keyReleased(legacy, key));
        return super.keyReleased(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (legacyKeys()) {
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
            legacy.mcc$tick(() -> net.minecraft.client.Minecraft.getInstance().screen);
        });
    }

    @Override
    public void removed() {
        if (legacy != null && !failed) ScreenGuard.runQuiet(this, legacy::onGuiClosed);
        oldPlaces(false);
        super.removed();
    }

    /** Over a window of the game (a mod's own trading screen): its slots lie where the old window had them as long as this screen is open. */
    private void oldPlaces(boolean open) {
        if (legacy == null || !(legacy.inventorySlots instanceof org.kylebeep.legacyconnector.v1_12_2.gui.ModernMenuView1122 view)) return;
        view.mcc$oldScreen(open);
        syncSlots();
    }
}
