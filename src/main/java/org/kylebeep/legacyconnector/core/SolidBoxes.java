package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The box others bump into of a solid legacy entity. Up to 1.12.2 the method that made an entity solid also said with which box ({@code getBoundingBox()} of Beta
 * and 1.7.10, {@code getCollisionBoundingBox()} of 1.12.2); 1.21.1 asks for a yes ({@code canBeCollidedWith}) and takes the entity's whole box. An open suit of
 * Fisk's Superheroes answers a plate at its feet: its pilot walks into it.
 */
public final class SolidBoxes {
    /** A plate without a height stops a fall in the old collision; the game drops such a shape, so it gets this much below its surface. */
    static final double PLATE = 1.0D / 1024.0D;

    private SolidBoxes() {}

    /** An entity of the layer that runs a legacy one. */
    public interface Owner {
        /** The box the legacy class makes solid, null when it leaves that to the game. */
        AABB mcc$solidBox();
    }

    /** {@code shapes}, the game's answer of {@code getEntityCollisions(mover, region)}, with the legacy entities' own boxes. */
    public static List<VoxelShape> own(EntityGetter level, Entity mover, AABB region, List<VoxelShape> shapes) {
        if (shapes.isEmpty()) return shapes;
        Predicate<Entity> solid = mover == null ? EntitySelector.CAN_BE_COLLIDED_WITH : EntitySelector.NO_SPECTATORS.and(mover::canCollideWith);
        return own(level.getEntities(mover, region.inflate(1.0E-7D), solid), region, shapes);
    }

    static List<VoxelShape> own(List<? extends Entity> solid, AABB region, List<VoxelShape> shapes) {
        boolean any = false;
        List<VoxelShape> out = new ArrayList<>(solid.size());
        for (Entity entity : solid) {
            AABB box = entity instanceof Owner owner ? owner.mcc$solidBox() : null;
            if (box == null) {
                out.add(Shapes.create(entity.getBoundingBox()));
                continue;
            }
            any = true;
            VoxelShape shape = shape(box, region);
            if (shape != null) out.add(shape);
        }
        return any ? out : shapes;
    }

    /** The shape of a legacy box, null when it does not reach into the region (only the entity's modern box does). */
    static VoxelShape shape(AABB box, AABB region) {
        AABB solid = thick(box);
        return solid.intersects(region) ? Shapes.create(solid) : null;
    }

    private static AABB thick(AABB box) {
        return box.maxY - box.minY < PLATE ? box.setMinY(box.maxY - PLATE) : box;
    }

    /** With which box a solid entity stops others: {@code whole}, the game's answer, unless its legacy class has another one. */
    public static AABB of(Entity entity, AABB whole) {
        AABB box = entity instanceof Owner owner ? owner.mcc$solidBox() : null;
        return box == null ? whole : thick(box);
    }

    /**
     * {@code found} without the entities of which only the modern box reaches into the region. For code that reads the entities itself and makes the region
     * 1.0E-7 larger before it does: an entity that only touches the region is not in it.
     */
    public static <E extends Entity> List<E> reaching(List<E> found, AABB grown) {
        List<E> out = found;
        for (int i = found.size() - 1; i >= 0; i--) {
            AABB box = found.get(i) instanceof Owner owner ? owner.mcc$solidBox() : null;
            if (box == null || thick(box).intersects(grown.deflate(2.0E-7D))) continue;
            if (out == found) out = new ArrayList<>(found);
            out.remove(i);
        }
        return out;
    }
}
