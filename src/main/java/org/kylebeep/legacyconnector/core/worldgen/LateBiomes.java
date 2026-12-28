package org.kylebeep.legacyconnector.core.worldgen;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Biomes a legacy mod makes while its world loads. Up to 1.12.2 a biome could be registered at any time, and mods that read their biomes from the world's own
 * settings did it when the dimension's biome provider was created. The modern registry comes from data packs and is complete before the first level exists,
 * so such a world had plains everywhere. The provider is asked when the level loads, on the server thread and before any of its chunks is made (as 1.7.10
 * and 1.12.2 created it in {@code WorldServer}'s constructor), and what it registered joins the running server's biome registry; clients get that registry
 * when they connect. These biomes are not written to data packs: the next start makes them again the same way.
 */
public final class LateBiomes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");
    /** Every id registered this way in this session. */
    private static final Set<Identifier> LATE = ConcurrentHashMap.newKeySet();

    private LateBiomes() {}

    /** A biome source whose biomes a legacy mod's provider answers. */
    public interface Source {
        /** Creates the provider, if there is one, and lists the biomes mods have registered by now: their modern id and data pack form. */
        Map<Identifier, Supplier<JsonObject>> askProvider(ServerLevel level);

        /** These biomes are in the registry now. */
        void joined(Map<Identifier, Holder<Biome>> biomes);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) onLoad(level);
        });
    }

    /** Whether the biome was registered while a world loaded: no data pack of ours has it. */
    public static boolean isLate(Identifier id) {
        return LATE.contains(id);
    }

    private static void onLoad(ServerLevel level) {
        var generator = level.getChunkSource().getGenerator();
        if (!(generator.getBiomeSource() instanceof Source source)) return;
        try {
            Map<Identifier, Holder<Biome>> all = add(level.registryAccess(), source.askProvider(level));
            if (all.isEmpty()) return;
            source.joined(all);
            generator.refreshFeaturesPerStep(); // the list of features was made of the biomes known before
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The biomes of {} could not be read from its mod while it loads", level.dimension().location(), e);
        }
    }

    /** Registers what the registry lacks. Returns the late biomes among {@code biomes}, those of an earlier level of this server included. */
    static Map<Identifier, Holder<Biome>> add(RegistryAccess access, Map<Identifier, Supplier<JsonObject>> biomes) {
        Map<Identifier, Holder<Biome>> all = new LinkedHashMap<>();
        if (!(access.registryOrThrow(Registries.BIOME) instanceof MappedRegistry<Biome> registry)) return all;
        Map<ResourceKey<Biome>, Biome> made = new LinkedHashMap<>();
        biomes.forEach((id, json) -> {
            var key = ResourceKey.create(Registries.BIOME, id);
            var known = registry.getHolder(key);
            if (known.isPresent()) {
                if (LATE.contains(id)) all.put(id, known.get());
                return;
            }
            try {
                made.put(key, Biome.DIRECT_CODEC.parse(access.createSerializationContext(JsonOps.INSTANCE), json.get()).getOrThrow());
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("The biome {} could not be made", id, e);
            }
        });
        if (made.isEmpty()) return all;
        List<Holder.Reference<Biome>> added = new ArrayList<>();
        registry.unfreeze();
        try {
            made.forEach((key, biome) -> added.add(registry.register(key, biome, RegistrationInfo.BUILT_IN)));
        } finally {
            registry.freeze();
        }
        List<BiomeModifier> modifiers = access.registry(NeoForgeRegistries.Keys.BIOME_MODIFIERS).map(r -> r.stream().toList()).orElse(List.of());
        for (var holder : added) {
            LATE.add(holder.key().location());
            all.put(holder.key().location(), holder);
            holder.value().modifiableBiomeInfo().applyBiomeModifiers(holder, modifiers, access);
        }
        LOG.info("{} biome(s) that mods registered while the world loads: {}", added.size(), added.stream().map(h -> h.key().location().toString()).toList());
        return all;
    }
}
