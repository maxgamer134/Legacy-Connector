package org.kylebeep.legacyconnector.v1_18_2.world;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldPresetPack;

/**
 * Forge 40 world types ({@code ForgeWorldPreset}, registered in its {@code RegistryEvent.Register<ForgeWorldPreset>}) as 1.21.1 world presets on the
 * create-world screen ({@link LegacyWorldPresetPack}: a preset in {@code #minecraft:normal}). The preset's id is the type's registry name; its
 * button reads the type's {@code getTranslationKey()} from the mod's language file; its overworld generator is {@link WorldPresetGenerator1182},
 * which builds the mod's generator with each world's seed.
 */
public final class WorldPresets1182 {
    private static final Map<Identifier, ForgeWorldPreset1182> TYPES = new LinkedHashMap<>();
    private static boolean installed;

    private WorldPresets1182() {}

    /** The world types the register event left in its registry: offered from the next data pack build on. */
    public static synchronized void offer(Map<Identifier, ForgeWorldPreset1182> types) {
        TYPES.putAll(types);
        LegacyWorldPresetPack.registerNames(presets());
        if (installed) return;
        installed = true;
        GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) LegacyWorldPresetPack.contribute(out, presets());
        });
    }

    /** The world type a mod registered under {@code id}, or null. */
    public static synchronized ForgeWorldPreset1182 get(Identifier id) {
        return id == null ? null : TYPES.get(id);
    }

    static synchronized List<LegacyWorldPresetPack.Preset> presets() {
        List<LegacyWorldPresetPack.Preset> out = new ArrayList<>();
        for (var e : TYPES.entrySet()) {
            Identifier id = e.getKey();
            String key;
            try {
                key = e.getValue().getTranslationKey();
            } catch (RuntimeException | LinkageError ex) {
                key = null;
            }
            // a type registered without its registry name set answers Forge 40's fallback key: name it by the id it was registered under
            if (key == null || key.equals("generator.unnamed")) key = "generator." + id.getNamespace() + "." + id.getPath();
            out.add(new LegacyWorldPresetPack.Preset(id, id.getPath(), id.getNamespace(), key, generator(id)));
        }
        return out;
    }

    /** The overworld generator of the type's preset (merged over vanilla's; the vanilla biome source and settings it keeps are not read). */
    static JsonObject generator(Identifier id) {
        JsonObject g = new JsonObject();
        g.addProperty("type", "legacyconnector:forge_world_preset_1182");
        g.addProperty("world_preset", id.toString());
        return g;
    }
}
