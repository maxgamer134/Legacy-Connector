package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import java.lang.reflect.Type;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

/**
 * 1.16's {@code RandomValueBounds.Serializer}, the Gson adapter of the loot "random value range" (1.17 made the range a number provider,
 * {@code UniformGenerator}, which the class itself maps to). Mods register it with their own Gson to read ranges in their data files (Apotheosis'
 * boss gear and affixes): a number is a fixed value, an object has {@code min} and {@code max}, as 1.16 read them.
 */
public final class RandomValueBoundsSerializer1165 implements JsonDeserializer<UniformGenerator>, JsonSerializer<UniformGenerator> {
    public RandomValueBoundsSerializer1165() {}

    @Override
    public UniformGenerator deserialize(JsonElement json, Type type, JsonDeserializationContext context) throws JsonParseException {
        if (GsonHelper.isNumberValue(json)) {
            float value = GsonHelper.convertToFloat(json, "value");
            return UniformGenerator.between(value, value);
        }
        JsonObject o = GsonHelper.convertToJsonObject(json, "value");
        return UniformGenerator.between(GsonHelper.getAsFloat(o, "min"), GsonHelper.getAsFloat(o, "max"));
    }

    @Override
    public JsonElement serialize(UniformGenerator range, Type type, JsonSerializationContext context) {
        float min = constant(range.min());
        float max = constant(range.max());
        if (min == max) return new JsonPrimitive(min);
        JsonObject o = new JsonObject();
        o.addProperty("min", min);
        o.addProperty("max", max);
        return o;
    }

    /** A bound of a 1.16 range is a fixed number; a provider of another kind (not made from 1.16 data) writes 0. */
    private static float constant(NumberProvider p) {
        return p instanceof ConstantValue c ? c.value() : 0F;
    }
}
