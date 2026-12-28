package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import org.slf4j.LoggerFactory;

/**
 * Vanilla mobs whose kind was a value up to 1.10 (wither skeleton, zombie villager, husk, elder guardian, donkey, ...) and is an entity type
 * since: {@code new EntitySkeleton(world); setSkeletonType(1); spawn} was the way mods made a wither skeleton. {@link #become} gives the legacy
 * object a modern entity of the wanted type. Used by the 1.7.10 shim (and what runs on it) and by the 1.8.9 to 1.10.2 layers.
 */
public final class EntityKinds {
    /** Mobs a mod constructed and has not spawned yet: nothing but the legacy object refers to them, so they are exchanged at once. */
    private static final Map<Entity, Boolean> UNSPAWNED = new MapMaker().weakKeys().makeMap();
    /** Mobs the game is about to add to the level, exchanged once they are in it. */
    private static final Map<Entity, Change> PENDING = new MapMaker().weakKeys().makeMap();

    private record Change(EntityType<? extends Mob> type, Consumer<Entity> then) {}

    private EntityKinds() {}

    /** A mod's constructor made this vanilla entity. */
    public static void made(Entity modern) {
        if (modern instanceof Mob) UNSPAWNED.put(modern, Boolean.TRUE);
    }

    /** The entity is about to be added to the level. */
    public static void spawning(Entity modern) {
        if (modern instanceof Mob) UNSPAWNED.remove(modern);
    }

    /** The entity's type, or the one it is about to get. */
    public static EntityType<?> typeOf(Entity modern) {
        Change c = PENDING.get(modern);
        return c != null ? c.type : modern.getType();
    }

    /**
     * Turns {@code old} into an entity of {@code type}; {@code then} gets the entity that takes its place (the caller binds the legacy object to it).
     * At once for a mob no level has yet and for one in a server level; after the current tick for one the game is just adding (a mod changing the
     * kind in a spawn or join event). A client's copy of a server entity stays: the server sends the new one.
     */
    public static void become(Entity old, EntityType<? extends Mob> type, Consumer<Entity> then) {
        if (!(old instanceof Mob mob) || mob.isRemoved()) return;
        if (PENDING.containsKey(old)) {
            PENDING.put(old, new Change(type, then));
            return;
        }
        if (old.getType() == type) {
            then.accept(old);
            return;
        }
        if (UNSPAWNED.containsKey(old)) {
            Entity fresh = copy(mob, type);
            if (fresh == null) return;
            UNSPAWNED.remove(old);
            made(fresh);
            then.accept(fresh);
        } else if (old.level() instanceof ServerLevel level) {
            if (old.isAddedToLevel()) {
                convert(mob, type, then);
                return;
            }
            PENDING.put(old, new Change(type, then));
            level.getServer().schedule(new TickTask(level.getServer().getTickCount(), () -> {
                Change c = PENDING.remove(old);
                if (c == null || !old.isAddedToLevel() || old.isRemoved()) return;
                if (old.getType() == c.type) c.then.accept(old);
                else convert(mob, c.type, c.then);
            }));
        }
    }

    private static void convert(Mob old, EntityType<? extends Mob> type, Consumer<Entity> then) {
        float health = old.getHealth();
        boolean full = health >= old.getMaxHealth();
        var target = old.getTarget();
        Mob fresh = old.convertTo(type, true);
        if (fresh == null) return;
        copyBaseValues(old, fresh);
        fresh.setHealth(full ? fresh.getMaxHealth() : Math.min(health, fresh.getMaxHealth()));
        if (target != null) fresh.setTarget(target);
        then.accept(fresh);
    }

    /** A new entity of the type with the old one's saved data (position, equipment, name, persistent data) and changed attributes. */
    private static Mob copy(Mob old, EntityType<? extends Mob> type) {
        try {
            Mob fresh = type.create(old.level(), net.minecraft.world.entity.EntitySpawnReason.LOAD);
            if (fresh == null) return null;
            boolean full = old.getHealth() >= old.getMaxHealth();
            CompoundTag tag = old.saveWithoutId(new CompoundTag());
            tag.remove("attributes");
            fresh.load(tag);
            copyBaseValues(old, fresh);
            if (full) fresh.setHealth(fresh.getMaxHealth());
            replaceInSaddle(old, fresh);
            return fresh;
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Entities").warn("A {} a legacy mod made could not become a {}", old.getType(), type, e);
            return null;
        }
    }

    /**
     * {@code fresh} rides what {@code old} rode and carries its riders. The old one is gone first: leaving a mount that is still there looks for a place to
     * stand in the level, and that waits for ever for the chunk a generator is making.
     */
    static void replaceInSaddle(Entity old, Entity fresh) {
        Entity vehicle = old.getVehicle();
        var riders = java.util.List.copyOf(old.getPassengers());
        old.discard();
        if (vehicle != null) fresh.startRiding(vehicle, true);
        for (Entity rider : riders) rider.startRiding(fresh, true);
    }

    /** The attribute base values a mod changed; the others stay those of the new type. */
    private static void copyBaseValues(LivingEntity old, LivingEntity fresh) {
        @SuppressWarnings("unchecked")
        var defaults = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) old.getType());
        BuiltInRegistries.ATTRIBUTE.listElements().forEach(attribute -> {
            var from = old.getAttribute(attribute);
            var to = fresh.getAttribute(attribute);
            if (from == null || to == null) return;
            if (!defaults.hasAttribute(attribute) || from.getBaseValue() != defaults.getBaseValue(attribute)) to.setBaseValue(from.getBaseValue());
        });
    }
}
