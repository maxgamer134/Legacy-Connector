package legacyconnector.v1_21_1.net.minecraft.client.resources.model;

import java.util.Locale;
import net.minecraft.resources.Identifier;

/** The name of a baked model up to Minecraft 1.21.1: an id and a variant. */
public record ModelResourceLocation(Identifier id, String variant) {
    public static final String INVENTORY_VARIANT = "inventory";
    public static final String STANDALONE_VARIANT = "standalone";

    public ModelResourceLocation {
        variant = variant.toLowerCase(Locale.ROOT);
    }

    public static ModelResourceLocation vanilla(String path, String variant) {
        return new ModelResourceLocation(Identifier.withDefaultNamespace(path), variant);
    }

    public static ModelResourceLocation inventory(Identifier id) {
        return new ModelResourceLocation(id, INVENTORY_VARIANT);
    }

    public static ModelResourceLocation standalone(Identifier id) {
        return new ModelResourceLocation(id, STANDALONE_VARIANT);
    }

    public String getVariant() {
        return variant;
    }

    @Override
    public String toString() {
        return id + "#" + variant;
    }
}
