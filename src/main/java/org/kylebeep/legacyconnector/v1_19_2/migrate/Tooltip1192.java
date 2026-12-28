package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * What 1.18.2/1.19.2 {@code Screen.renderTooltipInternal} drew with calls 1.21.1 no longer makes, for mods' hooks at those calls: the nine rectangles of the
 * box and each component's image. The box itself stays 1.21.1's own drawing (with every other mod's hooks) unless a hook changed a rectangle.
 */
public final class Tooltip1192 {
    private Tooltip1192() {}

    /** The put-back method of the screen. */
    public interface Host {
        void renderTooltipInternal(PoseStack pose, List<ClientTooltipComponent> components, int mouseX, int mouseY);
    }

    /** One rectangle of the box: the arguments of the old {@code fillGradient}. */
    public record Rect(int x1, int y1, int x2, int y2, int z, int from, int to) {}

    /** The box the put-back is asked for, or null while it is asked for an image. */
    public static List<Rect> box;
    /** The image call the put-back is asked for. */
    public static ClientTooltipComponent component;
    public static Font font;
    public static int x, y;
    public static GuiGraphicsExtractor graphics;

    private static final List<Rect> drawn = new ArrayList<>();

    /** The box's width as {@code GuiGraphicsExtractor.renderTooltipInternal} counts it (offsets 64 to 117). */
    public static int width(List<ClientTooltipComponent> components, Font font) {
        int width = 0;
        for (ClientTooltipComponent c : components) width = Math.max(width, c.getWidth(font));
        return width;
    }

    /** The box's height as the same method counts it: two less for a single component. */
    public static int height(List<ClientTooltipComponent> components) {
        int height = components.size() == 1 ? -2 : 0;
        for (ClientTooltipComponent c : components) height += c.getHeight();
        return height;
    }

    /** The old rectangles in the old order (1.18.2 Screen.renderTooltipInternal, offsets 253 to 604). */
    public static List<Rect> rects(int x, int y, int w, int h, int z, int bgStart, int bgEnd, int start, int end) {
        return List.of(
                new Rect(x - 3, y - 4, x + w + 3, y - 3, z, bgStart, bgStart),
                new Rect(x - 3, y + h + 3, x + w + 3, y + h + 4, z, bgEnd, bgEnd),
                new Rect(x - 3, y - 3, x + w + 3, y + h + 3, z, bgStart, bgEnd),
                new Rect(x - 4, y - 3, x - 3, y + h + 3, z, bgStart, bgEnd),
                new Rect(x + w + 3, y - 3, x + w + 4, y + h + 3, z, bgStart, bgEnd),
                new Rect(x - 3, y - 3 + 1, x - 3 + 1, y + h + 3 - 1, z, start, end),
                new Rect(x + w + 2, y - 3 + 1, x + w + 3, y + h + 3 - 1, z, start, end),
                new Rect(x - 3, y - 3, x + w + 3, y - 3 + 1, z, start, start),
                new Rect(x - 3, y + h + 2, x + w + 3, y + h + 3, z, end, end));
    }

    /** Stands for the old {@code Screen.fillGradient(matrix, builder, ...)} inside the put-back: notes what the hooks made of the call. */
    public static void fillGradient(Matrix4f matrix, CompatBufferBuilder builder, int x1, int y1, int x2, int y2, int z, int from, int to) {
        drawn.add(new Rect(x1, y1, x2, y2, z, from, to));
    }

    /** Runs the put-back for the box. True: no hook changed a rectangle, 1.21.1 draws it; false: the changed rectangles were drawn here. */
    public static boolean box(Host screen, GuiGraphicsExtractor g, List<ClientTooltipComponent> components, int mouseX, int mouseY, List<Rect> rects) {
        drawn.clear();
        box = rects;
        try {
            screen.renderTooltipInternal(Gui1192.pose(g), components, mouseX, mouseY);
        } finally {
            box = null;
        }
        if (drawn.equals(rects)) return true;
        g.drawManaged(() -> {
            for (Rect r : drawn) g.fillGradient(r.x1(), r.y1(), r.x2(), r.y2(), r.z(), r.from(), r.to());
        });
        return false;
    }

    /** Runs the put-back for one component's image; its arguments are those of the whole tooltip, whose loop the old call stood in. */
    public static void image(Host screen, GuiGraphicsExtractor g, ClientTooltipComponent c, Font f, int atX, int atY, List<ClientTooltipComponent> components,
            int mouseX, int mouseY) {
        ClientTooltipComponent wasComponent = component;
        Font wasFont = font;
        GuiGraphicsExtractor wasGraphics = graphics;
        int wasX = x, wasY = y;
        component = c;
        font = f;
        x = atX;
        y = atY;
        graphics = g;
        try {
            screen.renderTooltipInternal(Gui1192.pose(g), components, mouseX, mouseY);
        } finally {
            component = wasComponent;
            font = wasFont;
            x = wasX;
            y = wasY;
            graphics = wasGraphics;
        }
    }
}
