package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.tags.TagBuilder;
import net.minecraft.tags.TagFile;

/**
 * 1.18.2's {@code Tag.Builder.serializeToJson()} (forward stage B; the class is 1.21.1's {@code TagBuilder}): the tag file's JSON, {@code replace} and
 * {@code values}. 1.19 dropped the method; the same JSON comes from {@code TagFile.CODEC}. Mods that generate tags at run time (dynamic resource
 * packs) write it into their pack.
 */
public final class TagBuilders1182 {
    private TagBuilders1182() {}

    public static JsonObject serializeToJson(TagBuilder builder) {
        TagFile file = new TagFile(builder.build(), builder.shouldReplace());
        JsonElement json = TagFile.CODEC.encodeStart(JsonOps.INSTANCE, file).getOrThrow();
        JsonObject out = json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
        // 1.18.2 always wrote the flag; 1.21.1's codec leaves out a false one
        if (!out.has("replace")) out.addProperty("replace", builder.shouldReplace());
        return out;
    }
}
