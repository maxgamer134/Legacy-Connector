package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.kylebeep.legacyconnector.v1_17_1.migrate.SerializationTags1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171;

/**
 * Forge 36's {@code TagsUpdatedEvent} and its two kinds, {@code VanillaTagTypes} (block, item, fluid and entity tags) and {@code CustomTagTypes} (tags of
 * other registries), posted when tags were loaded (server data) or received (client). NeoForge posts one {@code TagsUpdatedEvent} for all; the layer
 * posts both kinds after it, vanilla first, as Forge 36 did. A listener of the base event gets both.
 */
public class TagsUpdated1165 extends Event {
    private static boolean installed;

    private final TagContainer1171 tags;

    public TagsUpdated1165() {
        this(null);
    }

    /** Forge 36's shape: the container a mod gives the event it makes. */
    public TagsUpdated1165(TagContainer1171 tags) {
        this.tags = tags;
    }

    public TagContainer1171 getTagManager() {
        return tags != null ? tags : SerializationTags1171.getInstance();
    }

    public static class VanillaTagTypes extends TagsUpdated1165 {
        public VanillaTagTypes() {
        }

        public VanillaTagTypes(TagContainer1171 tags) {
            super(tags);
        }
    }

    public static class CustomTagTypes extends TagsUpdated1165 {
        public CustomTagTypes() {
        }

        public CustomTagTypes(TagContainer1171 tags) {
            super(tags);
        }
    }

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (TagsUpdatedEvent e) -> {
            // a server's first tags come before the server is there: its registries, for the tags of data pack registries
            org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.remember(e.getRegistryAccess());
            NeoForge.EVENT_BUS.post(new VanillaTagTypes());
            NeoForge.EVENT_BUS.post(new CustomTagTypes());
        });
    }
}
