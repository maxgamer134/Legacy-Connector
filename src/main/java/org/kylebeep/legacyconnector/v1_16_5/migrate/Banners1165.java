package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BannerPattern;

/**
 * 1.16's {@code BannerPattern} enum members (forward stage A1). Banner patterns are a data registry since 1.20.5: the patterns are the ones of
 * the running world; before a world is open, vanilla's built-in ones (a mod filling its texture maps while resources load, as the enum allowed).
 */
public final class Banners1165 {
    private Banners1165() {}

    /** {@code BannerPattern.values()}: the running server's patterns, else (a client in a remote world) the client level's. */
    public static BannerPattern[] values() {
        try {
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null) return server.registryAccess().registryOrThrow(Registries.BANNER_PATTERN).stream().toArray(BannerPattern[]::new);
            if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
                RegistryAccess access = BannersClient1165.levelRegistries();   // client-only holder: never loaded on a dedicated server
                if (access != null) return access.registryOrThrow(Registries.BANNER_PATTERN).stream().toArray(BannerPattern[]::new);
            }
        } catch (RuntimeException | LinkageError ignored) {
            // no registry yet: the built-in ones below
        }
        return builtIn().clone();
    }

    private static BannerPattern[] builtIn;

    /**
     * No world yet (a mod filling its texture maps while resources load, as 1.18.2 could from the enum): vanilla's patterns, built as its data bootstrap
     * builds them ({@code BannerPatterns.register}). {@code BannerPattern} is a record, so they equal the patterns a world loads later and a map keyed
     * by them answers in game.
     */
    static synchronized BannerPattern[] builtIn() {
        if (builtIn == null) {
            java.util.List<BannerPattern> out = new java.util.ArrayList<>();
            for (java.lang.reflect.Field f : net.minecraft.world.level.block.entity.BannerPatterns.class.getFields()) {
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != net.minecraft.resources.ResourceKey.class) continue;
                try {
                    Identifier id = ((net.minecraft.resources.ResourceKey<?>) f.get(null)).location();
                    out.add(new BannerPattern(id, "block.minecraft.banner." + id.toShortLanguageKey()));
                } catch (IllegalAccessException ignored) {
                    // public constants only
                }
            }
            builtIn = out.toArray(BannerPattern[]::new);
        }
        return builtIn;
    }

    /**
     * {@code pattern.ordinal()} (a switch over the patterns): vanilla's patterns by their place in {@link #builtIn()}, which is the same before and in a world,
     * then the other patterns of the running world.
     */
    public static int ordinal(BannerPattern pattern) {
        BannerPattern[] vanilla = builtIn();
        int others = vanilla.length;
        for (int i = 0; i < vanilla.length; i++) if (vanilla[i].assetId().equals(pattern.assetId())) return i;
        for (BannerPattern other : values()) {
            if (other.assetId().equals(pattern.assetId())) return others;
            if (java.util.Arrays.stream(vanilla).noneMatch(v -> v.assetId().equals(other.assetId()))) others++;
        }
        return others;
    }

    /** {@code BannerPattern.getFilename()}: the texture name (1.21.1's asset id path). */
    public static String getFilename(BannerPattern pattern) {
        return pattern.assetId().getPath();
    }

    /** {@code BannerPattern.location(banner)}: the banner or shield texture of the pattern. */
    public static Identifier location(BannerPattern pattern, boolean banner) {
        Identifier id = pattern.assetId();
        return Identifier.fromNamespaceAndPath(id.getNamespace(), "entity/" + (banner ? "banner/" : "shield/") + id.getPath());
    }

    /**
     * {@code BannerBlockEntity.createPatterns(base, listTag)} of 1.16-1.18.2: the layers as {@code Pair<BannerPattern, DyeColor>}, the pattern itself as
     * the old enum constant was (1.19 made the first element a holder, which the 1.20.1 helper answers). Mods key their own maps by the pattern
     * (Supplementaries' flag materials, from {@link #values()}), so a holder there matched nothing.
     */
    public static java.util.List<com.mojang.datafixers.util.Pair<BannerPattern, net.minecraft.world.item.DyeColor>> createPatterns(
            net.minecraft.world.item.DyeColor base, net.minecraft.nbt.ListTag tags) {
        java.util.List<com.mojang.datafixers.util.Pair<BannerPattern, net.minecraft.world.item.DyeColor>> out = new java.util.ArrayList<>();
        for (var layer : org.kylebeep.legacyconnector.v1_20_1.migrate.Round9Compat.createPatterns(base, tags)) {
            out.add(com.mojang.datafixers.util.Pair.of(layer.getFirst().value(), layer.getSecond()));
        }
        return out;
    }
}
