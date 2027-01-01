package org.kylebeep.legacyconnector.compat.forestry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.forestry.api.storage.BackpackManager;
import legacyconnector.v1_7_10.forestry.api.storage.IBackpackDefinition;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.compat.forestry.genetics.AlleleRegistry;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;

/**
 * What mods add to the backpacks of Forestry itself: by the message {@code add-backpack-items}, by {@code BackpackManager.definitions} and by the older
 * lists {@code BackpackManager.backpackItems}. Forestry CE's backpacks take what their item tag lists, so the additions go there. No Forestry CE class
 * is named here.
 */
public final class BackpackLists {
    /** In the order of {@code BackpackManager.backpackItems}. */
    static final List<String> OWN = List.of("miner", "digger", "forester", "hunter", "adventurer", "builder");

    private BackpackLists() {}

    /** One of Forestry's own backpacks, by Forestry 4's key. */
    static final class Own implements IBackpackDefinition {
        private final String key;
        private final Supplier<String> name;
        private final Supplier<int[]> colours;
        private final Predicate<ItemStack> takes;
        final List<ItemStack> added = new ArrayList<>();

        Own(String key, Supplier<String> name, Supplier<int[]> colours, Predicate<ItemStack> takes) {
            this.key = key;
            this.name = name;
            this.colours = colours;
            this.takes = takes;
        }

        @Override public String getKey() { return key; }
        @Override public String getName(ItemStack backpack) { return name.get(); }
        @Override public int getPrimaryColour() { return colours.get()[0]; }
        @Override public int getSecondaryColour() { return colours.get()[1]; }

        @Override
        public synchronized void addValidItem(ItemStack stack) {
            if (stack != null && stack.getItem() != null) added.add(stack.copy());
        }

        @Override
        @SuppressWarnings("rawtypes")
        public void addValidItems(List stacks) {
            for (Object stack : stacks) addValidItem((ItemStack) stack);
        }

        @Override
        public synchronized boolean isValidItem(ItemStack stack) {
            return stack != null && stack.getItem() != null && (listed(added, stack) || takes.test(stack));
        }
    }

    static boolean listed(List<ItemStack> list, ItemStack stack) {
        for (ItemStack s : list) {
            if (s.getItem() == stack.getItem() && (s.getItemDamage() == Short.MAX_VALUE || s.getItemDamage() == stack.getItemDamage())) return true;
        }
        return false;
    }

    /** The messages mods sent to Forestry, as its storage plugin read them ({@code key@mod:item;mod:item:meta;mod:item:*}). */
    public static void messages() {
        for (FMLInterModComms.IMCMessage message : FMLInterModComms.mcc$drain("Forestry")) {
            if (!message.key.equals("add-backpack-items")) {
                AlleleRegistry.LOG.info("Message {} to Forestry has no counterpart in modern Forestry", message.key);
                continue;
            }
            String text = message.isStringMessage() ? message.getStringValue() : "";
            String[] parts = text.split("@");
            IBackpackDefinition definition = parts.length == 2 ? BackpackManager.definitions.get(parts[0]) : null;
            if (definition == null) {
                AlleleRegistry.LOG.warn("Message add-backpack-items to Forestry names no backpack there is: {}", text);
                continue;
            }
            definition.addValidItems(stacks(parts[1]));
        }
    }

    /** Forestry 4's {@code ItemStackUtil.parseItemStackStrings} with a default metadata of 0. */
    static List<ItemStack> stacks(String text) {
        List<ItemStack> out = new ArrayList<>();
        for (String one : text.split("(\\s*;\\s*)+")) {
            String[] parts = one.trim().split(":+");
            if (one.isBlank()) continue;
            int meta = 0;
            try {
                if (parts.length == 3) meta = parts[2].equals("*") ? Short.MAX_VALUE : NumberFormat.getIntegerInstance().parse(parts[2]).intValue();
            } catch (ParseException e) {
                parts = new String[0];
            }
            Item item = parts.length == 2 || parts.length == 3 ? GameRegistry.findItem(parts[0], parts[1]) : null;
            if (item == null) AlleleRegistry.LOG.warn("No item for a Forestry backpack: {}", one);
            else out.add(new ItemStack(item, 1, meta));
        }
        return out;
    }

    /** The additions as the item tags Forestry CE's backpacks take from. */
    public static final GeneratedPack.Contributor DATA = (type, out) -> {
        if (type != PackType.SERVER_DATA) return;
        for (int i = 0; i < OWN.size(); i++) {
            List<ItemStack> added = new ArrayList<>(BackpackManager.backpackItems[i]);
            if (BackpackManager.definitions.get(OWN.get(i)) instanceof Own own) added.addAll(own.added);
            JsonObject tag = tag(added);
            if (tag == null) continue;
            byte[] bytes = tag.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/forestry/tags/item/backpack/allow/" + OWN.get(i) + ".json", () -> bytes);
        }
    };

    /** A tag of these items; null for none. */
    static JsonObject tag(List<ItemStack> stacks) {
        Set<String> ids = new TreeSet<>();
        for (ItemStack s : stacks) {
            // a tag holds items, not metadata: a kind without an item of its own would put the first kind's in
            if (s == null || s.getItem() == null || ItemBridge.missingSubtype(s.getItem(), s.getItemDamage())) continue;
            try {
                ids(RecipeBridge.ingredientJson(s), ids);
            } catch (RuntimeException e) {
                AlleleRegistry.LOG.warn("An item for a Forestry backpack has no modern item: {}", s, e);
            }
        }
        if (ids.isEmpty()) return null;
        JsonArray values = new JsonArray();
        for (String id : ids) {
            JsonObject value = new JsonObject();
            value.addProperty("id", id);
            value.addProperty("required", false);
            values.add(value);
        }
        JsonObject tag = new JsonObject();
        tag.add("values", values);
        return tag;
    }

    /** The items and tags an ingredient names. */
    private static void ids(JsonElement ingredient, Set<String> ids) {
        if (ingredient == null) return;
        if (ingredient.isJsonArray()) {
            for (JsonElement e : ingredient.getAsJsonArray()) ids(e, ids);
        } else if (ingredient.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : ingredient.getAsJsonObject().entrySet()) {
                boolean text = e.getValue().isJsonPrimitive();
                switch (e.getKey()) {
                    case "item" -> ids.add(e.getValue().getAsString());
                    case "tag" -> ids.add("#" + e.getValue().getAsString());
                    case "items" -> {
                        if (text) ids.add(e.getValue().getAsString());
                        else if (e.getValue().isJsonArray()) for (JsonElement id : e.getValue().getAsJsonArray()) {
                            if (id.isJsonPrimitive()) ids.add(id.getAsString());
                            else ids(id, ids);
                        }
                    }
                    default -> {
                        if (e.getKey().equals("children") || e.getKey().equals("base")) ids(e.getValue(), ids);
                    }
                }
            }
        }
    }
}
