package org.kylebeep.legacyconnector.client.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Moves legacy HUD overlays by hand: every overlay a legacy mod has drawn this session is a box where it shows now (the HUD itself stays
 * visible behind the screen). Drag a box to place it, right-click it to give it back to the automatic layout. Each box is one mod's
 * overlays that belong together (see {@link HudLayout}), drawn as the pieces they cover; grey ones stay where their mod draws them unless
 * dragged (they follow the crosshair, or also draw over most of the screen). A box without fill is an overlay that has not drawn this
 * session, where it was in an earlier one. Handlers that have never drawn have no place yet: the "Not seen yet" button lists them.
 */
public final class HudLayoutScreen extends Screen {
    private static final int MANUAL = 0xFFFFD040, MOVED = 0xFF40D0FF, IN_PLACE = 0xFFFFFFFF, PINNED = 0xFFB0B0B0;

    private final Screen parent;
    private List<HudLayout.Cluster> boxes = new ArrayList<>();
    private HudLayout.Cluster dragging;
    private double dragX, dragY;
    private int startDx, startDy;
    private List<String> unseen = List.of();
    private boolean listing;
    private int scroll;

    public HudLayoutScreen(Screen parent) {
        super(Component.translatableWithFallback("legacyconnector.hud.title", "Legacy HUD layout"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudLayout.recall();
        boxes = HudLayout.cluster(System.currentTimeMillis(), width, height, true);
        unseen = HudLayout.unseen();
        listing &= !unseen.isEmpty();
        if (!unseen.isEmpty()) {
            addRenderableWidget(Button.builder(Component.translatableWithFallback("legacyconnector.hud.unseen", "Not seen yet: %s", unseen.size()), b -> {
                listing = !listing;
                scroll = 0;
            }).bounds(width / 2 - 60, 18, 120, 20).build());
        }
        int y = height - 26;
        addRenderableWidget(Button.builder(autoLabel(), b -> {
            HudLayout.setAuto(!HudLayout.auto());
            b.setMessage(autoLabel());
        }).bounds(width / 2 - 154, y, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatableWithFallback("legacyconnector.hud.reset", "Reset all"), b -> HudLayout.resetAll())
                .bounds(width / 2 - 50, y, 100, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 + 54, y, 100, 20).build());
    }

    private static Component autoLabel() {
        return Component.translatableWithFallback("legacyconnector.hud.auto", "Auto arrange: %s",
                HudLayout.auto() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    /** Where a box's pieces show: where its mod draws them plus the offset it has now. */
    private static List<int[]> shown(HudLayout.Cluster c) {
        HudLayout.Overlay o = c.members.get(0);
        return HudLayout.shifted(c.pieces, o.dx, o.dy);
    }

    @Override
    public void tick() {
        if (dragging == null) boxes = HudLayout.cluster(System.currentTimeMillis(), width, height, true);
    }

    @Override
    public void renderBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        // no blur: the overlays being placed are the HUD behind this screen
        g.fill(0, 0, width, height, 0x30000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractRenderState(g, mouseX, mouseY, partial);
        g.centeredText(font, title, width / 2, 6, 0xFFFFFF);
        if (listing) {
            renderUnseen(g);
            return;
        }
        if (boxes.isEmpty()) {
            g.centeredText(font, Component.translatableWithFallback("legacyconnector.hud.none",
                    "No legacy HUD overlay has been drawn yet: play a while, then come back"), width / 2, height / 2 - 4, 0xFFFFFF);
            return;
        }
        HudLayout.Cluster hover = null;
        for (HudLayout.Cluster c : boxes) {
            HudLayout.Overlay o = c.members.get(0);
            int color = c.manual ? MANUAL : (o.dx | o.dy) != 0 ? MOVED : c.pinned ? PINNED : IN_PLACE;
            for (int[] r : shown(c)) {
                if (seen(c)) g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], (color & 0x00FFFFFF) | 0x30000000);
                g.outline(r[0], r[1], r[2], r[3], color);
            }
            if (inside(c, mouseX, mouseY)) hover = c;
        }
        if (hover != null) {
            List<Component> lines = new ArrayList<>();
            for (HudLayout.Overlay o : hover.members) lines.add(Component.literal(o.label));
            if (!seen(hover)) {
                lines.add(Component.translatableWithFallback("legacyconnector.hud.remembered", "Not drawn yet this session: shown where it was last time")
                        .withStyle(s -> s.withColor(0xA0A0A0)));
            }
            lines.add(Component.translatableWithFallback("legacyconnector.hud.hint", "Drag to move, right-click to reset").withStyle(s -> s.withColor(0xA0A0A0)));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    /** Whether the cluster has drawn this session. */
    private static boolean seen(HudLayout.Cluster c) {
        for (HudLayout.Overlay o : c.members) if (o.lastDrawn != 0) return true;
        return false;
    }

    private int listRows() {
        return Math.max(1, (height - 34 - 58) / 10);
    }

    private void renderUnseen(GuiGraphicsExtractor g) {
        int rows = listRows(), w = Math.min(width - 20, 340), x = (width - w) / 2, y = 42;
        g.fill(x, y, x + w, y + 16 + rows * 10, 0xD0101010);
        g.drawString(font, Component.translatableWithFallback("legacyconnector.hud.unseen.hint", "These have a HUD handler but have not drawn anything yet"),
                x + 4, y + 3, 0xA0A0A0);
        for (int i = 0; i < rows && scroll + i < unseen.size(); i++) {
            g.drawString(font, font.plainSubstrByWidth(unseen.get(scroll + i), w - 8), x + 4, y + 15 + i * 10, 0xFFFFFF);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (!listing) return super.mouseScrolled(x, y, scrollX, scrollY);
        scroll = Math.max(0, Math.min(scroll - (int) Math.signum(scrollY) * 3, unseen.size() - listRows()));
        return true;
    }

    private static boolean inside(HudLayout.Cluster c, double x, double y) {
        // a little margin: thin pieces (a one-pixel bar, a line of text) stay easy to grab
        for (int[] r : shown(c)) if (x >= r[0] - 2 && x < r[0] + r[2] + 2 && y >= r[1] - 2 && y < r[1] + r[3] + 2) return true;
        return false;
    }

    private HudLayout.Cluster at(double x, double y) {
        // the last drawn box is on top
        for (int i = boxes.size() - 1; i >= 0; i--) if (inside(boxes.get(i), x, y)) return boxes.get(i);
        return null;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        HudLayout.Cluster c = listing ? null : at(x, y);
        if (c == null) return false;
        if (button == 1) {
            HudLayout.reset(c);
            return true;
        }
        if (button == 0) {
            dragging = c;
            dragX = x;
            dragY = y;
            startDx = c.members.get(0).dx;
            startDy = c.members.get(0).dy;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double deltaX, double deltaY) {
        if (dragging == null || button != 0) return super.mouseDragged(x, y, button, deltaX, deltaY);
        int[] r = dragging.rect;
        int[] at = HudLayout.clamp(new int[] {r[0] + startDx + (int) Math.round(x - dragX), r[1] + startDy + (int) Math.round(y - dragY), r[2], r[3]},
                width, height);
        HudLayout.place(dragging, at[0] - r[0], at[1] - r[1], width, height);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (dragging != null && button == 0) {
            dragging = null;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override
    public void onClose() {
        HudLayout.save();
        HudLayout.saveShapes();
        minecraft.setScreen(parent);
    }
}
