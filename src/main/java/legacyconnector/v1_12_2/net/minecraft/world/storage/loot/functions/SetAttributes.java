package legacyconnector.v1_12_2.net.minecraft.world.storage.loot.functions;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.RandomValueRange;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition;

/** 1.12.2 loot function: gives the stack attribute modifiers, each in one of its slots. */
public class SetAttributes extends LootFunction {
    private final Modifier[] modifiers;

    public SetAttributes(LootCondition[] conditions, Modifier[] modifiers) {
        super(conditions);
        this.modifiers = modifiers;
    }

    /** What the game wrote of it into a table's JSON. */
    public void mcc$write(com.google.gson.JsonObject json, com.google.gson.JsonSerializationContext context) {
        var all = new com.google.gson.JsonArray();
        for (Modifier m : modifiers) all.add(m.mcc$write(context));
        json.add("modifiers", all);
    }

    @Override
    public ItemStack apply(ItemStack stack, Random rand, LootContext context) {
        for (Modifier m : modifiers) {
            UUID id = m.uuid == null ? UUID.randomUUID() : m.uuid;
            EntityEquipmentSlot slot = m.slots[rand.nextInt(m.slots.length)];
            stack.addAttributeModifier(m.attributeName, new AttributeModifier(id, m.modifierName, m.amount.generateFloat(rand), m.operation), slot);
        }
        return stack;
    }

    public static class Modifier {
        private final String modifierName;
        private final String attributeName;
        private final int operation;
        private final RandomValueRange amount;
        private final UUID uuid;
        private final EntityEquipmentSlot[] slots;

        private Modifier(String modifierName, String attributeName, int operation, RandomValueRange amount, EntityEquipmentSlot[] slots, UUID uuid) {
            this.modifierName = modifierName;
            this.attributeName = attributeName;
            this.operation = operation;
            this.amount = amount;
            this.uuid = uuid;
            this.slots = slots;
        }

        JsonObject mcc$write(com.google.gson.JsonSerializationContext context) {
            JsonObject json = new JsonObject();
            json.addProperty("name", modifierName);
            json.addProperty("attribute", attributeName);
            json.addProperty("operation", switch (operation) {
                case 0 -> "addition";
                case 1 -> "multiply_base";
                case 2 -> "multiply_total";
                default -> throw new IllegalArgumentException("Unknown operation " + operation);
            });
            json.add("amount", context.serialize(amount));
            if (uuid != null) json.addProperty("id", uuid.toString());
            if (slots.length == 1) {
                json.addProperty("slot", slots[0].getName());
            } else {
                var names = new com.google.gson.JsonArray();
                for (EntityEquipmentSlot s : slots) names.add(s.getName());
                json.add("slot", names);
            }
            return json;
        }

        public static Modifier mcc$read(JsonObject json, JsonDeserializationContext context) {
            int operation = switch (string(json, "operation")) {
                case "addition" -> 0;
                case "multiply_base" -> 1;
                case "multiply_total" -> 2;
                default -> throw new JsonSyntaxException("Unknown attribute modifier operation " + string(json, "operation"));
            };
            JsonElement slot = json.get("slot");
            List<JsonElement> names = slot != null && slot.isJsonArray() ? slot.getAsJsonArray().asList() : slot != null && slot.isJsonPrimitive() ? List.of(slot) : List.of();
            if (names.isEmpty()) throw new JsonSyntaxException("Invalid or missing attribute modifier slot; must be either string or array of strings.");
            EntityEquipmentSlot[] slots = names.stream().map(name -> EntityEquipmentSlot.fromString(name.getAsString())).toArray(EntityEquipmentSlot[]::new);
            UUID uuid = null;
            if (json.has("id")) {
                try {
                    uuid = UUID.fromString(string(json, "id"));
                } catch (IllegalArgumentException e) {
                    throw new JsonSyntaxException("Invalid attribute modifier id '" + string(json, "id") + "' (must be UUID format, with dashes)");
                }
            }
            return new Modifier(string(json, "name"), string(json, "attribute"), operation, context.deserialize(json.get("amount"), RandomValueRange.class), slots, uuid);
        }

        private static String string(JsonObject json, String key) {
            if (!json.has(key) || !json.get(key).isJsonPrimitive()) throw new JsonSyntaxException("Missing " + key + ", expected to find a string");
            return json.get(key).getAsString();
        }
    }
}
