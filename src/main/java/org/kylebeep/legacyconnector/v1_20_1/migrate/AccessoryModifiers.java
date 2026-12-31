package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;

/**
 * The attribute modifiers of worn accessories (Curios, Trinkets) as both sides know them: 1.20.1 names a slot by UUID and keys the map by attribute, 1.21.1 names it
 * by id and keys by holder. Names no class of either library.
 */
public final class AccessoryModifiers {
    private AccessoryModifiers() {}

    /** A modifier id as the UUID the legacy code expects (and gets back from {@link #id}). */
    public static UUID uuid(ResourceLocation id) {
        String path = id.getPath();
        if (path.startsWith("modifier/")) {
            try {
                return UUID.fromString(path.substring("modifier/".length()));
            } catch (IllegalArgumentException e) {
                // not one of ours
            }
        }
        UUID old = org.kylebeep.legacyconnector.core.OldModifierIds.uuid(id);
        if (old != null) return old;
        return UUID.nameUUIDFromBytes(id.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** The modifier id for a legacy UUID: the one {@code new AttributeModifier(uuid, ...)} gets, so a modifier added as an object is found again by its UUID. */
    public static ResourceLocation id(UUID uuid) {
        return HolderCompat.modifierId(uuid);
    }

    /** Multimap keys to {@code Holder<Attribute>}; entries that already have one keep it (the library's own slot attributes). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Multimap holderKeys(Multimap legacy) {
        if (legacy == null) return null;
        Multimap out = LinkedHashMultimap.create();
        for (Object o : legacy.entries()) {
            Map.Entry e = (Map.Entry) o;
            Object k = e.getKey();
            out.put(k instanceof Attribute a ? BuiltInRegistries.ATTRIBUTE.wrapAsHolder(a) : k, e.getValue());
        }
        return out;
    }

    /** The reverse for what the library hands to legacy code. An attribute outside the registry keeps its holder, which no other holder replaces. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Multimap rawKeys(Multimap modern) {
        if (modern == null) return null;
        Multimap out = LinkedHashMultimap.create();
        for (Object o : modern.entries()) {
            Map.Entry e = (Map.Entry) o;
            Object k = e.getKey();
            out.put(k instanceof Holder<?> h && h.unwrapKey().isPresent() ? h.value() : k, e.getValue());
        }
        return out;
    }
}
