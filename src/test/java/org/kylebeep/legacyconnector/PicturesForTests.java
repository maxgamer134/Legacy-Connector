package org.kylebeep.legacyconnector;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.PaintingVariantTags;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerPattern;

/** The game's paintings and banner patterns with the ones of a generated data pack, read as the game reads them. */
public final class PicturesForTests {
    private PicturesForTests() {}

    public static JsonObject json(Map<String, Supplier<byte[]>> files, String path) {
        var file = files.get(path);
        if (file == null) throw new AssertionError(path + " is not among " + files.keySet());
        return JsonParser.parseString(new String(file.get(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** Kebab, wanderer and pointer of the game may be hung, and what the pack's tag names. */
    public static RegistryAccess world(Map<String, Supplier<byte[]>> files) {
        var all = new ArrayList<Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(all::add);
        var paintings = read(Registries.PAINTING_VARIANT, PaintingVariant.DIRECT_CODEC, "painting_variant", files);
        List<Holder<PaintingVariant>> placeable = new ArrayList<>();
        for (String name : new String[] {"kebab", "wanderer", "pointer"}) placeable.add(paintings.getHolder(ResourceLocation.withDefaultNamespace(name)).orElseThrow());
        if (files.containsKey("data/minecraft/tags/painting_variant/placeable.json")) {
            for (var entry : json(files, "data/minecraft/tags/painting_variant/placeable.json").getAsJsonArray("values"))
                placeable.add(paintings.getHolder(ResourceLocation.parse(entry.getAsJsonObject().get("id").getAsString())).orElseThrow());
        }
        Map<net.minecraft.tags.TagKey<PaintingVariant>, List<Holder<PaintingVariant>>> tags = new HashMap<>();
        tags.put(PaintingVariantTags.PLACEABLE, placeable);
        paintings.bindTags(tags);
        all.add(paintings);
        all.add(read(Registries.BANNER_PATTERN, BannerPattern.DIRECT_CODEC, "banner_pattern", files));
        // by these the layer tells a world's registries from the ones there are before any world
        all.add(new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable()).freeze());
        return new RegistryAccess.ImmutableRegistryAccess(all);
    }

    private static <T> Registry<T> read(ResourceKey<Registry<T>> key, Codec<T> codec, String folder, Map<String, Supplier<byte[]>> files) {
        var out = new MappedRegistry<T>(key, Lifecycle.stable());
        VanillaRegistries.createLookup().lookupOrThrow(key).listElements().forEach(h -> out.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        for (String path : files.keySet()) {
            String[] parts = path.split("/", 4);
            if (!parts[0].equals("data") || !parts[2].equals(folder)) continue;
            var id = ResourceLocation.fromNamespaceAndPath(parts[1], parts[3].substring(0, parts[3].length() - ".json".length()));
            out.register(ResourceKey.create(key, id), codec.parse(JsonOps.INSTANCE, json(files, path)).getOrThrow(), RegistrationInfo.BUILT_IN);
        }
        return out.freeze();
    }

    /** A wall five blocks wide and one high to the south of x 3, y 70, z 5. */
    public static BlocksLevel wall(RegistryAccess world) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        for (int x = 1; x <= 5; x++) level.put(new BlockPos(x, 70, 6), Blocks.STONE.defaultBlockState());
        Allocated.set(level, BlocksLevel.class, "registries", world);
        return level;
    }
}
