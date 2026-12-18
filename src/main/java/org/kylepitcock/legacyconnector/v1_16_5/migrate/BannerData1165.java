package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;

/**
 * Banner patterns a 1.16 mod adds with Forge 36's {@code BannerPattern.create(enumName, fileName, hashName[, hasPatternItem])} (an enum extension;
 * forward stage A1). Patterns are a data registry since 1.20.5, so each one becomes data of the generated pack, as a 1.21.1 mod ships it:
 * {@code data/minecraft/banner_pattern/<fileName>.json} (1.16 drew {@code textures/entity/banner/<fileName>.png} and named it
 * {@code block.minecraft.banner.<fileName>.<colour>}, both in the minecraft namespace, which the asset id and translation key keep), its
 * {@code pattern_item/<fileName>} tag (what the mod's {@code BannerPatternItem} names, {@link BannerItems1165}), and for a pattern without an item
 * the loom's {@code no_item_required} tag. The object a mod keeps equals the registered pattern (a record of the same asset id and key).
 */
public final class BannerData1165 {
    private record Made(BannerPattern pattern, String hash, boolean hasItem) {}

    /** Made patterns by asset id. */
    private static final Map<ResourceLocation, Made> MADE = new ConcurrentHashMap<>();
    private static final Map<String, ResourceLocation> BY_HASH = new ConcurrentHashMap<>();
    private static volatile boolean contributing;

    private BannerData1165() {}

    /** {@code BannerPattern.create(enumName, fileName, hashName, hasPatternItem)}. */
    public static BannerPattern create(String enumName, String fileName, String hashName, boolean hasPatternItem) {
        ResourceLocation id = ResourceLocation.withDefaultNamespace(fileName);
        BannerPattern pattern = new BannerPattern(id, "block.minecraft.banner." + fileName);
        MADE.put(id, new Made(pattern, hashName, hasPatternItem));
        if (hashName != null) BY_HASH.put(hashName, id);
        contribute();
        return pattern;
    }

    /** {@code BannerPattern.create(enumName, fileName, hashName)}: a pattern without an item (1.16's two-argument enum constructor). */
    public static BannerPattern create(String enumName, String fileName, String hashName) {
        return create(enumName, fileName, hashName, false);
    }

    /** {@code BannerPattern.getHashname()}: the code a mod gave its pattern, else the old list's code (or the asset path). */
    public static String hashname(BannerPattern pattern) {
        Made made = MADE.get(pattern.assetId());
        return made != null && made.hash() != null ? made.hash() : org.kylepitcock.legacyconnector.v1_20_1.migrate.Round9Compat.hashname(pattern);
    }

    /**
     * {@code BannerPattern.byHash(hash)}: the pattern of a short code, a mod's or one of the old list's; the running world's registered pattern when
     * there is one, else an equal stand-in; null for an unknown code, as 1.16 answered.
     */
    public static BannerPattern byHash(String hash) {
        if (hash == null) return null;
        ResourceLocation id = BY_HASH.get(hash);
        if (id == null) {
            String path = org.kylepitcock.legacyconnector.v1_20_1.migrate.Round9Compat.patternPath(hash);
            if (path == null) return null;
            id = ResourceLocation.withDefaultNamespace(path);
        }
        BannerPattern registered = registered(id);
        if (registered != null) return registered;
        Made made = MADE.get(id);
        return made != null ? made.pattern() : new BannerPattern(id, "block.minecraft.banner." + id.toShortLanguageKey());
    }

    private static BannerPattern registered(ResourceLocation id) {
        try {
            RegistryAccess access = null;
            net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null) access = server.registryAccess();
            else if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) access = BannersClient1165.levelRegistries();
            return access == null ? null : access.registryOrThrow(Registries.BANNER_PATTERN).get(id);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static void contribute() {
        if (contributing) return;
        synchronized (BannerData1165.class) {
            if (contributing) return;
            contributing = true;
            GeneratedPack.addContributor(BannerData1165::data);
        }
    }

    /** The made patterns as data: the pattern, its item tag, and the tag of patterns the loom offers without an item. */
    static void data(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA || MADE.isEmpty()) return;
        JsonArray free = new JsonArray();
        for (Made made : MADE.values()) {
            ResourceLocation id = made.pattern().assetId();
            // a mod's create of one of vanilla's own patterns (the old list's names): vanilla's entry stands
            if (!org.kylepitcock.legacyconnector.v1_20_1.migrate.Round9Compat.hashname(made.pattern()).equals(id.getPath())) continue;
            JsonObject pattern = new JsonObject();
            pattern.addProperty("asset_id", id.toString());
            pattern.addProperty("translation_key", made.pattern().translationKey());
            put(out, "data/" + id.getNamespace() + "/banner_pattern/" + id.getPath() + ".json", pattern);
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            JsonArray values = new JsonArray();
            values.add(id.toString());
            tag.add("values", values);
            put(out, "data/" + id.getNamespace() + "/tags/banner_pattern/pattern_item/" + id.getPath() + ".json", tag);
            if (!made.hasItem()) free.add(id.toString());
        }
        if (!free.isEmpty()) {
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            tag.add("values", free);
            put(out, "data/minecraft/tags/banner_pattern/no_item_required.json", tag);
        }
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }
}
