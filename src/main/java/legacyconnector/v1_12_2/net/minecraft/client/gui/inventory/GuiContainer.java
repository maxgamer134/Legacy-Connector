package legacyconnector.v1_12_2.net.minecraft.client.gui.inventory;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * 1.12.2 container screen, hosted by a modern container screen ({@code LegacyContainerScreen1122}). Its {@link #drawScreen} runs the modern
 * container rendering, which calls back for the legacy background layer (then the buttons) and foreground layer around the slots, so the
 * usual override ({@code drawDefaultBackground(); super.drawScreen(..); renderHoveredToolTip(..)}) draws as in 1.12. Slot clicking and
 * dragging are modern.
 */
public abstract class GuiContainer extends GuiScreen implements org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.FieldSync {
    public static final ResourceLocation INVENTORY_BACKGROUND = new ResourceLocation("textures/gui/container/inventory.png");
    protected int xSize = 176;
    protected int ySize = 166;
    public Container inventorySlots;
    protected int guiLeft;
    protected int guiTop;
    protected Slot hoveredSlot;
    private boolean ignoreMouseUp;
    private int dragSplittingButton;
    protected boolean dragSplitting;
    protected final Set<Slot> dragSplittingSlots = new HashSet<>();
    protected ItemStack draggedStack = ItemStack.EMPTY;
    protected boolean doubleClick;
    /** The count left on the cursor after a drag split (shown on the carried stack). */
    protected int dragSplittingRemnant;
    protected boolean isRightMouseClick;
    /** Touchscreen mode: a stack flying back to its slot, where it started and when. The modern screen animates its own. */
    protected ItemStack returningStack = ItemStack.EMPTY;
    protected Slot returningStackDestSlot;
    protected long returningStackTime;
    /** Touchscreen mode: the slot a stack is being taken from (kept by the actual screen). */
    private Slot clickedSlot;
    /** The kind of drag split (0 even, 1 one each, 2 clone). */
    protected int dragSplittingLimit;
    protected int touchUpX;
    protected int touchUpY;

    /** Draws a stack with its count (or {@code altText}) at a GUI position, raised above the slots as the carried stack is. */
    protected void drawItemStack(ItemStack stack, int x, int y, String altText) {
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui == null || stack == null || stack.isEmpty()) return;
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        gui.pose().pushPose();
        gui.pose().translate(0.0F, 0.0F, 232.0F);
        gui.renderItem(modern, x, y);
        gui.renderItemDecorations(net.minecraft.client.Minecraft.getInstance().font, modern, x, y - (draggedStack.isEmpty() ? 0 : 8), altText);
        gui.pose().popPose();
    }

    /** The hosting screen's own drawing of one slot, while it draws the slots through an overriding GUI's drawSlot. */
    public java.util.function.Consumer<Slot> mcc$modernSlotDrawer;

    /**
     * Draws a slot's stack (or its empty-slot sprite) at the slot's position relative to the GUI. Forge made it overridable, and
     * drawScreen drew every slot through it; the hosting screen does that for a GUI that overrides it, and this base draws the slot the
     * modern way (drag-split counts included).
     */
    protected void drawSlot(Slot slotIn) {
        if (mcc$modernSlotDrawer != null && slotIn != null) {
            mcc$modernSlotDrawer.accept(slotIn);
            return;
        }
        var gui = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.gui();
        if (gui == null || slotIn == null) return;
        ItemStack stack = slotIn.getStack();
        if (stack.isEmpty()) {
            String sprite = slotIn.getSlotTexture();
            if (sprite != null) {
                var atlas = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
                gui.blit(slotIn.xPos, slotIn.yPos, 0, 16, 16, atlas.apply(net.minecraft.resources.ResourceLocation.parse(sprite)));
            }
            return;
        }
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        gui.renderItem(modern, slotIn.xPos, slotIn.yPos);
        gui.renderItemDecorations(net.minecraft.client.Minecraft.getInstance().font, modern, slotIn.xPos, slotIn.yPos);
    }

    /** What the hosting modern screen does for the legacy screen. */
    public interface Host {
        void mcc$renderContainer(int mouseX, int mouseY, float partialTicks);

        void mcc$renderTooltip(int mouseX, int mouseY);

        Slot mcc$hoveredSlot();

        net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> mcc$containerScreen();
    }

    private Host mcc$host;

    /** Keep legacy reflective container input state backed by the actual screen handling clicks. */
    @Override
    public void mcc$beforeFieldRead(java.lang.reflect.Field field) {
        if (field.getDeclaringClass() != GuiContainer.class || mcc$host == null) return;
        var screen = mcc$host.mcc$containerScreen();
        if (screen == null) return;
        var owner = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class;
        switch (field.getName()) {
            case "ignoreMouseUp" -> ignoreMouseUp = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(owner, screen, "skipNextRelease");
            case "dragSplitting" -> dragSplitting = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getBoolean(owner, screen, "isQuickCrafting");
            case "dragSplittingButton" -> dragSplittingButton = org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(owner, screen, "quickCraftingButton");
            case "clickedSlot" -> clickedSlot = mcc$legacySlot((net.minecraft.world.inventory.Slot) org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(owner, screen, "clickedSlot"));
        }
    }

    /** The container's own slot at the place of a slot of the hosting menu. */
    private Slot mcc$legacySlot(net.minecraft.world.inventory.Slot modern) {
        int at = modern == null || inventorySlots == null ? -1 : modern.index;
        return at >= 0 && at < inventorySlots.inventorySlots.size() ? inventorySlots.inventorySlots.get(at) : null;
    }

    @Override
    public void mcc$afterFieldWrite(java.lang.reflect.Field field) {
        if (field.getDeclaringClass() != GuiContainer.class || mcc$host == null) return;
        var screen = mcc$host.mcc$containerScreen();
        if (screen == null) return;
        var owner = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class;
        switch (field.getName()) {
            case "ignoreMouseUp" -> org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(owner, screen, "skipNextRelease", ignoreMouseUp);
            case "dragSplitting" -> org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(owner, screen, "isQuickCrafting", dragSplitting);
            case "dragSplittingButton" -> org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(owner, screen, "quickCraftingButton", dragSplittingButton);
            case "clickedSlot" -> org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(owner, screen, "clickedSlot",
                    clickedSlot == null || clickedSlot.slotNumber >= screen.getMenu().slots.size() ? null : screen.getMenu().slots.get(clickedSlot.slotNumber));
        }
    }

    public GuiContainer(Container inventorySlotsIn) {
        this.inventorySlots = inventorySlotsIn;
        this.allowUserInput = true;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.guiLeft = (this.width - this.xSize) / 2;
        this.guiTop = (this.height - this.ySize) / 2;
    }

    /** Draws the container: legacy background, buttons, slots, legacy foreground and the carried stack (through the modern screen). */
    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        hoveredSlot = mcc$host == null ? null : mcc$host.mcc$hoveredSlot();
        if (mcc$host != null) mcc$host.mcc$renderContainer(mouseX, mouseY, partialTicks);
        else super.drawScreen(mouseX, mouseY, partialTicks);
        // vanilla called this after the background and again between the slots and the foreground layer, at the container's corner: mods' mixins draw
        // at the second one (here the container is complete by then)
        boolean lighting = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.isLightingEnabled();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) guiLeft, (float) guiTop, 0.0F);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setLighting(lighting);
    }

    /** The tooltip of the stack under the mouse when nothing is carried. */
    protected void renderHoveredToolTip(int mouseX, int mouseY) {
        if (mcc$host == null) return;
        // 1.12 drew it through renderToolTip: a GUI that overrides that shows its own lines for the slot
        if (org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122.overrides(this, "renderToolTip",
                legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, int.class, int.class) || mcc$ownTooltip()) {
            Slot hovered = mcc$host.mcc$hoveredSlot();
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (hovered != null && hovered.getHasStack() && player != null && player.containerMenu.getCarried().isEmpty()) {
                renderToolTip(hovered.getStack(), mouseX, mouseY);
                return;
            }
        }
        mcc$host.mcc$renderTooltip(mouseX, mouseY);
    }

    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
    }

    protected abstract void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY);

    protected boolean isMouseOverSlot(Slot slotIn, int mouseX, int mouseY) {
        return isPointInRegion(slotIn.xPos, slotIn.yPos, 16, 16, mouseX, mouseY);
    }

    protected boolean isPointInRegion(int rectX, int rectY, int rectWidth, int rectHeight, int pointX, int pointY) {
        pointX -= guiLeft;
        pointY -= guiTop;
        return pointX >= rectX - 1 && pointX < rectX + rectWidth + 1 && pointY >= rectY - 1 && pointY < rectY + rectHeight + 1;
    }

    /** The light over the slot under the pointer, for the hosting screen: a GUI with its own {@code drawGradientRect} draws it. */
    public final void mcc$highlight(Slot slot) {
        drawGradientRect(slot.xPos, slot.yPos, slot.xPos + 16, slot.yPos + 16, -2130706433, -2130706433);
    }

    /** {@link #isMouseOverSlot} for the hosting screen. */
    public final boolean mcc$overSlot(Slot slot, int mouseX, int mouseY) {
        return isMouseOverSlot(slot, mouseX, mouseY);
    }

    public final boolean mcc$pointInRegion(int x, int y, int w, int h, int mouseX, int mouseY) {
        return isPointInRegion(x, y, w, h, mouseX, mouseY);
    }

    protected Slot getSlotAtPosition(int x, int y) {
        for (Slot s : inventorySlots.inventorySlots) if (isMouseOverSlot(s, x, y) && s.isEnabled()) return s;
        return null;
    }

    protected boolean hasClickedOutside(int mouseX, int mouseY, int left, int top) {
        return mouseX < left || mouseY < top || mouseX >= left + xSize || mouseY >= top + ySize;
    }

    /** The hosting screen clicks the slots, when a press or release comes this far. */
    public final org.kylebeep.legacyconnector.core.client.WindowClicks mcc$clicks = new org.kylebeep.legacyconnector.core.client.WindowClicks();

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        mcc$clicks.reached();
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        mcc$clicks.reached();
        super.mouseReleased(mouseX, mouseY, state);
    }

    /** The screen's own answer for a click, asked by the hosting screen as mouseClicked and mouseReleased did. */
    public boolean mcc$clickedOutside(int mouseX, int mouseY) {
        return hasClickedOutside(mouseX, mouseY, guiLeft, guiTop);
    }

    public final void mcc$handleMouseClick(Slot slotIn, int slotId, int mouseButton, ClickType type) {
        handleMouseClick(slotIn, slotId, mouseButton, type);
    }

    /** Clicks a slot as the player would (the server runs the container's slotClick). */
    protected void handleMouseClick(Slot slotIn, int slotId, int mouseButton, ClickType type) {
        if (slotIn != null) slotId = slotIn.slotNumber;
        var mcm = net.minecraft.client.Minecraft.getInstance();
        if (mcm.gameMode == null || mcm.player == null) return;
        mcm.gameMode.handleInventoryMouseClick(inventorySlots.windowId, slotId, mouseButton, type == null ? net.minecraft.world.inventory.ClickType.PICKUP : type.mcc$modern(), mcm.player);
    }

    /** Escape and the inventory key close the screen; the hotbar keys swap the hovered slot; the drop key throws its stack. */
    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        var mcm = net.minecraft.client.Minecraft.getInstance();
        if (keyCode == 1 || keyMatches(mcm.options.keyInventory, keyCode)) {
            if (mcm.player != null) mcm.player.closeContainer();
            else mc.displayGuiScreen(null);
            return;
        }
        checkHotbarKeys(keyCode);
        Slot hovered = mcc$host == null ? hoveredSlot : mcc$host.mcc$hoveredSlot();
        if (hovered != null && hovered.getHasStack()) {
            if (keyMatches(mcm.options.keyPickItem, keyCode)) handleMouseClick(hovered, hovered.slotNumber, 0, ClickType.CLONE);
            else if (keyMatches(mcm.options.keyDrop, keyCode)) handleMouseClick(hovered, hovered.slotNumber, isCtrlKeyDown() ? 1 : 0, ClickType.THROW);
        }
    }

    private static boolean keyMatches(net.minecraft.client.KeyMapping mapping, int legacyKey) {
        if (legacyKey <= 0) return false;
        int glfw = org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.toGlfw(legacyKey);
        return glfw > 0 && mapping.matches(glfw, 0);
    }

    protected boolean checkHotbarKeys(int keyCode) {
        var mcm = net.minecraft.client.Minecraft.getInstance();
        Slot hovered = mcc$host == null ? hoveredSlot : mcc$host.mcc$hoveredSlot();
        if (mcm.player == null || mcm.player.containerMenu.getCarried().isEmpty() == false || hovered == null) return false;
        for (int i = 0; i < 9; ++i) {
            if (keyMatches(mcm.options.keyHotbarSlots[i], keyCode)) {
                handleMouseClick(hovered, hovered.slotNumber, i, ClickType.SWAP);
                return true;
            }
        }
        return false;
    }

    @Override
    public void onGuiClosed() {
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
    }

    public Slot getSlotUnderMouse() {
        return mcc$host == null ? hoveredSlot : mcc$host.mcc$hoveredSlot();
    }

    public int getGuiLeft() {
        return guiLeft;
    }

    public int getGuiTop() {
        return guiTop;
    }

    public int getXSize() {
        return xSize;
    }

    public int getYSize() {
        return ySize;
    }

    // ------------------------------------------------------------------ the hosting modern screen

    public void mcc$attach(Host host) {
        this.mcc$host = host;
    }

    public int mcc$xSize() {
        return xSize;
    }

    public int mcc$ySize() {
        return ySize;
    }

    public void mcc$setSize(int xSize, int ySize) {
        this.xSize = xSize;
        this.ySize = ySize;
    }

    @Override
    public void mcc$twinOf(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen view) {
        super.mcc$twinOf(view);
        if (view instanceof GuiContainer shown) {
            mcc$setSize(shown.xSize, shown.ySize);
            mcc$setOrigin(shown.guiLeft, shown.guiTop);
        }
    }

    public void mcc$setOrigin(int left, int top) {
        this.guiLeft = left;
        this.guiTop = top;
    }

    /** The legacy background layer and then, as GuiScreen.drawScreen does, the buttons and labels. */
    public void mcc$drawBackground(float partialTicks, int mouseX, int mouseY) {
        drawGuiContainerBackgroundLayer(partialTicks, mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    public void mcc$drawForeground(int mouseX, int mouseY) {
        // 1.12's drawScreen drew every slot (between the background and the foreground layer) with its private drawSlot, which set zLevel
        // and itemRender.zLevel to 100 and back to 0: whatever a screen left in them before, the foreground started at 0. The modern
        // screen draws the slots here, so the reset is done for it. OpenComputers raises zLevel by one per slot and lowers it again only
        // for empty ones; without the reset it grew every frame and its background was drawn over the slot items, labels and buttons.
        if (inventorySlots != null && !inventorySlots.inventorySlots.isEmpty()) {
            zLevel = 0.0F;
            if (itemRender != null) itemRender.zLevel = 0.0F;
        }
        if (org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SLOT_OVERLAYS.listed()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.fire(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SLOT_OVERLAYS, this); // coremod hook site (no-op unless listed): after the slots, before the foreground
        drawGuiContainerForegroundLayer(mouseX, mouseY);
        mcc$post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiContainerEvent.DrawForeground(this, mouseX, mouseY));
        for (var b : buttonList) {
            if (b.isMouseOver()) {
                b.drawButtonForegroundLayer(mouseX - guiLeft, mouseY - guiTop);
                break;
            }
        }
    }

    /** The GUI's drawSlot, for the hosting screen. */
    public final void mcc$drawSlot(Slot slot) {
        drawSlot(slot);
    }

    /** The hosting screen's drag, with its kind (see {@link #dragSplittingLimit}). */
    public void mcc$setDragSplitting(boolean active, Iterable<Slot> slots, int kind) {
        dragSplittingLimit = kind;
        mcc$setDragSplitting(active, slots);
        updateDragSplitting();
    }

    /** Works out what stays on the cursor when the carried stack is split over the dragged slots ({@link #dragSplittingRemnant}). */
    public void updateDragSplitting() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (!dragSplitting || player == null || player.containerMenu.getCarried().isEmpty()) return;
        dragSplittingRemnant = mcc$remnant(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(player.containerMenu.getCarried()));
    }

    private int mcc$remnant(ItemStack carried) {
        if (dragSplittingLimit == 2) return carried.getMaxStackSize(); // creative's middle button fills every slot from nothing
        int left = carried.getCount();
        for (Slot slot : dragSplittingSlots) {
            ItemStack share = carried.copy();
            int before = slot.getStack().isEmpty() ? 0 : slot.getStack().getCount();
            Container.computeStackSize(dragSplittingSlots, dragSplittingLimit, share, before);
            int after = Math.min(share.getCount(), Math.min(share.getMaxStackSize(), slot.getItemStackLimit(share)));
            left -= after - before;
        }
        return left;
    }

    public void mcc$setDragSplitting(boolean active, Iterable<Slot> slots) {
        dragSplitting = active;
        dragSplittingSlots.clear();
        if (active) for (Slot s : slots) dragSplittingSlots.add(s);
    }
}
