package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.mojang.serialization.JsonOps;
import java.lang.reflect.Type;
import net.minecraft.advancements.AdvancementProgress;

/**
 * Stands in for 1.20.1's {@code AdvancementProgress.Serializer}, the Gson adapter a mod registers to read and write the players' advancement files itself
 * (owo-lib's offline advancements). 1.21.1 has a codec for the same JSON.
 */
public class LegacyAdvancementProgressSerializer implements JsonSerializer<AdvancementProgress>, JsonDeserializer<AdvancementProgress> {
    @Override
    public JsonElement serialize(AdvancementProgress progress, Type type, JsonSerializationContext context) {
        return AdvancementProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow(JsonParseException::new);
    }

    @Override
    public AdvancementProgress deserialize(JsonElement json, Type type, JsonDeserializationContext context) throws JsonParseException {
        return AdvancementProgress.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(JsonParseException::new);
    }
}
