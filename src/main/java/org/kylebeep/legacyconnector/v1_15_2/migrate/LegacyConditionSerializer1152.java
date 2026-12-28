package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootSerializer;

/**
 * Minecraft 1.15's {@code LootItemCondition.Serializer} (1.16 replaced it by a condition type in a registry): a JSON reader/writer that carries the
 * condition's name and class. {@code LootItemConditions.register(serializer)} registers a 1.21.1 condition type over it ({@link Loot1152}), and the
 * condition class answers that type ({@code getType}, which 1.15 conditions do not declare).
 */
public abstract class LegacyConditionSerializer1152<T extends LootItemCondition> implements LegacyLootSerializer<T> {
    private final Identifier name;
    private final Class<T> clazz;

    protected LegacyConditionSerializer1152(Identifier name, Class<T> clazz) {
        this.name = name;
        this.clazz = clazz;
    }

    public Identifier getName() {
        return name;
    }

    public Class<T> getPredicateClass() {
        return clazz;
    }

    @Override
    public abstract void serialize(JsonObject json, T value, JsonSerializationContext context);

    @Override
    public abstract T deserialize(JsonObject json, JsonDeserializationContext context);
}
