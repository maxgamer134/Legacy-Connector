package org.kylebeep.legacyconnector.core;

/**
 * An entity whose move tells the blocks it is in ({@code Entity.checkInsideBlocks}). In 1.7.10 every block an entity touched acted on it within
 * {@code moveEntity} ({@code onEntityCollidedWithBlock}: a thick liquid pulls down); only then came what its own update did in water or lava. A mod's
 * liquid has to do that second part here as well, so it waits until all blocks have been told: done at the first liquid block, the others undid it.
 * Later versions need nothing: there the game's own update does it after the move.
 */
public interface LiquidLast {
    /** Whether the blocks are being told now. */
    boolean legacyconnector$telling();

    void legacyconnector$setTelling(boolean telling);

    /** What waits, or null. */
    Runnable legacyconnector$waiting();

    void legacyconnector$setWaiting(Runnable motion);

    /** Runs {@code blocks}, then what waited for its end. */
    static void tell(LiquidLast entity, Runnable blocks) {
        if (entity.legacyconnector$telling()) {
            blocks.run();
            return;
        }
        entity.legacyconnector$setTelling(true);
        Runnable motion;
        try {
            blocks.run();
        } finally {
            entity.legacyconnector$setTelling(false);
            motion = entity.legacyconnector$waiting();
            entity.legacyconnector$setWaiting(null);
        }
        if (motion != null) motion.run();
    }

    /** Leaves {@code motion} for the end; the first of a round counts. False when no blocks are being told: then it is done at once. */
    static boolean waits(Object entity, Runnable motion) {
        if (!(entity instanceof LiquidLast last) || !last.legacyconnector$telling()) return false;
        if (last.legacyconnector$waiting() == null) last.legacyconnector$setWaiting(motion);
        return true;
    }
}
