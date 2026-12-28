package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Collection;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/** 1.15's class {@code Tag} (an interface since 1.16, the chain's {@link Tag1171}) for a mod that extends it: a named tag, with the values its entries add. */
public class LegacyTag1152<T> implements Tag1171.Named<T> {
    private final Identifier id;
    private final Collection<?> source;
    private final java.util.Set<T> values;

    public LegacyTag1152(Identifier id) {
        this(id, List.of(), false);
    }

    /** 1.15's {@code Tag(id, entries, ordered)}: the entries add their values here; what the tag needs to know of other tags they were told before. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public LegacyTag1152(Identifier id, Collection<?> entries, boolean ordered) {
        this.id = id;
        this.source = entries;
        this.values = ordered ? new java.util.LinkedHashSet<>() : new java.util.HashSet<>();
        for (Object entry : entries) {
            if (entry instanceof LegacyTagEntry1152 old) old.build((Collection) values);
        }
    }

    @Override
    public Identifier getName() {
        return id;
    }

    /** 1.15's {@code Tag.getId()}. */
    public Identifier getId() {
        return id;
    }

    @Override
    public boolean contains(T value) {
        return values.contains(value);
    }

    @Override
    public List<T> getValues() {
        return List.copyOf(values);
    }

    /** 1.15's {@code getSource()}: the entries the tag was built from. */
    @SuppressWarnings("unchecked")
    public Collection<T> getSource() {
        return (Collection<T>) source;
    }
}
