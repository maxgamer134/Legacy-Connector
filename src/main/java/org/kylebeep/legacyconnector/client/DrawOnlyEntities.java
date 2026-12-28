package org.kylebeep.legacyconnector.client;

import java.lang.ref.WeakReference;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * Game entities that only exist to be drawn: a legacy mod may make a vanilla entity without a world ({@code new EntityItemFrame(null)}) and give it to the
 * entity renderer, which only read its fields. The game's renderers need an entity of theirs, made in the level the client is in; it is never added to that
 * level. One is kept per legacy object while it is used, and remade in another level (weakly held: it must not keep a level the player left).
 */
public final class DrawOnlyEntities {
    private static final Map<Object, WeakReference<Entity>> MADE = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private DrawOnlyEntities() {}

    /** The entity to draw {@code legacy} with, or null when no level is open or the type cannot be made. Render thread only. */
    public static Entity of(Object legacy, EntityType<?> type) {
        var level = Minecraft.getInstance().level;
        if (level == null || type == null) return null;
        WeakReference<Entity> kept = MADE.get(legacy);
        Entity e = kept == null ? null : kept.get();
        if (e != null && e.level() == level && e.getType() == type) return e;
        try {
            e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
        } catch (RuntimeException | LinkageError x) {
            e = null;
        }
        if (e != null) MADE.put(legacy, new WeakReference<>(e));
        return e;
    }

    /** Gives the entity the place, look and age of the legacy one. */
    public static void place(Entity e, double x, double y, double z, float yaw, float yawBefore, float pitch, float pitchBefore, int age) {
        e.setPos(x, y, z);
        e.xo = e.xOld = e.getX();
        e.yo = e.yOld = e.getY();
        e.zo = e.zOld = e.getZ();
        e.setYRot(yaw);
        e.yRotO = yawBefore;
        e.setXRot(pitch);
        e.xRotO = pitchBefore;
        e.tickCount = age;
    }

    public static void turn(LivingEntity e, float head, float headBefore, float body, float bodyBefore) {
        e.yHeadRot = head;
        e.yHeadRotO = headBefore;
        e.yBodyRot = body;
        e.yBodyRotO = bodyBefore;
    }
}
