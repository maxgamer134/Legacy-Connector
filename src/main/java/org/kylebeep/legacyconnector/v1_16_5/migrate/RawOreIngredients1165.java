package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.LegacyConfig;

/**
 * The item tags {@code legacyconnector:old_ores/<metal>} that the ore inputs of recipe files from before 1.17 are renamed to
 * ({@code DataConverter1201}): the ore tag, and with {@code oreDictionary.rawOresAsOres} the raw metal.
 */
public final class RawOreIngredients1165 {
    private RawOreIngredients1165() {}

    /** {@code GeneratedPack.Contributor}. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        boolean raw = LegacyConfig.rawOresAsOres();
        for (String metal : new String[] {"iron", "gold", "copper"}) {
            byte[] file = tag(metal, raw).toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/tags/item/old_ores/" + metal + ".json", () -> file);
        }
    }

    static JsonObject tag(String metal, boolean raw) {
        JsonArray values = new JsonArray();
        values.add("#c:ores/" + metal);
        if (raw) values.add("minecraft:raw_" + metal);
        JsonObject file = new JsonObject();
        file.add("values", values);
        return file;
    }
}
