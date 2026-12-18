package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.util.Set;

/**
 * Part of the Gson instances a translated mod builds ({@link LegacyGson#create}, {@link LegacyGson#newGson}): they read the vanilla enum constants 1.21.1 renamed by their old names too
 * (Apotheosis 1.16.5's boss data: {@code "operation": "MULTIPLY_BASE"}). Gson's own enum adapter matches the constant's field name, so the old name read as
 * null. These enums read both names and write the old one, as the mod's data was written ({@code Compat1201} keeps the renames for {@code valueOf} and
 * {@code name()}). Every other type is left to the mod's Gson.
 */
public final class LegacyGson1201 {
    private LegacyGson1201() {}

    private static final Set<Class<?>> RENAMED = Set.of(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.class,
            net.minecraft.world.entity.EquipmentSlot.Type.class, net.minecraft.world.level.storage.loot.LootContext.EntityTarget.class);

    public static final TypeAdapterFactory RENAMED_ENUMS = new TypeAdapterFactory() {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            Class<?> raw = type.getRawType();
            if (!RENAMED.contains(raw)) return null;
            Class enumType = raw;
            return (TypeAdapter<T>) new TypeAdapter<Enum<?>>() {
                @Override
                public void write(JsonWriter out, Enum<?> value) throws IOException {
                    if (value == null) out.nullValue();
                    else out.value(legacyconnector.v1_20_1.Compat1201.enumName(value));
                }

                @Override
                public Enum<?> read(JsonReader in) throws IOException {
                    if (in.peek() == JsonToken.NULL) {
                        in.nextNull();
                        return null;
                    }
                    String name = in.nextString();
                    try {
                        return legacyconnector.v1_20_1.Compat1201.enumValueOf(enumType, name);
                    } catch (IllegalArgumentException e) {
                        return null;   // as Gson's own enum adapter: an unknown name reads as null
                    }
                }
            };
        }
    };
}
