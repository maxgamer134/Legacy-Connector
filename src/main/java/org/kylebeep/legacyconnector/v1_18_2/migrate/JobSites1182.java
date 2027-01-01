package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * Up to 1.18.2 a villager without a job looked for the job site of any registered profession ({@code PoiType.ALL_JOBS}: the job site types of the registry's
 * professions). Since 1.19 it looks for the types in {@code #minecraft:acquirable_job_site}, a tag that mods written before it do not have: no villager ever
 * took their professions. Their job sites are added to it, in the bottom pack, so that another pack can take one out.
 */
public final class JobSites1182 {
    private JobSites1182() {}

    private static final String TAG = "data/minecraft/tags/point_of_interest_type/acquirable_job_site.json";

    /** {@code GeneratedPack.Contributor}. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        java.util.Set<String> mods = Forge1201Runtime.contentModIds();
        TreeSet<ResourceLocation> ids = sites(BuiltInRegistries.VILLAGER_PROFESSION.entrySet().stream()
                .filter(e -> mods.contains(e.getKey().location().getNamespace()) && Paintings1182.beforeTheTag(Forge1201Runtime.sourceVersion(e.getKey().location().getNamespace())))
                .map(Map.Entry::getValue).toList(), BuiltInRegistries.POINT_OF_INTEREST_TYPE.holders().map(h -> h));
        if (ids.isEmpty()) return;
        byte[] tag = tag(ids).toString().getBytes(StandardCharsets.UTF_8);
        out.put(TAG, () -> tag);   // the pack's map joins a tag that is written more than once
    }

    /** The ids of the types the professions work at. */
    static TreeSet<ResourceLocation> sites(Collection<VillagerProfession> professions, Stream<Holder<PoiType>> types) {
        TreeSet<ResourceLocation> ids = new TreeSet<>();
        types.forEach(type -> {
            for (VillagerProfession p : professions) {
                if (p.heldJobSite().test(type)) type.unwrapKey().ifPresent(key -> ids.add(key.location()));
            }
        });
        return ids;
    }

    private static JsonObject tag(Collection<ResourceLocation> ids) {
        JsonArray values = new JsonArray();
        for (ResourceLocation id : ids) values.add(id.toString());
        JsonObject tag = new JsonObject();
        tag.add("values", values);
        return tag;
    }
}
