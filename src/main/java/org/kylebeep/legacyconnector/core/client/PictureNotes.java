package org.kylebeep.legacyconnector.core.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.packs.resources.ResourceMetadata;

/**
 * The file beside a picture that says how it moves (.mcmeta). 1.7.10 and 1.12.2 read it with Gson's JsonParser, which takes what JSON does not allow: a
 * comma after the last frame, comments, names without quotes. The modern game reads it strictly and leaves the whole picture out when it can not, so
 * the item is the purple chequered square (#151). A file that can not be read strictly is read the old way; every other file goes the game's own way.
 */
public final class PictureNotes {
    private PictureNotes() {}

    public interface Reader {
        ResourceMetadata read(InputStream in) throws IOException;
    }

    public static ResourceMetadata read(InputStream in, Reader game) throws IOException {
        byte[] bytes = in.readAllBytes();
        try {
            return game.read(new ByteArrayInputStream(bytes));
        } catch (JsonParseException strict) {
            JsonElement old;
            try {
                old = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            } catch (JsonParseException broken) {
                throw strict; // the old games could not read it either
            }
            if (!old.isJsonObject()) throw strict;
            // a comma after the last frame leaves an empty frame, which both games pass over
            return game.read(new ByteArrayInputStream(old.toString().getBytes(StandardCharsets.UTF_8)));
        }
    }
}
