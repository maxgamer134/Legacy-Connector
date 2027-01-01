package legacyconnector.v1_7_10.baubles.common;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Baubles Expanded's settings that say which slots there are, what goes into them and what stays there on death ({@code config/Baubles.cfg}). The pack's file is only read, never
 * written or made; the settings of the original's own screen have nothing here they could change.
 */
public class BaublesConfig {
    private static final Logger LOG = LoggerFactory.getLogger("Baubles");
    public static int[] soulBoundEnchantments = {};
    public static boolean manualSlotSelection;
    public static String[] overrideSlotTypes = {};
    public static String[] slotStackLimitOverrides = {};
    public static String[] slotUniversalOverrides = {};
    private static final Map<String, Integer> stackLimitsByType = new HashMap<>();
    private static final ArrayList<String> universalOverrideTypes = new ArrayList<>();

    public BaublesConfig() {}

    /** What the original did in its own initialization, before that of the mods using it. */
    public static void mcc$read(File file) {
        if (!file.isFile()) return;
        try {
            loadConfig(new Configuration(file));
        } catch (RuntimeException e) {
            LOG.error("Cannot read {}; the slots stay as the mods asked for them", file, e);
        }
    }

    public static void loadConfig(Configuration config) {
        soulBoundEnchantments = config.get("general", "soulBoundEnchantments", soulBoundEnchantments, "").getIntList();
        manualSlotSelection = config.getBoolean("manualSlotSelection", "menu", manualSlotSelection, "");
        overrideSlotTypes = config.getStringList("slotTypeOverrides", "override", overrideSlotTypes, "");
        slotStackLimitOverrides = config.getStringList("slotStackLimitOverrides", "override", slotStackLimitOverrides, "");
        slotUniversalOverrides = config.getStringList("slotUniversalOverrides", "override", slotUniversalOverrides, "");
        stackLimitsByType.clear();
        universalOverrideTypes.clear();
        for (String entry : slotUniversalOverrides) {
            if (entry == null || entry.isBlank()) continue;
            String type = entry.trim();
            if (!BaubleExpandedSlots.isTypeRegistered(type)) LOG.warn("Ignoring slotUniversalOverrides entry '{}': unknown slot type '{}'", entry, type);
            else if (!type.equals(BaubleExpandedSlots.universalType) && !type.equals(BaubleExpandedSlots.unknownType) && !universalOverrideTypes.contains(type)) {
                universalOverrideTypes.add(type);
            }
        }
        for (String entry : slotStackLimitOverrides) {
            if (entry == null) continue;
            String[] parts = entry.split("=", 2);
            if (parts.length != 2) {
                LOG.warn("Ignoring malformed slotStackLimitOverrides entry '{}'. Expected format: type=limit", entry);
                continue;
            }
            String type = parts[0].trim(), limit = parts[1].trim();
            if (!BaubleExpandedSlots.isTypeRegistered(type)) {
                LOG.warn("Ignoring slotStackLimitOverrides entry '{}': unknown slot type '{}'", entry, type);
                continue;
            }
            try {
                int most = Integer.parseInt(limit);
                if (most > 0) stackLimitsByType.put(type, most);
            } catch (NumberFormatException e) {
                LOG.warn("Ignoring slotStackLimitOverrides entry '{}': '{}' is not a valid integer", entry, limit);
            }
        }
        if (manualSlotSelection) BaubleExpandedSlots.overrideSlots(overrideSlotTypes);
    }

    public static int getStackLimitForSlotType(String type) {
        return type == null ? 1 : stackLimitsByType.getOrDefault(type, 1);
    }

    /** Whether a bauble of kind {@code type} may be worn in a slot of kind {@code slot}. */
    public static boolean canTypeFitSlot(String type, String slot) {
        if (type == null || slot == null) return false;
        return type.equals(BaubleExpandedSlots.universalType) || type.equals(slot)
                || slot.equals(BaubleExpandedSlots.universalType) && universalOverrideTypes.contains(type);
    }

    /** The kinds a bauble is told to go into, with the universal one for those the pack allows there. */
    public static String[] getDisplayTypesWithUniversalOverrides(String[] types) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (types != null) {
            for (String entry : types) {
                if (entry == null || entry.isBlank()) continue;
                out.add(entry.trim());
                if (universalOverrideTypes.contains(entry.trim())) out.add(BaubleExpandedSlots.universalType);
            }
        }
        return out.toArray(new String[0]);
    }

    /** For tests: as without a file. */
    public static void mcc$reset() {
        soulBoundEnchantments = new int[0];
        manualSlotSelection = false;
        overrideSlotTypes = new String[0];
        slotStackLimitOverrides = new String[0];
        slotUniversalOverrides = new String[0];
        stackLimitsByType.clear();
        universalOverrideTypes.clear();
    }
}
