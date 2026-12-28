package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * The attribute suppliers of Minecraft 1.15.2, 1.14.4 and 1.13.2 mods' entity types. Such a mod never registered one (1.15 built each entity's attribute map in its
 * constructor, {@code registerAttributes()}); without one, 1.21.1 cannot construct the entity. Every entity type of such a mod that has no supplier
 * when the native attribute creation event runs gets one holding every registered attribute at its default (mob defaults where 1.15's {@code Mob} set
 * them); the entity's own {@code registerAttributes()} then sets its values ({@code Attributes1152Pass}). A type that is not a living entity never reads it.
 */
public final class Attributes1152 {
    private Attributes1152() {}

    /** Mod bus listener of {@link EntityAttributeCreationEvent}. */
    @SuppressWarnings("unchecked")
    public static void onAttributeCreation(EntityAttributeCreationEvent event) {
        AttributeSupplier all = null;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String ns = BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace();
            if (!Forge1201Runtime.before1165(Forge1201Runtime.sourceVersion(ns))) continue;
            EntityType<? extends LivingEntity> living = (EntityType<? extends LivingEntity>) type;
            if (DefaultAttributes.hasSupplier(living)) continue;
            if (all == null) all = everyAttribute();
            event.put(living, all);
        }
    }

    /** Mob's defaults plus every other registered attribute at its default value. */
    static AttributeSupplier everyAttribute() {
        AttributeSupplier.Builder b = Mob.createMobAttributes();
        AttributeSupplier base = Mob.createMobAttributes().build();
        for (Holder.Reference<Attribute> a : BuiltInRegistries.ATTRIBUTE.listElements().toList()) {
            if (!base.hasAttribute(a)) b.add(a);
        }
        return b.build();
    }
}
