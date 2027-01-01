package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;

/**
 * For a dimension whose file does not tell its biomes, and for frozen oceans, 1.21.1's own extensions stand in for two 1.16 surface builders (eroded
 * badlands raise their pillars themselves wherever their builder runs, {@code ErodedBadlandsSurfaceBuilder1165}).
 * 1.16's eroded badlands and frozen ocean surface builders: besides the surface, the first raised terracotta pillars (hoodoos) and the second packed
 * ice icebergs, wherever a biome used them. 1.18 kept that code as {@code SurfaceSystem}'s eroded badlands and frozen ocean extensions and runs it for
 * the vanilla biome keys only. Two biome tags of the layer name the other biomes that get them ({@code SurfaceExtensions1165Mixin}): a 1.16 biome of a
 * data pack whose surface builder was one of them (written by the loader, {@code NoiseSettings1165}) and a 1.16 biome built in code with one
 * (written here into the generated data pack). A pack may add biomes to either tag.
 */
public final class SurfaceExtensions1165 {
    /** Biomes that raise 1.16's eroded badlands pillars. */
    public static final TagKey<Biome> ERODED_BADLANDS = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("legacyconnector", "surface_1165/eroded_badlands"));
    /** Biomes that raise 1.16's frozen ocean icebergs. */
    public static final TagKey<Biome> FROZEN_OCEAN = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("legacyconnector", "surface_1165/frozen_ocean"));
    private static volatile boolean contributing;

    private SurfaceExtensions1165() {
    }

    /**
     * Whether {@code SurfaceSystem.buildSurface}'s test of the vanilla biome {@code key} holds for {@code biome} because of its 1.16 surface builder
     * (eroded badlands for the pillars, frozen ocean for the icebergs; the deep frozen ocean test is the same extension and is not widened twice).
     * Thread-safe: a tag test of the holder.
     */
    @SuppressWarnings("unchecked")
    public static boolean extends116(Holder<?> biome, ResourceKey<?> key) {
        if (key == Biomes.ERODED_BADLANDS) return ((Holder<Biome>) biome).is(ERODED_BADLANDS);
        if (key == Biomes.FROZEN_OCEAN) return ((Holder<Biome>) biome).is(FROZEN_OCEAN);
        return false;
    }

    /**
     * Whether these are the ground rules of a 1.16 dimension where the game's own eroded badlands are laid by 1.16's builder, which raises the pillars
     * itself: the game must not raise its own as well.
     */
    public static boolean pillarsOfTheBuilder(SurfaceRules.RuleSource rules) {
        if (!(rules instanceof SurfaceRules.SequenceRuleSource all)) return false;
        for (SurfaceRules.RuleSource rule : all.sequence()) {
            if (rule instanceof SurfaceRules.TestRuleSource test && test.thenRun() instanceof LegacySurfaceRule1165
                    && test.ifTrue() instanceof ColumnBiomeCondition1165 of && of.biomes().contains(Biomes.ERODED_BADLANDS)) return true;
        }
        return false;
    }

    /** The tag of the extension that stands in for a part of a 1.16 surface builder built in code, or null when the builder does all of it itself. */
    static TagKey<Biome> tagOf(Object surface) {
        if (!(surface instanceof ConfiguredSurfaceBuilder1165 configured)) return null;
        if (configured.surfaceBuilder == SurfaceBuilder1165.FROZEN_OCEAN) return FROZEN_OCEAN;
        return null;
    }

    /** A 1.16 biome built in code got a surface: the generated data pack writes the extension tags from the biomes' surfaces when it is built. */
    static void surfaceRecorded() {
        if (contributing) return;
        synchronized (SurfaceExtensions1165.class) {
            if (contributing) return;
            contributing = true;
            GeneratedPack.addContributor((type, out) -> {
                if (type == PackType.SERVER_DATA) files(out);
            });
        }
    }

    private static void files(Map<String, Supplier<byte[]>> out) {
        for (TagKey<Biome> tag : List.of(FROZEN_OCEAN)) {
            TreeSet<String> ids = new TreeSet<>();
            for (String id : BiomeTerrain1165.surfaceIds()) {
                if (tagOf(BiomeTerrain1165.surface(id)) == tag) ids.add(id);
            }
            if (ids.isEmpty()) continue;
            byte[] bytes = json(ids).getBytes(StandardCharsets.UTF_8);
            String path = "data/" + tag.location().getNamespace() + "/tags/worldgen/biome/" + tag.location().getPath() + ".json";
            out.merge(path, () -> bytes, (a, b) -> () -> mergeValues(a.get(), b.get()));
        }
    }

    /** A biome tag of these ids, each optional (a biome left out of the data must not fail the tag). */
    static String json(Iterable<String> ids) {
        JsonArray values = new JsonArray();
        for (String id : ids) {
            JsonObject v = new JsonObject();
            v.addProperty("id", id);
            v.addProperty("required", false);
            values.add(v);
        }
        JsonObject json = new JsonObject();
        json.addProperty("replace", false);
        json.add("values", values);
        return json.toString();
    }

    private static byte[] mergeValues(byte[] a, byte[] b) {
        JsonObject x = com.google.gson.JsonParser.parseString(new String(a, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject y = com.google.gson.JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray values = x.has("values") ? x.getAsJsonArray("values") : new JsonArray();
        if (y.has("values")) values.addAll(y.getAsJsonArray("values"));
        x.add("values", values);
        return x.toString().getBytes(StandardCharsets.UTF_8);
    }
}
