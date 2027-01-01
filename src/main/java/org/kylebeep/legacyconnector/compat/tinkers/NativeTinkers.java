package org.kylebeep.legacyconnector.compat.tinkers;

import java.nio.file.Files;
import net.neoforged.fml.ModList;

/**
 * Which 1.21.1 Tinkers' Construct is installed: Modern Foundry (mod id {@code modernfoundry}) or Neo Tinkers' (mod id {@code tconstruct}).
 * Both read the same data pack documents under their own namespace.
 */
final class NativeTinkers {
    /**
     * Mod ids of the optional Tinkers stand-ins (built outside this project against a native Tinkers): they register the modifier module
     * types {@code <id>:legacy_modifier} (field {@code key}: a 1.7.10 {@code ItemModifier} key) and {@code <id>:legacy_trait} (field
     * {@code trait}: a 1.12.2 trait identifier) that run the add-ons' own trait and modifier code. With one installed, the exports here
     * write a native modifier of that type for every legacy trait or modifier the native mod has no counterpart for.
     */
    static final String STANDIN_1710 = "tinkers_legacy_1710";
    static final String STANDIN_1122 = "tinkers_legacy_1122";

    private NativeTinkers() {}

    static boolean standIn(String id) {
        return ModList.get() != null && ModList.get().isLoaded(id);
    }

    /** The native mod's id and namespace, or null when neither is installed. A legacy Tinkers' Construct does not count: it ships no 1.21.1 data. */
    static String id() {
        for (String id : new String[] {"modernfoundry", "tconstruct"}) {
            var info = ModList.get().getModFileById(id);
            if (info != null && Files.exists(info.getFile().findResource("data/" + id + "/tinkering/materials/definition/iron.json"))) return id;
        }
        return null;
    }

    /**
     * Whether Tinkers' Classic takes the 1.12.2 add-ons' registrations ({@link ClassicTinkers1122}). The order when several could: Modern
     * Foundry, Neo Tinkers' ({@link #id}), a Tinkers' Construct 1.7.10 or older that runs, Tinkers' Classic.
     */
    static boolean classic() {
        ModList list = ModList.get();
        if (list == null || !list.isLoaded(ClassicData1122.ID) || id() != null) return false;
        for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (!"1.12.2".equals(m.version) && "tconstruct".equalsIgnoreCase(m.modernId)) return false;
        }
        return true;
    }

    /** The native mod that takes what 1.12.2 add-ons register, Tinkers' Classic included; null when none does. */
    static String target() {
        String id = id();
        return id != null ? id : classic() ? ClassicData1122.ID : null;
    }

    /** The namespace of the native mod's library (Hilt for Modern Foundry, Mantle for Neo Tinkers'), which holds the fluid textures. */
    static String library(String id) {
        return id.equals("modernfoundry") ? "hilt" : "mantle";
    }

    static String displayName(String id) {
        return id.equals("modernfoundry") ? "Modern Foundry" : id.equals(ClassicData1122.ID) ? "Tinkers' Classic" : "Neo Tinkers'";
    }
}
