package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.GetCollisionBoxesEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The collision boxes of a moving entity as 1.12.2 handlers of {@code GetCollisionBoxesEvent} see and change them. 1.12's
 * {@code World.getCollisionBoxes} filled the list with the block boxes of the movement box and then posted the event, so a handler could
 * add boxes (walk on a fluid's surface) and remove them (portal mods remove the wall behind an open portal, so the entity can step into the
 * portal's plane and be teleported). Here the block shapes the modern movement gathers go through the same list; when no handler changed
 * it, the modern shapes are kept as they are. The game's other questions of this kind (the server's check of a player's move, sneaking at an
 * edge, landing after a teleport, ...) asked the same method, so they get the same answer: a wall that is open for the movement is open there too.
 */
public final class CollisionBoxes1122 {
    private static final ThreadLocal<Boolean> IN = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final java.util.concurrent.atomic.AtomicInteger FAILURES = new java.util.concurrent.atomic.AtomicInteger();

    /** How often this thread has gathered shapes for the handlers. */
    private static final ThreadLocal<int[]> ASKED = ThreadLocal.withInitial(() -> new int[1]);

    private CollisionBoxes1122() {}

    /** Whether a handler of a 1.12.2 mod may change what this entity collides with. */
    public static boolean asked(Entity entity) {
        return entity != null && Hosted.ANY && MinecraftForge.EVENT_BUS.mcc$hasListeners(GetCollisionBoxesEvent.class) && !IN.get();
    }

    /** Whether a mod of 1.12.2's kind runs at all; read once, the mod list does not change. */
    private static final class Hosted {
        static final boolean ANY = org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.12.2");
    }

    static void gathered() {
        ASKED.get()[0]++;
    }

    /** {@code way}'s answer if the handlers were asked during it, else {@code games}. */
    public static <T> T withHandlers(java.util.function.Supplier<T> way, java.util.function.Supplier<T> games) {
        int[] asked = ASKED.get();
        int before = asked[0];
        T answer = way.get();
        return asked[0] == before ? games.get() : answer;
    }

    /** The block shapes {@code Entity.collectColliders} uses for {@code entity} in {@code box} (already expanded by the movement). */
    public static Iterable<VoxelShape> blockCollisions(Entity entity, AABB box, Iterable<VoxelShape> shapes) {
        if (!asked(entity)) return shapes;
        gathered();
        var world = WorldBridge1122.wrap(entity.level());
        var legacy = world == null ? null : EntityBridge1122.wrap(entity);
        if (legacy == null) return shapes;
        List<VoxelShape> modern = new ArrayList<>();
        for (VoxelShape shape : shapes) modern.add(shape);
        List<AxisAlignedBB> boxes = new ArrayList<>(modern.size());
        for (VoxelShape shape : modern) {
            for (AABB part : shape.toAabbs()) boxes.add(AxisAlignedBB.mcc$of(part));
        }
        List<AxisAlignedBB> before = new ArrayList<>(boxes);
        if (!post(world, legacy, box, boxes)) return modern;
        if (unchanged(before, boxes)) return modern;
        List<VoxelShape> out = new ArrayList<>(boxes.size());
        for (AxisAlignedBB b : boxes) if (b != null) out.add(org.kylebeep.legacyconnector.core.FlatBoxes.collision(b.mcc$modern()));
        return out;
    }

    /** {@code CollisionGetter.getCollisions} for an entity, with the handlers' boxes; {@code original} answers when nobody listens. */
    public static Iterable<VoxelShape> collisions(Entity entity, AABB box, Supplier<Iterable<VoxelShape>> original) {
        if (!asked(entity)) return original.get();
        List<VoxelShape> out = new ArrayList<>(entity.level().getEntityCollisions(entity, box));
        for (VoxelShape shape : blockCollisions(entity, box, entity.level().getBlockCollisions(entity, box))) out.add(shape);
        return out;
    }

    /** {@code CollisionGetter.noCollision} for an entity, with the handlers' boxes; {@code original} answers when nobody listens. */
    public static boolean noCollision(Entity entity, AABB box, BooleanSupplier original) {
        if (!asked(entity)) return original.getAsBoolean();
        for (VoxelShape shape : collisions(entity, box, List::of)) if (!shape.isEmpty()) return false;
        var border = entity.level().getWorldBorder();
        return !border.isInsideCloseToBorder(entity, box) || !Shapes.joinIsNotEmpty(border.getCollisionShape(), Shapes.create(box), BooleanOp.AND);
    }

    /** Whether 1.12.2 handlers are asked about this entity's collisions now. */
    private static boolean asked(Entity entity) {
        return entity != null && !IN.get() && MinecraftForge.EVENT_BUS.mcc$hasListeners(GetCollisionBoxesEvent.class);
    }

    /** An entity whose movement is zero: no block shapes are gathered, but 1.12 still posted the event for its box. */
    public static void atRest(Entity entity) {
        if (!asked(entity)) return;
        var world = WorldBridge1122.wrap(entity.level());
        var legacy = world == null ? null : EntityBridge1122.wrap(entity);
        if (legacy == null) return;
        post(world, legacy, entity.getBoundingBox(), new ArrayList<>());
    }

    private static boolean post(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.Entity legacy,
            AABB box, List<AxisAlignedBB> boxes) {
        IN.set(Boolean.TRUE);
        try {
            MinecraftForge.EVENT_BUS.post(new GetCollisionBoxesEvent(world, legacy, AxisAlignedBB.mcc$of(box), boxes));
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (FAILURES.incrementAndGet() <= 3) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("A GetCollisionBoxesEvent handler failed", e);
            }
            return false;
        } finally {
            IN.set(Boolean.FALSE);
        }
    }

    /** Whether the handlers left the list as it was (same boxes, same order). */
    static boolean unchanged(List<AxisAlignedBB> before, List<AxisAlignedBB> after) {
        if (before.size() != after.size()) return false;
        for (int i = 0; i < before.size(); i++) if (before.get(i) != after.get(i)) return false;
        return true;
    }
}
