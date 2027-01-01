package legacyconnector.v1_7_10.net.minecraft.client.gui.inventory;

import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/**
 * 1.7.10 container screen. Slot rendering, item dragging and clicking are performed by the hosting modern
 * {@code AbstractContainerScreen}; the legacy class contributes its background, foreground and buttons.
 */
public abstract class GuiContainer extends GuiScreen {
    protected static final ResourceLocation inventoryBackground = new ResourceLocation("textures/gui/container/inventory.png");
    protected int xSize = 176;
    protected int ySize = 166;
    public Container inventorySlots;
    protected int guiLeft;
    protected int guiTop;

    public GuiContainer(Container container) {
        this.inventorySlots = container;
        this.allowUserInput = true;
    }

    /** Set by the hosting screen around {@link #drawScreen}: draws the window (background layer, buttons, slots, foreground, held stack). */
    public mcc$Window mcc$window;

    /** The window as the hosting screen draws it, with the pointer the GUI hands to its super call: a GUI with a popup hands on one that points at nothing. */
    @FunctionalInterface
    public interface mcc$Window {
        void draw(int mouseX, int mouseY, float partialTicks);
    }

    private boolean mcc$inWindow;

    /**
     * 1.7.10 drew the window here: background layer, buttons and labels, slots, foreground, held stack. What a GUI draws before its super call lies under
     * the window, what it draws after it over the window, and a GUI that never calls it shows no window. Without a hosting window (a stand-in of a screen
     * of the game) only buttons and labels are drawn.
     */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        mcc$Window window = mcc$window;
        if (window == null) {
            super.drawScreen(mouseX, mouseY, partialTicks);
            return;
        }
        mcc$window = null; // once a frame
        mcc$inWindow = true;
        try {
            window.draw(mouseX, mouseY, partialTicks);
        } finally {
            mcc$inWindow = false;
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        this.guiLeft = (this.width - this.xSize) / 2;
        this.guiTop = (this.height - this.ySize) / 2;
    }

    private boolean mcc$areaClicked;

