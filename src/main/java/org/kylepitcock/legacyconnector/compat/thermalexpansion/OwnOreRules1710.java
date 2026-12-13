package org.kylepitcock.legacyconnector.compat.thermalexpansion;

import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ImcHooks;
import org.slf4j.LoggerFactory;

/**
 * Thermal Expansion 1.7.10's own ore rules for every ore of the pack. TE runs its default ore dictionary recipes over every
 * {@code ore<X>} and {@code dust<X>} name when it loads its recipes (Pulverizer: ore -> 2 dust, ingot -> dust; Induction Smelter: ore +
 * sand -> ingots), so an ore registered later than that pass got none. Once every legacy mod has loaded, the same TE methods run again
 * over the names; recipes TE already has are kept (its adds refuse a duplicate).
 */
public final class OwnOreRules1710 {
    private static final String[] MANAGERS = {
        "cofh.thermalexpansion.util.crafting.PulverizerManager",
        "cofh.thermalexpansion.util.crafting.SmelterManager",
    };

    private OwnOreRules1710() {}

    public static void register() {
        ImcHooks.afterLoad(OwnOreRules1710::apply);
    }

    static void apply() {
        String[] names;
        try {
            names = OreDictionary.getOreNames();
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        for (String manager : MANAGERS) {
            java.lang.reflect.Method rule;
            try {
                rule = Class.forName(manager, true, Thread.currentThread().getContextClassLoader()).getMethod("addDefaultOreDictionaryRecipe", String.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                continue; // TE not installed
            }
            boolean pulverizer = manager.endsWith("PulverizerManager");
            int ran = 0;
            for (String name : names) {
                String type = name.startsWith("ore") ? name.substring(3) : pulverizer && name.startsWith("dust") ? name.substring(4) : null;
                if (type == null || type.isEmpty() || !Character.isUpperCase(type.charAt(0))) continue;
                try {
                    rule.invoke(null, type);
                    ran++;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    // TE refused this name
                }
            }
            LoggerFactory.getLogger("LegacyConnector/Crushing").debug("{}: own ore rules run over {} ore dictionary names", manager, ran);
        }
    }
}
