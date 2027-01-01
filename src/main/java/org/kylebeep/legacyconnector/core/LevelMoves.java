package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Old teleport routines move an entity by hand: out of the world's entity list, then {@code onEntityRemoved}, then a copy of it into the other world. The
 * entity was gone for good with those two steps, without {@code setDead}; here the level still holds it, and it would stand in both worlds.
 */
public final class LevelMoves {
    /** The entities {@link #leave} took out, by identity: a mod may put the same object into the other world instead of a copy. */
    private static final java.util.Set<Entity> LEFT = java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    /** Those {@link #visit} took out. */
    private static final java.util.Set<Entity> VISITING = java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private LevelMoves() {}

    /** An entity of a level goes into a world a mod made itself: no level holds it there, and it lives on. Nothing happens to one that is in none. */
    public static void visit(Entity moved) {
        if (moved == null || moved instanceof Player) return;
        if (moved.isAddedToLevel() && !moved.isRemoved()) {
            VISITING.add(moved);
            moved.remove(Entity.RemovalReason.CHANGED_DIMENSION);
        } else if (LEFT.remove(moved)) VISITING.add(moved);
        else return;
        moved.revive();
    }

    /** Whether it is on its way into such a world or there: the lists a mod moved it by told nobody that it was removed. */
    public static boolean visiting(Entity moved) {
        return moved != null && VISITING.contains(moved);
    }

    /** The server's tick, else the level's time: what a list of the layer is rebuilt by. */
    public static long tick(Level level) {
        if (level instanceof ServerLevel s && s.getServer() != null) return s.getServer().getTickCount();
        return level == null ? 0L : level.getGameTime();
    }

    /** Takes an entity the mod removed by hand out of the level. A player stays: the modern one leaves a level by moving to another only. */
    public static void leave(Level level, Entity moved) {
        if (!leaves(level, moved)) return;
        moved.remove(Entity.RemovalReason.CHANGED_DIMENSION); // drops nothing of what it carries
        LEFT.add(moved);
    }

    /** An entity taken out by hand is about to be spawned: it lives again, in that level. Nothing happens to any other. */
    public static void arrive(Level level, Entity moved) {
        if (level == null || moved == null) return;
        if (VISITING.remove(moved)) {
            settle(moved, level);
            return;
        }
        if (!LEFT.remove(moved) || moved.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION) return;
        moved.revive();
        settle(moved, level);
    }

    /**
     * The old {@code transferEntityToWorld} moved the very object into the other world, and the mod went on with it. So does the modern entity that runs an old
     * mod's one; the game's own way makes another object and leaves the mod with a removed one. Answers null when somebody refused the journey.
     */
    public static Entity carry(Entity moved, ServerLevel target, net.minecraft.world.phys.Vec3 at) {
        if (moved.isRemoved() || !net.neoforged.neoforge.common.CommonHooks.onTravelToDimension(moved, target.dimension())) return null;
        var from = moved.level();
        moved.unRide();
        if (moved instanceof net.minecraft.world.entity.Leashable tied) tied.dropLeash(true, false);
        LEFT.remove(moved);
        VISITING.remove(moved);
        if (moved.isAddedToLevel()) {
            moved.remove(Entity.RemovalReason.CHANGED_DIMENSION); // drops nothing of what it carries
            moved.revive();
        }
        settle(moved, target);
        moved.moveTo(at.x, at.y, at.z, moved.getYRot(), moved.getXRot());
        target.addDuringTeleport(moved);
        if (from instanceof ServerLevel left) left.resetEmptyTime();
        target.resetEmptyTime();
        return moved;
    }

    /** The entity is in that level, and so is what it finds its way with. */
    private static void settle(Entity moved, Level level) {
        moved.level = level;
        if (moved instanceof net.minecraft.world.entity.Mob mob && mob.getNavigation() != null) {
            mob.getNavigation().stop();
            mob.getNavigation().level = level;
        }
        var parts = moved.getParts();
        if (parts != null) for (var part : parts) if (part != null) part.level = level;
    }

    static boolean leaves(Level level, Entity moved) {
        return moved != null && level instanceof ServerLevel && !(moved instanceof Player) && moved.level() == level && !moved.isRemoved();
    }
}
