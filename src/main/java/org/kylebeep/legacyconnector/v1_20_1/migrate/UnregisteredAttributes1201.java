package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;

/**
 * An attribute put into an entity's default attributes before its mod registered it. Up to 1.20.1 a supplier held the attribute object, so the order did
 * not matter. 1.21.1 holds a {@code Holder}, and the one of an unregistered attribute is found by nobody: the later {@code getAttribute} answers null (a
 * Porting Lib hook of {@code maxUpStep} then stopped the game as soon as anything moved). The order is the other mods' doing: whatever builds the game's
 * suppliers first (an entity of a Fabric mod registered from its initializer) runs every hook of {@code createLivingAttributes} then. Once everything is
 * registered, each entity type that was given such an attribute gets it again under its registered holder.
 */
public final class UnregisteredAttributes1201 {
    private static final List<Attribute> GIVEN = new ArrayList<>();

    private UnregisteredAttributes1201() {}

    /** Notes a holder that went into a supplier builder. */
    static void added(Holder<Attribute> holder) {
        if (holder.kind() != Holder.Kind.DIRECT) return;
        synchronized (GIVEN) {
            if (GIVEN.stream().noneMatch(a -> a == holder.value())) GIVEN.add(holder.value());
        }
    }

    public static void register(IEventBus modBus) {
        // last: what mods add in this event is seen too
        modBus.addListener(EventPriority.LOWEST, EntityAttributeModificationEvent.class, UnregisteredAttributes1201::again);
    }

    private static void again(EntityAttributeModificationEvent event) {
        List<Attribute> given;
        synchronized (GIVEN) {
            given = List.copyOf(GIVEN);
        }
        for (Attribute attribute : given) {
            Holder<Attribute> registered = BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
            if (registered.kind() != Holder.Kind.REFERENCE) continue;
            Holder<Attribute> direct = Holder.direct(attribute);
            for (EntityType<? extends LivingEntity> type : event.getTypes()) {
                if (!event.has(type, direct) || event.has(type, registered)) continue;
                AttributeSupplier supplier = DefaultAttributes.getSupplier(type);
                event.add(type, registered, supplier != null && supplier.hasAttribute(direct) ? supplier.getBaseValue(direct) : attribute.getDefaultValue());
            }
        }
    }
}
