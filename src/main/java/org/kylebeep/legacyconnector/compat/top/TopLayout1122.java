package org.kylebeep.legacyconnector.compat.top;

import net.minecraft.world.phys.Vec2;

/** Where The One Probe put the parts of a row or a column: one after another with a gap, aligned across, inside a border if it has one. */
public final class TopLayout1122 {
    /** What a border and the room inside it take on each side. */
    public static final int BORDER = 3;

    private TopLayout1122() {}

    /** The size of the whole and the place of each part in it. */
    public record Placed(float width, float height, Vec2[] at) {}

    /** {@code alignment}: 0 at the top or left, 1 in the middle, 2 at the bottom or right. */
    public static Placed place(boolean vertical, int spacing, int alignment, boolean border, Vec2... parts) {
        float along = parts.length == 0 ? 0 : spacing * (parts.length - 1), across = 0;
        for (Vec2 part : parts) {
            along += vertical ? part.y : part.x;
            across = Math.max(across, vertical ? part.x : part.y);
        }
        int edge = border ? BORDER : 0;
        Vec2[] at = new Vec2[parts.length];
        float next = edge;
        for (int i = 0; i < parts.length; i++) {
            float free = across - (vertical ? parts[i].x : parts[i].y);
            float side = edge + (alignment == 1 ? (int) (free / 2) : alignment == 2 ? free : 0);
            at[i] = vertical ? new Vec2(side, next) : new Vec2(next, side);
            next += (vertical ? parts[i].y : parts[i].x) + spacing;
        }
        along = Math.max(0, along) + 2 * edge;
        across += 2 * edge;
        return vertical ? new Placed(across, along, at) : new Placed(along, across, at);
    }

    /** How many pixels of a bar {@code width} wide are filled. */
    public static int filled(long current, long max, int width) {
        return current <= 0 || max <= 0 ? 0 : (int) Math.min((double) current * (width - 2) / max, width - 2);
    }

    /** The room a bar takes: hearts stand beside each other, too many of them become one and a number. */
    public static int barWidth(TopNode.Progress bar) {
        if (!bar.life()) return bar.width();
        return bar.current() * 4 >= bar.width() ? 100 : (int) (bar.current() * 4 + 2);
    }

    /** The number at a stack, which The One Probe wrote shorter from 100,000 on. */
    public static String count(int count) {
        if (count <= 1) return "";
        if (count < 100_000) return String.valueOf(count);
        if (count < 1_000_000) return count / 1000 + "k";
        return count < 1_000_000_000 ? count / 1_000_000 + "m" : count / 1_000_000_000 + "g";
    }
}
