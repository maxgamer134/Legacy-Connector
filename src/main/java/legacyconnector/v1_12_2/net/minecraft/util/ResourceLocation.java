package legacyconnector.v1_12_2.net.minecraft.util;

import java.util.Locale;

/** 1.12.2 resource location: a lower-cased namespace and path (legacy code passes anything; the modern id is normalized). */
public class ResourceLocation implements Comparable<ResourceLocation> {
    protected final String namespace;
    protected final String path;

    public ResourceLocation(String namespace, String path) {
        this.namespace = namespace == null || namespace.isEmpty() ? "minecraft" : org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.legacy(namespace.toLowerCase(Locale.ROOT));
        this.path = path == null ? "" : path.toLowerCase(Locale.ROOT);
    }

    /** The constructor mods subclass through: the parts are namespace and path. */
    protected ResourceLocation(int unused, String... parts) {
        this(parts[0], parts[1]);
    }

    public ResourceLocation(String location) {
        // a namespace of one letter counts as none, as in the old game
        this(0, splitObjectName(location));
    }

    /** "namespace:path" split into its two parts, the namespace "minecraft" when none is given. */
    protected static String[] splitObjectName(String toSplit) {
        String[] out = new String[] {"minecraft", toSplit};
        int i = toSplit.indexOf(':');
        if (i >= 0) {
            out[1] = toSplit.substring(i + 1);
            if (i > 1) out[0] = toSplit.substring(0, i);
        }
        return out;
    }

    public String getPath() {
        return path;
    }

    public String getNamespace() {
        return namespace;
    }

    /** {@link #getPath} under its older MCP name (mods built with earlier 1.12 mappings). */
    public String getResourcePath() {
        return path;
    }

    /** {@link #getNamespace} under its older MCP name. */
    public String getResourceDomain() {
        return namespace;
    }

    @Override
    public String toString() {
        // mods call it per lookup (registry keys, maps keyed by the string); the parts never change, so build it once
        String s = mcc$string;
        if (s == null) mcc$string = s = namespace + ":" + path;
        return s;
    }

    private String mcc$string;

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof ResourceLocation r && r.namespace.equals(namespace) && r.path.equals(path);
    }

    @Override
    public int hashCode() {
        return 31 * namespace.hashCode() + path.hashCode();
    }

    @Override
    public int compareTo(ResourceLocation other) {
        int c = namespace.compareTo(other.namespace);
        return c != 0 ? c : path.compareTo(other.path);
    }

    public net.minecraft.resources.Identifier mcc$modern() {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(org.kylebeep.legacyconnector.core.Ids.normalizePath(namespace)), org.kylebeep.legacyconnector.core.Ids.normalizePath(path));
    }

    /** Gson form: the location as plain text. */
    public static class Serializer implements com.google.gson.JsonDeserializer<ResourceLocation>, com.google.gson.JsonSerializer<ResourceLocation> {
        @Override
        public ResourceLocation deserialize(com.google.gson.JsonElement json, java.lang.reflect.Type type, com.google.gson.JsonDeserializationContext context)
                throws com.google.gson.JsonParseException {
            return new ResourceLocation(JsonUtils.getString(json, "location"));
        }

        @Override
        public com.google.gson.JsonElement serialize(ResourceLocation location, java.lang.reflect.Type type, com.google.gson.JsonSerializationContext context) {
            return new com.google.gson.JsonPrimitive(location.toString());
        }
    }
}
