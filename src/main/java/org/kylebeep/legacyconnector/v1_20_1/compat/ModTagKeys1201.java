package org.kylebeep.legacyconnector.v1_20_1.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_20_1.compat.create.BacktankAir1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LootRegistryRefs;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModTagKeys;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModTagKeys.Form;

/** The {@link ModTagKeys} of the native mods the layer knows; the loader's rows for data files are in {@code legacyconnector/compat/mod-data-1201.tsv}. */
public final class ModTagKeys1201 {
    private ModTagKeys1201() {}

    public static void install() {
        if (BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(ResourceLocation.fromNamespaceAndPath("create", "banktank_air"))) BacktankAir1201.install();
        // Iron's Spells 'n Spellbooks
        String id = "irons_spellbooks:";
        ModTagKeys.addEarlier("ISB_Spells", id + "spell_container", "Improved", "improved");
        for (String same : new String[] {"spell_container", "upgrade_data", "affinity_data", "furled_map_data", "clothing_variant", "upgrade_orb_type"}) {
            ModTagKeys.add(id + same, id + same, Form.SAME);
        }
        ModTagKeys.add(id + "casting_implement", id + "casting_implement", Form.FLAG);
        ModTagKeys.add(id + "bottle_type", id + "potion_bottle_type", Form.UPPER);
        for (String function : new String[] {"randomize_spell", "randomize_ring_enhancement"}) {
            LootRegistryRefs.add(id + function, "spell_filter", "school", id + "schools");
        }
    }
}
