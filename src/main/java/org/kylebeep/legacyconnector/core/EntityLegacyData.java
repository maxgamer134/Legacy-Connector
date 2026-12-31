package org.kylebeep.legacyconnector.core;

import java.util.function.Consumer;
import net.minecraft.world.entity.Entity;
import org.slf4j.LoggerFactory;

/**
 * What 1.7.10 to 1.12.2 mods attached to a vanilla entity (extended properties, capabilities) and the layers keep in its persistent data: each layer
 * puts it there right before the entity is written, and reads it when the entity's stored data was read (see {@code EntityLegacyDataMixin}).
 */
public final class EntityLegacyData {
    private record Keeper(Consumer<Entity> save, Consumer<Entity> load) {}

    private static volatile Keeper[] keepers = {};

    private EntityLegacyData() {}

    public static synchronized void keep(Consumer<Entity> save, Consumer<Entity> load) {
        Keeper[] more = java.util.Arrays.copyOf(keepers, keepers.length + 1);
        more[keepers.length] = new Keeper(save, load);
        keepers = more;
    }

    public static void saving(Entity entity) {
        if (keepers.length == 0 || entity.level() == null || entity.level().isClientSide()) return;
        for (Keeper k : keepers) run(entity, k.save, "save");
    }

    public static void loaded(Entity entity) {
        for (Keeper k : keepers) run(entity, k.load, "load");
    }

    /**
     * A whole tag that a mod hands an entity to read ({@code Entity.readFromNBT}). In the old games what the mods attached stood in it beside the entity's
     * own keys, where a mod may have changed it; a layer's {@code load} reads it from here instead of from the persistent data, once.
     */
    public static final class Reading implements AutoCloseable {
        private static final ThreadLocal<Reading> NOW = new ThreadLocal<>();

        private final Entity of;
        private final String key;
        private final net.minecraft.nbt.CompoundTag tag;
        private final Reading outer = NOW.get();
        private boolean done;

        /**
         * @param of  the entity that reads, null for one that is still to be made
         * @param key where the layer keeps its data in the persistent data
         */
        public Reading(Entity of, String key, net.minecraft.nbt.CompoundTag tag) {
            this.of = of;
            this.key = key;
            this.tag = tag;
            // without a new one the persistent data stays, with what was attached before
            if (of != null && !tag.contains("NeoForgeData", 10)) of.getPersistentData().remove(key);
            NOW.set(this);
        }

        /** What {@code entity} is reading for the layer of that key, or null. */
        public static Reading of(Entity entity, String key) {
            for (Reading r = NOW.get(); r != null; r = r.outer) if (r.key.equals(key) && (r.of == null || r.of == entity)) return r;
            return null;
        }

        public boolean done() {
            return done;
        }

        /**
         * The tag to read, null when it was read already. {@code kept} is what the entity's persistent data has now: the tag's own copy, and what came
         * back with a mod that was missing. Of the own copy a key counts that the tag has as another kind (the present game's), or every one when the
         * tag has none of them beside it (saved by the present game, or by an older version of the layer).
         */
        public net.minecraft.nbt.CompoundTag take(net.minecraft.nbt.CompoundTag kept) {
            if (done) return null;
            done = true;
            var own = tag.getCompound("NeoForgeData").getCompound(key);
            boolean beside = own.getAllKeys().stream().anyMatch(tag::contains);
            var out = tag;
            for (String k : kept.getAllKeys()) {
                var value = kept.get(k);
                var there = tag.get(k);
                net.minecraft.nbt.Tag use = null;
                if (there == null) {
                    if (!beside || !own.contains(k)) use = value;
                } else if (there.getId() != value.getId()) {
                    if (own.contains(k)) use = value;
                } else if (k.equals("ForgeCaps") && value instanceof net.minecraft.nbt.CompoundTag all) {
                    var more = (net.minecraft.nbt.CompoundTag) there.copy();
                    for (String name : all.getAllKeys()) if (!more.contains(name) && !own.getCompound(k).contains(name)) more.put(name, all.get(name));
                    if (more.size() != ((net.minecraft.nbt.CompoundTag) there).size()) use = more;
                }
                if (use == null) continue;
                if (out == tag) out = tag.copy();
                out.put(k, use.copy());
            }
            return out;
        }

        @Override
        public void close() {
            if (outer == null) NOW.remove();
            else NOW.set(outer);
        }
    }

    private static volatile java.util.function.BiConsumer<Entity, Entity>[] travels = noTravels();

    @SuppressWarnings("unchecked")
    private static java.util.function.BiConsumer<Entity, Entity>[] noTravels() {
        return new java.util.function.BiConsumer[0];
    }

    /** {@code copy} is told of an entity and its copy in another dimension. */
    public static synchronized void keepTravelling(java.util.function.BiConsumer<Entity, Entity> copy) {
        var more = java.util.Arrays.copyOf(travels, travels.length + 1);
        more[travels.length] = copy;
        travels = more;
    }

    public static void travelled(Entity old, Entity copy) {
        for (var travel : travels) run(copy, c -> travel.accept(old, c), "travel");
    }

    private static void run(Entity entity, Consumer<Entity> call, String what) {
        try {
            call.accept(entity);
        } catch (RuntimeException | LinkageError e) {
            // the entity itself must still be saved
            LoggerFactory.getLogger("LegacyConnector/Entities").warn("Legacy data of {} failed to {}", entity.getType(), what, e);
        }
    }
}
