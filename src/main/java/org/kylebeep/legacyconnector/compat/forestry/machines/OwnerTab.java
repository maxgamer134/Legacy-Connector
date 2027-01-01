package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** The tab at the right of a machine's window that names its owner and lets them switch the lock ({@code OwnerLedger}, with its places, colours and speed). */
final class OwnerTab {
    private static final int SMALL = 24, TOP = 8, HEADER = 0xE1C92F, SUBHEADER = 0xAAAFB8, TEXT = 0;
    private static final float SPEED = 8 / 16.667F; // pixels a millisecond: Forestry 4's tab speed
    private static final ResourceLocation PICTURE = new ResourceLocation("forestry:textures/gui/ledger.png");
    private static final ResourceLocation[] LOCKS = {new ResourceLocation("forestry:textures/forestry/atlas/gui/misc/access.shared.png"),
            new ResourceLocation("legacyconnector:textures/gui/forestry_access_viewable.png"),
            new ResourceLocation("legacyconnector:textures/gui/forestry_access_private.png")};
    private static final String[] RULES = {"shared", "restricted", "private"};
    /** Left open: the next window shows it open. */
    private static boolean open;

    private final MachineScreen gui;
    private final MachineAccess access;
    private float width = SMALL, height = SMALL;
    private long last;

    OwnerTab(MachineScreen gui, MachineAccess access) {
        this.gui = gui;
        this.access = access;
    }

    private int widest() {
        return Math.min(124, (gui.width - gui.sizeX()) / 2);
    }

    private int highest(boolean own) {
        return own ? 60 : 36;
    }

    private void move(boolean own) {
        long now = System.currentTimeMillis();
        int w = Math.max(SMALL, widest()), h = highest(own);
        if (last == 0 && open) {
            width = w;
            height = h;
        }
        float by = last == 0 ? 0 : (now - last) * SPEED;
        last = now;
        width = open ? Math.min(w, width + by) : Math.max(SMALL, width - by);
        height = open ? Math.min(h, height + by) : Math.max(SMALL, height - by);
    }

    private boolean isOpened() {
        return width >= Math.max(SMALL, widest());
    }

    /** {@code left}, {@code top}: the window's upper right corner. */
    void draw(FontRenderer font, int left, int top, boolean own) {
        if (access.owner() == null) return;
        move(own);
        int x = left, y = top + TOP, w = Math.round(width), h = Math.round(height);
        GL11.glColor4f(1, 1, 1, 1);
        gui.bind(PICTURE);
        gui.drawTexturedModalRect(x, y + 4, 0, 256 - h + 4, 4, h - 4);
        gui.drawTexturedModalRect(x + 4, y, 256 - w + 4, 0, w - 4, 4);
        gui.drawTexturedModalRect(x, y, 0, 0, 4, 4);
        gui.drawTexturedModalRect(x + 4, y + 4, 256 - w + 4, 256 - h + 4, w - 4, h - 4);
        lock(x + 3, y + 4);
        if (!isOpened()) return;
        font.drawStringWithShadow(StatCollector.translateToLocal("for.gui.owner"), x + 22, y + 8, HEADER);
        font.drawString(access.owner().getName(), x + 22, y + 20, TEXT);
        if (!own) return;
        font.drawStringWithShadow(StatCollector.translateToLocal("for.gui.access") + ":", x + 22, y + 32, SUBHEADER);
        lock(x + 20, y + 40);
        font.drawString(StatCollector.translateToLocal("legacyconnector.forestry.access." + RULES[access.access()]), x + 38, y + 44, TEXT);
    }

    private void lock(int x, int y) {
        GL11.glColor4f(1, 1, 1, 1);
        gui.bind(LOCKS[access.access()]);
        gui.drawPicture(x, y, 16);
    }

    /** Whether the place, counted from the window's upper right corner, is on the tab. */
    boolean holds(int x, int y) {
        return access.owner() != null && x >= 0 && x <= width && y >= TOP && y <= TOP + Math.round(height);
    }

    /** Left click on the tab; true when it was on the lock, which the server switches. */
    boolean click(int y, boolean own) {
        if (own && isOpened() && y >= TOP + 44 && y <= TOP + 56) return true;
        open = !open;
        return false;
    }

    String tooltip() {
        return StatCollector.translateToLocal("for.gui.owner") + ": " + access.owner().getName();
    }
}
