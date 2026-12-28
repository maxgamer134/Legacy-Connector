package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyTagEntry1182;

/**
 * A mod's own tag entry kind of 1.14 and 1.15. {@code Tag.Entry} had other methods there than the 1.16 to 1.18 interface {@link LegacyTagEntry1182} hosts:
 * {@code canBuild(tagLookup)} says whether the tags the entry needs are there (default: yes), {@code build(collection)} adds the values, and
 * {@code serializeTo(array, idOf)} writes them. The stage's {@code mc-uninterfaces.txt} makes a mod's entry class extend this one.
 *
 * <p>The 1.21.1 tag loader works on holders where 1.15 worked on the blocks and items themselves: tags are handed to the mod with their plain values,
 * and what the mod adds becomes its registry's holder (a value no registry has is left out). The tags an entry asks for in {@code canBuild} are reported
 * as optional dependencies, so the loader resolves them first; the question is then asked again with the real tags.
 */
public abstract class LegacyTagEntry1152 extends LegacyTagEntry1182 {
    protected LegacyTagEntry1152() {
    }

    /** 1.15's {@code Tag.Entry.canBuild(tagLookup)}. */
    @SuppressWarnings("rawtypes")
    public boolean canBuild(Function tags) {
        return true;
    }

    /** 1.15's {@code Tag.Entry.build(collection)}: adds the entry's values. */
    @SuppressWarnings("rawtypes")
    public abstract void build(Collection out);

    /** 1.15's {@code Tag.Entry.serializeTo(array, idOf)}. */
    @SuppressWarnings("rawtypes")
    public abstract void serializeTo(JsonArray array, Function idOf);

    @Override
    @SuppressWarnings("unchecked")
    public <T> boolean build(Function<Identifier, Tag1171<T>> tags, Function<Identifier, T> elements, Consumer<T> out) {
        Function<Identifier, Tag1171<Object>> plain = id -> plain(tags.apply(id));
        if (!canBuild(plain)) return false;
        List<Object> values = new ArrayList<>();
        build(values);
        for (Object value : values) {
            Object holder = value instanceof Holder<?> ? value : holder(value);
            if (holder != null) out.accept((T) holder);
        }
        return true;
    }

    @Override
    public void visitOptionalDependencies(Consumer<Identifier> visitor) {
        List<Identifier> asked = new ArrayList<>();
        try {
            canBuild((Function<Identifier, Tag1171<Object>>) id -> {
                asked.add(id);
                return null;
            });
        } catch (RuntimeException e) {
            // the entry uses the tag it asked for; what it asked is known by then
        }
        asked.stream().filter(Objects::nonNull).distinct().forEach(visitor);
    }

    @Override
    public void serializeTo(JsonArray json) {
        serializeTo(json, (Function<Object, Identifier>) LegacyTagEntry1152::idOf);
    }

    private static <T> Tag1171<Object> plain(Tag1171<T> tag) {
        if (tag == null) return null;
        java.util.LinkedHashSet<Object> values = new java.util.LinkedHashSet<>();
        for (T value : tag.getValues()) values.add(value instanceof Holder<?> h ? h.value() : value);
        return Tag1171.fromSet(values);
    }

    /** The holder of a registered value, or null. */
    @SuppressWarnings({"deprecation", "unchecked", "rawtypes"})
    static Holder<?> holder(Object value) {
        if (value instanceof Block b) return b.builtInRegistryHolder();
        if (value instanceof Item i) return i.builtInRegistryHolder();
        if (value instanceof Fluid f) return f.builtInRegistryHolder();
        if (value instanceof EntityType<?> t) return t.builtInRegistryHolder();
        Registry registry = registryOf(value);
        return registry == null ? null : registry.wrapAsHolder(value);
    }

    /** The id of a registered value, or null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Identifier idOf(Object value) {
        Registry registry = registryOf(value);
        return registry == null ? null : registry.getKey(value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Registry registryOf(Object value) {
        if (value == null) return null;
        for (Registry registry : BuiltInRegistries.REGISTRY) if (registry.getResourceKey(value).isPresent()) return registry;
        return null;
    }
}
