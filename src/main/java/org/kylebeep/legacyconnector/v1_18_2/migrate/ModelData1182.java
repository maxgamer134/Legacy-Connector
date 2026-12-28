package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.model.data.ModelProperty;

/**
 * Forge 1.18.2's model data ({@code IModelData}, {@code ModelDataMap}, {@code EmptyModelData}) on 1.21.1's {@code ModelData} (forward stage B maps
 * the three classes onto it). The old map was mutable: {@code new ModelDataMap()} is a fresh {@code ModelData} whose map {@link #setData} writes
 * into (its own map: the builder allocates one per instance). {@code EMPTY} stays empty, as {@code EmptyModelData.setData} did nothing.
 */
public final class ModelData1182 {
    private ModelData1182() {}

    /** {@code new ModelDataMap()}. */
    public static ModelData newMap() {
        return ModelData.builder().build();
    }

    /** {@code new ModelDataMap.Builder()}. */
    public static ModelData.Builder newBuilder() {
        return ModelData.builder();
    }

    /** {@code data.setData(property, value)}: answers the value (null for the empty data, which keeps nothing). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object setData(ModelData data, ModelProperty property, Object value) {
        if (data == null || data == ModelData.EMPTY) return null;
        ((java.util.Map) PROPERTIES.get(data)).put(property, value);
        return value;
    }

    /** {@code ModelDataMap.backingMap} (a mod's accessor): the data's own map. */
    public static java.util.Map<?, ?> backingMap(ModelData data) {
        return (java.util.Map<?, ?>) PROPERTIES.get(data);
    }

    /** ModelData's private property map (a NeoForge class: the access transformer reaches only Minecraft's). */
    private static final java.lang.invoke.VarHandle PROPERTIES;

    static {
        try {
            PROPERTIES = java.lang.invoke.MethodHandles.privateLookupIn(ModelData.class, java.lang.invoke.MethodHandles.lookup())
                    .findVarHandle(ModelData.class, "properties", java.util.Map.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** {@code builder.withProperty(property)}: the property with no value yet. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ModelData.Builder withProperty(ModelData.Builder builder, ModelProperty property) {
        return builder.with(property, null);
    }

    /**
     * Forge 1.18.2's static {@code ModelDataManager.requestModelDataRefresh(blockEntity)} (PneumaticCraft refreshes a block's model data from a network
     * packet): NeoForge's manager is per level, {@code requestRefresh} an instance method of it. The block entity's client level's manager is asked;
     * outside a client level nothing is refreshed, as Forge did nothing there.
     */
    public static void requestRefresh(net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (blockEntity == null) return;
        var manager = org.kylebeep.legacyconnector.v1_20_1.migrate.Round10Compat.modelDataManager((net.minecraft.world.level.BlockGetter) blockEntity.getLevel());
        if (manager != null) manager.requestRefresh(blockEntity);
    }
}
