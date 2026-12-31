package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import java.lang.reflect.Type;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * {@code new Component.Serializer()} of 1.20.1: a Gson type adapter for text components ({@code JsonDeserializer<MutableComponent>},
 * {@code JsonSerializer<Component>}), which mods register on their own {@code GsonBuilder} (Dark Mode Everywhere's shader config). In 1.21.1 the class only
 * holds static methods, and Gson refused the object it made ({@code registerTypeAdapter}: IllegalArgumentException). This one reads through the 1.21.1
 * component codec and writes 1.20.1's form ({@link TextJson1201}), as the static {@code Component.Serializer.fromJson}/{@code toJsonTree} rows do. A mod class that extended either serializer
 * extends this class or {@link StyleAdapter} after translation (loader {@code Mc1201Migration}), so both stay open with public constructors.
 */
public class LegacyComponentSerializer implements JsonDeserializer<MutableComponent>, JsonSerializer<Component> {
    /** The constructor row of {@code Component$Serializer.<init>()V}. */
    public static LegacyComponentSerializer create() {
        return new LegacyComponentSerializer();
    }

    @Override
    public MutableComponent deserialize(JsonElement json, Type type, JsonDeserializationContext context) throws JsonParseException {
        return MiscCompat.fromJson(json);
    }

    @Override
    public JsonElement serialize(Component component, Type type, JsonSerializationContext context) {
        return RoundCompat.toJsonTree(component);
    }

    /** The constructor row of {@code Style$Serializer.<init>()V}: 1.21.1 kept the class and its constructor, but it is no longer a Gson adapter. */
    public static StyleAdapter createStyle() {
        return new StyleAdapter();
    }

    /** 1.20.1 {@code Style.Serializer}: an object reads as a style (anything else as null), an empty style writes as null; through the 1.21.1 style codec. */
    public static class StyleAdapter implements JsonDeserializer<Style>, JsonSerializer<Style> {
        @Override
        public Style deserialize(JsonElement json, Type type, JsonDeserializationContext context) throws JsonParseException {
            if (json == null || !json.isJsonObject()) return null;
            return Style.Serializer.CODEC.parse(MigrateContext.provider().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), MiscCompat.legacyText(json))
                    .getOrThrow(JsonParseException::new);
        }

        @Override
        public JsonElement serialize(Style style, Type type, JsonSerializationContext context) {
            return TextJson1201.styleTree(style, MigrateContext.provider());
        }
    }
}
