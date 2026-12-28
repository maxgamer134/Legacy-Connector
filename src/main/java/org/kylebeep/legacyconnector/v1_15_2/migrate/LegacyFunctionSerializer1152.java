package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootSerializer;

/**
 * Minecraft 1.15's {@code LootItemFunction.Serializer} (1.16 replaced it by a function type in a registry): a JSON reader/writer that carries the
 * function's name and class. {@code LootItemFunctions.register(serializer)} registers a 1.21.1 function type over it ({@link Loot1152}).
 */
public abstract class LegacyFunctionSerializer1152<T extends LootItemFunction> implements LegacyLootSerializer<T> {
    private final Identifier name;
    private final Class<T> clazz;

    protected LegacyFunctionSerializer1152(Identifier name, Class<T> clazz) {
        this.name = name;
        this.clazz = clazz;
    }

    public Identifier getName() {
        return name;
    }

    public Class<T> getFunctionClass() {
        return clazz;
    }

    @Override
    public abstract void serialize(JsonObject json, T value, JsonSerializationContext context);

    @Override
    public abstract T deserialize(JsonObject json, JsonDeserializationContext context);
}
