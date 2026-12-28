package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagLoader;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TagLoaders1165;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;

/**
 * 1.15's class {@code TagCollection}, which held the tags of a registry and read them from its data folder (1.16 split it into the interface the chain
 * knows and {@code TagLoader}): the super class of a mod's collection for a registry of its own.
 */
public class LegacyTagCollection1152<T> implements TagCollection1171<T> {
    private final TagLoader<T> loader;
    private volatile Map<Identifier, Tag1171<T>> tags = Map.of();

    /** 1.15's (id to value, data folder, whether the values keep their order, the type's name for log lines). */
    /** 1.16.1's constructor: no ordered flag. */
    public LegacyTagCollection1152(Function<Identifier, Optional<T>> idToValue, String directory, String name) {
        this(idToValue, directory, false, name);
    }

    public LegacyTagCollection1152(Function<Identifier, Optional<T>> idToValue, String directory, boolean ordered, String name) {
        this.loader = new TagLoader<T>(id -> idToValue.apply(id), directory);
    }

    @Override
    public Map<Identifier, Tag1171<T>> getAllTags() {
        return tags;
    }

    public CompletableFuture<Map<Identifier, TagBuilder1182>> prepare(ResourceManager resources, Executor executor) {
        return TagLoaders1165.prepare(loader, resources, executor);
    }

    public void load(Map<Identifier, TagBuilder1182> builders) {
        replace(TagLoaders1165.load(loader, builders).getAllTags());
    }

    protected void replace(Map<Identifier, Tag1171<T>> tags) {
        this.tags = Map.copyOf(tags);
    }
}
