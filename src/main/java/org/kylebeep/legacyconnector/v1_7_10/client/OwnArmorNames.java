package org.kylebeep.legacyconnector.v1_7_10.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * The texture name of worn armor by its render index. A mod of Minecraft 1.0 to 1.5.2 with its own copy of the game's player renderer counted in that
 * class's list (the loader keeps it as a file of the jar), so its items are looked up there: two such mods both use 5 for their first set (#786).
 */
public final class OwnArmorNames {
    private static final Map<LegacyModRecord, List<String>> LISTS = new ConcurrentHashMap<>();

    private OwnArmorNames() {}

    /** The name of the mod's own list, or null: the game's sets, and those registered with the loader. */
    public static String own(ItemArmor armor) {
        return armor == null || armor.renderIndex < 5 ? null : own(list(owner(armor)), armor.renderIndex);
    }

    /** The mod of an armor item. Mods without an item class of their own make the game's: then it is the mod that ran when the item was made. */
    static LegacyModRecord owner(ItemArmor armor) {
        LegacyModRecord mod = LegacyHosts.ownerOf(armor.getClass());
        if (mod == null) mod = Ids.constructedBy(armor);
        return mod != null ? mod : Ids.constructedIn(armor);
    }

    static String own(List<String> list, int index) {
        return index >= 5 && index < list.size() ? list.get(index) : null;
    }

    public static String prefix(ItemArmor armor) {
        String own = own(armor);
        return own != null ? own : RenderingRegistry.mcc$armourPrefix(armor.renderIndex);
    }

    private static List<String> list(LegacyModRecord mod) {
        return mod == null || mod.container == null ? List.of() : LISTS.computeIfAbsent(mod, m -> {
            var file = m.container.getModInfo().getOwningFile().getFile().findResource("META-INF", "legacyconnector-armor-names.txt");
            try {
                return Files.isRegularFile(file) ? List.copyOf(Files.readAllLines(file, StandardCharsets.UTF_8)) : List.of();
            } catch (IOException e) {
                return List.of();
            }
        });
    }
}