    /** NEI's transfer areas come before the buttons and slots, and after a GUI's own code: one that overrides this reaches them with its super call. */
    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        mcc$clicks.reached();
        mcc$choose(mouseX, mouseY);
        if (org.kylebeep.legacyconnector.compat.nei.TransferAreas.click(this, mouseX, mouseY, button)) mcc$areaClicked = true;
        else {
            super.mouseClicked(mouseX, mouseY, button);
            if (mcc$clicksItself()) mcc$press(mouseX, mouseY, button);
        }
    }

    /**
     * The slot this press or release is for, when it is another than the first one under the pointer: a mod whose windows lie over each other answers
     * {@code getSlotAtPosition} with the one on top. The hosting screen clicks that one; null where the pointer alone decides.
     */
    public Slot mcc$chosen;

    private void mcc$choose(int x, int y) {
        mcc$chosen = null;
        if (inventorySlots == null || !mcc$clicks.asking()) return;
        Slot slot = getSlotAtPosition(x, y);
        if (slot != null && slot != mcc$firstAt(x, y)) mcc$chosen = slot;
    }

    /** The hosting screen clicks the slots, when a press or release comes this far. */
    public final org.kylebeep.legacyconnector.core.client.WindowClicks mcc$clicks = new org.kylebeep.legacyconnector.core.client.WindowClicks();

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        mcc$clicks.reached();
        mcc$choose(mouseX, mouseY);
        super.mouseMovedOrUp(mouseX, mouseY, which);
        if (mcc$clicksItself()) mcc$release(mouseX, mouseY, which);
        else {
            // the player's own release ends a press the mod played and never let go
            mcc$spreading = false;
            mcc$spreadSlots.clear();
        }
    }

    // What 1.7.10's three mouse methods did with the slots. The hosting screen does it for the mouse; this is for a mod that calls the methods itself.

    private Slot lastClickSlot;
    private long lastClickTime;
    private int lastClickButton;
    /** The second click of a double click. */
    private boolean doubleClick;
    /** What the last shift-click moved. */
    private ItemStack shiftClickedSlot;
    /** The release after a press that clicked already. */
    private boolean ignoreMouseUp;
    private boolean mcc$spreading;
    private int mcc$spreadButton;
    private int mcc$spreadKind;
    private final java.util.Set<Slot> mcc$spreadSlots = new java.util.LinkedHashSet<>();

    /** Nobody else clicks the slots: no event of the hosting screen is under way, and this window is the one that is open. */
    private boolean mcc$clicksItself() {
        if (mcc$clicks.asking() || inventorySlots == null) return false;
        var player = org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local();
        return player != null && player.containerMenu instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu menu && menu.clientGui() == this;
    }

    private static ItemStack mcc$carried() {
        return ItemStack.mcc$wrap(org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local().containerMenu.getCarried());
    }

    private boolean mcc$picks(int button) {
        var settings = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(mc);
        return settings != null && button == settings.keyBindPickBlock.getKeyCode() + 100;
    }

    /** The slot number a click there has: -999 beside the window, -1 on no slot. A slot beside the window is a slot (1.7.10 threw the stack; the game does not any more). */
    private int mcc$clickedId(Slot slot, int x, int y) {
        if (slot != null) return slot.slotNumber;
        return x < guiLeft || y < guiTop || x >= guiLeft + xSize || y >= guiTop + ySize ? -999 : -1;
    }

    private static boolean mcc$shiftHeld() {
        return legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.isKeyDown(42) || legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.isKeyDown(54);
    }

    private void mcc$press(int x, int y, int button) {
        boolean picks = mcc$picks(button);
        Slot slot = getSlotAtPosition(x, y);
        long now = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getSystemTime();
        doubleClick = lastClickSlot == slot && now - lastClickTime < 250L && lastClickButton == button;
        ignoreMouseUp = false;
        int id = mcc$clickedId(slot, x, y);
        if ((button == 0 || button == 1 || picks) && id != -1 && !mcc$spreading) {
            if (mcc$carried() == null) {
                if (picks) handleMouseClick(slot, id, button, 3);
                else {
                    boolean shift = id != -999 && mcc$shiftHeld();
                    if (shift) shiftClickedSlot = slot != null && slot.getHasStack() ? slot.getStack() : null;
                    handleMouseClick(slot, id, button, shift ? 1 : id == -999 ? 4 : 0);
                }
                ignoreMouseUp = true;
            } else {
                mcc$spreading = true;
                mcc$spreadButton = button;
                mcc$spreadSlots.clear();
                if (button == 0 || button == 1) mcc$spreadKind = button;
            }
        }
        lastClickSlot = slot;
        lastClickTime = now;
        lastClickButton = button;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
        super.mouseClickMove(mouseX, mouseY, button, time);
        if (!mcc$spreading || !mcc$clicksItself()) return;
        Slot slot = getSlotAtPosition(mouseX, mouseY);
        ItemStack carried = mcc$carried();
        if (slot != null && carried != null && ItemStack.mcc$get$stackSize(carried) > mcc$spreadSlots.size() && Container.func_94527_a(slot, carried, true)
                && slot.isItemValid(carried) && inventorySlots.canDragIntoSlot(slot)) mcc$spreadSlots.add(slot);
    }

    private void mcc$release(int x, int y, int button) {
        Slot slot = getSlotAtPosition(x, y);
        int id = mcc$clickedId(slot, x, y);
        if (doubleClick && slot != null && button == 0 && inventorySlots.func_94530_a(null, slot)) {
            if (mcc$shiftHeld()) {
                if (slot.inventory != null && shiftClickedSlot != null) {
                    var player = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(mc);
                    for (Object o : new java.util.ArrayList<Object>(inventorySlots.inventorySlots)) {
                        if (o instanceof Slot other && other.canTakeStack(player) && other.getHasStack() && other.inventory == slot.inventory
                                && Container.func_94527_a(other, shiftClickedSlot, true)) handleMouseClick(other, other.slotNumber, button, 1);
                    }
                }
            } else handleMouseClick(slot, id, button, 6);
            doubleClick = false;
            lastClickTime = 0L;
        } else {
            if (mcc$spreading && mcc$spreadButton != button) {
                mcc$spreading = false;
                mcc$spreadSlots.clear();
                ignoreMouseUp = true;
                return;
            }
            if (ignoreMouseUp) {
                ignoreMouseUp = false;
                return;
            }
            if (mcc$spreading && !mcc$spreadSlots.isEmpty()) {
                handleMouseClick(null, -999, Container.func_94534_d(0, mcc$spreadKind), 5);
                for (Slot over : java.util.List.copyOf(mcc$spreadSlots)) handleMouseClick(over, over.slotNumber, Container.func_94534_d(1, mcc$spreadKind), 5);
                handleMouseClick(null, -999, Container.func_94534_d(2, mcc$spreadKind), 5);
            } else if (mcc$carried() != null) {
                if (mcc$picks(button)) handleMouseClick(slot, id, button, 3);
                else {
                    boolean shift = id != -999 && mcc$shiftHeld();
                    if (shift) shiftClickedSlot = slot != null && slot.getHasStack() ? slot.getStack() : null;
                    handleMouseClick(slot, id, button, shift ? 1 : 0);
                }
            }
        }
        if (mcc$carried() == null) lastClickTime = 0L;
        mcc$spreading = false;
    }

    /** The light over the slot under the pointer, for the hosting screen: a GUI with its own {@code drawGradientRect} draws it. */
    public final void mcc$highlight(Slot slot) {
        int x = slot.xDisplayPosition;
        int y = slot.yDisplayPosition;
        drawGradientRect(x, y, x + 16, y + 16, -2130706433, -2130706433);
    }

    /** The picture in an empty slot, for the hosting screen: a GUI with its own {@code drawTexturedModelRectFromIcon} draws it. */
    public final void mcc$emptySlot(Slot slot) {
        var icon = slot.getBackgroundIconIndex();
        if (icon == null) return;
        zLevel = 100.0F;
        try {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(2896);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3042);
            if (mc != null) mc.getTextureManager().bindTexture(slot.getBackgroundIconTexture());
            drawTexturedModelRectFromIcon(slot.xDisplayPosition, slot.yDisplayPosition, icon, 16, 16);
        } finally {
            zLevel = 0.0F;
        }
    }

    /** True once after a click a transfer area took: the hosting screen does not click a slot with it. */
    public final boolean mcc$takeAreaClick() {
        boolean taken = mcc$areaClicked;
        mcc$areaClicked = false;
        return taken;
    }

    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
    }

    protected abstract void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY);

    /** The slots an item stack is being spread over while dragging (the hosting screen's quick-craft slots, kept in sync). */
    protected final java.util.Set dragSplittingSlots = new java.util.HashSet();
    protected boolean dragSplitting;

    @SuppressWarnings("unchecked")
    public void mcc$setDragSplitting(boolean active, Iterable<Slot> slots) {
        dragSplitting = active;
        dragSplittingSlots.clear();
        if (active) for (Slot s : slots) dragSplittingSlots.add(s);
    }

    /** The kind of split of the drag: 0 even shares, 1 one each. */
    private int dragSplittingLimit;
    /** What stays on the cursor while the carried stack is split. */
    private int dragSplittingRemnant;

    /** The hosting screen's drag, with its kind. */
    public void mcc$setDragSplitting(boolean active, Iterable<Slot> slots, int kind) {
        dragSplittingLimit = kind;
        mcc$setDragSplitting(active, slots);
        if (active) updateDragSplitting();
    }

    /** Works out what stays on the cursor when the carried stack is split over the dragged slots. */
    public void updateDragSplitting() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) mcc$split(ItemStack.mcc$wrap(player.containerMenu.getCarried()));
    }

    private void mcc$split(ItemStack carried) {
        if (carried == null || !dragSplitting) return;
        dragSplittingRemnant = ItemStack.mcc$get$stackSize(carried);
        for (Object o : dragSplittingSlots) {
            Slot slot = (Slot) o;
            ItemStack share = carried.copy();
            int there = slot.getStack() == null ? 0 : ItemStack.mcc$get$stackSize(slot.getStack());
            Container.func_94525_a(dragSplittingSlots, dragSplittingLimit, share, there);
            int size = Math.min(Math.min(ItemStack.mcc$get$stackSize(share), share.getMaxStackSize()), slot.getSlotStackLimit());
            dragSplittingRemnant -= size - there;
        }
    }

    protected boolean isMouseOverSlot(Slot slot, int mouseX, int mouseY) {
        return isPointInRegion(slot.xDisplayPosition, slot.yDisplayPosition, 16, 16, mouseX, mouseY);
    }

    protected boolean isPointInRegion(int x, int y, int w, int h, int mouseX, int mouseY) {
        mouseX -= guiLeft;
        mouseY -= guiTop;
        return mouseX >= x - 1 && mouseX < x + w + 1 && mouseY >= y - 1 && mouseY < y + h + 1;
    }

    /** NEI 1.4.7 / 1.5.2 patched {@code GuiContainer} with a {@code manager} field (see {@link #mcc$get$manager}). */
    public legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager manager;
    /** The manager a stand-in screen was given (the recipe screen of the JEI bridge); other screens get theirs from the manager table. */
    public legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager mcc$manager;

    /** The virtual {@code GuiContainer.manager} of NEI 1.4.7 / 1.5.2: the screen's drawing hub. */
    public static legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager mcc$get$manager(GuiContainer self) {
        if (self != null && self.mcc$manager != null) return self.mcc$manager;
        return legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.getManager(self);
    }

    /** The screen's {@code guihook} manager, made on first use (a table of managers would keep every screen: a manager holds its screen). */
    public legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager mcc$hookManager;

    /** The slot under GUI coordinates (x, y), or null. */
    public Slot mcc$slotAt(int x, int y) {
        return inventorySlots == null ? null : getSlotAtPosition(x, y);
    }

    protected Slot getSlotAtPosition(int x, int y) {
        return mcc$firstAt(x, y);
    }

    private Slot mcc$firstAt(int x, int y) {
        for (Object o : inventorySlots.inventorySlots) {
            Slot s = (Slot) o;
            if (isMouseOverSlot(s, x, y)) return s;
        }
        return null;
    }

    /** 1.7.10's private field of the slot under the pointer, for mods that read it by reflection; kept by {@link #mcc$pointAt}. */
    private Slot theSlot;

    public final void mcc$pointAt(Slot slot) {
        theSlot = slot;
    }

    /** The slot under the pointer, as the hosting modern screen tracks it (1.7.10's private {@code theSlot}). */
    public java.util.function.Supplier<legacyconnector.v1_7_10.net.minecraft.inventory.Slot> mcc$hovered;

    private legacyconnector.v1_7_10.net.minecraft.inventory.Slot mcc$theSlot() {
        return mcc$hovered == null ? null : mcc$hovered.get();
    }

    /**
     * A number key over a slot swaps that slot with the hotbar slot of the key (click mode 2), while the cursor holds nothing; true when it did
     * (1.7.10's {@code checkHotbarKeys}). The hosting screen hands every key to a GUI that overrides {@code keyTyped}, so the swap the modern
     * screen would do itself is done here, where the GUI's own {@code super.keyTyped} call reaches it.
     */
    protected boolean checkHotbarKeys(int key) {
        var player = org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local();
        var slot = mcc$theSlot();
        if (player == null || slot == null || !player.containerMenu.getCarried().isEmpty()) return false;
        var settings = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(mc);
        if (settings == null) return false;
        for (int j = 0; j < 9; j++) {
            if (key == settings.keyBindsHotbar[j].getKeyCode()
                    && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient.hotbarKeyAllowed(this, slot, j, key)) { // coremod place HOTBAR_KEY
                handleMouseClick(slot, slot.slotNumber, j, 2);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    // Bridge accessors for the hosting modern screen.
    public final boolean mcc$pointInRegion(int x, int y, int w, int h, int mouseX, int mouseY) {
        return isPointInRegion(x, y, w, h, mouseX, mouseY);
    }

    public int mcc$guiLeft() {
        return guiLeft;
    }

    public int mcc$guiTop() {
        return guiTop;
    }

    public int mcc$xSize() {
        return xSize;
    }

    public int mcc$ySize() {
        return ySize;
    }

    /** True when the GUI's own initGui never set an origin (it did not call super.initGui): vanilla then leaves guiLeft/guiTop at 0. */
    public boolean mcc$originUnset() {
        return guiLeft == 0 && guiTop == 0;
    }

    public void mcc$setOrigin(int left, int top) {
        this.guiLeft = left;
        this.guiTop = top;
    }

    /** A stand-in of a window the game draws itself: that window's container, size and place, and the slot under the pointer. */
    public final void mcc$standFor(Container shown, int width, int height, int left, int top, Slot pointed) {
        this.inventorySlots = shown;
        this.xSize = width;
        this.ySize = height;
        this.guiLeft = left;
        this.guiTop = top;
        this.theSlot = pointed;
    }

    public void mcc$drawBackground(float partialTicks, int mouseX, int mouseY) {
        drawGuiContainerBackgroundLayer(partialTicks, mouseX, mouseY);
        if (!mcc$inWindow) return;
        // 1.7.10 drew the buttons with the depth test off: nothing the background layer drew (ghost items) hides them
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui != null && !buttonList.isEmpty()) org.kylebeep.legacyconnector.core.client.TooltipOnTop.begin(gui);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    public void mcc$drawForeground(int mouseX, int mouseY) {
        drawGuiContainerForegroundLayer(mouseX, mouseY);
    }

    /** Clicks a slot as the player would; {@code mode}: 0 pickup, 1 quick move, 2 swap, 3 clone, 4 throw, 5 quick craft, 6 pickup all (the server runs the container's slotClick). */
    protected void handleMouseClick(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot, int slotId, int button, int mode) {
        if (slot != null) slotId = slot.slotNumber;
        var mcm = net.minecraft.client.Minecraft.getInstance();
        if (mcm.gameMode == null || mcm.player == null || inventorySlots == null) return;
        if (org.kylebeep.legacyconnector.v1_7_10.client.HostSlotClicks.ownedByHost(inventorySlots.windowId, slotId, mode)) return;
        var types = net.minecraft.world.inventory.ClickType.values();
        mcm.gameMode.handleInventoryMouseClick(inventorySlots.windowId, slotId, button, types[Math.max(0, Math.min(mode, types.length - 1))], org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local());
    }

    /** The hosting screen's entry to a GUI's own {@link #handleMouseClick} override (Applied Energistics' terminals send their own packet for a click on a network slot). */
    public final void mcc$handleMouseClick(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot, int slotId, int button, int mode) {
        handleMouseClick(slot, slotId, button, mode);
    }

    /** NEI's public entry to {@link #handleMouseClick} (it clicks slots for its recipe overlay and item delete). */
    public void sendMouseClick(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot, int slotId, int button, int mode) {
        handleMouseClick(slot, slotId, button, mode);
    }

    /** 1.4.7 to 1.6.4's name of the slot drawing. */
    protected void drawSlotInventory(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
        func_146977_a(slot);
    }

    /** 1.7.10's (SRG) name of the slot drawing. */
    protected void func_146977_a(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
        mcc$drawSlotBase(slot);
    }

    /**
     * Not a legacy name of the slot drawing (1.7.10 has only {@code func_146977_a}): kept for callers, but the layer never calls it, because mods
     * declare their own unrelated {@code drawSlot(Slot)} (Xycraft's GuiGeneric draws a slot's background frame with it; called as the slot
     * drawing, every item and fluid of its GUIs vanished).
     */
    protected void drawSlot(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
        mcc$drawSlotBase(slot);
    }

    /**
     * 1.7.10's slot drawing: the stack through the static {@code itemRender} (item, then its overlay). The hosting screen only calls the
     * legacy slot drawing for a GUI that overrides it (Applied Energistics swaps {@code itemRender} for its own renderer there, whose
     * overlay writes "Craft" on the craftable entries of a terminal, and tints invalid slots). A stack the modern slot drawing can show
     * as is goes back to the host ({@link #mcc$modernSlotDrawer}), which also draws empty slots' background icons and drag previews.
     */
    private void mcc$drawSlotBase(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
        if (slot == null) return;
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack = slot.getStack();
        boolean ownRenderer = itemRender != null && itemRender.getClass() != legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem.class;
        boolean modernCanShow = stack == null || !stack.mcc$modern().isEmpty();
        if (mcc$modernSlotDrawer != null && modernCanShow && !ownRenderer) {
            mcc$modernSlotDrawer.accept(slot);
            return;
        }
        if (stack == null || itemRender == null) return;
        var textures = mc == null ? null : mc.getTextureManager();
        float z = itemRender.zLevel;
        itemRender.zLevel = 100.0F;
        try {
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, textures, stack, slot.xDisplayPosition, slot.yDisplayPosition);
            itemRender.renderItemOverlayIntoGUI(fontRendererObj, textures, stack, slot.xDisplayPosition, slot.yDisplayPosition);
        } finally {
            itemRender.zLevel = z;
        }
    }

    /** Set by the hosting screen: draws a legacy slot the modern way (the matching modern slot's own rendering). */
    public java.util.function.Consumer<legacyconnector.v1_7_10.net.minecraft.inventory.Slot> mcc$modernSlotDrawer;

    /** The hosting screen's entry to the legacy slot drawing (a GUI's {@code drawSlotInventory} / {@code func_146977_a} override). */
    public final void mcc$drawSlot(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
        drawSlotInventory(slot);
    }

    // Members125 batch 3: the accessors NEI's patched GuiContainer of 1.2.5 added

    /** The game instance ({@code mc} of the screen, which NEI's patch exposed as a method). */
    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft mcc125$mc() {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc() {
        return mcc125$mc();
    }

    public legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer fontRenderer() {
        return fontRendererObj;
    }

    public void setZLevel(int level) {
        this.zLevel = level;
    }

    /** NEI's {@code clickSlot(slot, slotId, button, shift)}: a click on a slot, shift as click mode 1. */
    public void clickSlot(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot, int slotId, int button, boolean shift) {
        handleMouseClick(slot, slotId, button, shift ? 1 : 0);
    }

    /**
     * 1.7.10's GuiContainer closed on Escape and on the inventory key, so a screen that handles keys itself (a focused text
     * field of its own) keeps the keystroke by not calling super. The hosting modern screen leaves the inventory key to this method
     * when the legacy GUI overrides keyTyped (a name field would otherwise close the GUI on every "e").
     */
    @Override
    protected void keyTyped(char c, int keyCode) {
        if (keyCode == 0) return;
        // NEI's place for the keys the GUI left over, before the keys that close it: recipes and uses of the transfer area under the mouse
        if (org.kylebeep.legacyconnector.compat.nei.TransferAreas.key(this, keyCode)) return;
        if (org.kylebeep.legacyconnector.compat.nei.ContainerHooks.leftOverKey(this, c, keyCode)) return;
        boolean inventoryKey = false;
        try {
            var settings = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(mc);
            inventoryKey = settings != null && settings.keyBindInventory.getKeyCode() == keyCode;
        } catch (RuntimeException | LinkageError ignored) {
            // no settings yet
        }
        if (keyCode == 1 || inventoryKey) {
            var player = org.kylebeep.legacyconnector.v1_7_10.client.ClientPlayers.local();
            if (player != null) player.closeContainer();
            else super.keyTyped(c, keyCode);
            return;
        }
        // as 1.7.10's GuiContainer.keyTyped after the close checks: hotbar swap, pick block and drop over a slot holding a stack
        checkHotbarKeys(keyCode);
        var slot = mcc$theSlot();
        if (slot != null && slot.getHasStack()) {
            try {
                var settings = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(mc);
                if (settings != null && keyCode == settings.keyBindPickBlock.getKeyCode()) {
                    handleMouseClick(slot, slot.slotNumber, 0, 3);
                } else if (settings != null && keyCode == settings.keyBindDrop.getKeyCode()) {
                    handleMouseClick(slot, slot.slotNumber, isCtrlKeyDown() ? 1 : 0, 4);
                }
            } catch (RuntimeException | LinkageError ignored) {
                // no settings yet
            }
        }
    }

    /**
     * NEI's patched GuiContainer (1.4.7, 1.5.2) added this: a screen overrides it to name what lies under the pointer, and NEI drew the
     * lines as the tooltip. The hosting screen does that (Xycraft's tank and Fabricator tell a tank's content only here, #327).
     */
    public java.util.List handleTooltip(int mouseX, int mouseY, java.util.List currentTip) {
        return currentTip;
    }

    /** NEI's other addition: a screen's changes to the tooltip of the stack under the pointer ({@code stack} null over none). */
    public java.util.List handleItemTooltip(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int mouseX, int mouseY, java.util.List currentTip) {
        return currentTip;
    }

    /** NEI's {@code containerKeyPress(char, key)}: hands a key to the container screen. */
    public void containerKeyPress(char typed, int key) {
        keyTyped(typed, key);
    }
}
