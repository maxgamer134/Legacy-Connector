package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entries a translated 1.20.1 mod registers through a deferred register into a registry that was static in 1.20.1 and is data-driven in 1.21.1
 * (painting variants, banner patterns...). On 1.20.1 the deferred register put them into the game; in 1.21.1 such a registry is filled from data packs
 * only, so the entries never existed in a world (a mod's own tags naming them were "missing references", its paintings could never be placed). Each
 * entry is written the way a native mod ships it: a generated data pack file {@code data/<ns>/<registry dir>/<path>.json}, encoded with the registry's
 * own element codec from the value the mod's supplier makes. Entries registered through Forge's {@code RegisterEvent} take the same way: NeoForge posts no
 * such event for these registries, so {@code RegisterOrder1201} hands translated handlers one ({@link #EVENT_KEYS}).
 */
public final class DataDrivenEntries1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DataEntries1201");

    private record Recorded(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Supplier<?> value) {}

    private static final Map<String, Recorded> RECORDED = new java.util.concurrent.ConcurrentHashMap<>();

    /** The registries Forge 1.19.2/1.20.1 posted a {@code RegisterEvent} for that are data in 1.21.1 (enchantments have their own way, LegacyEnchantments). */
    public static final java.util.List<ResourceKey<? extends Registry<?>>> EVENT_KEYS = java.util.List.of(Registries.PAINTING_VARIANT, Registries.BANNER_PATTERN);

    private DataDrivenEntries1201() {}

    /** A deferred registration into {@code registry}: kept when that registry is data-driven in 1.21.1 (no built-in registry of that key). */
    public static void record(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Supplier<?> value) {
        if (net.minecraft.core.registries.BuiltInRegistries.REGISTRY.containsKey(registry.location())) return;
        RECORDED.putIfAbsent(registry.location() + "|" + id, new Recorded(registry, id, value));
    }

    /** The value a mod registered under {@code id} into the view of a registry that is data now, or null. */
    static Object recorded(Registry<?> view, ResourceLocation id) {
        Recorded recorded = view == null || id == null || RECORDED.isEmpty() ? null : RECORDED.get(view.key().location() + "|" + id);
        return recorded == null || view.containsKey(id) ? null : recorded.value().get();
    }

    /** The names recorded for {@code registry}. */
    static java.util.Set<ResourceLocation> names(ResourceKey<?> registry) {
        java.util.Set<ResourceLocation> out = new java.util.TreeSet<>();
        for (Recorded r : RECORDED.values()) if (r.registry().equals(registry)) out.add(r.id());
        return out;
    }

    static boolean has(ResourceKey<?> registry, ResourceLocation id) {
        return RECORDED.containsKey(registry.location() + "|" + id);
    }

    /** The name {@code value} was recorded under (by identity), or null. */
    static ResourceLocation nameOf(ResourceKey<?> registry, Object value) {
        for (Recorded r : RECORDED.values()) {
            if (!r.registry().equals(registry)) continue;
            try {
                if (r.value().get() == value) return r.id();
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("{} entry {} cannot be made", registry.location(), r.id(), e);
            }
        }
        return null;
    }

    /**
     * The name a mod registered {@code value} under in code, whichever way (deferred register, registry event, the registry itself), or null; null for a
     * registry not of {@link #EVENT_KEYS}. Asked before the world's registry: that one holds its own object, read from the written file, and does not know the mod's.
     */
    public static ResourceLocation registeredName(ResourceKey<?> registry, Object value) {
        if (value == null || !EVENT_KEYS.contains(registry)) return null;
        @SuppressWarnings({"unchecked", "rawtypes"})
        ResourceLocation name = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf((ResourceKey) registry, value);
        return name != null ? name : nameOf(registry, value);
    }

    /** What a registry of {@link #EVENT_KEYS} has under {@code id} while no world is loaded: a mod's entry registered in code so far, else the game's own; or null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object beforeWorld(ResourceKey<?> registry, ResourceLocation id) {
        if (id == null || !EVENT_KEYS.contains(registry)) return null;
        Object own = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recordedValue((ResourceKey) registry, id);
        if (own != null) return own;
        Recorded recorded = RECORDED.get(registry.location() + "|" + id);
        return recorded != null ? recorded.value().get() : MigrateContext.registryOrVanilla((ResourceKey) registry).get(id);
    }

    /** The game's own name of {@code value} in a registry of {@link #EVENT_KEYS} while no world is loaded, or null. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ResourceLocation gameNameBeforeWorld(ResourceKey<?> registry, Object value) {
        return value == null || !EVENT_KEYS.contains(registry) ? null : MigrateContext.registryOrVanilla((ResourceKey) registry).getKey(value);
    }

    /** {@code GeneratedPack.Contributor}: one data file per recorded entry whose registry has an element codec. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA || RECORDED.isEmpty()) return;
        Map<ResourceLocation, Codec<?>> codecs = new java.util.HashMap<>();
        net.neoforged.neoforge.registries.DataPackRegistriesHooks.getDataPackRegistriesWithDimensions()
                .forEach(data -> codecs.putIfAbsent(data.key().location(), data.elementCodec()));
        DynamicOps<JsonElement> ops;
        try {
            ops = MigrateContext.provider().createSerializationContext(JsonOps.INSTANCE);
        } catch (RuntimeException e) {
            ops = JsonOps.INSTANCE;
        }
        for (Recorded r : RECORDED.values()) {
            Codec<?> codec = codecs.get(r.registry().location());
            if (codec == null) continue;
            String path = "data/" + r.id().getNamespace() + "/" + Registries.elementsDirPath(r.registry()) + "/" + r.id().getPath() + ".json";
            try {
                byte[] json = encode(codec, adapt(r.registry(), r.id(), r.value().get()), ops).toString().getBytes(StandardCharsets.UTF_8);
                out.putIfAbsent(path, () -> json);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("{} entry {} of a translated mod could not be written as data: {}", r.registry().location(), r.id(), e.toString());
            }
        }
    }

    /**
     * The value as 1.20.1 used it under its registry id. A banner pattern made by the legacy constructor ({@code new BannerPattern(hashname)}) only
     * knew its hash name; 1.20.1 drew {@code <ns>:textures/entity/banner/<path>.png} and named it {@code block.minecraft.banner.<ns>.<path>.<color>}
     * from the registry id, which 1.21.1 keeps in the pattern as its asset id and translation key. A painting variant made outside a deferred register's
     * supplier has the placeholder asset id of {@code RoundCompat.newPaintingVariant}: its picture is the registry id's too.
     */
    public static Object adapt(ResourceKey<? extends Registry<?>> registry, ResourceLocation id, Object value) {
        if (value instanceof net.minecraft.world.level.block.entity.BannerPattern pattern && Registries.BANNER_PATTERN.equals(registry)
                && "legacyconnector".equals(pattern.assetId().getNamespace())) {
            return new net.minecraft.world.level.block.entity.BannerPattern(id, "block.minecraft.banner." + id.toShortLanguageKey());
        }
        if (value instanceof net.minecraft.world.entity.decoration.PaintingVariant painting && Registries.PAINTING_VARIANT.equals(registry)
                && painting.assetId().equals(ResourceLocation.withDefaultNamespace("kebab"))) {
            return new net.minecraft.world.entity.decoration.PaintingVariant(painting.width(), painting.height(), id);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    static <T> JsonElement encode(Codec<T> codec, Object value, DynamicOps<JsonElement> ops) {
        return codec.encodeStart(ops, (T) value).getOrThrow(message -> new IllegalStateException(message));
    }

    /** The ids recorded for a registry. */
    public static java.util.List<ResourceLocation> ids(ResourceKey<? extends Registry<?>> registry) {
        return RECORDED.values().stream().filter(r -> r.registry().equals(registry)).map(Recorded::id).toList();
    }

    /** Each entry recorded for a registry, with its value; one that cannot be made is passed over ({@link #data} reports it). */
    static void each(ResourceKey<? extends Registry<?>> registry, java.util.function.BiConsumer<ResourceLocation, Object> entry) {
        for (Recorded r : RECORDED.values()) {
            if (!r.registry().equals(registry)) continue;
            try {
                entry.accept(r.id(), r.value().get());
            } catch (RuntimeException | LinkageError notMade) {
                // reported when it is written as data
            }
        }
    }

    /** The entries recorded so far. */
    static int count() {
        return RECORDED.size();
    }
}
