package org.kylepitcock.legacyconnector.v1_16_5.world;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_20_1.net.minecraftforge.event.RegistryEvent;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylepitcock.legacyconnector.v1_18_2.Buses1182;

/**
 * Forge 36's surface builder registry ({@code RegistryEvent.Register<SurfaceBuilder>}): 1.21.1 has none, so the event goes out on the layer's own
 * registry after NeoForge's registry events, and the builders registered there are looked up by id when a 1.16 dimension's surface rule names them
 * ({@link LegacySurfaceRule1165}). The vanilla builders answer their 1.16 ids.
 */
public final class SurfaceBuilders1165 {
    public static final ResourceKey<net.minecraft.core.Registry<Object>> KEY =
            ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("legacyconnector", "surface_builder_1165"));
    private static final Map<String, SurfaceBuilder1165> BY_ID = new ConcurrentHashMap<>();
    private static volatile boolean posted;
    /** The layer's registry of 1.16 surface builders: the event's, and {@code ForgeRegistries.SURFACE_BUILDERS} / {@code Registry.SURFACE_BUILDER}. */
    private static final MappedRegistry<Object> OWN = new MappedRegistry<>(KEY, com.mojang.serialization.Lifecycle.stable());

    /** The layer's surface builder registry (mods that register into it directly, outside the event, land here too). */
    public static MappedRegistry<Object> own() {
        return OWN;
    }

    private SurfaceBuilders1165() {}

    /** Posts the event to every hosted mod once; called with the last legacy registry events. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void post(Collection<String> modIds) {
        if (posted) return;
        posted = true;
        MappedRegistry<Object> own = OWN;
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(own);
        Buses1182.postEach(modIds, () -> new RegistryEvent.Register(KEY.location(), SurfaceBuilder1165.class, registry),
                "RegistryEvent.Register<SurfaceBuilder>");
        for (var e : own.entrySet()) {
            if (e.getValue() instanceof SurfaceBuilder1165 b) BY_ID.put(e.getKey().location().toString(), b);
        }
        if (!BY_ID.isEmpty()) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").info("1.16 surface builders registered: {}", BY_ID.keySet());
        }
    }

    /** The builder registered as {@code id} ({@code minecraft:<name>}: the vanilla one), or null. */
    public static SurfaceBuilder1165 get(String id) {
        SurfaceBuilder1165 b = BY_ID.get(id);
        if (b == null && OWN.get(ResourceLocation.tryParse(id)) instanceof SurfaceBuilder1165 registered) b = registered;
        if (b == null && id.startsWith("minecraft:")) b = SurfaceBuilder1165.vanilla(id.substring(10));
        return b;
    }
}
