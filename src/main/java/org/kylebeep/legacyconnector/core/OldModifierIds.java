package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.fixes.AttributeModifierIdFix;

/**
 * Attribute modifiers of a world older than 1.21. They had a UUID; the game's upgrade makes {@code minecraft:<uuid>} of it, while the layer gives a hosted
 * mod's modifier the id {@code legacyconnector:modifier/<uuid>}. A mod did not find the one it had saved: it could not take it away and added a second one.
 */
public final class OldModifierIds {
    private static final String LAYER = "legacyconnector", PREFIX = "modifier/";
    private static final int UUID_LENGTH = 36;
    /** The name a mob effect gave its modifiers: the effect's translation key and the amplifier. */
    private static final Pattern MOD_EFFECT = Pattern.compile("effect\\.(?!minecraft\\.)[^ ]+ -?\\d+");
    /** Attack damage and speed of an item: ids of the game's own for hosted mods too. */
    private static final UUID BASE_DAMAGE = UUID.fromString("cb3f55d3-645c-4f38-a497-9c13a33db5cf"), BASE_SPEED = UUID.fromString("fa233e1c-4180-4865-b01b-bcce9785aca3");

    private OldModifierIds() {}

    /** The UUID an upgraded modifier had; null for any other id. */
    public static UUID uuid(ResourceLocation id) {
        String path = id.getPath();
        if (path.length() != UUID_LENGTH || !id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) return null;
        try {
            UUID uuid = UUID.fromString(path);
            return uuid.toString().equals(path) ? uuid : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The id among {@code known} under which the upgrade left the modifier a hosted mod asks for as {@code id}; null when there is none. */
    public static ResourceLocation upgraded(Map<ResourceLocation, ?> known, ResourceLocation id) {
        if (known.isEmpty() || !id.getNamespace().equals(LAYER)) return null;
        String path = id.getPath();
        if (path.length() != PREFIX.length() + UUID_LENGTH || !path.startsWith(PREFIX)) return null;
        for (ResourceLocation k : known.keySet()) {
            if (k.getPath().length() == UUID_LENGTH && k.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) && path.endsWith(k.getPath())) return k;
        }
        return null;
    }

    /**
     * The upgrade of one list of modifiers. The modifiers of a mod's effect keep their UUID as the layer writes it: many such effects took the UUID of one of
     * the game's, which the upgrade turns into that effect's name, and nothing would ever take the modifier away.
     */
    public static Stream<Dynamic<?>> upgrade(Stream<Dynamic<?>> modifiers, UnaryOperator<Stream<Dynamic<?>>> game) {
        if (!OldForgeStacks.active()) return game.apply(modifiers);
        List<Dynamic<?>> rest = new ArrayList<>(), kept = new ArrayList<>();
        modifiers.forEach(m -> {
            UUID uuid = MOD_EFFECT.matcher(m.get("name").asString("")).matches() ? AttributeModifierIdFix.uuidFromIntArray(m.get("uuid").asIntStream().toArray()) : null;
            if (uuid == null || uuid.equals(BASE_DAMAGE) || uuid.equals(BASE_SPEED)) rest.add(m);
            else kept.add(m.set("id", m.createString(LAYER + ':' + PREFIX + uuid)).remove("uuid").remove("name"));
        });
        Stream<Dynamic<?>> upgraded = game.apply(rest.stream());
        return kept.isEmpty() ? upgraded : Stream.concat(upgraded, kept.stream());
    }
}
