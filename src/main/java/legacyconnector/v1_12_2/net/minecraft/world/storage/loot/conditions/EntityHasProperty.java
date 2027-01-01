package legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.JsonUtils;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.properties.EntityProperty;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.properties.EntityPropertyManager;

/** 1.12.2 loot condition: every property holds for the entity (without such an entity it fails). */
public class EntityHasProperty implements LootCondition {
    private final EntityProperty[] properties;
    private final LootContext.EntityTarget target;

    public EntityHasProperty(EntityProperty[] properties, LootContext.EntityTarget target) {
        this.properties = properties;
        this.target = target;
    }

    @Override
    public boolean testCondition(Random rand, LootContext context) {
        Entity entity = context.getEntity(target);
        if (entity == null) return false;
        for (EntityProperty property : properties) if (!property.testProperty(rand, entity)) return false;
        return true;
    }

    public static class Serializer extends LootCondition.Serializer<EntityHasProperty> {
        protected Serializer() {
            super(new ResourceLocation("entity_properties"), EntityHasProperty.class);
        }

        /** For the registration of the game's own types. */
        public static Serializer mcc$make() {
            return new Serializer();
        }

        @Override
        public void serialize(JsonObject json, EntityHasProperty value, JsonSerializationContext context) {
            JsonObject all = new JsonObject();
            for (EntityProperty property : value.properties) {
                EntityProperty.Serializer<EntityProperty> serializer = EntityPropertyManager.getSerializerFor(property);
                all.add(serializer.getName().toString(), serializer.serialize(property, context));
            }
            json.add("properties", all);
            json.add("entity", context.serialize(value.target));
        }

        @Override
        public EntityHasProperty deserialize(JsonObject json, JsonDeserializationContext context) {
            var entries = JsonUtils.getJsonObject(json, "properties").entrySet();
            EntityProperty[] properties = new EntityProperty[entries.size()];
            int i = 0;
            for (var entry : entries) {
                properties[i++] = EntityPropertyManager.getSerializerForName(new ResourceLocation(entry.getKey())).deserialize(entry.getValue(), context);
            }
            return new EntityHasProperty(properties, JsonUtils.deserializeClass(json, "entity", context, LootContext.EntityTarget.class));
        }
    }
}
