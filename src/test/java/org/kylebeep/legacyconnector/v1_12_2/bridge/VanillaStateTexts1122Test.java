package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Mods write a state's text into worlds and configs, so it has to be the one the original game gives the same block and metadata ({@code vanilla-states-1122.tsv}). */
class VanillaStateTexts1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Map<String, String[]> original() throws Exception {
        var out = new TreeMap<String, String[]>();
        try (var in = new BufferedReader(new InputStreamReader(VanillaStateTexts1122Test.class.getResourceAsStream("/vanilla-states-1122.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                if (line.startsWith("#")) continue;
                String[] c = line.split("\t", -1), texts = new String[17];
                for (int i = 0; i < 17; i++) {
                    String t = i + 1 < c.length ? c[i + 1] : "";
                    texts[i] = t.isEmpty() ? texts[i - 1] : t.equals("!") ? null : t.equals("-") ? c[0] : c[0] + t;
                }
                out.put(c[0], texts);
            }
        }
        return out;
    }

    @Test
    void everyStateHasTheOriginalsText() throws Exception {
        var original = original();
        var wrong = new TreeMap<String, String>();
        // these two read more out of the metadata than the original's getStateFromMeta (the pulse of an observer, the old plant number of a pot): the original got it from
        // the chunk's own table of numbers, the layer asks the block
        var readsMore = java.util.Set.of("OBSERVER", "FLOWER_POT");
        for (var field : legacyconnector.v1_12_2.net.minecraft.init.Blocks.class.getFields()) {
            if (!(field.get(null) instanceof Block block)) continue;
            String[] texts = original.get(String.valueOf(block.getRegistryName()));
            if (texts == null) {
                wrong.put(field.getName(), "not in the original: " + block.getRegistryName());
                continue;
            }
            var other = new ArrayList<String>();
            for (int i = 0; i < 17; i++) {
                if (texts[i] == null) continue;
                String ours;
                try {
                    ours = String.valueOf(i == 0 ? block.getDefaultState() : block.getStateFromMeta(i - 1));
                } catch (RuntimeException e) {
                    ours = e.toString();
                }
                if (!ours.equals(texts[i]) && !(readsMore.contains(field.getName()) && ours.replace("powered=true", "powered=false").replaceAll("legacy_data=\\d+", "legacy_data=0").equals(texts[i]))) other.add((i == 0 ? "default" : i - 1) + " " + ours + " for " + texts[i]);
            }
            if (!other.isEmpty()) wrong.put(field.getName(), other.size() + ": " + other.get(0));
        }
        assertTrue(wrong.isEmpty(), () -> {
            var out = new StringBuilder(wrong.size() + " blocks");
            wrong.forEach((k, v) -> out.append("\n").append(k).append(' ').append(v));
            return out.toString();
        });
    }
}
