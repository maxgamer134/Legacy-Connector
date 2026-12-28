package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201;

/**
 * Up to 1.18.2 a painting item chose among every registered motive ({@code Painting(level, pos, direction)} went through {@code Registry.MOTIVE}). Since
 * 1.19 it takes the variants of {@code #minecraft:placeable}, a tag that mods written before it do not have: their paintings are added to it.
 */
public final class Paintings1182 {
    private Paintings1182() {}

    private static final String TAG = "data/minecraft/tags/painting_variant/placeable.json";

    /** {@code GeneratedPack.Contributor}. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        TreeSet<Identifier> ids = new TreeSet<>();
        for (Identifier id : WorldgenData1192.recorded(Registries.PAINTING_VARIANT).keySet()) {
            if (beforeTheTag(Forge1201Runtime.sourceVersion(WorldgenData1192.lossOwner(id)))) ids.add(id);
        }
        for (Identifier id : DataDrivenEntries1201.ids(Registries.PAINTING_VARIANT)) {
            if (beforeTheTag(Forge1201Runtime.sourceVersion(id.getNamespace()))) ids.add(id);
        }
        if (ids.isEmpty()) return;
        byte[] tag = tag(ids).toString().getBytes(StandardCharsets.UTF_8);
        out.put(TAG, () -> tag);   // the pack's map joins a tag that is written more than once
    }

    /** Entries that are not required: a painting that could not be written as data must not take the tag with it. */
    static JsonObject tag(Collection<Identifier> ids) {
        JsonArray values = new JsonArray();
        for (Identifier id : ids) {
            JsonObject value = new JsonObject();
            value.addProperty("id", id.toString());
            value.addProperty("required", false);
            values.add(value);
        }
        JsonObject tag = new JsonObject();
        tag.add("values", values);
        return tag;
    }

    /** Whether a mod's Minecraft version is one of 1.13 to 1.18. */
    static boolean beforeTheTag(String version) {
        return version != null && version.matches("1\\.1[3-8](\\..*)?");
    }
}
