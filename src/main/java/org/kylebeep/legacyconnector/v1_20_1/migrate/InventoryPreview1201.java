package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

/**
 * 1.20.1's draw of the inventory's player ({@code renderEntityInInventoryFollowsMouse(graphics, x, y, scale, angleX, angleY, entity)}), asked by the
 * layer with the old arguments so that hooks of that call can change them; {@link #move} turns the changes into those of 1.21.1's box call.
 * Render thread only.
 */
public final class InventoryPreview1201 {
    /** What the old call was made with. */
    public record Drawn(int x, int y, int scale, float angleX, float angleY, LivingEntity entity) {}

    /** The arguments of 1.21.1's call. */
    public record Box(int x1, int y1, int x2, int y2, int scale, float mouseX, float mouseY) {}

    private static Drawn drawn;

    private InventoryPreview1201() {}

    public static void draw(GuiGraphicsExtractor graphics, int x, int y, int scale, float angleX, float angleY, LivingEntity entity) {
        drawn = new Drawn(x, y, scale, angleX, angleY, entity);
    }

    /** What {@link #draw} was last asked, once; null when a hook left the call out. */
    public static Drawn take() {
        Drawn d = drawn;
        drawn = null;
        return d;
    }

    /**
     * The box moved by what the hooks changed. The mouse moves with it: 1.20.1's angles did not depend on the position. A changed scale grew the model
     * from its feet, 1.21.1's grows it from the box centre: the feet stay. The box, which clips in 1.21.1 and did not exist before, grows with the model.
     */
    public static Box move(Box b, Drawn before, Drawn after, float yOffset, float height, float entityScale) {
        int dx = after.x() - before.x(), dy = after.y() - before.y();
        int growX = 0, growY = 0;
        if (after.scale() != before.scale()) {
            float perScale = (entityScale == 0.0F ? 0.0F : height / 2.0F / entityScale) + yOffset;
            dy -= Math.round((after.scale() - before.scale()) * perScale);
            if (after.scale() > before.scale() && before.scale() > 0) {
                float more = after.scale() / (float) before.scale() - 1.0F;
                growX = (int) Math.ceil((b.x2() - b.x1()) / 2.0F * more);
                growY = (int) Math.ceil((b.y2() - b.y1()) / 2.0F * more);
            }
        }
        return new Box(b.x1() + dx - growX, b.y1() + dy - growY, b.x2() + dx + growX, b.y2() + dy + growY, after.scale(),
                b.mouseX() + dx - (after.angleX() - before.angleX()), b.mouseY() + dy - (after.angleY() - before.angleY()));
    }
}
