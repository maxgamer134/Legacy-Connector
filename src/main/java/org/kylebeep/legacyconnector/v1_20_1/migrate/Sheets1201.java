package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.world.level.block.state.properties.WoodType;

/**
 * {@code Sheets.addWoodType(woodType)} from a translated mod. Forge 1.18.2 to 1.20.1 mods call it from their constructor (Blue Skies adds its sign
 * materials there); on NeoForge 1.21.1 that first touch loads {@code Sheets} before the registries, which builds its registry-based materials too early
 * ("Sheets loaded too early"). Before the registries are loaded the wood type is kept and added at client setup; afterwards it is added at once. At
 * client setup the decorated pot materials of patterns registered after an early load are added too ({@link #fillPotPatterns}).
 */
public final class Sheets1201 {
    private static final List<WoodType> PENDING = new ArrayList<>();

    private Sheets1201() {}

    public static void addWoodType(WoodType woodType) {
        synchronized (PENDING) {
            if (!registriesLoaded()) {
                PENDING.add(woodType);
                return;
            }
        }
        Sheets.addWoodType(woodType);
    }

    /** Adds the wood types kept before the registries were loaded (client setup, on the main thread). */
    public static void flush() {
        List<WoodType> kept;
        synchronized (PENDING) {
            kept = new ArrayList<>(PENDING);
            PENDING.clear();
        }
        for (WoodType type : kept) Sheets.addWoodType(type);
        int pots = fillPotPatterns();
        if (pots > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector").info("{} decorated pot pattern material(s) added: Sheets was loaded before the registries", pots);
    }

    /**
     * A legacy mod that touches {@code Sheets} before the registries are loaded (Supplementaries' client registry class) builds its decorated pot materials
     * from the patterns registered so far: patterns a mod registers later (native mods' {@code RegisterEvent}) had no material and drew without texture.
     * The missing ones are added the way {@code Sheets} builds them ({@code DECORATED_POT_SHEET}, {@code entity/decorated_pot/<asset id>}).
     */
    static int fillPotPatterns() {
        int added = 0;
        for (var holder : net.minecraft.core.registries.BuiltInRegistries.DECORATED_POT_PATTERN.listElements().toList()) {
            if (Sheets.DECORATED_POT_MATERIALS.containsKey(holder.key())) continue;
            Sheets.DECORATED_POT_MATERIALS.put(holder.key(), new net.minecraft.client.resources.model.sprite.Material(Sheets.DECORATED_POT_SHEET,
                    holder.value().assetId().withPrefix("entity/decorated_pot/")));
            added++;
        }
        return added;
    }

    /** The wood types waiting for client setup (tests). */
    static int pending() {
        synchronized (PENDING) {
            return PENDING.size();
        }
    }

    private static boolean registriesLoaded() {
        try {
            return net.neoforged.neoforge.internal.CommonModLoader.areRegistriesLoaded();
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }
}
