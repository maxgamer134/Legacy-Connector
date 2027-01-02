package org.kylebeep.legacyconnector.vb1_7_3.client;

import legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeyPairing;
import org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Menu;
import org.kylebeep.legacyconnector.vb1_7_3.LegacyMenuGeometryB173;
import org.kylebeep.legacyconnector.vb1_7_3.MenusB173;
import org.slf4j.LoggerFactory;

/**
 * The modern screen of a {@link LegacyB173Menu}: the mod's {@code GuiContainer} draws background, labels and buttons (its {@code drawScreen}),
 * the modern screen the slots, items, carried stack and tooltips, and handles slot clicks. Without a legacy GUI (a ModLoaderMp container,
 * or a GUI that failed) a plain panel with the slots is drawn.
 */
public class LegacyB173Screen extends AbstractContainerScreen<LegacyB173Menu> implements org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    public Object gapSubject() {
        return gui;
    }

    private final HandledScreen gui;
    /** The original screen this one shows, or null when the server draws it. */
    public HandledScreen mcc$gui() { return gui; }
    private boolean failed;
    private final LegacyKeyPairing keys = new LegacyKeyPairing();
    private boolean backgroundPrepared;

    public LegacyB173Screen(LegacyB173Menu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.gui = menu.gui() instanceof HandledScreen hs ? hs : null;
        this.imageWidth = menu.backgroundWidth();
        this.imageHeight = menu.backgroundHeight();
    }

    /** The original screen replaced Beta's {@code GuiContainer.drawScreen} and drew its slots' tooltips itself (or none). */
    private boolean ownSlots() {
        if (remote != null) return remote.getBoolean("ownSlots");
        return live() && !gui.mcc$drewSlots;
    }

    /** Alone in its world, the game stands still while a screen that says so is open. */
    @Override
    public boolean isPauseScreen() {
        try {
            return live() && gui.shouldPause();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private boolean live() {
        return gui != null && !failed;
    }

    private void fail(String what, Throwable e) {
        if (failed) return;
        failed = true;
        LoggerFactory.getLogger("LegacyConnector/b1.7.3").error("b1.7.3 GUI {} failed in {}; drawn as a plain panel", gui.getClass().getName(), what, e);
    }

    /** A frame of this menu's original screen drawn by the server, when the client could not make the screen itself. */
    private net.minecraft.nbt.CompoundTag remote;
    private boolean remoteRequested;
    private int lastMouseX, lastMouseY;

    void remoteFrame(net.minecraft.nbt.CompoundTag frame) { remote = frame; }

    private void sendRemote(String action, java.util.function.Consumer<net.minecraft.nbt.CompoundTag> values) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("id", remote == null ? 0 : remote.getInt("id"));
        tag.putInt("menu", menu.containerId);
        tag.putString("action", action);
        tag.putInt("width", width); tag.putInt("height", height); tag.putInt("x", lastMouseX); tag.putInt("y", lastMouseY);
        values.accept(tag);
        ServerGuiScreenB173.toServer.accept(tag);
    }

    @Override
    protected void init() {
        super.init();
        MenusB173.trace("screen for menu {} shown ({}x{} at {},{})", menu.containerId, imageWidth, imageHeight, leftPos, topPos);
        // no screen of its own: the server, which made the original one, draws it (a dedicated server's trader screen)
        if (gui == null && minecraft != null && minecraft.getSingleplayerServer() == null) {
            var metrics = new int[256];
            for (int i = 0; i < metrics.length; i++) metrics[i] = font.width(Character.toString((char) i));
            String action = remoteRequested && remote != null ? "resize" : "attach";
            sendRemote(action, tag -> tag.putIntArray("metrics", metrics));
            remoteRequested = true;
        }
        if (!live()) return;
        try {
            gui.init(legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$instance(), width, height);
        } catch (RuntimeException | LinkageError e) {
            fail("initGui", e);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        if (live()) {
            ClientGuiB173.begin(g);
            try {
                gui.mcc$drewSlots = false;
                gui.render(mouseX, mouseY, partialTick);
            } catch (RuntimeException | LinkageError e) {
                fail("drawScreen", e);
            } finally {
                ClientGuiB173.end();
            }
        }
        if (!live()) {
            if (remote != null) ServerGuiScreenB173.draw(g, remote);
            else plainPanel(g);
        }
    }

    /** A vanilla-like panel with a frame for every slot. */
    private void plainPanel(GuiGraphics g) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        g.renderOutline(x, y, imageWidth, imageHeight, 0xFF555555);
        for (var slot : menu.slots) {
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF8B8B8B);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF555555);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        if (!live() || ownSlots()) return;
        lateHover = net.minecraft.world.item.ItemStack.EMPTY;
        for (var slot : menu.lateSlots()) {
            var legacy = slot.getStack();
            var stack = legacy == null ? net.minecraft.world.item.ItemStack.EMPTY : org.kylebeep.legacyconnector.vb1_7_3.StacksB173.toModern(legacy);
            if (!stack.isEmpty()) {
                g.renderItem(stack, slot.x, slot.y);
                g.renderItemDecorations(font, stack, slot.x, slot.y);
            }
            if (isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY)) {
                renderSlotHighlight(g, slot.x, slot.y, 0);
                lateHover = stack;
            }
        }
    }

    /** What the late slot under the mouse holds ({@link LegacyB173Menu#lateSlots}). */
    private net.minecraft.world.item.ItemStack lateHover = net.minecraft.world.item.ItemStack.EMPTY;

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        lastMouseX = mouseX; lastMouseY = mouseY;
        if(live()){
            // AbstractContainerScreen snapshots its origin before renderBackground. Let the original
            // draw once and publish any late size change before native slots and hitboxes use that origin.
            var geometry=LegacyMenuGeometryB173.afterDraw(gui,width,height,
                    ()->super.renderBackground(g,mouseX,mouseY,partialTick));
            if(live()){
                imageWidth=geometry.width();imageHeight=geometry.height();
                leftPos=geometry.left();topPos=geometry.top();
            }
            backgroundPrepared=true;
        }
        try{
            super.render(g, mouseX, mouseY, partialTick);
            if (!ownSlots()) {
                renderTooltip(g, mouseX, mouseY);
                if (!lateHover.isEmpty() && menu.getCarried().isEmpty()) g.renderTooltip(font, lateHover, mouseX, mouseY);
            }
        }finally{backgroundPrepared=false;}
        }
    }

    @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float partialTick){
        if(!backgroundPrepared)super.renderBackground(g,mouseX,mouseY,partialTick);
    }

    /**
     * A screen handed over from the integrated server edits the server player's legacy view on this thread (a trade takes coins and gives
     * goods through {@code player.inventory}). Beta had one player object; here the view's changes are written to the native player on the
     * server thread, bounded so a stalled server cannot hang the screen.
     */
    public static void commitPlayer() {
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        var server = minecraft == null ? null : minecraft.getSingleplayerServer();
        if (server == null || minecraft.player == null) return;
        var id = minecraft.player.getUUID();
        try {
            server.submit(() -> {
                var player = server.getPlayerList().getPlayer(id);
                var view = player == null ? null : org.kylebeep.legacyconnector.vb1_7_3.PlayerViewB173.existing(player);
                if (view != null) view.writeBack();
            }).get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("b1.7.3 screen changes to the player could not be written back: {}", e.toString());
        }
    }

    @Override
    protected void containerTick() {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        keys.flush(this::typed);
        if (remote != null) sendRemote("tick", tag -> {});
        if (!live()) return;
        try {
            gui.mcc$tick(() -> net.minecraft.client.Minecraft.getInstance().screen);
        } catch (RuntimeException | LinkageError e) {
            fail("updateScreen", e);
        }
        }
    }

    /** Whether the original screen lets clicks reach its slots: null until a click shows it (a locked chest's screen swallows every click). */
    private Boolean slotsClickable;
    private boolean swallowedPress;

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        swallowedPress = false;
        if (remote != null) {
            // the server's screen decides: its own handler (a trade) or the slot click Beta's GuiContainer made, run on the server
            lastMouseX = (int) mouseX; lastMouseY = (int) mouseY;
            boolean shift = hasShiftDown();
            sendRemote("press", tag -> { tag.putInt("button", button); tag.putBoolean("shift", shift); });
            swallowedPress = true;
            return true;
        }
        if (live()) {
            try {
                boolean reached = gui.mcc$clickReachesSlots((int) mouseX, (int) mouseY, button);
                commitPlayer();
                slotsClickable = reached;
                // Beta clicked slots in GuiContainer.mouseClicked; a screen that never calls it keeps its slots shut
                if (!reached) { swallowedPress = true; return true; }
            } catch (RuntimeException | LinkageError e) {
                fail("mouseClicked", e);
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
        }
    }

    /** Beta's handleMouseInput sent every movement to mouseMovedOrUp with button -1 (a server's own screen has no movements). */
    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (remote == null && live()) {
            try (var serverReads = legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()) {
                gui.mcc$mouseReleased((int) mouseX, (int) mouseY, -1);
            } catch (RuntimeException | LinkageError e) {
                fail("mouseMovedOrUp", e);
            }
        }
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        if (swallowedPress) return true;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
    }

    /** Slot keys (hotbar swap, drop) were not in Beta: they act only for a screen whose clicks reach its slots. */
    @Override
    protected void slotClicked(net.minecraft.world.inventory.Slot slot, int slotId, int button, net.minecraft.world.inventory.ClickType type) {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        if (remote != null || live() && !Boolean.TRUE.equals(slotsClickable)) return;
        super.slotClicked(slot, slotId, button, type);
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        if (remote != null) {
            lastMouseX = (int) mouseX; lastMouseY = (int) mouseY;
            sendRemote("release", tag -> tag.putInt("button", button));
            swallowedPress = false;
            return true;
        }
        if (live()) {
            try {
                gui.mcc$mouseReleased((int) mouseX, (int) mouseY, button);
                commitPlayer();
            } catch (RuntimeException | LinkageError e) {
                fail("mouseMovedOrUp", e);
            }
        }
        if (swallowedPress) { swallowedPress = false; return true; }
        return super.mouseReleased(mouseX, mouseY, button);
        }
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        if (remote != null || live()) KeysB173.press(keys, key, modifiers, this::typed);
        return super.keyPressed(key, scanCode, modifiers);
        }
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        if (remote != null || live()) {
            keys.character(c, this::typed);
            return true;
        }
        return super.charTyped(c, modifiers);
        }
    }

    /** One key with its character, for the screen on the server or the one here. */
    private void typed(char c, int code) {
        if (remote != null) sendRemote("key", tag -> ServerGuiScreenB173.putKey(tag, c, code));
        if (live()) legacyKey(c, code);
    }

    private void legacyKey(char c, int code) {
        legacyconnector.vb1_7_3.org.lwjgl.input.Keyboard.mcc$setEvent(code, true, c);
        try {
            gui.mcc$keyPressed(c, code);
            commitPlayer();
        } catch (RuntimeException | LinkageError e) {
            fail("keyTyped", e);
        } finally {
            legacyconnector.vb1_7_3.org.lwjgl.input.Keyboard.mcc$setEvent(0, false, '\u0000');
        }
    }

    @Override
    public void removed() {
        try(var serverReads=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$serverReads()){
        super.removed();
        keys.clear();
        if (!live()) return;
        try {
            gui.removed();
        } catch (RuntimeException | LinkageError e) {
            fail("onGuiClosed", e);
        }
        }
    }
}
