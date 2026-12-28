package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagBuilder;
import org.junit.jupiter.api.Test;

/** 1.18.2's {@code Tag.Builder.serializeToJson()}: replace flag and values, as the tag file. */
class TagBuilders1182Test {
    @Test
    void theTagFileJsonHasReplaceAndValues() {
        TagBuilder b = TagBuilder.create().addElement(Identifier.fromNamespaceAndPath("minecraft", "stone"))
                .addTag(Identifier.fromNamespaceAndPath("minecraft", "logs"));
        JsonObject json = TagBuilders1182.serializeToJson(b);
        assertEquals(false, json.get("replace").getAsBoolean());
        assertEquals("minecraft:stone", json.getAsJsonArray("values").get(0).getAsString());
        assertEquals("#minecraft:logs", json.getAsJsonArray("values").get(1).getAsString());
    }
}
