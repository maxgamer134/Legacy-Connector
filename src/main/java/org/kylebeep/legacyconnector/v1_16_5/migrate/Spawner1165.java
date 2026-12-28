package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 1.16's {@code BaseSpawner} took its level and position from its owner ({@code getLevel()}/{@code getPos()}); 1.17 passes them to every method.
 * Calls on a vanilla spawner find them through NeoForge's {@code getOwner()} (the spawner block entity or the spawner minecart) (forward stage A1).
 */
public final class Spawner1165 {
    private Spawner1165() {}

    /**
     * A mod's own spawner class (1.16 subclasses of {@code AbstractSpawner} implemented {@code getLevel()} and {@code getPos()}): the migration marks the
     * class ({@code mark:} rows of forward/1.16.5/mc-bridges.tsv), and the calls below ask it before the owner NeoForge knows (a mod spawner has none).
     */
    public interface OwnLevel {
        Level getLevel();
    }

    public interface OwnPos {
        BlockPos getPos();
    }

    /** {@code spawner.getLevel()}: the owner's level, or null for a spawner that has none yet. */
    public static Level level(BaseSpawner spawner) {
        if (spawner instanceof OwnLevel own) return own.getLevel();
        var owner = spawner.getOwner();
        if (owner == null) return null;
        return owner.map(BlockEntity::getLevel, Entity::level);
    }

    /** {@code spawner.getPos()}: the owner's position (a minecart's block position). */
    public static BlockPos pos(BaseSpawner spawner) {
        if (spawner instanceof OwnPos own) return own.getPos();
        var owner = spawner.getOwner();
        if (owner == null) return BlockPos.ZERO;
        return owner.map(BlockEntity::getBlockPos, Entity::blockPosition);
    }

    /** {@code spawner.getSpawnerEntity()} (Forge 36): the minecart that carries the spawner, or null. */
    public static Entity spawnerEntity(BaseSpawner spawner) {
        var owner = spawner.getOwner();
        return owner == null ? null : owner.right().orElse(null);
    }

    /** {@code spawner.tick()}: the server or client tick at the owner's place. */
    public static void tick(BaseSpawner spawner) {
        Level level = level(spawner);
        if (level instanceof ServerLevel server) spawner.serverTick(server, pos(spawner));
        else if (level != null) spawner.clientTick(level, pos(spawner));
    }

    /** {@code spawner.load(tag)}. */
    public static void load(BaseSpawner spawner, CompoundTag tag) {
        spawner.load(level(spawner), pos(spawner), tag);
    }

    /** {@code spawner.getOrCreateDisplayEntity()}: null without a level, as 1.21.1 cannot build one there either. */
    public static Entity displayEntity(BaseSpawner spawner) {
        Level level = level(spawner);
        return level == null ? null : spawner.getOrCreateDisplayEntity(level, pos(spawner));
    }

    /** {@code spawner.getEntityId()}: the id of the entity the spawner shows next, or null. */
    public static Identifier entityId(BaseSpawner spawner) {
        SpawnData next = spawner.nextSpawnData;
        if (next == null) return null;
        String id = next.getEntityToSpawn().getStringOr("id", "");
        return id.isEmpty() ? null : Identifier.tryParse(id);
    }

    /** {@code spawner.setNextSpawnData(data)}: the next entity, without the client event 1.21.1 sends with it (the owner syncs on its next update). */
    public static void setNextSpawnData(BaseSpawner spawner, SpawnData data) {
        spawner.nextSpawnData = data;
        Level level = level(spawner);
        if (level != null) level.sendBlockUpdated(pos(spawner), level.getBlockState(pos(spawner)), level.getBlockState(pos(spawner)), 4);
    }

    // ---- members 1.17 made private or reshaped (round 4: also read by mods' mixin accessors, which take these rows)

    private static final java.lang.invoke.MethodHandle IS_NEAR_PLAYER = privateMethod("isNearPlayer", boolean.class, Level.class, BlockPos.class);
    private static final java.lang.invoke.MethodHandle DELAY = privateMethod("delay", void.class, Level.class, BlockPos.class);
    private static final java.lang.reflect.Field POTENTIALS = privateField("spawnPotentials");

    private static java.lang.invoke.MethodHandle privateMethod(String name, Class<?> ret, Class<?>... args) {
        try {
            java.lang.reflect.Method m = BaseSpawner.class.getDeclaredMethod(name, args);
            m.setAccessible(true);
            return java.lang.invoke.MethodHandles.lookup().unreflect(m);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("BaseSpawner.{} not found: 1.16 spawner calls of it do nothing", name);
            return null;
        }
    }

    private static java.lang.reflect.Field privateField(String name) {
        try {
            java.lang.reflect.Field f = BaseSpawner.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("BaseSpawner.{} not found: 1.16 spawner calls of it do nothing", name);
            return null;
        }
    }

    /** {@code spawner.isNearPlayer()} (1.16, no arguments): a player within the activation range of the owner's place. */
    public static boolean isNearPlayer(BaseSpawner spawner) {
        Level level = level(spawner);
        if (level == null || IS_NEAR_PLAYER == null) return false;
        try {
            return (boolean) IS_NEAR_PLAYER.invoke(spawner, level, pos(spawner));
        } catch (Throwable t) {
            throw sneaky(t);
        }
    }

