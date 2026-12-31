package org.kylebeep.legacyconnector.compat.curios;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;

/** The Curios slot files of the generated data pack. Bauble mods of two versions write the same ones: a slot then has as many places as the one that wants more. */
final class SlotFiles {
    private SlotFiles() {}

    static String path(String id) {
        return "data/legacyconnector/curios/slots/" + id + ".json";
    }

    /** {@code byTag}: a slot Curios does not have, which takes the items of its tag. */
    static void put(Map<String, Supplier<byte[]>> out, String id, int size, boolean byTag) {
        JsonObject slot = new JsonObject();
        Supplier<byte[]> before = out.get(path(id));
        if (before != null) {
            slot = JsonParser.parseString(new String(before.get(), StandardCharsets.UTF_8)).getAsJsonObject();
            size = Math.max(size, slot.get("size").getAsInt());
        }
        slot.addProperty("size", size);
        if (byTag) {
            JsonArray validators = new JsonArray();
            validators.add("curios:tag");
            slot.add("validators", validators);
        }
        byte[] bytes = slot.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path(id), () -> bytes);
    }
}
