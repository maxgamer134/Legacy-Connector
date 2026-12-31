package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPattern;

/**
 * The hash names of 1.19 to 1.20.1 mods' banner patterns ({@code new BannerPattern("hash")}): saved banners and a stack's {@code Patterns} list name a layer by
 * it, and {@code getHashname()} and {@code byHash} deal in it. 1.21.1's pattern has only its registry id, so the names are kept beside the patterns registered.
 */
public final class BannerCodes1201 {
    private BannerCodes1201() {}

    /** The hash name by the asset id a pattern has until it is registered ({@code RoundCompat.newBannerPattern}). */
    private static final Map<ResourceLocation, String> MADE = new ConcurrentHashMap<>();

    private record Codes(int entries, Map<ResourceLocation, String> hashes, Map<String, ResourceLocation> ids) {}

    private static volatile Codes codes = new Codes(0, Map.of(), Map.of());

    static void made(ResourceLocation asset, String hash) {
        MADE.put(asset, hash);
    }

    private static Codes codes() {
        Codes now = codes;
        int entries = DataDrivenEntries1201.count();
        if (now.entries == entries) return now;
        Map<ResourceLocation, String> hashes = new HashMap<>();
        Map<String, ResourceLocation> ids = new HashMap<>();
        DataDrivenEntries1201.each(Registries.BANNER_PATTERN, (id, value) -> {
            String hash = value instanceof BannerPattern pattern ? MADE.get(pattern.assetId()) : null;
            if (hash == null) return;
            hashes.put(id, hash);
            ids.putIfAbsent(hash, id);
        });
        return codes = new Codes(entries, hashes, ids);
    }

    /** The hash name of the pattern registered under {@code id}, or null when no mod gave it one. */
    static String hash(ResourceLocation id) {
        return codes().hashes.get(id);
    }

    /** The hash name of a pattern object, registered or not yet, or null. */
    static String hash(BannerPattern pattern) {
        String hash = MADE.get(pattern.assetId());
        return hash != null ? hash : hash(pattern.assetId());
    }

    /** The registry id of a mod's hash name, or null. */
    public static ResourceLocation id(String hash) {
        return hash == null ? null : codes().ids.get(hash);
    }
}
