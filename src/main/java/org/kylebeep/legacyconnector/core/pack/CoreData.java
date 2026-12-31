package org.kylebeep.legacyconnector.core.pack;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.server.packs.PackType;

/** Version-independent generated data: the world generation hook that runs legacy chunk decorators, legacy fishing loot. */
public final class CoreData implements GeneratedPack.Contributor {
    @Override
    public void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        put(out, "data/legacyconnector/worldgen/configured_feature/legacy_worldgen.json", "{\"type\":\"legacyconnector:legacy_worldgen\",\"config\":{}}");
        put(out, "data/legacyconnector/worldgen/placed_feature/legacy_worldgen.json", "{\"feature\":\"legacyconnector:legacy_worldgen\",\"placement\":[]}");
        put(out, "data/legacyconnector/worldgen/configured_feature/legacy_biome.json", "{\"type\":\"legacyconnector:legacy_biome\",\"config\":{}}");
        put(out, "data/legacyconnector/worldgen/placed_feature/legacy_biome.json", "{\"feature\":\"legacyconnector:legacy_biome\",\"placement\":[]}");
        put(out, "data/legacyconnector/worldgen/configured_feature/legacy_vanilla_biome.json", "{\"type\":\"legacyconnector:legacy_vanilla_biome\",\"config\":{}}");
        put(out, "data/legacyconnector/worldgen/placed_feature/legacy_vanilla_biome.json", "{\"feature\":\"legacyconnector:legacy_vanilla_biome\",\"placement\":[]}");
        // a mod biome's flowers for bone meal; count 0: the land's flowers are its decorator's
        put(out, "data/legacyconnector/worldgen/configured_feature/legacy_flowers.json", "{\"type\":\"minecraft:flower\",\"config\":{\"tries\":1,\"xz_spread\":0,\"y_spread\":0,"
                + "\"feature\":{\"feature\":{\"type\":\"legacyconnector:legacy_flower\",\"config\":{}},\"placement\":[]}}}");
        put(out, "data/legacyconnector/worldgen/placed_feature/legacy_flowers.json",
                "{\"feature\":\"legacyconnector:legacy_flowers\",\"placement\":[{\"type\":\"minecraft:count\",\"count\":0}]}");
        // what 1.7.10 mods added to fishing (FishingHooks)
        put(out, "data/legacyconnector/loot_modifiers/legacy_fishing.json", org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyFishingLoot.MODIFIER_JSON);
        // legacy emulation mode (ores dropping themselves, no vanilla copper in loot); does nothing while the mode is off
        put(out, "data/legacyconnector/loot_modifiers/legacy_emulation.json", org.kylebeep.legacyconnector.core.emulation.LegacyEmulationLoot.MODIFIER_JSON);
        // what 1.7.10 coremods did to dungeon and structure chests after the game filled them; does nothing without such hooks
        put(out, "data/legacyconnector/loot_modifiers/coremod_chest_hooks.json", org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodChestLoot.MODIFIER_JSON);
        put(out, "data/neoforge/loot_modifiers/global_loot_modifiers.json",
                "{\"replace\":false,\"entries\":[\"legacyconnector:legacy_fishing\",\"legacyconnector:legacy_emulation\",\"legacyconnector:coremod_chest_hooks\"]}");
        // one placed feature per legacy world generator and the biome modifier that adds them (and legacy_worldgen) in legacy order
        org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.contribute(out);
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, String json) {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    @Override
    public String toString() {
        return "core";
    }
}
