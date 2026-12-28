package org.kylebeep.legacyconnector.v1_16_5.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import org.kylebeep.legacyconnector.core.client.WorldTypeEditors;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Registries1165;

/**
 * The "Customize" screens of Forge 36 world types. A screen made here writes its choice into the creation screen's world settings
 * ({@code WorldGenSettingsComponent1165}), as in 1.16.
 */
public final class WorldTypeEditors1165 {
    private static boolean installed;

    private WorldTypeEditors1165() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        WorldTypeEditors.add(WorldTypeEditors1165::types, null);
    }

    private static Map<Identifier, WorldTypeEditors.Type> types() {
        Map<Identifier, WorldTypeEditors.Type> out = new HashMap<>();
        for (ForgeWorldType1165 type : ForgeWorldType1165.all()) {
            Identifier id = Registries1165.worldTypeId(type);
            if (id == null || !(ForgeWorldType1165.editor(type) instanceof PresetEditor1165 editor)) continue;
            out.put(id, new WorldTypeEditors.Type(null,
                    (screen, context) -> editor.createEditScreen(screen, new WorldGenSettings(context.options(), context.selectedDimensions())), null));
        }
        return out;
    }
}
