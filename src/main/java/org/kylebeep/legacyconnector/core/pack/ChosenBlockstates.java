package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceFilterSection;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * Blockstate files of 1.12.2's form in the packs the player chose ({@link ChosenPacks}). Such a file names variants the hosted block does not have
 * ({@code normal}, {@code facing=north}: its one property is {@code meta}), so the game drops it. The translation of a 1.12.2 mod's blockstates reads
 * it over the mod's own, and what comes out is served right above the player's packs, where it also hides the file it was made from. A file written
 * for the hosted block ({@code meta=3}) is today's form and stays the game's.
 */
public final class ChosenBlockstates extends AbstractPackResources {
    /** The translated files of the generated pack built last: {@code namespace:blockstates/name.json}. */
    private static volatile Map<ResourceLocation, Supplier<byte[]>> translated = Map.of();

    /** One set per reload: the generated pack is built while the packs are opened, this pack is asked afterwards. */
    private volatile Map<ResourceLocation, Supplier<byte[]>> files;

    ChosenBlockstates(PackLocationInfo location) {
        super(location);
    }

    public static void publish(Map<ResourceLocation, Supplier<byte[]>> files) {
        translated = Map.copyOf(files);
        if (!files.isEmpty()) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Pack").info("{} blockstate file(s) of 1.12.2 resource packs translated", files.size());
    }

    /**
     * The mod's blockstate with those of the chosen packs over it, or {@code own} itself when no pack has one of the old form. 1.12.2 read the file of
     * every pack, lowest first: a later variant replaces the earlier one of its name, and a file with {@code multipart} first drops all variants so far
     * ({@code ModelBlockDefinition(List)}). Forge's own form ({@code forge_marker}) names its variants by property, so there the topmost file stands alone.
     */
    public static JsonObject over(ResourceLocation file, JsonObject own) {
        JsonObject out = own;
        for (ChosenPacks.Found found : ChosenPacks.all(file)) {
            JsonObject state = parse(found.bytes());
            if (state == null || !old(file, state)) continue;
            out = out == null || out.has("forge_marker") || state.has("forge_marker") ? state : merged(out, state);
        }
        return out;
    }

    /** Whether the topmost chosen pack that has the file has it in the old form: then the translation speaks for the block. */
    public static boolean decides(ResourceLocation file) {
        ChosenPacks.Found found = ChosenPacks.find(file);
        JsonObject state = found == null ? null : parse(found.bytes());
        return state != null && old(file, state);
    }

    /** Two files of one block as 1.12.2 read them, the upper pack's over the lower one's. */
    public static JsonObject merged(JsonObject lower, JsonObject upper) {
        JsonObject out = lower.deepCopy();
        if (upper.has("multipart")) {
            out.remove("variants");
            out.add("multipart", upper.get("multipart"));
        }
        if (upper.get("variants") instanceof JsonObject variants) {
            JsonObject all = out.get("variants") instanceof JsonObject before ? before : new JsonObject();
            for (var variant : variants.entrySet()) all.add(variant.getKey(), variant.getValue());
            out.add("variants", all);
        }
        return out;
    }

    private static JsonObject parse(byte[] bytes) {
        try {
            JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            return root.isJsonObject() ? root.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null; // the game reports a damaged file itself
        }
    }

    /** Whether a file asks for something the block of its name does not have today. */
    private static boolean old(ResourceLocation file, JsonObject state) {
        if (state.has("forge_marker")) return true;
        ResourceLocation id = file.withPath(p -> p.substring("blockstates/".length(), p.length() - ".json".length()));
        Optional<net.minecraft.world.level.block.Block> block = BuiltInRegistries.BLOCK.getOptional(id);
        if (block.isEmpty()) return false;
        var definition = block.get().getStateDefinition();
        if (state.get("variants") instanceof JsonObject variants) {
            for (String variant : variants.keySet()) {
                if (variant.isEmpty()) continue;
                for (String part : variant.split(",")) {
                    int equals = part.indexOf('=');
                    var property = equals < 0 ? null : definition.getProperty(part.substring(0, equals));
                    if (property == null || property.getValue(part.substring(equals + 1)).isEmpty()) return true;
                }
            }
        }
        return state.get("multipart") instanceof com.google.gson.JsonArray parts && asksUnknown(parts, definition);
    }

