package legacyconnector.v1_7_10.net.minecraft.client.resources;

import java.io.InputStream;

public interface IResource {
    InputStream getInputStream();

    boolean hasMetadata();

    /** A .mcmeta section ("animation", "texture", ...); mods' resources are served without any. */
    default legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection getMetadata(String name) {
        return null;
    }

    /**
     * Not in 1.7.10 (it came with 1.8): resource classes of 1.7.10 mods (DragonAPI) implement only the three methods above, so this has a
     * default; the layer's own resources answer their pack.
     */
    default String getResourcePackName() {
        return "Default";
    }
}
