package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.FlatGeneratorInfo;
import legacyconnector.v1_7_10.net.minecraft.world.gen.FlatLayerInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;
import org.kylebeep.legacyconnector.core.worldgen.FlatSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Superflat presets of legacy mods ({@code GuiFlatPresets.addPreset}) as modern ones: a {@code worldgen/flat_level_generator_preset} each, listed on the preset
 * screen through the {@code minecraft:visible} tag. A modern layer is a block without a state, so a layer's metadata counts only where it makes another block (granite,
 * red wool), not where it is a state (the direction of a log).
 */
public final class FlatPresets1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldTypes");
    private static final Map<String, Preset> PRESETS = new LinkedHashMap<>();

    private record Preset(String name, Item icon, BiomeGenBase biome, List<String> features, List<FlatLayerInfo> layers) {}

    private FlatPresets1710() {}

    /** Layers from the top down, as mods give them; features null for none. */
    public static synchronized void add(String name, Item icon, BiomeGenBase biome, List<?> features, List<FlatLayerInfo> layers) {
        if (name == null || biome == null) return;
        String base = Ids.normalizePath(name).replace('/', '_');
        String path = base;
        for (int i = 2; PRESETS.containsKey(path); i++) path = base + "_" + i;
        List<String> names = new ArrayList<>();
        if (features != null) for (Object f : features) if (f != null) names.add(f.toString().toLowerCase(Locale.ROOT));
        List<FlatLayerInfo> given = new ArrayList<>();
        for (FlatLayerInfo l : layers) if (l != null) given.add(l);
        if (PRESETS.isEmpty()) GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) contribute(out);
        });
        PRESETS.put(path, new Preset(name, icon, biome, names, given));
        GeneratedTranslations.put("en_us", "flat_world_preset.legacyconnector." + path, name);
    }

    static synchronized void contribute(Map<String, Supplier<byte[]>> out) {
        JsonArray listed = new JsonArray();
        for (var e : PRESETS.entrySet()) {
            try {
                byte[] bytes = json(e.getValue()).toString().getBytes(StandardCharsets.UTF_8);
                out.put("data/legacyconnector/worldgen/flat_level_generator_preset/" + e.getKey() + ".json", () -> bytes);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("Superflat preset {} is not offered", e.getValue().name, ex);
                continue;
            }
            JsonObject entry = new JsonObject();
            entry.addProperty("id", "legacyconnector:" + e.getKey());
            entry.addProperty("required", false); // one added while a world runs is in no registry before the next
            listed.add(entry);
        }
        if (listed.isEmpty()) return;
        JsonObject tag = new JsonObject();
        tag.addProperty("replace", false);
        tag.add("values", listed);
        byte[] bytes = tag.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/minecraft/tags/worldgen/flat_level_generator_preset/visible.json", () -> bytes);
    }

    private static JsonObject json(Preset preset) {
        List<FlatLayerInfo> up = new ArrayList<>(preset.layers);
        java.util.Collections.reverse(up); // the modern list starts at the bottom
        JsonObject out = new JsonObject();
        var shown = preset.icon == null ? net.minecraft.world.item.Items.AIR : ItemBridge.toModern(preset.icon, 1, 0).getItem();
        if (shown == net.minecraft.world.item.Items.AIR) shown = net.minecraft.world.item.Items.GRASS_BLOCK; // the game refuses an empty stack here
        out.addProperty("display", BuiltInRegistries.ITEM.getKey(shown).toString());
        out.add("settings", settings(biome(preset.biome).toString(), layers(up), preset.features));
        return out;
    }

    /** The biome, plains for one of a mod that has no modern biome (an unknown name would stop the world from loading). */
    private static Identifier biome(BiomeGenBase biome) {
        Identifier id = LegacyEntitySpawns.modernBiome(biome);
        boolean made = id != null && (!biome.mcc$isModBiome() || LegacyBiomes.allModBiomes().stream().anyMatch(b -> id.equals(b.mcc$modernId())));
        return made ? id : Identifier.withDefaultNamespace("plains");
    }

    private static JsonArray layers(List<FlatLayerInfo> up) {
        List<FlatSettings.Layer> out = new ArrayList<>();
        for (FlatLayerInfo l : up) out.add(new FlatSettings.Layer(BlockBridge.toModern(l.func_151536_b(), l.getFillBlockMeta()), l.getLayerCount()));
        return FlatSettings.layers(out);
    }

    static JsonObject settings(String biome, JsonArray layers, List<String> features) {
        return FlatSettings.json(biome, layers, features);
    }

    /** The settings of a new superflat world with these generator options; the default preset for options that cannot be read. */
    @SuppressWarnings("unchecked")
    public static JsonObject world(String options) {
        FlatGeneratorInfo info = FlatGeneratorInfo.createFlatGeneratorFromString(options);
        List<String> features = new ArrayList<>((java.util.Collection<String>) info.getWorldFeatures().keySet());
        return settings(biome(BiomeGenBase.mcc$biomeOrOcean(info.getBiome())).toString(), layers((List<FlatLayerInfo>) info.getFlatLayers()), features);
    }
}
