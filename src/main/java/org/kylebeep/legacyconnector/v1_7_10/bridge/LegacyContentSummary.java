package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;
import org.slf4j.LoggerFactory;

/** Logs, once the server has started, how many items, blocks and entity types each legacy mod (1.7.10 and 1.12.2) registered. */
public final class LegacyContentSummary {
    private LegacyContentSummary() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> log());
    }

    private static void log() {
        Map<String, int[]> byMod = new TreeMap<>();
        BuiltInRegistries.ITEM.entrySet().forEach(e -> {
            if (e.getValue() instanceof LegacyItemHolder || e.getValue() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item
                    || e.getValue() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem) byMod.computeIfAbsent(e.getKey().identifier().getNamespace(), k -> new int[4])[0]++;
        });
        BuiltInRegistries.BLOCK.entrySet().forEach(e -> {
            if (e.getValue() instanceof LegacyBlockAdapter a && !a.isFlattenedMember() || e.getValue() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) byMod.computeIfAbsent(e.getKey().identifier().getNamespace(), k -> new int[4])[1]++;
        });
        for (LegacyHosts.Info i : LegacyHosts.all()) byMod.computeIfAbsent(i.id().getNamespace(), k -> new int[4])[2]++;
        for (var i : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.all()) byMod.computeIfAbsent(i.id().getNamespace(), k -> new int[4])[2]++;
        for (var id : org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.ids()) byMod.computeIfAbsent(id.getNamespace(), k -> new int[4])[3]++;
        for (var id : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.spawnEggIds()) byMod.computeIfAbsent(id.getNamespace(), k -> new int[4])[3]++;
        StringBuilder sb = new StringBuilder();
        int items = 0, blocks = 0, entities = 0;
        for (var e : byMod.entrySet()) {
            int[] c = e.getValue();
            items += c[0];
            blocks += c[1];
            entities += c[2];
            sb.append(String.format("%n  %-28s %5d items %5d blocks %4d entities %4d eggs", e.getKey(), c[0], c[1], c[2], c[3]));
        }
        LoggerFactory.getLogger("LegacyConnector/Content").info("Legacy content: {} mods, {} items, {} blocks, {} entity types, {} spawn eggs{}", byMod.size(),
                items, blocks, entities, org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.ids().size(), sb);
        // the ids behind the counts, for comparing two builds by registry name (Flags.CONTENT_IDS, or LEGACYCONNECTOR_CONTENT_IDS=1 in the environment)
        if (org.kylebeep.legacyconnector.core.flags.Flags.CONTENT_IDS.on() || System.getenv("LEGACYCONNECTOR_CONTENT_IDS") != null) {
            Map<String, java.util.List<String>> ids = new TreeMap<>();
            BuiltInRegistries.ITEM.entrySet().forEach(e -> {
                if (e.getValue() instanceof LegacyItemHolder || e.getValue() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item
                        || e.getValue() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem) ids.computeIfAbsent("item", k -> new java.util.ArrayList<>()).add(e.getKey().identifier() + "=" + (e.getValue() instanceof LegacyItemHolder h && h.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.Item li ? "legacy:" + legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(li) + ":" + h.legacyMeta() : e.getValue().getClass().getName()));
            });
            BuiltInRegistries.BLOCK.entrySet().forEach(e -> {
                if (e.getValue() instanceof LegacyBlockAdapter a && !a.isFlattenedMember() || e.getValue() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) ids.computeIfAbsent("block", k -> new java.util.ArrayList<>()).add(e.getKey().identifier().toString());
            });
            org.slf4j.Logger out = LoggerFactory.getLogger("LegacyConnector/Content");
            ids.forEach((kind, list) -> list.stream().sorted().forEach(id -> out.info("Legacy content id {} {}", kind, id)));
        }
    }
}
