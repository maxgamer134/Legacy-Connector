package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * JSON files of packs that mods of 1.12.2 and older serve while the game runs, in the form the game reads today. (The files of a mod's own jar are
 * written that way by the loader.) The old games let more pass than today's for these kinds: {@code .mcmeta} and {@code shaders/} files went through
 * {@code new JsonParser().parse(...)}, which is lenient, and 1.12.2's Forge read {@code blockstates/} with {@code Gson.fromJson}, lenient too. Comments,
 * names without quotes and a comma too many were all fine; today such a file is refused, and a texture with such an {@code .mcmeta} is left out whole.
 * Models, recipes and the sounds.json of 1.12.2 were read strictly then as now, so those files stay as they are.
 */
public final class OldJsonFiles {
    private static final com.google.gson.Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();

    private OldJsonFiles() {}

    /** {@code file} as it is, or in strict JSON when the old games read files of this name leniently. */
    public static IoSupplier<InputStream> of(String path, IoSupplier<InputStream> file) {
        if (file == null || !lenient(path)) return file;
        return () -> {
            try (InputStream in = file.get()) {
                if (in == null) throw new IOException("No " + path);
                byte[] data = in.readAllBytes();
                return new ByteArrayInputStream(path.endsWith(".mcmeta") ? metadata(data) : strict(data));
            }
        };
    }

    static boolean lenient(String path) {
        return path.endsWith(".mcmeta") || path.endsWith(".json") && (path.startsWith("shaders/") || path.startsWith("blockstates/"));
    }

    /** A file the old reader refused too is given on unchanged, for the game to report. */
    static byte[] strict(byte[] data) {
        try {
            JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    /**
     * An {@code .mcmeta} file. Of an animation's frames the old games took the numbers and the objects and passed over the rest (the empty one after
     * a last comma); its {@code width} and {@code height} were read and never used, a frame was a square as wide as the picture.
     */
    static byte[] metadata(byte[] data) {
        try {
            JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            if (root instanceof JsonObject all && all.get("animation") instanceof JsonObject animation) {
                animation.remove("width");
                animation.remove("height");
                if (animation.get("frames") instanceof JsonArray frames) {
                    for (int i = frames.size() - 1; i >= 0; i--) {
                        if (frames.get(i).isJsonNull() || frames.get(i).isJsonArray()) frames.remove(i);
                    }
                }
            }
            return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }
}
