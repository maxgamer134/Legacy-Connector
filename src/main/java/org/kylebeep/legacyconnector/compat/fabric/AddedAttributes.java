package org.kylebeep.legacyconnector.compat.fabric;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;

/**
 * PACK COMPAT: the attributes of two small libraries that Fabric mods up to 1.20.4 carry in their jars, Reach Entity Attributes and Step Height Entity
 * Attribute. Both have a base of 0, and the library added the value to the game's distance through mixins into the numbers in the game's code. 1.20.5 made
 * the distances attributes of the game and those numbers are gone: the client hit further, the server refused it, and the step height stayed the game's.
 * The value is added where 1.21.1 reads the distance, for the client's aim and the server's checks alike.
 */
public enum AddedAttributes {
    BLOCK_REACH("reach-entity-attributes", "reach"),
    ENTITY_REACH("reach-entity-attributes", "attack_range"),
    STEP_HEIGHT("stepheightentityattribute", "stepheight");

    final Identifier id;
    private Holder<Attribute> attribute;
    private boolean asked;

    AddedAttributes(String namespace, String path) {
        id = Identifier.fromNamespaceAndPath(namespace, path);
    }

    /** {@code base} and what the entity's attribute adds. */
    public double add(LivingEntity entity, double base) {
        if (!asked) {
            // entities exist only once the registries are complete
            attribute = BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
            asked = true;
        }
        AttributeInstance added = attribute == null ? null : entity.getAttribute(attribute);
        return added == null ? base : base + added.getValue();
    }
}
