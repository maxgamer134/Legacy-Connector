package org.kylebeep.legacyconnector.core;

import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * A mod's question for the collision boxes in a box of the world. The old versions handed each block the asked box and the list, and a mod's block put its own
 * boxes there, of whatever class; the game asks for shapes, which keep neither. While a query is open on this thread, the hosted blocks that build their own
 * list add to it and answer the game with no shape. Blocks without such code never look for a query.
 */
public final class BoxQuery implements AutoCloseable {
    private static final ThreadLocal<BoxQuery> NOW = new ThreadLocal<>();

    /** The world the question was put to, the box as the mod made it, and the entity it is for (null: none), all of the mod's version. */
    public final Object world, mask, entity;
    public final List<Object> boxes;
    private final BoxQuery outer;
    private final int x1, y1, z1, x2, y2, z2;

    private BoxQuery(Object world, Object mask, Object entity, List<Object> boxes, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.world = world;
        this.mask = mask;
        this.entity = entity;
        this.boxes = boxes;
        this.x1 = x1;
        this.y1 = y1;
        this.z1 = z1;
        this.x2 = x2;
        this.y2 = y2;
        this.z2 = z2;
        this.outer = NOW.get();
        NOW.set(this);
    }

    /** A query of every block the game looks at. */
    public static BoxQuery open(Object world, Object mask, Object entity, List<Object> boxes) {
        return new BoxQuery(world, mask, entity, boxes, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    /** A query of the blocks from the first to the last position, both included. */
    public static BoxQuery open(Object world, Object mask, Object entity, List<Object> boxes, int x1, int y1, int z1, int x2, int y2, int z2) {
        return new BoxQuery(world, mask, entity, boxes, x1, y1, z1, x2, y2, z2);
    }

    /** The open query when it asks the block at {@code pos} with a box of this class; null otherwise. */
    public static BoxQuery at(BlockPos pos, Class<?> mask) {
        BoxQuery now = NOW.get();
        return now != null && mask.isInstance(now.mask) && pos.getX() >= now.x1 && pos.getX() <= now.x2 && pos.getY() >= now.y1 && pos.getY() <= now.y2
                && pos.getZ() >= now.z1 && pos.getZ() <= now.z2 ? now : null;
    }

    /** Runs a block's own code, whose questions about other blocks are none of this query. */
    public void answer(Runnable block) {
        NOW.remove();
        try {
            block.run();
        } finally {
            NOW.set(this);
        }
    }

    @Override
    public void close() {
        if (outer == null) NOW.remove();
        else NOW.set(outer);
    }
}
