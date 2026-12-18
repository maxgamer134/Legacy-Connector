package org.kylepitcock.legacyconnector.v1_17_1.migrate;

import java.util.List;
import java.util.Set;

/**
 * Minecraft 1.16's and 1.17's {@code net.minecraft.tags.SetTag}: a tag of a fixed set of values ({@code SetTag.empty()}, {@code SetTag.create(set)}).
 * 1.18 dropped it with the {@code Tag} interface; forward stage A2 renames the class here ({@code forward/1.17.1/mc-classes.tsv}).
 */
public class SetTag1171<T> implements Tag1171<T> {
    private static final SetTag1171<Object> EMPTY = new SetTag1171<>(Set.of());

    private final Set<T> values;
    private final List<T> list;

    protected SetTag1171(Set<T> values) {
        this.values = values;
        this.list = List.copyOf(values);
    }

    @SuppressWarnings("unchecked")
    public static <T> SetTag1171<T> empty() {
        return (SetTag1171<T>) EMPTY;
    }

    public static <T> SetTag1171<T> create(Set<T> values) {
        return new SetTag1171<>(values);
    }

    @Override
    public boolean contains(T value) {
        return values.contains(value);
    }

    @Override
    public List<T> getValues() {
        return list;
    }
}
