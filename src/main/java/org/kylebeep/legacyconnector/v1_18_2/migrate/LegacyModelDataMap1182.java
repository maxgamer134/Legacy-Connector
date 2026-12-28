package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.HashMap;
import java.util.Map;
import net.neoforged.neoforge.model.data.ModelProperty;

/**
 * Forge 1.18.2's {@code ModelDataMap} as a super class: mods extended it (FramedBlocks' {@code FramedBlockData} keeps its camo state and hidden faces
 * on top of it). Forge 41 replaced it with the final {@code ModelData}, which nothing can extend, so the loader ({@code ModelData1182Pass}) puts this class
 * under such a subclass instead: a map of properties with 1.18.2's {@code getData}/{@code hasProperty}/{@code setData}, model data of the mod's own
 * kind ({@link LegacyModelData1182}) that {@link ModelDataBox1182} carries wherever 1.21.1 takes a {@code ModelData}.
 */
public class LegacyModelDataMap1182 implements LegacyModelData1182 {
    private final Map<ModelProperty<?>, Object> values = new HashMap<>();

    public LegacyModelDataMap1182() {}

    @Override
    public boolean has(ModelProperty<?> property) {
        return values.containsKey(property);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(ModelProperty<T> property) {
        return (T) values.get(property);
    }

    @Override
    public <T> T setData(ModelProperty<?> property, T value) {
        values.put(property, value);
        return value;
    }

    /** 1.18.2's name of {@link #has} (the map itself: a subclass's override under this name calls it as its super, and its {@code has} bridges to it). */
    public boolean hasProperty(ModelProperty<?> property) {
        return values.containsKey(property);
    }

    /** 1.18.2's name of {@link #get} (the map itself, as {@link #hasProperty}). */
    @SuppressWarnings("unchecked")
    public <T> T getData(ModelProperty<T> property) {
        return (T) values.get(property);
    }
}
