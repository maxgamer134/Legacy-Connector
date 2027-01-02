package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.NativeMods;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * Curio slots a mod registers by message ({@code SlotTypeMessage}, the only way until 1.19.2, still taken in 1.20.1): Curios up to 5 gave each of them to
 * the player. Curios 9 still reads the message as the slot's type, but only a data file says who has the slot, so the player had none and nothing
 * could be worn. The layer writes that file for the slots its mods asked for.
 */
public final class CuriosSlots1201 {
    private static final String FILE = "data/legacyconnector/curios/entities/registered_by_message.json";

    private CuriosSlots1201() {}

    public static void install() {
        GeneratedPack.addContributor((type, out) -> {
            // asked when the data is read: the messages are processed by then, at the end of loading
            if (type == PackType.SERVER_DATA && NativeMods.isLoaded("curios")) {
                Map<String, Integer> before = org.kylebeep.legacyconnector.v1_14_4.curios.CurioImc1144.slots();
                contribute(out, messages(), Forge1201Runtime.modIds()::contains, before);
            }
        });
    }

    static void contribute(Map<String, Supplier<byte[]>> out, Map<String, ? extends Collection<String>> slotToMods, Predicate<String> translated) {
        contribute(out, slotToMods, translated, Map.of());
    }

    /** {@code before}: the slots (with their sizes) 1.14 and 1.15 mods asked for, which Curios 9 did not read: their slot types are written here too. */
    static void contribute(Map<String, Supplier<byte[]>> out, Map<String, ? extends Collection<String>> slotToMods, Predicate<String> translated,
            Map<String, Integer> before) {
        Set<String> slots = new TreeSet<>();
        slotToMods.forEach((slot, mods) -> {
            if (mods.stream().anyMatch(translated)) slots.add(slot);
        });
        before.forEach((slot, size) -> {
            slots.add(slot);
            byte[] type = ("{\"size\":" + size + "}").getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/curios/slots/" + slot + ".json", () -> type);
        });
        if (slots.isEmpty()) return;
        JsonArray entities = new JsonArray();
        entities.add("minecraft:player");
        JsonArray names = new JsonArray();
        slots.forEach(names::add);
        JsonObject file = new JsonObject();
        file.add("entities", entities);
        file.add("slots", names);
        byte[] bytes = file.toString().getBytes(StandardCharsets.UTF_8);
        out.put(FILE, () -> bytes);
    }

    /** Slot id to the mods that sent a message for it; Curios keeps it outside its API. */
    @SuppressWarnings("unchecked")
    private static Map<String, Set<String>> messages() {
        try {
            return (Map<String, Set<String>>) Class.forName("top.theillusivec4.curios.common.slottype.LegacySlotManager").getMethod("getIdsToMods").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            com.mojang.logging.LogUtils.getLogger().warn("Legacy Connector: the slots old mods registered with Curios are not known, the player may lack them", e);
            return Map.of();
        }
    }
}
