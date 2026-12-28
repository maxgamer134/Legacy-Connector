package org.kylebeep.legacyconnector.core.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

/**
 * Legacy mods edited the spawn lists of the game's own biomes: they took the game's mobs off, gave them other weights and group sizes, or listed them where
 * they were not. This is that edit as a biome modifier: in the named biomes the mob has exactly the given entries (none: it does not spawn there).
 * NeoForge's own modifiers cannot say it: its removals run after its additions, so an entry could not be replaced.
 *
 * @param biomes   the biomes, by id
 * @param families common biome tags: another mod's biome in one of them is edited too, never one of the game's (those are named) nor a hosted mod's (it has its own lists)
 */
public record LegacySpawnListModifier(List<Identifier> biomes, List<Identifier> families, MobCategory category, EntityType<?> entity,
        List<Group> spawners) implements BiomeModifier {
    /** One entry: weight and group size. */
    public record Group(int weight, int min, int max) {
        static final Codec<Group> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("weight").forGetter(Group::weight),
                Codec.INT.fieldOf("minCount").forGetter(Group::min), Codec.INT.fieldOf("maxCount").forGetter(Group::max)).apply(i, Group::new));

        /** The modern game wants groups of at least one. */
        public static Group of(int weight, int min, int max) {
            int least = Math.max(1, min);
            return new Group(weight, least, Math.max(least, max));
        }
    }

    public static final MapCodec<LegacySpawnListModifier> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.listOf().fieldOf("biomes").forGetter(LegacySpawnListModifier::biomes),
            Identifier.CODEC.listOf().optionalFieldOf("families", List.of()).forGetter(LegacySpawnListModifier::families),
            MobCategory.CODEC.fieldOf("category").forGetter(LegacySpawnListModifier::category),
            BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("entity").forGetter(LegacySpawnListModifier::entity),
            Group.CODEC.listOf().fieldOf("spawners").forGetter(LegacySpawnListModifier::spawners)).apply(i, LegacySpawnListModifier::new));

    /** Whether a biome is a hosted mod's, with spawn lists of its own. */
    public static volatile Predicate<Identifier> hosted = id -> false;

    static {
        LegacyClimateModifier.REGISTER.register("legacy_spawn_list", () -> CODEC);
    }

    /** Loads the class, which registers the modifier type; before {@link LegacyClimateModifier#REGISTER} is attached to the mod bus. */
    public static void init() {}

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase == Phase.MODIFY && covers(biome)) apply(builder.getMobSpawnSettings().getSpawner(category));
    }

    void apply(List<MobSpawnSettings.SpawnerData> list) {
        list.removeIf(data -> data.type == entity);
        for (Group g : spawners) list.add(new MobSpawnSettings.SpawnerData(entity, g.weight(), g.min(), g.max()));
    }

    private boolean covers(Holder<Biome> biome) {
        Identifier id = biome.unwrapKey().map(k -> k.identifier()).orElse(null);
        if (id == null) return false;
        if (biomes.contains(id)) return true;
        if (id.getNamespace().equals("minecraft")) return false;
        for (Identifier family : families) if (biome.is(TagKey.create(Registries.BIOME, family))) return !hosted.test(id);
        return false;
    }

    /** Writes one edit into the generated data pack. */
    public static void contribute(Map<String, Supplier<byte[]>> out, String name, Collection<String> biomes, Collection<String> families, MobCategory category,
            EntityType<?> entity, List<Group> spawners) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "legacyconnector:legacy_spawn_list");
        json.add("biomes", array(biomes));
        if (!families.isEmpty()) json.add("families", array(families));
        json.addProperty("category", category.getSerializedName());
        json.addProperty("entity", BuiltInRegistries.ENTITY_TYPE.getKey(entity).toString());
        JsonArray groups = new JsonArray();
        for (Group g : spawners) {
            JsonObject o = new JsonObject();
            o.addProperty("weight", g.weight());
            o.addProperty("minCount", g.min());
            o.addProperty("maxCount", g.max());
            groups.add(o);
        }
        json.add("spawners", groups);
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/legacyconnector/neoforge/biome_modifier/" + name + ".json", () -> bytes);
    }

    private static JsonArray array(Collection<String> values) {
        JsonArray a = new JsonArray();
        values.forEach(a::add);
        return a;
    }
}
