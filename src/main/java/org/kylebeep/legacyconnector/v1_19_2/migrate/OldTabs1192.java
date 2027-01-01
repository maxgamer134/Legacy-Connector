package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

/**
 * The creative tab of the game's own items up to 1.19.2, when an item named it in its properties; 1.21.1's tabs list their items and no item knows one. Mods
 * sort and filter stacks by it. The table is made from the old versions' own code ({@code tools/gen_vanilla_tabs_1192.py}).
 */
final class OldTabs1192 {
    private OldTabs1192() {}

    /** The columns of the table. */
    static final int V1_19_2 = 0, V1_16_5 = 1, V1_15_2 = 2;

    private static final class Table {
        static final Map<String, LegacyCreativeModeTab1192[]> TABS = read();
    }

    /** Null for an item that had none (a dragon egg, a spawner) or that the version did not have. */
    @Nullable
    static LegacyCreativeModeTab1192 of(Item item, int version) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        if (!id.getNamespace().equals("minecraft")) return null;
        LegacyCreativeModeTab1192[] tabs = Table.TABS.get(id.getPath());
        return tabs == null ? null : tabs[version];
    }

    static java.util.Set<String> items() {
        return Table.TABS.keySet();
    }

    private static Map<String, LegacyCreativeModeTab1192[]> read() {
        Map<String, LegacyCreativeModeTab1192[]> out = new HashMap<>();
        try (var in = new BufferedReader(new InputStreamReader(OldTabs1192.class.getResourceAsStream("/legacyconnector/registry/old-tabs.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                if (line.startsWith("#") || line.isBlank()) continue;
                String[] cells = line.split("\t", -1);
                out.put(cells[0], new LegacyCreativeModeTab1192[] {tab(cells[1]), tab(cells[2]), tab(cells[3])});
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    @Nullable
    private static LegacyCreativeModeTab1192 tab(String name) {
        return switch (name) {
            case "", "-" -> null;
            case "building_blocks" -> LegacyCreativeModeTab1192.TAB_BUILDING_BLOCKS;
            case "decorations" -> LegacyCreativeModeTab1192.TAB_DECORATIONS;
            case "redstone" -> LegacyCreativeModeTab1192.TAB_REDSTONE;
            case "transportation" -> LegacyCreativeModeTab1192.TAB_TRANSPORTATION;
            case "misc" -> LegacyCreativeModeTab1192.TAB_MISC;
            case "food" -> LegacyCreativeModeTab1192.TAB_FOOD;
            case "tools" -> LegacyCreativeModeTab1192.TAB_TOOLS;
            case "combat" -> LegacyCreativeModeTab1192.TAB_COMBAT;
            case "brewing" -> LegacyCreativeModeTab1192.TAB_BREWING;
            case "materials" -> LegacyCreativeModeTab1192.TAB_MATERIALS;
            default -> throw new IllegalStateException("old-tabs.tsv: " + name);
        };
    }
}
