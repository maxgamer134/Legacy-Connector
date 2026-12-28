package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.model.data.ModelProperty;

/**
 * A mod's own model data class ({@link LegacyModelData1182}) where 1.21.1 takes a {@code ModelData}: {@link #box} puts it inside one (under
 * {@link #LEGACY}), {@link #unbox} takes it out again where the mod casts or tests for its class, and the three methods of Forge 1.18.2's
 * {@code IModelData} answer for either kind. The loader calls these at the places it cannot type (returns, the last argument of a call, field
 * writes, casts and {@code instanceof} on the mod's classes, every {@code getData}/{@code hasProperty}/{@code setData}).
 */
public final class ModelDataBox1182 {
    /** The mod's own data inside a {@code ModelData}. */
    public static final ModelProperty<LegacyModelData1182> LEGACY = new ModelProperty<>();

    private ModelDataBox1182() {}

    /** Any model data as a {@code ModelData}. */
    public static ModelData box(Object data) {
        if (data == null || data instanceof ModelData) return (ModelData) data;
        if (data instanceof LegacyModelData1182 legacy) return ModelData.builder().with(LEGACY, legacy).build();
        throw new ClassCastException(data.getClass().getName() + " is not model data");
    }

    /**
     * {@code collection.toArray(new IModelData[n])}: the legacy element type is now the final {@code ModelData}, which a mod's own data cannot be
     * stored in; the elements are boxed into an array of the type asked for (as large as the collection, or the given array when it fits).
     */
    public static Object[] toArray(java.util.Collection<?> collection, Object[] into) {
        Object[] out = into.length >= collection.size() ? into
                : (Object[]) java.lang.reflect.Array.newInstance(into.getClass().getComponentType(), collection.size());
        int i = 0;
        for (Object e : collection) out[i++] = into instanceof ModelData[] ? box(e) : e;
        if (i < out.length) out[i] = null;
        return out;
    }

    /** The mod's own data a {@code ModelData} carries, or the value itself. */
    public static Object unbox(Object data) {
        if (data instanceof ModelData md && md != ModelData.EMPTY) {
            LegacyModelData1182 legacy = md.get(LEGACY);
            if (legacy != null) return legacy;
        }
        return data;
    }

    /**
     * {@code data instanceof ModelDataMap} (Forge 36/40): model data built with properties, which every {@code ModelData} but the empty one is; a mod's own
     * data class inside one ({@link #box}) was not a map.
     */
    public static boolean isModelDataMap(Object data) {
        return data instanceof ModelData md && md != ModelData.EMPTY && !md.has(LEGACY);
    }

    /** {@code data instanceof EmptyModelData} (Forge 36/40): the empty instance, which 1.21.1's {@code ModelData.EMPTY} is. */
    public static boolean isEmptyModelData(Object data) {
        return data == ModelData.EMPTY;
    }

    /** {@code data.getData(property)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object get(Object data, ModelProperty property) {
        Object own = unbox(data);
        if (own instanceof LegacyModelData1182 legacy) return legacy.get(property);
        return data == null ? null : ((ModelData) data).get(property);
    }

    /** {@code data.hasProperty(property)}. */
    public static boolean has(Object data, ModelProperty<?> property) {
        Object own = unbox(data);
        if (own instanceof LegacyModelData1182 legacy) return legacy.has(property);
        return data != null && ((ModelData) data).has(property);
    }

    /** {@code data.setData(property, value)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object setData(Object data, ModelProperty property, Object value) {
        Object own = unbox(data);
        if (own instanceof LegacyModelData1182 legacy) return legacy.setData(property, value);
        return ModelData1182.setData((ModelData) data, property, value);
    }
}