    private static boolean asksUnknown(com.google.gson.JsonArray parts, net.minecraft.world.level.block.state.StateDefinition<?, ?> definition) {
        for (JsonElement part : parts) {
            if (part instanceof JsonObject o && o.get("when") instanceof JsonObject when && conditionUnknown(when, definition)) return true;
        }
        return false;
    }

    private static boolean conditionUnknown(JsonObject when, net.minecraft.world.level.block.state.StateDefinition<?, ?> definition) {
        for (var condition : when.entrySet()) {
            if (condition.getValue() instanceof com.google.gson.JsonArray any) {
                for (JsonElement one : any) if (one instanceof JsonObject o && conditionUnknown(o, definition)) return true;
            } else if (definition.getProperty(condition.getKey()) == null) return true;
        }
        return false;
    }

    static void onAddPackFinders(AddPackFindersEvent event) {
        PackLocationInfo info = new PackLocationInfo(GeneratedPackOrder.CHOSEN_STATES, Component.literal("Legacy Connector: block states of old resource packs"),
                PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override public PackResources openPrimary(PackLocationInfo location) { return new ChosenBlockstates(location); }
            @Override public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) { return new ChosenBlockstates(location); }
        };
        Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack != null) event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    private Map<ResourceLocation, Supplier<byte[]>> files() {
        Map<ResourceLocation, Supplier<byte[]>> all = files;
        if (all == null) files = all = translated;
        return all;
    }

    @Override public IoSupplier<InputStream> getRootResource(String... elements) { return null; }

    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        Supplier<byte[]> file = type == PackType.CLIENT_RESOURCES ? files().get(location) : null;
        return file == null ? null : () -> new ByteArrayInputStream(file.get());
    }

    @Override public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES) return;
        files().forEach((id, file) -> {
            if (id.getNamespace().equals(namespace) && id.getPath().startsWith(path + "/")) output.accept(id, () -> new ByteArrayInputStream(file.get()));
        });
    }

    @Override public Set<String> getNamespaces(PackType type) {
        Set<String> out = new java.util.HashSet<>();
        if (type == PackType.CLIENT_RESOURCES) for (ResourceLocation id : files().keySet()) out.add(id.getNamespace());
        return out;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
        if (serializer.getMetadataSectionName().equals("pack"))
            return (T) new PackMetadataSection(Component.literal("Block states of old resource packs"), SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES));
        // read once, when the resource manager is made: after every pack of the reload was opened
        return serializer.getMetadataSectionName().equals(ResourceFilterSection.TYPE.getMetadataSectionName()) ? (T) filter(files().keySet()) : null;
    }

    static ResourceFilterSection filter(Set<ResourceLocation> files) {
        if (files.isEmpty()) return null;
        com.google.gson.JsonArray block = new com.google.gson.JsonArray();
        for (ResourceLocation id : files) {
            JsonObject pattern = new JsonObject();
            pattern.addProperty("namespace", "^" + java.util.regex.Pattern.quote(id.getNamespace()) + "$");
            pattern.addProperty("path", "^" + java.util.regex.Pattern.quote(id.getPath()) + "$");
            block.add(pattern);
        }
        JsonObject section = new JsonObject();
        section.add("block", block);
        return ResourceFilterSection.TYPE.fromJson(section);
    }

    /**
     * What to serve for the translated files {@code decided}, out of all translated ones: the game asks a filter's namespaces and paths each on its own, so
     * a file of the same name in another of these namespaces is hidden too and has to be served from here as well.
     */
    public static Map<ResourceLocation, Supplier<byte[]>> withHidden(Set<ResourceLocation> decided, Map<String, Supplier<byte[]>> generated) {
        Map<ResourceLocation, Supplier<byte[]>> out = new HashMap<>();
        Set<String> namespaces = new java.util.HashSet<>(), paths = new java.util.HashSet<>();
        for (ResourceLocation id : decided) {
            namespaces.add(id.getNamespace());
            paths.add(id.getPath());
        }
        for (String namespace : namespaces) for (String path : paths) {
            Supplier<byte[]> file = generated.get("assets/" + namespace + "/" + path);
            if (file != null) out.put(ResourceLocation.fromNamespaceAndPath(namespace, path), file);
        }
        return out;
    }

    @Override public void close() {}
}
