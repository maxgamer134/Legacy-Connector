package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.network.syncher.EntityDataSerializer;

/**
 * Forge's {@code DataSerializerEntry} (up to 1.19.2): the registry entry that wrapped an {@code EntityDataSerializer}. Since 1.19.3 the
 * entity data serializer registry holds the serializers themselves, so the entry IS its serializer: {@code new DataSerializerEntry(s)} answers
 * {@code s} and {@code getSerializer()} answers the receiver (forward stage C).
 */
public final class DataSerializers1192 {
    private DataSerializers1192() {}

    /** {@code ForgeRegistries.DATA_SERIALIZERS} up to Forge 39, where the field is the registry itself and not a supplier of it. */
    @SuppressWarnings("rawtypes")
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry registry() {
        return legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENTITY_DATA_SERIALIZERS.get();
    }

    public static EntityDataSerializer<?> entry(EntityDataSerializer<?> serializer) {
        return serializer;
    }

    public static EntityDataSerializer<?> getSerializer(EntityDataSerializer<?> entry) {
        return entry;
    }
}
