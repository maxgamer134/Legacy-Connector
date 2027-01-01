package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylebeep.legacyconnector.mixin.AttributeMapAccess;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EarlyAttributes;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAttributes1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SoftLink1201Runtime;
import org.slf4j.LoggerFactory;

/**
 * Attributes a mod of 1.13.2 to 1.15.2 makes itself. They were plain objects known by their name, and a mod added one to any entity's map, mostly in Forge's
 * {@code EntityConstructing}: the map was made when it was first asked for (read in {@code LivingEntity.getAttributes} and {@code registerAttribute} of
 * 1.15.2). 1.21.1 saves and sends an attribute by its registry entry, and makes the map after that event.
 */
public final class OwnAttributes1152 {
    private record Made(Attribute attribute, ResourceLocation id) {}

    private static final List<Made> MADE = new ArrayList<>();
    private static final Set<ResourceLocation> IDS = new HashSet<>();
    private static boolean closed;
    /** Attributes made too late to be registered, by the map they were added to: only the mod itself finds them. */
    private static final Map<AttributeMap, Map<Attribute, AttributeInstance>> LATE = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    /** The maps asked for before their entity's constructor made one. */
    private static final Map<LivingEntity, AttributeMap> EARLY = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private OwnAttributes1152() {}

    /** After {@code new RangedAttribute(parent, name, ...)}: the attribute and its name (a hook after a constructor gets its values as objects). */
    public static void made(Object attribute, Object name) {
        synchronized (MADE) {
            if (!closed) add((Attribute) attribute, SoftLink1201Runtime.callerMod(), (String) name);
            else LoggerFactory.getLogger("LegacyConnector").warn("Attribute {} was made after attributes are registered; it is neither saved nor sent to clients", name);
        }
    }

    /** The id is settled here: an effect that gets the attribute before it is registered keeps the holder of the coming entry ({@link HolderCompat#holder}). */
    static ResourceLocation add(Attribute attribute, String mod, String name) {
        ResourceLocation id = id(mod, name);
        for (int i = 2; !IDS.add(id); i++) id = id(mod, name + "_" + i);
        MADE.add(new Made(attribute, id));
        EarlyAttributes.put(attribute, DeferredHolder.create(Registries.ATTRIBUTE, id));
        return id;
    }

    /** Mod bus listener, last of all: the attributes made so far get an entry. */
    public static void onRegister(RegisterEvent event) {
        event.register(Registries.ATTRIBUTE, helper -> {
            synchronized (MADE) {
                closed = true;
                for (Made m : MADE) {
                    if (BuiltInRegistries.ATTRIBUTE.wrapAsHolder(m.attribute).kind() == Holder.Kind.REFERENCE) continue;
                    if (!BuiltInRegistries.ATTRIBUTE.containsKey(m.id)) {
                        helper.register(m.id, m.attribute);
                        continue;
                    }
                    EarlyAttributes.remove(m.attribute); // its holder names the other one's entry
                    LoggerFactory.getLogger("LegacyConnector").warn("Attribute {} is registered already; the old mod's own is neither saved nor sent to clients", m.id);
                }
                MADE.clear();
            }
        });
    }

    static ResourceLocation id(String mod, String name) {
        String path = name.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        return ResourceLocation.fromNamespaceAndPath(ResourceLocation.isValidNamespace(mod) && !mod.isEmpty() ? mod : "legacyconnector", path);
    }

    /** {@code entity.getAttributes()}: also while the entity is being constructed; its constructor takes this map ({@link #take}). */
    public static AttributeMap attributes(LivingEntity entity) {
        AttributeMap map = entity.getAttributes();
        return map != null ? map : EARLY.computeIfAbsent(entity, e -> new AttributeMap(OldAttributes1201.defaults(e, DefaultAttributes.getSupplier(type(e)))));
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.world.entity.EntityType<? extends LivingEntity> type(LivingEntity entity) {
        return (net.minecraft.world.entity.EntityType<? extends LivingEntity>) entity.getType();
    }

    /** {@code entity.getAttribute(attribute)}. */
    public static AttributeInstance attribute(LivingEntity entity, Attribute attribute) {
        AttributeMap map = attributes(entity);
        AttributeInstance there = map.getInstance(HolderCompat.holder(attribute));
        return there != null || LATE.isEmpty() ? there : LATE.getOrDefault(map, Map.of()).get(attribute);
    }

    /** The map a mod asked for before the entity's constructor came to make its own, or that one. */
    public static AttributeMap take(LivingEntity entity, AttributeMap made) {
        if (EARLY.isEmpty()) return made;
        AttributeMap early = EARLY.remove(entity);
        return early == null ? made : early;
    }

    /** {@code map.registerAttribute(attribute)}: the entity has the attribute from now on. */
    public static AttributeInstance register(AttributeMap map, Attribute attribute) {
        Holder<Attribute> holder = HolderCompat.holder(attribute);
        AttributeInstance there = map.getInstance(holder);
        if (there != null) return there;
        if (holder.kind() != Holder.Kind.REFERENCE) { // it cannot be saved: said once when it was made
            return LATE.computeIfAbsent(map, m -> Collections.synchronizedMap(new IdentityHashMap<>())).computeIfAbsent(attribute, a -> new AttributeInstance(holder, i -> {}));
        }
        AttributeMapAccess access = (AttributeMapAccess) map;
        AttributeInstance added = new AttributeInstance(holder, access::legacyconnector$modified);
        access.legacyconnector$attributes().put(holder, added);
        return added;
    }
}
