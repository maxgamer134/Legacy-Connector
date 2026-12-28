package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The names under which data reads a mod's own mob category ({@code MobCategory.create} of 1.14.4 to 1.20.1): a biome's {@code spawners} and a structure's
 * {@code spawn_overrides} list mobs per category. The list has to stay under the category the mobs count for, else no cap holds them
 * ({@code NaturalSpawner} tries a list while the mobs of the list's category are below its cap, and counts a mob under its type's category).
 * <p>
 * A declared category has its name only once the mod's {@code create} ran ({@link EnumBind#set}), and the enum's own lookup is a map made before that when
 * there are more than 16 constants, so {@link #byName} looks at the constants as they are. A category that could not be declared is the constant that stands
 * in for it ({@link RoundCompat#createMobCategory}). A name nobody made (the data of an add-on whose mod is there in its native build, with other names)
 * would fail the whole biome: each mob of such a list goes to the category of its own type, the one it is counted under.
 * This reads every biome and structure, a modern mod's or data pack's too: one with a category nobody made loads as well now, with a warning, instead of failing.
 */
public final class MobCategoryNames1201 {
    private MobCategoryNames1201() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MobCategories");
    private static final Map<String, MobCategory> STAND_INS = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    static void standIn(String key, MobCategory category) {
        if (key != null) STAND_INS.put(key, category);
    }

    /** The category of that serialized name, or null. */
    public static MobCategory byName(String name) {
        if (name == null) return null;
        for (MobCategory c : MobCategory.values()) if (name.equals(c.getSerializedName())) return c;
        return STAND_INS.get(name);
    }

    /** The codec, reading the lists per category in {@code field} by the rules above; what it writes is unchanged. */
    public static <A> MapCodec<A> reading(MapCodec<A> codec, String field) {
        return new MapCodec<>() {
            @Override
            public <T> DataResult<A> decode(DynamicOps<T> ops, MapLike<T> input) {
                return codec.decode(ops, named(ops, input, field, MobCategoryNames1201::byName, MobCategoryNames1201::typeCategory));
            }

            @Override
            public <T> RecordBuilder<T> encode(A value, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return codec.encode(value, ops, prefix);
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return codec.keys(ops);
            }

            @Override
            public String toString() {
                return codec.toString();
            }
        };
    }

    private static MobCategory typeCategory(String type) {
        Identifier id = Identifier.tryParse(type);
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(t -> t.getCategory()).orElse(null);
    }

    /**
     * {@code input} with every list of {@code field} under the serialized name of a category that exists; {@code input} itself when all are already.
     * A list is the entries themselves (a biome) or an object that holds them as {@code spawns} (a structure's override).
     */
    static <T> MapLike<T> named(DynamicOps<T> ops, MapLike<T> input, String field, Function<String, MobCategory> byName, Function<String, MobCategory> ofType) {
        T lists = input.get(field);
        MapLike<T> read = lists == null ? null : ops.getMap(lists).result().orElse(null);
        if (read == null) return input;
        boolean[] changed = new boolean[1];
        Map<String, T> out = new LinkedHashMap<>();
        List<Pair<String, T>> others = new ArrayList<>();
        read.entries().forEach(e -> {
            String key = ops.getStringValue(e.getFirst()).result().orElse(null);
            MobCategory category = key == null ? null : byName.apply(key);
            if (category != null && category.getSerializedName().equals(key)) out.merge(key, e.getSecond(), (a, b) -> joined(ops, a, b));
            else others.add(Pair.of(String.valueOf(key), e.getSecond()));
        });
        for (Pair<String, T> other : others) {
            changed[0] = true;
            MobCategory standIn = byName.apply(other.getFirst());
            if (standIn != null) {
                // "none of the mod's own category here" (an empty override) must not become "no monsters here"
                if (spawns(ops, other.getSecond()).isEmpty()) continue;
                out.merge(standIn.getSerializedName(), other.getSecond(), (a, b) -> joined(ops, a, b));
                continue;
            }
            if (REPORTED.add(other.getFirst())) LOG.warn("Legacy Connector: no mod made the mob category \"{}\"; the mobs listed under it spawn with those of their own category", other.getFirst());
            T whole = other.getSecond();
            for (T mob : spawns(ops, whole)) {
                String type = ops.get(mob, "type").flatMap(ops::getStringValue).result().orElse("");
                MobCategory own = ofType.apply(type);
                // an entry of an unknown mob stays where the game reports and drops it
                out.merge((own == null ? MobCategory.MONSTER : own).getSerializedName(), withSpawns(ops, whole, List.of(mob)), (a, b) -> joined(ops, a, b));
            }
        }
        if (!changed[0]) return input;
        Map<T, T> made = new LinkedHashMap<>();
        out.forEach((k, v) -> made.put(ops.createString(k), v));
        T replaced = ops.createMap(made);
        return new MapLike<>() {
            @Override
            public T get(T key) {
                return ops.getStringValue(key).result().filter(field::equals).isPresent() ? replaced : input.get(key);
            }

            @Override
            public T get(String key) {
                return field.equals(key) ? replaced : input.get(key);
            }

            @Override
            public Stream<Pair<T, T>> entries() {
                return input.entries().map(e -> ops.getStringValue(e.getFirst()).result().filter(field::equals).isPresent() ? Pair.of(e.getFirst(), replaced) : e);
            }
        };
    }

    private static <T> List<T> spawns(DynamicOps<T> ops, T value) {
        T list = ops.get(value, "spawns").result().orElse(value);
        return ops.getStream(list).result().map(Stream::toList).orElse(List.of());
    }

    private static <T> T withSpawns(DynamicOps<T> ops, T value, List<T> mobs) {
        T list = ops.createList(mobs.stream());
        return ops.get(value, "spawns").result().isPresent() ? ops.set(value, "spawns", list) : list;
    }

    private static <T> T joined(DynamicOps<T> ops, T a, T b) {
        List<T> all = new ArrayList<>(spawns(ops, a));
        all.addAll(spawns(ops, b));
        return withSpawns(ops, a, all);
    }
}
