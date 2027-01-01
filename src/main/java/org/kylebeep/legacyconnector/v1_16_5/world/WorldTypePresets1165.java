package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldPresetPack;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;

/**
 * Forge 36 world types ({@code ForgeWorldType}) as 1.21.1 world presets on the create-world screen ({@link LegacyWorldPresetPack}: a preset in
 * {@code #minecraft:normal}). The preset's id is the world type's registry name, so the button reads Forge 36's own key
 * ({@code generator.<namespace>.<path>}) from the mod's language file; its overworld generator is {@link WorldTypeGenerator1165}, which builds the
 * mod's generator with each world's seed.
 */
public final class WorldTypePresets1165 {
    private static boolean installed;

    private WorldTypePresets1165() {}

    /** Called for each world type a mod makes: the generated data pack writes the presets of every registered type. */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        GeneratedPack.addContributor((type, out) -> {
            // the button's name is the mod's own translation of Forge 36's key (generator.<namespace>.<path>), as in 1.16
            if (type == PackType.SERVER_DATA) LegacyWorldPresetPack.contribute(out, presets());
        });
    }

    static List<LegacyWorldPresetPack.Preset> presets() {
        List<LegacyWorldPresetPack.Preset> out = new ArrayList<>();
        for (ForgeWorldType1165 type : ForgeWorldType1165.all()) {
            ResourceLocation id = Registries1165.worldTypeId(type);
            if (id == null) continue;   // made but never registered: 1.16 did not offer it either
            out.add(new LegacyWorldPresetPack.Preset(id, id.getPath(), id.getNamespace(), "generator." + id.getNamespace() + "." + id.getPath(), generator(id),
                    WorldTypeDimensions1165.stems(id, type), WorldTypeDimensions1165.hidden(type)));
        }
        return out;
    }

    /** The overworld generator of the type's preset (merged over vanilla's; the vanilla biome source and settings it keeps are not read). */
    static JsonObject generator(ResourceLocation id) {
        JsonObject g = new JsonObject();
        g.addProperty("type", "legacyconnector:forge_world_type_1165");
        g.addProperty("world_type", id.toString());
        // a new world runs 1.16's terrain (WorldTypeGenerator1165); worlds saved without the marker keep theirs
        g.addProperty("terrain_1165", true);
        return g;
    }
}