    /** {@code spawner.delay()} (1.16, no arguments): a new random delay and the next entity, as after a spawn. */
    public static void delay(BaseSpawner spawner) {
        Level level = level(spawner);
        if (level == null || DELAY == null) return;
        try {
            DELAY.invoke(spawner, level, pos(spawner));
        } catch (Throwable t) {
            throw sneaky(t);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }

    /**
     * {@code spawner.spawnPotentials} (1.16: a mutable {@code List} of weighted entries; 1.17 an immutable weighted list): a list view that reads the
     * spawner's entries and writes every change back as a new weighted list, each entry with its 1.16 weight ({@link #weightOf}).
     */
    public static java.util.List<SpawnData> spawnPotentials(BaseSpawner spawner) {
        return new PotentialsView(spawner);
    }

    /** {@code spawner.spawnPotentials = list}. */
    public static void setSpawnPotentials(BaseSpawner spawner, java.util.List<SpawnData> list) {
        java.util.List<SpawnData> copy = list == null ? java.util.List.of() : new java.util.ArrayList<>(list);
        write(spawner, copy, read(spawner));
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.util.random.SimpleWeightedRandomList<SpawnData> read(BaseSpawner spawner) {
        try {
            Object v = POTENTIALS == null ? null : POTENTIALS.get(spawner);
            return v instanceof net.minecraft.util.random.SimpleWeightedRandomList<?> list ? (net.minecraft.util.random.SimpleWeightedRandomList<SpawnData>) list
                    : net.minecraft.util.random.SimpleWeightedRandomList.empty();
        } catch (IllegalAccessException e) {
            return net.minecraft.util.random.SimpleWeightedRandomList.empty();
        }
    }

    /**
     * The weight of each 1.16 entry ({@code WeightedSpawnerEntity}, whose stand-in is 1.21.1's {@code SpawnData}, which carries none): the weight it was
     * made with, or the one a spawner's list gave it when the mod read it. By identity: two entries with the same entity weigh as they were made.
     */
    private static final java.util.Map<SpawnData, Integer> WEIGHTS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** A 1.16 entry made with {@code weight} (1.16 never drew an entry of weight 0, and no negative one). */
    public static SpawnData weighted(SpawnData data, int weight) {
        WEIGHTS.put(data, Math.max(0, weight));
        return data;
    }

    /** The 1.16 weight of an entry: the one it was made with or read with, else 1. */
    public static int weightOf(SpawnData data) {
        Integer w = WEIGHTS.get(data);
        return w == null ? 1 : w;
    }

    private static void write(BaseSpawner spawner, java.util.List<SpawnData> entries, net.minecraft.util.random.SimpleWeightedRandomList<SpawnData> before) {
        if (POTENTIALS == null) return;
        java.util.Map<SpawnData, Integer> weights = new java.util.IdentityHashMap<>();
        for (var w : before.unwrap()) weights.putIfAbsent(w.data(), w.weight().asInt());
        net.minecraft.util.random.WeightedList.Builder<SpawnData> b = net.minecraft.util.random.SimpleWeightedRandomList.builder();
        for (SpawnData d : entries) {
            if (d == null) continue;
            Integer own = WEIGHTS.get(d);
            b.add(d, own != null ? own : weights.getOrDefault(d, 1));
        }
        try {
            POTENTIALS.set(spawner, b.build());
        } catch (IllegalAccessException e) {
            // left as it was
        }
    }

    /** The live list of {@link #spawnPotentials}. */
    private static final class PotentialsView extends java.util.AbstractList<SpawnData> {
        private final BaseSpawner spawner;

        PotentialsView(BaseSpawner spawner) {
            this.spawner = spawner;
        }

        private java.util.List<SpawnData> entries() {
            java.util.List<SpawnData> out = new java.util.ArrayList<>();
            for (var w : read(spawner).unwrap()) {
                WEIGHTS.put(w.data(), w.weight().asInt());
                out.add(w.data());
            }
            return out;
        }

        @Override
        public SpawnData get(int index) {
            return entries().get(index);
        }

        @Override
        public int size() {
            return read(spawner).unwrap().size();
        }

        @Override
        public SpawnData set(int index, SpawnData element) {
            var before = read(spawner);
            java.util.List<SpawnData> e = entries();
            SpawnData old = e.set(index, element);
            write(spawner, e, before);
            return old;
        }

        @Override
        public void add(int index, SpawnData element) {
            var before = read(spawner);
            java.util.List<SpawnData> e = entries();
            e.add(index, element);
            write(spawner, e, before);
        }

        @Override
        public SpawnData remove(int index) {
            var before = read(spawner);
            java.util.List<SpawnData> e = entries();
            SpawnData old = e.remove(index);
            write(spawner, e, before);
            return old;
        }

        @Override
        public void clear() {
            write(spawner, java.util.List.of(), read(spawner));
        }
    }
}
