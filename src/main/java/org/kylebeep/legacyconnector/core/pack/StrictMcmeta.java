package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

/**
 * A mod's .mcmeta as the game can read it, for the copies the layer makes of one (an ore texture on deepslate keeps its animation). The old games read
 * the file leniently, and mods shipped trailing commas in it; the strict reader of today drops the whole sprite. The translated jar's own copy is made
 * strict by the loader ({@code LegacyResourceConverter.sanitizeMcmeta}), but these are read from the file as the mod wrote it.
 */
public final class StrictMcmeta {
    private static final Gson GSON = new Gson();

    private StrictMcmeta() {}

    public static byte[] of(byte[] data) {
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("﻿")) text = text.substring(1);
            var reader = new JsonReader(new StringReader(text));
            reader.setLenient(true);
            JsonElement root = JsonParser.parseReader(reader);
            dropNulls(root); // what a comma before a closing bracket leaves
            return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    private static void dropNulls(JsonElement element) {
        if (element.isJsonArray()) {
            var array = element.getAsJsonArray();
            for (int i = array.size() - 1; i >= 0; i--) {
                if (array.get(i).isJsonNull()) array.remove(i);
                else dropNulls(array.get(i));
            }
        } else if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) dropNulls(entry.getValue());
        }
    }
}
