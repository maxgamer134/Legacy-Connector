package org.kylebeep.legacyconnector;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Gives the game's blocks the tags of the game's own data files, which no unit test loads; closing it takes them away again. */
public final class TagsForTests implements AutoCloseable {
    private final Map<Block, List<TagKey<Block>>> before = new HashMap<>();

    private TagsForTests() {}

    @SafeVarargs
    public static TagsForTests bind(TagKey<Block>... tags) {
        var all = new TagsForTests();
        var of = new HashMap<Block, List<TagKey<Block>>>();
        for (var tag : tags) {
            var blocks = read(tag.location(), new LinkedHashSet<>());
            if (blocks.isEmpty()) throw new AssertionError("no file for " + tag);
            for (var block : blocks) of.computeIfAbsent(block, b -> new ArrayList<>()).add(tag);
        }
        of.forEach((block, own) -> {
            all.before.put(block, block.builtInRegistryHolder().tags().toList());
            put(block, own);
        });
        return all;
    }

    private static Set<Block> read(ResourceLocation tag, Set<Block> into) {
        try {
            for (var url : java.util.Collections.list(TagsForTests.class.getClassLoader().getResources("data/" + tag.getNamespace() + "/tags/block/" + tag.getPath() + ".json"))) {
                try (var in = new InputStreamReader(url.openStream(), StandardCharsets.UTF_8)) {
                    for (var value : JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("values")) {
                        String name = value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString();
                        if (name.startsWith("#")) read(ResourceLocation.parse(name.substring(1)), into);
                        else BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(name)).ifPresent(into::add);
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return into;
    }

    private static void put(Block block, Collection<TagKey<Block>> tags) {
        try {
            var m = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Override
    public void close() {
        before.forEach(TagsForTests::put);
    }
}
