package legacyconnector.v1_20_1.net.minecraftforge.client.textures;

import com.google.gson.JsonObject;
import java.io.IOException;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

/** Forge 1.20.1's {@code forge} section of a texture's {@code .mcmeta}: the custom sprite loader it names, if any. */
public final class ForgeTextureMetadata {
    public static final ForgeTextureMetadata EMPTY = new ForgeTextureMetadata(null);
    public static final Serializer SERIALIZER = new Serializer();

    @Nullable
    private final ITextureAtlasSpriteLoader loader;

    public ForgeTextureMetadata(@Nullable ITextureAtlasSpriteLoader loader) {
        this.loader = loader;
    }

    @Nullable
    public ITextureAtlasSpriteLoader getLoader() {
        return loader;
    }

    public static ForgeTextureMetadata forResource(@Nullable Resource resource) throws IOException {
        if (resource == null) return EMPTY;
        return resource.metadata().getSection(SERIALIZER).orElse(EMPTY);
    }

    /** Layer: the loader name the texture's {@code forge} section gives, registered or not; null when it names none. */
    @Nullable
    public static Identifier mcc$loaderName(@Nullable Resource resource) throws IOException {
        return resource == null ? null : resource.metadata().getSection(NAME).orElse(null);
    }

    private static final MetadataSectionSerializer<Identifier> NAME = new MetadataSectionSerializer<>() {
        @Override
        public String getMetadataSectionName() {
            return "forge";
        }

        @Override
        public Identifier fromJson(JsonObject json) {
            return json.has("loader") ? Identifier.tryParse(GsonHelper.getAsString(json, "loader")) : null;
        }
    };

    public static final class Serializer implements MetadataSectionSerializer<ForgeTextureMetadata> {
        @Override
        public String getMetadataSectionName() {
            return "forge";
        }

        /**
         * The loader the section names. Forge threw for a loader nobody registered (the texture then failed to load); NeoForge ignores the section, so here
         * such a texture loads as a plain sprite.
         */
        @Override
        public ForgeTextureMetadata fromJson(JsonObject json) {
            if (!json.has("loader")) return EMPTY;
            Identifier id = Identifier.tryParse(GsonHelper.getAsString(json, "loader"));
            ITextureAtlasSpriteLoader found = id == null ? null : TextureAtlasSpriteLoaderManager.get(id);
            return found == null ? EMPTY : new ForgeTextureMetadata(found);
        }
    }
}
