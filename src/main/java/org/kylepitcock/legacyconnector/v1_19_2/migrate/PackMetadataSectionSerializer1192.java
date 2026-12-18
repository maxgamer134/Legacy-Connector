package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonObject;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;

/**
 * 1.19.2's {@code PackMetadataSectionSerializer} (gone in 1.19.3, where {@code PackMetadataSection.TYPE} reads the "pack" section).
 * A 1.19.2 jar's {@code PackMetadataSection.SERIALIZER} reads {@link #INSTANCE}; every answer is the 1.21.1 type's, so a pack asked
 * for this section answers as if asked for {@code PackMetadataSection.TYPE}.
 *
 * <p>A mod pack that tests {@code serializer instanceof PackMetadataSectionSerializer} (and casts it) is asked with the game's own
 * {@code PackMetadataSection.TYPE} on 1.21.1: the loader turns such checks and casts into {@link #isInstance} and {@link #cast}, which take the
 * game's type as this serializer, as 1.19.2's game passed its own serializer.
 */
public class PackMetadataSectionSerializer1192 implements MetadataSectionType<PackMetadataSection> {
    public static final PackMetadataSectionSerializer1192 INSTANCE = new PackMetadataSectionSerializer1192();

    public PackMetadataSectionSerializer1192() {
    }

    /** {@code o instanceof PackMetadataSectionSerializer}: this serializer, or the game's pack section type (1.19.2's game passed its serializer). */
    public static boolean isInstance(Object o) {
        return o instanceof PackMetadataSectionSerializer1192 || o == PackMetadataSection.TYPE;
    }

    /** {@code (PackMetadataSectionSerializer) o}: the game's pack section type is this serializer; anything else casts as before. */
    public static PackMetadataSectionSerializer1192 cast(Object o) {
        return o == PackMetadataSection.TYPE ? INSTANCE : (PackMetadataSectionSerializer1192) o;
    }

    /** {@code PackMetadataSection.SERIALIZER}. */
    public static PackMetadataSectionSerializer1192 instance() {
        return INSTANCE;
    }

    @Override
    public String getMetadataSectionName() {
        return PackMetadataSection.TYPE.getMetadataSectionName();
    }

    @Override
    public PackMetadataSection fromJson(JsonObject json) {
        return PackMetadataSection.TYPE.fromJson(json);
    }

    @Override
    public JsonObject toJson(PackMetadataSection section) {
        return PackMetadataSection.TYPE.toJson(section);
    }
}
