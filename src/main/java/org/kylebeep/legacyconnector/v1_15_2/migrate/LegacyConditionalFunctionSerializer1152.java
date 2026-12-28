package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LootCompat;

/**
 * Minecraft 1.15's {@code LootItemConditionalFunction.Serializer}: reads the {@code conditions} array itself and hands the function the parsed array
 * (as {@link org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyConditionalFunctionSerializer} does for 1.16-1.20), with 1.15's name and class.
 * The conditions are written by {@link LootCompat} (1.21.1 keeps them in the function object), so {@link #serialize} has nothing to add.
 */
public abstract class LegacyConditionalFunctionSerializer1152<T extends LootItemConditionalFunction> extends LegacyFunctionSerializer1152<T> {
    protected LegacyConditionalFunctionSerializer1152(Identifier name, Class<T> clazz) {
        super(name, clazz);
    }

    @Override
    public void serialize(JsonObject json, T value, JsonSerializationContext context) {}

    @Override
    public final T deserialize(JsonObject json, JsonDeserializationContext context) {
        return deserialize(json, context, LootCompat.conditions(json));
    }

    public abstract T deserialize(JsonObject json, JsonDeserializationContext context, LootItemCondition[] conditions);
}
